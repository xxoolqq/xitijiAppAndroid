package org.teyoo.xitijiapp.localsend

import android.content.Context
import org.json.JSONArray

object LocalSendPrefs {

    private const val FILE = "localsend_prefs"
    private const val KEY_ALIAS = "alias"
    private const val KEY_DEVICES = "devices"
    private const val KEY_RECEIVE = "receive_enabled"
    private const val KEY_AUTO_ACCEPT = "auto_accept"
    private const val KEY_RECEIVED = "received"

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

    fun receiveEnabled(context: Context): Boolean =
        prefs(context).getBoolean(KEY_RECEIVE, true)

    fun setReceiveEnabled(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean(KEY_RECEIVE, enabled).apply()
    }

    fun autoAccept(context: Context): Boolean =
        prefs(context).getBoolean(KEY_AUTO_ACCEPT, false)

    fun setAutoAccept(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean(KEY_AUTO_ACCEPT, enabled).apply()
    }

    fun received(context: Context): List<LsReceivedFile> {
        val raw = prefs(context).getString(KEY_RECEIVED, null) ?: return emptyList()
        return try {
            val array = JSONArray(raw)
            (0 until array.length()).mapNotNull { index ->
                LsReceivedFile.fromJson(array.optJSONObject(index) ?: return@mapNotNull null)
            }
        } catch (e: Exception) {
            emptyList()
        }
    }

    fun saveReceived(context: Context, list: List<LsReceivedFile>) {
        val array = JSONArray()
        list.take(50).forEach { array.put(it.toJson()) }
        prefs(context).edit().putString(KEY_RECEIVED, array.toString()).apply()
    }

    fun addReceived(context: Context, file: LsReceivedFile) {
        val list = received(context).toMutableList()
        list.add(0, file)
        saveReceived(context, list)
    }

    fun clearReceived(context: Context) {
        prefs(context).edit().remove(KEY_RECEIVED).apply()
    }
}
