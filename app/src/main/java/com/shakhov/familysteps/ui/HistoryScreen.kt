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
        val week = days.take(7).reversed()
        Section("Неделя") {
            DayBars(week.map { it.steps }, week.map { Fmt.dayShort(it.date) }, goal)
            val avg = week.sumOf { it.steps } / 7
            StatRow("В среднем за день", Fmt.steps(avg))
            StatRow("Пешком за неделю", Fmt.km(week.sumOf { it.walkKm(stride) }))
            StatRow("Транспорт за неделю", Fmt.dur(week.sumOf { it.vehSec }), Fmt.km(week.sumOf { it.vehM } / 1000))
        }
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
        if (Prefs.shiftsEnabled(c)) ShiftBlock(date, d, 0)
        Section("По часам") {
            HourBars(d.hSteps.copyOf(), if (Prefs.shiftsEnabled(c)) Shifts.workMask(c, date) else null)
        }
    }
}
