package com.goelinfosys.tuitionmanager.data.db

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

// Every table: UUID text id, created_at / updated_at (UTC ISO 8601), is_deleted (database-design.md).
// Dates are YYYY-MM-DD, times HH:MM local, money in paise.

@Entity(tableName = "student", indices = [Index("status", "name")])
data class StudentEntity(
    @PrimaryKey val id: String,
    val name: String,
    val mobile: String = "",
    val parentMobile: String = "",
    val schoolCollege: String = "",
    val classYear: String = "",
    val board: String = "",
    val address: String = "",
    val notes: String = "",
    val joinedOn: String,
    val status: String = "active", // active / completed / left
    val createdAt: String,
    val updatedAt: String,
    val isDeleted: Boolean = false,
    /** FR-01, FR-60: date of birth (YYYY-MM-DD), optional. Home shows birthdays today. */
    @ColumnInfo(defaultValue = "NULL") val birthday: String? = null,
    /** FR-01: photo file name inside the app's photos folder, optional. Kept in backups. */
    @ColumnInfo(defaultValue = "NULL") val photo: String? = null,
)

@Entity(tableName = "course", indices = [Index("name")])
data class CourseEntity(
    @PrimaryKey val id: String,
    val name: String,
    val level: String = "",
    val defaultFeeType: String = "MONTHLY",
    val defaultAmountPaise: Long = 0,
    val isActive: Boolean = true,
    val createdAt: String,
    val updatedAt: String,
    val isDeleted: Boolean = false,
)

@Entity(
    tableName = "enrolment",
    foreignKeys = [
        ForeignKey(StudentEntity::class, ["id"], ["studentId"], onDelete = ForeignKey.RESTRICT),
        ForeignKey(CourseEntity::class, ["id"], ["courseId"], onDelete = ForeignKey.RESTRICT),
    ],
    indices = [Index("studentId"), Index("courseId")],
)
data class EnrolmentEntity(
    @PrimaryKey val id: String,
    val studentId: String,
    val courseId: String,
    val feeType: String, // MONTHLY / FULL_COURSE / PER_CLASS / NOT_FIXED (BR-31, amount 0)
    val billing: String = "PREPAID", // PREPAID / POSTPAID (BR-08)
    val amountPaise: Long,
    val instalments: Int = 1,
    val dueDay: Int? = null,
    val chargeAbsent: Boolean = false,
    val mode: String = "home", // home / teacher_place / online
    val startOn: String,
    val endOn: String? = null,
    val status: String = "active",
    val placeLat: Double? = null,
    val placeLng: Double? = null,
    val autoAttendance: Boolean = true,
    @ColumnInfo(defaultValue = "NULL") val placeSavedAt: String? = null,
    @ColumnInfo(defaultValue = "NULL") val feesFrom: String? = null,
    val createdAt: String,
    val updatedAt: String,
    val isDeleted: Boolean = false,
    /** FR-76: the tutorial this course came through; null = direct. No foreign key, so the table need not be rebuilt. */
    @ColumnInfo(defaultValue = "NULL") val tutorialId: String? = null,
    /** Not used since 0.3.9, like the next two: kept so the update does not rebuild the table. */
    @ColumnInfo(defaultValue = "NULL") val commissionShare: Int? = null,
    @ColumnInfo(defaultValue = "NULL") val commissionOncePaise: Long? = null,
    @ColumnInfo(defaultValue = "NULL") val commissionKey: String? = null,
    /** BR-32: the teacher's fee for the first month of a monthly tutorial course; null = same as every month. */
    @ColumnInfo(defaultValue = "NULL") val firstMonthPaise: Long? = null,
    /** BR-37: who gets the fee from the parent: "me" or "tutorial". Null on courses saved before 0.3.14 = tutorial, if there is one. */
    @ColumnInfo(defaultValue = "NULL") val collectedBy: String? = null,
)

/** FR-76: a tutorial (tuition agency or centre) that sends students. Only its name is kept. */
@Entity(tableName = "tutorial", indices = [Index("name")])
data class TutorialEntity(
    @PrimaryKey val id: String,
    val name: String,
    val createdAt: String,
    val updatedAt: String,
    val isDeleted: Boolean = false,
)

/** FR-84: a commission the teacher owes, or has paid, a tutorial for one student. [paidOn] is null until it is paid. */
@Entity(
    tableName = "commission",
    foreignKeys = [
        ForeignKey(StudentEntity::class, ["id"], ["studentId"], onDelete = ForeignKey.RESTRICT),
        ForeignKey(EnrolmentEntity::class, ["id"], ["enrolmentId"], onDelete = ForeignKey.RESTRICT),
        ForeignKey(TutorialEntity::class, ["id"], ["tutorialId"], onDelete = ForeignKey.RESTRICT),
    ],
    indices = [Index("studentId"), Index("enrolmentId"), Index("tutorialId")],
)
data class CommissionEntity(
    @PrimaryKey val id: String,
    val studentId: String,
    val enrolmentId: String,
    val tutorialId: String,
    val amountPaise: Long,
    /** The day it is owed from. */
    val owedOn: String,
    val paidOn: String? = null,
    val createdAt: String,
    val updatedAt: String,
    val isDeleted: Boolean = false,
)

