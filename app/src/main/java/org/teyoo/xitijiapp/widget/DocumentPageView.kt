package org.teyoo.xitijiapp.widget

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.util.AttributeSet
import android.view.View
import kotlin.math.min

/**
 * Preview surface behind the crop frame on the capture screen.
 *
 * When a captured bitmap is supplied (see [image]) it is drawn fit-to-view; otherwise a
 * stylised "exam paper" placeholder is drawn so the crop UI always has something to frame.
 * In base.apk the equivalent is
 * `com.ucpro.feature.study.main.detector.image.longcrop.widget.LongImagePreviewView`.
 */
class DocumentPageView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr) {

    private val bitmapPaint = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)
    private val pagePaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val linePaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val page = RectF()
    private val dst = RectF()

    /** Captured photo shown instead of the placeholder page. Null = placeholder. */
    var image: Bitmap? = null
        set(value) {
            field = value
            invalidate()
        }

    init {
        pagePaint.color = 0xFFFDFDFB.toInt()
        pagePaint.setShadowLayer(dp(8f), 0f, dp(4f), 0x66000000)
        setLayerType(LAYER_TYPE_SOFTWARE, null)
        linePaint.color = 0xFFB9BDC4.toInt()
        linePaint.strokeWidth = dp(1.2f)
        titlePaint.color = 0xFF6E737B.toInt()
        titlePaint.strokeWidth = dp(1.8f)
    }

    /** Rect (in this view's coordinates) where the bitmap is drawn, or null when there is no image. */
    fun getImageDstRect(): RectF? {
        val current = image ?: return null
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return null
        val iw = current.width.toFloat()
        val ih = current.height.toFloat()
        val scale = min(w / iw, h / ih)
        val dw = iw * scale
        val dh = ih * scale
        val left = (w - dw) / 2f
        val top = (h - dh) / 2f
        return RectF(left, top, left + dw, top + dh)
    }

    private fun dp(v: Float): Float = v * resources.displayMetrics.density

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return

        val current = image
        if (current != null) {
            drawBitmapFit(canvas, current, w, h)
            return
        }
        drawPlaceholderPage(canvas, w, h)
    }

    private fun drawBitmapFit(canvas: Canvas, bitmap: Bitmap, w: Float, h: Float) {
        val iw = bitmap.width.toFloat()
        val ih = bitmap.height.toFloat()
        val scale = min(w / iw, h / ih)
        val dw = iw * scale
        val dh = ih * scale
        val left = (w - dw) / 2f
        val top = (h - dh) / 2f
        dst.set(left, top, left + dw, top + dh)
        canvas.drawBitmap(bitmap, null, dst, bitmapPaint)
    }

    private fun drawPlaceholderPage(canvas: Canvas, w: Float, h: Float) {
        var pageW = min(w, h * 0.72f)
        var pageH = pageW / 0.72f
        if (pageH > h) {
            pageH = h
            pageW = pageH * 0.72f
        }
        val left = (w - pageW) / 2f
        val top = (h - pageH) / 2f
        page.set(left, top, left + pageW, top + pageH)
        canvas.drawRoundRect(page, dp(4f), dp(4f), pagePaint)

        val pad = dp(22f)
        val baseX = page.left + pad
        val right = page.right - pad
        var y = page.top + dp(28f)

        canvas.drawLine(baseX, y, baseX + pageW * 0.42f, y, titlePaint) // title
        y += dp(22f)

        var i = 0
        while (y < page.bottom - dp(24f)) {
            var x = baseX
            var len = right - x
            if (i % 7 == 3) x += dp(16f)            // indented paragraph
            if (i % 9 == 5) len *= 0.5f             // short line
            canvas.drawLine(x, y, x + len, y, linePaint)
            y += dp(11f)
            i++
        }
    }
}
