package org.teyoo.xitijiapp.localsend

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import org.json.JSONObject
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.net.InetSocketAddress
import java.net.SocketTimeoutException
import java.util.UUID
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import javax.net.ssl.SSLServerSocket
import kotlin.concurrent.thread

class LsIncomingFile(
    val id: String,
    val name: String,
    val size: Long,
    val mime: String,
    val token: String
) {
    @Volatile
    var received: Long = 0

    @Volatile
    var done: Boolean = false

    @Volatile
    var savedUri: String = ""
}

class LsIncomingSession(
    val sessionId: String,
    val sender: LsDevice,
    val files: List<LsIncomingFile>
) {
    val accepted: MutableSet<String> = java.util.Collections.synchronizedSet(mutableSetOf())
    val decision = CountDownLatch(1)

    @Volatile
    var declined: Boolean = false

    @Volatile
    var closed: Boolean = false

    @Volatile
    var lastActivity: Long = System.currentTimeMillis()
}

/**
 * 极简 LocalSend v2.2 接收端：
 * HTTPS + 客户端证书（可选），实现 info / register / prepare-upload / upload / cancel。
 */
class LocalSendServer(
    private val context: Context,
    private val selfProvider: () -> LsDevice,
    private val listener: Listener
) {

    interface Listener {
        fun onSessionRequested(session: LsIncomingSession)
        fun onUploadProgress(session: LsIncomingSession, file: LsIncomingFile, received: Long)
        fun onFileSaved(session: LsIncomingSession, file: LsIncomingFile, uri: String)
        fun onSessionFinished(session: LsIncomingSession)
        fun onSessionFailed(session: LsIncomingSession, message: String)
    }

    private val io = Executors.newCachedThreadPool()
    private val lock = Any()

    @Volatile
    private var running = false

    private var serverSocket: SSLServerSocket? = null
    private var acceptThread: Thread? = null
    private var watchdog: Thread? = null

    @Volatile
    private var session: LsIncomingSession? = null

    fun start(): Boolean {
        if (running) return true
        return try {
            val ssl = LocalSendTls.sslContext(context)
            val socket = ssl.serverSocketFactory.createServerSocket() as SSLServerSocket
            socket.reuseAddress = true
            socket.bind(InetSocketAddress(PORT))
            socket.wantClientAuth = true
            socket.soTimeout = 1000
            serverSocket = socket
            running = true
            acceptThread = thread(name = "localsend-server", isDaemon = true) { acceptLoop(socket) }
            watchdog = thread(name = "localsend-watchdog", isDaemon = true) { watchdogLoop() }
            true
        } catch (e: Exception) {
            running = false
            android.util.Log.e("LocalSendServer", "start failed", e)
            try {
                serverSocket?.close()
            } catch (ignored: Exception) {
            }
            serverSocket = null
            false
        }
    }

    fun stop() {
        running = false
        try {
            serverSocket?.close()
        } catch (e: Exception) {
            // ignore
        }
        serverSocket = null
        val current = session
        if (current != null) {
            current.closed = true
            current.declined = true
            current.decision.countDown()
            synchronized(lock) { session = null }
        }
        io.shutdownNow()
        acceptThread = null
        watchdog = null
    }

    fun accept(sessionId: String, fileIds: Collection<String>) {
        val current = session ?: return
        if (current.sessionId != sessionId) return
        current.accepted.clear()
        current.accepted.addAll(fileIds)
        current.lastActivity = System.currentTimeMillis()
        current.decision.countDown()
    }

    fun decline(sessionId: String) {
        val current = session ?: return
        if (current.sessionId != sessionId) return
        current.declined = true
        current.lastActivity = System.currentTimeMillis()
        current.decision.countDown()
    }

    // ---------------- networking ----------------

    private fun acceptLoop(socket: SSLServerSocket) {
        while (running) {
            try {
                val client = socket.accept()
                io.execute { handleClient(client) }
            } catch (e: SocketTimeoutException) {
                continue
            } catch (e: Exception) {
                if (!running) break
                // 握手失败等，继续监听
            }
        }
    }

    private fun handleClient(client: java.net.Socket) {
        try {
            client.soTimeout = 30_000
            val input = BufferedInputStream(client.getInputStream())
            val output = BufferedOutputStream(client.getOutputStream())
            val request = readRequest(input) ?: return
            route(request, input, output, client.inetAddress?.hostAddress ?: "")
        } catch (e: Exception) {
            // 忽略单个连接的失败
        } finally {
            try {
                client.close()
            } catch (e: Exception) {
                // ignore
            }
        }
    }

    private fun route(request: Request, input: InputStream, output: OutputStream, ip: String) {
        val path = request.target.substringBefore('?')
        val query = parseQuery(request.target.substringAfter('?', ""))

        when {
            request.method == "GET" && path == "/api/localsend/v2/info" -> {
                respondJson(output, 200, selfProvider().infoJson())
            }

            request.method == "POST" && path == "/api/localsend/v2/register" -> {
                readBody(input, request)
                respondJson(output, 200, selfProvider().infoJson())
            }

            request.method == "POST" && path == "/api/localsend/v2/prepare-upload" -> {
                handlePrepare(input, request, output, ip)
            }

            request.method == "POST" && path == "/api/localsend/v2/upload" -> {
                handleUpload(input, request, output, ip, query)
            }

            request.method == "POST" && path == "/api/localsend/v2/cancel" -> {
                readBody(input, request)
                val sessionId = query["sessionId"].orEmpty()
                val current = session
                if (current != null && (sessionId.isBlank() || current.sessionId == sessionId)) {
                    current.closed = true
                    current.declined = true
                    current.decision.countDown()
                    synchronized(lock) { session = null }
                    listener.onSessionFailed(current, "对方取消了发送")
                }
                respond(output, 204, null)
            }

            else -> respond(output, 404, null)
        }
    }

    private fun handlePrepare(input: InputStream, request: Request, output: OutputStream, ip: String) {
        val body = readBody(input, request)
        val json = try {
            JSONObject(body)
        } catch (e: Exception) {
            respondJson(output, 400, JSONObject().put("message", "Invalid body"))
            return
        }

        val infoObj = json.optJSONObject("info") ?: JSONObject()
        val filesObj = json.optJSONObject("files") ?: JSONObject()
        if (filesObj.length() == 0) {
            respondJson(output, 400, JSONObject().put("message", "No files provided"))
            return
        }

        val existing = session
        if (existing != null && !existing.closed &&
            System.currentTimeMillis() - existing.lastActivity < STALE_MS
        ) {
            respondJson(output, 409, JSONObject().put("message", "Blocked by another session"))
            return
        }
        if (existing != null) {
            existing.closed = true
            existing.declined = true
            existing.decision.countDown()
            synchronized(lock) { session = null }
        }

        val sender = LsDevice.fromInfo(infoObj, ip, "https", PORT)
        val files = filesObj.keys().asSequence().map { id ->
            val obj = filesObj.optJSONObject(id) ?: JSONObject()
            LsIncomingFile(
                id = id,
                name = sanitizeName(obj.optString("fileName", "file")),
                size = obj.optLong("size", 0L),
                mime = obj.optString("fileType", "application/octet-stream")
                    .ifBlank { "application/octet-stream" },
                token = UUID.randomUUID().toString()
            )
        }.toList()

        val newSession = LsIncomingSession(UUID.randomUUID().toString(), sender, files)
        synchronized(lock) { session = newSession }

        listener.onSessionRequested(newSession)

        val decided = try {
            newSession.decision.await(DECISION_TIMEOUT_SECONDS, TimeUnit.SECONDS)
        } catch (e: InterruptedException) {
            false
        }

        if (!decided || newSession.declined) {
            synchronized(lock) { if (session === newSession) session = null }
            newSession.closed = true
            respondJson(output, 403, JSONObject().put("message", "Rejected"))
            return
        }

        val acceptedIds = synchronized(newSession.accepted) { newSession.accepted.toList() }
        if (acceptedIds.isEmpty()) {
            synchronized(lock) { if (session === newSession) session = null }
            newSession.closed = true
            respond(output, 204, null)
            return
        }

        val tokens = JSONObject()
        newSession.files.filter { acceptedIds.contains(it.id) }.forEach { file ->
            tokens.put(file.id, file.token)
        }
        newSession.lastActivity = System.currentTimeMillis()
        respondJson(
            output,
            200,
            JSONObject().put("sessionId", newSession.sessionId).put("files", tokens)
        )
    }

    private fun handleUpload(
        input: InputStream,
        request: Request,
        output: OutputStream,
        ip: String,
        query: Map<String, String>
    ) {
        val current = session
        if (current == null || current.closed) {
            respond(output, 403, null)
            return
        }
        val sessionId = query["sessionId"] ?: ""
        val fileId = query["fileId"] ?: ""
        val token = query["token"] ?: ""
        if (current.sessionId != sessionId) {
            respond(output, 403, null)
            return
        }
        val file = current.files.firstOrNull { it.id == fileId }
        if (file == null || file.token != token || !current.accepted.contains(fileId)) {
            respond(output, 403, null)
            return
        }

        if (request.headers["expect"]?.contains("100-continue", true) == true) {
            output.write("HTTP/1.1 100 Continue\r\n\r\n".toByteArray(Charsets.ISO_8859_1))
            output.flush()
        }

        val sink = openSink(file) ?: run {
            respondJson(output, 500, JSONObject().put("message", "Cannot save file"))
            return
        }

        try {
            var lastReport = 0L
            copyBody(input, request) { buffer, length, total ->
                sink.output.write(buffer, 0, length)
                if (total - lastReport >= 256 * 1024) {
                    lastReport = total
                    file.received = total
                    current.lastActivity = System.currentTimeMillis()
                    listener.onUploadProgress(current, file, total)
                }
            }
            sink.output.flush()
            sink.output.close()
            finalizeSink(sink)

            file.received = file.size
            file.done = true
            file.savedUri = sink.uri?.toString() ?: sink.file?.absolutePath.orEmpty()
            current.lastActivity = System.currentTimeMillis()
            listener.onUploadProgress(current, file, file.size)
            listener.onFileSaved(current, file, file.savedUri)

            respond(output, 200, null)

            val allDone = current.files
                .filter { current.accepted.contains(it.id) }
                .all { it.done }
            if (allDone) {
                current.closed = true
                synchronized(lock) { if (session === current) session = null }
                listener.onSessionFinished(current)
            }
        } catch (e: Exception) {
            try {
                sink.output.close()
            } catch (ignored: Exception) {
            }
            abortSink(sink)
            respondJson(output, 500, JSONObject().put("message", "Upload failed"))
        }
    }

    private fun watchdogLoop() {
        while (running) {
            try {
                Thread.sleep(30_000)
            } catch (e: InterruptedException) {
                return
            }
            val current = session ?: continue
            if (current.closed || System.currentTimeMillis() - current.lastActivity > STALE_MS) {
                current.closed = true
                current.declined = true
                current.decision.countDown()
                synchronized(lock) { if (session === current) session = null }
                listener.onSessionFailed(current, "接收超时")
            }
        }
    }

    // ---------------- files ----------------

    private class Sink(
        val uri: Uri?,
        val file: File?,
        val output: OutputStream
    )

    private fun openSink(file: LsIncomingFile): Sink? {
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val values = ContentValues().apply {
                    put(MediaStore.Downloads.DISPLAY_NAME, file.name)
                    put(MediaStore.Downloads.MIME_TYPE, file.mime)
                    put(
                        MediaStore.Downloads.RELATIVE_PATH,
                        Environment.DIRECTORY_DOWNLOADS + "/LocalSend"
                    )
                    put(MediaStore.Downloads.IS_PENDING, 1)
                }
                val uri = context.contentResolver.insert(
                    MediaStore.Downloads.EXTERNAL_CONTENT_URI,
                    values
                ) ?: return null
                val output = context.contentResolver.openOutputStream(uri) ?: return null
                Sink(uri, null, output)
            } else {
                val dir = File(
                    context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS),
                    "LocalSend"
                )
                dir.mkdirs()
                var target = File(dir, file.name)
                var index = 1
                while (target.exists()) {
                    val dot = file.name.lastIndexOf('.')
                    val base = if (dot > 0) file.name.substring(0, dot) else file.name
                    val ext = if (dot > 0) file.name.substring(dot) else ""
                    target = File(dir, "$base ($index)$ext")
                    index++
                }
                Sink(null, target, FileOutputStream(target))
            }
        } catch (e: Exception) {
            null
        }
    }

    private fun finalizeSink(sink: Sink) {
        val uri = sink.uri ?: return
        try {
            val values = ContentValues().apply { put(MediaStore.Downloads.IS_PENDING, 0) }
            context.contentResolver.update(uri, values, null, null)
        } catch (e: Exception) {
            // ignore
        }
    }

    private fun abortSink(sink: Sink) {
        try {
            if (sink.uri != null) {
                context.contentResolver.delete(sink.uri, null, null)
            } else {
                sink.file?.delete()
            }
        } catch (e: Exception) {
            // ignore
        }
    }

    private fun sanitizeName(name: String): String {
        val base = name.substringAfterLast('/').substringAfterLast('\\')
            .replace(Regex("[\\x00-\\x1F\\\\/:*?\"<>|]"), "_")
            .trim()
        return base.ifBlank { "file_${System.currentTimeMillis()}" }.take(180)
    }

    // ---------------- HTTP helpers ----------------

    private data class Request(
        val method: String,
        val target: String,
        val headers: Map<String, String>
    )

    private fun readRequest(input: InputStream): Request? {
        val line = readLine(input) ?: return null
        val parts = line.split(' ')
        if (parts.size < 2) return null
        val headers = HashMap<String, String>()
        while (true) {
            val header = readLine(input) ?: break
            if (header.isEmpty()) break
            val index = header.indexOf(':')
            if (index > 0) {
                headers[header.substring(0, index).trim().lowercase()] =
                    header.substring(index + 1).trim()
            }
        }
        return Request(parts[0].uppercase(), parts[1], headers)
    }

    private fun readLine(input: InputStream): String? {
        val buffer = ByteArrayOutputStream()
        while (true) {
            val b = input.read()
            if (b == -1) return if (buffer.size() == 0) null else buffer.toString("ISO-8859-1")
            if (b == '\n'.code) break
            if (b != '\r'.code) buffer.write(b)
            if (buffer.size() > 16 * 1024) throw IOException("Header too large")
        }
        return buffer.toString("ISO-8859-1")
    }

    private fun readBody(input: InputStream, request: Request, max: Int = 8 * 1024 * 1024): String {
        val output = ByteArrayOutputStream()
        copyBody(input, request) { buffer, length, total ->
            if (total > max) throw IOException("Body too large")
            output.write(buffer, 0, length)
        }
        return output.toString("UTF-8")
    }

    private fun copyBody(
        input: InputStream,
        request: Request,
        onChunk: (ByteArray, Int, Long) -> Unit
    ) {
        val chunked = request.headers["transfer-encoding"]?.contains("chunked", true) == true
        val buffer = ByteArray(64 * 1024)
        var total = 0L
        if (chunked) {
            while (true) {
                val sizeLine = readLine(input) ?: break
                val size = sizeLine.substringBefore(';').trim().toIntOrNull(16) ?: break
                if (size == 0) {
                    // trailers
                    while (true) {
                        val trailer = readLine(input) ?: break
                        if (trailer.isEmpty()) break
                    }
                    break
                }
                var remaining = size
                while (remaining > 0) {
                    val read = input.read(buffer, 0, minOf(buffer.size, remaining))
                    if (read <= 0) throw IOException("Unexpected end of body")
                    total += read
                    onChunk(buffer, read, total)
                    remaining -= read
                }
                readLine(input)
            }
        } else {
            var remaining = request.headers["content-length"]?.toLongOrNull() ?: -1L
            if (remaining < 0) throw IOException("Missing content length")
            while (remaining > 0) {
                val read = input.read(buffer, 0, minOf(buffer.size.toLong(), remaining).toInt())
                if (read <= 0) throw IOException("Unexpected end of body")
                total += read
                onChunk(buffer, read, total)
                remaining -= read
            }
        }
    }

    private fun parseQuery(query: String): Map<String, String> {
        if (query.isBlank()) return emptyMap()
        return query.split('&').mapNotNull { pair ->
            if (pair.isBlank()) return@mapNotNull null
            val key = pair.substringBefore('=')
            val value = pair.substringAfter('=', "")
            try {
                java.net.URLDecoder.decode(key, "UTF-8") to
                    java.net.URLDecoder.decode(value, "UTF-8")
            } catch (e: Exception) {
                key to value
            }
        }.toMap()
    }

    private fun respondJson(output: OutputStream, code: Int, body: JSONObject) {
        respond(output, code, body.toString())
    }

    private fun respond(output: OutputStream, code: Int, body: String?) {
        try {
            val bytes = body?.toByteArray(Charsets.UTF_8)
            val reason = when (code) {
                200 -> "OK"
                204 -> "No Content"
                400 -> "Bad Request"
                401 -> "Unauthorized"
                403 -> "Forbidden"
                404 -> "Not Found"
                409 -> "Conflict"
                500 -> "Internal Server Error"
                else -> "OK"
            }
            val header = buildString {
                append("HTTP/1.1 $code $reason\r\n")
                if (bytes != null) {
                    append("Content-Type: application/json; charset=utf-8\r\n")
                    append("Content-Length: ${bytes.size}\r\n")
                } else {
                    append("Content-Length: 0\r\n")
                }
                append("Connection: close\r\n\r\n")
            }
            output.write(header.toByteArray(Charsets.ISO_8859_1))
            if (bytes != null) output.write(bytes)
            output.flush()
        } catch (e: Exception) {
            // ignore
        }
    }

    companion object {
        /** 官方 LocalSend 可能已占用 53317，这里使用 53318 并通过广播告知对端。 */
        const val PORT = 53318
        private const val DECISION_TIMEOUT_SECONDS = 120L
        private const val STALE_MS = 3 * 60 * 1000L
    }
}
