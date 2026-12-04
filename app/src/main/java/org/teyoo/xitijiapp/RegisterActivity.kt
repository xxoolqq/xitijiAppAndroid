package org.teyoo.xitijiapp

import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.widget.EditText
import android.widget.ImageView
import android.widget.ProgressBar
import android.widget.TextView
import android.widget.Toast
import androidx.core.content.ContextCompat
import org.json.JSONObject

class RegisterActivity : BaseActivity() {

    private data class Option(val value: String, val label: String)

    private lateinit var phoneInput: EditText
    private lateinit var passwordInput: EditText
    private lateinit var passwdInput: EditText
    private lateinit var realNameInput: EditText
    private lateinit var mailInput: EditText
    private lateinit var schoolInput: EditText
    private lateinit var codeInput: EditText
    private lateinit var errorText: TextView
    private lateinit var submitBtn: TextView
    private lateinit var resetBtn: TextView
    private lateinit var submitWrap: android.view.View
    private lateinit var submitSpinner: ProgressBar
    private lateinit var schoolTip: TextView
    private lateinit var provincePicker: TextView
    private lateinit var cityPicker: TextView
    private lateinit var countryPicker: TextView
    private lateinit var captchaImage: ImageView
    private lateinit var radioParent: android.view.View
    private lateinit var radioTeacher: android.view.View

