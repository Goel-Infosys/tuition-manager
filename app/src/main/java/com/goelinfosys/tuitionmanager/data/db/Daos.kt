package com.goelinfosys.tuitionmanager.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

data class StudentName(val id: String, val name: String)

@Dao
interface StudentDao {
    @Query("SELECT * FROM student WHERE isDeleted = 0 ORDER BY status = 'active' DESC, name COLLATE NOCASE")
    fun all(): Flow<List<StudentEntity>>

    @Query("SELECT * FROM student WHERE isDeleted = 0")
    suspend fun allNow(): List<StudentEntity>

    @Query("SELECT * FROM student WHERE id = :id")
    fun byId(id: String): Flow<StudentEntity?>

    @Query("SELECT * FROM student WHERE id = :id")
    suspend fun get(id: String): StudentEntity?

    @Upsert
    suspend fun upsert(s: StudentEntity)

    /** Names of every student, deleted ones too, so their receipts still show who paid (BR-02). */
    @Query("SELECT id, name FROM student")
    fun names(): Flow<List<StudentName>>
}

@Dao
interface CourseDao {
    @Query("SELECT * FROM course WHERE isDeleted = 0 ORDER BY name COLLATE NOCASE")
    fun all(): Flow<List<CourseEntity>>

    @Query("SELECT * FROM course WHERE isDeleted = 0")
    suspend fun allNow(): List<CourseEntity>

    @Query("SELECT * FROM course WHERE isDeleted = 0 AND name = :name COLLATE NOCASE LIMIT 1")
    suspend fun byName(name: String): CourseEntity?

    @Upsert
    suspend fun upsert(c: CourseEntity)
}

@Dao
interface EnrolmentDao {
    @Query("SELECT * FROM enrolment WHERE isDeleted = 0")
    fun all(): Flow<List<EnrolmentEntity>>

    @Query("SELECT * FROM enrolment WHERE isDeleted = 0")
    suspend fun allNow(): List<EnrolmentEntity>

    @Query("SELECT * FROM enrolment WHERE id = :id")
    suspend fun get(id: String): EnrolmentEntity?

    @Upsert
    suspend fun upsert(e: EnrolmentEntity)
}

@Dao
interface FeeShiftDao {
    @Query("SELECT * FROM fee_shift WHERE isDeleted = 0 ORDER BY onDate")
    fun all(): Flow<List<FeeShiftEntity>>

    @Query("SELECT * FROM fee_shift WHERE isDeleted = 0 ORDER BY onDate")
    suspend fun allNow(): List<FeeShiftEntity>

    @Upsert
    suspend fun upsert(s: FeeShiftEntity)
}

@Dao
interface MonthFeeDao {
    @Query("SELECT * FROM month_fee WHERE isDeleted = 0 ORDER BY periodOn")
    fun all(): Flow<List<MonthFeeEntity>>

    @Query("SELECT * FROM month_fee WHERE isDeleted = 0 ORDER BY periodOn")
    suspend fun allNow(): List<MonthFeeEntity>

    @Upsert
    suspend fun upsert(m: MonthFeeEntity)
}

@Dao
interface CommissionDao {
    @Query("SELECT * FROM commission WHERE isDeleted = 0 ORDER BY owedOn, createdAt")
    fun all(): Flow<List<CommissionEntity>>

    @Query("SELECT * FROM commission WHERE isDeleted = 0 ORDER BY owedOn, createdAt")
    suspend fun allNow(): List<CommissionEntity>

    @Upsert
    suspend fun upsert(c: CommissionEntity)
}

@Dao
interface CourseBreakDao {
    @Query("SELECT * FROM course_break WHERE isDeleted = 0 ORDER BY fromDate")
    fun all(): Flow<List<CourseBreakEntity>>

    @Query("SELECT * FROM course_break WHERE isDeleted = 0 ORDER BY fromDate")
    suspend fun allNow(): List<CourseBreakEntity>

    @Upsert
    suspend fun upsert(b: CourseBreakEntity)
}

@Dao
interface SlotDao {
    @Query("SELECT * FROM schedule_slot WHERE isDeleted = 0")
    fun all(): Flow<List<ScheduleSlotEntity>>

    @Query("SELECT * FROM schedule_slot WHERE isDeleted = 0")
    suspend fun allNow(): List<ScheduleSlotEntity>

    @Upsert
    suspend fun upsert(s: ScheduleSlotEntity)

    @Query("SELECT * FROM schedule_slot WHERE enrolmentId = :enrolmentId AND validTo IS NULL AND isDeleted = 0")
    suspend fun openFor(enrolmentId: String): List<ScheduleSlotEntity>

