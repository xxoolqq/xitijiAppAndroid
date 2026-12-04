package org.teyoo.xitijiapp

import android.content.Context
import android.content.SharedPreferences
import org.json.JSONObject

/** 登录态本地存储，key 与小程序 utils/config.ts 保持一致。 */
object Session {
    private const val PREF = "ctb_storage"
    private lateinit var sp: SharedPreferences

    fun init(context: Context) {
        if (::sp.isInitialized) return
        sp = context.applicationContext.getSharedPreferences(PREF, Context.MODE_PRIVATE)
    }

    var token: String
        get() = sp.getString("token", "") ?: ""
        set(value) = sp.edit().putString("token", value).apply()

    var userCode: String
        get() = sp.getString("userCode", "") ?: ""
        set(value) = sp.edit().putString("userCode", value).apply()

    var userInfo: String
        get() = sp.getString("userInfo", "") ?: ""
        set(value) = sp.edit().putString("userInfo", value).apply()

    var remember: Boolean
        get() = sp.getBoolean("rememberMe", false)
        set(value) = sp.edit().putBoolean("rememberMe", value).apply()

    var savedPhone: String
        get() = sp.getString("savedPhone", "") ?: ""
        set(value) = sp.edit().putString("savedPhone", value).apply()

    var savedPasswd: String
        get() = sp.getString("savedPasswd", "") ?: ""
        set(value) = sp.edit().putString("savedPasswd", value).apply()

    /** 首页 -> 提交详情之间传递的编码映射缓存（对应 ctb_pending_mapping）。 */
    var pendingMapping: String
        get() = sp.getString("ctb_pending_mapping", "") ?: ""
        set(value) = sp.edit().putString("ctb_pending_mapping", value).apply()

    /** 首页最后停留的 tab，进程被回收后可恢复。 */
    var lastTab: String
        get() = sp.getString("lastTab", "submit") ?: "submit"
        set(value) = sp.edit().putString("lastTab", value).apply()

    val isLoggedIn: Boolean
        get() = token.isNotEmpty()

    fun saveLogin(data: JSONObject) {
        token = data.optString("token", "")
        userCode = data.optString("userCode", "")
        userInfo = data.toString()
    }

    fun clear() {
        sp.edit()
            .remove("token")
            .remove("tokenName")
            .remove("userCode")
            .remove("userInfo")
            .remove("lastTab")
            .remove("ctb_pending_mapping")
            .apply()
    }

    fun clearRemembered() {
        sp.edit()
            .remove("rememberMe")
            .remove("savedPhone")
            .remove("savedPasswd")
            .apply()
    }
}