/** Not used since 0.3.9 and never written. Kept so nothing saved by 0.3.4 to 0.3.8 is lost. */
@Entity(
    tableName = "commission_payment",
    foreignKeys = [ForeignKey(TutorialEntity::class, ["id"], ["tutorialId"], onDelete = ForeignKey.RESTRICT)],
    indices = [Index("tutorialId", "onDate")],
)
data class CommissionPaymentEntity(
    @PrimaryKey val id: String,
    val tutorialId: String,
    val kind: String = "paid", // paid / kept
    val onDate: String,
    val amountPaise: Long,
    val mode: String = "cash", // cash / upi / bank
    val note: String = "",
    val createdAt: String,
    val updatedAt: String,
    val isDeleted: Boolean = false,
)

/** BR-24: the parent pays on another day from [onDate]. [partPaise] is the fee for the days left over; null = by days. */
@Entity(
    tableName = "fee_shift",
    foreignKeys = [ForeignKey(EnrolmentEntity::class, ["id"], ["enrolmentId"], onDelete = ForeignKey.RESTRICT)],
    indices = [Index("enrolmentId")],
)
data class FeeShiftEntity(
    @PrimaryKey val id: String,
    val enrolmentId: String,
    val onDate: String,
    val partPaise: Long? = null,
    val createdAt: String,
    val updatedAt: String,
    val isDeleted: Boolean = false,
)

/** BR-33: the fee of one month of a monthly course, when it is not the usual one. [periodOn] is the first day of that month's fee. */
@Entity(
    tableName = "month_fee",
    foreignKeys = [ForeignKey(EnrolmentEntity::class, ["id"], ["enrolmentId"], onDelete = ForeignKey.RESTRICT)],
    indices = [Index("enrolmentId")],
)
data class MonthFeeEntity(
    @PrimaryKey val id: String,
    val enrolmentId: String,
    val periodOn: String,
    val amountPaise: Long,
    val createdAt: String,
    val updatedAt: String,
    val isDeleted: Boolean = false,
)

/** BR-25: no classes and no monthly fee from [fromDate] until the day before [backOn] (null = not known yet). */
@Entity(
    tableName = "course_break",
    foreignKeys = [ForeignKey(EnrolmentEntity::class, ["id"], ["enrolmentId"], onDelete = ForeignKey.RESTRICT)],
    indices = [Index("enrolmentId")],
)
data class CourseBreakEntity(
    @PrimaryKey val id: String,
    val enrolmentId: String,
    val fromDate: String,
    val backOn: String? = null,
    val partPaise: Long? = null,
    val createdAt: String,
    val updatedAt: String,
    val isDeleted: Boolean = false,
)

@Entity(
    tableName = "schedule_slot",
    foreignKeys = [ForeignKey(EnrolmentEntity::class, ["id"], ["enrolmentId"], onDelete = ForeignKey.RESTRICT)],
    indices = [Index("enrolmentId"), Index("weekday")],
)
data class ScheduleSlotEntity(
    @PrimaryKey val id: String,
    val enrolmentId: String,
    val weekday: Int,
    val startTime: String,
    val endTime: String,
    val validFrom: String,
    val validTo: String? = null,
    val createdAt: String,
    val updatedAt: String,
    val isDeleted: Boolean = false,
)

@Entity(
    tableName = "class_session",
    foreignKeys = [ForeignKey(EnrolmentEntity::class, ["id"], ["enrolmentId"], onDelete = ForeignKey.RESTRICT)],
    indices = [Index("enrolmentId", "onDate"), Index("onDate")],
)
data class ClassSessionEntity(
    @PrimaryKey val id: String,
    val enrolmentId: String,
    val onDate: String,
    val startTime: String,
    val endTime: String,
    val status: String, // held / absent / cancelled
    val isExtra: Boolean = false,
    val markedBy: String = "teacher", // teacher / auto (BR-12)
    val note: String = "",
    val createdAt: String,
    val updatedAt: String,
    val isDeleted: Boolean = false,
    /** BR-39: when the teacher reached the student's place (HH:MM). Null = not recorded. */
    @ColumnInfo(defaultValue = "NULL") val arrivedAt: String? = null,
    /** BR-39: when the teacher left the student's place (HH:MM). Null = still there, or not recorded. */
    @ColumnInfo(defaultValue = "NULL") val leftAt: String? = null,
)

@Entity(
    tableName = "payment",
    foreignKeys = [ForeignKey(StudentEntity::class, ["id"], ["studentId"], onDelete = ForeignKey.RESTRICT)],
    indices = [Index("studentId", "paidOn"), Index(value = ["receiptNo"], unique = true), Index("fy", "seq")],
)
data class PaymentEntity(
    @PrimaryKey val id: String,
    val receiptNo: String,
    val fy: String,
    val seq: Int,
    val studentId: String,
    val enrolmentId: String? = null,
    val paidOn: String,
    val amountPaise: Long,
    val mode: String = "cash", // cash / upi / bank
    val note: String = "",
    val cancelledOn: String? = null,
    val cancelReason: String? = null,
    val createdAt: String,
    val updatedAt: String,
    val isDeleted: Boolean = false,
    /** BR-20: start of the fee period this payment is for (with enrolmentId). Null = oldest unpaid first. */
    @ColumnInfo(defaultValue = "NULL") val forPeriod: String? = null,
)
