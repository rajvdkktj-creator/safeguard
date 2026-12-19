package com.tumhara.safeguard

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.net.VpnService

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) {
        try {
            if (VpnService.prepare(c) == null) {
                c.startService(Intent(c, DnsVpnService::class.java))
            }
        } catch (e: Exception) { }
    }
}
