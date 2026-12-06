package org.teyoo.xitijiapp.localsend

import android.content.Context
import org.json.JSONArray

object LocalSendPrefs {

    private const val FILE = "localsend_prefs"
    private const val KEY_ALIAS = "alias"
    private const val KEY_DEVICES = "devices"

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(FILE, Context.MODE_PRIVATE)

    fun alias(context: Context): String =
        prefs(context).getString(KEY_ALIAS, "")?.takeIf { it.isNotBlank() } ?: "习题记"

    fun setAlias(context: Context, alias: String) {
        prefs(context).edit().putString(KEY_ALIAS, alias.trim()).apply()
    }

    fun devices(context: Context): List<LsDevice> {
        val raw = prefs(context).getString(KEY_DEVICES, null) ?: return emptyList()
        return try {
            val array = JSONArray(raw)
            (0 until array.length()).mapNotNull { index ->
                LsDevice.fromCache(array.optJSONObject(index) ?: return@mapNotNull null)
            }
        } catch (e: Exception) {
            emptyList()
        }
    }

    fun saveDevices(context: Context, devices: Collection<LsDevice>) {
        val array = JSONArray()
        devices.take(20).forEach { array.put(it.toCacheJson()) }
        prefs(context).edit().putString(KEY_DEVICES, array.toString()).apply()
    }

    fun addDevice(context: Context, device: LsDevice) {
        val list = devices(context).filterNot { it.fingerprint == device.fingerprint }
            .toMutableList()
        list.add(0, device)
        saveDevices(context, list)
    }
}
