package org.teyoo.xitijiapp.localsend

import android.content.Context
import org.json.JSONObject
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import javax.net.ssl.HttpsURLConnection

/** LocalSend v2.2 HTTP 客户端。 */
class LocalSendClient(private val context: Context) {

    private val ssl by lazy { LocalSendTls.sslContext(context) }

    data class HttpResult(val code: Int, val body: String)

    fun register(device: LsDevice, self: LsDevice, timeoutMs: Int = 4000): LsDevice? {
        val result = postJson(
            device = device,
            path = "/api/localsend/v2/register",
            body = self.registerJson(),
            connectTimeout = timeoutMs.coerceAtMost(3000),
            readTimeout = timeoutMs
        )
        if (result.code != 200) return null
        return try {
            LsDevice.fromInfo(
                JSONObject(result.body),
                host = device.host,
                protocol = device.protocol,
                port = device.port
            )
        } catch (e: Exception) {
            null
        }
    }

    fun prepare(
        device: LsDevice,
        self: LsDevice,
        items: List<LsSendItem>,
        pin: String?,
        readTimeoutMs: Int = 180_000
    ): LsPrepared {
        val files = JSONObject()
        items.forEachIndexed { index, item ->
            val id = fileId(index)
            files.put(id, JSONObject().apply {
                put("id", id)
                put("fileName", item.fileName)
                put("size", item.size)
                put("fileType", item.mime)
                item.preview?.let { put("preview", it) }
            })
        }
        val body = JSONObject().apply {
            put("info", self.infoJson())
            put("files", files)
        }
        var path = "/api/localsend/v2/prepare-upload"
        if (!pin.isNullOrBlank()) {
            path += "?pin=" + URLEncoder.encode(pin, "UTF-8")
        }
        val result = postJson(
            device = device,
            path = path,
            body = body,
            connectTimeout = 8000,
            readTimeout = readTimeoutMs
        )
        when (result.code) {
            200 -> {
                val json = JSONObject(result.body)
                val sessionId = json.optString("sessionId", "")
                if (sessionId.isBlank()) throw LsHttpException(500, "对方返回了无效的会话")
                val tokensObj = json.optJSONObject("files") ?: JSONObject()
                val tokens = HashMap<String, String>()
                items.indices.forEach { index ->
                    val id = fileId(index)
                    val token = tokensObj.optString(id, "")
                    if (token.isNotBlank()) tokens[id] = token
                }
                return LsPrepared(sessionId, tokens)
            }
            204 -> return LsPrepared("", emptyMap())
            else -> throw LsHttpException(result.code, result.body)
        }
    }

    fun upload(
        device: LsDevice,
        sessionId: String,
        fileId: String,
        token: String,
        item: LsSendItem,
        onProgress: (Long) -> Unit
    ) {
        val path = "/api/localsend/v2/upload?sessionId=" +
            URLEncoder.encode(sessionId, "UTF-8") +
            "&fileId=" + URLEncoder.encode(fileId, "UTF-8") +
            "&token=" + URLEncoder.encode(token, "UTF-8")
        val conn = open("$path", device, 10_000, 180_000)
        try {
            conn.requestMethod = "POST"
            conn.doOutput = true
            conn.setRequestProperty("Content-Type", "application/octet-stream")
            conn.setRequestProperty("Content-Length", item.size.toString())
            conn.setFixedLengthStreamingMode(item.size)

            val input = item.open() ?: throw LsHttpException(500, "无法读取文件：${item.fileName}")
            BufferedInputStream(input).use { source ->
                BufferedOutputStream(conn.outputStream).use { target ->
                    val buffer = ByteArray(64 * 1024)
                    var sent = 0L
                    while (true) {
                        val read = source.read(buffer)
                        if (read <= 0) break
                        target.write(buffer, 0, read)
                        sent += read
                        onProgress(sent)
                    }
                    target.flush()
                }
            }
            val code = conn.responseCode
            if (code < 200 || code >= 300) {
                throw LsHttpException(code, readBody(conn))
            }
        } finally {
            conn.disconnect()
        }
    }

    fun cancel(device: LsDevice, sessionId: String) {
        if (sessionId.isBlank()) return
        try {
            postJson(
                device = device,
                path = "/api/localsend/v2/cancel?sessionId=" + URLEncoder.encode(sessionId, "UTF-8"),
                body = JSONObject(),
                connectTimeout = 3000,
                readTimeout = 4000
            )
        } catch (e: Exception) {
            // 忽略取消失败
        }
    }

    /** 取消一个还在等待接收端确认（尚未返回 sessionId）的请求。 */
    fun cancelPending(device: LsDevice) {
        try {
            postJson(
                device = device,
                path = "/api/localsend/v2/cancel",
                body = JSONObject(),
                connectTimeout = 3000,
                readTimeout = 4000
            )
        } catch (e: Exception) {
            // 忽略取消失败
        }
    }

    /** 探测某个 IP 是否为 LocalSend 设备（用于网段扫描）。 */
    fun probe(host: String, protocol: String, self: LsDevice): LsDevice? {
        val target = LsDevice(
            alias = "",
            protocol = protocol,
            port = 53317,
            host = host
        )
        return try {
            register(target, self, timeoutMs = 1200)
        } catch (e: Exception) {
            null
        }
    }

    private fun postJson(
        device: LsDevice,
        path: String,
        body: JSONObject,
        connectTimeout: Int,
        readTimeout: Int
    ): HttpResult {
        val conn = open(path, device, connectTimeout, readTimeout)
        try {
            conn.requestMethod = "POST"
            conn.doOutput = true
            conn.setRequestProperty("Content-Type", "application/json; charset=utf-8")
            val bytes = body.toString().toByteArray(Charsets.UTF_8)
            conn.setFixedLengthStreamingMode(bytes.size)
            conn.outputStream.use { it.write(bytes) }
            val code = conn.responseCode
            return HttpResult(code, readBody(conn))
        } finally {
            conn.disconnect()
        }
    }

    private fun open(path: String, device: LsDevice, connectTimeout: Int, readTimeout: Int): HttpURLConnection {
        val protocol = if (device.protocol.equals("http", true)) "http" else "https"
        val url = URL("$protocol://${device.host}:${device.port}$path")
        val conn = url.openConnection() as HttpURLConnection
        if (conn is HttpsURLConnection) {
            conn.sslSocketFactory = ssl.socketFactory
            conn.hostnameVerifier = javax.net.ssl.HostnameVerifier { _, _ -> true }
        }
        conn.connectTimeout = connectTimeout
        conn.readTimeout = readTimeout
        conn.useCaches = false
        conn.instanceFollowRedirects = false
        return conn
    }

    private fun readBody(conn: HttpURLConnection): String {
        return try {
            val stream: InputStream = if (conn.responseCode in 200..299) {
                conn.inputStream
            } else {
                conn.errorStream ?: return ""
            }
            stream.bufferedReader(Charsets.UTF_8).use { it.readText() }
        } catch (e: Exception) {
            ""
        }
    }

    companion object {
        fun fileId(index: Int): String = "file-$index"
    }
}
