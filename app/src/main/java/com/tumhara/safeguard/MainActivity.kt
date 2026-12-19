package com.tumhara.safeguard

import android.app.Activity
import android.content.Intent
import android.net.VpnService
import android.os.Bundle
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView

class MainActivity : Activity() {
    private lateinit var status: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        status = TextView(this).apply { text = "Protection band hai"; textSize = 20f }
        val btn = Button(this).apply {
            text = "Protection ON karo"
            setOnClickListener { start() }
        }
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(48, 96, 48, 48)
            addView(status)
            addView(btn)
        }
        setContentView(box)
    }

    private fun start() {
        val i = VpnService.prepare(this)
        if (i != null) startActivityForResult(i, 1)
        else onActivityResult(1, RESULT_OK, null)
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        if (requestCode == 1 && resultCode == RESULT_OK) {
            startService(Intent(this, DnsVpnService::class.java))
            status.text = "Protection ON hai"
        }
    }
}
