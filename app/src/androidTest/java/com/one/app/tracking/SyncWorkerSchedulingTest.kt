package com.one.app.tracking

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.work.NetworkType
import androidx.work.WorkManager
import androidx.work.testing.WorkManagerTestInitHelper
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class SyncWorkerSchedulingTest {

    private lateinit var context: Context

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        WorkManagerTestInitHelper.initializeTestWorkManager(context)
    }

    @Test
    fun scheduleSyncEnqueuesUniqueWorkRequiringNetworkConnection() {
        val scheduler = WorkManagerActivityScheduler(context)
        scheduler.scheduleSync(forceRetryFailed = false)

        val workInfos = WorkManager.getInstance(context)
            .getWorkInfosForUniqueWork(WorkManagerActivityScheduler.SYNC_UNIQUE_WORK_NAME)
            .get()

        assertEquals(1, workInfos.size)
        val info = workInfos.first()
        assertEquals(NetworkType.CONNECTED, info.constraints.requiredNetworkType)
        assertTrue(info.state.name in setOf("ENQUEUED", "RUNNING", "SUCCEEDED"))
    }
}
