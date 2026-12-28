package com.goelinfosys.tuitionmanager.data.repo

import androidx.room.withTransaction
import com.goelinfosys.tuitionmanager.core.Dates
import com.goelinfosys.tuitionmanager.core.Ids
import com.goelinfosys.tuitionmanager.data.db.AppDatabase
import com.goelinfosys.tuitionmanager.data.db.ClassSessionEntity
import com.goelinfosys.tuitionmanager.data.db.CommissionEntity
import com.goelinfosys.tuitionmanager.data.db.CourseBreakEntity
import com.goelinfosys.tuitionmanager.data.db.CourseEntity
import com.goelinfosys.tuitionmanager.data.db.EnrolmentEntity
import com.goelinfosys.tuitionmanager.data.db.FeeShiftEntity
import com.goelinfosys.tuitionmanager.data.db.MonthFeeEntity
import com.goelinfosys.tuitionmanager.data.db.PaymentEntity
import com.goelinfosys.tuitionmanager.data.db.ScheduleSlotEntity
import com.goelinfosys.tuitionmanager.data.db.StudentEntity
import com.goelinfosys.tuitionmanager.data.db.TutorialEntity
import com.goelinfosys.tuitionmanager.domain.fee.Account
import com.goelinfosys.tuitionmanager.domain.fee.Billing
import com.goelinfosys.tuitionmanager.domain.fee.Charge
import com.goelinfosys.tuitionmanager.domain.fee.ClassMark
import com.goelinfosys.tuitionmanager.domain.fee.CourseBreak
import com.goelinfosys.tuitionmanager.domain.fee.DateChanges
import com.goelinfosys.tuitionmanager.domain.fee.DueShift
import com.goelinfosys.tuitionmanager.domain.fee.FeeEngine
import com.goelinfosys.tuitionmanager.domain.fee.FeePlan
import com.goelinfosys.tuitionmanager.domain.fee.FeeType
import com.goelinfosys.tuitionmanager.domain.fee.Ledger
import com.goelinfosys.tuitionmanager.domain.fee.PaymentIn
import com.goelinfosys.tuitionmanager.domain.schedule.DayClass
import com.goelinfosys.tuitionmanager.domain.schedule.MarkedSession
import com.goelinfosys.tuitionmanager.domain.schedule.ScheduleEngine
import com.goelinfosys.tuitionmanager.domain.schedule.Slot
import com.goelinfosys.tuitionmanager.domain.schedule.WeeklyClass
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import java.time.LocalDate
import java.time.LocalTime

private fun FeeShiftEntity.toDomain() = DueShift(LocalDate.parse(onDate), partPaise)
private fun CourseBreakEntity.toDomain() = CourseBreak(LocalDate.parse(fromDate), backOn?.let(LocalDate::parse), partPaise)

