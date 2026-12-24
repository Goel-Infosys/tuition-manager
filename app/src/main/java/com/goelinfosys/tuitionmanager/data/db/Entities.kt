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
    val feeType: String, // MONTHLY / FULL_COURSE / PER_CLASS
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
    /** BR-26: the tutorial's share of each fee, in hundredths of a percent (2000 = 20%). */
    @ColumnInfo(defaultValue = "NULL") val commissionShare: Int? = null,
    /** BR-27: a one-time commission instead of a share. */
    @ColumnInfo(defaultValue = "NULL") val commissionOncePaise: Long? = null,
    /** BR-27: copied when a fee change or restart makes a new enrolment, so a one-time commission counts once. */
    @ColumnInfo(defaultValue = "NULL") val commissionKey: String? = null,
)

/** FR-76: a tutorial (tuition agency or centre) that sends students and takes a commission. */
@Entity(tableName = "tutorial", indices = [Index("name")])
data class TutorialEntity(
    @PrimaryKey val id: String,
    val name: String,
    val createdAt: String,
    val updatedAt: String,
    val isDeleted: Boolean = false,
)

/**
 * FR-77: commission the teacher paid to a tutorial ([kind] "paid"). Kind "kept" is commission that had come up
 * for a student who was later deleted: it is still owed, but can no longer be worked out from their fees.
 */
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
