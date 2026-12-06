package org.teyoo.xitijiapp.localsend

import org.json.JSONObject
import java.io.InputStream

/** 一台局域网内的 LocalSend 设备。 */
data class LsDevice(
    val alias: String,
    val version: String = "2.2",
    val deviceModel: String = "",
    val deviceType: String = "desktop",
    val fingerprint: String = "",
    val port: Int = 53317,
    val protocol: String = "https",
    val download: Boolean = false,
    val host: String = "",
    val lastSeen: Long = System.currentTimeMillis()
) {
    val scheme: String get() = if (protocol.equals("http", true)) "http" else "https"

    val baseUrl: String get() = "$scheme://$host:$port"

    val isDesktop: Boolean
        get() = deviceType.equals("desktop", true) || deviceType.equals("server", true)

    fun infoJson(): JSONObject = JSONObject().apply {
        put("alias", alias)
        put("version", version)
        put("deviceModel", deviceModel)
        put("deviceType", deviceType)
        put("fingerprint", fingerprint)
        put("port", port)
        put("protocol", protocol)
        put("download", download)
    }

    /** 提供给 /register 的 body，与 infoJson 相同，保留独立方法便于以后扩展。 */
    fun registerJson(): JSONObject = infoJson()

    fun toCacheJson(): JSONObject = infoJson().apply {
        put("host", host)
        put("lastSeen", lastSeen)
    }

    companion object {
        fun fromInfo(obj: JSONObject, host: String, protocol: String, port: Int): LsDevice =
            LsDevice(
                alias = obj.optString("alias", "未知设备"),
                version = obj.optString("version", "2.2"),
                deviceModel = obj.optString("deviceModel", ""),
                deviceType = obj.optString("deviceType", "desktop"),
                fingerprint = obj.optString("fingerprint", ""),
                port = obj.optInt("port", port),
                protocol = protocol,
                download = obj.optBoolean("download", false),
                host = host,
                lastSeen = System.currentTimeMillis()
            )

        fun fromCache(obj: JSONObject): LsDevice? {
            val host = obj.optString("host", "")
            if (host.isBlank()) return null
            return LsDevice(
                alias = obj.optString("alias", "未知设备"),
                version = obj.optString("version", "2.2"),
                deviceModel = obj.optString("deviceModel", ""),
                deviceType = obj.optString("deviceType", "desktop"),
                fingerprint = obj.optString("fingerprint", ""),
                port = obj.optInt("port", 53317),
                protocol = obj.optString("protocol", "https"),
                download = obj.optBoolean("download", false),
                host = host,
                lastSeen = obj.optLong("lastSeen", 0L)
            )
        }
    }
}

/** 待发送的一项内容：文件、文本或应用安装包。 */
class LsSendItem(
    val fileName: String,
    val mime: String,
    val size: Long,
    val preview: String? = null,
    private val opener: () -> InputStream?
) {
    fun open(): InputStream? = try {
        opener()
    } catch (e: Exception) {
        null
    }
}

data class LsPrepared(
    val sessionId: String,
    val tokens: Map<String, String>
)

/** 一条接收记录。 */
data class LsReceivedFile(
    val name: String,
    val uri: String,
    val size: Long,
    val sender: String,
    val time: Long
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("name", name)
        put("uri", uri)
        put("size", size)
        put("sender", sender)
        put("time", time)
    }

    companion object {
        fun fromJson(obj: JSONObject): LsReceivedFile? {
            val name = obj.optString("name", "")
            if (name.isBlank()) return null
            return LsReceivedFile(
                name = name,
                uri = obj.optString("uri", ""),
                size = obj.optLong("size", 0L),
                sender = obj.optString("sender", ""),
                time = obj.optLong("time", 0L)
            )
        }
    }
}

class LsHttpException(val code: Int, message: String) : Exception(message)
