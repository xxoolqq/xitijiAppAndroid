package org.teyoo.xitijiapp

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

class AccountSecurityActivity : BaseActivity() {

    private data class SecItem(
        val key: String,
        val title: String,
        val desc: String,
        val placeholder: String,
        val numeric: Boolean,
        val password: Boolean,
        val maxLength: Int,
        val action: String
    )

    private lateinit var errorTip: TextView
    private lateinit var secList: LinearLayout
    private lateinit var tipContainer: LinearLayout

    private var info = JSONObject()
    private var items = listOf<SecItem>()
    private var editing = ""
    private var draft = ""
    private var saving = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (!Session.isLoggedIn) {
            goLogin()
            return
        }
        setContentView(R.layout.activity_account_security)
        sizeTopBar(findViewById(R.id.topBar), 108f)

        errorTip = findViewById(R.id.errorTip)
        secList = findViewById(R.id.secList)
        tipContainer = findViewById(R.id.tipContainer)

        findViewById<View>(R.id.backBtn).setOnClickListener { finish() }
        renderTips()
        loadInfo()
    }

    private fun loadInfo() {
        Api.onBg({ Api.accountInfo() }, { res ->
            if (res.resultCode() != 2000) {
                errorTip.text = res.resultMsg().ifBlank { "资料加载失败，请刷新重试" }
                errorTip.show()
                return@onBg
            }
            info = res.resultData() ?: JSONObject()
            errorTip.hide()
            items = buildItems(info)
            render()
        }, { err ->
            errorTip.text = err.message ?: "资料加载失败，请刷新重试"
            errorTip.show()
        })
    }

    private fun buildItems(info: JSONObject): List<SecItem> {
        val phone = info.str("phone")
        val email = info.str("email")
        return listOf(
            SecItem("passwd", "账户密码", "6~18 位，需同时包含数字和字母", "请输入新密码", false, true, 18, "修改"),
            SecItem(
                "phone", "手机",
                if (phone.isNotEmpty()) "当前 ${maskPhone(phone)}，可用于登录" else "未绑定手机号",
                "请输入 11 位手机号", true, false, 11, if (phone.isNotEmpty()) "换绑" else "绑定"
            ),
            SecItem("secretAnswer", "密保问题", "密保答案约定为手机号，用于找回密码", "请输入 11 位手机号", true, false, 11, "设置"),
            SecItem(
                "email", "邮箱",
                email.ifEmpty { "未绑定，可用于接收通知" },
                "name@example.com", false, false, 100, if (email.isNotEmpty()) "修改" else "绑定"
            )
        )
    }

    private fun render() {
        secList.removeAllViews()
        items.forEachIndexed { index, item ->
            if (index > 0) {
                val divider = View(this)
                divider.setBackgroundResource(R.drawable.bg_dashed_divider)
                secList.addView(
                    divider,
                    LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(2f))
                )
            }
            secList.addView(buildItemRow(item))
        }
    }

    private fun buildItemRow(item: SecItem): View {
        val row = LinearLayout(this)
        row.orientation = LinearLayout.HORIZONTAL
        row.gravity = Gravity.TOP
        row.setPadding(0, dp(28f), 0, dp(28f))

        val textWrap = LinearLayout(this)
        textWrap.orientation = LinearLayout.VERTICAL
        row.addView(
            textWrap,
            LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { rightMargin = dp(16f) }
        )

        val title = TextView(this)
        title.text = item.title
        title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 28f)
        title.setTextColor(0xFF1F2937.toInt())
        title.setTypeface(null, Typeface.BOLD)
        textWrap.addView(title)

        val desc = TextView(this)
        desc.text = item.desc
        desc.setTextSize(TypedValue.COMPLEX_UNIT_SP, 23f)
        desc.setTextColor(0xFF9CA3AF.toInt())
        desc.setLineSpacing(dp(3f).toFloat(), 1f)
        desc.setPadding(0, dp(6f), 0, 0)
        textWrap.addView(desc)

        if (editing == item.key) {
            val input = EditText(this)
            input.hint = item.placeholder
            input.setText(draft)
            input.setSelection(input.text.length)
            input.filters = arrayOf(android.text.InputFilter.LengthFilter(item.maxLength))
            input.setTextSize(TypedValue.COMPLEX_UNIT_SP, 28f)
            input.setTextColor(0xFF1F2937.toInt())
            input.setHintTextColor(0xFFB6BFCC.toInt())
            input.setBackgroundResource(R.drawable.bg_form_ctl)
            input.setPadding(dp(20f), 0, dp(20f), 0)
            input.includeFontPadding = false
            input.inputType = when {
                item.password -> InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
                item.numeric -> InputType.TYPE_CLASS_NUMBER
                else -> InputType.TYPE_CLASS_TEXT
            }
            input.isEnabled = !saving
            val lp = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(76f))
            lp.topMargin = dp(16f)
            textWrap.addView(input, lp)
            input.onText { value ->
                draft = when {
                    item.numeric -> value.filter { it.isDigit() }.take(11)
                    item.key == "passwd" -> value.take(18)
                    else -> value.take(100)
                }
                if (draft != value) {
                    input.setText(draft)
                    input.setSelection(draft.length)
                }
            }
        }

        val ops = LinearLayout(this)
        ops.orientation = LinearLayout.HORIZONTAL
        ops.gravity = Gravity.CENTER_VERTICAL
        ops.setPadding(0, dp(2f), 0, 0)
        row.addView(ops)

        if (editing == item.key) {
            if (saving) {
                val spinner = ProgressBar(this)
                spinner.indeterminateTintList =
                    android.content.res.ColorStateList.valueOf(ContextCompat.getColor(this, R.color.ctb_blue))
                ops.addView(
                    spinner,
                    LinearLayout.LayoutParams(dp(26f), dp(26f)).apply { rightMargin = dp(8f) }
                )
            }

            val saveBtn = TextView(this)
            saveBtn.text = if (saving) "保存中…" else "保存"
            saveBtn.gravity = Gravity.CENTER
            saveBtn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 25f)
            saveBtn.setTextColor(android.graphics.Color.WHITE)
            saveBtn.setBackgroundResource(R.drawable.bg_btn_primary_sm)
            saveBtn.setPadding(dp(22f), 0, dp(22f), 0)
            saveBtn.enableIf(!saving)
            saveBtn.setOnClickListener { save(item.key) }
            ops.addView(saveBtn, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(60f)))

            val cancelBtn = TextView(this)
            cancelBtn.text = "取消"
            cancelBtn.gravity = Gravity.CENTER
            cancelBtn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 25f)
            cancelBtn.setTextColor(0xFF4B5563.toInt())
            cancelBtn.setBackgroundResource(R.drawable.bg_btn_ghost_sm)
            cancelBtn.setPadding(dp(22f), 0, dp(22f), 0)
            cancelBtn.setOnClickListener { cancel() }
            ops.addView(
                cancelBtn,
                LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(60f)).apply { leftMargin = dp(12f) }
            )
        } else {
            val editBtn = TextView(this)
            editBtn.text = item.action
            editBtn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 26f)
            editBtn.setTextColor(ContextCompat.getColor(this, R.color.ctb_blue))
            editBtn.setOnClickListener { startEdit(item.key) }
            ops.addView(editBtn, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        }
        return row
    }

    private fun renderTips() {
        tipContainer.removeAllViews()
        val tips = listOf(
            "密码" to "6~18 位，需同时包含数字和字母，不要与其他网站共用。",
            "手机" to "手机号可用于登录，换绑后旧号码立即失效。",
            "密保" to "密保答案约定为 11 位手机号，用于找回密码。"
        )
        tips.forEachIndexed { index, (label, value) ->
            if (index > 0) {
                val divider = View(this)
                divider.setBackgroundResource(R.drawable.bg_dashed_divider)
                tipContainer.addView(divider, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(2f)))
            }
            val row = LinearLayout(this)
            row.orientation = LinearLayout.HORIZONTAL
            row.gravity = Gravity.CENTER_VERTICAL
            row.setPadding(0, dp(20f), 0, dp(20f))

            val dt = TextView(this)
            dt.text = label
            dt.setTextSize(TypedValue.COMPLEX_UNIT_SP, 26f)
            dt.setTextColor(0xFF6B7280.toInt())
            row.addView(dt, LinearLayout.LayoutParams(dp(152f), ViewGroup.LayoutParams.WRAP_CONTENT))

            val dd = TextView(this)
            dd.text = value
            dd.setTextSize(TypedValue.COMPLEX_UNIT_SP, 28f)
            dd.setTextColor(0xFF1F2937.toInt())
            dd.setLineSpacing(dp(4f).toFloat(), 1f)
            row.addView(dd, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))

            tipContainer.addView(row, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        }
    }

    private fun startEdit(key: String) {
        editing = key
        draft = ""
        render()
        // 自动聚焦在最后一个刚创建的输入框
        secList.post {
            findEditText(secList)?.requestFocus()
        }
    }

    private fun findEditText(group: ViewGroup): EditText? {
        for (i in 0 until group.childCount) {
            val child = group.getChildAt(i)
            if (child is EditText) return child
            if (child is ViewGroup) findEditText(child)?.let { return it }
        }
        return null
    }

    private fun cancel() {
        if (saving) return
        editing = ""
        draft = ""
        render()
    }

    private fun validate(key: String, value: String): String {
        return when (key) {
            "passwd" -> if (!Regexes.PASSWD.matches(value)) "密码需 6~18 位，且同时包含数字和字母" else ""
            "phone", "secretAnswer" -> if (!Regexes.PHONE.matches(value)) "请输入正确的 11 位手机号" else ""
            "email" -> when {
                value.isEmpty() -> "请输入邮箱"
                value.length < 6 || value.length > 100 -> "邮箱长度需为 6~100 个字符"
                !Regexes.EMAIL.matches(value) -> "邮箱格式有误"
                else -> ""
            }
            else -> ""
        }
    }

    private fun save(key: String) {
        if (saving) return
        val value = draft.trim()
        val message = validate(key, value)
        if (message.isNotEmpty()) {
            toast(message)
            return
        }
        saving = true
        render()
        Api.onBg({ Api.updateAccount(JSONObject().put(key, value)) }, { res ->
            saving = false
            if (res.resultCode() != 2000) {
                toast(res.resultMsg().ifBlank { "保存失败，请稍后重试" })
                render()
                return@onBg
            }
            if (key == "phone") info.put("phone", value)
            if (key == "email") info.put("email", value)
            editing = ""
            draft = ""
            items = buildItems(info)
            render()
            toast(if (key == "passwd") "密码已更新" else "已保存")
        }, { err ->
            saving = false
            toast(err.message ?: "保存失败，请稍后重试")
            render()
        })
    }

    private fun maskPhone(phone: String): String {
        if (phone.length != 11) return phone
        return phone.substring(0, 3) + "****" + phone.substring(7)
    }

    private fun dp(value: Float): Int = (value * resources.displayMetrics.density).toInt()
}

