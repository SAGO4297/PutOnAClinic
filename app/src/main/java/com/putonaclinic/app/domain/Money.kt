package com.putonaclinic.app.domain

import java.math.BigDecimal
import java.math.RoundingMode
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.util.Locale

object Money {
    /** Parses user input like "1,250.50" into minor units (125050). Returns null if invalid or negative. */
    fun parseToMinor(input: String): Long? {
        val cleaned = input.replace(",", "").trim()
        if (cleaned.isEmpty()) return null
        return try {
            val value = BigDecimal(cleaned)
            if (value.signum() < 0) null
            else value.setScale(2, RoundingMode.HALF_UP).movePointRight(2).longValueExact()
        } catch (e: NumberFormatException) {
            null
        } catch (e: ArithmeticException) {
            null
        }
    }

    fun format(minor: Long, symbol: String): String {
        val fmt = DecimalFormat("#,##0.00", DecimalFormatSymbols(Locale.US))
        val sign = if (minor < 0) "-" else ""
        return sign + symbol + fmt.format(BigDecimal.valueOf(kotlin.math.abs(minor), 2))
    }

    /** Compact label for chart axes, e.g. 12.5K, 1.2M. */
    fun compact(minor: Long): String {
        val major = minor / 100.0
        return when {
            major >= 1_000_000 -> String.format(Locale.US, "%.1fM", major / 1_000_000)
            major >= 1_000 -> String.format(Locale.US, "%.1fK", major / 1_000)
            else -> String.format(Locale.US, "%.0f", major)
        }
    }

    fun toInput(minor: Long): String = BigDecimal.valueOf(minor, 2).stripTrailingZeros().toPlainString()
}
