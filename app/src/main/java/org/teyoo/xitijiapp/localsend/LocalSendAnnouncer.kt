package org.teyoo.xitijiapp.localsend

import java.net.DatagramPacket
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.MulticastSocket
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.concurrent.thread

/** 周期性向局域网广播本机，使其他 LocalSend 设备能发现并发送文件过来。 */
class LocalSendAnnouncer(private val selfProvider: () -> LsDevice) {

    private val running = AtomicBoolean(false)
    private var worker: Thread? = null

    @Volatile
    private var socket: MulticastSocket? = null

    @Volatile
    private var announceRequested = false

    fun start() {
        if (!running.compareAndSet(false, true)) return
        worker = thread(name = "localsend-announcer", isDaemon = true) { loop() }
    }

    fun stop() {
        running.set(false)
        closeSocket()
        worker = null
    }

    fun announceNow() {
        announceRequested = true
    }

    private fun loop() {
        val group = try {
            InetAddress.getByName(GROUP)
        } catch (e: Exception) {
            return
        }
        while (running.get()) {
            try {
                ensureSocket(group)
                sendBurst(group)
                announceRequested = false
                var waited = 0
                while (running.get() && waited < 8000) {
                    Thread.sleep(500)
                    waited += 500
                    if (announceRequested) break
                }
            } catch (e: Exception) {
                closeSocket()
                try {
                    Thread.sleep(1500)
                } catch (ignored: InterruptedException) {
                    return
                }
            }
        }
        closeSocket()
    }

    private fun ensureSocket(group: InetAddress) {
        if (socket != null) return
        val s = MulticastSocket(null)
        s.reuseAddress = true
        s.bind(InetSocketAddress(PORT))
        s.timeToLive = 1
        s.joinGroup(group)
        socket = s
    }

    private fun sendBurst(group: InetAddress) {
        val s = socket ?: return
        val payload = selfProvider().infoJson().apply { put("announce", true) }
            .toString().toByteArray(Charsets.UTF_8)
        val packet = DatagramPacket(payload, payload.size, group, PORT)
        repeat(3) {
            try {
                s.send(packet)
            } catch (e: Exception) {
                // ignore single failure
            }
            try {
                Thread.sleep(300)
            } catch (e: InterruptedException) {
                return
            }
        }
    }

    private fun closeSocket() {
        try {
            socket?.close()
        } catch (e: Exception) {
            // ignore
        }
        socket = null
    }

    companion object {
        private const val GROUP = "224.0.0.167"
        private const val PORT = 53317
    }
}
