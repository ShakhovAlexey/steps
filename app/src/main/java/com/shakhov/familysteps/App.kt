package com.shakhov.familysteps

import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import com.shakhov.familysteps.tracking.Watchdog

class App : Application() {
    override fun onCreate() {
        super.onCreate()
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL, "Подсчёт шагов", NotificationManager.IMPORTANCE_LOW).apply {
                setShowBadge(false)
                description = "Постоянное уведомление, пока приложение считает шаги"
            }
        )
        com.shakhov.familysteps.tracking.Notifier.createChannels(this)
        org.osmdroid.config.Configuration.getInstance().apply {
            userAgentValue = "FamilySteps/1.0"
            osmdroidBasePath = java.io.File(cacheDir, "osm")
            osmdroidTileCache = java.io.File(cacheDir, "osm/tiles")
        }
        Watchdog.schedule(this)
    }

    companion object {
        const val CHANNEL = "tracking"
    }
}
