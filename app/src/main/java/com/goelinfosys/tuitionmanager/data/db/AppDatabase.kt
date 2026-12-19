package com.goelinfosys.tuitionmanager.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [
        StudentEntity::class, CourseEntity::class, EnrolmentEntity::class,
        ScheduleSlotEntity::class, ClassSessionEntity::class, PaymentEntity::class,
    ],
    version = 1,
    exportSchema = true,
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

        fun build(context: Context): AppDatabase =
            Room.databaseBuilder(context, AppDatabase::class.java, FILE_NAME)
                // Every schema change needs a Migration here. No destructive fallback.
                .build()
    }
}
