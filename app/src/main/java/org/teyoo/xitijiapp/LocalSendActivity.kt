package org.teyoo.xitijiapp

import android.app.ProgressDialog
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.OpenableColumns
import android.text.InputType
import android.util.TypedValue
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.widget.SwitchCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.updatePadding
import androidx.documentfile.provider.DocumentFile
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import org.teyoo.xitijiapp.localsend.LocalSendAnnouncer
import org.teyoo.xitijiapp.localsend.LocalSendClient
import org.teyoo.xitijiapp.localsend.LocalSendDiscovery
import org.teyoo.xitijiapp.localsend.LocalSendPrefs
import org.teyoo.xitijiapp.localsend.LocalSendServer
import org.teyoo.xitijiapp.localsend.LocalSendTls
import org.teyoo.xitijiapp.localsend.LsDevice
import org.teyoo.xitijiapp.localsend.LsHttpException
import org.teyoo.xitijiapp.localsend.LsIncomingFile
import org.teyoo.xitijiapp.localsend.LsIncomingSession
import org.teyoo.xitijiapp.localsend.LsPrepared
import org.teyoo.xitijiapp.localsend.LsReceivedFile
import org.teyoo.xitijiapp.localsend.LsSendItem
import java.io.ByteArrayInputStream
import java.io.File
import java.io.FileInputStream
import java.util.Locale
import java.util.concurrent.CountDownLatch
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

/** LocalSend：向同一局域网内的电脑发送文件、文本等，也可以接收文件。 */
class LocalSendActivity : AppCompatActivity(), LocalSendServer.Listener {

    private lateinit var deviceList: LinearLayout
    private lateinit var discoveryStatus: TextView
    private lateinit var queueBar: View
    private lateinit var queueText: TextView

    private lateinit var client: LocalSendClient
    private lateinit var self: LsDevice
    private var discovery: LocalSendDiscovery? = null

    private val io: ExecutorService = Executors.newFixedThreadPool(4)
    private val devices = LinkedHashMap<String, LsDevice>()
    private val items = mutableListOf<LsSendItem>()
    private val tempFiles = mutableListOf<File>()

    private var sending = false

    private lateinit var lsTitle: TextView
    private lateinit var sendPage: View
    private lateinit var receivePage: View
    private lateinit var navSendPill: View
    private lateinit var navSendIcon: ImageView
    private lateinit var navSendLabel: TextView
    private lateinit var navReceivePill: View
    private lateinit var navReceiveIcon: ImageView
    private lateinit var navReceiveLabel: TextView
    private lateinit var navSettingsPill: View
    private lateinit var navSettingsIcon: ImageView
    private lateinit var navSettingsLabel: TextView
    private lateinit var receiveSwitch: SwitchCompat
    private lateinit var autoAcceptSwitch: SwitchCompat
    private lateinit var receiveStatus: TextView
    private lateinit var receiveDot: TextView
    private lateinit var receiveAlias: TextView
    private lateinit var receiveInfo: TextView
    private lateinit var announceBtn: TextView
    private lateinit var receivedList: LinearLayout
    private lateinit var receivedEmpty: TextView

    private var server: LocalSendServer? = null
    private var announcer: LocalSendAnnouncer? = null
    private var receiveProgress: ProgressDialog? = null
    private val receiveBytes = HashMap<String, Long>()
    private val received = mutableListOf<LsReceivedFile>()
    private var suppressReceiveToggle = false

