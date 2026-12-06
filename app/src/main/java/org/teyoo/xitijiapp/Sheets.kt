package org.teyoo.xitijiapp

import android.app.Dialog
import android.content.Context
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.NumberPicker
import android.widget.TextView
import androidx.core.content.ContextCompat
import java.util.Calendar

/** 与小程序 picker / showModal 对齐的底部弹层。 */
object Sheets {

    fun pick(
        context: Context,
        title: String,
        items: List<String>,
        selected: Int = -1,
        onPick: (Int) -> Unit
    ) {
        if (items.isEmpty()) return
        val dialog = bottomDialog(context, R.layout.dialog_picker)
        val titleView = dialog.findViewById<TextView>(R.id.sheetTitle)
        val listView = dialog.findViewById<LinearLayout>(R.id.sheetList)
        val scroll = dialog.findViewById<View>(R.id.sheetScroll)
        titleView.text = title

        val dm = context.resources.displayMetrics
        val itemHeight = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, 100f, dm).toInt()
        val maxHeight = (dm.heightPixels * 0.52f).toInt()
        scroll.layoutParams.height = minOf(maxHeight, items.size * itemHeight + itemHeight / 6)

        items.forEachIndexed { index, label ->
            val row = TextView(context)
            row.text = label
            row.textSize = 30f
            row.gravity = Gravity.CENTER_VERTICAL
            row.setPadding(
                TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, 36f, dm).toInt(), 0,
                TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, 36f, dm).toInt(), 0
            )
            row.isSingleLine = true
            row.ellipsize = TextUtils.TruncateAt.END
            row.layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, itemHeight
            )
            if (index == selected) {
                row.setTextColor(ContextCompat.getColor(context, R.color.ctb_blue))
                row.setTypeface(null, android.graphics.Typeface.BOLD)
                row.setBackgroundColor(Color.parseColor("#F5F9FF"))
            } else {
                row.setTextColor(ContextCompat.getColor(context, R.color.ctb_text))
            }
            row.setOnClickListener {
                dialog.dismiss()
                onPick(index)
            }
            listView.addView(row)
        }

        dialog.findViewById<View>(R.id.sheetCancel).setOnClickListener { dialog.dismiss() }
        dialog.show()
    }

    private val SUBJECTS = listOf(
        "数学", "语文", "英语",
        "物理", "化学", "生物",
        "政治", "历史", "地理",
        "其他"
    )

    /** 学科选择：三列宫格底部弹层。 */
    fun subject(context: Context, selected: String?, onPick: (String) -> Unit) {
        val dialog = bottomDialog(context, R.layout.dialog_subject)
        val grid = dialog.findViewById<LinearLayout>(R.id.subjectGrid)
        val dm = context.resources.displayMetrics
        fun dp(value: Float): Int =
            TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, value, dm).toInt()

        val gap = dp(6f)
        val tileHeight = dp(54f)
        SUBJECTS.chunked(3).forEach { rowItems ->
            val row = LinearLayout(context)
            row.orientation = LinearLayout.HORIZONTAL
            row.layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
            rowItems.forEach { label ->
                val tile = TextView(context)
                tile.text = label
                tile.gravity = Gravity.CENTER
                tile.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f)
                val isSelected = label == selected
                tile.setTextColor(
                    if (isSelected) ContextCompat.getColor(context, R.color.ctb_blue)
                    else Color.parseColor("#FF1F2937")
                )
                tile.setBackgroundResource(
                    if (isSelected) R.drawable.bg_subject_tile_selected
                    else R.drawable.bg_subject_tile
                )
                val lp = LinearLayout.LayoutParams(0, tileHeight, 1f)
                lp.setMargins(gap, gap, gap, gap)
                tile.layoutParams = lp
                tile.setOnClickListener {
                    dialog.dismiss()
                    onPick(label)
                }
                row.addView(tile)
            }
            repeat(3 - rowItems.size) {
                val spacer = View(context)
                val lp = LinearLayout.LayoutParams(0, tileHeight, 1f)
                lp.setMargins(gap, gap, gap, gap)
                spacer.layoutParams = lp
                row.addView(spacer)
            }
            grid.addView(row)
        }
        dialog.findViewById<View>(R.id.subjectClose).setOnClickListener { dialog.dismiss() }
        dialog.show()
    }

    fun confirm(        context: Context,
        title: String,
        message: String,
        confirmText: String = "确定",
        cancelText: String = "取消",
        onConfirm: () -> Unit
    ) {
        val dialog = Dialog(context)
        dialog.setContentView(R.layout.dialog_confirm)
        dialog.window?.apply {
            setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
            addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND)
            attributes = attributes.apply { dimAmount = 0.45f }
        }
        dialog.findViewById<TextView>(R.id.dlgTitle).text = title
        dialog.findViewById<TextView>(R.id.dlgMessage).text = message
        dialog.findViewById<TextView>(R.id.dlgConfirm).text = confirmText
        dialog.findViewById<TextView>(R.id.dlgCancel).text = cancelText
        dialog.findViewById<View>(R.id.dlgConfirm).setOnClickListener {
            dialog.dismiss()
            onConfirm()
        }
        dialog.findViewById<View>(R.id.dlgCancel).setOnClickListener { dialog.dismiss() }
        dialog.show()
        dialog.window?.setLayout(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.WRAP_CONTENT
        )
    }

    /** 年 / 月 / 日三列滚轮，返回 yyyy-MM-dd。 */
    fun pickDate(
        context: Context,
        value: String?,
        minYear: Int = 2000,
        maxToday: Boolean = true,
        onPick: (String) -> Unit
    ) {
        val dialog = bottomDialog(context, R.layout.dialog_date)
        val yearPicker = dialog.findViewById<NumberPicker>(R.id.pickYear)
        val monthPicker = dialog.findViewById<NumberPicker>(R.id.pickMonth)
        val dayPicker = dialog.findViewById<NumberPicker>(R.id.pickDay)
        val today = Calendar.getInstance()

        val yearStart = minYear
        val yearEnd = today.get(Calendar.YEAR)
        val years = (yearStart..yearEnd).toList()
        yearPicker.minValue = 0
        yearPicker.maxValue = years.size - 1
        yearPicker.displayedValues = years.map { "${it}年" }.toTypedArray()
        yearPicker.wrapSelectorWheel = false
        monthPicker.minValue = 0
        monthPicker.maxValue = 11
        monthPicker.displayedValues = (1..12).map { "${it}月" }.toTypedArray()
        monthPicker.wrapSelectorWheel = false
        dayPicker.wrapSelectorWheel = false

        val parsed = runCatching {
            val parts = (value ?: "").split("-")
            Triple(parts[0].toInt(), parts[1].toInt(), parts[2].toInt())
        }.getOrNull()
        var year = parsed?.first ?: today.get(Calendar.YEAR)
        var month = parsed?.second ?: (today.get(Calendar.MONTH) + 1)
        var day = parsed?.third ?: today.get(Calendar.DAY_OF_MONTH)
        if (year < yearStart || year > yearEnd) year = today.get(Calendar.YEAR)

        val daysInMonth = { y: Int, m: Int ->
            val cal = Calendar.getInstance()
            cal.set(y, m - 1, 1)
            cal.getActualMaximum(Calendar.DAY_OF_MONTH)
        }

        fun refreshDays() {
            val maxDay = daysInMonth(year, month)
            dayPicker.minValue = 0
            dayPicker.maxValue = maxDay - 1
            dayPicker.displayedValues = (1..maxDay).map { "${it}日" }.toTypedArray()
            if (day > maxDay) day = maxDay
            dayPicker.value = day - 1
        }

        yearPicker.value = year - yearStart
        monthPicker.value = month - 1
        refreshDays()
        dayPicker.value = day - 1

        yearPicker.setOnValueChangedListener { _, _, newVal -> year = years[newVal]; refreshDays() }
        monthPicker.setOnValueChangedListener { _, _, newVal -> month = newVal + 1; refreshDays() }
        dayPicker.setOnValueChangedListener { _, _, newVal -> day = newVal + 1 }

        dialog.setOnShowListener {
            listOf(yearPicker, monthPicker, dayPicker).forEach { stylePicker(context, it) }
        }
        dialog.findViewById<View>(R.id.dateCancel).setOnClickListener { dialog.dismiss() }
        dialog.findViewById<View>(R.id.dateConfirm).setOnClickListener {
            dialog.dismiss()
            onPick(String.format("%04d-%02d-%02d", year, month, day))
        }
        dialog.show()
    }

    private fun stylePicker(context: Context, picker: NumberPicker) {
        picker.descendantFocusability = NumberPicker.FOCUS_BLOCK_DESCENDANTS
        picker.post {
            val color = ContextCompat.getColor(context, R.color.ctb_text)
            fun walk(view: View) {
                if (view is TextView) {
                    view.setTextSize(TypedValue.COMPLEX_UNIT_SP, 30f)
                    view.setTextColor(color)
                }
                if (view is ViewGroup) {
                    for (i in 0 until view.childCount) walk(view.getChildAt(i))
                }
            }
            walk(picker)
        }
    }

    private fun bottomDialog(context: Context, layout: Int): Dialog {
        val dialog = Dialog(context)
        dialog.setContentView(LayoutInflater.from(context).inflate(layout, null))
        dialog.window?.apply {
            setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
            addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND)
            attributes = attributes.apply { dimAmount = 0.45f }
            setGravity(Gravity.BOTTOM)
        }
        dialog.setOnShowListener {
            dialog.window?.setLayout(
                WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.WRAP_CONTENT
            )
        }
        return dialog
    }
}
