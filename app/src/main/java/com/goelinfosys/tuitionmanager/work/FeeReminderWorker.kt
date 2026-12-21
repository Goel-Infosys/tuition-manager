package com.goelinfosys.tuitionmanager.work

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.goelinfosys.tuitionmanager.TuitionApp
import com.goelinfosys.tuitionmanager.core.Dates
import com.goelinfosys.tuitionmanager.core.Money
import com.goelinfosys.tuitionmanager.data.repo.Snapshot
import com.goelinfosys.tuitionmanager.domain.fee.FeeEngine
import com.goelinfosys.tuitionmanager.data.repo.insights
import com.goelinfosys.tuitionmanager.domain.smart.InsightKind
import java.time.DayOfWeek
import java.time.LocalDate

data class Reminder(val studentId: String, val name: String, val text: String, val duePaise: Long, val daysLate: Long)

/**
 * FR-34 / BR-09: fees due today or overdue, and per class prepaid advances running low.
 * A student who left or completed still shows while they owe money.
 */
fun remindersFor(s: Snapshot, today: LocalDate): List<Reminder> =
    s.students.mapNotNull { st ->
        val ledger = s.ledgerFor(st.id, today)
        val active = st.status == "active"
        if (ledger.duePaise > 0) {
            val late = ledger.daysLate(today)
            val whenText = if (late == 0L) "due today" else "$late days late"
            val who = if (active) st.name else "${st.name} (${if (st.status == "left") "left" else "completed"})"
            Reminder(st.id, st.name, "$who: ${Money.rupees(ledger.duePaise)} $whenText", ledger.duePaise, late)
        } else if (!active) null
        else {
            val low = s.enrolments.filter { it.studentId == st.id && it.status == "active" }
                .any { FeeEngine.needsTopUp(s.planOf(it), ledger) }
            if (low) Reminder(st.id, st.name, "${st.name}: advance running low (${Money.rupees(ledger.advancePaise)} left)", 0, 0)
            else null
        }
    }.sortedByDescending { it.daysLate }

class FeeReminderWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val app = applicationContext as TuitionApp
        if (!app.settings.current().remindersOn) return Result.success()
        val today = Dates.today()
        val snap = app.repo.snapshotNow()
        val list = remindersFor(snap, today)
        // FR-69: dues building up every day; late payers and frequent absence once a week (Monday) so it does not nag.
        val smart = snap.insights(today).filter { it.kind == InsightKind.DUES_BUILDING || today.dayOfWeek == DayOfWeek.MONDAY }
        val lines = list.map { it.text } + smart.map { it.text }
        if (lines.isNotEmpty()) {
            val total = list.sumOf { it.duePaise }
            val title = if (total > 0) "Fees to collect: ${Money.rupees(total)}" else "Fee reminders"
            Notifier.fees(applicationContext, title, lines.distinct())
        }
        return Result.success()
    }
}
