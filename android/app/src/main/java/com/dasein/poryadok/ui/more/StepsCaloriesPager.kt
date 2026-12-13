package com.dasein.poryadok.ui.more

import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerDefaults
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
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
import com.dasein.poryadok.ui.common.Segments
import com.dasein.poryadok.ui.common.observe
import com.dasein.poryadok.ui.health.MetabolismScreen
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.LocalDateTime
import kotlin.math.abs

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun StepsCaloriesPager(nav: NavHostController, settings: Settings, start: Int) {
    val pager = rememberPagerState(initialPage = start) { 2 }
    val scope = rememberCoroutineScope()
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
    Screen(options[pager.settledPage].second, onBack = { nav.popBackStack() }) { pad ->
        Column(Modifier.fillMaxSize().padding(pad)) {
            Segments(options, pager.currentPage, { index ->
                scope.launch { pager.animateScrollToPage(index, animationSpec = tween(320)) }
            }, Modifier.padding(horizontal = 16.dp))
            HorizontalPager(
                state = pager,
                modifier = Modifier.weight(1f),
                beyondViewportPageCount = 1,
                flingBehavior = PagerDefaults.flingBehavior(state = pager, snapAnimationSpec = tween(300)),
                verticalAlignment = androidx.compose.ui.Alignment.Top,
            ) { page ->
                Column(Modifier.fillMaxSize().graphicsLayer {
                    val distance = abs(pager.currentPage - page + pager.currentPageOffsetFraction).coerceAtMost(1f)
                    alpha = 1f - 0.3f * distance
                }) {
                    if (page == 0) {
                        StepsScreen(settings, today, day, activity.getValue(day), changeDay)
                    } else {
                        MetabolismScreen(settings, now, day, activity, changeDay)
                    }
                }
            }
        }
    }
}