    private val pickFiles = registerForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        addUris(uris)
    }

    private val pickMedia = registerForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        addUris(uris)
    }

    private val pickFolder = registerForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) addFolder(uri)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        App.restoreNativeDensity(this)
        setContentView(R.layout.activity_localsend)

        window.statusBarColor = getColor(R.color.ls_bg)
        window.navigationBarColor = getColor(R.color.ls_bg)
        WindowCompat.getInsetsController(window, window.decorView).apply {
            isAppearanceLightStatusBars = true
            isAppearanceLightNavigationBars = true
        }

        val topBar = findViewById<View>(R.id.lsTopBar)
        val topBase = topBar.paddingTop
        ViewCompat.setOnApplyWindowInsetsListener(topBar) { v, insets ->
            val status = insets.getInsets(WindowInsetsCompat.Type.statusBars()).top
            v.updatePadding(top = topBase + status)
            insets
        }
        ViewCompat.requestApplyInsets(topBar)

        val bottomNav = findViewById<View>(R.id.lsBottomNav)
        val bottomBase = bottomNav.paddingBottom
        ViewCompat.setOnApplyWindowInsetsListener(bottomNav) { v, insets ->
            val nav = insets.getInsets(WindowInsetsCompat.Type.navigationBars()).bottom
            v.updatePadding(bottom = bottomBase + nav)
            insets
        }
        ViewCompat.requestApplyInsets(bottomNav)

        deviceList = findViewById(R.id.deviceList)
        discoveryStatus = findViewById(R.id.discoveryStatus)
        queueBar = findViewById(R.id.queueBar)
        queueText = findViewById(R.id.queueText)

        lsTitle = findViewById(R.id.lsTitle)
        sendPage = findViewById(R.id.sendPage)
        receivePage = findViewById(R.id.receivePage)
        navSendPill = findViewById(R.id.navSendPill)
        navSendIcon = findViewById(R.id.navSendIcon)
        navSendLabel = findViewById(R.id.navSendLabel)
        navReceivePill = findViewById(R.id.navReceivePill)
        navReceiveIcon = findViewById(R.id.navReceiveIcon)
        navReceiveLabel = findViewById(R.id.navReceiveLabel)
        navSettingsPill = findViewById(R.id.navSettingsPill)
        navSettingsIcon = findViewById(R.id.navSettingsIcon)
        navSettingsLabel = findViewById(R.id.navSettingsLabel)
        receiveSwitch = findViewById(R.id.receiveSwitch)
        autoAcceptSwitch = findViewById(R.id.autoAcceptSwitch)
        receiveStatus = findViewById(R.id.receiveStatus)
        receiveDot = findViewById(R.id.receiveDot)
        receiveAlias = findViewById(R.id.receiveAlias)
        receiveInfo = findViewById(R.id.receiveInfo)
        announceBtn = findViewById(R.id.announceBtn)
        receivedList = findViewById(R.id.receivedList)
        receivedEmpty = findViewById(R.id.receivedEmpty)

        client = LocalSendClient(this)
        self = buildSelf()

        findViewById<View>(R.id.lsClose).setOnClickListener { finish() }
        findViewById<View>(R.id.tileFile).setOnClickListener { pickFiles.launch(arrayOf("*/*")) }
        findViewById<View>(R.id.tileMedia).setOnClickListener {
            pickMedia.launch(arrayOf("image/*", "video/*", "audio/*"))
        }
        findViewById<View>(R.id.tileClipboard).setOnClickListener { addClipboard() }
        findViewById<View>(R.id.tileText).setOnClickListener { showTextDialog() }
        findViewById<View>(R.id.tileFolder).setOnClickListener { pickFolder.launch(null) }
        findViewById<View>(R.id.tileApp).setOnClickListener { pickApp() }

        findViewById<View>(R.id.queueClear).setOnClickListener {
            items.clear()
            renderQueue()
        }
        findViewById<View>(R.id.btnRefresh).setOnClickListener { startDiscovery() }
        findViewById<View>(R.id.btnScan).setOnClickListener { startDiscovery() }
        findViewById<View>(R.id.btnFavorite).setOnClickListener { toast("收藏功能即将上线") }
        findViewById<View>(R.id.btnSettings).setOnClickListener { showSettings() }
        findViewById<View>(R.id.navReceive).setOnClickListener { selectTab("receive") }
        findViewById<View>(R.id.navSend).setOnClickListener { selectTab("send") }
        findViewById<View>(R.id.navSettings).setOnClickListener { showSettings() }
        findViewById<View>(R.id.troubleshootBtn).setOnClickListener { showTroubleshoot() }

        setupReceive()
        LocalSendPrefs.devices(this).forEach { addDevice(it, save = false) }
        renderQueue()
        selectTab("send")
        startDiscovery()
    }

    override fun onDestroy() {
        super.onDestroy()
        discovery?.stop()
        announcer?.stop()
        announcer = null
        server?.stop()
        server = null
        receiveProgress?.dismiss()
        receiveProgress = null
        io.shutdownNow()
        tempFiles.forEach { runCatching { it.delete() } }
    }

    private fun buildSelf(): LsDevice = LsDevice(
        alias = LocalSendPrefs.alias(this),
        version = "2.2",
        deviceModel = Build.MODEL ?: "Android",
        deviceType = "mobile",
        fingerprint = LocalSendTls.fingerprint(this),
        port = LocalSendServer.PORT,
        protocol = "https",
        download = false,
        host = ""
    )

    private fun startDiscovery() {
        discovery?.stop()
        discoveryStatus.text = "正在搜索附近设备…"
        discovery = LocalSendDiscovery(
            context = this,
            self = self,
            client = client,
            onDevice = { device ->
                runOnUiThread { addDevice(device, save = true) }
            },
            onStatus = { text ->
                runOnUiThread { discoveryStatus.text = text }
            }
        ).also { it.start(scanSubnet = true) }
    }

    private fun addDevice(device: LsDevice, save: Boolean) {
        if (device.host.isBlank()) return
        if (device.fingerprint.isNotBlank() && device.fingerprint == self.fingerprint) return
        val key = device.fingerprint.ifBlank { "${device.host}:${device.port}" }
        devices[key] = device
        discoveryStatus.text = ""
        if (save) LocalSendPrefs.addDevice(this, device)
        renderDevices()
    }

    private fun renderDevices() {
        deviceList.removeAllViews()
        if (devices.isEmpty()) {
            if (discoveryStatus.text.isNullOrBlank()) {
                discoveryStatus.text = "正在搜索附近设备…"
            }
            return
        }
        devices.values.sortedBy { it.alias }.forEach { device ->
            val card = LayoutInflater.from(this)
                .inflate(R.layout.item_localsend_device, deviceList, false)
            card.findViewById<TextView>(R.id.deviceName).text = device.alias
            card.findViewById<ImageView>(R.id.deviceIcon).setImageResource(
                if (device.isDesktop || device.deviceType.equals("web", true)) {
                    R.drawable.ic_ls_laptop
                } else {
                    R.drawable.ic_ls_phone
                }
            )
            val tags = card.findViewById<LinearLayout>(R.id.deviceTags)
            tags.removeAllViews()
            addTag(tags, device.protocol.uppercase(Locale.US))
            if (device.deviceModel.isNotBlank()) addTag(tags, device.deviceModel)
            card.setOnClickListener { confirmSend(device) }
            card.findViewById<View>(R.id.deviceInfo).setOnClickListener { showDeviceInfo(device) }
            deviceList.addView(card)
        }
    }

    private fun addTag(parent: LinearLayout, text: String) {
        val tag = TextView(this).apply {
            this.text = text
            setTextColor(getColor(R.color.ls_tag_text))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            setBackgroundResource(R.drawable.bg_ls_tag)
            setPadding(dp(7), dp(3), dp(7), dp(3))
        }
        val params = LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.WRAP_CONTENT,
            ViewGroup.LayoutParams.WRAP_CONTENT
        )
        params.marginEnd = dp(6)
        parent.addView(tag, params)
    }

    private fun renderQueue() {
        if (items.isEmpty()) {
            queueBar.visibility = View.GONE
            return
        }
        queueBar.visibility = View.VISIBLE
        val total = items.sumOf { it.size }
        queueText.text = "已选择 ${items.size} 项 · ${formatSize(total)}"
    }

    // ---------------- 接收 ----------------

    private fun setupReceive() {
        receiveSwitch.isChecked = LocalSendPrefs.receiveEnabled(this)
        autoAcceptSwitch.isChecked = LocalSendPrefs.autoAccept(this)
        receiveSwitch.setOnCheckedChangeListener { _, checked ->
            if (suppressReceiveToggle) return@setOnCheckedChangeListener
            LocalSendPrefs.setReceiveEnabled(this, checked)
            if (checked) startReceiving() else stopReceiving()
            updateReceiveUi()
        }
        autoAcceptSwitch.setOnCheckedChangeListener { _, checked ->
            LocalSendPrefs.setAutoAccept(this, checked)
        }
        announceBtn.setOnClickListener {
            if (server == null) {
                toast("请先开启接收服务")
                return@setOnClickListener
            }
            announcer?.announceNow()
            toast("已向局域网广播本机")
        }
        findViewById<View>(R.id.clearReceived).setOnClickListener { confirmClearReceived() }
        loadReceived()
        if (LocalSendPrefs.receiveEnabled(this)) startReceiving() else updateReceiveUi()
    }

    private fun startReceiving() {
        if (server == null) {
            server = LocalSendServer(this, { self }, this)
            if (server?.start() != true) {
                server = null
                toast("接收服务启动失败，端口 53317 可能被占用")
                updateReceiveUi()
                return
            }
        }
        if (announcer == null) {
            announcer = LocalSendAnnouncer { self }.also { it.start() }
        }
        updateReceiveUi()
    }

    private fun stopReceiving() {
        announcer?.stop()
        announcer = null
        server?.stop()
        server = null
        receiveProgress?.dismiss()
        receiveProgress = null
        receiveBytes.clear()
        updateReceiveUi()
    }

    private fun updateReceiveUi() {
        if (!::receiveStatus.isInitialized) return
        val on = server != null
        if (receiveSwitch.isChecked != on) {
            suppressReceiveToggle = true
            receiveSwitch.isChecked = on
            suppressReceiveToggle = false
        }
        receiveStatus.text = if (on) "接收服务已开启" else "接收服务已关闭"
        receiveDot.setTextColor(if (on) Color.parseColor("#FF3FA34D") else Color.parseColor("#FFB4ADA4"))
        receiveAlias.text = "本机：${self.alias} · ${Build.MODEL}"
        val ip = localIp() ?: "未连接 Wi-Fi"
        receiveInfo.text = if (on) {
            "地址：$ip:${LocalSendServer.PORT} · HTTPS"
        } else {
            "开启后，同一 Wi-Fi 下的电脑或手机可以向本机发送文件"
        }
        announceBtn.visibility = if (on) View.VISIBLE else View.GONE
    }

    private fun selectTab(tab: String) {
        if (!::sendPage.isInitialized) return
        val send = tab == "send"
        sendPage.visibility = if (send) View.VISIBLE else View.GONE
        receivePage.visibility = if (send) View.GONE else View.VISIBLE
        lsTitle.text = if (send) "选择" else "接收"

        val active = getColor(R.color.ls_text)
        val inactive = Color.parseColor("#FF8B8278")

        navSendPill.visibility = if (send) View.VISIBLE else View.GONE
        navSendIcon.visibility = if (send) View.GONE else View.VISIBLE
        navReceivePill.visibility = if (send) View.GONE else View.VISIBLE
        navReceiveIcon.visibility = if (send) View.VISIBLE else View.GONE
        navSettingsPill.visibility = View.GONE
        navSettingsIcon.visibility = View.VISIBLE

        navSendLabel.setTextColor(if (send) active else inactive)
        navSendLabel.setTypeface(null, if (send) Typeface.BOLD else Typeface.NORMAL)
        navReceiveLabel.setTextColor(if (send) inactive else active)
        navReceiveLabel.setTypeface(null, if (send) Typeface.NORMAL else Typeface.BOLD)
        navSettingsLabel.setTextColor(inactive)
        navSettingsLabel.setTypeface(null, Typeface.NORMAL)
        navSendIcon.setColorFilter(inactive)
        navReceiveIcon.setColorFilter(inactive)

        if (!send) updateReceiveUi()
    }

    private fun loadReceived() {
        received.clear()
        received.addAll(LocalSendPrefs.received(this))
        renderReceived()
    }

    private fun renderReceived() {
        if (!::receivedList.isInitialized) return
        receivedList.removeAllViews()
        receivedEmpty.visibility = if (received.isEmpty()) View.VISIBLE else View.GONE
        received.take(50).forEach { entry ->
            val item = LayoutInflater.from(this)
                .inflate(R.layout.item_localsend_received, receivedList, false)
            item.findViewById<TextView>(R.id.receivedName).text = entry.name
            item.findViewById<TextView>(R.id.receivedMeta).text =
                "${entry.sender.ifBlank { "未知设备" }} · ${receivedTime(entry.time)} · ${formatSize(entry.size)}"
            item.findViewById<ImageView>(R.id.receivedIcon)
                .setImageResource(receivedIcon(entry.name))
            item.setOnClickListener { openReceived(entry) }
            receivedList.addView(item)
        }
    }

    private fun confirmClearReceived() {
        if (received.isEmpty()) {
            toast("暂无接收记录")
            return
        }
        MaterialAlertDialogBuilder(this)
            .setTitle("清空接收记录")
            .setMessage("只清除记录，已接收的文件不会被删除。")
            .setNegativeButton("取消", null)
            .setPositiveButton("清空") { _, _ ->
                LocalSendPrefs.clearReceived(this)
                loadReceived()
                toast("已清空")
            }
            .show()
    }

    private fun openReceived(entry: LsReceivedFile) {
        if (!entry.uri.startsWith("content://")) {
            toast("文件位置：${entry.uri}")
            return
        }
        try {
            val uri = Uri.parse(entry.uri)
            val mime = contentResolver.getType(uri) ?: "*/*"
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, mime)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            startActivity(intent)
        } catch (e: Exception) {
            toast("无法打开该文件")
        }
    }

    private fun receivedIcon(name: String): Int {
        val lower = name.lowercase(Locale.US)
        return if (lower.endsWith(".jpg") || lower.endsWith(".jpeg") || lower.endsWith(".png") ||
            lower.endsWith(".gif") || lower.endsWith(".webp") || lower.endsWith(".mp4") ||
            lower.endsWith(".mov") || lower.endsWith(".mp3") || lower.endsWith(".wav")
        ) {
            R.drawable.ic_ls_media
        } else {
            R.drawable.ic_ls_file
        }
    }

    private fun receivedTime(time: Long): String {
        if (time <= 0) return ""
        return java.text.SimpleDateFormat("M月d日 HH:mm", Locale.CHINA)
            .format(java.util.Date(time))
    }

    override fun onSessionRequested(session: LsIncomingSession) {
        runOnUiThread {
            if (isFinishing || isDestroyed) {
                server?.decline(session.sessionId)
                return@runOnUiThread
            }
            session.lastActivity = System.currentTimeMillis()
            if (autoAcceptSwitch.isChecked) {
                acceptSession(session)
            } else {
                showReceiveDialog(session)
            }
        }
    }

    private fun showReceiveDialog(session: LsIncomingSession) {
        val names = session.files.take(5).joinToString("\n") { "· ${it.name}" } +
            if (session.files.size > 5) "\n… 另有 ${session.files.size - 5} 个文件" else ""
        val total = session.files.sumOf { it.size }
        MaterialAlertDialogBuilder(this)
            .setTitle("来自 ${session.sender.alias} 的文件")
            .setMessage("$names\n\n共 ${session.files.size} 项，约 ${formatSize(total)}")
            .setCancelable(false)
            .setNegativeButton("拒绝") { _, _ ->
                server?.decline(session.sessionId)
                toast("已拒绝")
            }
            .setPositiveButton("接受") { _, _ -> acceptSession(session) }
            .show()
    }

    private fun acceptSession(session: LsIncomingSession) {
        receiveBytes.clear()
        showReceiveProgress(session)
        server?.accept(session.sessionId, session.files.map { it.id })
    }

    private fun showReceiveProgress(session: LsIncomingSession) {
        receiveProgress?.dismiss()
        receiveProgress = ProgressDialog(this).apply {
            setCancelable(false)
            setProgressStyle(ProgressDialog.STYLE_HORIZONTAL)
            max = 100
            progress = 0
            setMessage("正在接收来自 ${session.sender.alias} 的文件…")
            show()
        }
    }

    override fun onUploadProgress(session: LsIncomingSession, file: LsIncomingFile, receivedBytes: Long) {
        runOnUiThread {
            receiveBytes[file.id] = receivedBytes
            val total = session.files.sumOf { it.size }
            val done = session.files.sumOf { receiveBytes[it.id] ?: 0L }
            receiveProgress?.let { dialog ->
                dialog.progress = if (total > 0) ((done * 100) / total).toInt() else 0
                dialog.setMessage("正在接收 ${file.name}")
            }
        }
    }

    override fun onFileSaved(session: LsIncomingSession, file: LsIncomingFile, uri: String) {
        val entry = LsReceivedFile(
            name = file.name,
            uri = uri,
            size = file.size,
            sender = session.sender.alias,
            time = System.currentTimeMillis()
        )
        runOnUiThread {
            received.add(0, entry)
            if (received.size > 50) {
                while (received.size > 50) received.removeAt(received.size - 1)
            }
            LocalSendPrefs.addReceived(this, entry)
            renderReceived()
        }
    }

    override fun onSessionFinished(session: LsIncomingSession) {
        runOnUiThread {
            receiveProgress?.dismiss()
            receiveProgress = null
            receiveBytes.clear()
            toast("接收完成")
        }
    }

    override fun onSessionFailed(session: LsIncomingSession, message: String) {
        runOnUiThread {
            receiveProgress?.dismiss()
            receiveProgress = null
            receiveBytes.clear()
            toast(message)
        }
    }

    // ---------------- 选择内容 ----------------

    private fun addUris(uris: List<Uri>?) {
        if (uris.isNullOrEmpty()) return
        toast("正在读取 ${uris.size} 个文件…")
        io.execute {
            val added = mutableListOf<LsSendItem>()
            var failed = 0
            uris.forEach { uri ->
                try {
                    val name = queryName(uri) ?: "file_${System.currentTimeMillis()}"
                    val mime = contentResolver.getType(uri) ?: "application/octet-stream"
                    val size = querySize(uri)
                    if (size >= 0) {
                        added.add(LsSendItem(name, mime, size) {
                            contentResolver.openInputStream(uri)
                        })
                    } else {
                        val cached = copyToCache(uri, name)
                        if (cached != null) {
                            added.add(LsSendItem(name, mime, cached.length()) {
                                FileInputStream(cached)
                            })
                        } else {
                            failed++
                        }
                    }
                } catch (e: Exception) {
                    failed++
                }
            }
            runOnUiThread {
                items.addAll(added)
                renderQueue()
                if (added.isEmpty()) {
                    toast("无法读取所选文件")
                } else {
                    toast("已添加 ${added.size} 项" + if (failed > 0) "，$failed 项失败" else "")
                }
            }
        }
    }

    private fun addFolder(treeUri: Uri) {
        io.execute {
            try {
                val root = DocumentFile.fromTreeUri(this, treeUri) ?: return@execute
                val files = mutableListOf<DocumentFile>()
                collectFiles(root, files, 0)
                val uris = files.take(300).map { it.uri }
                runOnUiThread {
                    if (uris.isEmpty()) {
                        toast("文件夹中没有可发送的文件")
                    } else {
                        addUris(uris)
                    }
                }
            } catch (e: Exception) {
                runOnUiThread { toast("无法读取文件夹") }
            }
        }
    }

    private fun collectFiles(dir: DocumentFile, out: MutableList<DocumentFile>, depth: Int) {
        if (depth > 8 || out.size >= 300) return
        dir.listFiles().forEach { file ->
            if (out.size >= 300) return
            if (file.isDirectory) {
                collectFiles(file, out, depth + 1)
            } else if (file.isFile) {
                out.add(file)
            }
        }
    }

    private fun showTextDialog() {
        val input = EditText(this).apply {
            hint = "输入要发送的文本"
            minLines = 4
            gravity = Gravity.TOP or Gravity.START
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE
            setPadding(dp(16), dp(12), dp(16), dp(12))
        }
        MaterialAlertDialogBuilder(this)
            .setTitle("发送文本")
            .setView(input)
            .setNegativeButton("取消", null)
            .setPositiveButton("添加") { _, _ -> addText(input.text.toString()) }
            .show()
    }

    private fun addText(text: String) {
        if (text.isBlank()) {
            toast("文本为空")
            return
        }
        val bytes = text.toByteArray(Charsets.UTF_8)
        val preview = if (bytes.size <= 16 * 1024) text else null
        items.add(
            LsSendItem("message.txt", "text/plain", bytes.size.toLong(), preview) {
                ByteArrayInputStream(bytes)
            }
        )
        renderQueue()
        toast("已添加文本")
    }

    private fun addClipboard() {
        try {
            val manager = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            val clip = manager.primaryClip
            if (clip == null || clip.itemCount == 0) {
                toast("剪贴板为空")
                return
            }
            val text = clip.getItemAt(0).coerceToText(this).toString()
            if (text.isBlank()) {
                toast("剪贴板为空")
                return
            }
            addText(text)
        } catch (e: Exception) {
            toast("无法读取剪贴板")
        }
    }

    private fun pickApp() {
        io.execute {
            try {
                val pm = packageManager
                val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
                val apps = pm.queryIntentActivities(intent, 0)
                    .mapNotNull { it.activityInfo?.applicationInfo }
                    .distinctBy { it.packageName }
                    .sortedBy { it.loadLabel(pm).toString() }
                val labels = apps.map { it.loadLabel(pm).toString() }
                runOnUiThread {
                    MaterialAlertDialogBuilder(this)
                        .setTitle("选择应用")
                        .setItems(labels.toTypedArray()) { _, which ->
                            addApp(apps[which])
                        }
                        .setNegativeButton("取消", null)
                        .show()
                }
            } catch (e: Exception) {
                runOnUiThread { toast("无法读取应用列表") }
            }
        }
    }

    private fun addApp(info: android.content.pm.ApplicationInfo) {
        val file = File(info.sourceDir)
        if (!file.exists() || !file.canRead()) {
            toast("无法读取该应用的安装包")
            return
        }
        val label = info.loadLabel(packageManager).toString()
        items.add(
            LsSendItem("$label.apk", "application/vnd.android.package-archive", file.length()) {
                FileInputStream(file)
            }
        )
        renderQueue()
        toast("已添加 $label")
    }

    // ---------------- 发送 ----------------

    private fun confirmSend(device: LsDevice) {
        if (items.isEmpty()) {
            toast("请先选择要发送的内容")
            return
        }
        val total = items.sumOf { it.size }
        MaterialAlertDialogBuilder(this)
            .setTitle("发送到 ${device.alias}")
            .setMessage("共 ${items.size} 项，约 ${formatSize(total)}。\n发送后需要在电脑端确认接收。")
            .setNegativeButton("取消", null)
            .setPositiveButton("发送") { _, _ -> doSend(device) }
            .show()
    }

    private fun doSend(device: LsDevice) {
        if (sending) return
        sending = true
        val list = items.toList()
        val progress = ProgressDialog(this).apply {
            setCancelable(false)
            setIndeterminate(true)
            setMessage("正在连接 ${device.alias}…")
            show()
        }
        // 连接建立后通常要等电脑端点击“接受”，提示更准确
        this.window?.decorView?.postDelayed({
            if (sending && progress.isShowing) {
                progress.setMessage("等待电脑端确认接收…")
            }
        }, 1600)

        io.execute {
            var sessionId = ""
            val messageOnly = list.all { it.preview != null }
            try {
                var pin: String? = null
                var prepared: LsPrepared
                while (true) {
                    try {
                        prepared = client.prepare(
                            device = device,
                            self = self,
                            items = list,
                            pin = pin,
                            readTimeoutMs = if (messageOnly) 60_000 else 180_000
                        )
                        break
                    } catch (e: LsHttpException) {
                        if (e.code == 401 && pin == null) {
                            runOnUiThread {
                                progress.setMessage("电脑端需要 PIN，请输入…")
                            }
                            val entered = askPinBlocking()
                            if (entered == null) throw e
                            pin = entered
                            runOnUiThread { progress.setMessage("等待电脑端确认…") }
                        } else {
                            throw e
                        }
                    }
                }

                sessionId = prepared.sessionId
                if (sessionId.isBlank()) {
                    finishSend(progress, device, list, success = true)
                    return@execute
                }

                val accepted = list.mapIndexedNotNull { index, item ->
                    val token = prepared.tokens[LocalSendClient.fileId(index)] ?: return@mapIndexedNotNull null
                    Triple(LocalSendClient.fileId(index), token, item)
                }
                if (accepted.isEmpty()) {
                    throw LsHttpException(403, "对方没有接受任何文件")
                }

                runOnUiThread {
                    progress.isIndeterminate = false
                    progress.max = 100
                    progress.progress = 0
                    progress.setMessage("正在发送 1/${accepted.size}…")
                }

                accepted.forEachIndexed { position, (fileId, token, item) ->
                    var lastPercent = -1
                    client.upload(device, sessionId, fileId, token, item) { sent ->
                        val fraction = if (item.size > 0) sent.toDouble() / item.size else 1.0
                        val percent = (((position + fraction) / accepted.size) * 100).toInt()
                        if (percent != lastPercent) {
                            lastPercent = percent
                            runOnUiThread {
                                progress.progress = percent
                                progress.setMessage("正在发送 ${position + 1}/${accepted.size} · ${item.fileName}")
                            }
                        }
                    }
                }

                finishSend(progress, device, list, success = true)
            } catch (e: Exception) {
                if (messageOnly && e is java.net.SocketTimeoutException) {
                    // 文本消息在电脑端此时已经显示，只是接收端没有返回确认
                    client.cancelPending(device)
                    runOnUiThread {
                        sending = false
                        progress.dismiss()
                        items.clear()
                        renderQueue()
                        toast("消息已发送，电脑端已收到")
                    }
                    return@execute
                }
                if (sessionId.isNotBlank()) {
                    client.cancel(device, sessionId)
                }
                finishSend(progress, device, list, success = false, error = e)
            }
        }
    }

    private fun finishSend(
        progress: ProgressDialog,
        device: LsDevice,
        list: List<LsSendItem>,
        success: Boolean,
        error: Exception? = null
    ) {
        runOnUiThread {
            sending = false
            if (!isFinishing && !isDestroyed) {
                progress.dismiss()
            }
            if (success) {
                items.clear()
                renderQueue()
                toast("发送成功")
            } else {
                val message = when {
                    error is LsHttpException -> when (error.code) {
                        401 -> "PIN 错误或电脑端要求 PIN"
                        403 -> "电脑端拒绝了接收"
                        409 -> "电脑端正在接收其他文件，请稍后再试"
                        429 -> "请求过于频繁，请稍后再试"
                        422 -> "文件校验失败"
                        else -> "发送失败（${error.code}）"
                    }
                    error is java.net.SocketTimeoutException -> "等待电脑端确认超时，请重试"
                    error is java.net.ConnectException -> "无法连接 ${device.alias}（${device.host}）"
                    error is java.net.UnknownHostException -> "无法连接 ${device.alias}"
                    else -> "发送失败：${error?.message ?: "未知错误"}"
                }
                MaterialAlertDialogBuilder(this)
                    .setTitle("发送失败")
                    .setMessage(message)
                    .setPositiveButton("知道了", null)
                    .show()
            }
        }
    }

    private fun askPinBlocking(): String? {
        val latch = CountDownLatch(1)
        var result: String? = null
        runOnUiThread {
            val input = EditText(this).apply {
                inputType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_VARIATION_PASSWORD
                hint = "电脑端显示的 PIN"
                setPadding(dp(20), dp(12), dp(20), dp(12))
            }
            MaterialAlertDialogBuilder(this)
                .setTitle("输入 PIN")
                .setView(input)
                .setCancelable(false)
                .setNegativeButton("取消") { _, _ -> latch.countDown() }
                .setPositiveButton("确定") { _, _ ->
                    result = input.text.toString().trim()
                    latch.countDown()
                }
                .show()
        }
        return try {
            latch.await(120, TimeUnit.SECONDS)
            result?.takeIf { it.isNotBlank() }
        } catch (e: InterruptedException) {
            null
        }
    }

    // ---------------- 对话框 ----------------

    private fun showDeviceInfo(device: LsDevice) {
        val content = """
            名称：${device.alias}
            设备类型：${deviceTypeName(device.deviceType)}
            型号：${device.deviceModel.ifBlank { "未知" }}
            地址：${device.host}:${device.port}
            协议：${device.protocol.uppercase(Locale.US)}
            版本：${device.version}
        """.trimIndent()
        MaterialAlertDialogBuilder(this)
            .setTitle("设备信息")
            .setMessage(content)
            .setPositiveButton("知道了", null)
            .show()
    }

    private fun showTroubleshoot() {
        MaterialAlertDialogBuilder(this)
            .setTitle("故障排除")
            .setMessage(
                "1. 确认电脑和手机连接同一个 Wi-Fi\n" +
                    "2. 电脑端 LocalSend 已打开，并允许防火墙访问\n" +
                    "3. 若电脑端开启了 PIN，发送时输入电脑上显示的 PIN\n" +
                    "4. 仍搜不到时，点“扫描”重新扫描局域网，或在设置中手动添加电脑 IP"
            )
            .setPositiveButton("知道了", null)
            .show()
    }

    private fun showSettings() {
        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(8), dp(20), dp(4))
        }
        val aliasInput = EditText(this).apply {
            setText(self.alias)
            hint = "本机名称"
            setSingleLine()
        }
        content.addView(label("本机名称"))
        content.addView(aliasInput)
        val ip = localIp()
        content.addView(label("本机 IP：${ip ?: "未连接 Wi-Fi"}"))
        content.addView(
            TextView(this).apply {
                text = "手动添加设备"
                setTextColor(getColor(R.color.ls_accent))
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
                setPadding(0, dp(18), 0, dp(8))
                setOnClickListener {
                    showAddDeviceDialog()
                }
            }
        )

        MaterialAlertDialogBuilder(this)
            .setTitle("设置")
            .setView(content)
            .setNegativeButton("关闭", null)
            .setPositiveButton("保存") { _, _ ->
                val alias = aliasInput.text.toString().trim()
                if (alias.isNotBlank()) {
                    LocalSendPrefs.setAlias(this, alias)
                    self = buildSelf()
                    startDiscovery()
                    toast("已保存")
                }
            }
            .show()
    }

    private fun label(text: String): TextView = TextView(this).apply {
        this.text = text
        setTextColor(getColor(R.color.ls_text2))
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
        setPadding(0, dp(8), 0, dp(6))
    }

    private fun showAddDeviceDialog() {
        val input = EditText(this).apply {
            hint = "电脑 IP，例如 192.168.3.36"
            inputType = InputType.TYPE_CLASS_TEXT
            setPadding(dp(20), dp(12), dp(20), dp(12))
        }
        MaterialAlertDialogBuilder(this)
            .setTitle("手动添加设备")
            .setMessage("输入电脑端 LocalSend 所在设备的 IP 地址")
            .setView(input)
            .setNegativeButton("取消", null)
            .setPositiveButton("连接") { _, _ ->
                val host = input.text.toString().trim()
                if (host.isBlank()) {
                    toast("请输入 IP 地址")
                    return@setPositiveButton
                }
                toast("正在连接 $host…")
                io.execute {
                    val device = client.probe(host, "https", self)
                        ?: client.probe(host, "http", self)
                    runOnUiThread {
                        if (device != null) {
                            addDevice(device, save = true)
                            toast("已添加 ${device.alias}")
                        } else {
                            toast("连接失败，请确认 IP 和电脑端 LocalSend")
                        }
                    }
                }
            }
            .show()
    }

    private fun showSendTip() {
        toast(
            if (items.isEmpty()) "先选择上方的文件、文本等内容，再点击设备发送"
            else "点击下方设备卡片开始发送"
        )
    }

    // ---------------- 工具 ----------------

    private fun queryName(uri: Uri): String? {
        return try {
            contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
                ?.use { cursor ->
                    if (cursor.moveToFirst()) cursor.getString(0) else null
                }
        } catch (e: Exception) {
            uri.lastPathSegment
        }
    }

    private fun querySize(uri: Uri): Long {
        return try {
            contentResolver.query(uri, arrayOf(OpenableColumns.SIZE), null, null, null)
                ?.use { cursor ->
                    if (cursor.moveToFirst() && !cursor.isNull(0)) cursor.getLong(0) else -1L
                } ?: -1L
        } catch (e: Exception) {
            -1L
        }
    }

    private fun copyToCache(uri: Uri, name: String): File? {
        return try {
            val safeName = name.replace(Regex("[\\\\/:*?\"<>|]"), "_")
            val file = File(cacheDir, "ls_${System.currentTimeMillis()}_$safeName")
            contentResolver.openInputStream(uri)?.use { input ->
                file.outputStream().use { output -> input.copyTo(output) }
            } ?: return null
            tempFiles.add(file)
            file
        } catch (e: Exception) {
            null
        }
    }

    private fun localIp(): String? {
        return try {
            java.net.NetworkInterface.getNetworkInterfaces().toList()
                .flatMap { it.inetAddresses.toList() }
                .filterIsInstance<java.net.Inet4Address>()
                .firstOrNull { !it.isLoopbackAddress && it.isSiteLocalAddress }
                ?.hostAddress
        } catch (e: Exception) {
            null
        }
    }

    private fun deviceTypeName(type: String): String = when (type.lowercase(Locale.US)) {
        "mobile" -> "手机"
        "desktop" -> "电脑"
        "web" -> "浏览器"
        "headless" -> "无界面设备"
        "server" -> "服务器"
        else -> type
    }

    private fun formatSize(bytes: Long): String {
        if (bytes < 1024) return "$bytes B"
        val kb = bytes / 1024.0
        if (kb < 1024) return String.format(Locale.US, "%.1f KB", kb)
        val mb = kb / 1024.0
        if (mb < 1024) return String.format(Locale.US, "%.1f MB", mb)
        return String.format(Locale.US, "%.2f GB", mb / 1024.0)
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    private fun toast(text: String) {
        Toast.makeText(this, text, Toast.LENGTH_SHORT).show()
    }
}