    private val provinces = mutableListOf<Option>()
    private val cities = mutableListOf<Option>()
    private val countries = mutableListOf<Option>()
    private var provinceIndex = 0
    private var cityIndex = 0
    private var countryIndex = 0
    private var userType = "teacher"
    private var uuid = ""
    private var loading = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_register)
        sizeTopBar(findViewById(R.id.topBar), 88f)

        phoneInput = findViewById(R.id.phoneInput)
        passwordInput = findViewById(R.id.passwordInput)
        passwdInput = findViewById(R.id.passwdInput)
        realNameInput = findViewById(R.id.realNameInput)
        mailInput = findViewById(R.id.mailInput)
        schoolInput = findViewById(R.id.schoolInput)
        codeInput = findViewById(R.id.codeInput)
        errorText = findViewById(R.id.errorText)
        submitBtn = findViewById(R.id.submitBtn)
        resetBtn = findViewById(R.id.resetBtn)
        submitWrap = findViewById(R.id.submitWrap)
        submitSpinner = findViewById(R.id.submitSpinner)
        schoolTip = findViewById(R.id.schoolTip)
        provincePicker = findViewById(R.id.provincePicker)
        cityPicker = findViewById(R.id.cityPicker)
        countryPicker = findViewById(R.id.countryPicker)
        captchaImage = findViewById(R.id.captchaImage)
        radioParent = findViewById(R.id.radioParent)
        radioTeacher = findViewById(R.id.radioTeacher)

        findViewById<TextView>(R.id.backBtn).setOnClickListener { finish() }
        findViewById<TextView>(R.id.goLogin).setOnClickListener { finish() }
        findViewById<TextView>(R.id.schoolHelp).apply {
            paintFlags = paintFlags or android.graphics.Paint.UNDERLINE_TEXT_FLAG
            setOnClickListener {
                schoolTip.visibility = if (schoolTip.visibility == android.view.View.VISIBLE)
                    android.view.View.GONE else android.view.View.VISIBLE
            }
        }
        findViewById<android.view.View>(R.id.typeParent).setOnClickListener {
            userType = "parent"; renderType()
        }
        findViewById<android.view.View>(R.id.typeTeacher).setOnClickListener {
            userType = "teacher"; renderType()
        }

        phoneInput.onText { text ->
            val digits = text.filter { it.isDigit() }.take(11)
            if (digits != text) { phoneInput.setText(digits); phoneInput.setSelection(digits.length) }
        }
        schoolInput.onText { text ->
            val digits = text.filter { it.isDigit() }.take(6)
            if (digits != text) { schoolInput.setText(digits); schoolInput.setSelection(digits.length) }
        }
        codeInput.onText { text ->
            val clean = text.filter { it.isLetterOrDigit() }.uppercase().take(4)
            if (clean != text) { codeInput.setText(clean); codeInput.setSelection(clean.length) }
        }

        provincePicker.setOnClickListener {
            if (provinces.isEmpty()) return@setOnClickListener
            Sheets.pick(this, "选择省份", provinces.map { it.label }, provinceIndex) { index ->
                provinceIndex = index
                cities.clear(); countries.clear()
                cityIndex = 0; countryIndex = 0
                renderPickers()
                loadCities(provinces[index].value)
            }
        }
        cityPicker.setOnClickListener {
            if (cities.isEmpty()) return@setOnClickListener
            Sheets.pick(this, "选择城市", cities.map { it.label }, cityIndex) { index ->
                cityIndex = index
                countries.clear(); countryIndex = 0
                renderPickers()
                loadCountries(cities[index].value)
            }
        }
        countryPicker.setOnClickListener {
            if (countries.isEmpty()) return@setOnClickListener
            Sheets.pick(this, "选择县区", countries.map { it.label }, countryIndex) { index ->
                countryIndex = index
                renderPickers()
            }
        }

        captchaImage.setOnClickListener { refreshCaptcha() }
        submitWrap.setOnClickListener { submit() }
        resetBtn.setOnClickListener { resetForm() }

        renderType()
        renderPickers()
        refreshCaptcha()
        loadProvinces()
    }

    private fun renderType() {
        radioParent.setBackgroundResource(
            if (userType == "parent") R.drawable.bg_radio_thick else R.drawable.bg_radio
        )
        radioTeacher.setBackgroundResource(
            if (userType == "teacher") R.drawable.bg_radio_thick else R.drawable.bg_radio
        )
    }

    private fun renderPickers() {
        val placeholder = ContextCompat.getColor(this, R.color.ctb_text_3)
        val normal = ContextCompat.getColor(this, R.color.ctb_text)

        if (provinces.isEmpty()) {
            provincePicker.text = "请选择"; provincePicker.setTextColor(placeholder)
        } else {
            provincePicker.text = provinces.getOrNull(provinceIndex)?.label ?: "请选择"
            provincePicker.setTextColor(normal)
        }
        if (cities.isEmpty()) {
            cityPicker.text = "请选择"; cityPicker.setTextColor(placeholder)
        } else {
            cityPicker.text = cities.getOrNull(cityIndex)?.label ?: "请选择"
            cityPicker.setTextColor(normal)
        }
        if (countries.isEmpty()) {
            countryPicker.text = "请选择"; countryPicker.setTextColor(placeholder)
        } else {
            countryPicker.text = countries.getOrNull(countryIndex)?.label ?: "请选择"
            countryPicker.setTextColor(normal)
        }
    }

    private fun refreshCaptcha() {
        uuid = Api.uuid16()
        codeInput.setText("")
        captchaImage.setImageDrawable(null)
        val url = Api.captchaUrl(uuid)
        Api.onBg({ Api.loadImage(url) }, { bitmap ->
            if (bitmap != null) captchaImage.setImageBitmap(bitmap)
        }, { })
    }

    private fun loadProvinces() {
        Api.onBg({ Api.provinces() }, { res ->
            provinces.clear()
            if (res.resultCode() == 2000) {
                res.resultArray().forEach {
                    provinces.add(Option(it.str("provinceCode"), it.str("provinceName")))
                }
            } else {
                errorText.text = "省份列表加载失败，请检查网络"
            }
            provinceIndex = 0
            renderPickers()
        }, {
            provinces.clear()
            errorText.text = "省份列表加载失败，请检查网络"
            renderPickers()
        })
    }

    private fun loadCities(provinceCode: String) {
        Api.onBg({ Api.cities(provinceCode) }, { res ->
            cities.clear()
            if (res.resultCode() == 2000) {
                res.resultArray().forEach {
                    cities.add(Option(it.str("cityCode"), it.str("cityName")))
                }
            }
            cityIndex = 0
            countries.clear(); countryIndex = 0
            renderPickers()
            cities.firstOrNull()?.let { loadCountries(it.value) }
        }, {
            cities.clear(); countries.clear(); cityIndex = 0; countryIndex = 0
            renderPickers()
        })
    }

    private fun loadCountries(cityCode: String) {
        Api.onBg({ Api.countries(cityCode) }, { res ->
            countries.clear()
            if (res.resultCode() == 2000) {
                res.resultArray().forEach {
                    countries.add(Option(it.str("countryCode"), it.str("countryName")))
                }
            }
            countryIndex = 0
            renderPickers()
        }, {
            countries.clear(); countryIndex = 0
            renderPickers()
        })
    }

    private fun resetForm() {
        phoneInput.setText("")
        passwordInput.setText("")
        passwdInput.setText("")
        realNameInput.setText("")
        mailInput.setText("")
        schoolInput.setText("")
        codeInput.setText("")
        errorText.text = ""
        userType = "teacher"
        renderType()
        cities.clear(); countries.clear()
        cityIndex = 0; countryIndex = 0
        schoolTip.visibility = android.view.View.GONE
        renderPickers()
        refreshCaptcha()
    }

    private fun selectedCodes(): Triple<String, String, String> =
        Triple(
            provinces.getOrNull(provinceIndex)?.value ?: "",
            cities.getOrNull(cityIndex)?.value ?: "",
            countries.getOrNull(countryIndex)?.value ?: ""
        )

    private fun validate(): String {
        if (!Regexes.PHONE.matches(phoneInput.text.toString().trim())) return "请输入正确的 11 位手机号"
        if (!Regexes.PASSWD.matches(passwordInput.text.toString())) return "密码需 6~18 位，且同时包含数字和字母"
        if (passwdInput.text.toString().isEmpty()) return "请再次输入密码"
        if (passwordInput.text.toString() != passwdInput.text.toString()) return "两次输入的密码不一致"
        val realName = realNameInput.text.toString().trim()
        if (realName.length < 2 || realName.length > 6) return "姓名需 2~6 个字符"
        val mail = mailInput.text.toString().trim()
        if (mail.length < 6 || mail.length > 100) return "邮箱长度需 6~100 个字符"
        if (!Regexes.EMAIL.matches(mail)) return "邮箱格式不正确"
        val (province, city, country) = selectedCodes()
        if (!Regexes.REGION.matches(province)) return "请选择省份"
        if (!Regexes.REGION.matches(city)) return "请选择城市"
        if (!Regexes.REGION.matches(country)) return "请选择县区"
        if (!Regexes.SCHOOL.matches(schoolInput.text.toString().trim())) return "学校代码需 4~6 位数字"
        if (!Regexes.CODE_MA.matches(codeInput.text.toString().trim())) return "请输入 4 位图形验证码"
        return ""
    }

    private fun submit() {
        if (loading) return
        errorText.text = ""
        val invalid = validate()
        if (invalid.isNotEmpty()) {
            errorText.text = invalid
            return
        }
        val (province, city, country) = selectedCodes()
        val body = JSONObject().apply {
            put("phone", phoneInput.text.toString().trim())
            put("passwd", passwordInput.text.toString())
            put("password", passwdInput.text.toString())
            put("realName", realNameInput.text.toString().trim())
            put("mail", mailInput.text.toString().trim())
            put("province", province)
            put("city", city)
            put("country", country)
            put("schoolCode", schoolInput.text.toString().trim())
            put("userType", userType)
            put("codeMa", codeInput.text.toString().trim())
            put("uuid", uuid)
        }

        setLoading(true)
        Api.onBg({ Api.register(body) }, { res ->
            setLoading(false)
            if (res.resultCode() == 2000) {
                val code = if (res.opt("data") is String) res.optString("data") else ""
                val msg = if (code.isNotEmpty()) "注册成功，用户代码 $code" else "注册成功"
                Toast.makeText(this, msg, Toast.LENGTH_LONG).show()
                Handler(Looper.getMainLooper()).postDelayed({ finish() }, 1300)
                return@onBg
            }
            errorText.text = res.resultMsg().ifBlank { "注册失败，请稍后重试" }
            refreshCaptcha()
        }, { err ->
            setLoading(false)
            errorText.text = err.message ?: "网络异常，请检查网络后重试"
            refreshCaptcha()
        })
    }

    private fun setLoading(value: Boolean) {
        loading = value
        submitBtn.text = if (value) "提交中…" else "提 交"
        submitSpinner.showIf(value)
        submitWrap.isEnabled = !value
        submitWrap.alpha = if (value) 0.62f else 1f
        submitWrap.elevation = if (value) 0f else 6f * resources.displayMetrics.density
        resetBtn.isEnabled = !value
        resetBtn.alpha = if (value) 0.62f else 1f
    }
}

