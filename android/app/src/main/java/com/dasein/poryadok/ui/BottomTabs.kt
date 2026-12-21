package com.dasein.poryadok.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.*
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*
import com.dasein.poryadok.ui.common.*
import com.dasein.poryadok.ui.theme.Halloween
import com.dasein.poryadok.ui.theme.Holiday
import com.dasein.poryadok.ui.theme.LocalExtra
import com.dasein.poryadok.ui.theme.OnBackground

@Composable
internal fun BottomTabs(
    tabs: List<Tab>, selectedIndex: Int, thumb: Boolean, modifier: Modifier = Modifier,
    onSelect: (Int) -> Unit, onEdit: (Int) -> Unit,
) {
    val index = selectedIndex.coerceIn(tabs.indices)
    CompositionLocalProvider(LocalIconEditable provides false) {
        if (thumb) {
            ThumbTabs(tabs, index, modifier, onSelect, onEdit)
        } else {
            val spooky = Halloween.active
            val festive = Holiday.active || spooky
            val colors = if (spooky) listOf(Color(0xFF4A2A6E), Color(0xFF2A1838), Color(0xFF140B1E))
                else listOf(Color(0xFF9A1E31), Color(0xFF6A1020), Color(0xFF3A0711))
            Row(modifier.fillMaxWidth().let { if (festive) it.background(Brush.verticalGradient(colors)) else it }
                .padding(horizontal = 4.dp).height(54.dp).tabTrack(index, tabs.size,
                    if (festive) Color.White.copy(.14f) else MaterialTheme.colorScheme.primaryContainer),
                verticalAlignment = Alignment.CenterVertically) {
                OnBackground(if (festive) colors[1] else Color.Unspecified) {
                    tabs.forEachIndexed { i, t ->
                        TabButton(t, i == index, { onSelect(i) }, { onEdit(i) })
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ThumbTabs(tabs: List<Tab>, index: Int, modifier: Modifier, onSelect: (Int) -> Unit, onEdit: (Int) -> Unit) {
    val motion = LocalMotion.current
    @Composable fun edge(k: Float) = if (motion)
        animateFloatAsState(index + .5f, spring(.87f, k, .001f), label = "Вкладка")
        else rememberUpdatedState(index + .5f)
    val front = edge(680f)
    val back = edge(265f)
    val dark = LocalExtra.current.dark
    val theme = MaterialTheme.colorScheme
    val paper = LocalExtra.current.cardHigh.copy(alpha = .94f).compositeOver(theme.background)
    val ink = com.dasein.poryadok.ui.theme.Look.readable(theme.onSurface, paper, 7f)
    val edge = if (dark) Color.White else ink
    val sheen = Brush.verticalGradient(listOf(
        lerp(paper, Color.White, if (dark) .045f else .32f).copy(.98f), paper.copy(.97f)))
    fun DrawScope.pill(color: Color, blend: BlendMode) {
        val step = size.width / tabs.size
        val span = markSpan(front.value * step, back.value * step, minOf(step, 78.dp.toPx()), size.width)
        val x = if (layoutDirection == LayoutDirection.Ltr) span.x else size.width - span.y
        drawRoundRect(color, Offset(x, 0f), Size(span.y - span.x, size.height),
            CornerRadius(size.height / 2f), blendMode = blend)
    }
    Box(modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp), contentAlignment = Alignment.Center) {
        Box(Modifier.widthIn(max = (tabs.size * 86 + 10).dp).fillMaxWidth()
            .shadow(12.dp, CircleShape, ambientColor = Color.Black.copy(.35f), spotColor = Color.Black.copy(.5f))
            .background(sheen).border(1.dp, edge.copy(if (dark) .15f else .085f), CircleShape)
            .padding(5.dp).drawBehind { pill(ink, BlendMode.SrcOver) }) {
            // Отдельный слой меняет тон только в пределах движущейся плашки, включая края букв.
            val paint = remember { Paint() }
            Row(Modifier.fillMaxWidth().drawWithContent {
                val canvas = drawContext.canvas
                canvas.saveLayer(Rect(Offset.Zero, size), paint)
                try {
                    drawContent()
                    drawRect(lerp(paper, ink, .76f), blendMode = BlendMode.SrcIn)
                    pill(paper, BlendMode.SrcAtop)
                } finally {
                    canvas.restore()
                }
            }) {
                tabs.forEachIndexed { i, tab ->
                    val look = rememberSection(tab.route, tab.label, tab.icon)
                    Column(Modifier.weight(1f).height(52.dp).clip(CircleShape)
                        .semantics { selected = i == index }
                        .combinedClickable(role = Role.Tab, onClick = { onSelect(i) }, onLongClick = if (com.dasein.poryadok.data.UiTexts.editorMode.value) ({ onEdit(i) }) else null,
                            onLongClickLabel = "Изменить раздел").padding(horizontal = 2.dp, vertical = 4.dp),
                        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                        Glyph(look.icon, 22.dp, badge = false)
                        Spacer(Modifier.height(2.dp))
                        FitText(look.name, Modifier.fillMaxWidth(), fontSize = 10.5.sp, minFontSize = 8.sp,
                            fontWeight = if (i == index) FontWeight.SemiBold else FontWeight.Medium, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                    }
                }
            }
        }
    }
}

@Composable
internal fun BarEditor(thumb: Boolean, setStyle: (Boolean) -> Unit, beforeChange: () -> Unit) {
    val tabs by NavTabs.state
    var index by rememberSaveable { mutableIntStateOf(1) }
    var edit by remember { mutableIntStateOf(-1) }
    var adding by remember { mutableStateOf(false) }
    val dim = LocalExtra.current.dim
    SectionTitle("Вид панели")
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Pill("Классическая", !thumb) { setStyle(false) }
        Pill("Капсула", thumb) { setStyle(true) }
    }
    Gap(12.dp)
    BottomTabs(tabs, index, thumb, onSelect = { index = it }, onEdit = { edit = it })
    Gap(8.dp)
    Text("Нажмите вкладку для просмотра. При прокрутке вниз панель скрывается, при прокрутке вверх возвращается.",
        fontSize = 13.sp, color = dim)
    SectionTitle("Разделы")
    Tile(padding = 10.dp, caps = false) {
        tabs.forEachIndexed { i, tab ->
            val look = rememberSection(tab.route, tab.label, tab.icon)
            Row(Modifier.fillMaxWidth().clickable { edit = i }.heightIn(min = 48.dp).padding(horizontal = 6.dp),
                verticalAlignment = Alignment.CenterVertically) {
                Glyph(look.icon, 22.dp, badge = false)
                HGap(10.dp)
                Text(look.name, Modifier.weight(1f), fontSize = 14.sp)
                Text("Изменить  ›", color = dim, fontSize = 12.sp)
            }
        }
    }
    Gap(8.dp)
    Text("«Главное» и «Ещё» закреплены. Чтобы поменять вкладки местами, выберите раздел, который уже есть на панели.",
        fontSize = 13.sp, color = dim)
    if (tabs.size < NavTabs.DEFAULT.size) TextButton(onClick = { adding = true }) { Text(btnLabel("+ Вкладка")) }
    if (adding) TabMenu(null, tabs.lastIndex, tabs.last(), beforeChange, adding = true) { adding = false }
    if (!NavTabs.isDefault) TextButton(onClick = { beforeChange(); NavTabs.reset() }) {
        Text(btnLabel("Вернуть исходные разделы"))
    }
    if (edit in tabs.indices) TabMenu(null, edit, tabs[edit], beforeChange) { edit = -1 }
    Gap(24.dp)
}
