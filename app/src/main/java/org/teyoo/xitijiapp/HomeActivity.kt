package org.teyoo.xitijiapp

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.os.Bundle
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.ScrollView
import android.widget.TextView
import androidx.core.content.ContextCompat
import org.json.JSONArray
import org.teyoo.xitijiapp.widget.FlowLayout

import org.json.JSONObject
import java.io.File
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

class HomeActivity : BaseActivity() {

    data class Option(val value: String, val label: String)
    private data class Child(
        val code: String,
        val name: String,
        val level: String,
        val className: String,
        val classCode: String,
        val schoolCode: String
    )
    private data class ClassInfo(val code: String, val name: String, val level: String)
    private data class Mapping(
        val surveyId: String,
        val title: String,
        val className: String,
        val itemCount: Int,
        val raw: JSONObject
    )

    companion object {
        val COURSES = listOf(
            Option("0000", "语文"), Option("0001", "数学"), Option("0002", "英语"),
            Option("0003", "物理"), Option("0004", "化学"), Option("0005", "生物"),
            Option("0006", "历史"), Option("0007", "地理"), Option("0008", "政治")
        )
        val PRESETS = listOf(
            Option("1", "今天"), Option("3", "近 3 天"), Option("7", "近 7 天"),
            Option("15", "近 15 天"), Option("30", "近 30 天")
        )
        val LEVELS = listOf(
            Option("01", "一年级"), Option("02", "二年级"), Option("03", "三年级"),
            Option("04", "四年级"), Option("05", "五年级"), Option("06", "六年级"),
            Option("07", "七年级（初一）"), Option("08", "八年级（初二）"), Option("09", "九年级（初三）"),
            Option("10", "十年级（高一）"), Option("11", "十一年级（高二）"), Option("12", "十二年级（高三）")
        )
        val GENDERS = listOf(Option("male", "男"), Option("female", "女"))
        val DISTRICTS = listOf(
            Option("371302", "兰山区"), Option("371311", "罗庄区"), Option("371312", "河东区"),
            Option("371321", "沂南县"), Option("371322", "郯城县"), Option("371323", "沂水县"),
            Option("371324", "兰陵县"), Option("371325", "费县"), Option("371326", "平邑县"),
            Option("371327", "莒南县"), Option("371328", "蒙阴县"), Option("371329", "临沭县")
        )
        private const val CUSTOM_RANGE = -1
    }

    private val children = mutableListOf<Child>()
    private val joinedClasses = mutableListOf<ClassInfo>()
    private val mappings = mutableListOf<Mapping>()
    private var childIndex = 0
    private var classIndex = 0
    private var childrenLoaded = false
    private var pageNum = 1
    private var pages = 1
    private var listLoading = false
    private var listError = ""

    private var courseIndex = 1
    private var rangeDays = 7
    private var beginDate = ""
    private var endDate = ""
    private var todayStr = ""
    private var downloading = false

    private var childFormOpen = false
    private var levelIndex = 0
    private var genderIndex = 0
    private var districtIndex = 6
    private var showSchoolTip = false
    private var childSubmitting = false

    private var applyOpenChild: Child? = null
    private var applySubmitting = false
    private var joinedOpenChild: Child? = null

    private var activeTab = "submit"

    private lateinit var childPicker: TextView
    private lateinit var classPicker: TextView
    private lateinit var childHint: TextView
    private lateinit var mapState: TextView
    private lateinit var mapList: LinearLayout
    private lateinit var mapPager: LinearLayout
    private lateinit var pagerPrev: TextView
    private lateinit var pagerText: TextView
    private lateinit var pagerNext: TextView

    private lateinit var viewSubmit: View
    private lateinit var viewDownload: View
    private lateinit var viewChild: View
    private lateinit var viewMe: View

    private lateinit var dlChildPicker: TextView
    private lateinit var dlChildMeta: TextView
    private lateinit var dlChildHint: TextView
    private lateinit var courseChips: org.teyoo.xitijiapp.widget.FlowLayout
    private lateinit var rangeChips: org.teyoo.xitijiapp.widget.FlowLayout
    private lateinit var customRangeRow: View
    private lateinit var beginDateText: TextView
    private lateinit var endDateText: TextView
    private lateinit var downloadSummary: TextView
    private lateinit var downloadBtn: TextView

    private lateinit var childEmpty: TextView
    private lateinit var childListContainer: LinearLayout
    private lateinit var childFormToggleHint: TextView
    private lateinit var childFormContainer: LinearLayout
    private lateinit var childNameInput: EditText
    private lateinit var levelPicker: TextView
    private lateinit var genderPicker: TextView
    private lateinit var provincePicker: TextView
    private lateinit var cityPicker: TextView
    private lateinit var districtPicker: TextView
    private lateinit var childSchoolInput: EditText
    private lateinit var childSchoolTip: TextView
    private lateinit var childCardInput: EditText
    private lateinit var childResetBtn: TextView
    private lateinit var childSubmitBtn: TextView
    private lateinit var childSubmitWrap: View
    private lateinit var childSubmitSpinner: ProgressBar

    private lateinit var meAvatar: TextView
    private lateinit var meName: TextView
    private lateinit var meRole: TextView
    private lateinit var meCode: TextView
    private lateinit var swipeRefresh: androidx.swiperefreshlayout.widget.SwipeRefreshLayout

    private lateinit var tabSubmitIcon: TextView
    private lateinit var tabSubmitLabel: TextView
    private lateinit var tabDownloadIcon: TextView
    private lateinit var tabDownloadLabel: TextView
    private lateinit var tabChildIcon: TextView
    private lateinit var tabChildLabel: TextView
    private lateinit var tabMeIcon: TextView
    private lateinit var tabMeLabel: TextView

