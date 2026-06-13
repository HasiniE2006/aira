package co.aira.app

import android.content.Context
import android.util.Log
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters

class CalendarSyncWorker(
    appContext: Context,
    workerParams: WorkerParameters
) : CoroutineWorker(appContext, workerParams) {

    override suspend fun doWork(): Result {
        val startTime = System.currentTimeMillis()
        return try {
            Log.d("CalendarSyncWorker", "Starting periodic calendar sync loop...")
            CalendarIntelligence.syncShadowReminders(applicationContext)
            val duration = System.currentTimeMillis() - startTime
            Log.d("CalendarSyncWorker", "Periodic sync completed successfully in ${duration}ms")
            Result.success()
        } catch (e: Exception) {
            val duration = System.currentTimeMillis() - startTime
            Log.e("CalendarSyncWorker", "Periodic sync failed after ${duration}ms", e)
            Result.retry()
        }
    }
}
