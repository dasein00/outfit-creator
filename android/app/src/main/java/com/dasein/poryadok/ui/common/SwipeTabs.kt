package com.dasein.poryadok.ui.common

import android.content.Context
import android.os.BatteryManager
import android.os.Build
import android.os.PowerManager
import androidx.compose.animation.core.animate
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.ScrollScope
import androidx.compose.foundation.gestures.TargetedFlingBehavior
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerDefaults
import androidx.compose.foundation.pager.PagerSnapDistance
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.LayoutDirection
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.drop

// Оставляем 7% ширины для направления перехода. Дальние страницы остаются за краем.
internal fun pageCompensation(offset: Float): Float = -.93f * offset.coerceIn(-1f, 1f)

// Для серии жестов отсчитываем вкладки от уже принятой цели, даже если
// следующий палец остановил анимацию до середины страницы.
internal class SectionSwipes {
    private var start: Float? = null
    private var pending: Int? = null

    fun begin(position: Float) { start = position }

    fun release(position: Float, pagesPerSecond: Float, lastIndex: Int): Int? {
        val down = start ?: return null
        start = null
        val delta = position - down
        val step = when {
            pagesPerSecond.isFinite() && abs(pagesPerSecond) >= .45f ->
                if (pagesPerSecond > 0f) 1 else -1
            delta >= .35f -> 1
            delta <= -.35f -> -1
            else -> 0
        }
        val target = ((pending ?: down.roundToInt()) + step).coerceIn(0, lastIndex)
        pending = target
        return target
    }

    fun settled() { pending = null }
}

private class SectionFling(
    val pager: PagerState,
    val swipes: SectionSwipes,
    val normal: TargetedFlingBehavior,
    val animated: Boolean,
) : TargetedFlingBehavior {
    override suspend fun ScrollScope.performFling(
        initialVelocity: Float,
        onRemainingDistanceUpdated: (Float) -> Unit,
    ): Float {
        val width = pager.layoutInfo.pageSize + pager.layoutInfo.pageSpacing
        if (width <= 0 || pager.pageCount == 0) return 0f
        val position = pager.currentPage + pager.currentPageOffsetFraction
        val speed = initialVelocity / width
        val target = swipes.release(position, speed, pager.pageCount - 1)
            ?: return with(normal) { performFling(initialVelocity, onRemainingDistanceUpdated) }
        val distance = (target - position) * width
        var consumed = 0f
        onRemainingDistanceUpdated(distance)
        if (animated && abs(distance) >= 1f) {
            val duration = if (abs(speed) >= 2f || abs(distance) > width) Motion.Quick else Motion.Control
            animate(0f, distance, animationSpec = Motion.ease(duration)) { offset, _ ->
                consumed += scrollBy(offset - consumed)
                onRemainingDistanceUpdated(distance - consumed)
            }
        } else {
            scrollBy(distance)
        }
        // При отмене анимации новым жестом сохраняем цель до следующего отпускания.
        swipes.settled()
        onRemainingDistanceUpdated(0f)
        return 0f
    }
}

internal class SectionPages(
    val pager: PagerState,
    val values: List<Int>,
    val selected: Int,
    val onSelect: (Int) -> Unit,
    val request: Int,
    val onTap: (Int) -> Unit,
) {
    val index get() = pager.currentPage.coerceIn(values.indices)
    val visible get() = values[index]
}

@Composable
internal fun rememberSectionPages(values: List<Int>, selected: Int, onSelect: (Int) -> Unit): SectionPages {
    val pager = rememberPagerState(initialPage = values.indexOf(selected).coerceAtLeast(0)) { values.size }
    var request by remember { mutableIntStateOf(0) }
    return SectionPages(pager, values, selected, onSelect, request) { value ->
        // Повторный тап по исходной вкладке может остановить незавершённый бросок.
        if (value == selected && pager.isScrollInProgress) request++
        onSelect(value)
    }
}

