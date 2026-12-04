package org.teyoo.xitijiapp

import android.graphics.Color
import android.graphics.Typeface
import android.os.Bundle
import android.text.InputType
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import androidx.core.content.ContextCompat
import org.json.JSONObject

class ChildInfoActivity : BaseActivity() {

    data class Option(val value: String, val label: String)
    private data class ChildRow(val code: String, val name: String, val level: String, val className: String)

    private lateinit var errorTip: TextView
    private lateinit var emptyText: TextView
    private lateinit var childrenContainer: LinearLayout

    private val children = mutableListOf<ChildRow>()
    private val provinces = mutableListOf<Option>()
    private val cities = mutableListOf<Option>()
    private val countries = mutableListOf<Option>()

    private var loading = true
    private var editing = ""
    private var detailLoading = false
    private var saving = false

    private val form = JSONObject()
    private var levelIndex = 0
    private var provinceIndex = 0
    private var cityIndex = 0
    private var countryIndex = 0
    private var oneIndex = 0
    private var sevenIndex = 0
    private var tenIndex = 0

    private var yearsOne = listOf<Option>()
    private var yearsSeven = listOf<Option>()
    private var yearsTen = listOf<Option>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (!Session.isLoggedIn) {
            goLogin()
            return
        }
        setContentView(R.layout.activity_child_info)
        sizeTopBar(findViewById(R.id.topBar), 108f)

        errorTip = findViewById(R.id.errorTip)
        emptyText = findViewById(R.id.emptyText)
        childrenContainer = findViewById(R.id.childrenContainer)

        findViewById<View>(R.id.backBtn).setOnClickListener { finish() }
        findViewById<TextView>(R.id.refreshBtn).setOnClickListener { loadChildren() }
        emptyText.setOnClickListener {
            val intent = android.content.Intent(this, HomeActivity::class.java)
            intent.putExtra("tab", "child")
            intent.flags = android.content.Intent.FLAG_ACTIVITY_CLEAR_TOP or
                android.content.Intent.FLAG_ACTIVITY_SINGLE_TOP
            startActivity(intent)
            finish()
        }

