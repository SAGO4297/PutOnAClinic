package com.putonaclinic.app.domain

object PhoneNumbers {
    /**
     * Expected length of the national number (after the country code) for common countries.
     * Used to reject typos instead of silently turning them into some other valid-looking number.
     */
    private val nationalLengths: Map<String, Int> = mapOf(
        "91" to 10, // India
        "1" to 10, // US / Canada
        "44" to 10, // UK
        "971" to 9, // UAE
        "966" to 9, // Saudi Arabia
        "974" to 8, // Qatar
        "965" to 8, // Kuwait
        "968" to 8, // Oman
        "973" to 8, // Bahrain
        "61" to 9, // Australia
        "65" to 8, // Singapore
        "977" to 10, // Nepal
        "880" to 10, // Bangladesh
        "94" to 9, // Sri Lanka
    )
    private val knownCodesLongestFirst = nationalLengths.keys.sortedByDescending { it.length }

    /**
     * Normalises a phone number to "+<countrycode><number>" so the same person matches
     * whether typed by hand, imported from contacts, or received from WhatsApp.
     *
     * Numbers typed without "+" or "00" are always treated as local numbers of [defaultCountryCode]
     * (or as already including it, when the length matches exactly). Returns null when the result
     * is not a plausible number, e.g. an Indian mobile with 9 or 11 digits.
     */
    fun normalize(raw: String, defaultCountryCode: String): String? {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return null
        val digits = trimmed.filter { it.isDigit() }
        if (digits.isEmpty()) return null
        val cc = defaultCountryCode.filter { it.isDigit() }

        val international = when {
            trimmed.startsWith("+") -> digits
            digits.startsWith("00") -> digits.drop(2)
            else -> {
                val national = digits.trimStart('0')
                val expected = nationalLengths[cc]
                when {
                    cc.isEmpty() -> national
                    expected != null && national.startsWith(cc) && national.length == cc.length + expected -> national
                    else -> cc + national
                }
            }
        }
        return if (isValidInternational(international)) "+$international" else null
    }

    /** True when a stored, normalised number (e.g. "+919876543210") looks dialable. */
    fun isValid(normalized: String): Boolean =
        normalized.startsWith("+") && isValidInternational(normalized.drop(1)) && normalized.drop(1).all { it.isDigit() }

    private fun isValidInternational(digits: String): Boolean {
        if (digits.length !in 8..15 || digits.startsWith("0")) return false
        val code = knownCodesLongestFirst.firstOrNull { digits.startsWith(it) } ?: return true
        return digits.length - code.length == nationalLengths.getValue(code)
    }

    /** Digits only, the format wa.me links and the WhatsApp Cloud API expect. */
    fun waId(normalized: String): String = normalized.filter { it.isDigit() }
}
