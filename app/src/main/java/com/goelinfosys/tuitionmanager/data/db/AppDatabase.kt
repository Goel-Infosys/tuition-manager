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
    ],
    version = AppDatabase.VERSION,
    exportSchema = true,
    // 1 -> 2: enrolment.placeSavedAt, enrolment.feesFrom (BR-13).
    // 2 -> 3: payment.forPeriod (BR-20, which fee a payment is for).
    // 3 -> 4: student.birthday, student.photo (FR-01).
    autoMigrations = [AutoMigration(from = 1, to = 2), AutoMigration(from = 2, to = 3), AutoMigration(from = 3, to = 4)],
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun students(): StudentDao
    abstract fun courses(): CourseDao
    abstract fun enrolments(): EnrolmentDao
    abstract fun slots(): SlotDao
    abstract fun sessions(): SessionDao
    abstract fun payments(): PaymentDao

    companion object {
        const val FILE_NAME = "tuition.db"
        const val VERSION = 4

        fun build(context: Context): AppDatabase =
            Room.databaseBuilder(context, AppDatabase::class.java, FILE_NAME)
                // Every schema change needs a Migration here. No destructive fallback.
                .build()
    }
}
