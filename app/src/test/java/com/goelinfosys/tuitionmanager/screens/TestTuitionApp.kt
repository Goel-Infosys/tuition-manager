package com.goelinfosys.tuitionmanager.screens

import android.util.Log
import androidx.work.Configuration
import androidx.work.testing.SynchronousExecutor
import androidx.work.testing.WorkManagerTestInitHelper
import com.goelinfosys.tuitionmanager.TuitionApp

/** Robolectric does not run WorkManager's start-up provider, so tests set up a test WorkManager first. */
class TestTuitionApp : TuitionApp() {
    override fun onCreate() {
        WorkManagerTestInitHelper.initializeTestWorkManager(
            this,
            Configuration.Builder().setMinimumLoggingLevel(Log.WARN).setExecutor(SynchronousExecutor()).build(),
        )
        super.onCreate()
    }

    // Workers are tested on their own; screenshots need none running.
    override fun scheduleWork() = Unit
}
