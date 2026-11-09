package com.example.fursatrestaurants.util

object Validators {
    const val OTP_LENGTH = 6

    fun normalizePhone(raw: String): String {
        val digits = raw.filter { it.isDigit() }
        return when {
            digits.length == 12 && digits.startsWith("91") -> digits.drop(2)
            digits.length == 11 && digits.startsWith("0") -> digits.drop(1)
            else -> digits
        }
    }

    fun toE164(raw: String): String = "+91${normalizePhone(raw)}"

    fun isEmail(value: String): Boolean {
        val email = value.trim()
        val at = email.indexOf('@')
        if (at <= 0 || at >= email.lastIndex) return false
        if (email.contains(' ') || email.contains("..")) return false
        val domainDot = email.indexOf('.', at + 1)
        return domainDot > at + 1 && domainDot < email.lastIndex
    }

    /** Indian mobile numbers: 10 digits starting with 6–9, with optional +91 or 0 prefix. */
    fun isPhone(value: String): Boolean {
        val phone = normalizePhone(value)
        return phone.length == 10 && phone.first() in '6'..'9'
    }

    fun isOtp(value: String): Boolean = value.length == OTP_LENGTH && value.all { it.isDigit() }

    fun isIdentifier(value: String): Boolean = isEmail(value) || isPhone(value)

    fun isPassword(value: String): Boolean = value.length >= 6

    fun isName(value: String): Boolean = value.trim().length >= 2

    fun isAddress(value: String): Boolean = value.trim().length >= 8
}
