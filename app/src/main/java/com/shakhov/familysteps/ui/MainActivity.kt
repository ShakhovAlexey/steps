package com.shakhov.familysteps.ui

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Face
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.lifecycleScope
import com.shakhov.familysteps.data.DayStore
import com.shakhov.familysteps.data.Prefs
import com.shakhov.familysteps.sync.FamilySync
import com.shakhov.familysteps.tracking.TrackerService
import kotlinx.coroutines.launch

object MainNav { val tab = kotlinx.coroutines.flow.MutableStateFlow(0) }

class MainActivity : ComponentActivity() {
    override fun onNewIntent(intent: android.content.Intent) {
        super.onNewIntent(intent)
        if (intent.hasExtra("tab")) MainNav.tab.value = intent.getIntExtra("tab", 0)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (intent?.hasExtra("tab") == true) MainNav.tab.value = intent.getIntExtra("tab", 0)
        enableEdgeToEdge()
        setContent { AppTheme { AppRoot() } }
    }

    override fun onResume() {
        super.onResume()
        if (Prefs.setupDone(this)) {
            TrackerService.start(this)
            lifecycleScope.launch { runCatching { FamilySync.push(this@MainActivity) } }
            lifecycleScope.launch { runCatching { FamilySync.syncPlaces(this@MainActivity) } }
            lifecycleScope.launch { runCatching { com.shakhov.familysteps.data.BandSleep.sync(this@MainActivity) } }
            lifecycleScope.launch { com.shakhov.familysteps.update.Updater.check(this@MainActivity) }
        }
    }

    override fun onPause() {
        DayStore.saveAll(this)
        super.onPause()
    }
}

@Composable
fun AppRoot() {
    val c = LocalContext.current
    var setup by remember { mutableStateOf(Prefs.setupDone(c)) }
    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        if (!setup) {
            SetupScreen(onDone = {
                Prefs.setSetupDone(c)
                TrackerService.start(c)
                setup = true
            })
        } else {
            MainTabs()
        }
    }
}

@Composable
private fun MainTabs() {
    val tab by MainNav.tab.collectAsState()
    val items = listOf(
        "Сегодня" to Icons.Filled.Home,
        "Семья" to Icons.Filled.Face,
        "История" to Icons.Filled.DateRange,
        "Настройки" to Icons.Filled.Settings,
    )
    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        bottomBar = {
            NavigationBar(containerColor = MaterialTheme.colorScheme.background, tonalElevation = 0.dp) {
                items.forEachIndexed { i, (label, icon) ->
                    NavigationBarItem(
                        selected = tab == i,
                        onClick = { MainNav.tab.value = i },
                        icon = { Icon(icon, label) },
                        label = { Text(label) },
                        colors = NavigationBarItemDefaults.colors(
                            indicatorColor = MaterialTheme.colorScheme.surfaceVariant
                        )
                    )
                }
            }
        }
    ) { pad ->
        Box(Modifier.padding(pad)) {
            when (tab) {
                0 -> TodayScreen()
                1 -> FamilyScreen()
                2 -> HistoryScreen()
                else -> SettingsScreen()
            }
        }
    }
}