    private lateinit var applyMask: View
    private lateinit var applySheet: View
    private lateinit var applyTitle: TextView
    private lateinit var applyCodeInput: EditText
    private lateinit var applySubmitBtn: TextView
    private lateinit var applySubmitWrap: View
    private lateinit var applySubmitSpinner: ProgressBar
    private lateinit var applyCancelBtn: TextView
    private lateinit var joinedMask: View
    private lateinit var joinedTitle: TextView
    private lateinit var joinedEmpty: TextView
    private lateinit var joinedListContainer: LinearLayout

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (!Session.isLoggedIn) {
            goLogin()
            return
        }
        setContentView(R.layout.activity_home)
        sizeTopBar(findViewById(R.id.topBar), 88f)
        sizeBottomBar(findViewById(R.id.tabBar), 116f)

        val requestTab = savedInstanceState?.getString("tab") ?: intent.getStringExtra("tab")
        activeTab = if (requestTab in listOf("submit", "download", "child", "me")) requestTab!!
        else Session.lastTab.takeIf { it in listOf("submit", "download", "child", "me") } ?: "submit"

        bindViews()
        setupTabs()
        setupSubmit()
        setupDownload()
        setupChildForm()
        setupMe()
        setupSheets()

        val cal = Calendar.getInstance()
        todayStr = formatDate(cal.time)
        val range = presetDates(7)
        beginDate = range.first
        endDate = range.second

