package org.teyoo.xitijiapp.widget

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.util.AttributeSet
import android.view.MotionEvent
import android.view.View
import org.teyoo.xitijiapp.R

/**
 * Crop frame overlay: dims everything outside the crop rect, draws the four corner
 * brackets and the "每次只框一道题，效果更好哦" hint, and lets the user drag / resize.
 * This is the clone of the original's `CommonCropView` / `CameraCropView`.
 */
class CropOverlayView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr) {

    private val crop = RectF()
    private val startRect = RectF()
    private val dim = Paint(Paint.ANTI_ALIAS_FLAG)
    private val bracket = Paint(Paint.ANTI_ALIAS_FLAG)
    private val hint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val bracketLen: Float
    private val touchSlop: Float

    private var initialized = false
    private var mode = NONE
    private var downX = 0f
    private var downY = 0f

    init {
        dim.color = 0x8C000000.toInt()

        bracket.color = Color.WHITE
        bracket.style = Paint.Style.STROKE
        bracket.strokeWidth = dp(3f)
        bracket.strokeCap = Paint.Cap.ROUND

        hint.color = Color.WHITE
        hint.textSize = dp(16f)
        hint.isFakeBoldText = true
        hint.textAlign = Paint.Align.CENTER

        bracketLen = dp(24f)
        touchSlop = dp(30f)
    }

    private fun dp(v: Float): Float = v * resources.displayMetrics.density

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        if (!initialized && w > 0 && h > 0) {
            crop.set(w * 0.09f, h * 0.30f, w * 0.91f, h * 0.66f)
            initialized = true
        }
    }

    fun getCropRect(): RectF = RectF(crop)

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat()
        val h = height.toFloat()
        if (w == 0f || h == 0f) return

        canvas.drawRect(0f, 0f, w, crop.top, dim)
        canvas.drawRect(0f, crop.bottom, w, h, dim)
        canvas.drawRect(0f, crop.top, crop.left, crop.bottom, dim)
        canvas.drawRect(crop.right, crop.top, w, crop.bottom, dim)

        drawBracket(canvas, crop.left, crop.top, 1, 1)
        drawBracket(canvas, crop.right, crop.top, -1, 1)
        drawBracket(canvas, crop.left, crop.bottom, 1, -1)
        drawBracket(canvas, crop.right, crop.bottom, -1, -1)

        var ty = crop.top - dp(18f)
        if (ty < dp(48f)) ty = crop.top + dp(30f)
        canvas.drawText(context.getString(R.string.crop_hint), w / 2f, ty, hint)
    }

    private fun drawBracket(c: Canvas, x: Float, y: Float, sx: Int, sy: Int) {
        c.drawLine(x, y, x + sx * bracketLen, y, bracket)
        c.drawLine(x, y, x, y + sy * bracketLen, bracket)
    }

    override fun onTouchEvent(e: MotionEvent): Boolean {
        val x = e.x
        val y = e.y
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                downX = x
                downY = y
                startRect.set(crop)
                mode = hitTest(x, y)
                return mode != NONE
            }
            MotionEvent.ACTION_MOVE -> {
                if (mode == NONE) return false
                apply(x, y)
                invalidate()
                return true
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                mode = NONE
                return true
            }
            else -> return super.onTouchEvent(e)
        }
    }

    private fun hitTest(x: Float, y: Float): Int {
        if (near(x, y, crop.left, crop.top)) return TL
        if (near(x, y, crop.right, crop.top)) return TR
        if (near(x, y, crop.left, crop.bottom)) return BL
        if (near(x, y, crop.right, crop.bottom)) return BR
        if (crop.contains(x, y)) return MOVE
        return NONE
    }

    private fun near(x: Float, y: Float, cx: Float, cy: Float): Boolean =
        kotlin.math.abs(x - cx) < touchSlop && kotlin.math.abs(y - cy) < touchSlop

    private fun apply(x: Float, y: Float) {
        val dx = x - downX
        val dy = y - downY
        val min = dp(80f)
        val l = startRect.left
        val t = startRect.top
        val r = startRect.right
        val b = startRect.bottom
        when (mode) {
            MOVE -> {
                val nl = (l + dx).coerceAtMost(width - (r - l)).coerceAtLeast(0f)
                val nt = (t + dy).coerceAtMost(height - (b - t)).coerceAtLeast(0f)
                crop.set(nl, nt, nl + (r - l), nt + (b - t))
            }
            TL -> crop.set(
                (l + dx).coerceAtMost(r - min), (t + dy).coerceAtMost(b - min), r, b
            )
            TR -> crop.set(
                l, (t + dy).coerceAtMost(b - min), (r + dx).coerceAtLeast(l + min), b
            )
            BL -> crop.set(
                (l + dx).coerceAtMost(r - min), t, r, (b + dy).coerceAtLeast(t + min)
            )
            BR -> crop.set(
                l, t, (r + dx).coerceAtLeast(l + min), (b + dy).coerceAtLeast(t + min)
            )
        }
        if (crop.left < 0) crop.offset(-crop.left, 0f)
        if (crop.top < 0) crop.offset(0f, -crop.top)
        if (crop.right > width) crop.offset(width - crop.right, 0f)
        if (crop.bottom > height) crop.offset(0f, height - crop.bottom)
    }

    private companion object {
        const val NONE = 0
        const val MOVE = 1
        const val TL = 2
        const val TR = 3
        const val BL = 4
        const val BR = 5
    }
}