/** Everything the screens need, recomputed whenever any table changes. */
data class Snapshot(
    val students: List<StudentEntity> = emptyList(),
    val courses: List<CourseEntity> = emptyList(),
    val enrolments: List<EnrolmentEntity> = emptyList(),
    val slots: List<ScheduleSlotEntity> = emptyList(),
    val sessions: List<ClassSessionEntity> = emptyList(),
    val payments: List<PaymentEntity> = emptyList(),
    /** Every student's name, deleted ones too, for receipts (BR-02). */
    val names: Map<String, String> = emptyMap(),
    val feeShifts: List<FeeShiftEntity> = emptyList(),
    val courseBreaks: List<CourseBreakEntity> = emptyList(),
    val tutorials: List<TutorialEntity> = emptyList(),
    val monthFees: List<MonthFeeEntity> = emptyList(),
    val commissions: List<CommissionEntity> = emptyList(),
) {
    fun nameOf(studentId: String): String = studentById[studentId]?.name ?: names[studentId] ?: ""

    val studentById by lazy { students.associateBy { it.id } }
    val courseById by lazy { courses.associateBy { it.id } }
    val enrolmentById by lazy { enrolments.associateBy { it.id } }
    val activePayments by lazy { payments.filter { it.cancelledOn == null } }

    /**
     * FR-73: the day each student started: the start of their first course, so a fee change or a restart
     * (each a new enrolment) does not move them. A student with no course yet uses their joining date.
     */
    val startedOn: Map<String, String> by lazy {
        val firstCourse = enrolments.groupBy { it.studentId }.mapValues { (_, list) -> list.minOf { it.startOn } }
        students.associate { it.id to (firstCourse[it.id] ?: it.joinedOn) }
    }

    /** FR-73: newest starting date first; the same date goes by name. */
    val studentsNewestFirst: List<StudentEntity> by lazy {
        students.sortedWith(compareByDescending<StudentEntity> { startedOn.getValue(it.id) }.thenBy { it.name.lowercase() })
    }

    private val shiftsByEnrolment by lazy {
        feeShifts.groupBy({ it.enrolmentId }, { it.toDomain() })
    }
    private val breaksByEnrolment by lazy { courseBreaks.groupBy({ it.enrolmentId }, { it.toDomain() }) }

    private val monthFeesByEnrolment by lazy {
        monthFees.groupBy { it.enrolmentId }.mapValues { (_, l) -> l.associate { LocalDate.parse(it.periodOn) to it.amountPaise } }
    }

    /** BR-24: payment date shifts of a course, earliest first. */
    fun shiftsOf(enrolmentId: String): List<DueShift> = shiftsByEnrolment[enrolmentId].orEmpty().sortedBy { it.on }

    /** BR-25: breaks of a course, earliest first. */
    fun breaksOf(enrolmentId: String): List<CourseBreak> = breaksByEnrolment[enrolmentId].orEmpty().sortedBy { it.from }

    /** FR-76: the tutorial a course came through; null for a direct student. */
    fun tutorialName(e: EnrolmentEntity): String? = tutorials.firstOrNull { it.id == e.tutorialId }?.name

    /** FR-84: unpaid commission by tutorial, the one owed longest first. */
    fun unpaidCommission(): List<TutorialCommission> = byTutorial(commissions.filter { it.paidOn == null })
        .sortedBy { t -> t.items.minOf { it.owedOn } }

    /** FR-84: paid commission by tutorial, the last paid first. */
    fun paidCommission(): List<TutorialCommission> = byTutorial(commissions.filter { it.paidOn != null })
        .map { t -> t.copy(items = t.items.sortedByDescending { it.paidOn }) }.sortedByDescending { it.items.first().paidOn }

    /** BR-38: what the parent of a tutorial student paid, the tutorial's commission, and what is left for the teacher. */
    fun shareOf(studentId: String, today: LocalDate): TutorialShare {
        val ledger = ledgerFor(studentId, today)
        val kept = enrolments.filter { it.studentId == studentId && collectorOf(it) == "tutorial" }
            .sumOf { FeeEngine.keptByTutorial(planOf(it), ledger.charges, today) }
        val owed = commissions.filter { it.studentId == studentId }.sumOf { it.amountPaise }
        return TutorialShare(ledger.totalPaidPaise + kept, kept + owed, (ledger.totalPaidPaise - owed).coerceAtLeast(0))
    }

    /** BR-37: "me" or "tutorial"; null for a direct student. */
    fun collectorOf(e: EnrolmentEntity): String? = if (e.tutorialId == null) null else e.collectedBy ?: "tutorial"

    /** Students who have, or had, a course through a tutorial, by name. */
    fun tutorialStudents(): List<StudentEntity> {
        val ids = (enrolments.filter { it.tutorialId != null }.map { it.studentId } + commissions.map { it.studentId }).toSet()
        return students.filter { it.id in ids }.sortedBy { it.name.lowercase() }
    }

    private fun byTutorial(list: List<CommissionEntity>) = list.groupBy { it.tutorialId }
        .map { (id, items) -> TutorialCommission(id, tutorials.firstOrNull { it.id == id }?.name ?: "", items) }

    fun enrolmentLabel(e: EnrolmentEntity): String = courseById[e.courseId]?.name ?: "Course"

    fun studentFor(enrolmentId: String): StudentEntity? =
        enrolmentById[enrolmentId]?.let { studentById[it.studentId] }

    fun planOf(e: EnrolmentEntity) = FeePlan(
        enrolmentId = e.id,
        label = enrolmentLabel(e),
        type = FeeType.valueOf(e.feeType),
        amountPaise = e.amountPaise,
        startOn = LocalDate.parse(e.startOn),
        endOn = e.endOn?.let(LocalDate::parse),
        dueDay = e.dueDay,
        instalments = e.instalments,
        chargeAbsent = e.chargeAbsent,
        billing = Billing.valueOf(e.billing),
        feesFrom = e.feesFrom?.let(LocalDate::parse),
        shifts = shiftsOf(e.id),
        breaks = breaksOf(e.id),
        firstPaise = e.firstMonthPaise,
        monthPaise = monthFeesByEnrolment[e.id].orEmpty(),
    )

    private val classMarks by lazy {
        sessions.map { ClassMark(it.enrolmentId, LocalDate.parse(it.onDate), it.status) }
    }

    fun chargesFor(studentId: String, upTo: LocalDate): List<Charge> {
        // Charges are listed a little ahead so upcoming dues show; only due ones count (ledger).
        val horizon = upTo.plusMonths(1)
        return enrolments.filter { it.studentId == studentId }.flatMap {
            FeeEngine.charges(planOf(it), classMarks, if (it.feeType == "PER_CLASS") upTo else horizon)
        }
    }

    /** BR-31: a student's fees and payments up to [paidUpTo], with [extra] as one more payment. */
    fun accountFor(studentId: String, today: LocalDate, paidUpTo: LocalDate? = null, extra: PaymentIn? = null): Account = FeeEngine.account(
        enrolments.filter { it.studentId == studentId }.map(::planOf),
        chargesFor(studentId, today),
        activePayments.filter { it.studentId == studentId && (paidUpTo == null || !LocalDate.parse(it.paidOn).isAfter(paidUpTo)) }
            .map { PaymentIn(it.id, LocalDate.parse(it.paidOn), it.amountPaise, it.enrolmentId, it.forPeriod?.let(LocalDate::parse)) } +
            listOfNotNull(extra),
    )

    /** BR-36: the student's ledger with every payment on the oldest fee first; null when the payments are in order. */
    fun inDateOrder(studentId: String, today: LocalDate): Ledger? = FeeEngine.inDateOrder(accountFor(studentId, today), today)

    /** BR-31: a student's courses without a fixed fee, the running one first. Stopped ones stay, as a tutorial can pay late. */
    fun notFixedCourses(studentId: String): List<EnrolmentEntity> =
        enrolments.filter { it.studentId == studentId && it.feeType == "NOT_FIXED" && it.status != "changed" }
            .sortedWith(compareBy<EnrolmentEntity> { it.status != "active" }.thenByDescending { it.startOn })

    fun hasFixedFee(studentId: String): Boolean = enrolments.any { it.studentId == studentId && it.feeType != "NOT_FIXED" }

    /** [today] is the day the ledger is for; with [paidUpTo], later payments are left out (F12, past months). */
    fun ledgerFor(studentId: String, today: LocalDate, paidUpTo: LocalDate? = null): Ledger =
        ledgerCache.getOrPut(Triple(studentId, today, paidUpTo)) { ledgerUncached(studentId, today, paidUpTo) }

    private fun ledgerUncached(studentId: String, today: LocalDate, paidUpTo: LocalDate?): Ledger = FeeEngine.ledger(accountFor(studentId, today, paidUpTo), today)

    /**
     * BR-20: what a new payment would pay, before it is saved, so the teacher sees it on the payment sheet.
     * Each pair is a fee and the part of the payment that goes to it.
     */
    fun previewCovers(
        studentId: String, amountPaise: Long, paidOn: LocalDate, forEnrolmentId: String?, forPeriod: LocalDate?, today: LocalDate,
    ): List<Pair<Charge, Long>> {
        val probe = PaymentIn("\u0000new", paidOn, amountPaise, forEnrolmentId, forPeriod)
        return FeeEngine.ledger(accountFor(studentId, today, extra = probe), today).charges
            .mapNotNull { c -> c.paidBy.firstOrNull { it.paymentId == probe.id }?.let { c.charge to it.amountPaise } }
    }

    /**
     * Class days of running courses, and of ended courses up to their end date (so past weeks still show
     * them, e.g. a course whose fee changed, BR-18).
     */
    val domainSlots by lazy {
        slots.mapNotNull {
            val e = enrolmentById[it.enrolmentId] ?: return@mapNotNull null
            val end = if (e.status == "active") null else (e.endOn?.let(LocalDate::parse) ?: return@mapNotNull null)
            val to = listOfNotNull(it.validTo?.let(LocalDate::parse), end).minOrNull()
            Slot(it.id, it.enrolmentId, it.weekday, LocalTime.parse(it.startTime), LocalTime.parse(it.endTime),
                LocalDate.parse(it.validFrom), to)
        }.flatMap { ScheduleEngine.outsideBreaks(it, breaksOf(it.enrolmentId)) }
    }

    /** FR-78: the regular week of running courses, Monday (1) to Sunday (7), as it stands on [today]. */
    fun regularWeek(today: LocalDate): Map<Int, List<WeeklyClass>> = ScheduleEngine.regularWeek(
        today,
        slots.mapNotNull {
            // A course whose fee changes on a later date runs under the old enrolment until then (BR-18).
            val e = enrolmentById[it.enrolmentId]?.takeIf { e -> e.status == "active" || e.status == "changed" } ?: return@mapNotNull null
            val end = if (e.status == "active") null else (e.endOn?.let(LocalDate::parse) ?: return@mapNotNull null)
            Slot(it.id, it.enrolmentId, it.weekday, LocalTime.parse(it.startTime), LocalTime.parse(it.endTime),
                LocalDate.parse(it.validFrom), listOfNotNull(it.validTo?.let(LocalDate::parse), end).minOrNull())
        },
        breaksByEnrolment,
    ) { id -> enrolmentById[id]?.let { it.studentId + "/" + it.courseId } ?: id }

    private val marked by lazy {
        ScheduleEngine.linkMoves(sessions.map { it.toMarked() })
    }

    // E4: a snapshot never changes, so each day's classes and each ledger are worked out once and kept.
    private val dayCache = java.util.concurrent.ConcurrentHashMap<LocalDate, List<DayClass>>()
    private val ledgerCache = java.util.concurrent.ConcurrentHashMap<Triple<String, LocalDate, LocalDate?>, Ledger>()

    fun classesOn(day: LocalDate): List<DayClass> = dayCache.getOrPut(day) { ScheduleEngine.classesOn(day, domainSlots, marked) }

    /** FR-81: the next dates of a regular class, each as it stands: planned, off, or moved. */
    fun comingDates(c: WeeklyClass, today: LocalDate, count: Int = 4, weeks: Int = 10): List<ScheduleEngine.ComingDate> {
        val e = enrolmentById[c.enrolmentId] ?: return emptyList()
        val same = enrolments.filter { it.studentId == e.studentId && it.courseId == e.courseId }.map { it.id }.toSet()
        return ScheduleEngine.comingDates(c.weekday, c.start, same, today, domainSlots, marked, count, weeks)
    }

    /**
     * FR-71: planned classes of the last [days] days (not today) that were never marked, oldest first.
     * Classes before the course was added to the app are not asked for.
     */
    fun unmarkedBefore(today: LocalDate, days: Long = 14): List<DayClass> = ScheduleEngine.unmarked(
        today.minusDays(days), today.minusDays(1), domainSlots, marked,
        enrolments.associate { it.id to (Dates.localDateOf(it.createdAt) ?: LocalDate.MIN) },
    )

    fun sessionById(id: String?): ClassSessionEntity? = id?.let { sid -> sessions.firstOrNull { it.id == sid } }
}

