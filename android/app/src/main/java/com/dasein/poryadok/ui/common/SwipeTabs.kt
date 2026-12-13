package com.dasein.poryadok.ui.common

import android.content.Context
import android.os.BatteryManager
import android.os.Build
import android.os.PowerManager
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerDefaults
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.drop
import kotlin.math.abs

/** Панель вкладок остаётся снаружи. Значения вкладок могут отличаться от их порядка на экране. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun SectionPager(
    values: List<Int>,
    selected: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    swipeEnabled: Boolean = true,
    preload: Int = 0,
    pageModifier: @Composable (Int) -> Modifier = { Modifier },
    content: @Composable ColumnScope.(Int) -> Unit,
) {
    val index = values.indexOf(selected).coerceAtLeast(0)
    val pager = rememberPagerState(initialPage = index) { values.size }
    val animated = LocalMotion.current
    val currentSelect by rememberUpdatedState(onSelect)
    val currentTab by rememberUpdatedState(selected)

    // Нажатие на вкладку. При свайпе страница уже на месте, повторный переход не нужен.
    LaunchedEffect(index, animated) {
        if (index != pager.settledPage || pager.isScrollInProgress) {
            if (animated) pager.animateScrollToPage(index, animationSpec = Motion.ease(Motion.Page))
            else pager.scrollToPage(index)
        }
    }
    LaunchedEffect(pager, values) {
        // settledPage не меняется при отменённом жесте и пропускает промежуточные вкладки.
        snapshotFlow { pager.settledPage }.drop(1).collect { page ->
            val value = values.getOrNull(page) ?: return@collect
            if (currentTab != value) currentSelect(value)
        }
    }
    HorizontalPager(
        state = pager,
        modifier = modifier.fillMaxSize(),
        key = { values[it] },
        beyondViewportPageCount = preload,
        userScrollEnabled = swipeEnabled,
        verticalAlignment = Alignment.Top,
        flingBehavior = PagerDefaults.flingBehavior(state = pager, snapAnimationSpec = Motion.ease(if (animated) 300 else 0)),
    ) { page ->
        val value = values[page]
        Column(Modifier.fillMaxSize().graphicsLayer {
            val distance = abs(pager.currentPage - page + pager.currentPageOffsetFraction).coerceAtMost(1f)
            alpha = if (animated) 1f - .18f * distance else 1f
        }.then(pageModifier(value))) {
            content(value)
        }
    }
}

/** Настройка переходов. Ограничения энергосбережения действуют на фоновые эффекты. */
object TabAnim {
    private const val KEY = "tab_anim"
    private fun sp() = com.dasein.poryadok.Graph.app.getSharedPreferences("ui_state", Context.MODE_PRIVATE)

    /** Рубильник в настройках. */
    val enabled = mutableStateOf(runCatching { sp().getBoolean(KEY, true) }.getOrDefault(true))
    fun setEnabled(v: Boolean) { enabled.value = v; runCatching { sp().edit().putBoolean(KEY, v).apply() } }
    fun reload() { enabled.value = runCatching { sp().getBoolean(KEY, true) }.getOrDefault(true) }

    /** Батарея садится или включено энергосбережение — анимацию не показываем. */
    fun saving(ctx: Context): Boolean = runCatching {
        val pm = ctx.getSystemService(Context.POWER_SERVICE) as? PowerManager
        if (pm?.isPowerSaveMode == true) return@runCatching true
        val scale = android.provider.Settings.Global.getFloat(ctx.contentResolver, android.provider.Settings.Global.ANIMATOR_DURATION_SCALE, 1f)
        if (scale == 0f) return@runCatching true
        val bm = ctx.getSystemService(Context.BATTERY_SERVICE) as? BatteryManager ?: return@runCatching false
        val level = bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)
        val charging = Build.VERSION.SDK_INT >= 23 && bm.isCharging
        level in 1..LOW_BATTERY && !charging
    }.getOrDefault(false)

    const val LOW_BATTERY = 15
}
