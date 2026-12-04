package org.teyoo.xitijiapp

import android.text.Editable
import android.text.TextWatcher
import android.view.View
import android.widget.EditText
import android.widget.TextView

fun View.show() { visibility = View.VISIBLE }
fun View.hide() { visibility = View.GONE }
fun View.showIf(condition: Boolean) { visibility = if (condition) View.VISIBLE else View.GONE }
fun View.enableIf(enabled: Boolean) {
    isEnabled = enabled
    alpha = if (enabled) 1f else 0.55f
}

fun EditText.onText(callback: (String) -> Unit) {
    addTextChangedListener(object : TextWatcher {
        override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
        override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) = Unit
        override fun afterTextChanged(s: Editable?) = callback(s?.toString().orEmpty())
    })
}

fun TextView.setPickerStyle() {
    setCompoundDrawablesRelativeWithIntrinsicBounds(0, 0, R.drawable.ic_chevron_down, 0)
    compoundDrawablePadding = 10
}

/** 数字 / 邮箱等正则工具。 */
object Regexes {
    val PHONE = Regex("^1[3-9]\\d{9}$")
    val PASSWD = Regex("^(?![0-9]+$)(?![a-zA-Z]+$)[0-9A-Za-z]{6,18}$")
    val EMAIL = Regex("^\\w+((.\\w+)|(-\\w+))@[A-Za-z0-9]+((.|-)[A-Za-z0-9]+).[A-Za-z0-9]+$")
    val SCHOOL = Regex("^\\d{4,6}$")
    val REGION = Regex("^\\d{6}$")
    val CARD_ID = Regex("^\\d{17}[\\dXx]$")
    val CODE_MA = Regex("^[0-9A-Za-z]{4}$")
    val EXERCISE = Regex("^[1-9]\\d{5,7}$")
}