/** FR-84: the commission of one tutorial. */
data class TutorialCommission(val tutorialId: String, val name: String, val items: List<CommissionEntity>) {
    val totalPaise: Long get() = items.sumOf { it.amountPaise }
}

/** BR-38. */
data class TutorialShare(val parentPaidPaise: Long, val commissionPaise: Long, val gotPaise: Long)

private fun ClassSessionEntity.toMarked() = MarkedSession(
    id, enrolmentId, LocalDate.parse(onDate), LocalTime.parse(startTime), LocalTime.parse(endTime), status, isExtra, note,
)

class TuitionRepository(private val db: AppDatabase) {

    val snapshot: Flow<Snapshot> = combine(
        db.students().all(), db.courses().all(), db.enrolments().all(),
        db.slots().all(), db.sessions().all(),
    ) { st, co, en, sl, se -> Snapshot(st, co, en, sl, se) }
        .combine(db.payments().all()) { s, p -> s.copy(payments = p) }
        .combine(db.students().names()) { s, n -> s.copy(names = n.associate { it.id to it.name }) }
        .combine(db.feeShifts().all()) { s, f -> s.copy(feeShifts = f) }
        .combine(db.courseBreaks().all()) { s, b -> s.copy(courseBreaks = b) }
        .combine(db.tutorials().all()) { s, t -> s.copy(tutorials = t) }
        .combine(db.monthFees().all()) { s, m -> s.copy(monthFees = m) }
        .combine(db.commissions().all()) { s, c -> s.copy(commissions = c) }

    suspend fun snapshotNow(): Snapshot = Snapshot(
        students = db.students().allNow(), courses = db.courses().allNow(),
        enrolments = db.enrolments().allNow(), slots = db.slots().allNow(),
        sessions = db.sessions().allNow(), payments = db.payments().allNow(),
        feeShifts = db.feeShifts().allNow(), courseBreaks = db.courseBreaks().allNow(),
        tutorials = db.tutorials().allNow(), monthFees = db.monthFees().allNow(),
        commissions = db.commissions().allNow(),
    )

    fun student(id: String) = db.students().byId(id)

