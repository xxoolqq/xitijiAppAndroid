package org.teyoo.xitijiapp

import android.graphics.Color
import android.graphics.Typeface
import android.os.Handler
import android.os.Looper
import android.text.Html
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import androidx.core.content.ContextCompat
import org.json.JSONObject

class SubmitDetailActivity : BaseActivity() {

    private data class Quest(
        val code: String,
        val sortNo: Int,
        var html: String = "",
        var text: String = "",
        var state: String = "loading",
        var picked: Boolean = false
    )

    private lateinit var titleText: TextView
    private lateinit var countText: TextView
    private lateinit var stateText: TextView
    private lateinit var contentWrap: View
    private lateinit var totalText: TextView
    private lateinit var childName: TextView
    private lateinit var childCode: TextView
    private lateinit var className: TextView
    private lateinit var questContainer: LinearLayout
    private lateinit var questEmpty: TextView
    private lateinit var blockedText: TextView
    private lateinit var clearBtn: TextView
    private lateinit var submitBtn: TextView
    private lateinit var submitWrap: View
    private lateinit var submitSpinner: ProgressBar
    private lateinit var bottomBar: View

    private var surveyId = ""
    private var childCodeValue = ""
    private var userCode = ""
    private var mappingTitle = "提交错题"
    private var mapping: JSONObject? = null
    private var total = 0
    private var classCode = ""
    private var classNameValue = "未加入班级"
    private var childClassCode = ""

    private val quests = mutableListOf<Quest>()
    private val selected = linkedSetOf<String>()

    private var loading = true
    private var error = ""
    private var submitting = false

    override fun onCreate(savedInstanceState: android.os.Bundle?) {
        super.onCreate(savedInstanceState)
        if (!Session.isLoggedIn) {
            goLogin()
            return
        }
        setContentView(R.layout.activity_submit_detail)
        padStatusBarTop(findViewById(R.id.topBar))
        padNavigationBarBottom(findViewById(R.id.bottomBar))

        titleText = findViewById(R.id.titleText)
        countText = findViewById(R.id.countText)
        stateText = findViewById(R.id.stateText)
        contentWrap = findViewById(R.id.contentWrap)
        totalText = findViewById(R.id.totalText)
        childName = findViewById(R.id.childName)
        childCode = findViewById(R.id.childCode)
        className = findViewById(R.id.className)
        questContainer = findViewById(R.id.questContainer)
        questEmpty = findViewById(R.id.questEmpty)
        blockedText = findViewById(R.id.blockedText)
        clearBtn = findViewById(R.id.clearBtn)
        submitBtn = findViewById(R.id.submitBtn)
        submitWrap = findViewById(R.id.submitWrap)
        submitSpinner = findViewById(R.id.submitSpinner)
        bottomBar = findViewById(R.id.bottomBar)

        surveyId = intent.getStringExtra("surveyId").orEmpty()
        childCodeValue = intent.getStringExtra("childCode").orEmpty()
        userCode = Session.userCode

        findViewById<View>(R.id.backBtn).setOnClickListener { finish() }
        clearBtn.setOnClickListener { clearSelected() }
        submitWrap.setOnClickListener { submit() }

        if (surveyId.isBlank() || childCodeValue.isBlank()) {
            loading = false
            error = "缺少映射或孩子信息，请返回重新选择"
            render()
            return
        }
        loadChildContext()
        loadMapping()
    }

    private fun loadChildContext() {
        Api.onBg({ Api.childList(userCode) }, { res ->
            val list = if (res.resultCode() == 2000) res.resultArray() else emptyList()
            val child = list.find { it.str("childCode") == childCodeValue }
            if (child != null) {
                childName.text = child.str("studentName").ifBlank { "孩子" }
                childClassCode = child.str("classCode")
            }
            Api.onBg({ Api.joinedClasses(childCodeValue) }, { joinedRes ->
                val joined = if (joinedRes.resultCode() == 2000) joinedRes.resultArray() else emptyList()
                refreshClassCode(joined)
            }, { refreshClassCode(emptyList()) })
        }, {
            Api.onBg({ Api.joinedClasses(childCodeValue) }, { joinedRes ->
                refreshClassCode(if (joinedRes.resultCode() == 2000) joinedRes.resultArray() else emptyList())
            }, { refreshClassCode(emptyList()) })
        })
    }

    private fun refreshClassCode(joined: List<JSONObject>) {
        val preferred = mapping?.str("classCode").orEmpty()
        val pick = joined.find { it.str("classCode") == preferred }
            ?: joined.find { it.str("classCode") == childClassCode }
            ?: joined.firstOrNull()
        classCode = pick?.str("classCode") ?: preferred.ifBlank { childClassCode }
        classNameValue = pick?.str("className")?.ifBlank { null }
            ?: mapping?.str("className")?.ifBlank { null }
            ?: "未加入班级"
        className.text = classNameValue
    }

