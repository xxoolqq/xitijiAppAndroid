package org.teyoo.xitijiapp

import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.text.InputType
import android.widget.EditText
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import androidx.core.content.ContextCompat

class LoginActivity : BaseActivity() {

    private lateinit var phoneInput: EditText
    private lateinit var pwdInput: EditText
    private lateinit var codeInput: EditText
    private lateinit var pwdToggle: TextView
    private lateinit var rememberBox: TextView
    private lateinit var rememberRow: LinearLayout
    private lateinit var captchaImage: ImageView
    private lateinit var errorText: TextView
    private lateinit var submitBtn: TextView
    private lateinit var submitWrap: android.view.View
    private lateinit var submitSpinner: ProgressBar

    private var uuid = ""
    private var showPwd = false
    private var remember = false
    private var loading = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Session.init(this)
        // 已登录则直接回到首页，避免最小化 / 进程被回收后重新打开时再次要求登录
        if (Session.isLoggedIn) {
            startActivity(Intent(this, HomeActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            })
            finish()
            return
        }
        setContentView(R.layout.activity_login)
        sizeTopBar(findViewById(R.id.topBar), 88f)

        phoneInput = findViewById(R.id.phoneInput)
        pwdInput = findViewById(R.id.pwdInput)
        codeInput = findViewById(R.id.codeInput)
        pwdToggle = findViewById(R.id.pwdToggle)
        rememberBox = findViewById(R.id.rememberBox)
        rememberRow = findViewById(R.id.rememberRow)
        captchaImage = findViewById(R.id.captchaImage)
        errorText = findViewById(R.id.errorText)
        submitBtn = findViewById(R.id.submitBtn)
        submitWrap = findViewById(R.id.submitWrap)
        submitSpinner = findViewById(R.id.submitSpinner)

        remember = Session.remember
        if (remember) {
            phoneInput.setText(Session.savedPhone)
            pwdInput.setText(Session.savedPasswd)
        }
        renderRemember()

        phoneInput.onText { text ->
            val digits = text.filter { it.isDigit() }.take(11)
            if (digits != text) {
                phoneInput.setText(digits)
                phoneInput.setSelection(digits.length)
            }
        }
        codeInput.onText { text ->
            val clean = text.filter { it.isLetterOrDigit() }.uppercase().take(4)
            if (clean != text) {
                codeInput.setText(clean)
                codeInput.setSelection(clean.length)
            }
        }

        pwdToggle.setOnClickListener {
            showPwd = !showPwd
            pwdInput.inputType = if (showPwd)
                InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD
            else
                InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
            pwdToggle.text = if (showPwd) "隐藏" else "显示"
            pwdInput.setSelection(pwdInput.text.length)
        }
        rememberRow.setOnClickListener {
            remember = !remember
            if (!remember) Session.clearRemembered()
            renderRemember()
        }
        captchaImage.setOnClickListener { refreshCaptcha() }
        submitWrap.setOnClickListener { submit() }
        findViewById<TextView>(R.id.goRegister).setOnClickListener {
            startActivity(Intent(this, RegisterActivity::class.java))
        }

        refreshCaptcha()
    }

    private fun renderRemember() {
        if (remember) {
            rememberBox.setBackgroundResource(R.drawable.bg_checkbox_on)
            rememberBox.text = "✓"
        } else {
            rememberBox.setBackgroundResource(R.drawable.bg_checkbox)
            rememberBox.text = ""
        }
    }

    private fun refreshCaptcha() {
        uuid = Api.uuid16()
        codeInput.setText("")
        captchaImage.setImageDrawable(null)
        val url = Api.captchaUrl(uuid)
        Api.onBg({ Api.loadImage(url) }, { bitmap ->
            if (bitmap != null) captchaImage.setImageBitmap(bitmap)
        }, { /* 图片加载失败保持占位 */ })
    }

    private fun submit() {
        if (loading) return
        val phone = phoneInput.text.toString().trim()
        val passwd = pwdInput.text.toString()
        val codeMa = codeInput.text.toString().trim()

        if (!Regexes.PHONE.matches(phone)) {
            errorText.text = "请输入正确的 11 位手机号"
            return
        }
        if (!Regexes.PASSWD.matches(passwd)) {
            errorText.text = "密码需 6-18 位，且同时包含数字和字母"
            return
        }
        if (!Regexes.CODE_MA.matches(codeMa)) {
            errorText.text = "请输入 4 位图形验证码"
            return
        }

        errorText.text = ""
        setLoading(true)
        Api.onBg({ Api.login(phone, passwd, codeMa, uuid) }, { res ->
            setLoading(false)
            val data = res.resultData()
            if (res.resultCode() == 2000 && data != null) {
                Session.saveLogin(data)
                if (remember) {
                    Session.remember = true
                    Session.savedPhone = phone
                    Session.savedPasswd = passwd
                } else {
                    Session.clearRemembered()
                }
                toast("登录成功")
                Handler(Looper.getMainLooper()).postDelayed({
                    val intent = Intent(this, HomeActivity::class.java)
                    intent.flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
                    startActivity(intent)
                    finish()
                }, 600)
                return@onBg
            }
            errorText.text = res.resultMsg().ifBlank { "登录失败，请稍后重试" }
            refreshCaptcha()
        }, { err ->
            setLoading(false)
            errorText.text = err.message ?: "网络异常，请检查网络后重试"
            refreshCaptcha()
        })
    }

    private fun setLoading(value: Boolean) {
        loading = value
        submitBtn.text = if (value) "登录中…" else "登 录"
        submitSpinner.showIf(value)
        submitWrap.isEnabled = !value
        submitWrap.alpha = if (value) 0.62f else 1f
        submitWrap.elevation = if (value) 0f else 6f * resources.displayMetrics.density
    }

    override fun onBackPressed() {
        // 登录页是入口，返回直接退到桌面
        moveTaskToBack(true)
    }
}
