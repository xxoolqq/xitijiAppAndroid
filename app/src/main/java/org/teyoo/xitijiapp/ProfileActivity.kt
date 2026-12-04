package org.teyoo.xitijiapp

import android.graphics.Typeface
import android.os.Bundle
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.content.ContextCompat
import org.json.JSONArray
import org.json.JSONObject
import org.teyoo.xitijiapp.widget.FieldRowView

class ProfileActivity : BaseActivity() {

    private data class Option(val value: String, val label: String)

    private lateinit var heroAvatar: TextView
    private lateinit var heroName: TextView
    private lateinit var heroSub: TextView
    private lateinit var heroCode: TextView
    private lateinit var errorTip: TextView
    private lateinit var fieldContainer: LinearLayout
    private lateinit var infoContainer: LinearLayout

    private var info = JSONObject()
    private val provinces = mutableListOf<Option>()
    private val cities = mutableListOf<Option>()
    private val countries = mutableListOf<Option>()
    private var provinceIndex = 0
    private var cityIndex = 0
    private var countryIndex = 0

    private val rows = linkedMapOf<String, FieldRowView>()
    private var editing = ""
    private var pendingCode = ""
    private var saving = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (!Session.isLoggedIn) {
            goLogin()
            return
        }
        setContentView(R.layout.activity_profile)
        sizeTopBar(findViewById(R.id.topBar), 108f)

        heroAvatar = findViewById(R.id.heroAvatar)
        heroName = findViewById(R.id.heroName)
        heroSub = findViewById(R.id.heroSub)
        heroCode = findViewById(R.id.heroCode)
        errorTip = findViewById(R.id.errorTip)
        fieldContainer = findViewById(R.id.fieldContainer)
        infoContainer = findViewById(R.id.infoContainer)

        findViewById<View>(R.id.backBtn).setOnClickListener { finish() }