    suspend fun newStudent(name: String): StudentEntity {
        val now = Dates.nowUtc()
        return StudentEntity(id = Ids.new(), name = name, joinedOn = Dates.today().toString(), createdAt = now, updatedAt = now)
    }

    suspend fun courseByNameOrNew(name: String, feeType: String, amount: Long): CourseEntity {
        db.courses().byName(name.trim())?.let { return it }
        val now = Dates.nowUtc()
        val c = CourseEntity(Ids.new(), name.trim(), defaultFeeType = feeType, defaultAmountPaise = amount, createdAt = now, updatedAt = now)
        db.courses().upsert(c)
        return c
    }

    suspend fun tutorialByNameOrNew(name: String): TutorialEntity {
        db.tutorials().byName(name.trim())?.let { return it }
        val now = Dates.nowUtc()
        return TutorialEntity(Ids.new(), name.trim(), createdAt = now, updatedAt = now).also { db.tutorials().upsert(it) }
    }

    data class SlotInput(val weekday: Int, val start: LocalTime, val end: LocalTime)

    /**
     * Saves an enrolment. When its class days or times change, the old ones stay for days already past
     * and the new ones start today (or on the start date); see ScheduleEngine.newSlotsFrom.
     * [changes] replaces the course's payment date shifts and breaks (BR-24, BR-25).
     */
    suspend fun saveEnrolment(e: EnrolmentEntity, slots: List<SlotInput>, changes: DateChanges = DateChanges()): Unit = db.withTransaction {
        val now = Dates.nowUtc()
        val before = db.enrolments().get(e.id)
        val isNew = before == null
        db.enrolments().upsert(e.copy(updatedAt = now))
        // BR-37: a corrected tutorial takes the unpaid commission with it.
        if (before?.tutorialId != null && e.tutorialId != null && before.tutorialId != e.tutorialId) {
            db.commissions().allNow().filter { it.enrolmentId == e.id && it.paidOn == null && it.tutorialId == before.tutorialId }
                .forEach { db.commissions().upsert(it.copy(tutorialId = e.tutorialId, updatedAt = now)) }
        }
        // BR-20: money received while there was no fixed fee was never marked for a month, so it pays the oldest fee first.
        if (before?.feeType == "NOT_FIXED" && e.feeType != "NOT_FIXED") {
            db.payments().allNow().filter { it.enrolmentId == e.id }.forEach { db.payments().setFor(it.id, null, null, now) }
        }
        val starts = LocalDate.parse(e.startOn)
        saveChanges(e.id, DateChanges(
            if (e.feeType == "MONTHLY") changes.shifts.filter { it.on.isAfter(starts) } else emptyList(),
            changes.breaks.filter { it.backOn == null || it.backOn.isAfter(starts) },
        ), now)
        // D14: a corrected start date moves the class days with it, so no classes show before the start
        // (moved later) and the first weeks are not missing (moved earlier).
        if (before != null && before.startOn != e.startOn) {
            val oldStart = LocalDate.parse(before.startOn)
            val newStart = LocalDate.parse(e.startOn)
            db.slots().allNow().filter { it.enrolmentId == e.id }.forEach { sl ->
                val vf = LocalDate.parse(sl.validFrom)
                val vt = sl.validTo?.let(LocalDate::parse)
                when {
                    vt != null && vt.isBefore(newStart) -> db.slots().upsert(sl.copy(isDeleted = true, updatedAt = now))
                    vf.isBefore(newStart) || vf == oldStart -> db.slots().upsert(sl.copy(validFrom = newStart.toString(), updatedAt = now))
                }
            }
        }
        saveSlots(e, isNew, slots, now)
        Unit
    }

    /**
     * Replaces the regular class days of a course. Past days keep the old ones. With [afterToday] the change
     * starts tomorrow. Returns the first day of the new ones, or null when nothing changed.
     */
    private suspend fun saveSlots(e: EnrolmentEntity, isNew: Boolean, slots: List<SlotInput>, now: String, afterToday: Boolean = false): LocalDate? {
        val open = db.slots().openFor(e.id)
        val same = open.map { Triple(it.weekday, it.startTime, it.endTime) }.toSet() ==
            slots.map { Triple(it.weekday, it.start.toString(), it.end.toString()) }.toSet()
        if (!isNew && same) return null
        val today = Dates.today()
        // Days set earlier today are a correction, not a change: replace them, keeping their first day.
        val madeToday = open.isNotEmpty() && open.all { Dates.localDateOf(it.createdAt) == today } &&
            (!afterToday || open.all { LocalDate.parse(it.validFrom).isAfter(today) })
        val from = if (madeToday) open.minOf { LocalDate.parse(it.validFrom) }
        else ScheduleEngine.newSlotsFrom(isNew, LocalDate.parse(e.startOn), if (afterToday) today.plusDays(1) else today)
        if (madeToday) open.forEach { db.slots().upsert(it.copy(isDeleted = true, updatedAt = now)) }
        else db.slots().closeAll(e.id, from.minusDays(1).toString(), now)
        slots.forEach {
            db.slots().upsert(
                ScheduleSlotEntity(Ids.new(), e.id, it.weekday, it.start.toString(), it.end.toString(),
                    validFrom = from.toString(), createdAt = now, updatedAt = now),
            )
        }
        return from
    }

    /**
     * FR-80: changes the regular week of a running course from the Timetable: takes out [remove] and puts in [add].
     * Fees, breaks and marked classes stay as they are. When today's class is already marked the change starts
     * tomorrow, so today never shows the class twice (BR-34). A course has one class a day (FR-11).
     * Returns the first day of the new days, or null when nothing changed.
     */
    suspend fun changeWeek(enrolmentId: String, remove: SlotInput?, add: List<SlotInput>): LocalDate? = db.withTransaction {
        val e = db.enrolments().get(enrolmentId)?.takeIf { it.status == "active" && !it.isDeleted } ?: error("Course not running")
        val before = db.slots().openFor(e.id).map { SlotInput(it.weekday, LocalTime.parse(it.startTime), LocalTime.parse(it.endTime)) }
        val after = before.filter { it != remove } + add
        require(after.distinctBy { it.weekday }.size == after.size) { "One class a day for a course" }
        val today = Dates.today()
        val marked = db.sessions().onDate(today.toString())
            .any { it.enrolmentId == e.id && !it.isExtra && !it.isDeleted && it.status != ScheduleEngine.PLANNED }
        val from = saveSlots(e, isNew = false, after, Dates.nowUtc(), afterToday = marked)
        if (from != null && remove != null) carryOneDateChanges(e.id, remove, add.singleOrNull(), from)
        from
    }

