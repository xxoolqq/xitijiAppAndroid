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
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import org.teyoo.xitijiapp.data.AppDatabase
import org.teyoo.xitijiapp.data.CaptureRecord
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
    private lateinit var subjectValue: TextView

    private var saving = false
    private var pending: Bitmap? = null
    private var subject = ""
    private var pendingSubject = ""

    private data class SavedImage(val uri: String, val name: String, val sizeBytes: Long)

    private val requestWrite = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        val bitmap = pending
        pending = null
        if (bitmap != null && granted) {
            save(bitmap, pendingSubject)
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
        subjectValue = findViewById(R.id.subjectValue)
        showCapturedImage()

        findViewById<android.view.View>(R.id.subjectRow).setOnClickListener { showSubjectSheet() }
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

    private fun showSubjectSheet() {
        Sheets.subject(this, subject.ifBlank { null }) { picked ->
            subject = picked
            subjectValue.text = picked
            subjectValue.setTextColor(ContextCompat.getColor(this, R.color.ctb_text))
        }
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
        if (subject.isBlank()) {
            Toast.makeText(this, "请先选择学科", Toast.LENGTH_SHORT).show()
            showSubjectSheet()
            return
        }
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
            pendingSubject = subject
            requestWrite.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE)
            return
        }
        save(cropped, subject)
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

    private fun save(bitmap: Bitmap, chosenSubject: String) {
        saving = true
        confirmButton.isEnabled = false
        confirmButton.alpha = 0.7f
        confirmIcon.visibility = android.view.View.GONE
        confirmSpinner.visibility = android.view.View.VISIBLE
        val name = "QuarkCopy_" +
            SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date()) + ".jpg"
        val appContext = applicationContext
        io.execute {
            val saved = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                saveViaMediaStore(bitmap, name)
            } else {
                saveLegacy(bitmap, name)
            }
            var metadataOk = false
            if (saved != null) {
                try {
                    val record = CaptureRecord().apply {
                        subject = chosenSubject
                        method = "单题"
                        imageUri = saved.uri
                        displayName = saved.name
                        mimeType = "image/jpeg"
                        width = bitmap.width
                        height = bitmap.height
                        sizeBytes = saved.sizeBytes
                        createdAt = System.currentTimeMillis()
                    }
                    AppDatabase.get(appContext).captureRecordDao().insert(record)
                    metadataOk = true
                } catch (e: Exception) {
                    android.util.Log.e("CropActivity", "insert capture record failed", e)
                }
            }
            runOnUiThread {
                saving = false
                confirmButton.isEnabled = true
                confirmButton.alpha = 1f
                confirmIcon.visibility = android.view.View.VISIBLE
                confirmSpinner.visibility = android.view.View.GONE
                val message = when {
                    saved == null -> "保存失败"
                    metadataOk -> "已保存到相册"
                    else -> "图片已保存，记录写入失败"
                }
                Toast.makeText(this, message, Toast.LENGTH_SHORT).show()
                if (saved != null) finish()
            }
        }
    }

    /** API 29+ : scoped storage, no permission required. */
    private fun saveViaMediaStore(bitmap: Bitmap, name: String): SavedImage? {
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
                ?: return null
            val os: OutputStream = contentResolver.openOutputStream(uri) ?: return null
            os.use { bitmap.compress(Bitmap.CompressFormat.JPEG, 95, it) }
            values.clear()
            values.put(MediaStore.Images.Media.IS_PENDING, 0)
            contentResolver.update(uri, values, null, null)
            SavedImage(uri.toString(), name, querySize(uri))
        } catch (e: Exception) {
            uri?.let {
                try {
                    contentResolver.delete(it, null, null)
                } catch (ignored: Exception) {
                }
            }
            null
        }
    }

    /** API <= 28 : write to the public Pictures dir + tell the media scanner. */
    private fun saveLegacy(bitmap: Bitmap, name: String): SavedImage? {
        return try {
            val dir = File(
                Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES),
                "QuarkCopy"
            )
            if (!dir.exists() && !dir.mkdirs()) return null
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
            SavedImage(Uri.fromFile(out).toString(), name, out.length())
        } catch (e: Exception) {
            null
        }
    }

    private fun querySize(uri: Uri): Long {
        return try {
            contentResolver.query(
                uri,
                arrayOf(MediaStore.Images.Media.SIZE),
                null,
                null,
                null
            )?.use { cursor ->
                if (cursor.moveToFirst()) cursor.getLong(0) else 0L
            } ?: 0L
        } catch (e: Exception) {
            0L
        }
    }

    companion object {
        const val EXTRA_IMAGE_PATH = "extra_image_path"
    }
}
