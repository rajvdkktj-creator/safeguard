package com.tumhara.safeguard

import android.accessibilityservice.AccessibilityService
import android.content.Context
import android.content.Intent
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.VpnService
import android.os.Handler
import android.os.Looper
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.widget.Toast

class LockService : AccessibilityService() {
    private var lastCheck = 0L
    private var lastToast = 0L
    private val handler = Handler(Looper.getMainLooper())

    private val watchdog = object : Runnable {
        override fun run() {
            try { keepVpn() } catch (e: Exception) { }
            handler.postDelayed(this, 20000)
        }
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        handler.removeCallbacks(watchdog)
        handler.postDelayed(watchdog, 5000)
    }

    override fun onDestroy() {
        handler.removeCallbacks(watchdog)
        super.onDestroy()
    }

    private fun keepVpn() {
        if (Lock.isFull(this) || Lock.isLight(this)) return
        val cm = getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val net = cm.activeNetwork ?: return
        val caps = cm.getNetworkCapabilities(net) ?: return
        if (!caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN)) {
            if (VpnService.prepare(this) == null) {
                startService(Intent(this, DnsVpnService::class.java))
            }
        }
    }

    private fun anyOf(t: String, vararg w: String): Boolean = w.any { t.contains(it) }

    private fun isBad(t: String, light: Boolean): Boolean {
        val s = t.contains("safeguard")
        if (light) {
            return s && anyOf(
                t, "accessibility", "uninstall", "force stop", "force close",
                "disable", "clear data", "clear storage", "use safeguard"
            )
        }
        if (s && anyOf(
                t, "uninstall", "force stop", "force close", "clear data",
                "clear storage", "accessibility", "full control",
                "add vpn", "always-on", "forget vpn", "vpn profile"
            )
        ) return true
        return anyOf(t, "private dns provider hostname", "usb debugging", "automatic date", "network-provided time")
    }

    override fun onAccessibilityEvent(e: AccessibilityEvent?) {
        if (e == null) return
        val pkg = e.packageName?.toString() ?: return
        if (pkg == packageName) return
        if (Lock.isFull(this)) return
        val installer = pkg.contains("packageinstaller")
        val watched = installer || pkg.contains("settings") ||
            pkg.contains("securitycenter") || pkg.contains("permissioncontroller")
        if (!watched) return
        val now = System.currentTimeMillis()
        if (now - lastCheck < 250) return
        lastCheck = now
        val root = rootInActiveWindow ?: return
        val sb = StringBuilder()
        collect(root, 0, sb)
        val text = sb.toString()
        val bad = if (installer) text.contains("safeguard") else isBad(text, Lock.isLight(this))
        if (bad) block()
    }

    private fun collect(n: AccessibilityNodeInfo?, depth: Int, sb: StringBuilder) {
        if (n == null || depth > 25) return
        sb.append((n.text?.toString() ?: "").lowercase()).append(' ')
        sb.append((n.contentDescription?.toString() ?: "").lowercase()).append(' ')
        for (i in 0 until n.childCount) {
            collect(n.getChild(i), depth + 1, sb)
        }
    }

    private fun block() {
        performGlobalAction(GLOBAL_ACTION_HOME)
        val now = System.currentTimeMillis()
        if (now - lastToast > 3000) {
            lastToast = now
            Toast.makeText(this, "Locked. SafeGuard app me unlock karo.", Toast.LENGTH_LONG).show()
        }
    }

    override fun onInterrupt() {}
}
