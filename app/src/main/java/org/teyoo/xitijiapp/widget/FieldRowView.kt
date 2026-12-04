package org.teyoo.xitijiapp.widget

import android.content.Context
import android.text.InputType
import android.util.AttributeSet
import android.view.LayoutInflater
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import org.teyoo.xitijiapp.R
import org.teyoo.xitijiapp.enableIf
import org.teyoo.xitijiapp.hide
import org.teyoo.xitijiapp.setPickerStyle
import org.teyoo.xitijiapp.show
import org.teyoo.xitijiapp.showIf

/** 「个人信息」页的单行字段：展示 / 编辑 / 选择器三态。 */
class FieldRowView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : LinearLayout(context, attrs) {

    private val divider: android.view.View
    private val labelView: TextView
    private val valueText: TextView
    private val editText: EditText
    private val pickerText: TextView
    private val editBtn: TextView
    private val editOps: LinearLayout
    private val saveBtn: TextView
    private val saveSpinner: ProgressBar
    private val cancelBtn: TextView

    var onStartEdit: (() -> Unit)? = null
    var onSave: (() -> Unit)? = null
    var onCancel: (() -> Unit)? = null
    var onPick: (() -> Unit)? = null

    val draft: String
        get() = if (pickerText.visibility == android.view.View.VISIBLE) pickerText.text.toString()
        else editText.text.toString()

    init {
        orientation = VERTICAL
        LayoutInflater.from(context).inflate(R.layout.view_field_row, this, true)
        divider = findViewById(R.id.rowDivider)
        labelView = findViewById(R.id.rowLabel)
        valueText = findViewById(R.id.valueText)
        editText = findViewById(R.id.editText)
        pickerText = findViewById(R.id.pickerText)
        editBtn = findViewById(R.id.editBtn)
        editOps = findViewById(R.id.editOps)
        saveBtn = findViewById(R.id.saveBtn)
        saveSpinner = findViewById(R.id.saveSpinner)
        cancelBtn = findViewById(R.id.cancelBtn)

        pickerText.setPickerStyle()
        editBtn.setOnClickListener { onStartEdit?.invoke() }
        saveBtn.setOnClickListener { onSave?.invoke() }
        cancelBtn.setOnClickListener { onCancel?.invoke() }
        pickerText.setOnClickListener { onPick?.invoke() }
    }

    fun bind(label: String, value: String, mono: Boolean = false, editable: Boolean = true, showDivider: Boolean = true) {
        labelView.text = label
        divider.visibility = if (showDivider) VISIBLE else GONE
        valueText.text = if (value.isEmpty()) "未填写" else value
        valueText.setTextColor(
            if (value.isEmpty()) 0xFFA9B3C1.toInt() else 0xFF1F2937.toInt()
        )
        valueText.textSize = if (mono) 25f else 28f
        editBtn.visibility = if (editable) VISIBLE else GONE
        if (mono) {
            valueText.letterSpacing = 0.03f
        }
    }

    fun setNote(note: String) {
        editBtn.visibility = GONE
        editOps.visibility = GONE
        noteView().text = note
    }

    private fun noteView(): TextView {
        val existing = findViewById<TextView>(R.id.rowNote)
        if (existing != null) return existing
        val tv = TextView(context)
        tv.id = R.id.rowNote
        tv.textSize = 24f
        tv.setTextColor(0xFF9AA4B2.toInt())
        val ops = findViewById<LinearLayout>(R.id.opsWrap)
        ops.addView(tv)
        return tv
    }

    fun startEdit(value: String, hint: String, numeric: Boolean = false, picker: Boolean = false, pickerLabel: String = "") {
        valueText.hide()
        editBtn.hide()
        editOps.show()
        saveBtn.text = "保存"
        saveBtn.enableIf(true)
        cancelBtn.enableIf(true)
        if (picker) {
            editText.hide()
            pickerText.show()
            pickerText.text = if (pickerLabel.isNotEmpty()) pickerLabel else hint
            pickerText.setTextColor(
                if (pickerLabel.isNotEmpty()) 0xFF1F2937.toInt() else 0xFFB6BFCC.toInt()
            )
        } else {
            pickerText.hide()
            editText.show()
            editText.hint = hint
            editText.setText(value)
            editText.setSelection(editText.text.length)
            editText.inputType = if (numeric) InputType.TYPE_CLASS_NUMBER else InputType.TYPE_CLASS_TEXT
            editText.requestFocus()
        }
    }

    fun updatePicker(label: String, empty: Boolean = false) {
        pickerText.text = label
        pickerText.setTextColor(if (empty) 0xFFB6BFCC.toInt() else 0xFF1F2937.toInt())
    }

    fun setSaving(saving: Boolean) {
        saveBtn.text = if (saving) "保存中…" else "保存"
        saveSpinner.showIf(saving)
        saveBtn.enableIf(!saving)
        cancelBtn.enableIf(!saving)
        editText.isEnabled = !saving
    }

    fun endEdit() {
        valueText.show()
        editText.hide()
        pickerText.hide()
        editBtn.show()
        editOps.hide()
        editText.setText("")
        findViewById<TextView>(R.id.rowNote)?.let { (it.parent as? android.view.ViewGroup)?.removeView(it) }
    }

    fun setValueAfterSave(value: String, mono: Boolean = false) {
        valueText.text = if (value.isEmpty()) "未填写" else value
        valueText.setTextColor(if (value.isEmpty()) 0xFFA9B3C1.toInt() else 0xFF1F2937.toInt())
        valueText.textSize = if (mono) 25f else 28f
    }
}