/** Панель читает положение напрямую. Внешнему экрану сообщаем только итог свайпа. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun SectionPager(
    pages: SectionPages,
    modifier: Modifier = Modifier,
    swipeEnabled: Boolean = true,
    preload: Int = 0,
    pageModifier: @Composable (Int) -> Modifier = { Modifier },
    content: @Composable ColumnScope.(Int) -> Unit,
) {
    val values = pages.values
    val pager = pages.pager
    val index = values.indexOf(pages.selected).coerceAtLeast(0)
    val swipes = remember(pager, values, swipeEnabled) { SectionSwipes() }
    val animated = LocalMotion.current
    val rtl = androidx.compose.ui.platform.LocalLayoutDirection.current == LayoutDirection.Rtl
    val currentSelect by rememberUpdatedState(pages.onSelect)
    val currentTab by rememberUpdatedState(pages.selected)

    var blend by remember(pager) { mutableStateOf(false) }
    var visibility by remember(pager) { mutableFloatStateOf(1f) }

    // Обновление модели после свайпа не должно прерывать следующий жест.
    val committed = remember(pager) { mutableIntStateOf(-1) }
    // Нажатие на вкладку. При свайпе страница уже на месте, повторный переход не нужен.
    LaunchedEffect(index, animated, pages.request) {
        val fromSwipe = committed.intValue == index
        committed.intValue = -1
        if (fromSwipe) return@LaunchedEffect
        swipes.settled()
        if (index == pager.currentPage && pager.currentPageOffsetFraction == 0f && !pager.isScrollInProgress) return@LaunchedEffect
        if (!animated) {
            pager.scrollToPage(index)
            return@LaunchedEffect
        }
        try {
            if (abs(index - pager.currentPage) <= 1) {
                blend = true
                pager.animateScrollToPage(index, animationSpec = Motion.ease(Motion.Page))
            } else {
                // Не прокручиваем промежуточные экраны при дальнем переходе.
                pager.scroll {
                    with(pager) { updateTargetPage(index) }
                    animate(visibility, 0f, animationSpec = Motion.ease(Motion.Tap)) { v, _ -> visibility = v }
                    with(pager) { updateCurrentPage(index) }
                    animate(0f, 1f, animationSpec = Motion.ease(Motion.Card)) { v, _ -> visibility = v }
                }
            }
        } finally {
            blend = false
            visibility = 1f
        }
    }
    LaunchedEffect(pager, values) {
        // Даже если жест прервал переход и вернул старую страницу, синхронизируем вкладку.
        snapshotFlow { if (pager.isScrollInProgress) null else pager.settledPage }.drop(1).collect { page ->
            if (page == null) return@collect
            val value = values.getOrNull(page) ?: return@collect
            if (currentTab != value) {
                committed.intValue = page
                currentSelect(value)
            }
        }
    }
    val normal = PagerDefaults.flingBehavior(
        state = pager,
        pagerSnapDistance = remember { PagerSnapDistance.atMost(1) },
        snapAnimationSpec = Motion.ease(if (animated) Motion.Control else 0),
    )
    HorizontalPager(
        state = pager,
        modifier = modifier.fillMaxSize().pointerInput(swipes) {
            if (swipeEnabled) awaitEachGesture {
                // Только наблюдаем касание. Направление и скорость определяет HorizontalPager.
                awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                swipes.begin(pager.currentPage + pager.currentPageOffsetFraction)
            }
        },
        key = { values[it] },
        beyondViewportPageCount = preload,
        userScrollEnabled = swipeEnabled,
        verticalAlignment = Alignment.Top,
        flingBehavior = remember(swipes, normal, animated) { SectionFling(pager, swipes, normal, animated) },
    ) { page ->
        val value = values[page]
        val transition = if (!animated) Modifier else Modifier.graphicsLayer {
            // Читаем смещение только при отрисовке, не пересобирая содержимое.
            val offset = page - pager.currentPage - pager.currentPageOffsetFraction
            val distance = abs(offset).coerceAtMost(1f)
            if (blend) {
                val sign = if (rtl) -1f else 1f
                translationX = sign * pageCompensation(offset) * size.width
                alpha = 1f - distance
            } else {
                translationX = 0f
                alpha = visibility * (1f - .16f * distance)
            }
        }
        Column(Modifier.fillMaxSize().then(transition).then(pageModifier(value))) {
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
