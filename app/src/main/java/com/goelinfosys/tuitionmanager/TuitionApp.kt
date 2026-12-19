package com.goelinfosys.tuitionmanager

import android.app.Application
import com.goelinfosys.tuitionmanager.data.db.AppDatabase
import com.goelinfosys.tuitionmanager.data.repo.TuitionRepository
import com.goelinfosys.tuitionmanager.data.settings.SettingsRepository
import com.goelinfosys.tuitionmanager.work.Notifier
import com.goelinfosys.tuitionmanager.work.Scheduler

open class TuitionApp : Application() {
    lateinit var db: AppDatabase
        private set
    lateinit var repo: TuitionRepository
        private set
    lateinit var settings: SettingsRepository
        private set

    override fun onCreate() {
        super.onCreate()
        db = AppDatabase.build(this)
        repo = TuitionRepository(db)
        settings = SettingsRepository(this)
        Notifier.createChannels(this)
        scheduleWork()
    }

    protected open fun scheduleWork() = Scheduler.ensure(this)

    /** After a restore the database file is replaced; open it again. */
    fun reopenDatabase() {
        db.close()
        db = AppDatabase.build(this)
        repo = TuitionRepository(db)
    }
}