    /**
     * BR-35: coming dates already called off or moved stay so when the regular class changes: the change goes with
     * the class of the same week. When the class is removed, called off dates are not needed any more and a
     * moved class stays where it was put.
     */
    private suspend fun carryOneDateChanges(enrolmentId: String, old: SlotInput, new: SlotInput?, from: LocalDate) {
        val now = Dates.nowUtc()
        val all = db.sessions().allNow()
        val marked = all.map { it.toMarked() }
        all.filter {
            it.enrolmentId == enrolmentId && !it.isExtra && LocalTime.parse(it.startTime) == old.start &&
                (it.status == "cancelled" || it.status == ScheduleEngine.MOVED) &&
                LocalDate.parse(it.onDate).let { d -> !d.isBefore(from) && d.dayOfWeek.value == old.weekday }
        }.forEach { s ->
            val on = new?.let { LocalDate.parse(s.onDate).plusDays((it.weekday - old.weekday).toLong()) }?.takeIf { !it.isBefore(from) }
            val movedTo = if (s.status != ScheduleEngine.MOVED) null
            else ScheduleEngine.moveChain(s.id, marked).lastOrNull()?.takeIf { it != s.id }?.let { db.sessions().byId(it) }
            when {
                new == null || on == null -> if (s.status == "cancelled") db.sessions().remove(s.id, now)
                // Moved by hand to what is now the regular day and time: just the regular class again.
                movedTo != null && movedTo.status == ScheduleEngine.PLANNED && movedTo.onDate == on.toString() &&
                    LocalTime.parse(movedTo.startTime) == new.start -> undoMove(s.id)
                else -> db.sessions().upsert(s.copy(onDate = on.toString(), startTime = new.start.toString(), endTime = new.end.toString(), updatedAt = now))
            }
        }
    }

    /** Keeps the rows that did not change, removes the ones taken away and adds the new ones. */
    private suspend fun saveChanges(enrolmentId: String, c: DateChanges, now: String) {
        val oldShifts = db.feeShifts().allNow().filter { it.enrolmentId == enrolmentId }.associateBy { it.toDomain() }
        (oldShifts - c.shifts.toSet()).values.forEach { db.feeShifts().upsert(it.copy(isDeleted = true, updatedAt = now)) }
        (c.shifts.toSet() - oldShifts.keys).forEach {
            db.feeShifts().upsert(FeeShiftEntity(Ids.new(), enrolmentId, it.on.toString(), it.partPaise, createdAt = now, updatedAt = now))
        }
        val oldBreaks = db.courseBreaks().allNow().filter { it.enrolmentId == enrolmentId }.associateBy { it.toDomain() }
        (oldBreaks - c.breaks.toSet()).values.forEach { db.courseBreaks().upsert(it.copy(isDeleted = true, updatedAt = now)) }
        (c.breaks.toSet() - oldBreaks.keys).forEach {
            db.courseBreaks().upsert(CourseBreakEntity(Ids.new(), enrolmentId, it.from.toString(), it.backOn?.toString(), it.partPaise, createdAt = now, updatedAt = now))
        }
    }

    /**
     * BR-17: restarts a stopped course as a new enrolment from [FeeEngine.restartOn], with the edited fee and
     * days. The stopped one is left untouched. A student who had left or completed becomes active again.
     * Returns the new start date.
     */
    suspend fun restartEnrolment(old: EnrolmentEntity, edited: EnrolmentEntity, slots: List<SlotInput>, changes: DateChanges = DateChanges()): LocalDate =
        db.withTransaction {
            val now = Dates.nowUtc()
            val start = FeeEngine.restartOn(old.endOn?.let(LocalDate::parse), LocalDate.parse(edited.startOn), Dates.today())
            val fresh = edited.copy(
                id = Ids.new(), status = "active", startOn = start.toString(), endOn = null, feesFrom = null, firstMonthPaise = null,
                createdAt = now, updatedAt = now,
            )
            // Shifts and breaks from before it stopped belong to the old course.
            saveEnrolment(fresh, slots, DateChanges(changes.shifts.filter { it.on.isAfter(start) }, changes.breaks.filter { it.from.isAfter(start) }))
            db.students().get(old.studentId)?.takeIf { it.status != "active" }?.let {
                db.students().upsert(it.copy(status = "active", updatedAt = now))
            }
            start
        }