        yearsOne = monthOptions()
        yearsSeven = monthOptions()
        yearsTen = monthOptions()
        loadChildren()
        loadProvinces()
    }

    /* ────────── 数据 ────────── */

    private fun loadChildren() {
        loading = true
        render()
        Api.onBg({ Api.childList(Session.userCode) }, { res ->
            loading = false
            children.clear()
            if (res.resultCode() == 2000) {
                res.resultArray().forEach {
                    children.add(
                        ChildRow(
                            code = it.str("childCode"),
                            name = it.str("studentName"),
                            level = levelLabel(it.str("classLevel")),
                            className = it.str("className")
                        )
                    )
                }
                errorTip.hide()
            } else {
                errorTip.text = res.resultMsg().ifBlank { "孩子列表加载失败，请刷新重试" }
                errorTip.show()
            }
            render()
        }, { err ->
            loading = false
            children.clear()
            errorTip.text = err.message ?: "孩子列表加载失败，请刷新重试"
            errorTip.show()
            render()
        })
    }

    private fun loadProvinces() {
        Api.onBg({ Api.provinces() }, { res ->
            provinces.clear()
            if (res.resultCode() == 2000) {
                res.resultArray().forEach {
                    provinces.add(Option(it.str("provinceCode"), it.str("provinceName")))
                }
            }
        }, { })
    }

    private fun loadCities(provinceCode: String, cityCode: String, onChange: () -> Unit) {
        if (provinceCode.isBlank()) {
            cities.clear()
            countries.clear()
            cityIndex = 0
            countryIndex = 0
            onChange()
            return
        }
        Api.onBg({ Api.cities(provinceCode) }, { res ->
            cities.clear()
            if (res.resultCode() == 2000) {
                res.resultArray().forEach {
                    cities.add(Option(it.str("cityCode"), it.str("cityName")))
                }
            }
            withCurrent(cities, cityCode)
            cityIndex = indexOfCode(cities, cityCode)
            loadCountries(cityCode, onChange)
        }, {
            cities.clear()
            withCurrent(cities, cityCode)
            cityIndex = indexOfCode(cities, cityCode)
            onChange()
        })
    }

    private fun loadCountries(cityCode: String, onChange: () -> Unit) {
        if (cityCode.isBlank()) {
            countries.clear()
            countryIndex = 0
            onChange()
            return
        }
        Api.onBg({ Api.countries(cityCode) }, { res ->
            countries.clear()
            if (res.resultCode() == 2000) {
                res.resultArray().forEach {
                    countries.add(Option(it.str("countryCode"), it.str("countryName")))
                }
            }
            withCurrent(countries, form.str("country"))
            countryIndex = indexOfCode(countries, form.str("country"))
            onChange()
        }, {
            countries.clear()
            withCurrent(countries, form.str("country"))
            countryIndex = indexOfCode(countries, form.str("country"))
            onChange()
        })
    }

    /* ────────── 渲染 ────────── */

    private fun render() {
        childrenContainer.removeAllViews()
        emptyText.showIf(loading || children.isEmpty())
        emptyText.text = when {
            loading -> "加载中…"
            children.isEmpty() -> "还没有关联孩子\n点击这里前往「关联学生」添加"
            else -> ""
        }
        if (children.isEmpty()) return
        children.forEach { child ->
            childrenContainer.addView(
                buildChildCard(child),
                LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
                    .apply { bottomMargin = dp(24f) }
            )
        }
    }

    private fun buildChildCard(child: ChildRow): View {
        val card = LinearLayout(this)
        card.orientation = LinearLayout.VERTICAL
        card.setBackgroundResource(R.drawable.bg_child_card)
        card.setPadding(dp(28f), dp(28f), dp(28f), dp(28f))

        val head = LinearLayout(this)
        head.orientation = LinearLayout.HORIZONTAL
        head.gravity = Gravity.CENTER_VERTICAL
        val name = TextView(this)
        name.text = child.name
        name.setTextSize(TypedValue.COMPLEX_UNIT_SP, 30f)
        name.setTextColor(0xFF1F2937.toInt())
        name.setTypeface(null, Typeface.BOLD)
        head.addView(name, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))

        val headRight = LinearLayout(this)
        headRight.orientation = LinearLayout.HORIZONTAL
        headRight.gravity = Gravity.CENTER_VERTICAL
        head.addView(headRight)

        headRight.addView(tag("代码 ${child.code}", null))
        val edit = TextView(this)
        edit.text = if (editing == child.code) "收起" else "修改"
        edit.setTextSize(TypedValue.COMPLEX_UNIT_SP, 26f)
        edit.setTextColor(ContextCompat.getColor(this, R.color.ctb_blue))
        edit.setPadding(dp(16f), dp(8f), 0, dp(8f))
        headRight.addView(edit)
        edit.setOnClickListener {
            if (editing == child.code) {
                cancelEdit()
            } else {
                startEdit(child.code)
            }
        }
        card.addView(head)

        val meta = LinearLayout(this)
        meta.orientation = LinearLayout.HORIZONTAL
        meta.gravity = Gravity.CENTER_VERTICAL
        meta.setPadding(0, dp(16f), 0, 0)
        meta.addView(tag(child.level.ifBlank { "未设置年级" }, "gray"))
        if (child.className.isNotEmpty()) {
            meta.addView(
                tag(child.className, "gray"),
                LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply { leftMargin = dp(12f) }
            )
        }
        card.addView(meta)

        if (editing == child.code) {
            card.addView(buildDetailGrid())
        }
        return card
    }

    private fun buildDetailSection(): View {
        if (detailLoading) {
            val tv = TextView(this)
            tv.text = "读取中…"
            tv.gravity = Gravity.CENTER
            tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 26f)
            tv.setTextColor(0xFF9CA3AF.toInt())
            tv.setPadding(0, dp(40f), 0, dp(40f))
            return tv
        }
        val container = LinearLayout(this)
        container.orientation = LinearLayout.VERTICAL
        container.setPadding(0, dp(24f), 0, 0)

        container.addView(label("姓名"))
        val nameInput = EditText(this)
        nameInput.setText(form.str("studentName"))
        nameInput.hint = "请输入姓名"
        nameInput.filters = arrayOf(android.text.InputFilter.LengthFilter(6))
        nameInput.inputType = InputType.TYPE_CLASS_TEXT
        styleInput(nameInput)
        nameInput.onText {
            val text = it.take(6)
            if (text != it) {
                nameInput.setText(text)
                nameInput.setSelection(text.length)
            }
            form.put("studentName", text)
        }
        container.addView(nameInput)

        container.addView(label("年级"))
        container.addView(pickerView(levelLabel(form.str("classLevel")).ifBlank { "请选择" }) {
            Sheets.pick(this, "选择年级", LEVELS.map { it.label }, levelIndex) { index ->
                levelIndex = index
                form.put("classLevel", LEVELS[index].value)
                render()
            }
        })

        container.addView(label("性别"))
        val genderRow = LinearLayout(this)
        genderRow.orientation = LinearLayout.HORIZONTAL
        genderRow.gravity = Gravity.CENTER_VERTICAL
        GENDERS.forEach { option ->
            val item = LinearLayout(this)
            item.orientation = LinearLayout.HORIZONTAL
            item.gravity = Gravity.CENTER_VERTICAL
            val radio = View(this)
            radio.setBackgroundResource(
                if (form.str("gender").ifBlank { "male" } == option.value) R.drawable.bg_radio_on else R.drawable.bg_radio
            )
            item.addView(radio, LinearLayout.LayoutParams(dp(32f), dp(32f)).apply { rightMargin = dp(10f) })
            val text = TextView(this)
            text.text = option.label
            text.setTextSize(TypedValue.COMPLEX_UNIT_SP, 28f)
            text.setTextColor(0xFF374151.toInt())
            item.addView(text)
            item.setPadding(0, dp(10f), dp(36f), dp(10f))
            item.setOnClickListener {
                form.put("gender", option.value)
                render()
            }
            genderRow.addView(item)
        }
        container.addView(genderRow)
        container.addView(spacer())

        container.addView(label("所在省"))
        container.addView(pickerView(optionLabel(provinces, form.str("province"), "请选择")) {
            if (provinces.isEmpty()) return@pickerView
            Sheets.pick(this, "选择省份", provinces.map { it.label }, provinceIndex) { index ->
                provinceIndex = index
                form.put("province", provinces[index].value)
                form.put("city", "")
                form.put("country", "")
                loadCities(provinces[index].value, "") { render() }
            }
        })

        container.addView(label("所在市"))
        container.addView(pickerView(optionLabel(cities, form.str("city"), "请选择")) {
            if (cities.isEmpty()) return@pickerView
            Sheets.pick(this, "选择城市", cities.map { it.label }, cityIndex) { index ->
                cityIndex = index
                form.put("city", cities[index].value)
                form.put("country", "")
                loadCountries(cities[index].value) { render() }
            }
        })

        container.addView(label("所在县区"))
        container.addView(pickerView(optionLabel(countries, form.str("country"), "请选择")) {
            if (countries.isEmpty()) return@pickerView
            Sheets.pick(this, "选择县区", countries.map { it.label }, countryIndex) { index ->
                countryIndex = index
                form.put("country", countries[index].value)
                render()
            }
        })

        container.addView(label("学校代码"))
        val schoolInput = EditText(this)
        schoolInput.setText(form.str("schoolCode"))
        schoolInput.hint = "4-6 位数字"
        schoolInput.inputType = InputType.TYPE_CLASS_NUMBER
        schoolInput.filters = arrayOf(android.text.InputFilter.LengthFilter(6))
        styleInput(schoolInput)
        schoolInput.onText {
            val text = it.filter { c -> c.isDigit() }.take(6)
            if (text != it) {
                schoolInput.setText(text)
                schoolInput.setSelection(text.length)
            }
            form.put("schoolCode", text)
        }
        container.addView(schoolInput)

        container.addView(label("身份证号（选填）"))
        val cardInput = EditText(this)
        cardInput.setText(form.str("cardId"))
        cardInput.hint = "18 位身份证号"
        cardInput.filters = arrayOf(android.text.InputFilter.LengthFilter(18))
        styleInput(cardInput)
        cardInput.onText {
            val text = it.take(18)
            if (text != it) {
                cardInput.setText(text)
                cardInput.setSelection(text.length)
            }
            form.put("cardId", text)
        }
        container.addView(cardInput)

        container.addView(label("入一年级"))
        container.addView(pickerView(optionLabel(yearsOne, form.str("classOneTime"), "未填写")) {
            Sheets.pick(this, "选择年月", yearsOne.map { it.label }, oneIndex) { index ->
                oneIndex = index
                form.put("classOneTime", yearsOne[index].value)
                render()
            }
        })

        container.addView(label("入七年级"))
        container.addView(pickerView(optionLabel(yearsSeven, form.str("classSevenTime"), "未填写")) {
            Sheets.pick(this, "选择年月", yearsSeven.map { it.label }, sevenIndex) { index ->
                sevenIndex = index
                form.put("classSevenTime", yearsSeven[index].value)
                render()
            }
        })

        container.addView(label("入十年级"))
        container.addView(pickerView(optionLabel(yearsTen, form.str("classTenTime"), "未填写")) {
            Sheets.pick(this, "选择年月", yearsTen.map { it.label }, tenIndex) { index ->
                tenIndex = index
                form.put("classTenTime", yearsTen[index].value)
                render()
            }
        })

        val actions = LinearLayout(this)
        actions.orientation = LinearLayout.HORIZONTAL
        actions.setPadding(0, dp(16f), 0, 0)
        val saveBtn = TextView(this)
        saveBtn.text = if (saving) "保存中…" else "保存修改"
        saveBtn.gravity = Gravity.CENTER
        saveBtn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 30f)
        saveBtn.setTypeface(null, Typeface.BOLD)
        saveBtn.setTextColor(Color.WHITE)
        saveBtn.setBackgroundResource(R.drawable.bg_btn_blue)
        saveBtn.enableIf(!saving)
        saveBtn.setOnClickListener { save() }
        actions.addView(saveBtn, LinearLayout.LayoutParams(0, dp(92f), 1f).apply { rightMargin = dp(16f) })

        val cancelBtn = TextView(this)
        cancelBtn.text = "取消"
        cancelBtn.gravity = Gravity.CENTER
        cancelBtn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 30f)
        cancelBtn.setTextColor(0xFF374151.toInt())
        cancelBtn.setBackgroundResource(R.drawable.bg_btn_ghost)
        cancelBtn.setOnClickListener { cancelEdit() }
        actions.addView(cancelBtn, LinearLayout.LayoutParams(184.dp(), dp(92f)))

        container.addView(actions)
        return container
    }

    /* ────────── 孩子档案表单（两列栅格，对齐小程序 child-info） ────────── */

    private fun buildDetailGrid(): View {
        if (detailLoading) {
            val tv = TextView(this)
            tv.text = "读取中…"
            tv.gravity = Gravity.CENTER
            tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 26f)
            tv.setTextColor(0xFF9CA3AF.toInt())
            tv.setPadding(0, dp(40f), 0, dp(40f))
            return tv
        }
        val wrap = LinearLayout(this)
        wrap.orientation = LinearLayout.VERTICAL
        wrap.setPadding(0, dp(24f), 0, 0)

        fun cellLabel(text: String): TextView {
            val tv = TextView(this)
            tv.text = text
            tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 23f)
            tv.setTextColor(0xFF6B7280.toInt())
            tv.includeFontPadding = false
            tv.layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(10f) }
            return tv
        }

        fun cell(label: String, control: View): LinearLayout {
            val c = LinearLayout(this)
            c.orientation = LinearLayout.VERTICAL
            c.addView(cellLabel(label))
            c.addView(
                control,
                LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(76f))
            )
            return c
        }

        fun addRow(row: View, gap: Boolean = true) {
            wrap.addView(
                row,
                LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply { topMargin = if (gap) dp(20f) else 0 }
            )
        }

        fun twoColumns(left: View, right: View?): LinearLayout {
            val row = LinearLayout(this)
            row.orientation = LinearLayout.HORIZONTAL
            row.addView(left, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            if (right != null) {
                row.addView(
                    right,
                    LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
                        .apply { leftMargin = dp(24f) }
                )
            } else {
                row.addView(View(this), LinearLayout.LayoutParams(0, 1, 1f))
            }
            return row
        }

        // 姓名 / 年级
        val nameInput = EditText(this)
        nameInput.setText(form.str("studentName"))
        nameInput.hint = "请输入姓名"
        nameInput.filters = arrayOf(android.text.InputFilter.LengthFilter(6))
        nameInput.inputType = InputType.TYPE_CLASS_TEXT
        styleGridControl(nameInput)
        nameInput.onText {
            val text = it.take(6)
            if (text != it) {
                nameInput.setText(text)
                nameInput.setSelection(text.length)
            }
            form.put("studentName", text)
        }
        val levelPicker = gridPicker(levelLabel(form.str("classLevel")).ifBlank { "请选择" }) {
            Sheets.pick(this, "选择年级", LEVELS.map { it.label }, levelIndex) { index ->
                levelIndex = index
                form.put("classLevel", LEVELS[index].value)
                render()
            }
        }
        addRow(twoColumns(cell("姓名", nameInput), cell("年级", levelPicker)), gap = false)

        // 性别（整行）
        val genderCell = LinearLayout(this)
        genderCell.orientation = LinearLayout.VERTICAL
        genderCell.addView(cellLabel("性别"))
        val genderRow = LinearLayout(this)
        genderRow.orientation = LinearLayout.HORIZONTAL
        genderRow.gravity = Gravity.CENTER_VERTICAL
        GENDERS.forEach { option ->
            val item = LinearLayout(this)
            item.orientation = LinearLayout.HORIZONTAL
            item.gravity = Gravity.CENTER_VERTICAL
            val radio = View(this)
            radio.setBackgroundResource(
                if (form.str("gender").ifBlank { "male" } == option.value) R.drawable.bg_radio_on else R.drawable.bg_radio
            )
            item.addView(radio, LinearLayout.LayoutParams(dp(34f), dp(34f)).apply { rightMargin = dp(10f) })
            val text = TextView(this)
            text.text = option.label
            text.setTextSize(TypedValue.COMPLEX_UNIT_SP, 28f)
            text.setTextColor(0xFF1F2937.toInt())
            item.addView(text)
            item.setPadding(0, 0, dp(40f), 0)
            item.setOnClickListener {
                form.put("gender", option.value)
                render()
            }
            genderRow.addView(item)
        }
        genderCell.addView(
            genderRow,
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(76f))
        )
        addRow(genderCell)

        // 所在省 / 所在市
        val provincePicker = gridPicker(optionLabel(provinces, form.str("province"), "请选择")) {
            if (provinces.isEmpty()) return@gridPicker
            Sheets.pick(this, "选择省份", provinces.map { it.label }, provinceIndex) { index ->
                provinceIndex = index
                form.put("province", provinces[index].value)
                form.put("city", "")
                form.put("country", "")
                loadCities(provinces[index].value, "") { render() }
            }
        }
        val cityPicker = gridPicker(optionLabel(cities, form.str("city"), "请选择")) {
            if (cities.isEmpty()) return@gridPicker
            Sheets.pick(this, "选择城市", cities.map { it.label }, cityIndex) { index ->
                cityIndex = index
                form.put("city", cities[index].value)
                form.put("country", "")
                loadCountries(cities[index].value) { render() }
            }
        }
        addRow(twoColumns(cell("所在省", provincePicker), cell("所在市", cityPicker)))

        // 所在县区 / 学校代码
        val countryPicker = gridPicker(optionLabel(countries, form.str("country"), "请选择")) {
            if (countries.isEmpty()) return@gridPicker
            Sheets.pick(this, "选择县区", countries.map { it.label }, countryIndex) { index ->
                countryIndex = index
                form.put("country", countries[index].value)
                render()
            }
        }
        val schoolInput = EditText(this)
        schoolInput.setText(form.str("schoolCode"))
        schoolInput.hint = "4-6 位数字"
        schoolInput.inputType = InputType.TYPE_CLASS_NUMBER
        schoolInput.filters = arrayOf(android.text.InputFilter.LengthFilter(6))
        styleGridControl(schoolInput)
        schoolInput.onText {
            val text = it.filter { c -> c.isDigit() }.take(6)
            if (text != it) {
                schoolInput.setText(text)
                schoolInput.setSelection(text.length)
            }
            form.put("schoolCode", text)
        }
        addRow(twoColumns(cell("所在县区", countryPicker), cell("学校代码", schoolInput)))

        // 身份证号（整行）
        val cardInput = EditText(this)
        cardInput.setText(form.str("cardId"))
        cardInput.hint = "18 位身份证号"
        cardInput.filters = arrayOf(android.text.InputFilter.LengthFilter(18))
        styleGridControl(cardInput)
        cardInput.onText {
            val text = it.take(18)
            if (text != it) {
                cardInput.setText(text)
                cardInput.setSelection(text.length)
            }
            form.put("cardId", text)
        }
        addRow(cell("身份证号（选填）", cardInput))

        // 入一年级 / 入七年级
        val onePicker = gridPicker(optionLabel(yearsOne, form.str("classOneTime"), "未填写")) {
            Sheets.pick(this, "选择年月", yearsOne.map { it.label }, oneIndex) { index ->
                oneIndex = index
                form.put("classOneTime", yearsOne[index].value)
                render()
            }
        }
        val sevenPicker = gridPicker(optionLabel(yearsSeven, form.str("classSevenTime"), "未填写")) {
            Sheets.pick(this, "选择年月", yearsSeven.map { it.label }, sevenIndex) { index ->
                sevenIndex = index
                form.put("classSevenTime", yearsSeven[index].value)
                render()
            }
        }
        addRow(twoColumns(cell("入一年级", onePicker), cell("入七年级", sevenPicker)))

        // 入十年级
        val tenPicker = gridPicker(optionLabel(yearsTen, form.str("classTenTime"), "未填写")) {
            Sheets.pick(this, "选择年月", yearsTen.map { it.label }, tenIndex) { index ->
                tenIndex = index
                form.put("classTenTime", yearsTen[index].value)
                render()
            }
        }
        addRow(twoColumns(cell("入十年级", tenPicker), null))

        // 操作按钮
        val actions = LinearLayout(this)
        actions.orientation = LinearLayout.HORIZONTAL
        actions.gravity = Gravity.CENTER_VERTICAL

        val saveBox = LinearLayout(this)
        saveBox.orientation = LinearLayout.HORIZONTAL
        saveBox.gravity = Gravity.CENTER_VERTICAL
        saveBox.setBackgroundResource(R.drawable.bg_btn_blue)
        saveBox.setPadding(dp(30f), 0, dp(30f), 0)
        if (saving) {
            val spinner = ProgressBar(this)
            spinner.indeterminateTintList =
                android.content.res.ColorStateList.valueOf(Color.WHITE)
            saveBox.addView(
                spinner,
                LinearLayout.LayoutParams(dp(26f), dp(26f)).apply { rightMargin = dp(8f) }
            )
        }
        val saveLabel = TextView(this)
        saveLabel.text = if (saving) "保存中…" else "保存修改"
        saveLabel.setTextSize(TypedValue.COMPLEX_UNIT_SP, 26f)
        saveLabel.setTextColor(Color.WHITE)
        saveLabel.includeFontPadding = false
        saveBox.addView(saveLabel)
        saveBox.isEnabled = !saving
        saveBox.alpha = if (saving) 0.6f else 1f
        saveBox.setOnClickListener { save() }
        actions.addView(saveBox, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(68f)))

        val cancelBtn = TextView(this)
        cancelBtn.text = "取消"
        cancelBtn.gravity = Gravity.CENTER
        cancelBtn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 26f)
        cancelBtn.setTextColor(0xFF374151.toInt())
        cancelBtn.setBackgroundResource(R.drawable.bg_btn_ghost)
        cancelBtn.setPadding(dp(30f), 0, dp(30f), 0)
        cancelBtn.enableIf(!saving)
        cancelBtn.setOnClickListener { cancelEdit() }
        actions.addView(
            cancelBtn,
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(68f))
                .apply { leftMargin = dp(16f) }
        )
        addRow(actions)

        return wrap
    }

    private fun styleGridControl(input: EditText) {
        input.setTextSize(TypedValue.COMPLEX_UNIT_SP, 28f)
        input.setTextColor(0xFF1F2937.toInt())
        input.setHintTextColor(0xFFB6BFCC.toInt())
        input.setBackgroundResource(R.drawable.bg_form_ctl)
        input.setPadding(dp(20f), 0, dp(20f), 0)
        input.includeFontPadding = false
        input.isSingleLine = true
    }

    private fun gridPicker(text: String, onClick: () -> Unit): TextView {
        val tv = TextView(this)
        tv.text = text
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 28f)
        tv.setTextColor(0xFF1F2937.toInt())
        tv.setBackgroundResource(R.drawable.bg_form_ctl)
        tv.setCompoundDrawablesRelativeWithIntrinsicBounds(0, 0, R.drawable.ic_chevron_down, 0)
        tv.compoundDrawablePadding = dp(8f)
        tv.gravity = Gravity.CENTER_VERTICAL
        tv.setPadding(dp(20f), 0, dp(20f), 0)
        tv.ellipsize = android.text.TextUtils.TruncateAt.END
        tv.isSingleLine = true
        tv.setOnClickListener { onClick() }
        return tv
    }

    /* ────────── 编辑流程 ────────── */

    private fun startEdit(code: String) {
        editing = code
        detailLoading = true
        detailStarted = false
        render()
        Api.onBg({ Api.childDetail(code) }, { res ->
            val detail = res.resultData()
            if (res.resultCode() != 2000 || detail == null) {
                toast(res.resultMsg().ifBlank { "孩子资料加载失败" })
                editing = ""
                detailLoading = false
                render()
                return@onBg
            }
            fillForm(detail)
            detailLoading = false
            loadCities(detail.str("province"), detail.str("city")) { render() }
        }, { err ->
            toast(err.message ?: "孩子资料加载失败")
            editing = ""
            detailLoading = false
            render()
        })
    }

    private var detailStarted = false

    private fun fillForm(detail: JSONObject) {
        form.put("studentName", detail.str("studentName"))
        form.put("classLevel", detail.str("classLevel"))
        form.put("province", detail.str("province"))
        form.put("city", detail.str("city"))
        form.put("country", detail.str("country"))
        form.put("schoolCode", detail.str("schoolCode"))
        form.put("gender", if (detail.str("gender") == "female") "female" else "male")
        form.put("cardId", detail.str("cardId"))
        form.put("classOneTime", monthOf(detail.str("classOneTime")))
        form.put("classSevenTime", monthOf(detail.str("classSevenTime")))
        form.put("classTenTime", monthOf(detail.str("classTenTime")))

        levelIndex = LEVELS.indexOfFirst { it.value == form.str("classLevel") }.coerceAtLeast(0)
        provinceIndex = indexOfCode(provinces, form.str("province"))
        yearsOne = withCurrent(monthOptions(), form.str("classOneTime"))
        yearsSeven = withCurrent(monthOptions(), form.str("classSevenTime"))
        yearsTen = withCurrent(monthOptions(), form.str("classTenTime"))
        oneIndex = indexOfCode(yearsOne, form.str("classOneTime"))
        sevenIndex = indexOfCode(yearsSeven, form.str("classSevenTime"))
        tenIndex = indexOfCode(yearsTen, form.str("classTenTime"))
        detailStarted = true
    }

    private fun cancelEdit() {
        if (saving) return
        editing = ""
        detailStarted = false
        render()
    }

    private fun validate(): String {
        val name = form.str("studentName").trim()
        if (name.length < 2 || name.length > 6) return "孩子姓名需为 2~6 个字符"
        if (!Regex("^\\d{2}$").matches(form.str("classLevel"))) return "请选择年级"
        if (!Regex("^\\d{6}$").matches(form.str("province")) ||
            !Regex("^\\d{6}$").matches(form.str("city")) ||
            !Regex("^\\d{6}$").matches(form.str("country"))
        ) return "请选择完整的省 / 市 / 区县"
        val school = form.str("schoolCode").trim()
        if (school.isNotEmpty() && !Regexes.SCHOOL.matches(school)) return "学校代码需为 4~6 位数字"
        val card = form.str("cardId").trim()
        if (card.isNotEmpty() && !Regexes.CARD_ID.matches(card)) return "身份证号格式不正确"
        return ""
    }

    private fun save() {
        if (saving || editing.isEmpty()) return
        val message = validate()
        if (message.isNotEmpty()) {
            toast(message)
            return
        }
        saving = true
        render()
        val body = JSONObject().apply {
            put("childCode", editing)
            put("studentName", form.str("studentName").trim())
            put("classLevel", form.str("classLevel"))
            put("province", form.str("province"))
            put("city", form.str("city"))
            put("country", form.str("country"))
            put("gender", form.str("gender"))
            put("classOneTime", if (form.str("classOneTime").isNotEmpty()) "${form.str("classOneTime")}-01" else "")
            put("classSevenTime", if (form.str("classSevenTime").isNotEmpty()) "${form.str("classSevenTime")}-01" else "")
            put("classTenTime", if (form.str("classTenTime").isNotEmpty()) "${form.str("classTenTime")}-01" else "")
            put("schoolCode", form.str("schoolCode").trim())
            put("cardId", form.str("cardId").trim())
        }
        Api.onBg({ Api.updateChild(body) }, { res ->
            saving = false
            if (res.resultCode() != 2000) {
                toast(res.resultMsg().ifBlank { "保存失败，请稍后重试" })
                render()
                return@onBg
            }
            editing = ""
            toast("孩子资料已保存")
            loadChildren()
        }, { err ->
            saving = false
            toast(err.message ?: "保存失败，请稍后重试")
            render()
        })
    }

    /* ────────── 工具 ────────── */

    private fun tag(text: String, style: String?): TextView {
        val tv = TextView(this)
        tv.text = text
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 23f)
        tv.setTextColor(
            when (style) {
                "indigo" -> 0xFF4F6EF7.toInt()
                "gray" -> 0xFF7C8AA0.toInt()
                else -> 0xFF7C8AA0.toInt()
            }
        )
        tv.setTypeface(null, Typeface.BOLD)
        tv.setBackgroundResource(
            when (style) {
                "indigo" -> R.drawable.bg_tag_indigo
                "gray" -> R.drawable.bg_tag_gray
                else -> R.drawable.bg_tag_gray
            }
        )
        tv.setPadding(dp(16f), dp(4f), dp(16f), dp(4f))
        return tv
    }

    private fun label(text: String): TextView {
        val tv = TextView(this)
        tv.text = text
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 24f)
        tv.setTextColor(0xFF5B6472.toInt())
        tv.setTypeface(null, Typeface.BOLD)
        tv.setPadding(0, dp(20f), 0, dp(12f))
        return tv
    }

    private fun styleInput(input: EditText) {
        input.setTextSize(TypedValue.COMPLEX_UNIT_SP, 28f)
        input.setTextColor(0xFF1F2937.toInt())
        input.setHintTextColor(0xFFB6BFCC.toInt())
        input.setBackgroundResource(R.drawable.bg_form_ctl)
        input.setPadding(dp(24f), 0, dp(24f), 0)
        input.includeFontPadding = false
        input.minHeight = dp(92f)
        input.layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(92f))
            .apply { bottomMargin = dp(4f) }
    }

    private fun pickerView(text: String, onClick: () -> Unit): TextView {
        val tv = TextView(this)
        tv.text = text
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 28f)
        tv.setTextColor(0xFF1F2937.toInt())
        tv.setBackgroundResource(R.drawable.bg_form_ctl)
        tv.setCompoundDrawablesRelativeWithIntrinsicBounds(0, 0, R.drawable.ic_chevron_down, 0)
        tv.compoundDrawablePadding = dp(10f)
        tv.gravity = Gravity.CENTER_VERTICAL
        tv.setPadding(dp(24f), 0, dp(24f), 0)
        tv.ellipsize = android.text.TextUtils.TruncateAt.END
        tv.isSingleLine = true
        tv.layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(92f))
            .apply { bottomMargin = dp(4f) }
        tv.setOnClickListener { onClick() }
        return tv
    }

    private fun spacer(): View {
        val v = View(this)
        v.layoutParams = LinearLayout.LayoutParams(1, dp(8f))
        return v
    }

    private fun Int.dp(): Int = dp(this.toFloat())

    private fun dp(value: Float): Int = (value * resources.displayMetrics.density).toInt()

    private fun monthOptions(): List<Option> {
        val list = mutableListOf<Option>()
        val year = java.util.Calendar.getInstance().get(java.util.Calendar.YEAR)
        for (y in year downTo 2020) {
            for (m in 12 downTo 1) {
                val value = String.format("%04d-%02d", y, m)
                list.add(Option(value, "$y 年 $m 月"))
            }
        }
        return list
    }

    private fun withCurrent(list: List<Option>, code: String): List<Option> {
        if (code.isBlank()) return list
        if (list.any { it.value == code }) return list
        return listOf(Option(code, code)) + list
    }

    private fun withCurrent(list: MutableList<Option>, code: String) {
        if (code.isBlank()) return
        if (list.none { it.value == code }) list.add(0, Option(code, code))
    }

    private fun optionLabel(list: List<Option>, code: String, empty: String): String {
        if (code.isBlank()) return empty
        return list.find { it.value == code }?.label ?: code
    }

    private fun indexOfCode(list: List<Option>, code: String): Int {
        val index = list.indexOfFirst { it.value == code }
        return if (index >= 0) index else 0
    }

    private fun levelLabel(code: String): String {
        if (code.isBlank()) return ""
        return LEVELS.find { it.value == code }?.label ?: code
    }

    private fun monthOf(value: String): String {
        if (value.isBlank()) return ""
        val match = Regex("^(\\d{4})-(\\d{2})").find(value) ?: return ""
        return "${match.groupValues[1]}-${match.groupValues[2]}"
    }

    companion object {
        val LEVELS = listOf(
            Option("01", "一年级"), Option("02", "二年级"), Option("03", "三年级"),
            Option("04", "四年级"), Option("05", "五年级"), Option("06", "六年级"),
            Option("07", "七年级（初一）"), Option("08", "八年级（初二）"), Option("09", "九年级（初三）"),
            Option("10", "十年级（高一）"), Option("11", "十一年级（高二）"), Option("12", "十二年级（高三）")
        )
        val GENDERS = listOf(Option("male", "男"), Option("female", "女"))
    }
}



