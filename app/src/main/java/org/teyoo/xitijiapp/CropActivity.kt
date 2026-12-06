package org.teyoo.xitijiapp

import android.Manifest
import android.content.ContentValues
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.graphics.RectF
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.provider.MediaStore
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import org.teyoo.xitijiapp.widget.CropOverlayView
import org.teyoo.xitijiapp.widget.DocumentPageView
import java.io.File
import java.io.FileOutputStream
import java.io.OutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors

/**
 * Screen 2 — capture result. The confirm button crops the captured photo to the
 * on-screen frame and saves it to the system gallery (MediaStore, Pictures/QuarkCopy).
 */
class CropActivity : AppCompatActivity() {

    private lateinit var doc: DocumentPageView
    private lateinit var overlay: CropOverlayView
    private lateinit var io: ExecutorService
    private lateinit var confirmButton: android.view.View
    private lateinit var confirmIcon: android.view.View
    private lateinit var confirmSpinner: android.widget.ProgressBar

    private var saving = false
    private var pending: Bitmap? = null

    private val requestWrite = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        val bitmap = pending
        pending = null
        if (bitmap != null && granted) {
            save(bitmap)
        } else {
            Toast.makeText(this, "没有存储权限，无法保存", Toast.LENGTH_SHORT).show()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        App.restoreNativeDensity(this)
        setContentView(R.layout.activity_crop)
        io = Executors.newSingleThreadExecutor()

        doc = findViewById(R.id.doc_page)
        overlay = findViewById(R.id.crop_overlay)
        confirmButton = findViewById(R.id.btn_confirm)
        confirmIcon = findViewById(R.id.confirmIcon)
        confirmSpinner = findViewById(R.id.confirmSpinner)
        showCapturedImage()

        findViewById<android.view.View>(R.id.btn_retake).setOnClickListener { finish() }
        findViewById<android.view.View>(R.id.btn_rotate).setOnClickListener { rotateImage() }
        confirmButton.setOnClickListener { onConfirm() }
    }

    override fun onDestroy() {
        super.onDestroy()
        io.shutdown()
    }

    override fun onResume() {
        super.onResume()
        App.restoreNativeDensity(this)
    }

    private fun showCapturedImage() {
        val path = intent.getStringExtra(EXTRA_IMAGE_PATH) ?: return
        try {
            val bounds = BitmapFactory.Options()
            bounds.inJustDecodeBounds = true
            BitmapFactory.decodeFile(path, bounds)
            var sample = 1
            while (bounds.outWidth / sample > 2048) sample *= 2
            val opts = BitmapFactory.Options()
            opts.inSampleSize = sample
            BitmapFactory.decodeFile(path, opts)?.let { doc.image = it }
        } catch (ignored: Exception) {
            // Fall back to the placeholder page.
        }
    }

    private fun rotateImage() {
        val src = doc.image ?: return
        val matrix = Matrix().apply { postRotate(90f) }
        doc.image = Bitmap.createBitmap(src, 0, 0, src.width, src.height, matrix, true)
    }

    /** Confirm: crop to the frame, then save to the gallery. */
    private fun onConfirm() {
        if (saving) return
        val cropped = buildCroppedBitmap()
        if (cropped == null) {
            Toast.makeText(this, "请把取景框放在图片上", Toast.LENGTH_SHORT).show()
            return
        }
        if (Build.VERSION.SDK_INT <= Build.VERSION_CODES.P &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.WRITE_EXTERNAL_STORAGE)
            != PackageManager.PERMISSION_GRANTED
        ) {
            pending = cropped
            requestWrite.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE)
            return
        }
        save(cropped)
    }

    /** Map the on-screen crop frame onto the displayed bitmap and crop it. */
    private fun buildCroppedBitmap(): Bitmap? {
        val bmp = doc.image ?: return null

        val docLoc = IntArray(2)
        val ovlLoc = IntArray(2)
        doc.getLocationInWindow(docLoc)
        overlay.getLocationInWindow(ovlLoc)

        val crop = overlay.getCropRect()                       // overlay (screen) coords
        crop.offset((ovlLoc[0] - docLoc[0]).toFloat(), (ovlLoc[1] - docLoc[1]).toFloat()) // -> document-view coords

        val imgDst = doc.getImageDstRect() ?: return null
        if (!crop.intersect(imgDst)) return null               // no overlap with the image

        val sx = bmp.width / imgDst.width()
        val sy = bmp.height / imgDst.height()

        var left = Math.round((crop.left - imgDst.left) * sx)
        var top = Math.round((crop.top - imgDst.top) * sy)
        var w = Math.round(crop.width() * sx)
        var h = Math.round(crop.height() * sy)

        left = left.coerceIn(0, bmp.width - 1)
        top = top.coerceIn(0, bmp.height - 1)
        w = w.coerceIn(1, bmp.width - left)
        h = h.coerceIn(1, bmp.height - top)

        return Bitmap.createBitmap(bmp, left, top, w, h)
    }

    private fun save(bitmap: Bitmap) {
        saving = true
        confirmButton.isEnabled = false
        confirmButton.alpha = 0.7f
        confirmIcon.visibility = android.view.View.GONE
        confirmSpinner.visibility = android.view.View.VISIBLE
        val name = "QuarkCopy_" +
            SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date()) + ".jpg"
        io.execute {
            val ok = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                saveViaMediaStore(bitmap, name)
            } else {
                saveLegacy(bitmap, name)
            }
            runOnUiThread {
                saving = false
                confirmButton.isEnabled = true
                confirmButton.alpha = 1f
                confirmIcon.visibility = android.view.View.VISIBLE
                confirmSpinner.visibility = android.view.View.GONE
                Toast.makeText(
                    this,
                    if (ok) "已保存到相册" else "保存失败",
                    Toast.LENGTH_SHORT
                ).show()
                if (ok) finish()
            }
        }
    }

    /** API 29+ : scoped storage, no permission required. */
    private fun saveViaMediaStore(bitmap: Bitmap, name: String): Boolean {
        val values = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, name)
            put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
            put(
                MediaStore.Images.Media.RELATIVE_PATH,
                Environment.DIRECTORY_PICTURES + "/QuarkCopy"
            )
            put(MediaStore.Images.Media.IS_PENDING, 1)
        }
        var uri: Uri? = null
        return try {
            uri = contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
                ?: return false
            val os: OutputStream = contentResolver.openOutputStream(uri) ?: return false
            os.use { bitmap.compress(Bitmap.CompressFormat.JPEG, 95, it) }
            values.clear()
            values.put(MediaStore.Images.Media.IS_PENDING, 0)
            contentResolver.update(uri, values, null, null)
            true
        } catch (e: Exception) {
            uri?.let {
                try {
                    contentResolver.delete(it, null, null)
                } catch (ignored: Exception) {
                }
            }
            false
        }
    }

    /** API <= 28 : write to the public Pictures dir + tell the media scanner. */
    private fun saveLegacy(bitmap: Bitmap, name: String): Boolean {
        return try {
            val dir = File(
                Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES),
                "QuarkCopy"
            )
            if (!dir.exists() && !dir.mkdirs()) return false
            val out = File(dir, name)
            FileOutputStream(out).use { fos ->
                bitmap.compress(Bitmap.CompressFormat.JPEG, 95, fos)
            }
            MediaScannerConnection.scanFile(
                this,
                arrayOf(out.absolutePath),
                arrayOf("image/jpeg"),
                null
            )
            true
        } catch (e: Exception) {
            false
        }
    }

    companion object {
        const val EXTRA_IMAGE_PATH = "extra_image_path"
    }
}