    /**
     * BR-18: the fee terms of a running course change from [from]. The old course ends the day before and
     * keeps its fee for earlier months; a new one with the new terms starts on [from], with the same days,
     * place and settings. Classes already marked on or after [from] move to the new one.
     * If [from] is on or before the start date, the change applies to the whole course.
     */
    suspend fun changeFee(
        old: EnrolmentEntity, edited: EnrolmentEntity, slots: List<SlotInput>, from: LocalDate, changes: DateChanges = DateChanges(),
    ) = db.withTransaction {
        if (!from.isAfter(LocalDate.parse(old.startOn))) { saveEnrolment(edited, slots, changes); return@withTransaction }
        val now = Dates.nowUtc()
        val newId = Ids.new()
        // BR-32: the first month stays with the old fee.
        db.enrolments().upsert(old.copy(status = "changed", endOn = from.minusDays(1).toString(),
            firstMonthPaise = if (old.feeType == "MONTHLY" && edited.feeType == "MONTHLY") edited.firstMonthPaise else old.firstMonthPaise, updatedAt = now))
        db.slots().closeAll(old.id, from.minusDays(1).toString(), now)
        // BR-24, BR-25: earlier shifts and breaks stay with the old fee; the new one goes on with the day they set.
        val (stay, go, payDay) = FeeEngine.splitChanges(snapshotNow().planOf(old), changes, from)
        saveChanges(old.id, stay, now)
        val keepDay = when {
            edited.feeType != "MONTHLY" -> edited.dueDay
            old.feeType == "MONTHLY" && edited.dueDay == old.dueDay -> payDay
            else -> edited.dueDay ?: LocalDate.parse(old.startOn).dayOfMonth
        }
        val fresh = edited.copy(
            id = newId, status = "active", startOn = from.toString(), endOn = null, dueDay = keepDay,
            feesFrom = old.feesFrom?.takeIf { LocalDate.parse(it).isAfter(from) }, firstMonthPaise = null,
            createdAt = now, updatedAt = now,
        )
        saveEnrolment(fresh, slots, go)
        db.sessions().move(old.id, newId, from.toString(), now)
        // BR-33: amounts agreed for months from this date on go with the new fee.
        if (edited.feeType == "MONTHLY") db.monthFees().allNow().filter { it.enrolmentId == old.id && it.periodOn >= from.toString() }
            .forEach { db.monthFees().upsert(it.copy(enrolmentId = newId, updatedAt = now)) }
        // BR-20: so do payments marked for those months.
        if (old.feeType == "MONTHLY" && edited.feeType == "MONTHLY") db.payments().allNow()
            .filter { it.enrolmentId == old.id && it.forPeriod != null && it.forPeriod >= from.toString() }
            .forEach { db.payments().setFor(it.id, newId, it.forPeriod, now) }
    }

    /**
     * BR-33: sets the fee of one month; the other months stay as they are. [periodOn] is the day that month's
     * fee starts. The first month is kept with the course, where the form shows it too (BR-32).
     */
    suspend fun setMonthFee(enrolmentId: String, periodOn: LocalDate, amountPaise: Long) = db.withTransaction {
        require(amountPaise >= 0)
        val e = db.enrolments().get(enrolmentId) ?: return@withTransaction
        val now = Dates.nowUtc()
        val old = db.monthFees().allNow().filter { it.enrolmentId == enrolmentId && it.periodOn == periodOn.toString() }
        if (FeeEngine.isFirstMonth(snapshotNow().planOf(e), periodOn)) {
            old.forEach { db.monthFees().upsert(it.copy(isDeleted = true, updatedAt = now)) }
            db.enrolments().upsert(e.copy(firstMonthPaise = amountPaise, updatedAt = now))
        } else {
            db.monthFees().upsert(old.firstOrNull()?.copy(amountPaise = amountPaise, updatedAt = now)
                ?: MonthFeeEntity(Ids.new(), enrolmentId, periodOn.toString(), amountPaise, createdAt = now, updatedAt = now))
        }
    }

    /**
     * BR-25: a student on a break who is not coming back. The course stops today and fees from before the break
     * stay due. When it was their only running course the student is marked as left too.
     */
    suspend fun endAfterBreak(id: String) = db.withTransaction {
        val e = db.enrolments().get(id) ?: return@withTransaction
        val others = db.enrolments().allNow().any { it.studentId == e.studentId && it.id != id && it.status == "active" }
        val student = db.students().get(e.studentId)
        if (!others && student != null) saveStudent(student.copy(status = "left"))
        else db.enrolments().upsert(e.copy(status = "left", endOn = Dates.today().toString(), updatedAt = Dates.nowUtc()))
    }

    /** FR-84: a commission to pay the tutorial of this course. Nothing happens for a direct student. */
    suspend fun addCommission(enrolmentId: String, amountPaise: Long, owedOn: LocalDate) = db.withTransaction {
        require(amountPaise > 0)
        val e = db.enrolments().get(enrolmentId) ?: return@withTransaction
        val tutorialId = e.tutorialId ?: return@withTransaction
        val now = Dates.nowUtc()
        db.commissions().upsert(CommissionEntity(Ids.new(), e.studentId, e.id, tutorialId, amountPaise, owedOn.toString(), createdAt = now, updatedAt = now))
    }

    suspend fun editCommission(id: String, amountPaise: Long, owedOn: LocalDate) = changeCommission(id) {
        require(amountPaise > 0)
        it.copy(amountPaise = amountPaise, owedOn = owedOn.toString())
    }

    /** BR-37: paid in full on [paidOn]; null = not paid after all. */
    suspend fun setCommissionPaid(id: String, paidOn: LocalDate?) = changeCommission(id) { it.copy(paidOn = paidOn?.toString()) }

    suspend fun deleteCommission(id: String) = changeCommission(id) { it.copy(isDeleted = true) }

    private suspend fun changeCommission(id: String, change: (CommissionEntity) -> CommissionEntity) = db.withTransaction {
        db.commissions().allNow().firstOrNull { it.id == id }?.let { db.commissions().upsert(change(it).copy(updatedAt = Dates.nowUtc())) }
    }

    /** D3: removes a course added by mistake: its class days, marked classes and charges go. Payments stay. */
    suspend fun deleteEnrolment(id: String) = db.withTransaction {
        val now = Dates.nowUtc()
        val e = db.enrolments().get(id) ?: return@withTransaction
        db.sessions().removeAll(id, now)
        db.slots().removeAll(id, now)
        saveChanges(id, DateChanges(), now)
        // BR-37: what was already paid to a tutorial stays.
        db.commissions().allNow().filter { it.enrolmentId == id && it.paidOn == null }.forEach { db.commissions().upsert(it.copy(isDeleted = true, updatedAt = now)) }
        db.monthFees().allNow().filter { it.enrolmentId == id }.forEach { db.monthFees().upsert(it.copy(isDeleted = true, updatedAt = now)) }
        db.enrolments().upsert(e.copy(isDeleted = true, updatedAt = now))
    }

