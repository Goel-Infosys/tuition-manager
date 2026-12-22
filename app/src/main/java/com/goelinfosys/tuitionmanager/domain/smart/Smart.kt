package com.goelinfosys.tuitionmanager.domain.smart

import com.goelinfosys.tuitionmanager.domain.fee.Charge
import com.goelinfosys.tuitionmanager.domain.fee.Ledger
import com.goelinfosys.tuitionmanager.domain.fee.PaymentIn
import com.goelinfosys.tuitionmanager.domain.schedule.Slot
import java.time.LocalDate
import java.time.LocalTime
import java.time.YearMonth
import java.time.temporal.ChronoUnit
import kotlin.math.abs

/** FR-68: smart defaults. Pure rules, no Android. */
object Suggest {

    /** The value used most often, ignoring blanks. Ties go to the most recent (last in the list). */
    fun mostUsed(values: List<String>): String? {
        val clean = values.map { it.trim() }.filter { it.isNotEmpty() }
        if (clean.isEmpty()) return null
        val counts = clean.groupingBy { it }.eachCount()
        val best = counts.values.max()
        return clean.last { counts[it] == best }
    }

    /**
     * Free start times on [weekday] for a class of [minutes], every 30 minutes between [from] and [to],
     * that do not overlap any slot in [busy]. Closest to the teacher's usual start times first
     * ([usual]; 5 PM when there are none), then returned in time order, at most [count].
     */
    fun freeStarts(
        weekday: Int,
        minutes: Int,
        busy: List<Slot>,
        usual: List<LocalTime>,
        from: LocalTime = LocalTime.of(7, 0),
        to: LocalTime = LocalTime.of(21, 30),
        count: Int = 4,
    ): List<LocalTime> {
        val day = busy.filter { it.weekday == weekday }
        val anchors = usual.ifEmpty { listOf(LocalTime.of(17, 0)) }.map { it.toSecondOfDay() / 60 }
        val out = mutableListOf<LocalTime>()
        var m = from.toSecondOfDay() / 60
        val last = to.toSecondOfDay() / 60 - minutes
        while (m <= last) {
            val s = LocalTime.ofSecondOfDay(m * 60L)
            val e = s.plusMinutes(minutes.toLong())
            if (day.none { it.start < e && s < it.end }) out += s
            m += 30
        }
        return out.sortedBy { t -> anchors.minOf { abs(t.toSecondOfDay() / 60 - it) } }.take(count).sorted()
    }
}

enum class InsightKind { DUES_BUILDING, LATE_PAYER, OFTEN_ABSENT }

data class Insight(val studentId: String, val kind: InsightKind, val text: String)

/** FR-69: patterns worth a nudge. Teacher only; nothing is sent to anyone. */
object Patterns {

    /**
     * BR-14: when each charge was fully paid, oldest first (same order as BR-03), and how many days after
     * its due date. Unpaid charges count up to [today]. Only charges due in the last [months] months.
     */
    fun averageDaysLate(charges: List<Charge>, payments: List<PaymentIn>, today: LocalDate, months: Long = 6): Double? {
        val due = charges.filter { !it.dueOn.isAfter(today) }.sortedBy { it.dueOn }
        val pays = payments.sortedBy { it.paidOn }
        var paidSoFar = 0L
        var pi = 0
        var need = 0L
        val since = today.minusMonths(months)
        val lates = mutableListOf<Long>()
        for (c in due) {
            need += c.amountPaise
            while (paidSoFar < need && pi < pays.size) { paidSoFar += pays[pi].amountPaise; pi++ }
            val clearedOn = if (paidSoFar >= need) pays.getOrNull(pi - 1)?.paidOn ?: c.dueOn else today
            if (!c.dueOn.isBefore(since)) lates += ChronoUnit.DAYS.between(c.dueOn, clearedOn).coerceAtLeast(0)
        }
        return if (lates.size >= 2) lates.average() else null
    }

    /** BR-14: a late payer pays more than [days] days late on average over at least 2 fees. */
    fun isLatePayer(avg: Double?, days: Int = 7) = avg != null && avg > days

    /** BR-15: often absent = 3 or more absences, or 30% or more of at least 4 classes, in the last 30 days. */
    fun isOftenAbsent(marks: List<Pair<LocalDate, String>>, today: LocalDate): Pair<Int, Int>? {
        val recent = marks.filter { !it.first.isBefore(today.minusDays(30)) && !it.first.isAfter(today) && it.second != "cancelled" }
        val absent = recent.count { it.second == "absent" }
        return if (absent >= 3 || (recent.size >= 4 && absent * 10 >= recent.size * 3)) absent to recent.size else null
    }

    /** BR-16: dues building up = two or more fees unpaid, or one unpaid and the next due within [days] days. */
    fun duesBuilding(ledger: Ledger, today: LocalDate, days: Long = 3): Building? {
        val unpaid = ledger.charges.filter { !it.charge.dueOn.isAfter(today) && it.outstandingPaise > 0 }
        if (unpaid.size >= 2) return Building(unpaid.size, null)
        if (unpaid.size == 1) {
            val next = ledger.charges.firstOrNull { it.charge.dueOn.isAfter(today) && it.outstandingPaise > 0 }
            if (next != null && ChronoUnit.DAYS.between(today, next.charge.dueOn) <= days) return Building(1, next.charge.dueOn)
        }
        return null
    }
}

data class Building(val unpaid: Int, val nextDue: LocalDate?)

/** FR-70: one month's figures. */
data class MonthStats(
    val month: YearMonth,
    val collectedPaise: Long,
    val held: Int,
    val absent: Int,
    val cancelled: Int,
    val minutesTaught: Long,
    val newStudents: Int,
)

data class SessionIn(val on: LocalDate, val status: String, val minutes: Long)

object Summary {
    fun of(
        month: YearMonth,
        payments: List<Pair<LocalDate, Long>>,
        sessions: List<SessionIn>,
        joined: List<LocalDate>,
    ): MonthStats {
        val inMonth = { d: LocalDate -> YearMonth.from(d) == month }
        val s = sessions.filter { inMonth(it.on) }
        return MonthStats(
            month = month,
            collectedPaise = payments.filter { inMonth(it.first) }.sumOf { it.second },
            held = s.count { it.status == "held" },
            absent = s.count { it.status == "absent" },
            cancelled = s.count { it.status == "cancelled" },
            minutesTaught = s.filter { it.status == "held" }.sumOf { it.minutes },
            newStudents = joined.count(inMonth),
        )
    }

    /** Change in percent from [before] to [now]; null when there is nothing to compare with. */
    fun change(now: Long, before: Long): Int? = if (before == 0L) null else (((now - before) * 100.0) / before).let { Math.round(it).toInt() }
}
