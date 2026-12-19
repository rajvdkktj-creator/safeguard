package com.tumhara.safeguard

import android.content.Intent
import android.net.VpnService
import android.os.ParcelFileDescriptor
import java.io.FileInputStream
import java.io.FileOutputStream
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.util.concurrent.Executors

class DnsVpnService : VpnService() {
    private var tun: ParcelFileDescriptor? = null
    @Volatile private var running = false
    private var blocked: Set<String> = emptySet()
    private val pool = Executors.newFixedThreadPool(8)
    private val upstream: InetAddress = InetAddress.getByName("1.1.1.3")

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (running) return START_STICKY
        blocked = try {
            assets.open("blocklist.txt").bufferedReader().readLines()
                .map { it.trim().lowercase() }
                .filter { it.isNotEmpty() && !it.startsWith("#") }
                .toHashSet()
        } catch (e: Exception) { emptySet() }

        val b = Builder()
            .setSession("SafeGuard")
            .addAddress("10.111.0.1", 24)
            .addDnsServer("10.111.0.2")
            .addRoute("10.111.0.2", 32)
            .setBlocking(true)
        tun = b.establish() ?: return START_NOT_STICKY
        running = true
        Thread { loop() }.start()
        return START_STICKY
    }

    private fun loop() {
        val fd = tun ?: return
        val input = FileInputStream(fd.fileDescriptor)
        val output = FileOutputStream(fd.fileDescriptor)
        val buf = ByteArray(32767)
        while (running) {
            val n = try { input.read(buf) } catch (e: Exception) { break }
            if (n < 28) continue
            if ((buf[0].toInt() shr 4) != 4) continue
            val ihl = (buf[0].toInt() and 0x0F) * 4
            if (buf[9].toInt() != 17) continue
            val dport = ((buf[ihl + 2].toInt() and 0xFF) shl 8) or (buf[ihl + 3].toInt() and 0xFF)
            if (dport != 53) continue
            val pkt = buf.copyOf(n)
            pool.execute { handle(pkt, ihl, output) }
        }
    }

    private fun handle(pkt: ByteArray, ihl: Int, out: FileOutputStream) {
        try {
            val dns = pkt.copyOfRange(ihl + 8, pkt.size)
            val name = qname(dns)
            val reply = if (name != null && isBlocked(name)) nxdomain(dns) else forward(dns)
            if (reply == null) return
            val resp = buildPacket(pkt, ihl, reply)
            synchronized(out) { out.write(resp) }
        } catch (e: Exception) { }
    }

    private fun qEnd(d: ByteArray): Int {
        var i = 12
        while (i < d.size && d[i].toInt() != 0) i += (d[i].toInt() and 0xFF) + 1
        return i + 5
    }

    private fun qname(d: ByteArray): String? {
        if (d.size < 17) return null
        var i = 12
        val sb = StringBuilder()
        while (i < d.size) {
            val len = d[i].toInt() and 0xFF
            if (len == 0) break
            if (len > 63 || i + len >= d.size) return null
            if (sb.isNotEmpty()) sb.append('.')
            sb.append(String(d, i + 1, len, Charsets.US_ASCII))
            i += len + 1
        }
        return sb.toString().lowercase()
    }

    private fun isBlocked(name: String): Boolean {
        var n = name
        while (true) {
            if (blocked.contains(n)) return true
            val dot = n.indexOf('.')
            if (dot < 0) return false
            n = n.substring(dot + 1)
        }
    }

    private fun nxdomain(q: ByteArray): ByteArray {
        val end = minOf(qEnd(q), q.size)
        val r = q.copyOf(end)
        r[2] = (0x80 or (q[2].toInt() and 0x01)).toByte()
        r[3] = 0x83.toByte()
        for (i in 6..11) r[i] = 0
        return r
    }

    private fun forward(q: ByteArray): ByteArray? {
        val s = DatagramSocket()
        try {
            protect(s)
            s.soTimeout = 4000
            s.send(DatagramPacket(q, q.size, upstream, 53))
            val rb = ByteArray(4096)
            val p = DatagramPacket(rb, rb.size)
            s.receive(p)
            return rb.copyOf(p.length)
        } finally { s.close() }
    }

    private fun buildPacket(req: ByteArray, ihl: Int, dns: ByteArray): ByteArray {
        val total = ihl + 8 + dns.size
        val p = ByteArray(total)
        System.arraycopy(req, 0, p, 0, ihl + 8)
        System.arraycopy(req, 16, p, 12, 4)
        System.arraycopy(req, 12, p, 16, 4)
        System.arraycopy(req, ihl + 2, p, ihl, 2)
        System.arraycopy(req, ihl, p, ihl + 2, 2)
        p[2] = (total shr 8).toByte(); p[3] = total.toByte()
        val udpLen = 8 + dns.size
        p[ihl + 4] = (udpLen shr 8).toByte(); p[ihl + 5] = udpLen.toByte()
        p[ihl + 6] = 0; p[ihl + 7] = 0
        System.arraycopy(dns, 0, p, ihl + 8, dns.size)
        p[10] = 0; p[11] = 0
        var sum = 0
        var i = 0
        while (i < ihl) {
            sum += ((p[i].toInt() and 0xFF) shl 8) or (p[i + 1].toInt() and 0xFF)
            i += 2
        }
        while ((sum shr 16) != 0) sum = (sum and 0xFFFF) + (sum shr 16)
        val c = sum.inv() and 0xFFFF
        p[10] = (c shr 8).toByte(); p[11] = c.toByte()
        return p
    }

    override fun onDestroy() {
        running = false
        tun?.close()
        super.onDestroy()
    }
}
