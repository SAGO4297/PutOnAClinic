package com.putonaclinic.app.domain

object PhoneNumbers {
    /**
     * Normalises a phone number to "+<countrycode><number>" so the same person matches
     * whether typed by hand, imported from contacts, or received from WhatsApp.
     * Returns null when the input does not look like a phone number.
     */
    fun normalize(raw: String, defaultCountryCode: String): String? {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return null
        var digits = trimmed.filter { it.isDigit() }
        if (digits.length < 6) return null
        val cc = defaultCountryCode.filter { it.isDigit() }
        val withCc = when {
            trimmed.startsWith("+") -> digits
            digits.startsWith("00") -> digits.drop(2)
            digits.startsWith("0") && cc.isNotEmpty() -> cc + digits.trimStart('0')
            cc.isNotEmpty() && digits.length <= 10 -> cc + digits
            else -> digits
        }
        digits = withCc
        return "+$digits"
    }

    /** Digits only, the format wa.me links and the WhatsApp Cloud API expect. */
    fun waId(normalized: String): String = normalized.filter { it.isDigit() }
}
