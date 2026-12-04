package org.teyoo.xitijiapp

import android.content.Intent
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import android.view.View
import android.view.ViewGroup
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.updatePadding

/**
 * 所有业务页面的基类。
 *
 * 设计稿宽度 750rpx：把 density 改写成 screenWidthPx / 750，
 * 这样布局里的 dp / sp 数值可以直接照抄 WXSS 的 rpx 数值，实现像素级还原。
 */
open class BaseActivity : AppCompatActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        applyDesignWidth()
        super.onCreate(savedInstanceState)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        window.statusBarColor = Color.TRANSPARENT
        window.navigationBarColor = Color.TRANSPARENT
        WindowCompat.getInsetsController(window, window.decorView).apply {
            isAppearanceLightStatusBars = true
            isAppearanceLightNavigationBars = true
        }
    }

    override fun onResume() {
        super.onResume()
        applyDesignWidth()
    }

    override fun onContentChanged() {
        super.onContentChanged()
        window.decorView.post { disableFocusHighlights(window.decorView) }
    }

    /** 触屏应用：去掉键盘焦点的高亮底色（否则启动时首个可点控件会带一块灰底）。 */
    private fun disableFocusHighlights(view: View) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            view.defaultFocusHighlightEnabled = false
        }
        if (view is ViewGroup) {
            for (i in 0 until view.childCount) disableFocusHighlights(view.getChildAt(i))
        }
    }

    /** 750 设计宽 -> 屏幕像素：1dp == 1rpx */
    protected fun applyDesignWidth() {
        val dm = resources.displayMetrics
        val target = dm.widthPixels / 750f
        if (target <= 0f) return
        if (kotlin.math.abs(dm.density - target) > 0.001f) {
            dm.density = target
            dm.scaledDensity = target
            dm.densityDpi = (target * 160f).toInt()
        }
    }

    /** 固定高度的顶栏：height = baseDp + 状态栏高度（等价于 calc(108rpx + env(safe-area-inset-top))）。 */
    protected fun sizeTopBar(view: View, baseHeightDp: Float) {
        ViewCompat.setOnApplyWindowInsetsListener(view) { v, insets ->
            val top = insets.getInsets(WindowInsetsCompat.Type.statusBars()).top
            val lp = v.layoutParams
            lp.height = (baseHeightDp * resources.displayMetrics.density).toInt() + top
            v.layoutParams = lp
            v.setPadding(v.paddingLeft, top, v.paddingRight, v.paddingBottom)
            insets
        }
        ViewCompat.requestApplyInsets(view)
    }

    /** 固定高度的底栏：height = baseDp + 导航栏高度，底部 padding 同步。 */
    protected fun sizeBottomBar(view: View, baseHeightDp: Float) {
        val baseLeft = view.paddingLeft
        val baseRight = view.paddingRight
        ViewCompat.setOnApplyWindowInsetsListener(view) { v, insets ->
            val bottom = insets.getInsets(WindowInsetsCompat.Type.navigationBars()).bottom
            val lp = v.layoutParams
            lp.height = (baseHeightDp * resources.displayMetrics.density).toInt() + bottom
            v.layoutParams = lp
            v.setPadding(baseLeft, 0, baseRight, bottom)
            insets
        }
        ViewCompat.requestApplyInsets(view)
    }

    /** 把状态栏高度补到某个 View 的顶部（等价于 WXSS env(safe-area-inset-top)）。 */
    protected fun padStatusBarTop(view: View) {
        val baseTop = view.paddingTop
        ViewCompat.setOnApplyWindowInsetsListener(view) { v, insets ->
            val top = insets.getInsets(WindowInsetsCompat.Type.statusBars()).top
            v.updatePadding(top = baseTop + top)
            insets
        }
        ViewCompat.requestApplyInsets(view)
    }

    /** 把导航栏高度补到某个 View 的底部（等价于 WXSS env(safe-area-inset-bottom)）。 */
    protected fun padNavigationBarBottom(view: View) {
        val baseBottom = view.paddingBottom
        ViewCompat.setOnApplyWindowInsetsListener(view) { v, insets ->
            val bottom = insets.getInsets(WindowInsetsCompat.Type.navigationBars()).bottom
            v.updatePadding(bottom = baseBottom + bottom)
            insets
        }
        ViewCompat.requestApplyInsets(view)
    }

    /** 同时处理状态栏 / 导航栏，用于整页容器。 */
    protected fun padSystemBars(view: View) {
        val baseTop = view.paddingTop
        val baseBottom = view.paddingBottom
        ViewCompat.setOnApplyWindowInsetsListener(view) { v, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            v.updatePadding(top = baseTop + bars.top, bottom = baseBottom + bars.bottom)
            insets
        }
        ViewCompat.requestApplyInsets(view)
    }

    protected fun toast(message: String?) {
        if (message.isNullOrBlank()) return
        Toast.makeText(this, message, Toast.LENGTH_SHORT).show()
    }

    protected fun requireLogin(): Boolean {
        if (Session.isLoggedIn) return true
        goLogin()
        return false
    }

    protected fun goLogin() {
        Session.clear()
        val intent = Intent(this, LoginActivity::class.java)
        intent.flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
        startActivity(intent)
        finish()
    }
}
