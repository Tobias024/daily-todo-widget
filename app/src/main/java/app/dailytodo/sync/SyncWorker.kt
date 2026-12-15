package app.dailytodo.sync

import android.content.Context
import android.util.Log
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import app.dailytodo.DailyTodoApp
import app.dailytodo.widget.TaskWidget
import java.util.concurrent.TimeUnit

class SyncWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val container = (applicationContext as DailyTodoApp).container
        return try {
            container.syncEngine.sync()
            Result.success()
        } catch (e: Exception) {
            Log.w("SyncWorker", "sync falló, se reintenta", e)
            if (runAttemptCount < 8) Result.retry() else Result.failure()
        } finally {
            // Refresca siempre: actualiza la hora de última sync y el corte de "hoy".
            TaskWidget.refreshAll(applicationContext)
        }
    }
}

object SyncScheduler {
    private const val ONE_TIME = "sync-now"
    private const val PERIODIC = "sync-periodic"

    private val online = Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()

    /** Encola una sync. Sin red queda esperando y WorkManager la corre al volver la conexión. */
    fun requestSync(context: Context) {
        val req = OneTimeWorkRequestBuilder<SyncWorker>()
            .setConstraints(online)
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 15, TimeUnit.SECONDS)
            .build()
        WorkManager.getInstance(context).enqueueUniqueWork(ONE_TIME, ExistingWorkPolicy.APPEND_OR_REPLACE, req)
    }

    /** Sync + refresco del widget cada 30 minutos. */
    fun schedulePeriodic(context: Context) {
        val req = PeriodicWorkRequestBuilder<SyncWorker>(30, TimeUnit.MINUTES)
            .setConstraints(online)
            .build()
        WorkManager.getInstance(context).enqueueUniquePeriodicWork(PERIODIC, ExistingPeriodicWorkPolicy.KEEP, req)
    }
}
