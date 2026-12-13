package com.dasein.poryadok.ui.more

import com.dasein.poryadok.ui.common.activityBounds
import com.dasein.poryadok.ui.Routes
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.navigation.NavHostController
import com.dasein.poryadok.Graph
import com.dasein.poryadok.data.Settings
import com.dasein.poryadok.logic.Dates
import com.dasein.poryadok.logic.Movement
import com.dasein.poryadok.logic.StepHours
import com.dasein.poryadok.system.Steps
import com.dasein.poryadok.ui.common.Screen
import com.dasein.poryadok.ui.common.SectionPager
import androidx.compose.runtime.mutableIntStateOf
import com.dasein.poryadok.ui.common.Segments
import com.dasein.poryadok.ui.common.observe
import com.dasein.poryadok.ui.health.MetabolismScreen
import kotlinx.coroutines.delay
import java.time.LocalDateTime

@Composable
fun StepsCaloriesPager(nav: NavHostController, settings: Settings, start: Int) {
    var tab by rememberSaveable(start) { mutableIntStateOf(start) }
    val ctx = LocalContext.current
    val now by produceState(LocalDateTime.now()) {
        while (true) {
            value = LocalDateTime.now()
            delay(60_000L - System.currentTimeMillis() % 60_000L)
        }
    }
    val today = now.toLocalDate().toEpochDay()
    var offset by rememberSaveable { mutableLongStateOf(0L) }
    val day = today + offset
    val logs by observe(emptyList()) { Graph.dao.dayLogs() }
    val profile by observe(null) { Graph.dao.profile() }
    val weights by observe(emptyList()) { Graph.dao.weights() }
    val kg = weights.lastOrNull()?.kg ?: profile?.startWeight ?: 70.0
    val height = profile?.heightCm
    val activity = remember(settings, today, logs, kg, height) {
        val totals = logs.associate { it.day to it.steps }
        (0 until StepHours.KEEP).associate { ago ->
            val date = today - ago
            date to Movement.day(settings, date, totals[date] ?: 0, kg, height)
        }
    }
    LaunchedEffect(day, settings.stepsHc) {
        if (settings.stepsHc) Steps.refreshMinutes(ctx, day)
    }
    val options = listOf(0 to "Шаги", 1 to "Метаболизм")
    val changeDay: (Long) -> Unit = { offset = (it - today).coerceIn(1L - StepHours.KEEP, 0L) }
    val bounds = rememberSaveable(start) {
        val origin = if (nav.previousBackStackEntry?.destination?.route == Routes.HEALTH_HUB) "hub/" else ""
        origin + (if (start == 0) Routes.STEPS else Routes.METABOLISM)
    }
    Screen(options[tab].second, modifier = Modifier.activityBounds(bounds), onBack = { nav.popBackStack() }) { pad ->
        Column(Modifier.fillMaxSize().padding(pad)) {
            Segments(options, tab, { tab = it }, Modifier.padding(horizontal = 16.dp))
            SectionPager(listOf(0, 1), tab, { tab = it }, preload = 1) { page ->
                if (page == 0) {
                    StepsScreen(settings, today, day, activity.getValue(day), changeDay)
                } else {
                    MetabolismScreen(settings, now, day, activity, changeDay)
                }
            }
        }
    }
}
