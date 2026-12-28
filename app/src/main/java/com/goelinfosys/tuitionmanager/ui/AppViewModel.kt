package com.goelinfosys.tuitionmanager.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.goelinfosys.tuitionmanager.R
import com.goelinfosys.tuitionmanager.TuitionApp
import com.goelinfosys.tuitionmanager.data.db.EnrolmentEntity
import com.goelinfosys.tuitionmanager.data.db.StudentEntity
import com.goelinfosys.tuitionmanager.data.repo.Snapshot
import com.goelinfosys.tuitionmanager.data.repo.TuitionRepository
import com.goelinfosys.tuitionmanager.data.settings.Settings
import com.goelinfosys.tuitionmanager.domain.schedule.DayClass
import com.goelinfosys.tuitionmanager.work.Scheduler
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.LocalTime

/** One view model for the whole app: the data set is small (one teacher's students). */
class AppViewModel(application: Application) : AndroidViewModel(application) {
    private val app = application as TuitionApp
    private val repo get() = app.repo

    val snapshot: StateFlow<Snapshot?> = repo.snapshot.stateIn(viewModelScope, SharingStarted.Eagerly, null)
    val settings: StateFlow<Settings?> = app.settings.settings.stateIn(viewModelScope, SharingStarted.Eagerly, null)

    private val _messages = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val messages: SharedFlow<String> = _messages

    /** E9: screen to open from a notification tap; AppNav opens it and clears it. */
    val pendingRoute = kotlinx.coroutines.flow.MutableStateFlow<String?>(null)
    fun openRoute(route: String?) { if (route != null) pendingRoute.value = route }

    fun toast(text: String) { _messages.tryEmit(text) }

    /**
     * E3: a failed save shows a message instead of closing the app. [failures] goes up by one each time, so
     * screens can turn their Save button back on.
     */
    val failures = kotlinx.coroutines.flow.MutableStateFlow(0)
    private val errors = kotlinx.coroutines.CoroutineExceptionHandler { _, e ->
        android.util.Log.w("TuitionManager", "Save failed", e)
        failures.value += 1
        toast("Could not save. Please try again." + (e.message?.takeIf { it.length < 80 }?.let { " ($it)" } ?: ""))
    }

    fun updateSettings(change: (Settings) -> Settings) = viewModelScope.launch(errors) {
        val before = app.settings.current()
        app.settings.update(change)
        val after = app.settings.current()
        if (before.reminderHour != after.reminderHour) Scheduler.ensure(app, after.reminderHour, replace = true)
    }

    suspend fun newStudent(name: String) = repo.newStudent(name)

    init {
        // Fix data left by older versions (overlapping class days, courses of students who left).
        viewModelScope.launch(errors) { runCatching { repo.repairData() } }
    }

    fun saveStudent(s: StudentEntity, done: () -> Unit = {}) = viewModelScope.launch(errors) {
        val before = snapshot.value?.studentById?.get(s.id)
        val running = snapshot.value?.enrolments?.count { it.studentId == s.id && it.status == "active" } ?: 0
        repo.saveStudent(s)
        if (before?.status == "active" && s.status != "active" && running > 0) {
            toast(if (running == 1) "Their course is stopped too" else "Their $running courses are stopped too")
        }
        done()
    }

    fun saveEnrolment(
        e: EnrolmentEntity, courseName: String, slots: List<TuitionRepository.SlotInput>, feeFrom: LocalDate?,
        changes: com.goelinfosys.tuitionmanager.domain.fee.DateChanges, tutorialName: String?, commissionPaise: Long?, done: () -> Unit,
    ) = viewModelScope.launch(errors) {
        @Suppress("NAME_SHADOWING")
        val e = e.copy(tutorialId = tutorialName?.let { repo.tutorialByNameOrNew(it).id })
        val course = repo.courseByNameOrNew(courseName, e.feeType, e.amountPaise)
        val snap = snapshot.value
        val before = snap?.enrolmentById?.get(e.id)
        if (snap != null && before != null && before.status == "active" && e.status == "active" &&
            com.goelinfosys.tuitionmanager.domain.fee.FeeEngine.feeTermsChanged(snap.planOf(before), snap.planOf(e))
        ) {
            // BR-18: the new fee applies from the chosen date; earlier months keep the old one.
            val from = feeFrom ?: com.goelinfosys.tuitionmanager.core.Dates.today()
            repo.changeFee(before, e.copy(courseId = course.id), slots, from, changes)
            toast("New fee from ${com.goelinfosys.tuitionmanager.core.Dates.show(from)}. Earlier months keep the old fee.")
        } else if (before != null && before.status != "active" && e.status == "active") {
            // BR-17: started again after a break. The old course stays as it was (with any money still owed);
            // a new one starts now, so the months in between are not charged.
            val start = repo.restartEnrolment(before, e.copy(courseId = course.id), slots, changes)
            toast("Started again from ${com.goelinfosys.tuitionmanager.core.Dates.show(start)}. The break is not charged.")
        } else {
            repo.saveEnrolment(e.copy(courseId = course.id), slots, changes)
            // FR-84: entered with a new course, owed from its first day.
            if (before == null && commissionPaise != null && commissionPaise > 0) repo.addCommission(e.id, commissionPaise, LocalDate.parse(e.startOn))
        }
        done()
    }

