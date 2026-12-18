package com.one.app.tracking

import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.Data
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkRequest
import androidx.work.WorkerParameters
import com.one.app.OneApplication
import com.one.app.sync.SyncOutcome
import java.util.concurrent.TimeUnit

/**
 * Agenda tarefas assíncronas de consolidação pós-encerramento, recuperação e sincronização remota.
 */
interface ActivityWorkScheduler {
    fun scheduleSessionConsolidation(sessionId: Long)
    fun scheduleInterruptedRecovery()
    fun scheduleSync(forceRetryFailed: Boolean = false) = Unit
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

    override fun scheduleSync(forceRetryFailed: Boolean) {
        val constraints = Constraints.Builder()
            .setRequiredNetworkType(NetworkType.CONNECTED)
            .build()

        val request = OneTimeWorkRequestBuilder<SyncWorker>()
            .setConstraints(constraints)
            .setBackoffCriteria(
                BackoffPolicy.EXPONENTIAL,
                WorkRequest.MIN_BACKOFF_MILLIS,
                TimeUnit.MILLISECONDS,
            )
            .setInputData(
                Data.Builder()
                    .putBoolean(SyncWorker.KEY_FORCE_RETRY_FAILED, forceRetryFailed)
                    .build(),
            )
            .build()

        workManager.enqueueUniqueWork(
            SYNC_UNIQUE_WORK_NAME,
            if (forceRetryFailed) ExistingWorkPolicy.REPLACE else ExistingWorkPolicy.KEEP,
            request,
        )
    }

    companion object {
        const val SYNC_UNIQUE_WORK_NAME = "sync_pending_data"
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
            app.appContainer.activityWorkScheduler.scheduleSync(forceRetryFailed = false)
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

class SyncWorker(
    appContext: Context,
    workerParams: WorkerParameters,
) : CoroutineWorker(appContext, workerParams) {

    override suspend fun doWork(): Result {
        val app = applicationContext as? OneApplication ?: return Result.failure()
        val forceRetryFailed = inputData.getBoolean(KEY_FORCE_RETRY_FAILED, false)
        return when (app.appContainer.syncOrchestrator.syncAll(forceRetryFailed = forceRetryFailed)) {
            is SyncOutcome.Success,
            is SyncOutcome.PartialPermanentFailure,
            SyncOutcome.NotAuthenticated,
            SyncOutcome.AuthExpired -> Result.success()

            is SyncOutcome.RetryNeeded -> Result.retry()
        }
    }

    companion object {
        const val KEY_FORCE_RETRY_FAILED = "force_retry_failed"
    }
}
