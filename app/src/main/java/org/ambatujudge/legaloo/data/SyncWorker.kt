package org.ambatujudge.legaloo.data

import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import org.ambatujudge.legaloo.data.local.LocalStore
import org.ambatujudge.legaloo.data.remote.ApiException
import java.util.concurrent.TimeUnit

/** Sends the offline queue with `POST /sync` once there is a network. Survives app restarts. */
class SyncWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        SessionStore.init(applicationContext)
        LocalStore.init(applicationContext)
        if (!SessionStore.isLoggedIn) return Result.success()
        return try {
            LegalooRepository.syncPending()
            Result.success()
        } catch (e: ApiException) {
            // No connection or a server hiccup: try again later. Anything else (401, 409 jenjang) waits for the app.
            if (e.status == 0 || e.status >= 500) Result.retry() else Result.success()
        }
    }

    companion object {
        private const val NAME = "legaloo-sync"

        /** Runs a sync as soon as the device is online. Calls while one is waiting are merged. */
        fun schedule(context: Context) {
            val request = OneTimeWorkRequestBuilder<SyncWorker>()
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS)
                .build()
            WorkManager.getInstance(context).enqueueUniqueWork(NAME, ExistingWorkPolicy.APPEND_OR_REPLACE, request)
        }
    }
}
