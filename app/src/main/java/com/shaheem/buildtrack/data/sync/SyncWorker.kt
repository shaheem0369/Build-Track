package com.shaheem.buildtrack.data.sync

import android.content.Context
import androidx.work.*
import com.shaheem.buildtrack.BuildTrackApp
import kotlinx.coroutines.CancellationException
import java.util.concurrent.TimeUnit

class SyncWorker(context: Context, parameters: WorkerParameters) : CoroutineWorker(context, parameters) {
    override suspend fun doWork(): Result {
        val app = applicationContext as BuildTrackApp
        val uid = inputData.getString("uid") ?: return Result.failure()
        if (app.auth?.currentUser?.uid != uid) return Result.success()
        return try {
            if (app.repository(uid).synchronize(inputData.getString("defectId"))) Result.success() else Result.retry()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            Result.retry()
        }
    }
}

object SyncScheduler {
    // A validated reconnect can wake the outbox without waiting for an older request's backoff.
    // KEEP coalesces duplicate callbacks; repository locks serialize it with ordinary queued work.
    fun reconnected(context: Context, uid: String) {
        val request = OneTimeWorkRequestBuilder<SyncWorker>()
            .setInputData(workDataOf("uid" to uid))
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS)
            .addTag("sync-$uid").build()
        WorkManager.getInstance(context).enqueueUniqueWork("reconnect-$uid", ExistingWorkPolicy.KEEP, request)
    }
    fun enqueue(context: Context, uid: String, defectId: String? = null) {
        val request = OneTimeWorkRequestBuilder<SyncWorker>()
            .setInputData(workDataOf("uid" to uid, "defectId" to defectId))
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS)
            .addTag("sync-$uid")
            .build()
        WorkManager.getInstance(context)
            .enqueueUniqueWork("sync-$uid", ExistingWorkPolicy.APPEND_OR_REPLACE, request)
    }
}
