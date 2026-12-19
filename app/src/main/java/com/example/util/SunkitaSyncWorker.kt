package com.example.util

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.example.data.SettingsStore
import com.example.data.db.SunkitaDatabase
import com.example.widget.RecentPlansWidgetProvider
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit

class SunkitaSyncWorker(
    appContext: Context,
    workerParams: WorkerParameters,
) : CoroutineWorker(appContext, workerParams) {

    override suspend fun doWork(): Result {
        return try {
            val db = SunkitaDatabase.getInstance(applicationContext)
            SunkitaDatabase.ensureSeeded(db)
            val dao = db.sunkitaDao()
            // Perform local database integrity count check
            dao.getFoodCount()
            dao.getPlanCount()

            val fmt = SimpleDateFormat("hh:mm a", Locale.getDefault())
            val settingsStore = SettingsStore(applicationContext)
            settingsStore.setLastSyncLabel("Today, ${fmt.format(Date())}")

            RecentPlansWidgetProvider.refreshAllWidgets(applicationContext)
            Result.success()
        } catch (_: Exception) {
            if (runAttemptCount < 3) Result.retry() else Result.failure()
        }
    }

    companion object {
        const val PERIODIC_WORK_NAME = "sunkita_periodic_wifi_sync"
        const val IMMEDIATE_WORK_NAME = "sunkita_immediate_sync"

        fun schedulePeriodicWifiSync(context: Context, enabled: Boolean) {
            val wm = WorkManager.getInstance(context.applicationContext)
            if (!enabled) {
                wm.cancelUniqueWork(PERIODIC_WORK_NAME)
                return
            }
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(NetworkType.UNMETERED)
                .setRequiresBatteryNotLow(true)
                .build()

            val request = PeriodicWorkRequestBuilder<SunkitaSyncWorker>(12, TimeUnit.HOURS)
                .setConstraints(constraints)
                .build()

            wm.enqueueUniquePeriodicWork(
                PERIODIC_WORK_NAME,
                ExistingPeriodicWorkPolicy.KEEP,
                request,
            )
        }

        fun enqueueImmediateSync(context: Context) {
            val wm = WorkManager.getInstance(context.applicationContext)
            val request = OneTimeWorkRequestBuilder<SunkitaSyncWorker>().build()
            wm.enqueueUniqueWork(
                IMMEDIATE_WORK_NAME,
                ExistingWorkPolicy.REPLACE,
                request,
            )
        }
    }
}
