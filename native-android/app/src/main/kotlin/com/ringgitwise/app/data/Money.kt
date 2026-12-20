package com.ringgitwise.app.data

import java.util.Locale
import java.util.UUID

/** Collision-free ids. Time-based ids could repeat inside one bulk import. */
fun newId(prefix: String): String = "${prefix}_${UUID.randomUUID()}"

/** Shared rules for every RM text field, so no screen can save a malformed amount. */
object MoneyInput {
    const val MAX = 10_000_000.0

    /** Keeps digits, one decimal point and two decimals. Pasted commas and "RM" are dropped. */
    fun sanitize(raw: String): String {
        val out = StringBuilder()
        var seenDot = false
        var decimals = 0
        for (c in raw) {
            when {
                c in '0'..'9' && !seenDot -> if (out.length < 8) out.append(c)
                c in '0'..'9' -> if (decimals < 2) { out.append(c); decimals++ }
                c == '.' && !seenDot -> { seenDot = true; out.append(c) }
            }
        }
        return out.toString()
    }

    /** A positive, finite amount rounded to the sen, or null. */
    fun parse(raw: String): Double? = parseOrZero(raw)?.takeIf { it > 0 }

    /** Like [parse] but accepts zero, for fields such as "saved so far". */
    fun parseOrZero(raw: String): Double? {
        val v = raw.replace(",", "").trim().toDoubleOrNull() ?: return null
        if (!v.isFinite() || v < 0 || v > MAX) return null
        return Math.round(v * 100.0) / 100.0
    }

    /** Text to pre-fill a field with: "12" or "12.50". */
    fun format(amount: Double): String =
        if (amount % 1.0 == 0.0) String.format(Locale.US, "%.0f", amount)
        else String.format(Locale.US, "%.2f", amount)
}
