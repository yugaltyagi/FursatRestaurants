package com.example.fursatrestaurants.data.local

import java.security.MessageDigest

object Passwords {
    fun hash(raw: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(raw.toByteArray())
        return digest.joinToString("") { "%02x".format(it) }
    }
}