        buildFieldRows()
        loadProvinces()
        loadInfo()
    }

    private fun buildFieldRows() {
        fieldContainer.removeAllViews()
        rows.clear()
        val fields = listOf(
            Triple("realName", "真实姓名", "2~6 个字符"),
            Triple("nickName", "昵称", "2~20 个字符"),
            Triple("schoolCode", "学校代码", "4~6 位数字"),
            Triple("province", "所在省", "请选择省份"),
            Triple("city", "所在市", "请选择城市"),
            Triple("country", "所在县区", "请选择县区")
        )
        fields.forEachIndexed { index, (key, label, _) ->
            val row = FieldRowView(this)
            row.bind(label, "", mono = key == "schoolCode", editable = true, showDivider = index > 0)
            fieldContainer.addView(
                row,
                LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
            )
            rows[key] = row
            row.onStartEdit = { startEdit(key) }
            row.onSave = { save(key) }
            row.onCancel = { cancelEdit() }
            row.onPick = { pickRegion(key) }
        }
        val phoneRow = FieldRowView(this)
        phoneRow.bind("联系电话", "", mono = true, editable = false, showDivider = true)
        fieldContainer.addView(
            phoneRow,
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        )
        rows["phone"] = phoneRow
        phoneRow.setNote("换绑到「账户管理」")
    }

    private fun loadInfo() {
        Api.onBg({ Api.accountInfo() }, { res ->
            if (res.resultCode() != 2000) {
                showError(res.resultMsg().ifBlank { "资料加载失败，请下拉刷新重试" })
                return@onBg
            }
            info = res.resultData() ?: JSONObject()
            renderInfo()
            loadCities(info.str("province"), info.str("city"))
        }, { err ->
            showError(err.message ?: "资料加载失败，请下拉刷新重试")
        })
    }

    private fun showError(message: String) {
        errorTip.text = message
        errorTip.showIf(message.isNotEmpty())
    }

    private fun renderInfo() {
        val displayName = (info.str("nickName").ifBlank { info.str("realName") }).trim().ifBlank {
            if (info.str("userCode").isNotEmpty()) "用户 ${info.str("userCode")}" else ""
        }
        val roleText = roleText(info.optJSONArray("roles"))
        heroName.text = displayName.ifBlank { "未登录" }
        heroAvatar.text = displayName.take(1).uppercase().ifBlank { "未" }
        heroSub.text = roleText
        heroCode.text = info.str("userCode")

        rows["realName"]?.bind("真实姓名", info.str("realName"), editable = true, showDivider = false)
        rows["nickName"]?.bind("昵称", info.str("nickName"), editable = true, showDivider = true)
        rows["schoolCode"]?.bind("学校代码", info.str("schoolCode"), mono = true, editable = true, showDivider = true)
        rows["province"]?.bind("所在省", labelOf(provinces, info.str("province")), editable = true, showDivider = true)
        rows["city"]?.bind("所在市", labelOf(cities, info.str("city")), editable = true, showDivider = true)
        rows["country"]?.bind("所在县区", labelOf(countries, info.str("country")), editable = true, showDivider = true)
        rows["phone"]?.bind("联系电话", info.str("phone"), mono = true, editable = false, showDivider = true)
        rows["phone"]?.setNote("换绑到「账户管理」")
        renderAccountInfo()
    }

    private fun renderAccountInfo() {
        infoContainer.removeAllViews()
        val roles = info.optJSONArray("roles")
        val permissions = info.optJSONArray("permissions") ?: JSONArray()
        val canReview = (0 until permissions.length()).any { permissions.optString(it) == "exercise:review" }
        val vip = info.str("vip")
        val vipText = if (vip.isNotEmpty() && vip != "no") {
            val month = monthOf(info.str("vipExpired"))
            if (month.isNotEmpty()) "会员至 $month" else "会员"
        } else "普通用户"

        addInfoRow("用户代码", info.str("userCode").ifBlank { "—" }, mono = true, first = true)
        addInfoRow("审核状态", if (info.str("confirm") == "yes") "已通过" else "待审核",
            tagColor = if (info.str("confirm") == "yes") "green" else "amber")
        addInfoRow("身份", roleText(roles))
        addInfoRow("题库审核", if (canReview) "有权限" else "无权限",
            tagColor = if (canReview) "green" else "gray")
        addInfoRow("会员", vipText)
    }

    private fun addInfoRow(label: String, value: String, mono: Boolean = false, first: Boolean = false, tagColor: String? = null) {
        val row = LinearLayout(this)
        row.orientation = LinearLayout.HORIZONTAL
        row.gravity = Gravity.CENTER_VERTICAL
        row.setPadding(0, if (first) dp(8f) else dp(24f), 0, dp(24f))
        if (!first) {
            val divider = View(this)
            divider.setBackgroundResource(R.drawable.bg_dashed_divider)
            infoContainer.addView(divider, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(2f)))
        }
        val labelView = TextView(this)
        labelView.text = label
        labelView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 25f)
        labelView.setTextColor(0xFF8D99AD.toInt())
        row.addView(labelView, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))

        val valueView = TextView(this)
        valueView.text = value
        valueView.setTextSize(TypedValue.COMPLEX_UNIT_SP, if (mono) 25f else 28f)
        valueView.setTextColor(if (mono) 0xFF384251.toInt() else 0xFF1F2937.toInt())
        valueView.setTypeface(null, if (mono) Typeface.NORMAL else Typeface.BOLD)
        if (tagColor != null) {
            valueView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 23f)
            valueView.setPadding(dp(20f), dp(8f), dp(20f), dp(8f))
            valueView.setBackgroundResource(
                when (tagColor) {
                    "green" -> R.drawable.bg_tag_green
                    "amber" -> R.drawable.bg_tag_amber
                    else -> R.drawable.bg_tag_gray
                }
            )
            valueView.setTextColor(
                when (tagColor) {
                    "green" -> ContextCompat.getColor(this, R.color.ctb_green_text)
                    "amber" -> ContextCompat.getColor(this, R.color.ctb_amber)
                    else -> 0xFF6B7280.toInt()
                }
            )
        }
        row.addView(valueView)
        infoContainer.addView(row, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
    }

    /* ────────── 省份 / 城市 / 县区 ────────── */

    private fun loadProvinces() {
        Api.onBg({ Api.provinces() }, { res ->
            provinces.clear()
            if (res.resultCode() == 2000) {
                res.resultArray().forEach {
                    provinces.add(Option(it.str("provinceCode"), it.str("provinceName")))
                }
            }
            renderInfo()
            if (info.str("province").isNotEmpty()) loadCities(info.str("province"), info.str("city"))
        }, { })
    }

    private fun loadCities(provinceCode: String, cityCode: String) {
        if (provinceCode.isBlank()) {
            cities.clear()
            countries.clear()
            renderInfo()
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
            cityIndex = indexOfValue(cities, cityCode)
            renderInfo()
            if (cityCode.isNotEmpty()) loadCountries(cityCode)
        }, {
            cities.clear()
            withCurrent(cities, cityCode)
            cityIndex = indexOfValue(cities, cityCode)
            renderInfo()
        })
    }

    private fun loadCountries(cityCode: String) {
        if (cityCode.isBlank()) {
            countries.clear()
            renderInfo()
            return
        }
        Api.onBg({ Api.countries(cityCode) }, { res ->
            countries.clear()
            if (res.resultCode() == 2000) {
                res.resultArray().forEach {
                    countries.add(Option(it.str("countryCode"), it.str("countryName")))
                }
            }
            withCurrent(countries, info.str("country"))
            countryIndex = indexOfValue(countries, info.str("country"))
            renderInfo()
        }, {
            countries.clear()
            withCurrent(countries, info.str("country"))
            countryIndex = indexOfValue(countries, info.str("country"))
            renderInfo()
        })
    }

    private fun withCurrent(list: MutableList<Option>, code: String) {
        if (code.isBlank()) return
        if (list.none { it.value == code }) list.add(0, Option(code, code))
    }

    private fun labelOf(list: List<Option>, code: String): String {
        if (code.isBlank()) return ""
        return list.find { it.value == code }?.label ?: code
    }

    private fun indexOfValue(list: List<Option>, code: String): Int {
        val index = list.indexOfFirst { it.value == code }
        return if (index >= 0) index else 0
    }

    /* ────────── 编辑 / 保存 ────────── */

    private fun startEdit(key: String) {
        val row = rows[key] ?: return
        if (editing.isNotEmpty() && editing != key) {
            rows[editing]?.endEdit()
            val old = editing
            editing = ""
            renderSingleRow(old)
        }
        editing = key
        pendingCode = info.str(key)
        when (key) {
            "province" -> {
                provinceIndex = indexOfValue(provinces, pendingCode)
                row.startEdit(pendingCode, "请选择省份", picker = true, pickerLabel = labelOf(provinces, pendingCode))
            }
            "city" -> {
                cityIndex = indexOfValue(cities, pendingCode)
                row.startEdit(pendingCode, "请选择城市", picker = true, pickerLabel = labelOf(cities, pendingCode))
            }
            "country" -> {
                countryIndex = indexOfValue(countries, pendingCode)
                row.startEdit(pendingCode, "请选择县区", picker = true, pickerLabel = labelOf(countries, pendingCode))
            }
            "schoolCode" -> row.startEdit(pendingCode, "4~6 位数字", numeric = true)
            "nickName" -> row.startEdit(pendingCode, "2~20 个字符")
            else -> row.startEdit(pendingCode, "2~6 个字符")
        }
    }

    private fun renderSingleRow(key: String) {
        val value = info.str(key)
        rows[key]?.bind(
            when (key) {
                "realName" -> "真实姓名"
                "nickName" -> "昵称"
                "schoolCode" -> "学校代码"
                "province" -> "所在省"
                "city" -> "所在市"
                "country" -> "所在县区"
                else -> key
            },
            if (key in listOf("province", "city", "country")) {
                labelOf(
                    when (key) {
                        "province" -> provinces
                        "city" -> cities
                        else -> countries
                    },
                    value
                )
            } else value,
            mono = key == "schoolCode",
            editable = true,
            showDivider = key != "realName"
        )
    }

    private fun pickRegion(key: String) {
        val list = when (key) {
            "province" -> provinces
            "city" -> cities
            else -> countries
        }
        if (list.isEmpty()) return
        val index = when (key) {
            "province" -> provinceIndex
            "city" -> cityIndex
            else -> countryIndex
        }
        Sheets.pick(this, "选择", list.map { it.label }, index) { picked ->
            val option = list[picked]
            pendingCode = option.value
            rows[key]?.updatePicker(option.label)
            when (key) {
                "province" -> provinceIndex = picked
                "city" -> cityIndex = picked
                else -> countryIndex = picked
            }
        }
    }

    private fun cancelEdit() {
        if (saving) return
        val key = editing
        editing = ""
        pendingCode = ""
        if (key.isNotEmpty()) {
            rows[key]?.endEdit()
            renderSingleRow(key)
        }
    }

    private fun validate(key: String, value: String): String {
        return when (key) {
            "realName" -> if (value.length < 2 || value.length > 6) "真实姓名需为 2~6 个字符" else ""
            "nickName" -> if (value.isNotEmpty() && (value.length < 2 || value.length > 20)) "昵称需 2~20 个字符" else ""
            "schoolCode" -> if (value.isNotEmpty() && !Regexes.SCHOOL.matches(value)) "学校代码需 4~6 位数字" else ""
            "province", "city", "country" -> if (!Regex("^\\d{6}$").matches(value)) "请选择完整的省 / 市 / 区县" else ""
            else -> ""
        }
    }

    private fun save(key: String) {
        if (saving) return
        val row = rows[key] ?: return
        val value = if (key in listOf("province", "city", "country")) pendingCode else row.draft.trim()
        val message = validate(key, value)
        if (message.isNotEmpty()) {
            toast(message)
            return
        }
        saving = true
        row.setSaving(true)
        val body = JSONObject().put(key, value)
        Api.onBg({ Api.updateAccount(body) }, { res ->
            if (res.resultCode() != 2000) {
                toast(res.resultMsg().ifBlank { "保存失败，请稍后重试" })
                saving = false
                row.setSaving(false)
                return@onBg
            }
            info.put(key, value)
            editing = ""
            pendingCode = ""
            row.endEdit()
            renderSingleRow(key)
            saving = false
            when (key) {
                "province" -> {
                    info.put("city", "")
                    info.put("country", "")
                    loadCities(value, "")
                }
                "city" -> {
                    info.put("country", "")
                    loadCountries(value)
                }
                else -> renderInfo()
            }
            toast("已保存")
        }, { err ->
            saving = false
            row.setSaving(false)
            toast(err.message ?: "保存失败，请稍后重试")
        })
    }

    private fun monthOf(value: String): String {
        if (value.isBlank()) return ""
        val match = Regex("^(\\d{4})-(\\d{2})").find(value) ?: return ""
        return "${match.groupValues[1]}-${match.groupValues[2]}"
    }

    private fun roleText(roles: JSONArray?): String {
        if (roles == null || roles.length() == 0) return "普通账号"
        val labels = mutableListOf<String>()
        for (i in 0 until roles.length()) {
            labels.add(
                when (val role = roles.optString(i)) {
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

    private fun dp(value: Float): Int = (value * resources.displayMetrics.density).toInt()
}
