package com.dasein.poryadok.ui.health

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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavHostController
import com.dasein.poryadok.Graph
import com.dasein.poryadok.logic.Dates
import com.dasein.poryadok.logic.Energy
import com.dasein.poryadok.ui.common.Bar
import com.dasein.poryadok.ui.common.BarChart
import com.dasein.poryadok.ui.common.Donut
import com.dasein.poryadok.ui.common.FitText
import com.dasein.poryadok.ui.common.Gap
import com.dasein.poryadok.ui.common.Glyphs
import com.dasein.poryadok.ui.common.Screen
import com.dasein.poryadok.ui.common.SectionTitle
import com.dasein.poryadok.ui.common.Segments
import com.dasein.poryadok.ui.common.Text
import com.dasein.poryadok.ui.common.Tile
import com.dasein.poryadok.ui.common.btnLabel
import com.dasein.poryadok.ui.common.observe
import com.dasein.poryadok.ui.theme.LocalExtra
import com.dasein.poryadok.ui.theme.Palette
import kotlinx.coroutines.flow.map

/** Из чего сложились сожжённые калории за день: покой, шаги и активность, силовые, кардио, прочее. */
private data class Split(val rest: Int, val steps: Int, val strength: Int, val cardio: Int, val other: Int) {
    val total get() = rest + steps + strength + cardio + other
    operator fun plus(o: Split) = Split(rest + o.rest, steps + o.steps, strength + o.strength, cardio + o.cardio, other + o.other)
}

private val STRENGTH = setOf("Силовая", "Турник")
private val OTHER = setOf("Йога", "Растяжка", "Другое")

/** Метаболизм: сколько организм сжигает на жизнедеятельность (покой), на шаги и на силовые и кардио тренировки. */
@Composable
fun MetabolismScreen(nav: NavHostController) {
    val extra = LocalExtra.current
    val dao = Graph.dao
    val logs by observe(emptyList()) { dao.dayLogs() }
    val weights by observe(emptyList()) { dao.weights() }
    val workouts by observe(emptyList()) { dao.workouts() }
    val energy by observe(emptyList()) { Graph.extra.dayEnergy() }
    val profile by observe(null) { dao.profile() }
    val bmr by observe(null) { Graph.extra.lastBmrFlow() }
    val pace by observe(4.8) { Graph.prefs.settings.map { it.walkPace } }
    var week by rememberSaveable { mutableStateOf(false) }

    val today = Dates.today()
    val kg = weights.lastOrNull()?.kg ?: profile?.startWeight ?: 70.0
    val restDay = profile?.let { Energy.restDay(bmr, it.male, it.heightCm, it.age, kg) } ?: 0.0
    fun split(day: Long): Split {
        val ws = workouts.filter { it.day == day }
        fun sum(f: (String) -> Boolean) = ws.filter { f(Glyphs.stripEmoji(it.type)) }.sumOf { it.kcal }
        val strength = sum { it in STRENGTH }
        val other = sum { it in OTHER }
        val cardio = ws.sumOf { it.kcal } - strength - other
        val b = Energy.burned(
            logs.firstOrNull { it.day == day }?.steps ?: 0, kg, ws.sumOf { it.kcal }, energy.firstOrNull { it.day == day }?.activeKcal,
            profile?.heightCm, pace, restDay, if (day == today) Energy.dayFractionNow() else 1.0,
        )
        return Split(b.rest, b.activity, strength, cardio, other)
    }
    val period = com.dasein.poryadok.ui.common.rememberPeriod("metabolism", 7)
    val days = period.days
    val perDay = days.map { split(it) }
    val shown = if (week) perDay.reduce { a, b -> a + b } else perDay.last()

    val parts = listOf(
        Triple("Базовый обмен", shown.rest, Palette.item(0)),
        Triple("Ходьба и бытовая активность", shown.steps, Palette.item(2)),
        Triple("Силовые тренировки", shown.strength, Palette.item(4)),
        Triple("Кардионагрузки", shown.cardio, Palette.item(6)),
        Triple("Йога, растяжка и прочее", shown.other, Palette.item(8)),
    ).filter { it.second > 0 || it.first == "Базовый обмен" }

    Screen("Метаболизм", onBack = { nav.popBackStack() }) { pad ->
        Column(Modifier.padding(pad).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp)) {
            Segments(listOf(false to "Сегодня", true to "За период"), week, { week = it })
            Gap(12.dp)
            Tile {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Donut(parts.map { it.second.toFloat().coerceAtLeast(0.0001f) to it.third }) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            FitText("${shown.total}", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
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
                    if (week) "За выбранный период (${days.size} дн.), включая сегодняшний неполный." else "Базовый обмен учитывается по мере прошедшего времени: за сутки он составит ${restDay.toInt()} ккал.",
                    fontSize = 12.sp, color = extra.dim, modifier = Modifier.padding(top = 6.dp),
                )
            }
            SectionTitle("Сожжено по дням")
            Tile {
                com.dasein.poryadok.ui.common.PeriodChooser(period)
                Gap(8.dp)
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
                        "Энергозатраты на ходьбу рассчитываются по числу шагов и темпу (или берутся из Health Connect, если часы насчитали больше). " +
                        "Тренировочные затраты — калории из журнала тренировок: к силовым относятся «Силовая» и «Турник», остальные виды — к кардионагрузкам, а йога и растяжка учитываются отдельно.",
                    fontSize = 13.sp, color = extra.dim,
                )
            }
            Gap(24.dp)
        }
    }
}