    private fun loadMapping() {
        val cached = runCatching { JSONObject(Session.pendingMapping) }.getOrNull()
        if (cached != null && cached.str("surveyId") == surveyId && cached.str("childCode") == childCodeValue) {
            applyMapping(cached)
            return
        }
        findMapping(1)
    }

    private fun findMapping(page: Int) {
        if (page > 10) {
            loading = false
            error = "没有找到这份编码映射"
            render()
            return
        }
        Api.onBg({ Api.surveyMappings(userCode, childCodeValue, page, 50) }, { res ->
            val data = res.resultData()
            if (res.resultCode() != 2000 || data == null) {
                loading = false
                error = res.resultMsg().ifBlank { "加载失败" }
                render()
                return@onBg
            }
            val list = data.optJSONArray("list")
            var found: JSONObject? = null
            if (list != null) {
                for (i in 0 until list.length()) {
                    val one = list.optJSONObject(i) ?: continue
                    if (one.str("surveyId") == surveyId) {
                        found = one
                        break
                    }
                }
            }
            if (found != null) {
                applyMapping(found!!)
                return@onBg
            }
            val pages = data.intOr("pages", 1)
            if (page < pages) findMapping(page + 1) else {
                loading = false
                error = "没有找到这份编码映射"
                render()
            }
        }, {
            loading = false
            error = "网络异常，请稍后重试"
            render()
        })
    }

    private fun applyMapping(obj: JSONObject) {
        mapping = obj
        mappingTitle = obj.str("title").ifBlank { "提交错题" }
        titleText.text = mappingTitle
        quests.clear()
        val items = obj.optJSONArray("items")
        if (items != null) {
            for (i in 0 until items.length()) {
                val item = items.optJSONObject(i) ?: continue
                val code = item.str("exerciseCode").trim()
                if (code.isEmpty()) continue
                quests.add(
                    Quest(
                        code = code,
                        sortNo = item.intOr("sortNo", i + 1)
                    )
                )
            }
        }
        total = obj.intOr("itemCount", quests.size)
        loading = false
        error = ""
        render()
        loadTopics()
        // 班级信息可能早于映射返回，重新计算一次
        Api.onBg({ Api.joinedClasses(childCodeValue) }, { res ->
            refreshClassCode(if (res.resultCode() == 2000) res.resultArray() else emptyList())
        }, { })
    }

    private fun loadTopics() {
        val codes = quests.map { it.code }.distinct()
        if (codes.isEmpty()) return
        var next = 0
        val workers = Math.min(4, codes.size)
        val handler = Handler(Looper.getMainLooper())
        repeat(workers) {
            val run = object : Runnable {
                override fun run() {
                    if (next >= codes.size) return
                    val code = codes[next]
                    next++
                    Api.onBg({ Api.topic(code) }, { res ->
                        val data = res.resultData()
                        val ok = res.resultCode() == 2000 && data != null
                        val html = if (ok) data!!.str("subjectHtml") else ""
                        val text = if (ok) data!!.str("subjectSelf").replace(Regex("\\s+"), " ").trim() else ""
                        quests.forEach {
                            if (it.code == code) {
                                it.html = html
                                it.text = text
                                it.state = if (ok) "ok" else "failed"
                            }
                        }
                        renderQuests()
                        handler.post(this)
                    }, {
                        quests.forEach { if (it.code == code) it.state = "failed" }
                        renderQuests()
                        handler.post(this)
                    })
                }
            }
            handler.post(run)
        }
    }

    private fun render() {
        if (loading) {
            stateText.show()
            stateText.text = "加载中…"
            stateText.setTextColor(ContextCompat.getColor(this, R.color.ctb_text_2))
            contentWrap.hide()
            bottomBar.hide()
            return
        }
        if (error.isNotEmpty()) {
            stateText.show()
            stateText.text = error
            stateText.setTextColor(ContextCompat.getColor(this, R.color.ctb_danger))
            contentWrap.hide()
            bottomBar.hide()
            return
        }
        stateText.hide()
        contentWrap.show()
        bottomBar.show()
        totalText.text = "$total 道题"
        childCode.text = childCodeValue
        className.text = classNameValue
        renderQuests()
        refreshBottom()
    }

