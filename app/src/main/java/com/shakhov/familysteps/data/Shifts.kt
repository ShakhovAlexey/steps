package com.shakhov.familysteps.data

import android.content.Context
import java.time.LocalDate

object Shifts {
    const val BASE_HOURS = 8

    /** Часы дня [date], которые попадают на работу (с учётом ночной смены прошлого дня). */
    fun workMask(c: Context, date: String): BooleanArray {
        val mask = BooleanArray(24)
        val d = LocalDate.parse(date)
        // своя смена
        mark(c, d.toString(), mask, 0)
        // хвост вчерашней смены (ночь переходит через полночь)
        mark(c, d.minusDays(1).toString(), mask, -24)
        return mask
    }

    private fun mark(c: Context, date: String, mask: BooleanArray, offset: Int) {
        val t = Prefs.shiftFor(c, date)
        if (t == ShiftType.OFF) return
        val start = Prefs.shiftStart(c, t)
        val len = BASE_HOURS + if (Prefs.extraFor(c, date)) 4 else 0
        for (h in start until start + len) {
            val idx = h + offset
            if (idx in 0..23) mask[idx] = true
        }
    }

    data class Split(val workSteps: Int, val homeSteps: Int, val workHours: Int)

    fun split(c: Context, day: DayData): Split {
        val m = workMask(c, day.date)
        var w = 0; var h = 0
        for (i in 0..23) if (m[i]) w += day.hSteps[i] else h += day.hSteps[i]
        return Split(w, h, m.count { it })
    }
}
