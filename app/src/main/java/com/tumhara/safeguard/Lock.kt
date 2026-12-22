package com.tumhara.safeguard

import android.content.Context
import android.os.SystemClock
import android.util.Base64
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

object Lock {
    private const val WINDOW = 5 * 60_000L
    private const val DAY = 24 * 60 * 60_000L
    const val MAX_FREE = 5

    private fun sp(c: Context) = c.getSharedPreferences("safeguard", Context.MODE_PRIVATE)

    fun hasPassword(c: Context) = sp(c).contains("hash")

    private fun hash(pw: String, salt: ByteArray): ByteArray {
        val spec = PBEKeySpec(pw.toCharArray(), salt, 100000, 256)
        return SecretKeyFactory.getInstance("PBKDF2WithHmacSHA1").generateSecret(spec).encoded
    }

    fun setPassword(c: Context, pw: String) {
        val salt = ByteArray(16)
        SecureRandom().nextBytes(salt)
        sp(c).edit()
            .putString("salt", Base64.encodeToString(salt, Base64.NO_WRAP))
            .putString("hash", Base64.encodeToString(hash(pw, salt), Base64.NO_WRAP))
            .apply()
    }

    fun check(c: Context, pw: String): Boolean {
        val s = sp(c).getString("salt", null) ?: return false
        val h = sp(c).getString("hash", null) ?: return false
        val calc = Base64.encodeToString(hash(pw, Base64.decode(s, Base64.NO_WRAP)), Base64.NO_WRAP)
        return MessageDigest.isEqual(calc.toByteArray(), h.toByteArray())
    }

    private fun openWindow(c: Context, mode: String) {
        sp(c).edit()
            .putLong("win_start", SystemClock.elapsedRealtime())
            .putString("win_mode", mode)
            .apply()
    }

    private fun inWindow(c: Context): Boolean {
        val start = sp(c).getLong("win_start", -1L)
        if (start < 0L) return false
        val e = SystemClock.elapsedRealtime()
        return e >= start && e - start < WINDOW
    }

    fun isFull(c: Context): Boolean = inWindow(c) && sp(c).getString("win_mode", "") == "full"

    fun isLight(c: Context): Boolean = inWindow(c) && sp(c).getString("win_mode", "") == "light"

    fun unlockFull(c: Context) {
        openWindow(c, "full")
    }

    private fun cycleActive(c: Context): Boolean {
        val s = sp(c)
        val startWall = s.getLong("cy_wall", 0L)
        if (startWall == 0L) return false
        val nowWall = System.currentTimeMillis()
        if (nowWall < startWall) return true
        val e = SystemClock.elapsedRealtime()
        val startEl = s.getLong("cy_el", -1L)
        var over = nowWall - startWall >= DAY
        if (startEl >= 0L && startEl <= e) {
            over = over && (e - startEl >= DAY)
        }
        return !over
    }

    fun freeUsed(c: Context): Int {
        return if (cycleActive(c)) sp(c).getInt("cy_count", 0) else 0
    }

    fun freeLeft(c: Context): Int = MAX_FREE - freeUsed(c)

    fun resetInMs(c: Context): Long {
        if (!cycleActive(c)) return 0L
        val s = sp(c)
        val startWall = s.getLong("cy_wall", 0L)
        val nowWall = System.currentTimeMillis()
        if (nowWall < startWall) return DAY
        var left = startWall + DAY - nowWall
        val e = SystemClock.elapsedRealtime()
        val startEl = s.getLong("cy_el", -1L)
        if (startEl >= 0L && startEl <= e) {
            left = maxOf(left, startEl + DAY - e)
        }
        return maxOf(left, 0L)
    }

    fun useFree(c: Context): Boolean {
        if (freeLeft(c) <= 0) return false
        val s = sp(c)
        val fresh = !cycleActive(c)
        val used = if (fresh) 0 else s.getInt("cy_count", 0)
        val ed = s.edit()
        if (fresh) {
            ed.putLong("cy_wall", System.currentTimeMillis())
            ed.putLong("cy_el", SystemClock.elapsedRealtime())
        }
        ed.putInt("cy_count", used + 1)
        ed.apply()
        openWindow(c, "light")
        return true
    }
}
