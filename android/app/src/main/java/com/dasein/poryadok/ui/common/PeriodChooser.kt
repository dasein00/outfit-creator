package com.dasein.poryadok.ui.common

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.dasein.poryadok.logic.Dates
import com.dasein.poryadok.logic.PeriodRange

/** Выбранный период графика: 7/14/30/90 последних дней или свои даты. Запоминается между заходами. */
class PeriodState(private val ctx: android.content.Context, private val key: String, val today: Long, defaultKind: Int) {
    var kind by mutableIntStateOf(UiState.str(ctx, "period_${key}_kind", defaultKind.toString()).toIntOrNull() ?: defaultKind)
    var from by mutableLongStateOf(UiState.str(ctx, "period_${key}_from", "").toLongOrNull() ?: (today - 29))
    var to by mutableLongStateOf(UiState.str(ctx, "period_${key}_to", "").toLongOrNull() ?: today)
    val days: List<Long> get() = PeriodRange.days(kind, from, to, today)
    fun save() {
        UiState.setStr(ctx, "period_${key}_kind", kind.toString())
        UiState.setStr(ctx, "period_${key}_from", from.toString())
        UiState.setStr(ctx, "period_${key}_to", to.toString())
    }
}

@Composable
fun rememberPeriod(key: String, defaultKind: Int): PeriodState {
    val ctx = LocalContext.current
    val today = Dates.today()
    return remember(key, today) { PeriodState(ctx, key, today, defaultKind) }
}

/** Кнопки периода («7 дн … 90 дн, Свои») и, для своих дат, поля «С» и «По» с календарём. */
@Composable
fun PeriodChooser(p: PeriodState, modifier: Modifier = Modifier) {
    var pick by remember { mutableStateOf(0) }
    Segments(
        listOf(7 to "7 дн", 14 to "14 дн", 30 to "30 дн", 90 to "90 дн", 0 to "Свои"), p.kind,
        { p.kind = it; p.save() }, modifier,
    )
    if (p.kind == 0) Row(Modifier.fillMaxWidth().padding(top = 8.dp)) {
        OutlinedButton(onClick = { pick = 1 }, modifier = Modifier.weight(1f)) { Text(btnLabel("С ${Dates.full(p.from)}")) }
        androidx.compose.foundation.layout.Spacer(Modifier.width(8.dp))
        OutlinedButton(onClick = { pick = 2 }, modifier = Modifier.weight(1f)) { Text(btnLabel("По ${Dates.full(p.to)}")) }
    }
    if (pick != 0) DatePickDialog(if (pick == 1) p.from else p.to, { pick = 0 }, { d ->
        if (d != null) {
            val v = minOf(d, p.today)
            if (pick == 1) { p.from = v; if (p.to < v) p.to = v } else { p.to = v; if (p.from > v) p.from = v }
            p.save()
        }
    }, allowClear = false)
}
