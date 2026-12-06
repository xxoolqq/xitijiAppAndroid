package org.teyoo.xitijiapp.localsend

import android.content.Context
import android.net.wifi.WifiManager
import org.json.JSONObject
import java.net.DatagramPacket
import java.net.Inet4Address
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.MulticastSocket
import java.net.NetworkInterface
import java.util.Collections
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

/**
 * LocalSend 设备发现：
 * 1. UDP 组播 224.0.0.167:53317 收发设备公告；
 * 2. 组播未发现设备时扫描本机所在 /24 网段，用 /register 确认。
 */
class LocalSendDiscovery(
    private val context: Context,
    private val self: LsDevice,
    private val client: LocalSendClient,
    private val onDevice: (LsDevice) -> Unit,
    private val onStatus: (String) -> Unit
) {

    private val running = AtomicBoolean(false)
    private var worker: Thread? = null
    private var lock: WifiManager.MulticastLock? = null

    @Volatile
    private var socket: MulticastSocket? = null

    fun start(scanSubnet: Boolean) {
        if (!running.compareAndSet(false, true)) return
        worker = Thread { run(scanSubnet) }.apply {
            isDaemon = true
            name = "localsend-discovery"
            start()
        }
    }

    fun stop() {
        running.set(false)
        try {
            socket?.close()
        } catch (e: Exception) {
            // ignore
        }
        socket = null
        releaseLock()
    }

    private fun run(scanSubnet: Boolean) {
        acquireLock()
        onStatus("正在搜索附近设备…")
        val discovered = Collections.synchronizedList(mutableListOf<LsDevice>())
        try {
            listenMulticast(discovered)
        } catch (e: Exception) {
            // 组播不可用时继续网段扫描
        }
        if (!running.get()) return

        if (discovered.isEmpty() && scanSubnet) {
            onStatus("正在扫描局域网…")
            val found = scanSubnet()
            found.forEach { device ->
                if (discovered.none { it.fingerprint == device.fingerprint }) {
                    discovered.add(device)
                    onDevice(device)
                }
            }
        }

        if (discovered.isEmpty()) {
            onStatus("未发现设备，请确认电脑已打开 LocalSend 并处于同一 Wi-Fi")
        } else {
            onStatus("")
            LocalSendPrefs.saveDevices(context, discovered)
        }
        releaseLock()
        running.set(false)
    }

    private fun listenMulticast(discovered: MutableList<LsDevice>) {
        val group = InetAddress.getByName(GROUP)
        val socket = MulticastSocket(null)
        this.socket = socket
        socket.reuseAddress = true
        socket.bind(InetSocketAddress(PORT))
        socket.timeToLive = 1
        socket.soTimeout = 350

        try {
            socket.joinGroup(group)
        } catch (e: Exception) {
            val local = localIpv4()
            val networkInterface = local?.let { NetworkInterface.getByInetAddress(InetAddress.getByName(it)) }
            if (networkInterface != null) {
                socket.joinGroup(InetSocketAddress(group, PORT), networkInterface)
            } else {
                throw e
            }
        }

        val payload = self.infoJson().apply { put("announce", true) }
            .toString().toByteArray(Charsets.UTF_8)

        val delays = longArrayOf(0, 350, 900, 1600, 2400)
        var start = System.currentTimeMillis()
        val buffer = ByteArray(65536)

        for (delay in delays) {
            if (!running.get()) return
            val wait = start + delay - System.currentTimeMillis()
            if (wait > 0) Thread.sleep(wait)
            try {
                socket.send(DatagramPacket(payload, payload.size, group, PORT))
            } catch (e: Exception) {
                // ignore single send failure
            }
            // 在发送间隔内接收其他设备的公告
            val until = System.currentTimeMillis() + 200
            while (System.currentTimeMillis() < until && running.get()) {
                val packet = DatagramPacket(buffer, buffer.size)
                try {
                    socket.receive(packet)
                } catch (e: Exception) {
                    break
                }
                handlePacket(packet, buffer, discovered)
            }
        }

        // 最后再听一会儿
        val until = System.currentTimeMillis() + 700
        while (System.currentTimeMillis() < until && running.get()) {
            val packet = DatagramPacket(buffer, buffer.size)
            try {
                socket.receive(packet)
            } catch (e: Exception) {
                break
            }
            handlePacket(packet, buffer, discovered)
        }

        try {
            socket.leaveGroup(group)
        } catch (e: Exception) {
            // ignore
        }
        try {
            socket.close()
        } catch (e: Exception) {
            // ignore
        }
        this.socket = null
    }

    private fun handlePacket(packet: DatagramPacket, buffer: ByteArray, discovered: MutableList<LsDevice>) {
        try {
            val text = String(buffer, 0, packet.length, Charsets.UTF_8)
            val json = JSONObject(text)
            if (json.optString("fingerprint") == self.fingerprint) return
            val announce = json.optBoolean("announce", true)
            if (!announce) return
            val alias = json.optString("alias", "")
            if (alias.isBlank()) return
            val host = packet.address?.hostAddress ?: return
            val protocol = json.optString("protocol", "https")
            val port = json.optInt("port", PORT)
            val device = LsDevice.fromInfo(json, host, protocol, port)
            if (discovered.none { it.fingerprint == device.fingerprint }) {
                discovered.add(device)
                onDevice(device)
                // 用 register 获取权威信息（失败也不影响展示）
                Thread {
                    try {
                        client.register(device, self)
                    } catch (e: Exception) {
                        // ignore
                    }
                }.start()
            }
        } catch (e: Exception) {
            // 忽略无法解析的数据
        }
    }

    private fun scanSubnet(): List<LsDevice> {
        val local = localIpv4() ?: return emptyList()
        val prefix = local.substringBeforeLast('.', "")
        if (prefix.isBlank()) return emptyList()

        val found = Collections.synchronizedList(mutableListOf<LsDevice>())
        val pool = Executors.newFixedThreadPool(40)
        for (i in 1..254) {
            if (!running.get()) break
            val host = "$prefix.$i"
            if (host == local) continue
            pool.execute {
                if (!running.get()) return@execute
                val device = try {
                    client.probe(host, "https", self)
                } catch (e: Exception) {
                    null
                }
                if (device != null) {
                    found.add(device)
                    onDevice(device)
                }
            }
        }
        pool.shutdown()
        try {
            pool.awaitTermination(25, TimeUnit.SECONDS)
        } catch (e: InterruptedException) {
            // ignore
        }
        pool.shutdownNow()
        return found
    }

    private fun localIpv4(): String? {
        return try {
            NetworkInterface.getNetworkInterfaces().toList()
                .flatMap { it.inetAddresses.toList() }
                .filterIsInstance<Inet4Address>()
                .firstOrNull { !it.isLoopbackAddress && it.isSiteLocalAddress }
                ?.hostAddress
        } catch (e: Exception) {
            null
        }
    }

    private fun acquireLock() {
        try {
            val wifi = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
            lock = wifi?.createMulticastLock("localsend")?.apply {
                setReferenceCounted(false)
                acquire()
            }
        } catch (e: Exception) {
            // ignore
        }
    }

    private fun releaseLock() {
        try {
            lock?.release()
        } catch (e: Exception) {
            // ignore
        }
        lock = null
    }

    companion object {
        private const val GROUP = "224.0.0.167"
        private const val PORT = 53317
    }
}