        renderChips()
        renderDates()
        swipeRefresh.setColorSchemeColors(
            ContextCompat.getColor(this, R.color.ctb_blue),
            ContextCompat.getColor(this, R.color.ctb_blue_light)
        )
        swipeRefresh.setOnRefreshListener {
            loadChildren()
            if (activeTab == "me") loadProfile()
        }
        showTab(activeTab)
        loadChildren()
        if (activeTab == "me") loadProfile()
    }

    override fun onNewIntent(intent: Intent?) {
        super.onNewIntent(intent)
        if (intent == null) return
        setIntent(intent)
        val requestTab = intent.getStringExtra("tab")
        if (requestTab in listOf("submit", "download", "child", "me")) {
            activeTab = requestTab!!
            showTab(activeTab)
            if (activeTab == "me") loadProfile()
            if (activeTab == "child" && !childrenLoaded) loadChildren()
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putString("tab", activeTab)
    }

    private fun bindViews() {
        viewSubmit = findViewById(R.id.viewSubmit)
        viewDownload = findViewById(R.id.viewDownload)
        viewChild = findViewById(R.id.viewChild)
        viewMe = findViewById(R.id.viewMe)

        childPicker = findViewById(R.id.childPicker)
        classPicker = findViewById(R.id.classPicker)
        childHint = findViewById(R.id.childHint)
        mapState = findViewById(R.id.mapState)
        mapList = findViewById(R.id.mapList)
        mapPager = findViewById(R.id.mapPager)
        pagerPrev = findViewById(R.id.pagerPrev)
        pagerText = findViewById(R.id.pagerText)
        pagerNext = findViewById(R.id.pagerNext)

        dlChildPicker = findViewById(R.id.dlChildPicker)
        dlChildMeta = findViewById(R.id.dlChildMeta)
        dlChildHint = findViewById(R.id.dlChildHint)
        courseChips = findViewById(R.id.courseChips)
        rangeChips = findViewById(R.id.rangeChips)
        customRangeRow = findViewById(R.id.customRangeRow)
        beginDateText = findViewById(R.id.beginDateText)
        endDateText = findViewById(R.id.endDateText)
        downloadSummary = findViewById(R.id.downloadSummary)
        downloadBtn = findViewById(R.id.downloadBtn)

        childEmpty = findViewById(R.id.childEmpty)
        childListContainer = findViewById(R.id.childListContainer)
        childFormToggleHint = findViewById(R.id.childFormToggleHint)
        childFormContainer = findViewById(R.id.childFormContainer)
        childNameInput = findViewById(R.id.childNameInput)
        levelPicker = findViewById(R.id.levelPicker)
        genderPicker = findViewById(R.id.genderPicker)
        provincePicker = findViewById(R.id.provincePicker)
        cityPicker = findViewById(R.id.cityPicker)
        districtPicker = findViewById(R.id.districtPicker)
        childSchoolInput = findViewById(R.id.childSchoolInput)
        childSchoolTip = findViewById(R.id.childSchoolTip)
        childCardInput = findViewById(R.id.childCardInput)
        childResetBtn = findViewById(R.id.childResetBtn)
        childSubmitBtn = findViewById(R.id.childSubmitBtn)
        childSubmitWrap = findViewById(R.id.childSubmitWrap)
        childSubmitSpinner = findViewById(R.id.childSubmitSpinner)

        meAvatar = findViewById(R.id.meAvatar)
        meName = findViewById(R.id.meName)
        meRole = findViewById(R.id.meRole)
        meCode = findViewById(R.id.meCode)
        swipeRefresh = findViewById(R.id.swipeRefresh)

        tabSubmitIcon = findViewById(R.id.tabSubmitIcon)
        tabSubmitLabel = findViewById(R.id.tabSubmitLabel)
        tabDownloadIcon = findViewById(R.id.tabDownloadIcon)
        tabDownloadLabel = findViewById(R.id.tabDownloadLabel)
        tabChildIcon = findViewById(R.id.tabChildIcon)
        tabChildLabel = findViewById(R.id.tabChildLabel)
        tabMeIcon = findViewById(R.id.tabMeIcon)
        tabMeLabel = findViewById(R.id.tabMeLabel)

        applyMask = findViewById(R.id.applyMask)
        applySheet = findViewById(R.id.applySheet)
        applyTitle = findViewById(R.id.applyTitle)
        applyCodeInput = findViewById(R.id.applyCodeInput)
        applySubmitBtn = findViewById(R.id.applySubmitBtn)
        applySubmitWrap = findViewById(R.id.applySubmitWrap)
        applySubmitSpinner = findViewById(R.id.applySubmitSpinner)
        applyCancelBtn = findViewById(R.id.applyCancelBtn)
        joinedMask = findViewById(R.id.joinedMask)
        joinedTitle = findViewById(R.id.joinedTitle)
        joinedEmpty = findViewById(R.id.joinedEmpty)
        joinedListContainer = findViewById(R.id.joinedListContainer)
    }

    /* ────────────────────────── Tabs ────────────────────────── */

    private fun setupTabs() {
        findViewById<View>(R.id.tabSubmitItem).setOnClickListener { showTab("submit") }
        findViewById<View>(R.id.tabDownloadItem).setOnClickListener { showTab("download") }
        findViewById<View>(R.id.tabChildItem).setOnClickListener {
            showTab("child")
            if (!childrenLoaded) loadChildren()
        }
        findViewById<View>(R.id.tabMeItem).setOnClickListener {
            showTab("me")
            loadProfile()
        }
    }

    private fun showTab(tab: String) {
        activeTab = tab
        Session.lastTab = tab
        viewSubmit.showIf(tab == "submit")
        viewDownload.showIf(tab == "download")
        viewChild.showIf(tab == "child")
        viewMe.showIf(tab == "me")
        findViewById<ScrollView>(R.id.contentScroll).scrollTo(0, 0)
        renderTab(tabSubmitIcon, tabSubmitLabel, tab == "submit")
        renderTab(tabDownloadIcon, tabDownloadLabel, tab == "download")
        renderTab(tabChildIcon, tabChildLabel, tab == "child")
        renderTab(tabMeIcon, tabMeLabel, tab == "me")
    }

    private fun renderTab(icon: TextView, label: TextView, on: Boolean) {
        icon.setBackgroundResource(if (on) R.drawable.bg_tab_icon_on else R.drawable.bg_tab_icon)
        icon.setTextColor(if (on) Color.WHITE else 0xFF9AA3B2.toInt())
        label.setTextColor(if (on) ContextCompat.getColor(this, R.color.ctb_blue) else 0xFF9AA3B2.toInt())
        label.setTypeface(null, if (on) Typeface.BOLD else Typeface.NORMAL)
    }

    /* ────────────────────────── 孩子 / 映射 ────────────────────────── */

    private fun setupSubmit() {
        childPicker.setPickerStyle()
        childPicker.setOnClickListener {
            if (children.isEmpty()) return@setOnClickListener
            Sheets.pick(this, "选择孩子", children.map { "${it.name}（${it.code}）" }, childIndex) { index ->
                childIndex = index
                renderChildSelectors()
                val child = children.getOrNull(index) ?: return@pick
                mappings.clear()
                pageNum = 1
                pages = 1
                listError = ""
                renderMappings()
                loadChildContext(child)
                loadMappings(1, child.code)
            }
        }
        classPicker.setPickerStyle()
        classPicker.setOnClickListener {
            if (joinedClasses.isEmpty()) return@setOnClickListener
            Sheets.pick(this, "选择班级", joinedClasses.map { it.name }, classIndex) { index ->
                classIndex = index
                renderChildSelectors()
            }
        }
        findViewById<TextView>(R.id.manualCodeLink).setOnClickListener {
            val child = children.getOrNull(childIndex)
            val cls = joinedClasses.getOrNull(classIndex)
            val intent = Intent(this, ManualCodeActivity::class.java)
            if (child != null) intent.putExtra("childCode", child.code)
            if (cls != null) intent.putExtra("classCode", cls.code)
            startActivity(intent)
        }
        pagerPrev.setOnClickListener {
            if (pageNum > 1) loadMappings(pageNum - 1)
        }
        pagerNext.setOnClickListener {
            if (pageNum < pages) loadMappings(pageNum + 1)
        }
        renderChildSelectors()
        renderMappings()
    }

    private fun loadChildren() {
        Api.onBg({ Api.childList(Session.userCode) }, { res ->
            if (res.resultCode() != 2000) {
                childrenLoaded = true
                children.clear()
                listError = res.resultMsg().ifBlank { "孩子列表加载失败" }
                renderChildSelectors()
                renderMappings()
                renderChildList()
                return@onBg
            }
            children.clear()
            res.resultArray().forEach {
                children.add(
                    Child(
                        code = it.str("childCode"),
                        name = it.str("studentName"),
                        level = levelText(it.str("classLevel")),
                        className = it.str("className"),
                        classCode = it.str("classCode"),
                        schoolCode = it.str("schoolCode")
                    )
                )
            }
            childIndex = 0
            childrenLoaded = true
            listError = ""
            renderChildSelectors()
            renderChildList()
            val first = children.firstOrNull()
            if (first != null) {
                loadChildContext(first)
                loadMappings(1, first.code)
            } else {
                mappings.clear()
                joinedClasses.clear()
                classIndex = 0
                renderChildSelectors()
                renderMappings()
            }
        }, { err ->
            childrenLoaded = true
            children.clear()
            listError = err.message ?: "孩子列表加载失败"
            renderChildSelectors()
            renderMappings()
            renderChildList()
        })
    }

    private fun loadChildContext(child: Child) {
        Api.onBg({ Api.joinedClasses(child.code) }, { res ->
            joinedClasses.clear()
            if (res.resultCode() == 2000) {
                res.resultArray().forEach {
                    joinedClasses.add(
                        ClassInfo(
                            code = it.str("classCode"),
                            name = it.str("className"),
                            level = levelText(it.str("classLevel"))
                        )
                    )
                }
            }
            val matched = joinedClasses.indexOfFirst { it.code == child.classCode }
            classIndex = if (matched >= 0) matched else 0
            renderChildSelectors()
        }, {
            joinedClasses.clear()
            classIndex = 0
            renderChildSelectors()
        })
    }

    private fun loadMappings(page: Int, childCode: String? = null) {
        val target = childCode ?: children.getOrNull(childIndex)?.code ?: return
        listLoading = true
        listError = ""
        renderMappings()
        Api.onBg({ Api.surveyMappings(Session.userCode, target, page) }, { res ->
            listLoading = false
            val data = res.resultData()
            if (res.resultCode() == 2000 && data != null) {
                mappings.clear()
                data.optJSONArray("list")?.let { arr ->
                    for (i in 0 until arr.length()) {
                        val obj = arr.optJSONObject(i) ?: continue
                        mappings.add(
                            Mapping(
                                surveyId = obj.str("surveyId"),
                                title = obj.str("title"),
                                className = obj.str("className"),
                                itemCount = obj.intOr(
                                    "itemCount",
                                    obj.optJSONArray("items")?.length() ?: 0
                                ),
                                raw = obj
                            )
                        )
                    }
                }
                pageNum = data.intOr("pageNum", page).takeIf { it > 0 } ?: page
                pages = maxOf(1, data.intOr("pages", ((data.intOr("total", 0) + 9) / 10)))
                renderMappings()
            } else {
                mappings.clear()
                listError = res.resultMsg().ifBlank { "加载失败" }
                renderMappings()
            }
        }, { err ->
            listLoading = false
            mappings.clear()
            listError = err.message ?: "网络异常，请稍后重试"
            renderMappings()
        })
    }

    private fun renderChildSelectors() {
        val loaded = childrenLoaded
        childPicker.text = when {
            !loaded -> "加载中…"
            children.isEmpty() -> "请选择孩子"
            else -> children.getOrNull(childIndex)?.let { "${it.name}（${it.code}）" } ?: "请选择孩子"
        }
        childPicker.setTextColor(if (children.isEmpty()) 0xFFA9B3C1.toInt() else 0xFF1F2937.toInt())
        childPicker.alpha = if (children.isEmpty()) 0.6f else 1f

        classPicker.text = joinedClasses.getOrNull(classIndex)?.name ?: "未加入班级"
        classPicker.setTextColor(if (joinedClasses.isEmpty()) 0xFFA9B3C1.toInt() else 0xFF1F2937.toInt())
        classPicker.alpha = if (joinedClasses.isEmpty()) 0.6f else 1f

        childHint.showIf(loaded && children.isEmpty())

        val child = children.getOrNull(childIndex)
        dlChildPicker.text = when {
            !loaded -> "加载中…"
            child == null -> "请选择孩子"
            else -> "${child.name}（${child.code}）"
        }
        dlChildPicker.setTextColor(if (child == null) 0xFFA9B3C1.toInt() else 0xFF1F2937.toInt())
        dlChildMeta.showIf(child != null)
        dlChildMeta.text = "班级：${child?.className?.ifBlank { "暂未加入班级" } ?: ""}"
        dlChildHint.showIf(loaded && children.isEmpty())
        dlChildPicker.setOnClickListener {
            if (children.isEmpty()) return@setOnClickListener
            Sheets.pick(this, "选择孩子", children.map { "${it.name}（${it.code}）" }, childIndex) { index ->
                childIndex = index
                renderChildSelectors()
                loadChildContext(children[index])
            }
        }
    }

    private fun renderMappings() {
        mapList.removeAllViews()
        val hasChild = children.isNotEmpty()
        val showState = !hasChild || listLoading || listError.isNotEmpty() || mappings.isEmpty()
        mapState.showIf(showState)
        mapList.showIf(!showState)
        mapPager.showIf(!showState && pages > 1)

        val message = when {
            !childrenLoaded -> "加载中…"
            listError.isNotEmpty() -> listError
            !hasChild -> "还没有关联孩子，请先在「关联学生」里添加"
            listLoading -> "加载中…"
            mappings.isEmpty() -> "孩子所在班级还没有已发布的编码映射"
            else -> ""
        }
        mapState.text = message
        mapState.setTextColor(if (listError.isNotEmpty()) ContextCompat.getColor(this, R.color.ctb_danger) else 0xFF9CA3AF.toInt())
        mapState.showIf(message.isNotEmpty())

        if (!showState) {
            mappings.forEachIndexed { index, mapping ->
                if (index > 0) {
                    val divider = View(this)
                    divider.setBackgroundColor(0xFFF1F5F9.toInt())
                    mapList.addView(divider, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(2f)))
                }
                mapList.addView(buildMappingRow(mapping, index))
            }
            pagerText.text = "$pageNum / $pages"
            stylePager(pagerPrev, pageNum > 1)
            stylePager(pagerNext, pageNum < pages)
        }
        if (!listLoading) swipeRefresh.isRefreshing = false
    }

    private fun stylePager(view: TextView, enabled: Boolean) {
        view.isEnabled = enabled
        view.setBackgroundResource(if (enabled) R.drawable.bg_pill_soft else R.drawable.bg_tag_gray)
        view.setTextColor(if (enabled) ContextCompat.getColor(this, R.color.ctb_blue) else 0xFFC7D0DB.toInt())
    }

    private fun buildMappingRow(mapping: Mapping, index: Int): View {
        val row = LinearLayout(this)
        row.orientation = LinearLayout.HORIZONTAL
        row.gravity = Gravity.CENTER_VERTICAL
        val lp = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        lp.topMargin = if (index == 0) 0 else dp(24f)
        lp.bottomMargin = dp(24f)
        row.layoutParams = lp

        val main = LinearLayout(this)
        main.orientation = LinearLayout.VERTICAL
        row.addView(main, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))

        main.addView(textView(mapping.title.ifBlank { "未命名映射" }, 29f, 0xFF374151.toInt(), Typeface.BOLD))
        main.addView(textView("班级 ${mapping.className.ifBlank { "班级已删除" }}", 24f, 0xFF9CA3AF.toInt())
            .apply { setPadding(0, dp(8f), 0, 0) })
        main.addView(textView("共 ${mapping.itemCount} 道题", 24f, 0xFF9CA3AF.toInt())
            .apply { setPadding(0, dp(8f), 0, 0) })

        val go = TextView(this)
        go.text = "去提交"
        go.setTextSize(TypedValue.COMPLEX_UNIT_SP, 26f)
        go.setTextColor(ContextCompat.getColor(this, R.color.ctb_blue))
        go.setTypeface(null, Typeface.BOLD)
        go.gravity = Gravity.CENTER
        go.setPadding(dp(24f), dp(12f), dp(24f), dp(12f))
        go.setBackgroundResource(R.drawable.bg_pill_soft)
        val goLp = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        goLp.leftMargin = dp(16f)
        row.addView(go, goLp)

        fun open() {
            val child = children.getOrNull(childIndex) ?: return
            val pending = JSONObject(mapping.raw.toString())
            pending.put("childCode", child.code)
            Session.pendingMapping = pending.toString()
            val intent = Intent(this, SubmitDetailActivity::class.java)
            intent.putExtra("surveyId", mapping.surveyId)
            intent.putExtra("childCode", child.code)
            startActivity(intent)
        }
        row.setOnClickListener { open() }
        go.setOnClickListener { open() }
        return row
    }

    /* ────────────────────────── 下载 ────────────────────────── */

    private fun setupDownload() {
        downloadBtn.setOnClickListener { download() }
        beginDateText.setOnClickListener { pickBeginDate() }
        endDateText.setOnClickListener { pickBeginDate(true) }
        renderDates()
    }

    private fun renderChips() {
        courseChips.removeAllViews()
        COURSES.forEachIndexed { index, course ->
            val chip = buildChip(course.label, index == courseIndex)
            chip.setOnClickListener {
                courseIndex = index
                renderChips()
                renderDates()
            }
            courseChips.addView(chip)
        }
        rangeChips.removeAllViews()
        PRESETS.forEach { preset ->
            val days = preset.value.toInt()
            val chip = buildChip(preset.label, rangeDays == days)
            chip.setOnClickListener {
                rangeDays = days
                val range = presetDates(days)
                beginDate = range.first
                endDate = range.second
                renderChips()
                renderDates()
            }
            rangeChips.addView(chip)
        }
        val customChip = buildChip("自定义", rangeDays == CUSTOM_RANGE)
        customChip.setOnClickListener {
            if (rangeDays != CUSTOM_RANGE) {
                rangeDays = CUSTOM_RANGE
                if (beginDate.isBlank() || endDate.isBlank()) {
                    val range = presetDates(7)
                    beginDate = range.first
                    endDate = range.second
                }
            }
            renderChips()
            renderDates()
        }
        rangeChips.addView(customChip)
    }

    private fun buildChip(label: String, on: Boolean): TextView {
        val tv = TextView(this)
        tv.text = label
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 26f)
        tv.gravity = Gravity.CENTER
        tv.includeFontPadding = false
        tv.setPadding(dp(26f), 0, dp(26f), 0)
        tv.setBackgroundResource(if (on) R.drawable.bg_chip_on else R.drawable.bg_chip)
        tv.setTextColor(if (on) Color.WHITE else 0xFF374151.toInt())
        if (on) tv.setTypeface(null, Typeface.BOLD)
        val lp = ViewGroup.MarginLayoutParams(
            ViewGroup.LayoutParams.WRAP_CONTENT,
            dp(64f)
        )
        lp.rightMargin = dp(16f)
        lp.bottomMargin = dp(16f)
        tv.layoutParams = lp
        return tv
    }

    private fun renderDates() {
        customRangeRow.showIf(rangeDays == CUSTOM_RANGE)
        beginDateText.text = beginDate.ifBlank { "开始日期" }
        endDateText.text = endDate.ifBlank { "结束日期" }
        val rangeText = if (rangeDays == CUSTOM_RANGE) {
            "$beginDate 至 $endDate"
        } else if (rangeDays == 1) {
            "今天"
        } else {
            "近 $rangeDays 天"
        }
        downloadSummary.text = "${COURSES[courseIndex].label} · $rangeText"
    }

    private fun pickBeginDate(end: Boolean = false) {
        Sheets.pickDate(this, if (end) endDate else beginDate) { value ->
            if (end) endDate = value else beginDate = value
            renderDates()
        }
    }

    private fun diffDays(begin: String, end: String): Int {
        return try {
            val fmt = SimpleDateFormat("yyyy-MM-dd", Locale.CHINA)
            val b = fmt.parse(begin)?.time ?: return 0
            val e = fmt.parse(end)?.time ?: return 0
            Math.round((e - b) / 86400000.0).toInt()
        } catch (e: Exception) {
            0
        }
    }

    private fun validateDownload(): String {
        if (children.getOrNull(childIndex) == null) return "请先选择孩子"
        if (!COURSES.getOrNull(courseIndex).let { it != null }) return "请选择科目"
        if (beginDate.isBlank() || endDate.isBlank()) return "请选择完整的时间范围"
        if (endDate > todayStr) return "结束日期不能晚于今天"
        if (beginDate > endDate) return "开始日期不能晚于结束日期"
        if (diffDays(beginDate, endDate) > 30) return "时间跨度不能超过 30 天"
        return ""
    }

    private fun download() {
        if (downloading) return
        val invalid = validateDownload()
        if (invalid.isNotEmpty()) {
            toast(invalid)
            return
        }
        val child = children[childIndex]
        val course = COURSES[courseIndex]
        downloading = true
        downloadBtn.text = "正在整理错题…"
        downloadBtn.alpha = 0.6f
        downloadBtn.isEnabled = false

        Api.onBg({
            Api.downloadErrors(child.code, course.value, beginDate, endDate)
        }, { bytes ->
            finishDownloadState()
            val name = "习题记_${child.name}_${course.label}_${beginDate}_${endDate}"
                .replace(Regex("[\\\\/:*?\"<>|]"), "")
            val text = try {
                String(bytes, Charsets.UTF_8)
            } catch (e: Exception) {
                ""
            }
            try {
                val file = File(filesDir, "$name.md")
                file.writeBytes(bytes)
            } catch (e: Exception) {
                // 本地保存失败不影响复制
            }
            val clipboard = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            clipboard.setPrimaryClip(ClipData.newPlainText("习题记", text))
            toast("已下载并复制到剪贴板")
        }, { err ->
            finishDownloadState()
            toast(err.message ?: "下载失败，请稍后重试")
        })
    }

    private fun finishDownloadState() {
        downloading = false
        downloadBtn.text = "下载错题 MD 文件"
        downloadBtn.alpha = 1f
        downloadBtn.isEnabled = true
    }

    /* ────────────────────────── 关联学生 ────────────────────────── */

    private fun setupChildForm() {
        findViewById<TextView>(R.id.refreshChildren).setOnClickListener { loadChildren() }
        findViewById<View>(R.id.childFormToggle).setOnClickListener {
            childFormOpen = !childFormOpen
            childFormContainer.showIf(childFormOpen)
            childFormToggleHint.text = if (childFormOpen) "收起" else "展开"
        }
        levelPicker.setPickerStyle()
        genderPicker.setPickerStyle()
        provincePicker.setPickerStyle()
        cityPicker.setPickerStyle()
        districtPicker.setPickerStyle()

        levelPicker.setOnClickListener {
            Sheets.pick(this, "选择年级", LEVELS.map { it.label }, levelIndex) { index ->
                levelIndex = index
                levelPicker.text = LEVELS[index].label
            }
        }
        genderPicker.setOnClickListener {
            Sheets.pick(this, "选择性别", GENDERS.map { it.label }, genderIndex) { index ->
                genderIndex = index
                genderPicker.text = GENDERS[index].label
            }
        }
        provincePicker.setOnClickListener {
            Sheets.pick(this, "选择省份", listOf("山东省"), 0) { _ -> provincePicker.text = "山东省" }
        }
        cityPicker.setOnClickListener {
            Sheets.pick(this, "选择城市", listOf("临沂市"), 0) { _ -> cityPicker.text = "临沂市" }
        }
        districtPicker.setOnClickListener {
            Sheets.pick(this, "选择县区", DISTRICTS.map { it.label }, districtIndex) { index ->
                districtIndex = index
                districtPicker.text = DISTRICTS[index].label
            }
        }
        findViewById<TextView>(R.id.childSchoolHelp).apply {
            paintFlags = paintFlags or android.graphics.Paint.UNDERLINE_TEXT_FLAG
            setOnClickListener {
                showSchoolTip = !showSchoolTip
                childSchoolTip.showIf(showSchoolTip)
            }
        }
        childSchoolInput.onText { text ->
            val digits = text.filter { it.isDigit() }.take(6)
            if (digits != text) {
                childSchoolInput.setText(digits)
                childSchoolInput.setSelection(digits.length)
            }
        }
        childCardInput.onText { text ->
            val clean = text.take(18)
            if (clean != text) {
                childCardInput.setText(clean)
                childCardInput.setSelection(clean.length)
            }
        }
        childResetBtn.setOnClickListener { resetChildForm() }
        childSubmitWrap.setOnClickListener { submitChild() }
        levelPicker.text = LEVELS[levelIndex].label
        genderPicker.text = GENDERS[genderIndex].label
        provincePicker.text = "山东省"
        cityPicker.text = "临沂市"
        districtPicker.text = DISTRICTS[districtIndex].label
        renderChildList()
    }

    private fun resetChildForm() {
        childNameInput.setText("")
        levelIndex = 0
        genderIndex = 0
        districtIndex = 6
        childSchoolInput.setText("")
        childCardInput.setText("")
        childSchoolTip.hide()
        showSchoolTip = false
        levelPicker.text = LEVELS[levelIndex].label
        genderPicker.text = GENDERS[genderIndex].label
        districtPicker.text = DISTRICTS[districtIndex].label
    }

    private fun submitChild() {
        if (childSubmitting) return
        val name = childNameInput.text.toString().trim()
        if (name.length < 2 || name.length > 6) {
            toast("孩子姓名需 2~6 个字符")
            return
        }
        if (DISTRICTS.getOrNull(districtIndex) == null) {
            toast("请选择县区")
            return
        }
        val cardId = childCardInput.text.toString().trim()
        if (cardId.isNotEmpty() && !Regexes.CARD_ID.matches(cardId)) {
            toast("身份证号格式不正确")
            return
        }
        val schoolCode = childSchoolInput.text.toString().trim()
        if (!Regexes.SCHOOL.matches(schoolCode)) {
            toast("请填写学校代码（4~6 位数字）")
            return
        }

        val level = LEVELS[levelIndex].value
        val gender = GENDERS[genderIndex].value
        val country = DISTRICTS[districtIndex].value

        childSubmitting = true
        childSubmitBtn.text = "提交中…"
        childSubmitSpinner.showIf(true)
        childSubmitWrap.isEnabled = false
        childSubmitWrap.alpha = 0.6f
        childResetBtn.isEnabled = false

        Api.onBg({
            Api.addChild(
                userCode = Session.userCode,
                studentName = name,
                classLevel = level,
                province = "370000",
                city = "371300",
                country = country,
                gender = gender,
                cardId = cardId,
                schoolCode = schoolCode
            )
        }, { res ->
            childSubmitting = false
            childSubmitBtn.text = "关联"
            childSubmitSpinner.hide()
            childSubmitWrap.isEnabled = true
            childSubmitWrap.alpha = 1f
            childResetBtn.isEnabled = true
            if (res.resultCode() == 2000) {
                val code = if (res.opt("data") is String) res.optString("data") else ""
                toast("添加成功，孩子代码 $code")
                resetChildForm()
                childFormOpen = false
                childFormContainer.hide()
                childFormToggleHint.text = "展开"
                childrenLoaded = false
                loadChildren()
            } else {
                toast(res.resultMsg().ifBlank { "关联失败" })
            }
        }, { err ->
            childSubmitting = false
            childSubmitBtn.text = "关联"
            childSubmitSpinner.hide()
            childSubmitWrap.isEnabled = true
            childSubmitWrap.alpha = 1f
            childResetBtn.isEnabled = true
            toast(err.message ?: "网络异常，请稍后重试")
        })
    }

    private fun renderChildList() {
        childListContainer.removeAllViews()
        val showEmpty = !childrenLoaded || children.isEmpty()
        childEmpty.showIf(showEmpty)
        childEmpty.text = if (!childrenLoaded) "加载中…" else "还没关联孩子，在下方添加一个"
        if (children.isEmpty()) return
        children.forEachIndexed { index, child ->
            childListContainer.addView(buildChildCard(child, index))
        }
    }

    private fun buildChildCard(child: Child, index: Int): View {
        val card = LinearLayout(this)
        card.orientation = LinearLayout.VERTICAL
        card.setBackgroundResource(R.drawable.bg_child_item)
        card.setPadding(dp(28f), dp(24f), dp(28f), dp(24f))
        val lp = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        lp.bottomMargin = dp(20f)
        card.layoutParams = lp

        val top = LinearLayout(this)
        top.orientation = LinearLayout.HORIZONTAL
        top.gravity = Gravity.CENTER_VERTICAL
        val name = textView(child.name, 30f, 0xFF1F2937.toInt(), Typeface.BOLD)
        top.addView(name)
        val level = TextView(this)
        level.text = child.level
        level.setTextSize(TypedValue.COMPLEX_UNIT_SP, 22f)
        level.setTextColor(0xFF6366F1.toInt())
        level.setTypeface(null, Typeface.BOLD)
        level.setBackgroundResource(R.drawable.bg_tag_indigo)
        level.setPadding(dp(16f), dp(4f), dp(16f), dp(4f))
        top.addView(level, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { leftMargin = dp(16f) })
        top.addView(View(this), LinearLayout.LayoutParams(0, 1, 1f))
        card.addView(top)

        card.addView(textView("孩子代码 ${child.code}", 22f, 0xFF9CA3AF.toInt())
            .apply { setPadding(0, dp(10f), 0, 0) })
        card.addView(
            textView(
                if (child.className.isNotEmpty()) "当前班级：${child.className}" else "暂未加入班级",
                24f,
                if (child.className.isNotEmpty()) 0xFF6B7280.toInt() else 0xFFA9B3C1.toInt()
            ).apply { setPadding(0, dp(12f), 0, 0) }
        )

        val divider = View(this)
        divider.setBackgroundResource(R.drawable.bg_dashed_divider)
        val dlp = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(2f))
        dlp.topMargin = dp(20f)
        card.addView(divider, dlp)

        val ops = LinearLayout(this)
        ops.orientation = LinearLayout.HORIZONTAL
        val olp = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        olp.topMargin = dp(20f)
        card.addView(ops, olp)

        val joined = opButton("已加入班级", false)
        joined.setOnClickListener { openJoined(child) }
        ops.addView(joined, LinearLayout.LayoutParams(0, dp(64f), 1f).apply { rightMargin = dp(16f) })

        val apply = opButton("加入其它班级", true)
        apply.setOnClickListener { openApply(child) }
        ops.addView(apply, LinearLayout.LayoutParams(0, dp(64f), 1f))

        return card
    }

    private fun opButton(label: String, main: Boolean): TextView {
        val tv = TextView(this)
        tv.text = label
        tv.gravity = Gravity.CENTER
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 25f)
        tv.includeFontPadding = false
        if (main) {
            tv.setTextColor(ContextCompat.getColor(this, R.color.ctb_blue))
            tv.setBackgroundResource(R.drawable.bg_pill_soft)
            tv.setTypeface(null, Typeface.BOLD)
        } else {
            tv.setTextColor(0xFF475569.toInt())
            tv.setBackgroundResource(R.drawable.bg_btn_ghost_sm)
        }
        return tv
    }

    /* ────────────────────────── 我 ────────────────────────── */

    private fun setupMe() {
        findViewById<View>(R.id.menuProfile).setOnClickListener {
            startActivity(Intent(this, ProfileActivity::class.java))
        }
        findViewById<View>(R.id.menuAccount).setOnClickListener {
            startActivity(Intent(this, AccountSecurityActivity::class.java))
        }
        findViewById<View>(R.id.menuChildren).setOnClickListener {
            startActivity(Intent(this, ChildInfoActivity::class.java))
        }
        findViewById<View>(R.id.menuCamera).setOnClickListener {
            startActivity(Intent(this, MainActivity::class.java))
        }
        findViewById<View>(R.id.menuLocalSend).setOnClickListener {
            startActivity(Intent(this, LocalSendActivity::class.java))
        }
        findViewById<View>(R.id.menuAbout).setOnClickListener {
            startActivity(Intent(this, AboutActivity::class.java))
        }
        findViewById<View>(R.id.logoutBtn).setOnClickListener {
            Sheets.confirm(this, "退出登录", "确定退出当前账号吗？") {
                Session.clear()
                goLogin()
            }
        }
        val info = runCatching { JSONObject(Session.userInfo) }.getOrNull()
        val name = (info?.str("nickName").orEmpty().ifBlank { info?.str("realName").orEmpty() }).ifBlank {
            if (Session.userCode.isNotEmpty()) "用户 ${Session.userCode}" else "未登录"
        }
        meName.text = name
        meAvatar.text = name.take(1).uppercase().ifBlank { "未" }
        meCode.text = Session.userCode.ifBlank { "-" }
    }

    private fun loadProfile() {
        Api.onBg({ Api.accountInfo() }, { res ->
            if (res.resultCode() != 2000) return@onBg
            val info = res.resultData() ?: return@onBg
            val name = (info.str("nickName").ifBlank { info.str("realName") }).trim().ifBlank {
                val code = info.str("userCode")
                if (code.isNotEmpty()) "用户 $code" else "未登录"
            }
            val roles = info.optJSONArray("roles")
            val roleText = roleText(roles, info.str("confirm"))
            meName.text = name
            meAvatar.text = name.take(1).uppercase().ifBlank { "未" }
            meRole.text = roleText
            meCode.text = info.str("userCode").ifBlank { Session.userCode.ifBlank { "-" } }
            if (info.str("userCode").isNotEmpty()) Session.userCode = info.str("userCode")
        }, { })
    }

    private fun roleText(roles: JSONArray?, confirm: String): String {
        if (roles != null && roles.length() > 0) {
            val labels = mutableListOf<String>()
            for (i in 0 until roles.length()) {
                val role = roles.optString(i, "")
                labels.add(
                    when (role) {
                        "ROLE_PARENT" -> "家长"
                        "ROLE_TEACHER" -> "老师"
                        "ROLE_REVIEWER" -> "审核老师"
                        "ROLE_ADMIN" -> "管理员"
                        else -> role
                    }
                )
            }
            return labels.joinToString(" · ")
        }
        return if (confirm == "yes") "普通账号" else "待审核"
    }

    /* ────────────────────────── 弹层 ────────────────────────── */

    private fun setupSheets() {
        applyMask.setOnClickListener { closeApply() }
        applySheet.setOnClickListener { }
        findViewById<View>(R.id.applyClose).setOnClickListener { closeApply() }
        applyCancelBtn.setOnClickListener { closeApply() }
        applyCodeInput.onText { text ->
            val digits = text.filter { it.isDigit() }.take(7)
            if (digits != text) {
                applyCodeInput.setText(digits)
                applyCodeInput.setSelection(digits.length)
            }
        }
        applySubmitWrap.setOnClickListener { submitApply() }

        joinedMask.setOnClickListener { closeJoined() }
        joinedListContainer.setOnClickListener { }
        findViewById<View>(R.id.joinedClose).setOnClickListener { closeJoined() }
        findViewById<View>(R.id.joinedDoneBtn).setOnClickListener { closeJoined() }
    }

    private fun openApply(child: Child) {
        applyOpenChild = child
        applyTitle.text = "申请加入 · ${child.name}"
        applyCodeInput.setText("")
        applyMask.show()
        applyMask.alpha = 0f
        applyMask.animate().alpha(1f).setDuration(160).start()
        applySheet.translationY = dp(60f).toFloat()
        applySheet.animate().translationY(0f).setDuration(200).start()
    }

    private fun closeApply() {
        if (applySubmitting) return
        applyOpenChild = null
        applyMask.hide()
    }

    private fun submitApply() {
        val child = applyOpenChild ?: return
        if (applySubmitting) return
        val code = applyCodeInput.text.toString().trim()
        if (!Regex("^\\d{4,7}$").matches(code)) {
            toast("请输入 4~7 位数字班级代码")
            return
        }
        applySubmitting = true
        applySubmitBtn.text = "提交中…"
        applySubmitSpinner.showIf(true)
        applySubmitWrap.isEnabled = false
        applySubmitWrap.alpha = 0.6f
        applyCancelBtn.isEnabled = false
        applyCancelBtn.alpha = 0.6f
        applyCodeInput.isEnabled = false
        Api.onBg({
            Api.joinClass(code, child.code, child.schoolCode)
        }, { res ->
            applySubmitting = false
            applySubmitBtn.text = "提交申请"
            applySubmitSpinner.hide()
            applySubmitWrap.isEnabled = true
            applySubmitWrap.alpha = 1f
            applyCancelBtn.isEnabled = true
            applyCancelBtn.alpha = 1f
            applyCodeInput.isEnabled = true
            if (res.resultCode() == 2000) {
                closeApply()
                toast("已提交申请，等待老师审核")
                loadChildren()
            } else {
                toast(res.resultMsg().ifBlank { "提交失败" })
            }
        }, { err ->
            applySubmitting = false
            applySubmitBtn.text = "提交申请"
            applySubmitSpinner.hide()
            applySubmitWrap.isEnabled = true
            applySubmitWrap.alpha = 1f
            applyCancelBtn.isEnabled = true
            applyCancelBtn.alpha = 1f
            applyCodeInput.isEnabled = true
            toast(err.message ?: "网络异常，请稍后重试")
        })
    }

    private fun openJoined(child: Child) {
        joinedOpenChild = child
        joinedTitle.text = "已加入的班级 · ${child.name}"
        joinedEmpty.text = "正在加载…"
        joinedEmpty.show()
        joinedListContainer.removeAllViews()
        joinedMask.show()
        Api.onBg({ Api.joinedClasses(child.code) }, { res ->
            joinedListContainer.removeAllViews()
            val list = if (res.resultCode() == 2000) res.resultArray() else emptyList()
            if (list.isEmpty()) {
                joinedEmpty.text = "该孩子还没有已加入的班级"
                joinedEmpty.show()
            } else {
                joinedEmpty.hide()
                list.forEach { item ->
                    joinedListContainer.addView(buildJoinedRow(item.str("className"), item.str("classCode"), levelText(item.str("classLevel"))))
                }
            }
        }, {
            joinedEmpty.text = "该孩子还没有已加入的班级"
            joinedEmpty.show()
        })
    }

    private fun buildJoinedRow(name: String, code: String, level: String): View {
        val row = LinearLayout(this)
        row.orientation = LinearLayout.HORIZONTAL
        row.gravity = Gravity.CENTER_VERTICAL
        row.setBackgroundResource(R.drawable.bg_jclass)
        row.setPadding(dp(28f), dp(24f), dp(28f), dp(24f))
        val lp = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        lp.bottomMargin = dp(16f)
        row.layoutParams = lp

        val left = LinearLayout(this)
        left.orientation = LinearLayout.VERTICAL
        row.addView(left, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        left.addView(textView(name.ifBlank { "未命名班级" }, 28f, 0xFF1F2937.toInt(), Typeface.BOLD))
        left.addView(textView("班级代码 $code", 22f, 0xFF9CA3AF.toInt()).apply { setPadding(0, dp(6f), 0, 0) })

        val levelView = TextView(this)
        levelView.text = level
        levelView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 22f)
        levelView.setTextColor(0xFF6366F1.toInt())
        levelView.setTypeface(null, Typeface.BOLD)
        row.addView(levelView)
        return row
    }

    private fun closeJoined() {
        joinedOpenChild = null
        joinedMask.hide()
    }

    /* ────────────────────────── 工具 ────────────────────────── */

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

    private fun levelText(code: String): String {
        if (code.isBlank()) return "未填年级"
        return LEVELS.find { it.value == code }?.label ?: code
    }

    private fun formatDate(date: Date): String =
        SimpleDateFormat("yyyy-MM-dd", Locale.CHINA).format(date)

    private fun presetDates(days: Int): Pair<String, String> {
        val end = Calendar.getInstance()
        val begin = Calendar.getInstance()
        begin.add(Calendar.DAY_OF_MONTH, -(days - 1))
        return formatDate(begin.time) to formatDate(end.time)
    }

    override fun onBackPressed() {
        when {
            applyMask.visibility == View.VISIBLE -> closeApply()
            joinedMask.visibility == View.VISIBLE -> closeJoined()
            activeTab != "submit" -> showTab("submit")
            else -> moveTaskToBack(true)
        }
    }
}



