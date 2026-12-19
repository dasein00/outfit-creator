package com.dasein.poryadok.ui.health

import com.dasein.poryadok.ui.common.AnimatedNumber
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dasein.poryadok.Graph
import com.dasein.poryadok.data.Settings
import com.dasein.poryadok.logic.Movement
import com.dasein.poryadok.ui.more.HourlyCard
import com.dasein.poryadok.ui.common.HourBand
import androidx.compose.ui.draw.clip
import java.time.LocalDateTime
import com.dasein.poryadok.logic.Dates
import com.dasein.poryadok.logic.Energy
import com.dasein.poryadok.ui.common.Bar
import com.dasein.poryadok.ui.common.BarChart
import com.dasein.poryadok.ui.common.Donut
import com.dasein.poryadok.ui.common.FitText
import com.dasein.poryadok.ui.common.Gap
import com.dasein.poryadok.ui.common.Glyphs
import com.dasein.poryadok.ui.common.SectionTitle
import com.dasein.poryadok.ui.common.Text
import com.dasein.poryadok.ui.common.Tile
import com.dasein.poryadok.ui.common.btnLabel
import com.dasein.poryadok.ui.common.observe
import com.dasein.poryadok.ui.theme.LocalExtra
import com.dasein.poryadok.ui.theme.Palette

/** Из чего сложились сожжённые калории за день: покой, шаги и активность, силовые, кардио, прочее. */
private data class Split(val rest: Int, val steps: Int, val strength: Int, val cardio: Int, val other: Int) {
    val total get() = rest + steps + strength + cardio + other
    operator fun plus(o: Split) = Split(rest + o.rest, steps + o.steps, strength + o.strength, cardio + o.cardio, other + o.other)
}

private val STRENGTH = setOf("Силовая", "Турник")
private val OTHER = setOf("Йога", "Растяжка", "Другое")

private fun partsFor(shown: Split): List<Triple<String, Int, Color>> {
    return listOf(
        Triple("Базовый обмен", shown.rest, Palette.item(0)),
        Triple("Ходьба, бег и другая активность", shown.steps, Palette.item(2)),
        Triple("Силовые тренировки", shown.strength, Palette.item(4)),
        Triple("Кардионагрузки", shown.cardio, Palette.item(6)),
        Triple("Йога, растяжка и прочее", shown.other, Palette.item(8)),
    ).filter { it.second > 0 || it.first == "Базовый обмен" }
}

