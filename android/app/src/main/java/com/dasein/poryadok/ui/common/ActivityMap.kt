package com.dasein.poryadok.ui.common

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dasein.poryadok.logic.Dates
import com.dasein.poryadok.ui.theme.LocalExtra
import java.time.LocalDate

/** A missing observation stays blank, independently of zero-valued observations. */
@Composable
internal fun ActivityMap(
    days: List<Long>, values: List<Number?>, stats: List<Pair<String, String>>,
    legend: String, tint: Color, detail: (Int) -> String,
) {
    val extra = LocalExtra.current
    val scheme = MaterialTheme.colorScheme
    val numbers = values.map { it?.toDouble() }
    val valid = numbers.filterNotNull()
    val low = minOf(valid.minOrNull() ?: 0.0, 0.0)
    val high = valid.maxOrNull() ?: 0.0
    var picked by rememberSaveable(days.first(), days.last()) { mutableLongStateOf(Long.MIN_VALUE) }
    Tile {
        stats.chunked(2).forEach { pair ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                pair.forEach { (label, amount) ->
                    Column(Modifier.weight(1f)) {
                        Text(label, color = extra.dim, fontSize = 12.sp)
                        Text(amount, fontWeight = FontWeight.Bold, fontSize = 18.sp)
                    }
                }
            }
            Gap(10.dp)
        }
        Text(legend, color = extra.dim, fontSize = 12.sp)
        if (days.size <= 31 && valid.isNotEmpty()) {
            Gap(10.dp)
            val offset = LocalDate.ofEpochDay(days.first()).dayOfWeek.value - 1
            Row(Modifier.fillMaxWidth()) {
                listOf("Пн","Вт","Ср","Чт","Пт","Сб","Вс").forEach {
                    Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                        Text(it, color = extra.dim, fontSize = 11.sp)
                    }
                }
            }
            val selectedIndex = days.indexOf(picked).takeIf { it >= 0 && numbers[it] != null }
                ?: numbers.indexOfLast { it != null }
            repeat((days.size + offset + 6) / 7) { week ->
                Row(Modifier.fillMaxWidth()) {
                    repeat(7) { col ->
                        val i = week * 7 + col - offset
                        val value = numbers.getOrNull(i)
                        val shape = RoundedCornerShape(9.dp)
                        val active = i == selectedIndex
                        val intensity = if (value == null) 0f else if (high == low) .18f
                            else .12f + .88f * ((value - low) / (high - low)).toFloat()
                        val fill = lerp(extra.card, tint, intensity)
                        Box(Modifier.weight(1f).padding(2.dp).heightIn(min = 34.dp).clip(shape)
                            .background(fill)
                            .then(if (active) Modifier.border(2.dp, scheme.onSurface, shape) else Modifier)
                            .then(if (value == null) Modifier else Modifier.semantics {
                                selected = active
                                contentDescription = Dates.full(days[i]) + ", " + detail(i)
                            }.clickable { picked = days[i] }), contentAlignment = Alignment.Center) {
                            if (i in days.indices) Text(LocalDate.ofEpochDay(days[i]).dayOfMonth.toString(),
                                fontWeight = FontWeight.SemiBold, fontSize = 12.sp,
                                color = if (value == null) extra.dim else if (fill.luminance() > .18f) Color.Black else Color.White)
                        }
                    }
                }
            }
            Gap(8.dp)
            Text(Dates.short(days[selectedIndex]) + " · " + detail(selectedIndex), fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
        }
    }
}
