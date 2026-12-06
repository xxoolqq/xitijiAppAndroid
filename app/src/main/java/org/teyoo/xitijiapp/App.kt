package org.teyoo.xitijiapp

import android.app.Application
import android.content.Context
import kotlin.math.abs

class App : Application() {
    override fun onCreate() {
        super.onCreate()
        Session.init(this)
        // BaseActivity 会把全局密度改成 750 设计宽；这里先记录系统原始密度，供相机页面恢复。
        val dm = resources.displayMetrics
        nativeDensity = dm.density
        nativeScaledDensity = dm.scaledDensity
        nativeDensityDpi = dm.densityDpi
    }

    companion object {
        private var nativeDensity = 0f
        private var nativeScaledDensity = 0f
        private var nativeDensityDpi = 0

        /** 相机页面使用系统原始密度，保证与 QuarkCopy 逐像素一致。 */
        fun restoreNativeDensity(context: Context) {
            if (nativeDensity <= 0f) return
            val dm = context.resources.displayMetrics
            if (abs(dm.density - nativeDensity) > 0.001f) {
                dm.density = nativeDensity
                dm.scaledDensity = nativeScaledDensity
                dm.densityDpi = nativeDensityDpi
            }
        }
    }
}
