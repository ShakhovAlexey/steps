package com.shakhov.familysteps.tracking

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.shakhov.familysteps.data.Prefs
import com.shakhov.familysteps.sync.FamilySync
import java.util.concurrent.TimeUnit

/** Раз в 15 минут: поднять сервис, если Xiaomi его убил, и отправить данные семье. */
class Watchdog(c: Context, p: WorkerParameters) : CoroutineWorker(c, p) {
    override suspend fun doWork(): Result {
        val c = applicationContext
        if (!Prefs.setupDone(c)) return Result.success()
        if (!Tracker.running.value) TrackerService.start(c)
        runCatching { FamilySync.push(c) }
        return Result.success()
    }

    companion object {
        fun schedule(c: Context) {
            val req = PeriodicWorkRequestBuilder<Watchdog>(15, TimeUnit.MINUTES).build()
            WorkManager.getInstance(c)
                .enqueueUniquePeriodicWork("watchdog", ExistingPeriodicWorkPolicy.KEEP, req)
        }
    }
}