    /**
     * D3: removes a student and all their courses. Receipts are never deleted (BR-02): they stay in the
     * payments list under the student's name; the contact details are cleared (data protection).
     */
    suspend fun deleteStudent(id: String) = db.withTransaction {
        val now = Dates.nowUtc()
        val s = db.students().get(id) ?: return@withTransaction
        db.enrolments().allNow().filter { it.studentId == id }.forEach { deleteEnrolment(it.id) }
        db.students().upsert(
            s.copy(mobile = "", parentMobile = "", address = "", notes = "", schoolCollege = "", classYear = "", board = "",
                isDeleted = true, updatedAt = now),
        )
    }

    /**
     * Saves a student. When a student leaves or completes, their running courses end today too,
     * so no more classes are planned and no more fees are charged (FR-03).
     */
    suspend fun saveStudent(s: StudentEntity) = db.withTransaction {
        val now = Dates.nowUtc()
        db.students().upsert(s.copy(updatedAt = now))
        if (s.status != "active") {
            db.enrolments().allNow().filter { it.studentId == s.id && it.status == "active" }.forEach {
                db.enrolments().upsert(it.copy(status = s.status, endOn = Dates.today().toString(), updatedAt = now))
            }
        }
    }

    /**
     * One-time data repairs, safe to run on every start (they change nothing once data is right):
     * overlapping class days left by course edits before v0.2.2, and courses still running for
     * students marked left or completed.
     */
    suspend fun repairData() = db.withTransaction {
        val now = Dates.nowUtc()
        val slots = db.slots().allNow()
        val fixes = ScheduleEngine.repairSlotDates(slots.map {
            ScheduleEngine.SlotDates(it.id, it.enrolmentId, LocalDate.parse(it.validFrom), it.validTo?.let(LocalDate::parse), it.createdAt)
        })
        slots.filter { it.id in fixes }.forEach { db.slots().upsert(it.copy(validFrom = fixes.getValue(it.id).toString(), updatedAt = now)) }
        val gone = db.students().allNow().filter { it.status != "active" }.associateBy { it.id }
        db.enrolments().allNow().filter { it.status == "active" && it.studentId in gone }.forEach {
            val st = gone.getValue(it.studentId)
            val endOn = Dates.localDateOf(st.updatedAt) ?: Dates.today()
            db.enrolments().upsert(it.copy(status = st.status, endOn = maxOf(endOn, LocalDate.parse(it.startOn)).toString(), updatedAt = now))
        }
    }

    suspend fun enrolment(id: String) = db.enrolments().get(id)

    suspend fun setPlace(enrolmentId: String, lat: Double, lng: Double) {
        val e = db.enrolments().get(enrolmentId) ?: return
        val now = Dates.nowUtc()
        db.enrolments().upsert(e.copy(placeLat = lat, placeLng = lng, placeSavedAt = now, updatedAt = now))
    }

    /**
     * Marks a planned or extra class. A teacher's mark replaces an automatic one; an automatic mark never
     * replaces any mark (BR-12). The database is checked inside one transaction, so a double tap or the
     * teacher and auto attendance marking together never make two rows for one class (E1). An automatic mark
     * the teacher has undone is not made again. Returns false when nothing was marked.
     */
    suspend fun mark(dc: DayClass, status: String, by: String = "teacher"): Boolean = db.withTransaction {
        val now = Dates.nowUtc()
        val existing = sessionOf(dc)
        if (by == "auto") {
            val taken = if (existing != null) existing.status != ScheduleEngine.PLANNED || existing.markedBy == "auto"
            else !dc.isExtra && db.sessions().autoUndone(dc.enrolmentId, dc.on.toString(), dc.start.toString()) > 0
            if (taken) return@withTransaction false
        }
        if (existing != null) {
            // BR-39: only a held class has from and to times.
            val held = status == "held"
            db.sessions().upsert(existing.copy(status = status, markedBy = by, updatedAt = now,
                arrivedAt = existing.arrivedAt.takeIf { held }, leftAt = existing.leftAt.takeIf { held }))
        } else {
            db.sessions().insert(
                ClassSessionEntity(Ids.new(), dc.enrolmentId, dc.on.toString(), dc.start.toString(), dc.end.toString(),
                    status, dc.isExtra, by, createdAt = now, updatedAt = now),
            )
        }
        true
    }

    private suspend fun sessionOf(dc: DayClass): ClassSessionEntity? =
        dc.sessionId?.let { id -> db.sessions().onDate(dc.on.toString()).firstOrNull { it.id == id } }
            ?: if (!dc.isExtra) db.sessions().planned(dc.enrolmentId, dc.on.toString(), dc.start.toString()) else null

    /** BR-39: the times the teacher reached and left. Kept on held classes only; who marked it stays as it is. */
    suspend fun setClassTimes(dc: DayClass, arrived: LocalTime?, left: LocalTime?) = db.withTransaction {
        val s = sessionOf(dc)?.takeIf { it.status == "held" } ?: return@withTransaction
        if (s.arrivedAt == arrived?.toString() && s.leftAt == left?.toString()) return@withTransaction
        db.sessions().upsert(s.copy(arrivedAt = arrived?.toString(), leftAt = left?.toString(), updatedAt = Dates.nowUtc()))
    }

    /** Undo a mark. An extra or moved class goes back to planned (it is still on). A class moved away: [undoMove]. */
    suspend fun unmark(sessionId: String) = db.withTransaction {
        val s = db.sessions().byId(sessionId) ?: return@withTransaction
        if (s.status == ScheduleEngine.MOVED) undoMove(sessionId)
        // markedBy stays, so an automatic mark that was undone is not made again (BR-12).
        else if (s.isExtra) db.sessions().upsert(s.copy(status = ScheduleEngine.PLANNED, arrivedAt = null, leftAt = null, updatedAt = Dates.nowUtc()))
        else db.sessions().remove(sessionId, Dates.nowUtc())
    }

