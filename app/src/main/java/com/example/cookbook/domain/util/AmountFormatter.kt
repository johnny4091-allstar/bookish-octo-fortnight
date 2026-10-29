package com.example.cookbook.domain.util

import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.roundToLong

/** Formats ingredient amounts for display, using kitchen-friendly fractions where they fit. */
object AmountFormatter {
    // Close enough to a kitchen fraction to display it as one (0.33 -> 1/3), but not 0.1 -> 1/8.
    private const val FRACTION_TOLERANCE = 0.015

    private val fractions = listOf(
        0.125 to "1/8", 0.25 to "1/4", 1.0 / 3 to "1/3", 0.375 to "3/8", 0.5 to "1/2",
        0.625 to "5/8", 2.0 / 3 to "2/3", 0.75 to "3/4", 0.875 to "7/8",
    )

    fun format(amount: Double?): String {
        if (amount == null) return ""
        if (amount <= 0.0) return "0"
        val whole = floor(amount)
        val frac = amount - whole
        if (frac < 0.03) return whole.toLong().toString()
        if (frac > 0.97) return (whole + 1).toLong().toString()
        if (amount < 10) {
            val match = fractions.firstOrNull { abs(it.first - frac) < FRACTION_TOLERANCE }
            if (match != null) {
                return if (whole == 0.0) match.second else "${whole.toLong()} ${match.second}"
            }
        }
        val rounded = (amount * 100).roundToLong() / 100.0
        return if (rounded == floor(rounded)) rounded.toLong().toString()
        else rounded.toString().trimEnd('0').trimEnd('.')
    }

    fun formatIngredient(amount: Double?, unit: String, name: String): String =
        listOf(format(amount), unit.trim(), name.trim()).filter { it.isNotEmpty() }.joinToString(" ")

    /** Parses "1 1/2", "3/4", "2.5" or "2,5" into a number; blank input means unquantified. */
    fun parse(text: String): Double? {
        val t = text.trim().replace(',', '.')
        if (t.isEmpty()) return null
        t.toDoubleOrNull()?.let { return it }
        val parts = t.split(Regex("\\s+"))
        var total = 0.0
        for (part in parts) {
            total += if ('/' in part) {
                val (n, d) = part.split('/', limit = 2)
                val num = n.toDoubleOrNull() ?: throw NumberFormatException(text)
                val den = d.toDoubleOrNull() ?: throw NumberFormatException(text)
                if (den == 0.0) throw NumberFormatException(text)
                num / den
            } else {
                part.toDoubleOrNull() ?: throw NumberFormatException(text)
            }
        }
        return total
    }
}
