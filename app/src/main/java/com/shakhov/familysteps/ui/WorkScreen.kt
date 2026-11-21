package com.shakhov.familysteps.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.shakhov.familysteps.data.Prefs
import com.shakhov.familysteps.data.ShiftType
import com.shakhov.familysteps.data.Work
import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.TextStyle
import java.util.Locale

const val SALARY_URL = "https://shakhovalexey.github.io/salary/"

/** Часы на работе за месяц (по геолокации «Работа») и передача в калькулятор ЗП. */
@Composable
fun WorkScreen(onBack: () -> Unit) {
    val c = LocalContext.current
    BackHandler(onBack = onBack)
    var offset by remember { mutableLongStateOf(0L) }
    val ym = YearMonth.now().minusMonths(offset)
    val from = ym.atDay(1).toString()
    val to = minOf(ym.atEndOfMonth(), LocalDate.now()).toString()
    val sessions = remember(offset) { Work.sessions(c, from, to) }
    val total = sessions.sumOf { it.hours }

    fun export(): String {
        val arr = JSONArray()
        sessions.forEach { s ->
            val t = Prefs.shiftFor(c, s.date)
            arr.put(JSONObject().apply {
                put("date", s.date)
                put("shift", if (t == ShiftType.OFF) JSONObject.NULL else t.name.lowercase())
                put("hours", s.hours)
                put("start", Fmt.time(s.start)); put("end", Fmt.time(s.end))
            })
        }
        return JSONObject().apply { put("source", "steps"); put("month", ym.toString()); put("sessions", arr) }.toString()
    }

    Column(
        Modifier.fillMaxSize().statusBarsPadding().verticalScroll(rememberScrollState()).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        TextButton(onClick = onBack) { Text("← Назад") }
        val title = ym.month.getDisplayName(TextStyle.FULL_STANDALONE, Locale("ru")).replaceFirstChar { it.uppercase() } + " ${ym.year}"
        Row {
            TextButton(onClick = { offset++ }) { Text("‹") }
            Column(Modifier.weight(1f)) { ScreenTitle(title, "Всего: $total ч · смен: ${sessions.size}") }
            TextButton(onClick = { if (offset > 0) offset-- }, enabled = offset > 0) { Text("›") }
        }
        Section {
            if (sessions.isEmpty()) Hint("Нет данных. Нужно место «Работа» и геолокация «Разрешить всегда».")
            sessions.forEach { s ->
                val t = Prefs.shiftFor(c, s.date)
                StatRow(
                    Fmt.dayTitle(s.date),
                    "${s.hours} ч",
                    "${if (t != ShiftType.OFF) t.label + " · " else ""}${Fmt.time(s.start)}–${Fmt.time(s.end)}"
                )
            }
        }
        Hint("Часы округляются до целых: 8 ч 25 мин → 8, 8 ч 40 мин → 9.")
        Button(onClick = {
            val app = c.packageManager.getLaunchIntentForPackage("com.shakhov.salary")
            if (app != null) {
                // приложение «Зарплата»: копируем смены и открываем его, там — «Смены из «Шагов»»
                c.getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText("Смены", export()))
                Toast.makeText(c, "Скопировано. В «Зарплате»: Настройки → «Смены из «Шагов»»", Toast.LENGTH_LONG).show()
                runCatching { c.startActivity(app.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
            } else {
                val url = SALARY_URL + "#import=" + Uri.encode(export())
                runCatching { c.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
            }
        }, enabled = sessions.isNotEmpty(), modifier = Modifier.fillMaxWidth()) { Text("Передать в калькулятор ЗП") }
        OutlinedButton(onClick = {
            val cm = c.getSystemService(ClipboardManager::class.java)
            cm.setPrimaryClip(ClipData.newPlainText("Часы", export()))
            Toast.makeText(c, "Скопировано", Toast.LENGTH_SHORT).show()
        }, enabled = sessions.isNotEmpty(), modifier = Modifier.fillMaxWidth()) { Text("Скопировать") }
    }
}