@Composable
private fun EnergyRing(shown: Split) {
    val extra = LocalExtra.current
    val parts = partsFor(shown)
    Tile {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Donut(parts.filter { it.second > 0 }.map { it.second.toFloat() to it.third }, size = 116.dp) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    AnimatedNumber("${shown.total}") { FitText(it, Modifier.size(width = 66.dp, height = 28.dp), textAlign = androidx.compose.ui.text.style.TextAlign.Center, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold) }
                    Text("ккал", fontSize = 12.sp, color = extra.dim)
                }
            }
            Column(Modifier.weight(1f).padding(start = 14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                parts.forEach { (title, v, c) ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(10.dp).clip(CircleShape).background(c))
                        Text(title, Modifier.weight(1f).padding(start = 6.dp), fontSize = 12.sp, maxLines = 2)
                        Text("$v", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
    }
}

/** Метаболизм: сколько организм сжигает на жизнедеятельность (покой), на шаги и на силовые и кардио тренировки. */
@Composable
internal fun MetabolismScreen(
    settings: Settings, now: LocalDateTime, selectedDay: Long, activity: Map<Long, Movement.Day>, onDay: (Long) -> Unit,
    logs: List<com.dasein.poryadok.data.DayLog>, profile: com.dasein.poryadok.data.BodyProfile?, kg: Double,
) {
    val extra = LocalExtra.current
    val dao = Graph.dao
    val workouts by observe(emptyList()) { dao.workouts() }
    val energy by observe(emptyList()) { Graph.extra.dayEnergy() }
    val bmr by observe(null) { Graph.extra.lastBmrFlow() }
    val fraction = now.toLocalTime().toSecondOfDay() / 86400.0

    val today = now.toLocalDate().toEpochDay()
    val restDay = profile?.let { Energy.restDay(bmr, it.male, it.heightCm, it.age, kg) } ?: 0.0
    fun split(day: Long): Split {
        val ws = workouts.filter { it.day == day }
        fun sum(f: (String) -> Boolean) = ws.filter { f(Glyphs.stripEmoji(it.type)) }.sumOf { it.kcal }
        val strength = sum { it in STRENGTH }
        val other = sum { it in OTHER }
        val cardio = ws.sumOf { it.kcal } - strength - other
        val b = Energy.burned(
            logs.firstOrNull { it.day == day }?.steps ?: 0, kg, ws.sumOf { it.kcal }, energy.firstOrNull { it.day == day }?.activeKcal,
            profile?.heightCm, settings.walkPace, restDay, if (day == today) fraction else 1.0, activity[day],
        )
        return Split(b.rest, b.activity, strength, cardio, other)
    }
    val period = com.dasein.poryadok.ui.common.rememberPeriod("metabolism", 7)
    val days = period.days
    val perDay = days.map { split(it) }
    val shown = perDay.reduce { a, b -> a + b }

    val parts = partsFor(shown)
    val daily = split(selectedDay)
    val elapsed = if (selectedDay == today) fraction else 1.0
    val hourly = Movement.hourly(daily.rest, elapsed, activity.getValue(selectedDay))
    val resting = Movement.hourlyRest(daily.rest, elapsed, hourly)
    val bands = listOf(
        HourBand("Базовый обмен", resting),
        HourBand("Ходьба и бег", hourly.indices.map { hourly[it].toInt() - resting[it] }),
    )
    val unassigned = daily.total - hourly.sum().toInt()

    Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 16.dp)) {
        Gap(8.dp)
        Text("Сожжено · ${Dates.label(selectedDay, today)}", fontWeight = FontWeight.SemiBold)
        Gap(6.dp)
        EnergyRing(daily)
        HourlyCard(today, selectedDay, onDay, bands, "ккал", { i -> "${hourly[i].toInt()} ккал" }) {
            if (unassigned > 0) {
                Text("В итог включено $unassigned ккал без разбивки по часам.", color = extra.dim, fontSize = 12.sp)
            }
        }
        SectionTitle("За период")
        com.dasein.poryadok.ui.common.PeriodChooser(period)
        Gap(12.dp)
        EnergyRing(shown)
        SectionTitle("Куда уходит энергия")
        Tile {
            parts.forEach { (title, v, c) ->
                val share = if (shown.total > 0) v.toFloat() / shown.total else 0f
                Row(Modifier.fillMaxWidth().padding(top = 6.dp)) {
                    Text(title, Modifier.weight(1f), fontSize = 14.sp)
                    Text("$v ккал · ${(share * 100).toInt()} %", fontSize = 13.sp, color = extra.dim)
                }
                Bar(share, c, Modifier.padding(top = 4.dp, bottom = 4.dp))
            }
            Text(
                "За выбранный период (${days.size} дн.). Сегодняшний день неполный: базовый обмен учитывается по мере прошедшего времени, за сутки он составит ${restDay.toInt()} ккал.",
                fontSize = 12.sp, color = extra.dim, modifier = Modifier.padding(top = 6.dp),
            )
        }
        SectionTitle("Сожжено по дням")
        Tile {
            BarChart(
                perDay.map { it.total.toFloat() }, days.map { Dates.short(it) }, Palette.item(0), highlight = days.lastIndex, thin = true,
                target = restDay.toFloat().takeIf { it > 0 },
                format = { "${it.toInt()} ккал" },
                bubble = { i -> val s = perDay[i]; "${Dates.short(days[i])}: ${s.total} ккал\nбазовый обмен ${s.rest}\nходьба ${s.steps} · тренировки ${s.strength + s.cardio + s.other}" },
            )
            Text(btnLabel("Пунктир — ваш базовый обмен за сутки. Два пальца — масштаб, двойное касание — весь период."), fontSize = 12.sp, color = extra.dim, modifier = Modifier.padding(top = 6.dp))
        }
        SectionTitle("Как это считается")
        Tile {
            Text(
                (if (bmr != null) "Базовый обмен — энергия, которую организм тратит в состоянии покоя на дыхание, кровообращение и поддержание температуры тела. Взят из вашего последнего замера на весах: ${restDay.toInt()} ккал в сутки. "
                else "Базовый обмен — энергия, которую организм тратит в состоянии покоя на дыхание, кровообращение и поддержание температуры тела. Рассчитан по росту, возрасту, полу и массе тела (формула Миффлина — Сан-Жеора): ${restDay.toInt()} ккал в сутки. Внесите замер с весов, и значение станет точнее. ") +
                    "Для ходьбы и бега темп оценивается по частоте шагов и росту. Если время шагов неизвестно, используется средний темп. Если Health Connect показывает больший активный расход, разница входит в итог за день. " +
                    "Тренировочные затраты — калории из журнала тренировок: к силовым относятся «Силовая» и «Турник», остальные виды — к кардионагрузкам, а йога и растяжка учитываются отдельно.",
                fontSize = 13.sp, color = extra.dim,
            )
        }
        Gap(24.dp)
    }
}