    @Query("UPDATE schedule_slot SET isDeleted = 1, updatedAt = :now WHERE enrolmentId = :enrolmentId")
    suspend fun removeAll(enrolmentId: String, now: String)

    @Query("UPDATE schedule_slot SET validTo = :to, updatedAt = :now WHERE enrolmentId = :enrolmentId AND validTo IS NULL AND isDeleted = 0")
    suspend fun closeAll(enrolmentId: String, to: String, now: String)
}

@Dao
interface SessionDao {
    @Query("SELECT * FROM class_session WHERE isDeleted = 0")
    fun all(): Flow<List<ClassSessionEntity>>

    @Query("SELECT * FROM class_session WHERE isDeleted = 0")
    suspend fun allNow(): List<ClassSessionEntity>

    @Query("SELECT * FROM class_session WHERE isDeleted = 0 AND onDate = :date")
    suspend fun onDate(date: String): List<ClassSessionEntity>

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(s: ClassSessionEntity)

    @Upsert
    suspend fun upsert(s: ClassSessionEntity)

    @Query("SELECT * FROM class_session WHERE id = :id AND isDeleted = 0")
    suspend fun byId(id: String): ClassSessionEntity?

    @Query("UPDATE class_session SET isDeleted = 1, updatedAt = :now WHERE id = :id")
    suspend fun remove(id: String, now: String)

    /** The planned (not extra) class of a course at a date and time, if marked. */
    @Query("SELECT * FROM class_session WHERE isDeleted = 0 AND enrolmentId = :enrolmentId AND onDate = :date AND startTime = :start AND isExtra = 0 LIMIT 1")
    suspend fun planned(enrolmentId: String, date: String, start: String): ClassSessionEntity?

    /** BR-12: the teacher undid an automatic mark of this class, so it is not marked automatically again. */
    @Query("SELECT COUNT(*) FROM class_session WHERE isDeleted = 1 AND markedBy = 'auto' AND enrolmentId = :enrolmentId AND onDate = :date AND startTime = :start AND isExtra = 0")
    suspend fun autoUndone(enrolmentId: String, date: String, start: String): Int

    /** BR-18: classes from [from] on belong to the course that replaced the old fee. */
    @Query("UPDATE class_session SET enrolmentId = :to, updatedAt = :now WHERE enrolmentId = :from AND onDate >= :fromDate")
    suspend fun move(from: String, to: String, fromDate: String, now: String)

    @Query("UPDATE class_session SET isDeleted = 1, updatedAt = :now WHERE enrolmentId = :enrolmentId")
    suspend fun removeAll(enrolmentId: String, now: String)
}

@Dao
interface PaymentDao {
    @Query("SELECT * FROM payment WHERE isDeleted = 0 ORDER BY paidOn DESC, seq DESC")
    fun all(): Flow<List<PaymentEntity>>

    @Query("SELECT * FROM payment WHERE isDeleted = 0")
    suspend fun allNow(): List<PaymentEntity>

    @Query("SELECT COALESCE(MAX(seq), 0) FROM payment WHERE fy = :fy")
    suspend fun maxSeq(fy: String): Int

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(p: PaymentEntity)

    @Query("SELECT * FROM payment WHERE id = :id")
    suspend fun byId(id: String): PaymentEntity?

    @Upsert
    suspend fun upsert(p: PaymentEntity)

    /** BR-20: which fee the payment is for. Only the link changes; amount, date and number never do. */
    @Query("UPDATE payment SET enrolmentId = :enrolmentId, forPeriod = :period, updatedAt = :now WHERE id = :id")
    suspend fun setFor(id: String, enrolmentId: String?, period: String?, now: String)

    @Query("UPDATE payment SET cancelledOn = :on, updatedAt = :now WHERE id = :id AND cancelledOn IS NULL")
    suspend fun cancel(id: String, on: String, now: String)
}

@Dao
interface TutorialDao {
    @Query("SELECT * FROM tutorial WHERE isDeleted = 0 ORDER BY name COLLATE NOCASE")
    fun all(): Flow<List<TutorialEntity>>

    @Query("SELECT * FROM tutorial WHERE isDeleted = 0")
    suspend fun allNow(): List<TutorialEntity>

    @Query("SELECT * FROM tutorial WHERE isDeleted = 0 AND name = :name COLLATE NOCASE LIMIT 1")
    suspend fun byName(name: String): TutorialEntity?

    @Upsert
    suspend fun upsert(t: TutorialEntity)
}
