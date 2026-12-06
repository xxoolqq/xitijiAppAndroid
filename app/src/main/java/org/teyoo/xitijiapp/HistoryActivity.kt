package org.teyoo.xitijiapp

import android.app.Dialog
import android.app.ProgressDialog
import android.content.ActivityNotFoundException
import android.content.ContentUris
import android.content.ContentValues
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.ColorDrawable
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.provider.DocumentsContract
import android.provider.MediaStore
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.PopupWindow
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.updatePadding
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import org.teyoo.xitijiapp.data.AppDatabase
import org.teyoo.xitijiapp.data.CaptureRecord
import org.teyoo.xitijiapp.export.DocxExporter
import java.io.ByteArrayOutputStream
import java.io.File
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors

/** 拍题历史：按日期分组、可折叠、可按时间/学科/方式筛选。 */
class HistoryActivity : AppCompatActivity() {

    private lateinit var historyList: LinearLayout
    private lateinit var emptyText: TextView
    private lateinit var footerText: TextView
    private lateinit var filterRow: View
    private lateinit var timeFilter: TextView
    private lateinit var subjectFilter: TextView
    private lateinit var navWrongIcon: ImageView
    private lateinit var navWrongLabel: TextView
    private lateinit var navHistoryIcon: ImageView
    private lateinit var navHistoryLabel: TextView

    private val io: ExecutorService = Executors.newFixedThreadPool(3)
    private val records = mutableListOf<CaptureRecord>()
    private val expanded = mutableSetOf<String>()

    private val dateFmt = SimpleDateFormat("M月d日", Locale.CHINA)
    private val timeFmt = SimpleDateFormat("HH:mm", Locale.CHINA)
    private val keyFmt = SimpleDateFormat("yyyy-MM-dd", Locale.CHINA)

    private var currentTab = "history"
    private var timeRange = 0
    private var subjectFilterValue = ""
    private var currentDeleteButton: View? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        App.restoreNativeDensity(this)
        setContentView(R.layout.activity_history)
        window.statusBarColor = Color.WHITE
        window.navigationBarColor = Color.WHITE
        WindowCompat.getInsetsController(window, window.decorView).apply {
            isAppearanceLightStatusBars = true
            isAppearanceLightNavigationBars = true
        }

        val topBar = findViewById<View>(R.id.topBar)
        val baseTop = topBar.paddingTop
        ViewCompat.setOnApplyWindowInsetsListener(topBar) { v, insets ->
            val status = insets.getInsets(WindowInsetsCompat.Type.statusBars()).top
            v.updatePadding(top = baseTop + status)
            insets
        }
        ViewCompat.requestApplyInsets(topBar)

        val bottomNav = findViewById<View>(R.id.bottomNav)
        val baseBottom = bottomNav.paddingBottom
        ViewCompat.setOnApplyWindowInsetsListener(bottomNav) { v, insets ->
            val nav = insets.getInsets(WindowInsetsCompat.Type.navigationBars()).bottom
            v.updatePadding(bottom = baseBottom + nav)
            insets
        }
        ViewCompat.requestApplyInsets(bottomNav)

        historyList = findViewById(R.id.historyList)
        emptyText = findViewById(R.id.emptyText)
        footerText = findViewById(R.id.footerText)
        filterRow = findViewById(R.id.filterRow)
        timeFilter = findViewById(R.id.timeFilter)
        subjectFilter = findViewById(R.id.subjectFilter)
        navWrongIcon = findViewById(R.id.navWrongIcon)
        navWrongLabel = findViewById(R.id.navWrongLabel)
        navHistoryIcon = findViewById(R.id.navHistoryIcon)
        navHistoryLabel = findViewById(R.id.navHistoryLabel)

        findViewById<View>(R.id.closeBtn).setOnClickListener { finish() }
        findViewById<View>(R.id.clearBtn).setOnClickListener { confirmClear() }
        timeFilter.setOnClickListener { pickTime() }
        subjectFilter.setOnClickListener { pickSubject() }
        findViewById<View>(R.id.navWrong).setOnClickListener { switchTab("history") }
        findViewById<View>(R.id.navHistory).setOnClickListener { showExportMenu() }

