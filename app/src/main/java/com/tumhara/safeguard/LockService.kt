package com.tumhara.safeguard

import android.accessibilityservice.AccessibilityService
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.widget.Toast

class LockService : AccessibilityService() {
    private var lastCheck = 0L
    private var lastToast = 0L
    private val words = listOf("safeguard", "private dns provider hostname", "usb debugging")

    override fun onAccessibilityEvent(e: AccessibilityEvent?) {
        if (e == null) return
        val pkg = e.packageName?.toString() ?: return
        if (pkg == packageName) return
        if (Lock.isUnlocked(this)) return
        val installer = pkg.contains("packageinstaller")
        val watched = installer || pkg.contains("settings") ||
            pkg.contains("securitycenter") || pkg.contains("permissioncontroller")
        if (!watched) return
        val now = System.currentTimeMillis()
        if (now - lastCheck < 250) return
        lastCheck = now
        if (installer) {
            block()
            return
        }
        val root = rootInActiveWindow ?: return
        if (hit(root, 0)) block()
    }

    private fun hit(n: AccessibilityNodeInfo?, depth: Int): Boolean {
        if (n == null || depth > 25) return false
        val t = ((n.text?.toString() ?: "") + " " + (n.contentDescription?.toString() ?: "")).lowercase()
        if (words.any { t.contains(it) }) return true
        for (i in 0 until n.childCount) {
            if (hit(n.getChild(i), depth + 1)) return true
        }
        return false
    }

    private fun block() {
        performGlobalAction(GLOBAL_ACTION_HOME)
        val now = System.currentTimeMillis()
        if (now - lastToast > 3000) {
            lastToast = now
            Toast.makeText(this, "Locked. App me dost ka password daalo.", Toast.LENGTH_LONG).show()
        }
    }

    override fun onInterrupt() {}
}
