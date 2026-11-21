package com.shakhov.familysteps.data

import android.content.Context
import androidx.health.connect.client.HealthConnectClient
import androidx.health.connect.client.permission.HealthPermission
import androidx.health.connect.client.records.SleepSessionRecord
import androidx.health.connect.client.request.ReadRecordsRequest
import androidx.health.connect.client.time.TimeRangeFilter
import java.time.Instant

/** Сон из браслета через Health Connect (Mi Fitness пишет туда). */
object BandSleep {
    val PERMISSIONS = setOf(
        HealthPermission.getReadPermission(SleepSessionRecord::class),
        HealthPermission.PERMISSION_READ_HEALTH_DATA_IN_BACKGROUND,
    )
    val REQUIRED = HealthPermission.getReadPermission(SleepSessionRecord::class)

    fun status(c: Context): Int = HealthConnectClient.getSdkStatus(c)
    fun available(c: Context) = status(c) == HealthConnectClient.SDK_AVAILABLE

    suspend fun granted(c: Context): Boolean = runCatching {
        HealthConnectClient.getOrCreate(c).permissionController.getGrantedPermissions().contains(REQUIRED)
    }.getOrDefault(false)

    /** Забрать сон за последние 2 суток. Возвращает число найденных ночей. */
    suspend fun sync(c: Context): Int {
        if (!available(c) || !granted(c)) return 0
        val client = HealthConnectClient.getOrCreate(c)
        val now = Instant.now()
        val res = client.readRecords(
            ReadRecordsRequest(
                SleepSessionRecord::class,
                TimeRangeFilter.between(now.minusSeconds(48 * 3600), now)
            )
        )
        // по дню пробуждения; внутри сессии берём фазы «сон» (без «бодрствования»), если они есть
        val byDay = res.records.groupBy { DayStore.dateOf(it.endTime.toEpochMilli()) }
        for ((date, sessions) in byDay) {
            val segs = sessions.flatMap { s ->
                val asleep = s.stages.filter {
                    it.stage != SleepSessionRecord.STAGE_TYPE_AWAKE &&
                        it.stage != SleepSessionRecord.STAGE_TYPE_OUT_OF_BED &&
                        it.stage != SleepSessionRecord.STAGE_TYPE_AWAKE_IN_BED
                }
                if (asleep.isEmpty()) listOf(Seg(s.startTime.toEpochMilli(), s.endTime.toEpochMilli()))
                else asleep.map { Seg(it.startTime.toEpochMilli(), it.endTime.toEpochMilli()) }
            }
            if (segs.isNotEmpty()) DayStore.setBandSleep(c, date, segs)
        }
        return byDay.size
    }
}
