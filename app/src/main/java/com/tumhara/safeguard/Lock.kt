package com.tumhara.safeguard

import android.content.Context
import android.util.Base64
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

object Lock {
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

    fun unlock(c: Context) {
        sp(c).edit().putLong("until", System.currentTimeMillis() + 5 * 60_000L).apply()
    }

    fun isUnlocked(c: Context) = System.currentTimeMillis() < sp(c).getLong("until", 0L)
}