    fun endAfterBreak(id: String) = viewModelScope.launch(errors) {
        repo.endAfterBreak(id); toast("Course stopped. Unpaid fees stay on the Dues list.")
    }

    fun deleteEnrolment(id: String, done: () -> Unit) = viewModelScope.launch(errors) {
        repo.deleteEnrolment(id); toast("Course deleted"); done()
    }

    fun deleteStudent(id: String, done: () -> Unit) = viewModelScope.launch(errors) {
        repo.deleteStudent(id); toast("Student deleted"); done()
    }

    fun mark(dc: DayClass, status: String) = viewModelScope.launch(errors) { repo.mark(dc, status) }

    fun unmark(dc: DayClass) = viewModelScope.launch(errors) { dc.sessionId?.let { repo.unmark(it) } }

    fun undoMove(dc: DayClass) = viewModelScope.launch(errors) { dc.sessionId?.let { repo.undoMove(it) } }

    fun reschedule(dc: DayClass, on: LocalDate, start: LocalTime) = viewModelScope.launch(errors) {
        repo.reschedule(dc, on, start)
        toast("Class moved to ${com.goelinfosys.tuitionmanager.core.Dates.show(on)}, ${com.goelinfosys.tuitionmanager.core.Dates.showTime(start)}")
    }

    /** FR-80: a class of the regular week changed, added or removed on the Timetable. */
    fun changeWeek(enrolmentId: String, remove: TuitionRepository.SlotInput?, add: List<TuitionRepository.SlotInput>) = viewModelScope.launch(errors) {
        val from = repo.changeWeek(enrolmentId, remove, add) ?: return@launch
        val today = com.goelinfosys.tuitionmanager.core.Dates.today()
        toast(
            if (from.isAfter(today)) app.getString(R.string.week_saved_from, com.goelinfosys.tuitionmanager.core.Dates.showShort(from))
            else app.getString(R.string.week_saved),
        )
    }

    fun addExtra(enrolmentId: String, on: LocalDate, start: LocalTime, end: LocalTime) = viewModelScope.launch(errors) {
        repo.addExtraClass(enrolmentId, on, start, end); toast("Extra class added")
    }

    fun setPlace(enrolmentId: String, lat: Double, lng: Double) = viewModelScope.launch(errors) {
        repo.setPlace(enrolmentId, lat, lng); toast("Place saved for automatic attendance")
    }

    fun recordPayment(
        studentId: String, amount: Long, mode: String, on: LocalDate, note: String,
        forEnrolmentId: String?, forPeriod: LocalDate?, done: () -> Unit,
    ) =
        viewModelScope.launch(errors) {
            repo.recordPayment(studentId, amount, mode, on, note, forEnrolmentId, forPeriod)
            toast("Payment saved")
            done()
        }

    fun editPayment(id: String, amount: Long, mode: String, on: LocalDate) = viewModelScope.launch(errors) {
        repo.editPayment(id, amount, mode, on); toast("Receipt corrected")
    }

    fun addCommission(enrolmentId: String, amount: Long, owedOn: LocalDate) = viewModelScope.launch(errors) {
        repo.addCommission(enrolmentId, amount, owedOn); toast("Commission added")
    }

    fun editCommission(id: String, amount: Long, owedOn: LocalDate) = viewModelScope.launch(errors) {
        repo.editCommission(id, amount, owedOn); toast("Commission changed")
    }

    fun setCommissionPaid(id: String, on: LocalDate?) = viewModelScope.launch(errors) {
        repo.setCommissionPaid(id, on); toast(if (on != null) "Commission marked paid" else "Commission is unpaid again")
    }

    fun deleteCommission(id: String) = viewModelScope.launch(errors) { repo.deleteCommission(id); toast("Commission deleted") }

    fun setMonthFee(enrolmentId: String, period: LocalDate, amount: Long) = viewModelScope.launch(errors) {
        repo.setMonthFee(enrolmentId, period, amount); toast("Fee changed for this month only")
    }

    fun setPaymentFor(id: String, enrolmentId: String?, period: LocalDate?) = viewModelScope.launch(errors) {
        repo.setPaymentFor(id, enrolmentId, period); toast("Payment moved")
    }

    /** BR-36. */
    fun payOldestFirst(studentId: String) = viewModelScope.launch(errors) {
        repo.payOldestFirst(studentId); toast("Payments put in date order")
    }

    fun cancelPayment(id: String) = viewModelScope.launch(errors) {
        repo.cancelPayment(id); toast("Receipt cancelled")
    }
}
