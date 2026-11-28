package com.shakhov.familysteps.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.shakhov.familysteps.data.DayStore
import com.shakhov.familysteps.data.Prefs
import com.shakhov.familysteps.data.Shifts
import com.shakhov.familysteps.data.Weekly
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.text.style.TextAlign

@Composable
fun HistoryScreen() {
    val c = LocalContext.current
    var open by remember { mutableStateOf<String?>(null) }
    val sel = open
    if (sel != null) {
        DayDetail(sel) { open = null }
        return
    }
    val days = remember { DayStore.recent(c, 30) }
    val goal = Prefs.goal(c)
    val stride = Prefs.strideCm(c)
    Column(
        Modifier.fillMaxSize().statusBarsPadding().verticalScroll(rememberScrollState()).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        ScreenTitle("История")
        WeekSummary(goal)
        Section("По дням") {
            days.forEach { d ->
                Column(Modifier.clickable { open = d.date }) {
                    StatRow(Fmt.dayTitle(d.date), Fmt.steps(d.steps),
                        buildString {
                            append(Fmt.km(d.walkKm(stride)))
                            if (d.vehSec > 60) append(" · транспорт ${Fmt.dur(d.vehSec)}")
                            if (d.sleepMin() > 0) append(" · сон ${Fmt.durMin(d.sleepMin())}")
                        })
                }
            }
        }
    }
}

@Composable
private fun DayDetail(date: String, onBack: () -> Unit) {
    val c = LocalContext.current
    BackHandler(onBack = onBack)
    val d = DayStore.get(c, date)
    Column(
        Modifier.fillMaxSize().statusBarsPadding().verticalScroll(rememberScrollState()).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        TextButton(onClick = onBack) { Text("← Назад") }
        ScreenTitle(Fmt.dayTitle(date), "${Fmt.steps(d.steps)} шагов")
        DayStats(d, Prefs.strideCm(c))
        PlacesBlock(d, null)
        if (Prefs.shiftsEnabled(c)) ShiftBlock(date, d, 0)
        Section("По часам") {
            HourBars(d.hSteps.copyOf(), if (Prefs.shiftsEnabled(c)) Shifts.workMask(c, date) else null, watch = d.watchHours())
            WatchInfo(d, today = date == com.shakhov.familysteps.data.DayStore.today())
        }
    }
}

@Composable
private fun WeekSummary(goal: Int) {
    val c = LocalContext.current
    var offset by remember { mutableLongStateOf(0L) }
    val w = remember(offset) { Weekly.summary(c, offset) }
    Section("Итоги недели") {
        Row(verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = { offset++ }) { Text("‹") }
            Text(
                "${Fmt.dayShortDate(w.from)} – ${Fmt.dayShortDate(w.to)}",
                Modifier.weight(1f), textAlign = TextAlign.Center, style = MaterialTheme.typography.titleMedium
            )
            TextButton(onClick = { if (offset > 0) offset-- }, enabled = offset > 0) { Text("›") }
        }
        val full = (0L..6L).map { java.time.LocalDate.parse(w.from).plusDays(it).toString() }
        val byDate = w.days.associateBy { it.date }
        DayBars(full.map { byDate[it]?.steps ?: 0 }, full.map { Fmt.dayShort(it) }, goal)
        StatRow("Шагов за неделю", Fmt.steps(w.steps), "в среднем ${Fmt.steps(w.avgSteps)} в день")
        StatRow("Цель выполнена", "${w.goalDays} из ${w.days.size} дн.")
        w.best?.let { StatRow("Лучший день", Fmt.steps(it.steps), Fmt.dayTitle(it.date)) }
        StatRow("Пешком", Fmt.km(w.walkKm))
        if (w.vehSec > 0) StatRow("Транспорт", Fmt.dur(w.vehSec), Fmt.km(w.vehKm))
        if (w.workHours > 0) StatRow("На работе", "${w.workHours} ч")
        if (w.homeMs > 0) StatRow("Дома", Fmt.dur(w.homeMs / 1000))
        if (w.avgSleepMin > 0) StatRow("Сон в среднем", Fmt.durMin(w.avgSleepMin))
        w.places.filter { it.first != "Дом" && it.first != "Работа" }.take(3).forEach { (n, ms) ->
            StatRow(n, Fmt.dur(ms / 1000))
        }
    }
}
