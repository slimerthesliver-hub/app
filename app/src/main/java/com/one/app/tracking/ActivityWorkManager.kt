package com.one.app.tracking

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.Data
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.one.app.OneApplication

/**
 * Agenda tarefas assíncronas de consolidação pós-encerramento e recuperação de sessões.
 */
interface ActivityWorkScheduler {
    fun scheduleSessionConsolidation(sessionId: Long)
    fun scheduleInterruptedRecovery()
}

class WorkManagerActivityScheduler(
    context: Context,
) : ActivityWorkScheduler {

    private val workManager = WorkManager.getInstance(context.applicationContext)

    override fun scheduleSessionConsolidation(sessionId: Long) {
        val request = OneTimeWorkRequestBuilder<ActivityFinalizationWorker>()
            .setInputData(
                Data.Builder()
                    .putLong(ActivityFinalizationWorker.KEY_SESSION_ID, sessionId)
                    .build(),
            )
            .build()

        workManager.enqueueUniqueWork(
            "consolidate_activity_$sessionId",
            ExistingWorkPolicy.REPLACE,
            request,
        )
    }

    override fun scheduleInterruptedRecovery() {
        val request = OneTimeWorkRequestBuilder<RecoverInterruptedActivityWorker>().build()
        workManager.enqueueUniqueWork(
            "recover_interrupted_activity",
            ExistingWorkPolicy.KEEP,
            request,
        )
    }
}

class ActivityFinalizationWorker(
    appContext: Context,
    workerParams: WorkerParameters,
) : CoroutineWorker(appContext, workerParams) {

    override suspend fun doWork(): Result {
        val sessionId = inputData.getLong(KEY_SESSION_ID, INVALID_SESSION_ID)
        if (sessionId == INVALID_SESSION_ID) return Result.failure()

        val app = applicationContext as? OneApplication ?: return Result.failure()
        val consolidator = ActivitySessionConsolidator(app.appContainer.activityRepository)
        return runCatching {
            consolidator.consolidateCompletedSession(sessionId)
        }.fold(
            onSuccess = { Result.success() },
            onFailure = { Result.retry() },
        )
    }

    companion object {
        const val KEY_SESSION_ID = "session_id"
        private const val INVALID_SESSION_ID = -1L
    }
}

class RecoverInterruptedActivityWorker(
    appContext: Context,
    workerParams: WorkerParameters,
) : CoroutineWorker(appContext, workerParams) {

    override suspend fun doWork(): Result {
        val app = applicationContext as? OneApplication ?: return Result.failure()
        val container = app.appContainer
        val consolidator = ActivitySessionConsolidator(container.activityRepository)
        val isServiceRunning = container.activityTrackingCoordinator.runtimeState.value.isServiceRunning
        return runCatching {
            consolidator.recoverDanglingRecordingSession(isTrackingServiceRunning = isServiceRunning)
        }.fold(
            onSuccess = { Result.success() },
            onFailure = { Result.retry() },
        )
    }
}
