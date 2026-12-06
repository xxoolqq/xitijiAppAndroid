package org.teyoo.xitijiapp

import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.View
import android.widget.ImageView
import android.widget.ProgressBar
import android.widget.TextView
import androidx.core.content.FileProvider
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors

/** 关于页：展示版本信息，并从 GitHub Releases 检查、下载、安装新版本。 */
class AboutActivity : BaseActivity() {

    private lateinit var versionText: TextView
    private lateinit var statusIcon: ImageView
    private lateinit var statusTitle: TextView
    private lateinit var statusSub: TextView
    private lateinit var updateProgress: ProgressBar
    private lateinit var progressText: TextView
    private lateinit var releaseNotes: TextView
    private lateinit var checkBtn: TextView
    private lateinit var actionBtn: TextView

    private val io: ExecutorService = Executors.newSingleThreadExecutor()

    private var currentVersionName: String = ""
    private var currentVersionCode: Long = 0L
    private var latestRelease: ReleaseInfo? = null
    private var downloading = false
    private var checking = false
    private var pendingInstall = false
    private var downloadedFile: File? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_about)
        sizeTopBar(findViewById(R.id.topBar), 108f)

        findViewById<View>(R.id.backBtn).setOnClickListener { finish() }

        versionText = findViewById(R.id.versionText)
        statusIcon = findViewById(R.id.statusIcon)
        statusTitle = findViewById(R.id.statusTitle)
        statusSub = findViewById(R.id.statusSub)
        updateProgress = findViewById(R.id.updateProgress)
        progressText = findViewById(R.id.progressText)
        releaseNotes = findViewById(R.id.releaseNotes)
        checkBtn = findViewById(R.id.checkBtn)
        actionBtn = findViewById(R.id.actionBtn)

        loadCurrentVersion()
        versionText.text = "版本 $currentVersionName ($currentVersionCode)"

        checkBtn.setOnClickListener { checkForUpdates() }
        actionBtn.setOnClickListener {
            val release = latestRelease
            if (downloadedFile?.exists() == true) {
                installUpdate()
            } else if (release != null && release.apkUrl != null) {
                startDownload(release)
            }
        }
        findViewById<View>(R.id.githubRow).setOnClickListener {
            openUrl("https://github.com/xxoolqq/xitijiAppAndroid")
        }
        findViewById<View>(R.id.releasesRow).setOnClickListener {
            openUrl("https://github.com/xxoolqq/xitijiAppAndroid/releases")
        }

        checkForUpdates()
    }

    override fun onResume() {
        super.onResume()
        if (pendingInstall && downloadedFile?.exists() == true) {
            if (canInstallPackages()) {
                pendingInstall = false
                installUpdate()
            }
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        io.shutdownNow()
    }

    private fun loadCurrentVersion() {
        try {
            val info = packageManager.getPackageInfo(packageName, 0)
            currentVersionName = info.versionName ?: "1.0"
            currentVersionCode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                info.longVersionCode
            } else {
                @Suppress("DEPRECATION")
                info.versionCode.toLong()
            }
        } catch (e: PackageManager.NameNotFoundException) {
            currentVersionName = "1.0"
            currentVersionCode = 1
        }
    }

    // ---------------- 检查更新 ----------------

    private fun checkForUpdates() {
        if (checking || downloading) return
        checking = true
        setCheckEnabled(false)
        setStatus(
            "正在检查更新",
            "正在检查 GitHub 上的最新版本…",
            R.drawable.ic_rotate,
            "#FF2F6FED"
        )
        updateProgress.visibility = View.GONE
        progressText.visibility = View.GONE
        releaseNotes.visibility = View.GONE
        actionBtn.visibility = View.GONE

        io.execute {
            val result = runCatching { fetchLatestRelease() }
            runOnUiThread {
                if (isFinishing || isDestroyed) return@runOnUiThread
                checking = false
                setCheckEnabled(true)
                val release = result.getOrNull()
                val error = result.exceptionOrNull()
                when {
                    error is NoReleaseException -> {
                        setStatus(
                            "暂无发布版本",
                            "GitHub 上还没有发布正式版本，可前往项目主页查看。",
                            R.drawable.ic_update_download,
                            null
                        )
                    }
                    error != null -> {
                        setStatus(
                            "检查失败",
                            "无法连接 GitHub：${error.message ?: "网络错误"}",
                            R.drawable.ic_close,
                            "#FFEF4444",
                            showRetry = true
                        )
                    }
                    release == null -> {
                        setStatus(
                            "暂无发布版本",
                            "GitHub 上还没有发布正式版本，可前往项目主页查看。",
                            R.drawable.ic_update_download,
                            null
                        )
                    }
                    compareVersions(release.tag, currentVersionName) > 0 -> {
                        latestRelease = release
                        showNewVersion(release)
                        prepareDownload(release)
                    }
                    else -> {
                        setStatus(
                            "已是最新版本",
                            "当前版本 $currentVersionName 已是最新，无需更新。",
                            R.drawable.ic_check,
                            "#FF22C55E"
                        )
                        checkBtn.text = "重新检查"
                    }
                }
            }
        }
    }
    private fun showNewVersion(release: ReleaseInfo) {
        setStatus(
            "发现新版本 ${release.tag}",
            "正在自动下载更新，请保持网络连接…",
            R.drawable.ic_update_download,
            null
        )
        releaseNotes.visibility = View.VISIBLE
        val notes = release.notes.trim()
        releaseNotes.text = if (notes.isBlank()) {
            "更新内容：\n· 修复问题并优化体验"
        } else {
            "更新内容：\n" + notes.take(4000)
        }
        checkBtn.text = "重新检查"
    }

    private fun setStatus(
        title: String,
        subtitle: String,
        iconRes: Int,
        tint: String?,
        showRetry: Boolean = false
    ) {
        statusTitle.text = title
        statusSub.text = subtitle
        statusIcon.setImageResource(iconRes)
        if (tint != null) {
            statusIcon.setColorFilter(android.graphics.Color.parseColor(tint))
        } else {
            statusIcon.clearColorFilter()
        }
        actionBtn.visibility = if (showRetry) View.VISIBLE else View.GONE
        if (showRetry) {
            actionBtn.text = "重试"
            actionBtn.setOnClickListener { checkForUpdates() }
        }
    }

    // ---------------- 下载 ----------------

    private fun prepareDownload(release: ReleaseInfo) {
        val target = File(cacheDir, "updates/update.apk")
        io.execute {
            val cached = target.exists() &&
                validateApk(target) == null &&
                archiveVersionName(target)?.let { compareVersions(release.tag, it) == 0 } == true
            runOnUiThread {
                if (isFinishing || isDestroyed) return@runOnUiThread
                if (cached) {
                    showReady(release, target, autoInstall = false)
                } else {
                    startDownload(release)
                }
            }
        }
    }

    private fun showReady(release: ReleaseInfo, file: File, autoInstall: Boolean) {
        downloadedFile = file
        downloading = false
        updateProgress.visibility = View.VISIBLE
        updateProgress.progress = 100
        progressText.visibility = View.VISIBLE
        progressText.text = "更新包已准备好 · ${formatSize(file.length())}"
        setStatus(
            "更新已下载",
            if (autoInstall) {
                "新版本 ${release.tag} 已下载完成，即将打开安装程序。"
            } else {
                "新版本 ${release.tag} 已下载完成，点击下方按钮安装。"
            },
            R.drawable.ic_check,
            "#FF22C55E"
        )
        actionBtn.visibility = View.VISIBLE
        actionBtn.text = "安装更新"
        actionBtn.setOnClickListener { installUpdate() }
        if (autoInstall) {
            window.decorView.postDelayed({
                if (!isFinishing && !isDestroyed) installUpdate()
            }, 600)
        }
    }

    private fun archiveVersionName(file: File): String? {
        return try {
            packageManager.getPackageArchiveInfo(file.absolutePath, 0)?.versionName
        } catch (e: Exception) {
            null
        }
    }
    private fun startDownload(release: ReleaseInfo) {
        val url = release.apkUrl
        if (url.isNullOrBlank()) {
            setStatus(
                "该版本没有 APK 附件",
                "可以在 GitHub Releases 页面手动下载安装包。",
                R.drawable.ic_update_download,
                null
            )
            actionBtn.visibility = View.GONE
            return
        }
        if (downloading) return
        downloading = true
        updateProgress.visibility = View.VISIBLE
        updateProgress.progress = 0
        progressText.visibility = View.VISIBLE
        progressText.text = "准备下载…"
        actionBtn.visibility = View.GONE

        io.execute {
            val target = File(cacheDir, "updates/update.apk")
            target.parentFile?.mkdirs()
            if (target.exists()) target.delete()

            var success = false
            var errorMessage = "下载失败"
            try {
                val conn = (URL(url).openConnection() as HttpURLConnection).apply {
                    instanceFollowRedirects = true
                    connectTimeout = 15_000
                    readTimeout = 60_000
                    setRequestProperty("User-Agent", "XitijiApp")
                    setRequestProperty("Accept", "application/octet-stream")
                }
                val code = conn.responseCode
                if (code !in 200..299) {
                    throw IllegalStateException("服务器返回 $code")
                }
                val contentLength = conn.contentLengthLong.takeIf { it > 0 } ?: release.apkSize
                conn.inputStream.use { input ->
                    FileOutputStream(target).use { output ->
                        val buffer = ByteArray(64 * 1024)
                        var downloaded = 0L
                        var lastPercent = -1
                        while (true) {
                            val read = input.read(buffer)
                            if (read <= 0) break
                            output.write(buffer, 0, read)
                            downloaded += read
                            if (contentLength > 0) {
                                val percent = ((downloaded * 100) / contentLength).toInt().coerceIn(0, 100)
                                if (percent != lastPercent) {
                                    lastPercent = percent
                                    runOnUiThread {
                                        if (!isFinishing && !isDestroyed) {
                                            updateProgress.progress = percent
                                            progressText.text =
                                                "正在下载 $percent% · ${formatSize(downloaded)} / ${formatSize(contentLength)}"
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
                success = target.length() > 0
                if (!success) errorMessage = "下载的文件为空"
            } catch (e: Exception) {
                errorMessage = e.message ?: "下载失败"
            }

            if (success) {
                val valid = validateApk(target)
                if (valid != null) {
                    success = false
                    errorMessage = valid
                }
            }

            runOnUiThread {
                if (isFinishing || isDestroyed) return@runOnUiThread
                downloading = false
                if (success) {
                    showReady(release, target, autoInstall = true)
                } else {
                    setStatus(
                        "下载失败",
                        errorMessage,
                        R.drawable.ic_close,
                        "#FFEF4444"
                    )
                    actionBtn.visibility = View.VISIBLE
                    actionBtn.text = "重试下载"
                    actionBtn.setOnClickListener { startDownload(release) }
                    progressText.visibility = View.VISIBLE
                    progressText.text = "下载失败，请重试"
                }
            }
        }
    }

    private fun validateApk(file: File): String? {
        return try {
            val info = packageManager.getPackageArchiveInfo(file.absolutePath, 0)
                ?: return "下载的文件不是有效的安装包"
            if (info.packageName != packageName) {
                return "安装包不属于当前应用"
            }
            val code = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                info.longVersionCode
            } else {
                @Suppress("DEPRECATION")
                info.versionCode.toLong()
            }
            if (code <= currentVersionCode) {
                return "安装包版本号不高于当前版本"
            }
            null
        } catch (e: Exception) {
            "无法校验安装包：${e.message}"
        }
    }

    // ---------------- 安装 ----------------

    private fun installUpdate() {
        val file = downloadedFile ?: return
        if (!file.exists()) {
            toast("安装包不存在，请重新下载")
            return
        }
        if (!canInstallPackages()) {
            pendingInstall = true
            MaterialAlertDialogBuilder(this)
                .setTitle("需要安装权限")
                .setMessage("请允许“习题记”安装未知应用，然后返回本页面继续安装。")
                .setNegativeButton("取消", null)
                .setPositiveButton("去设置") { _, _ ->
                    try {
                        startActivity(
                            Intent(
                                Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                                Uri.parse("package:$packageName")
                            )
                        )
                    } catch (e: Exception) {
                        toast("无法打开安装权限设置")
                    }
                }
                .show()
            return
        }
        try {
            val uri = FileProvider.getUriForFile(this, "$packageName.fileprovider", file)
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, "application/vnd.android.package-archive")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            startActivity(intent)
        } catch (e: Exception) {
            toast("无法启动安装程序：${e.message}")
        }
    }

    private fun canInstallPackages(): Boolean {
        return Build.VERSION.SDK_INT < Build.VERSION_CODES.O ||
            packageManager.canRequestPackageInstalls()
    }

    // ---------------- GitHub ----------------

    private class NoReleaseException : Exception("no release")

    private data class ReleaseInfo(
        val tag: String,
        val notes: String,
        val apkUrl: String?,
        val apkSize: Long,
        val htmlUrl: String
    )

    private fun fetchLatestRelease(): ReleaseInfo? {
        val conn = (URL(API_LATEST).openConnection() as HttpURLConnection).apply {
            connectTimeout = 12_000
            readTimeout = 15_000
            setRequestProperty("User-Agent", "XitijiApp")
            setRequestProperty("Accept", "application/vnd.github+json")
        }
        val code = conn.responseCode
        if (code == 404) throw NoReleaseException()
        if (code == 403) throw Exception("GitHub 访问频率超限，请稍后再试")
        if (code !in 200..299) throw Exception("HTTP $code")
        val body = conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
        val json = JSONObject(body)
        val tag = json.optString("tag_name", "").ifBlank { return null }
        val notes = json.optString("body", "")
        val htmlUrl = json.optString("html_url", RELEASES_PAGE)

        val assets = json.optJSONArray("assets")
        var apkUrl: String? = null
        var apkSize = 0L
        if (assets != null) {
            for (i in 0 until assets.length()) {
                val asset = assets.optJSONObject(i) ?: continue
                val name = asset.optString("name", "")
                if (name.endsWith(".apk", true)) {
                    apkUrl = asset.optString("browser_download_url", null)
                    apkSize = asset.optLong("size", 0L)
                    break
                }
            }
        }
        return ReleaseInfo(tag, notes, apkUrl, apkSize, htmlUrl)
    }

    private fun compareVersions(latest: String, current: String): Int {
        val a = numbers(latest)
        val b = numbers(current)
        val size = maxOf(a.size, b.size)
        for (i in 0 until size) {
            val left = a.getOrElse(i) { 0 }
            val right = b.getOrElse(i) { 0 }
            if (left != right) return if (left > right) 1 else -1
        }
        return 0
    }

    private fun numbers(version: String): List<Int> =
        Regex("\\d+").findAll(version).mapNotNull { it.value.toIntOrNull() }.toList()

    private fun formatSize(bytes: Long): String {
        if (bytes <= 0) return "0 B"
        if (bytes < 1024) return "$bytes B"
        val kb = bytes / 1024.0
        if (kb < 1024) return String.format(java.util.Locale.US, "%.1f KB", kb)
        val mb = kb / 1024.0
        if (mb < 1024) return String.format(java.util.Locale.US, "%.1f MB", mb)
        return String.format(java.util.Locale.US, "%.2f GB", mb / 1024.0)
    }

    private fun setCheckEnabled(enabled: Boolean) {
        checkBtn.isEnabled = enabled
        checkBtn.isClickable = enabled
        checkBtn.alpha = if (enabled) 1f else 0.5f
    }

    private fun openUrl(url: String) {
        try {
            startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
        } catch (e: Exception) {
            toast("无法打开浏览器")
        }
    }

    companion object {
        private const val API_LATEST =
            "https://api.github.com/repos/xxoolqq/xitijiAppAndroid/releases/latest"
        private const val RELEASES_PAGE =
            "https://github.com/xxoolqq/xitijiAppAndroid/releases"
    }
}
