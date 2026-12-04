package org.teyoo.xitijiapp

import android.os.Bundle
import android.view.View
import android.widget.EditText
import android.widget.ProgressBar
import android.widget.TextView
import androidx.core.content.ContextCompat
import org.json.JSONObject

class ManualCodeActivity : BaseActivity() {

    private lateinit var childName: TextView
    private lateinit var childCodeText: TextView
    private lateinit var className: TextView
    private lateinit var rawInput: EditText
    private lateinit var invalidText: TextView
    private lateinit var countText: TextView
    private lateinit var countText2: TextView
    private lateinit var blockedText: TextView
    private lateinit var submitBtn: TextView
    private lateinit var submitWrap: View
    private lateinit var submitSpinner: ProgressBar

    private var userCode = ""
    private var childCode = ""
    private var preferredClassCode = ""
    private var childClassCode = ""
    private var classCode = ""
    private var classNameValue = "未加入班级"

    private var raw = ""
    private val codes = mutableListOf<String>()
    private val invalid = mutableListOf<String>()
    private var submitting = false
    private var childrenLoading = true

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (!Session.isLoggedIn) {
            goLogin()
            return
        }
        setContentView(R.layout.activity_manual_code)
        sizeTopBar(findViewById(R.id.topBar), 96f)
        padNavigationBarBottom(findViewById(R.id.bottomBar))

        childName = findViewById(R.id.childName)
        childCodeText = findViewById(R.id.childCode)
        className = findViewById(R.id.className)
        rawInput = findViewById(R.id.rawInput)
        invalidText = findViewById(R.id.invalidText)
        countText = findViewById(R.id.countText)
        countText2 = findViewById(R.id.countText2)
        blockedText = findViewById(R.id.blockedText)
        submitBtn = findViewById(R.id.submitBtn)
        submitWrap = findViewById(R.id.submitWrap)
        submitSpinner = findViewById(R.id.submitSpinner)

        userCode = Session.userCode
        childCode = intent.getStringExtra("childCode").orEmpty()
        preferredClassCode = intent.getStringExtra("classCode").orEmpty()

        findViewById<View>(R.id.backBtn).setOnClickListener { finish() }
        submitWrap.setOnClickListener { submit() }
        rawInput.onText {
            raw = it
            refreshParsed()
        }
        refreshParsed()
        loadChildren()
    }

    private fun loadChildren() {
        Api.onBg({ Api.childList(userCode) }, { res ->
            if (res.resultCode() != 2000) {
                toast(res.resultMsg().ifBlank { "孩子列表加载失败" })
                childrenLoading = false
                refreshParsed()
                return@onBg
            }
            val list = res.resultArray()
            if (childCode.isBlank()) childCode = list.firstOrNull()?.str("childCode").orEmpty()
            val child = list.find { it.str("childCode") == childCode }
            childName.text = child?.str("studentName")?.ifBlank { "孩子" } ?: "孩子"
            childCodeText.text = childCode
            childClassCode = child?.str("classCode").orEmpty()
            if (childCode.isNotEmpty()) loadChildContext()
            childrenLoading = false
            refreshParsed()
        }, {
            toast("网络异常，请稍后重试")
            childrenLoading = false
            refreshParsed()
        })
    }

    private fun loadChildContext() {
        Api.onBg({ Api.joinedClasses(childCode) }, { res ->
            val joined = if (res.resultCode() == 2000) res.resultArray() else emptyList()
            val preferred = joined.find { it.str("classCode") == preferredClassCode }
            val matched = preferred
                ?: joined.find { it.str("classCode") == childClassCode }
                ?: joined.firstOrNull()
            classCode = matched?.str("classCode") ?: childClassCode
            classNameValue = matched?.str("className")?.ifBlank { null } ?: "未加入班级"
            className.text = classNameValue
        }, {
            classCode = ""
            classNameValue = "未加入班级"
            className.text = classNameValue
        })
    }

    private fun refreshParsed() {
        val tokens = raw.split(Regex("[\\s,，、;；]+")).filter { it.isNotBlank() }
        val seen = mutableSetOf<String>()
        codes.clear()
        invalid.clear()
        tokens.forEach { token ->
            if (!Regex("^[1-9]\\d{5,7}$").matches(token)) {
                if (!invalid.contains(token)) invalid.add(token)
                return@forEach
            }
            if (seen.add(token)) codes.add(token)
        }

        val count = codes.size
        val over = count > 10
        val countLabel = "$count / 10"
        countText.text = countLabel
        countText2.text = countLabel
        val countColor = if (over) ContextCompat.getColor(this, R.color.ctb_danger) else ContextCompat.getColor(this, R.color.ctb_text_3)
        countText.setTextColor(countColor)
        countText2.setTextColor(countColor)
        countText.setTypeface(null, if (over) android.graphics.Typeface.BOLD else android.graphics.Typeface.NORMAL)
        countText2.setTypeface(null, if (over) android.graphics.Typeface.BOLD else android.graphics.Typeface.NORMAL)

        invalidText.showIf(invalid.isNotEmpty())
        invalidText.text = "格式不正确已忽略：${invalid.joinToString("、")}"

        val blocked = when {
            childCode.isBlank() -> "先选择一个孩子"
            codes.isEmpty() -> "请填入至少一个题码"
            count > 10 -> "单次最多 10 个题码"
            else -> ""
        }
        blockedText.showIf(blocked.isNotEmpty())
        blockedText.text = blocked
        val canSubmit = blocked.isEmpty() && !submitting && !childrenLoading
        submitSpinner.showIf(submitting)
        submitWrap.isEnabled = canSubmit
        submitWrap.alpha = if (canSubmit) 1f else 0.55f
        submitBtn.text = if (submitting) "提交中…" else "提交题码"
    }

    private fun submit() {
        if (submitting || codes.isEmpty() || codes.size > 10) return
        val count = codes.size
        val payload = codes.joinToString(" ")
        val submitChild = childCode
        val submitClass = classCode.ifBlank { "0" }
        submitting = true
        refreshParsed()
        Api.onBg({
            Api.submitSubjects(submitChild, payload, submitClass)
        }, { res ->
            submitting = false
            if (res.resultCode() == 2000) {
                toast("已提交 $count 个题码（不存在的题码会被跳过）")
                raw = ""
                rawInput.setText("")
            } else {
                toast(res.resultMsg().ifBlank { "提交失败" })
            }
            refreshParsed()
        }, { err ->
            submitting = false
            toast(err.message ?: "网络异常，请稍后重试")
            refreshParsed()
        })
    }
}