        switchTab("history")
        loadRecords()
    }

    override fun onDestroy() {
        super.onDestroy()
        io.shutdown()
    }

    private fun loadRecords() {
        io.execute {
            val list = try {
                AppDatabase.get(this).captureRecordDao().getAll()
            } catch (e: Exception) {
                emptyList()
            }
            runOnUiThread {
                records.clear()
                records.addAll(list)
                render()
            }
        }
    }

    private fun filteredRecords(): List<CaptureRecord> {
        val now = System.currentTimeMillis()
        val startToday = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
        val threshold = when (timeRange) {
            1 -> startToday
            7 -> now - 7L * 24 * 60 * 60 * 1000
            30 -> now - 30L * 24 * 60 * 60 * 1000
            180 -> now - 180L * 24 * 60 * 60 * 1000
            else -> Long.MIN_VALUE
        }
        return records.filter { record ->
            record.createdAt >= threshold &&
                (subjectFilterValue.isEmpty() || record.subject == subjectFilterValue)
        }
    }

    private fun render() {
        currentDeleteButton = null
        historyList.removeAllViews()
        if (currentTab == "wrong") {
            filterRow.visibility = View.GONE
            historyList.visibility = View.GONE
            footerText.visibility = View.GONE
            emptyText.visibility = View.VISIBLE
            emptyText.text = "暂无错题记录"
            return
        }

        filterRow.visibility = View.VISIBLE
        val list = filteredRecords()
        if (list.isEmpty()) {
            historyList.visibility = View.GONE
            emptyText.visibility = View.VISIBLE
            emptyText.text = if (records.isEmpty()) "暂无错题记录" else "没有符合筛选条件的记录"
            footerText.visibility = View.GONE
            return
        }

        historyList.visibility = View.VISIBLE
        emptyText.visibility = View.GONE
        footerText.visibility = View.VISIBLE

        val groups = LinkedHashMap<String, MutableList<CaptureRecord>>()
        list.forEach { record ->
            val key = keyFmt.format(Date(record.createdAt))
            groups.getOrPut(key) { mutableListOf() }.add(record)
        }
        groups.forEach { (key, group) -> addGroup(key, group) }
    }

    private fun addGroup(key: String, group: List<CaptureRecord>) {
        val header = LayoutInflater.from(this)
            .inflate(R.layout.item_history_group_header, historyList, false)
        val date = header.findViewById<TextView>(R.id.groupDate)
        val count = header.findViewById<TextView>(R.id.groupCount)
        val toggle = header.findViewById<View>(R.id.groupToggle)
        val chevron = header.findViewById<ImageView>(R.id.groupChevron)
        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            visibility = View.GONE
        }

        date.text = dateFmt.format(Date(group.first().createdAt))
        count.text = "共${group.size}道"

        fun applyExpanded(expand: Boolean) {
            content.visibility = if (expand) View.VISIBLE else View.GONE
            chevron.setImageResource(
                if (expand) R.drawable.ic_chevron_down else R.drawable.ic_chevron_up
            )
            if (expand) {
                if (content.childCount == 0) {
                    group.forEach { content.addView(buildCard(it)) }
                }
            } else {
                content.removeAllViews()
            }
        }

        fun toggleGroup() {
            val expand = !expanded.contains(key)
            if (expand) expanded.add(key) else expanded.remove(key)
            applyExpanded(expand)
        }

        header.setOnClickListener { toggleGroup() }
        toggle.setOnClickListener { toggleGroup() }
        applyExpanded(expanded.contains(key))

        historyList.addView(header)
        historyList.addView(content)
    }

    private fun buildCard(record: CaptureRecord): View {
        val card = LayoutInflater.from(this)
            .inflate(R.layout.item_history_card, historyList, false)
        card.findViewById<TextView>(R.id.cardTitle).text =
            "${record.subject.ifBlank { "其他" }} · ${record.method.ifBlank { "单题" }}"
        card.findViewById<TextView>(R.id.cardTime).text =
            timeFmt.format(Date(record.createdAt))

        val image = card.findViewById<ImageView>(R.id.cardImage)
        val deleteBtn = card.findViewById<View>(R.id.cardDelete)
        val uri = record.imageUri
        if (uri.isNotBlank()) {
            image.tag = uri
            io.execute {
                val bitmap = loadThumbnail(uri)
                runOnUiThread {
                    if (image.tag == uri && bitmap != null) {
                        image.setImageBitmap(bitmap)
                    }
                }
            }
        }

        image.setOnLongClickListener {
            currentDeleteButton?.visibility = View.GONE
            deleteBtn.visibility = View.VISIBLE
            currentDeleteButton = deleteBtn
            true
        }
        image.setOnClickListener {
            if (deleteBtn.visibility == View.VISIBLE) {
                deleteBtn.visibility = View.GONE
                if (currentDeleteButton === deleteBtn) currentDeleteButton = null
            }
        }
        deleteBtn.setOnClickListener { confirmDelete(record) }
        return card
    }

    private fun confirmDelete(record: CaptureRecord) {
        MaterialAlertDialogBuilder(this)
            .setTitle("删除这道错题？")
            .setMessage("删除后该记录将从列表中移除，同时删除相册中对应的原图。")
            .setNegativeButton("取消", null)
            .setPositiveButton("删除") { _, _ -> deleteRecord(record) }
            .show()
    }

    private fun deleteRecord(record: CaptureRecord) {
        io.execute {
            var removed = false
            try {
                removed = AppDatabase.get(this).captureRecordDao().deleteById(record.id) > 0
            } catch (e: Exception) {
                removed = false
            }
            if (record.imageUri.isNotBlank()) {
                try {
                    contentResolver.delete(Uri.parse(record.imageUri), null, null)
                } catch (e: Exception) {
                    // 图片可能已被删除或没有权限，忽略
                }
            }
            runOnUiThread {
                if (removed) {
                    records.removeAll { it.id == record.id }
                    currentDeleteButton = null
                    render()
                    toast("已删除")
                } else {
                    toast("删除失败")
                }
            }
        }
    }

    private fun loadThumbnail(uriString: String): Bitmap? {
        return try {
            val uri = Uri.parse(uriString)
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            contentResolver.openInputStream(uri)?.use {
                BitmapFactory.decodeStream(it, null, bounds)
            }
            var sample = 1
            while (bounds.outWidth / sample > 1200) sample *= 2
            val options = BitmapFactory.Options().apply { inSampleSize = sample }
            contentResolver.openInputStream(uri)?.use {
                BitmapFactory.decodeStream(it, null, options)
            }
        } catch (e: Exception) {
            null
        }
    }

    private fun pickTime() {
        val labels = listOf("全部时间", "今天", "近7天", "近30天", "近半年")
        val values = listOf(0, 1, 7, 30, 180)
        val selected = values.indexOf(timeRange).coerceAtLeast(0)
        showFilterPopup(timeFilter, labels, selected) { index ->
            timeRange = values[index]
            timeFilter.text = if (index == 0) "搜索时间" else labels[index]
            expanded.clear()
            render()
        }
    }

    private fun pickSubject() {
        val subjects = records.map { it.subject }
            .filter { it.isNotBlank() }
            .distinct()
            .sorted()
        val labels = mutableListOf("全部学科")
        labels.addAll(subjects)
        val selected = if (subjectFilterValue.isEmpty()) 0
        else labels.indexOf(subjectFilterValue).coerceAtLeast(0)
        showFilterPopup(subjectFilter, labels, selected) { index ->
            subjectFilterValue = if (index == 0) "" else labels[index]
            subjectFilter.text = if (index == 0) "学科" else labels[index]
            expanded.clear()
            render()
        }
    }

    private fun showFilterPopup(
        anchor: View,
        items: List<String>,
        selected: Int,
        onPick: (Int) -> Unit
    ) {
        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundResource(R.drawable.bg_history_popup)
            setPadding(dp(6), dp(6), dp(6), dp(6))
        }
        val popup = PopupWindow(content, dp(180), ViewGroup.LayoutParams.WRAP_CONTENT, true)
        popup.isOutsideTouchable = true
        popup.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
        popup.elevation = dp(6).toFloat()

        items.forEachIndexed { index, label ->
            val row = TextView(this)
            row.text = label
            row.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            row.setTextColor(
                if (index == selected) ContextCompat.getColor(this, R.color.ctb_blue)
                else Color.parseColor("#FF1F2937")
            )
            row.setTypeface(null, if (index == selected) Typeface.BOLD else Typeface.NORMAL)
            row.setPadding(dp(12), dp(10), dp(12), dp(10))
            row.setOnClickListener {
                popup.dismiss()
                onPick(index)
            }
            content.addView(row)
        }
        popup.showAsDropDown(anchor, 0, dp(6))
    }

    private fun confirmClear() {
        if (records.isEmpty()) {
            toast("暂无记录")
            return
        }
        MaterialAlertDialogBuilder(this)
            .setTitle("清空我的错题")
            .setMessage("将删除全部错题记录，已保存的图片不会删除。")
            .setNegativeButton("取消", null)
            .setPositiveButton("清空") { _, _ -> clearAll() }
            .show()
    }

    private fun clearAll() {
        io.execute {
            try {
                AppDatabase.get(this).captureRecordDao().deleteAll()
            } catch (e: Exception) {
                // ignore
            }
            runOnUiThread {
                records.clear()
                expanded.clear()
                render()
                toast("已清空")
            }
        }
    }

    private fun showExportMenu() {
        val dialog = Dialog(this)
        dialog.setContentView(R.layout.dialog_export_menu)
        dialog.window?.apply {
            setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
            addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND)
            attributes = attributes.apply { dimAmount = 0.45f }
            setGravity(Gravity.BOTTOM)
            setWindowAnimations(R.style.BottomSheetAnimation)
        }
        dialog.findViewById<View>(R.id.actionExport).setOnClickListener {
            dialog.dismiss()
            exportDocx()
        }
        dialog.findViewById<View>(R.id.actionView).setOnClickListener {
            dialog.dismiss()
            openExportFolder()
        }
        dialog.findViewById<View>(R.id.actionCancel).setOnClickListener { dialog.dismiss() }
        dialog.setOnShowListener {
            dialog.window?.setLayout(
                WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.WRAP_CONTENT
            )
        }
        dialog.show()
    }

    private data class ExportedFile(
        val name: String,
        val uri: Uri,
        val time: Long,
        val path: String?
    )

    private fun openExportFolder() {
        val files = queryExportedFiles()
        val dialog = Dialog(this)
        dialog.setContentView(R.layout.dialog_export_files)
        dialog.window?.apply {
            setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
            addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND)
            attributes = attributes.apply { dimAmount = 0.45f }
            setGravity(Gravity.BOTTOM)
            setWindowAnimations(R.style.BottomSheetAnimation)
        }

        val scroll = dialog.findViewById<ScrollView>(R.id.fileScroll)
        val list = dialog.findViewById<LinearLayout>(R.id.fileList)
        val rowFmt = SimpleDateFormat("M月d日 HH:mm", Locale.CHINA)

        if (files.isEmpty()) {
            val empty = TextView(this).apply {
                text = "还没有导出过文档\n点击底部「导出」生成 Word 文件"
                setTextColor(Color.parseColor("#FF9CA3AF"))
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
                gravity = Gravity.CENTER
                setPadding(dp(16), dp(18), dp(16), dp(18))
            }
            list.addView(empty)
            scroll.layoutParams = scroll.layoutParams.apply { height = dp(92) }
        } else {
            files.forEach { file ->
                val row = LinearLayout(this).apply {
                    orientation = LinearLayout.VERTICAL
                    setPadding(dp(12), dp(10), dp(12), dp(10))
                    isClickable = true
                    setOnClickListener {
                        dialog.dismiss()
                        openExportedFile(file)
                    }
                }
                row.addView(TextView(this).apply {
                    text = file.name
                    setTextColor(Color.parseColor("#FF1F2937"))
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
                    maxLines = 1
                    ellipsize = TextUtils.TruncateAt.MIDDLE
                })
                val sub = if (file.time > 0) {
                    "Download · " + rowFmt.format(Date(file.time))
                } else {
                    "Download"
                }
                row.addView(TextView(this).apply {
                    text = sub
                    setTextColor(Color.parseColor("#FF9CA3AF"))
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
                    setPadding(0, dp(3), 0, 0)
                })
                list.addView(row)
            }
            val rowHeight = dp(60)
            scroll.layoutParams = scroll.layoutParams.apply {
                height = minOf(files.size * rowHeight, dp(340))
            }
        }

        dialog.findViewById<View>(R.id.openFolderBtn).setOnClickListener {
            dialog.dismiss()
            openDownloadFolder()
        }
        dialog.findViewById<View>(R.id.cancelBtn).setOnClickListener { dialog.dismiss() }
        dialog.setOnShowListener {
            dialog.window?.setLayout(
                WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.WRAP_CONTENT
            )
        }
        dialog.show()
    }

    private fun queryExportedFiles(): List<ExportedFile> {
        val result = mutableListOf<ExportedFile>()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val projection = arrayOf(
                MediaStore.Downloads._ID,
                MediaStore.Downloads.DISPLAY_NAME,
                MediaStore.Downloads.DATE_ADDED,
                MediaStore.Downloads.DATE_MODIFIED
            )
            val selection = "${MediaStore.Downloads.DISPLAY_NAME} LIKE ?"
            val args = arrayOf("我的错题_%.docx")
            try {
                contentResolver.query(
                    MediaStore.Downloads.EXTERNAL_CONTENT_URI,
                    projection,
                    selection,
                    args,
                    "${MediaStore.Downloads.DATE_ADDED} DESC"
                )?.use { cursor ->
                    while (cursor.moveToNext()) {
                        val id = cursor.getLong(0)
                        val name = cursor.getString(1) ?: continue
                        val added = cursor.getLong(2)
                        val modified = cursor.getLong(3)
                        val seconds = maxOf(added, modified)
                        result.add(
                            ExportedFile(
                                name = name,
                                uri = ContentUris.withAppendedId(
                                    MediaStore.Downloads.EXTERNAL_CONTENT_URI,
                                    id
                                ),
                                time = if (seconds > 0) seconds * 1000 else 0L,
                                path = null
                            )
                        )
                    }
                }
            } catch (e: Exception) {
                // 忽略查询失败
            }
        } else {
            val dir = getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS)
            dir?.listFiles { f ->
                f.isFile && f.name.startsWith("我的错题_") && f.name.endsWith(".docx")
            }?.sortedByDescending { it.lastModified() }?.forEach { file ->
                result.add(
                    ExportedFile(
                        name = file.name,
                        uri = Uri.fromFile(file),
                        time = file.lastModified(),
                        path = file.absolutePath
                    )
                )
            }
        }
        return result
    }

    private fun openExportedFile(file: ExportedFile) {
        if (file.path != null) {
            toast("文件位置：${file.path}")
            return
        }
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(
                file.uri,
                "application/vnd.openxmlformats-officedocument.wordprocessingml.document"
            )
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        try {
            startActivity(intent)
        } catch (e: ActivityNotFoundException) {
            toast("未安装可打开 Word 文档的应用")
        } catch (e: Exception) {
            toast("无法打开该文档")
        }
    }

    private fun openDownloadFolder() {
        val candidates = mutableListOf<Intent>()
        try {
            val dirUri = DocumentsContract.buildDocumentUri(
                "com.android.externalstorage.documents",
                "primary:Download"
            )
            candidates.add(
                Intent(Intent.ACTION_VIEW).apply {
                    setDataAndType(dirUri, DocumentsContract.Document.MIME_TYPE_DIR)
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
            )
        } catch (e: Exception) {
            // 忽略
        }
        try {
            candidates.add(
                Intent(Intent.ACTION_VIEW).apply {
                    setDataAndType(
                        Uri.parse("content://com.android.externalstorage.documents/root/primary"),
                        DocumentsContract.Document.MIME_TYPE_DIR
                    )
                }
            )
        } catch (e: Exception) {
            // 忽略
        }

        for (intent in candidates) {
            if (intent.resolveActivity(packageManager) != null) {
                try {
                    startActivity(intent)
                    return
                } catch (e: Exception) {
                    // 尝试下一个
                }
            }
        }
        toast("未找到文件管理应用，请到「文件管理 → 下载」中查看")
    }

    private var exporting = false

    private fun exportDocx() {
        if (exporting) return
        val list = filteredRecords()
        if (list.isEmpty()) {
            toast("暂无可导出的错题")
            return
        }
        exporting = true
        val progress = ProgressDialog(this).apply {
            setMessage("正在导出…")
            setCancelable(false)
            show()
        }
        io.execute {
            val result = try {
                buildAndSaveDocx(list)
            } catch (e: Exception) {
                null
            }
            runOnUiThread {
                exporting = false
                progress.dismiss()
                if (result != null) {
                    toast("已导出到 $result")
                } else {
                    toast("导出失败")
                }
            }
        }
    }

    private fun buildAndSaveDocx(list: List<CaptureRecord>): String? {
        val itemDateFmt = SimpleDateFormat("M月d日", Locale.CHINA)
        val itemTimeFmt = SimpleDateFormat("HH:mm", Locale.CHINA)
        val items = list.mapNotNull { record ->
            val bytes = readImageBytes(record.imageUri) ?: return@mapNotNull null
            var width = record.width
            var height = record.height
            if (width <= 0 || height <= 0) {
                val bounds = decodeBounds(bytes)
                width = bounds?.first ?: 0
                height = bounds?.second ?: 0
            }
            if (width <= 0 || height <= 0) return@mapNotNull null
            DocxExporter.Item(
                bytes = bytes,
                width = width,
                height = height,
                title = "${record.subject.ifBlank { "其他" }} · ${record.method.ifBlank { "单题" }}",
                subtitle = "${itemDateFmt.format(Date(record.createdAt))} ${itemTimeFmt.format(Date(record.createdAt))}"
            )
        }
        if (items.isEmpty()) return null

        val name = "我的错题_" +
            SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date()) + ".docx"
        val bytes = ByteArrayOutputStream().use { output ->
            DocxExporter.write(output, items, "我的错题")
            output.toByteArray()
        }
        return saveDocx(name, bytes)
    }

    private fun readImageBytes(uriString: String): ByteArray? {
        if (uriString.isBlank()) return null
        return try {
            contentResolver.openInputStream(Uri.parse(uriString))?.use { it.readBytes() }
        } catch (e: Exception) {
            null
        }
    }

    private fun decodeBounds(bytes: ByteArray): Pair<Int, Int>? {
        val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)
        return if (options.outWidth > 0 && options.outHeight > 0) {
            options.outWidth to options.outHeight
        } else {
            null
        }
    }

    private fun saveDocx(name: String, bytes: ByteArray): String? {
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val values = ContentValues().apply {
                    put(MediaStore.Downloads.DISPLAY_NAME, name)
                    put(
                        MediaStore.Downloads.MIME_TYPE,
                        "application/vnd.openxmlformats-officedocument.wordprocessingml.document"
                    )
                    put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS)
                    put(MediaStore.Downloads.IS_PENDING, 1)
                }
                val uri = contentResolver.insert(
                    MediaStore.Downloads.EXTERNAL_CONTENT_URI,
                    values
                ) ?: return null
                contentResolver.openOutputStream(uri)?.use { it.write(bytes) } ?: return null
                values.clear()
                values.put(MediaStore.Downloads.IS_PENDING, 0)
                contentResolver.update(uri, values, null, null)
                "Download/$name"
            } else {
                val dir = getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS) ?: filesDir
                val file = File(dir, name)
                file.writeBytes(bytes)
                file.absolutePath
            }
        } catch (e: Exception) {
            null
        }
    }

    private fun switchTab(tab: String) {
        currentTab = tab
        val active = ContextCompat.getColor(this, R.color.ctb_blue)
        val inactive = Color.parseColor("#FF9CA3AF")

        navWrongIcon.setColorFilter(active)
        navWrongLabel.setTextColor(active)
        navWrongLabel.setTypeface(null, Typeface.BOLD)

        navHistoryIcon.setColorFilter(inactive)
        navHistoryLabel.setTextColor(inactive)
        navHistoryLabel.setTypeface(null, Typeface.NORMAL)

        render()
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    private fun toast(text: String) {
        Toast.makeText(this, text, Toast.LENGTH_SHORT).show()
    }
}
