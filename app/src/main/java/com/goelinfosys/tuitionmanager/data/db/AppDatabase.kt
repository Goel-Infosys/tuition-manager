package com.goelinfosys.tuitionmanager.data.db

import android.content.Context
import androidx.room.AutoMigration
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [
        StudentEntity::class, CourseEntity::class, EnrolmentEntity::class,
        ScheduleSlotEntity::class, ClassSessionEntity::class, PaymentEntity::class,
        FeeShiftEntity::class, CourseBreakEntity::class, TutorialEntity::class, CommissionPaymentEntity::class,
        MonthFeeEntity::class, CommissionEntity::class,
    ],
    version = AppDatabase.VERSION,
    exportSchema = true,
    // 1 -> 2: enrolment.placeSavedAt, enrolment.feesFrom (BR-13).
    // 2 -> 3: payment.forPeriod (BR-20, which fee a payment is for).
    // 3 -> 4: student.birthday, student.photo (FR-01).
    // 4 -> 5: tables fee_shift (BR-24, payment date shifted) and course_break (BR-25).
    // 5 -> 6: tables tutorial and commission_payment, enrolment.tutorialId (FR-76). The commission parts are no longer used.
    // 6 -> 7: enrolment.firstMonthPaise (BR-32) and table month_fee (BR-33).
    // 7 -> 8: table commission (FR-84).
    // 8 -> 9: class_session.arrivedAt, class_session.leftAt (BR-39).
    autoMigrations = [
        AutoMigration(from = 1, to = 2), AutoMigration(from = 2, to = 3), AutoMigration(from = 3, to = 4),
        AutoMigration(from = 4, to = 5), AutoMigration(from = 5, to = 6), AutoMigration(from = 6, to = 7), AutoMigration(from = 7, to = 8),
        AutoMigration(from = 8, to = 9),
    ],
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun students(): StudentDao
    abstract fun courses(): CourseDao
    abstract fun enrolments(): EnrolmentDao
    abstract fun feeShifts(): FeeShiftDao
    abstract fun commissions(): CommissionDao
    abstract fun monthFees(): MonthFeeDao
    abstract fun courseBreaks(): CourseBreakDao
    abstract fun slots(): SlotDao
    abstract fun sessions(): SessionDao
    abstract fun payments(): PaymentDao
    abstract fun tutorials(): TutorialDao

    companion object {
        const val FILE_NAME = "tuition.db"
        const val VERSION = 9

        fun build(context: Context): AppDatabase =
            Room.databaseBuilder(context, AppDatabase::class.java, FILE_NAME)
                // Every schema change needs a Migration here. No destructive fallback.
                .build()
    }
}
