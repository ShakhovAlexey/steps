package com.shakhov.familysteps.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.shakhov.familysteps.data.DayData
import com.shakhov.familysteps.data.DayStore
import com.shakhov.familysteps.data.Mode
import com.shakhov.familysteps.data.Prefs
import com.shakhov.familysteps.data.ShiftType
import com.shakhov.familysteps.data.Shifts
import com.shakhov.familysteps.tracking.Tracker
import kotlinx.coroutines.delay

@Composable
fun TodayScreen() {
    val c = LocalContext.current
    var tick by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) { while (true) { delay(2000); tick++ } }
    val mode by Tracker.mode.collectAsState()
    val running by Tracker.running.collectAsState()
    val date = DayStore.today()
    val d = DayStore.get(c, date).also { tick.hashCode() }

    Column(
        Modifier.fillMaxSize().statusBarsPadding().verticalScroll(rememberScrollState()).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        ScreenTitle(Fmt.dayTitle(date), "Сейчас: " + modeText(mode))

        Warnings(running)

        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            val goal = Prefs.goal(c)
            Ring(d.steps / goal.toFloat(), 240.dp) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(Fmt.steps(d.steps), style = MaterialTheme.typography.displayLarge)
                    Hint("из ${Fmt.steps(goal)}")
                }
            }
        }

        DayStats(d, Prefs.strideCm(c))

        if (Prefs.shiftsEnabled(c)) ShiftBlock(date, d, tick)

        Section("По часам") {
            HourBars(d.hSteps.copyOf(), if (Prefs.shiftsEnabled(c)) Shifts.workMask(c, date) else null)
        }
    }
}

@Composable
fun DayStats(d: DayData, stride: Int) {
    Section {
        StatRow("Пешком", Fmt.km(d.walkKm(stride)), if (d.walkSec > 0) Fmt.dur(d.walkSec) else null)
        StatRow(
            "Транспорт",
            if (d.vehSec > 0) Fmt.dur(d.vehSec) else "—",
            if (d.vehM > 100) Fmt.km(d.vehM / 1000) else null
        )
        if (d.bikeSec > 60) StatRow("Велосипед", Fmt.dur(d.bikeSec), Fmt.km(d.bikeM / 1000))
        val sl = d.sleepMin()
        val r = d.sleepRange()
        StatRow(
            "Сон",
            if (sl > 0) Fmt.durMin(sl) else "—",
            if (r != null) "${Fmt.time(r.start)} – ${Fmt.time(r.end)}" else null
        )
    }
}

@Composable
fun ShiftBlock(date: String, d: DayData, refresh: Int) {
    val c = LocalContext.current
    var ver by remember { mutableIntStateOf(0) }
    val cur = remember(ver, date) { Prefs.shiftFor(c, date) }
    val extra = remember(ver, date) { Prefs.extraFor(c, date) }
    Section("Смена") {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ShiftType.entries.forEach { t ->
                FilterChip(
                    selected = cur == t,
                    onClick = { Prefs.setShiftFor(c, date, t); ver++ },
                    label = { Text(t.label) }
                )
            }
        }
        if (cur != ShiftType.OFF) {
            FilterChip(
                selected = extra,
                onClick = { Prefs.setExtraFor(c, date, !extra); ver++ },
                label = { Text("+4 часа") }
            )
        }
        val s = remember(ver, refresh, date) { Shifts.split(c, d) }
        if (s.workHours > 0) {
            StatRow("На работе", Fmt.steps(s.workSteps) + " шаг.")
            StatRow("Дома и в дороге", Fmt.steps(s.homeSteps) + " шаг.")
        } else {
            Hint("Выбери смену — шаги разделятся на «работа» и «дома».")
        }
    }
}

@Composable
private fun Warnings(running: Boolean) {
    val c = LocalContext.current
    val msgs = buildList {
        if (!Tracker.hasStepSensor(c)) add("В телефоне нет датчика шагов.")
        if (!Tracker.hasActivity(c)) add("Нет разрешения «Физическая активность» — открой Настройки.")
        else if (!running) add("Подсчёт не запущен. Открой Настройки → Разрешения.")
        if (!Tracker.hasBgLocation(c)) add("Км в транспорте считаются только с геолокацией «Разрешить всегда».")
    }
    if (msgs.isNotEmpty()) Section {
        msgs.forEach { Text(it, style = MaterialTheme.typography.bodyMedium, color = WorkColor) }
    }
}

fun modeText(m: Mode) = when (m) {
    Mode.WALK -> "идёт пешком"
    Mode.VEHICLE -> "едет в транспорте"
    Mode.BIKE -> "на велосипеде"
    Mode.STILL -> "на месте"
}

fun modeText(name: String) = runCatching { modeText(Mode.valueOf(name)) }.getOrDefault("")
