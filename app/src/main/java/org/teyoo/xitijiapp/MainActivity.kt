package org.teyoo.xitijiapp

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Typeface
import android.os.Bundle
import android.view.View
import android.widget.FrameLayout
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import java.io.File
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors

/**
 * Screen 1 — "夸克相机" camera home, with a live CameraX preview behind the UI.
 *
 * Mirrors the native implementation found in base.apk
 * (`com.ucpro.feature.study.home.tab.HomeCameraMenuView` +
 * `HomeCameraSettingView` + `camera_bottom_tool_bar.xml`).
 */
class MainActivity : AppCompatActivity() {

    private lateinit var previewView: PreviewView
    private lateinit var cameraExecutor: ExecutorService
    private var imageCapture: ImageCapture? = null
    private var capturing = false

    private val requestCamera = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) startCamera() else toast(getString(R.string.app_name))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        App.restoreNativeDensity(this)
        setContentView(R.layout.activity_main)

        // 底部操作栏避开系统导航栏，避免快门被遮挡
        val bottomBar = findViewById<View>(R.id.bottom_action_bar)
        ViewCompat.setOnApplyWindowInsetsListener(bottomBar) { v, insets ->
            val navBottom = insets.getInsets(WindowInsetsCompat.Type.navigationBars()).bottom
            val lp = v.layoutParams as FrameLayout.LayoutParams
            if (lp.bottomMargin != navBottom) {
                lp.bottomMargin = navBottom
                v.layoutParams = lp
            }
            insets
        }
        ViewCompat.requestApplyInsets(bottomBar)

        // 标题固定在状态栏下方 20dp 处
        val topBar = findViewById<View>(R.id.top_bar)
        ViewCompat.setOnApplyWindowInsetsListener(topBar) { v, insets ->
            val statusTop = insets.getInsets(WindowInsetsCompat.Type.statusBars()).top
            val target = statusTop + (20 * resources.displayMetrics.density).toInt()
            if (v.paddingTop != target) {
                v.setPadding(v.paddingLeft, target, v.paddingRight, v.paddingBottom)
            }
            insets
        }
        ViewCompat.requestApplyInsets(topBar)

        previewView = findViewById(R.id.camera_preview)
        cameraExecutor = Executors.newSingleThreadExecutor()

        for (id in MODE_IDS) {
            findViewById<TextView>(id).setOnClickListener { selectMode(id) }
        }
        for (id in TAB_IDS) {
            findViewById<TextView>(id).setOnClickListener { selectBottomTab(id) }
        }

        findViewById<View>(R.id.btn_close).setOnClickListener { finish() }
        findViewById<View>(R.id.quick_deep).setOnClickListener { toast(getString(R.string.quick_deep)) }
        findViewById<View>(R.id.quick_fast).setOnClickListener { toast(getString(R.string.quick_fast)) }
        findViewById<View>(R.id.action_history).setOnClickListener {
            startActivity(Intent(this, HistoryActivity::class.java))
        }
        findViewById<View>(R.id.action_study).setOnClickListener { toast(getString(R.string.action_study)) }
        findViewById<View>(R.id.action_float).setOnClickListener { toast(getString(R.string.action_float_search)) }
        findViewById<View>(R.id.dashed_box).setOnClickListener { takePhoto() }

        findViewById<View>(R.id.btn_capture).setOnClickListener { takePhoto() }
        // no image -> placeholder page
        findViewById<View>(R.id.action_album).setOnClickListener { openCrop(null) }

        selectMode(R.id.mode_single)
        selectBottomTab(R.id.tab_question)

        if (ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA)
            == PackageManager.PERMISSION_GRANTED
        ) {
            startCamera()
        } else {
            requestCamera.launch(Manifest.permission.CAMERA)
        }
    }

    // ---------------- CameraX ----------------

    private fun startCamera() {
        val future = ProcessCameraProvider.getInstance(this)
        future.addListener({
            try {
                val provider = future.get()

                val preview = Preview.Builder().build()
                preview.surfaceProvider = previewView.surfaceProvider

                imageCapture = ImageCapture.Builder()
                    .setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY)
                    .build()

                provider.unbindAll()
                provider.bindToLifecycle(
                    this,
                    CameraSelector.DEFAULT_BACK_CAMERA,
                    preview,
                    imageCapture
                )
            } catch (e: Exception) {
                // No usable camera (e.g. emulator) -> keep the dark gradient fallback.
                imageCapture = null
            }
        }, ContextCompat.getMainExecutor(this))
    }

    private fun takePhoto() {
        if (capturing) return
        val capture = imageCapture
        if (capture == null) {
            openCrop(null)
            return
        }
        capturing = true
        val file = File(cacheDir, "capture_${System.currentTimeMillis()}.jpg")
        val options = ImageCapture.OutputFileOptions.Builder(file).build()
        capture.takePicture(options, cameraExecutor, object : ImageCapture.OnImageSavedCallback {
            override fun onImageSaved(outputFileResults: ImageCapture.OutputFileResults) {
                runOnUiThread {
                    capturing = false
                    openCrop(file.absolutePath)
                }
            }

            override fun onError(exception: ImageCaptureException) {
                runOnUiThread {
                    capturing = false
                    openCrop(null)
                }
            }
        })
    }

    override fun onDestroy() {
        super.onDestroy()
        cameraExecutor.shutdown()
    }

    override fun onResume() {
        super.onResume()
        App.restoreNativeDensity(this)
    }

    // ---------------- UI ----------------

    private fun selectMode(selected: Int) {
        for (id in MODE_IDS) {
            val tv = findViewById<TextView>(id)
            val on = id == selected
            tv.setBackgroundResource(if (on) R.drawable.bg_tab_selected else 0)
            tv.setTextColor(ContextCompat.getColor(this, if (on) R.color.white else R.color.qk_text_primary))
            tv.setTypeface(null, if (on) Typeface.BOLD else Typeface.NORMAL)
        }
    }

    private fun selectBottomTab(selected: Int) {
        for (id in TAB_IDS) {
            val tv = findViewById<TextView>(id)
            val on = id == selected
            tv.setTextColor(ContextCompat.getColor(this, if (on) R.color.white else R.color.qk_tab_unselected))
            tv.setTypeface(null, if (on) Typeface.BOLD else Typeface.NORMAL)
        }
    }

    private fun openCrop(imagePath: String?) {
        val intent = Intent(this, CropActivity::class.java)
        if (imagePath != null) {
            intent.putExtra(CropActivity.EXTRA_IMAGE_PATH, imagePath)
        }
        startActivity(intent)
    }

    private fun toast(s: String) {
        Toast.makeText(this, s, Toast.LENGTH_SHORT).show()
    }

    private companion object {
        val MODE_IDS = intArrayOf(
            R.id.mode_whole, R.id.mode_single, R.id.mode_guide, R.id.mode_wrong
        )
        val TAB_IDS = intArrayOf(
            R.id.tab_translate, R.id.tab_correct, R.id.tab_question, R.id.tab_ask_ai, R.id.tab_scan
        )
    }
}
