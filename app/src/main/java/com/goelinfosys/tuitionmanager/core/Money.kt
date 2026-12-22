package com.goelinfosys.tuitionmanager.core

import java.text.NumberFormat
import java.util.Locale

/** Money is stored as paise (Long). Shown as whole rupees in Indian grouping. */
object Money {
    private val format: NumberFormat = NumberFormat.getIntegerInstance(Locale.forLanguageTag("en-IN"))

    fun rupees(paise: Long): String {
        val r = Math.round(paise / 100.0)
        return "\u20B9" + format.format(r)
    }

    fun toPaise(rupeesText: String): Long? {
        val clean = rupeesText.replace(",", "").trim()
        if (clean.isEmpty()) return null
        val v = clean.toBigDecimalOrNull() ?: return null
        if (v.signum() < 0) return null
        // D7: nothing above Rs. 1 crore is a real tuition amount; a typo that long would overflow.
        if (v > MAX_RUPEES) return null
        return v.movePointRight(2).toLong()
    }

    private val MAX_RUPEES = java.math.BigDecimal(10_000_000)

    fun plain(paise: Long): String = Math.round(paise / 100.0).toString()
}
