package com.goelinfosys.tuitionmanager.core

/**
 * F8: a mobile number as typed or pasted ("+91 98765 43210", "098765 43210") becomes its 10 digits.
 * Numbers that are not Indian mobiles are kept as digits, up to 15.
 */
object Phones {
    fun clean(input: String): String {
        var d = input.filter(Char::isDigit)
        if (d.length == 12 && d.startsWith("91")) d = d.drop(2)
        if (d.length == 11 && d.startsWith("0")) d = d.drop(1)
        return d.take(15)
    }
}