    /**
     * BR-21: puts a moved class back at its own day and time.
     * Nothing changes once the class was marked at its new time: that mark is undone first, so the
     * class is never there twice.
     */
    suspend fun undoMove(sessionId: String) = db.withTransaction {
        val now = Dates.nowUtc()
        val chain = ScheduleEngine.moveChain(sessionId, db.sessions().allNow().map { it.toMarked() }).mapNotNull { db.sessions().byId(it) }
        val first = chain.firstOrNull() ?: return@withTransaction
        if (chain.size > 1 && chain.last().status != ScheduleEngine.PLANNED) return@withTransaction
        chain.drop(1).forEach { db.sessions().remove(it.id, now) }
        // An extra class has no class day to fall back on, so it is kept and waits to be marked again.
        if (first.isExtra) db.sessions().upsert(first.copy(status = ScheduleEngine.PLANNED, note = "", markedBy = "teacher", updatedAt = now))
        else db.sessions().remove(first.id, now)
    }

    /** D15: an extra class, shown on its day to be marked like any other. */
    suspend fun addExtraClass(enrolmentId: String, on: LocalDate, start: LocalTime, end: LocalTime) {
        val now = Dates.nowUtc()
        db.sessions().insert(
            ClassSessionEntity(Ids.new(), enrolmentId, on.toString(), start.toString(), end.toString(), ScheduleEngine.PLANNED,
                isExtra = true, createdAt = now, updatedAt = now),
        )
    }

    /**
     * D16: moves one class to another day or time. The original is kept as "rescheduled" (not charged),
     * and an extra class is planned at the new time, linked to it so Undo can take both back. A class
     * moved back to its own day and time is the same as undoing the move.
     */
    suspend fun reschedule(dc: DayClass, on: LocalDate, start: LocalTime) = db.withTransaction {
        val now = Dates.nowUtc()
        val end = start.plusMinutes(java.time.Duration.between(dc.start, dc.end).toMinutes())
        val existing = dc.sessionId?.let { db.sessions().byId(it) }
            ?: if (!dc.isExtra) db.sessions().planned(dc.enrolmentId, dc.on.toString(), dc.start.toString()) else null
        if (existing != null) {
            val chain = ScheduleEngine.moveChain(existing.id, db.sessions().allNow().map { it.toMarked() })
            val first = if (chain.size > 1) db.sessions().byId(chain.first()) else null
            if (first != null && first.onDate == on.toString() && LocalTime.parse(first.startTime) == start) {
                undoMove(existing.id)
                return@withTransaction
            }
        }
        val note = ScheduleEngine.movedToNote(on, start)
        val originalId = if (existing != null) {
            db.sessions().upsert(existing.copy(status = ScheduleEngine.MOVED,
                // A class moved again keeps its link to where it came from.
                note = if (ScheduleEngine.hasMovedFromNote(existing.note)) existing.note else note, markedBy = "teacher", updatedAt = now)); existing.id
        } else {
            Ids.new().also {
                db.sessions().insert(ClassSessionEntity(it, dc.enrolmentId, dc.on.toString(), dc.start.toString(), dc.end.toString(),
                    ScheduleEngine.MOVED, dc.isExtra, "teacher", note, createdAt = now, updatedAt = now))
            }
        }
        db.sessions().insert(
            ClassSessionEntity(Ids.new(), dc.enrolmentId, on.toString(), start.toString(), end.toString(), ScheduleEngine.PLANNED,
                isExtra = true, note = ScheduleEngine.movedFromNote(originalId), createdAt = now, updatedAt = now),
        )
    }

    /** BR-01: the number is internal and never shown. Gapless per financial year, taken in the same transaction as the payment. */
    suspend fun recordPayment(
        studentId: String, amountPaise: Long, mode: String, paidOn: LocalDate, note: String,
        forEnrolmentId: String? = null, forPeriod: LocalDate? = null,
    ): String =
        db.withTransaction {
            require(amountPaise > 0)
            val fy = Dates.financialYear(paidOn)
            val seq = db.payments().maxSeq(fy) + 1
            val receipt = "$fy/" + seq.toString().padStart(4, '0')
            val now = Dates.nowUtc()
            db.payments().insert(
                PaymentEntity(Ids.new(), receipt, fy, seq, studentId, forEnrolmentId, paidOn.toString(), amountPaise, mode, note,
                    createdAt = now, updatedAt = now, forPeriod = forPeriod?.toString()),
            )
            receipt
        }

    /**
     * FR-35: corrects a receipt (amount, date, mode), no reason asked (BR-22). The old values are
     * not kept. The internal number (BR-01) stays as it was, even if the date moves to another financial year.
     */
    suspend fun editPayment(id: String, amountPaise: Long, mode: String, paidOn: LocalDate) =
        db.withTransaction {
            val p = db.payments().byId(id) ?: return@withTransaction
            require(amountPaise > 0)
            db.payments().upsert(p.copy(amountPaise = amountPaise, mode = mode, paidOn = paidOn.toString(),
                note = withoutEditLog(p.note), updatedAt = Dates.nowUtc()))
        }

    /** BR-20: change which fee a payment is for (null = oldest unpaid first). */
    suspend fun setPaymentFor(id: String, enrolmentId: String?, period: LocalDate?) =
        db.payments().setFor(id, enrolmentId, period?.toString(), Dates.nowUtc())

    /** BR-36: takes the chosen month off every payment of a student, so they pay the oldest fee first. */
    suspend fun payOldestFirst(studentId: String) = db.withTransaction {
        val now = Dates.nowUtc()
        db.payments().allNow().filter { it.studentId == studentId && it.forPeriod != null }.forEach { db.payments().setFor(it.id, null, null, now) }
    }

    /** BR-02: receipts are never deleted, only cancelled. No reason is asked. */
    suspend fun cancelPayment(id: String) =
        db.payments().cancel(id, Dates.today().toString(), Dates.nowUtc())
}

private val editLogLine = Regex("""Edited \d{2}-\d{2}-\d{4}(:| \(was ).*""")

/** BR-22: versions 0.2.9 to 0.3.4 wrote the edit date and old values into the note. Those lines are not shown any more. */
internal fun withoutEditLog(note: String): String = note.lines().filterNot { editLogLine.matches(it) }.joinToString("\n").trim()
