package com.tumhara.safeguard

import android.app.Activity
import android.content.Intent
import android.net.VpnService
import android.os.Bundle
import android.provider.Settings
import android.text.InputType
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast

class MainActivity : Activity() {
    private lateinit var box: LinearLayout

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        box = LinearLayout(this)
        box.orientation = LinearLayout.VERTICAL
        box.setPadding(48, 96, 48, 48)
        val sv = ScrollView(this)
        sv.addView(box)
        setContentView(sv)
    }

    override fun onResume() {
        super.onResume()
        render()
    }

    private fun tv(t: String): TextView {
        val v = TextView(this)
        v.text = t
        v.textSize = 18f
        v.setPadding(0, 24, 0, 24)
        return v
    }

    private fun pw(h: String): EditText {
        val e = EditText(this)
        e.hint = h
        e.inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
        return e
    }

    private fun btn(t: String, f: () -> Unit): Button {
        val b = Button(this)
        b.text = t
        b.setOnClickListener { f() }
        return b
    }

    private fun toast(m: String) {
        Toast.makeText(this, m, Toast.LENGTH_LONG).show()
    }

    private fun a11yOn(): Boolean {
        val s = Settings.Secure.getString(contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES)
        return s != null && s.contains(packageName)
    }

    private fun render() {
        box.removeAllViews()
        if (!Lock.hasPassword(this)) renderSetup() else renderHome()
    }

    private fun renderSetup() {
        box.addView(tv("Password set karo (2 baar). Recovery nahi hai, yaad rakhna."))
        val a = pw("Naya password")
        val b = pw("Dobara likho")
        box.addView(a)
        box.addView(b)
        box.addView(btn("Password save karo") {
            val x = a.text.toString()
            val y = b.text.toString()
            if (x.length < 4) toast("Kam se kam 4 akshar")
            else if (x != y) toast("Dono alag hain")
            else {
                Lock.setPassword(this, x)
                render()
            }
        })
    }

    private fun renderHome() {
        box.addView(tv("1) Porn filter"))
        box.addView(btn("Protection ON karo") { startVpn() })

        box.addView(tv("2) Settings lock: " + if (a11yOn()) "ON hai" else "BAND hai"))
        if (!a11yOn()) {
            box.addView(btn("Accessibility settings kholo") {
                startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
            })
        }

        val left = Lock.freeLeft(this)
        val status = if (left > 0) {
            "Aaj ke free unlock baaki: " + left + " / " + Lock.MAX_FREE
        } else {
            val ms = Lock.resetInMs(this)
            "Free unlock khatam. Reset: " + (ms / 3_600_000L) + " ghante " + ((ms / 60_000L) % 60L) + " minute baad. Tab tak dost ka password."
        }
        box.addView(tv("3) Free unlock (5 min)\n" + status))
        box.addView(btn("Free unlock (5 min)") {
            if (Lock.useFree(this)) toast("5 minute shuru. Accessibility aur uninstall band rahenge.")
            else toast("Aaj ke 5 free unlock khatam. Dost ka password chahiye.")
            render()
        })

        box.addView(tv("4) Dost ke password se full unlock (5 min)"))
        val u = pw("Password")
        box.addView(u)
        box.addView(btn("Full unlock (5 min)") {
            if (Lock.check(this, u.text.toString())) {
                Lock.unlockFull(this)
                toast("5 minute ke liye sab khula")
            } else toast("Galat password")
        })

        box.addView(tv("5) Password badlo"))
        val o = pw("Purana password")
        val n = pw("Naya password")
        box.addView(o)
        box.addView(n)
        box.addView(btn("Password badlo") {
            if (!Lock.check(this, o.text.toString())) toast("Purana password galat")
            else if (n.text.length < 4) toast("Naya password chhota hai")
            else {
                Lock.setPassword(this, n.text.toString())
                toast("Password badal gaya")
                render()
            }
        })
    }

    private fun startVpn() {
        val i = VpnService.prepare(this)
        if (i != null) startActivityForResult(i, 1)
        else startService(Intent(this, DnsVpnService::class.java))
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        if (requestCode == 1 && resultCode == RESULT_OK) {
            startService(Intent(this, DnsVpnService::class.java))
        }
    }
}
