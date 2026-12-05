package com.example.puente_whatsapp

import android.telephony.PhoneNumberUtils

/** Validates syntax, not whether a WhatsApp account exists. Never salvages arbitrary text. */
object PhoneNumber {
    fun normalize(raw: String): String? {
        if (raw.length > 256) return null
        var value = raw.trim().removePrefix("tel:")
        if (value.isEmpty() || value.contains('#') || value.contains('*')) return null
        if (!Regex("^\\+?[0-9 ()\\-.]+$").matches(value)) return null
        value = value.replace(Regex("[ ()\\-.]"), "")
        if (isEmergency(value)) return null
        if (value.startsWith("00")) value = "+" + value.substring(2)
        if (Regex("^[67][0-9]{7}$").matches(value)) return "591$value"
        val explicitCountry = value.startsWith("+") || value.startsWith("591")
        if (!explicitCountry) return null
        val digits = value.removePrefix("+")
        if (!Regex("^[1-9][0-9]{7,14}$").matches(digits)) return null
        if (digits.startsWith("591") && !Regex("^591[2-7][0-9]{7}$").matches(digits)) return null
        return digits
    }

    fun formatE164(raw: String): String? = normalize(raw)?.let { "+$it" }

    @Suppress("DEPRECATION")
    private fun isEmergency(value: String): Boolean {
        return try {
            PhoneNumberUtils.isEmergencyNumber(value)
        } catch (_: Throwable) {
            false
        }
    }
}