    private fun renderQuests() {
        questContainer.removeAllViews()
        questEmpty.showIf(quests.isEmpty())
        questContainer.showIf(quests.isNotEmpty())
        quests.forEachIndexed { index, quest ->
            questContainer.addView(
                buildQuestRow(quest),
                LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
            )
            if (index < quests.size - 1) {
                val divider = View(this)
                divider.setBackgroundColor(0xFFF1F5F9.toInt())
                questContainer.addView(
                    divider,
                    LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(2f))
                )
            }
        }
    }

    private fun buildQuestRow(quest: Quest): View {
        val row = LinearLayout(this)
        row.orientation = LinearLayout.HORIZONTAL
        row.gravity = Gravity.CENTER_VERTICAL
        row.setPadding(0, dp(24f), 0, dp(24f))

        val pick = TextView(this)
        pick.text = if (quest.picked) "已选" else "选择"
        pick.gravity = Gravity.CENTER
        pick.setTextSize(TypedValue.COMPLEX_UNIT_SP, 26f)
        pick.includeFontPadding = false
        if (quest.picked) {
            pick.setBackgroundResource(R.drawable.bg_pick_on)
            pick.setTextColor(Color.WHITE)
            pick.setTypeface(null, Typeface.BOLD)
        } else {
            pick.setBackgroundResource(R.drawable.bg_btn_ghost_sm)
            pick.setTextColor(0xFF64748B.toInt())
        }
        row.addView(pick, LinearLayout.LayoutParams(dp(116f), dp(68f)))
        pick.setOnClickListener { toggle(quest.code) }

        val main = LinearLayout(this)
        main.orientation = LinearLayout.VERTICAL
        val mlp = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        mlp.leftMargin = dp(20f)
        row.addView(main, mlp)

        val head = LinearLayout(this)
        head.orientation = LinearLayout.HORIZONTAL
        head.gravity = Gravity.CENTER_VERTICAL
        val label = textView("第 ${quest.sortNo} 题", 26f, 0xFF374151.toInt(), Typeface.BOLD)
        head.addView(label)
        val line = View(this)
        line.setBackgroundColor(0xFFD7DEE8.toInt())
        head.addView(line, LinearLayout.LayoutParams(dp(64f), dp(2f)).apply {
            leftMargin = dp(16f); rightMargin = dp(16f)
        })
        head.addView(textView(quest.code, 26f, 0xFF374151.toInt(), Typeface.BOLD))
        main.addView(head)

        val content = TextView(this)
        content.setTextSize(TypedValue.COMPLEX_UNIT_SP, 28f)
        content.setTextColor(0xFF374151.toInt())
        content.setLineSpacing(dp(4f).toFloat(), 1f)
        content.maxHeight = dp(264f)
        content.includeFontPadding = false
        val clp = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        clp.topMargin = dp(12f)
        main.addView(content, clp)

        when {
            quest.html.isNotEmpty() -> {
                content.text = Html.fromHtml(quest.html, Html.FROM_HTML_MODE_LEGACY)
            }
            quest.text.isNotEmpty() -> {
                content.text = quest.text
                content.setTextColor(0xFF374151.toInt())
            }
            quest.state == "loading" -> {
                content.text = "题目内容加载中…"
                content.setTextSize(TypedValue.COMPLEX_UNIT_SP, 26f)
                content.setTextColor(0xFF9CA3AF.toInt())
            }
            else -> content.hide()
        }
        row.setOnClickListener { toggle(quest.code) }
        return row
    }

    private fun toggle(code: String) {
        if (submitting) return
        if (selected.contains(code)) {
            selected.remove(code)
        } else {
            if (selected.size >= 10) {
                toast("单次最多提交 10 道题")
                return
            }
            selected.add(code)
        }
        quests.forEach { it.picked = selected.contains(it.code) }
        renderQuests()
        refreshBottom()
    }

    private fun clearSelected() {
        if (selected.isEmpty()) return
        selected.clear()
        quests.forEach { it.picked = false }
        renderQuests()
        refreshBottom()
    }

    private fun refreshBottom() {
        countText.text = "已选 ${selected.size} / 10"
        val blocked = when {
            mapping == null -> "映射未加载"
            selected.isEmpty() -> "勾选至少一道题"
            else -> ""
        }
        blockedText.showIf(blocked.isNotEmpty())
        blockedText.text = blocked
        val canSubmit = blocked.isEmpty() && !submitting
        submitSpinner.showIf(submitting)
        submitWrap.isEnabled = canSubmit
        submitWrap.alpha = if (canSubmit) 1f else 0.55f
        clearBtn.enableIf(selected.isNotEmpty() && !submitting)
        submitBtn.text = if (submitting) "提交中…" else "提交所选"
    }

    private fun submit() {
        if (submitting || mapping == null || selected.isEmpty()) return
        val count = selected.size
        val payload = selected.joinToString(" ")
        val submitClass = classCode.ifBlank { "0" }
        submitting = true
        refreshBottom()
        Api.onBg({
            Api.submitSubjects(childCodeValue, payload, submitClass)
        }, { res ->
            submitting = false
            if (res.resultCode() == 2000) {
                toast("已提交 $count 道题（不存在的题码会被跳过）")
                selected.clear()
                quests.forEach { it.picked = false }
                renderQuests()
            } else {
                toast(res.resultMsg().ifBlank { "提交失败" })
            }
            refreshBottom()
        }, { err ->
            submitting = false
            toast(err.message ?: "网络异常，请稍后重试")
            refreshBottom()
        })
    }

    private fun dp(value: Float): Int = (value * resources.displayMetrics.density).toInt()

    private fun textView(text: String, size: Float, color: Int, style: Int = Typeface.NORMAL): TextView {
        val tv = TextView(this)
        tv.text = text
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, size)
        tv.setTextColor(color)
        tv.setTypeface(null, style)
        tv.includeFontPadding = false
        return tv
    }
}
