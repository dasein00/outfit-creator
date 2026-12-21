@file:OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)

package com.dasein.poryadok.ui.recipes

import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.drawscope.Stroke
import kotlin.random.Random
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dasein.poryadok.data.*
import com.dasein.poryadok.logic.Cooking
import com.dasein.poryadok.ui.common.*
import com.dasein.poryadok.ui.theme.LocalExtra

@Composable
internal fun ColdShelves(
    stock: List<StockItem>, selected: Set<Long>, today: Long, editMode: Boolean,
    onAdd: (Int, Int) -> Unit, onEdit: (StockItem) -> Unit, onPick: (StockItem) -> Unit,
    products: List<FoodProduct> = emptyList(), drag: ShelfDrag? = null,
) {
    val groups = remember(stock) { stock.groupBy {
        val shelf = it.shelf.takeIf { index -> index in Kitchen.shelves.indices } ?: 3
        when {
            shelf >= Kitchen.FREEZER -> Kitchen.FREEZER
            shelf >= Kitchen.CABINET -> Kitchen.CABINET
            else -> 0
        }
    } }
    listOf(0, Kitchen.FREEZER, Kitchen.CABINET).forEach { unit ->
        if (unit != 0) Gap(if (unit == Kitchen.FREEZER) 5.dp else 16.dp)
        ShelfUnit(groups[unit].orEmpty(), selected, today, editMode, onAdd, onEdit, onPick, products, unit, drag)
    }
}

@Composable
private fun FrostMark(ink: Color) {
    Canvas(Modifier.size(24.dp)) {
        val r = size.minDimension * .45f
        repeat(6) { i ->
            val theta = i * Math.PI / 3
            val v = Offset(kotlin.math.sin(theta).toFloat(), kotlin.math.cos(theta).toFloat())
            val branch = Offset(v.y, -v.x) * (.21f * r)
            fun line(a: Offset, b: Offset) = drawLine(ink,a,b,1.55.dp.toPx(), StrokeCap.Round)
            line(center, center + v * r)
            val elbow = center + v * (r * .54f)
            line(elbow, center + v * (r * .77f) + branch)
            line(elbow, center + v * (r * .77f) - branch)
        }
    }
}

@Composable
private fun ShelfUnit(
    stock: List<StockItem>, selected: Set<Long>, today: Long, editMode: Boolean,
    onAdd: (Int, Int) -> Unit, onEdit: (StockItem) -> Unit, onPick: (StockItem) -> Unit,
    products: List<FoodProduct>, unit: Int, drag: ShelfDrag?,
) {
    val cabinet = unit == Kitchen.CABINET
    val freezer = unit == Kitchen.FREEZER
    val range = when {
        freezer -> Kitchen.FREEZER..Kitchen.shelves.lastIndex
        cabinet -> Kitchen.CABINET until Kitchen.FREEZER
        else -> 0 until Kitchen.CABINET
    }
    val columns = Kitchen.SLOTS
    val scaleFactor = LocalConfiguration.current.fontScale
    val dark = LocalExtra.current.dark
    val ink = if (freezer) (if (dark) Color(0xFFECFAFF) else Color(0xFF103858))
        else if (cabinet) (if (dark) Color(0xFFFFEFDA) else Color(0xFF432C19))
        else if (dark) Color(0xFFEAF7FF) else Color(0xFF173344)
    val rail = if (freezer) (if (dark) Color(0xFF4898CB) else Color(0xFF6EAEDE))
        else if (cabinet) (if (dark) Color(0xFF815E43) else Color(0xFFC79462))
        else if (dark) Color(0xFF6D8493) else Color(0xFFA1B7C4)
    val wall = if (freezer) (if (dark) Color(0xFF102C49) else Color(0xFFC8E7FF))
        else if (cabinet) (if (dark) Color(0xFF38281F) else Color(0xFFF0D8B9))
        else if (dark) Color(0xFF243542) else Color(0xFFE5F0F5)
    val glow = if (freezer) (if (dark) Color(0xFF275A83) else Color(0xFFF4FDFF))
        else if (cabinet) (if (dark) Color(0xFF684831) else Color(0xFFFFF1D9))
        else if (dark) Color(0xFF3B5867) else Color(0xFFF9FCFD)
    val rim = Brush.horizontalGradient(listOf(rail,glow,rail,wall,glow,rail))
    val shell = RoundedCornerShape(24.dp)
    Column(Modifier.fillMaxWidth().clip(shell).background(rim).padding(5.dp)
        .clip(RoundedCornerShape(20.dp)).background(wall)
        .drawBehind {
            drawRect(Brush.horizontalGradient(0f to Color.Black.copy(.23f), .04f to rail.copy(.22f),
                .09f to Color.Transparent,.91f to Color.Transparent,.96f to rail.copy(.22f),1f to Color.Black.copy(.23f)))
            drawRect(Brush.verticalGradient(listOf(Color.Black.copy(.14f),Color.Transparent),endY=18.dp.toPx()))
        }) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp,vertical = 11.dp),
            verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.SpaceBetween) {
            if (freezer) Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FrostMark(ink)
                Text("Морозильник", fontWeight = FontWeight.SemiBold, fontSize = 16.sp, color = ink)
            }
            else if (cabinet) Text("Шкафчик", fontWeight = FontWeight.SemiBold, fontSize = 16.sp, color = ink)
            else Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                repeat(7) { Box(Modifier.size(3.dp,12.dp).clip(RoundedCornerShape(2.dp)).background(ink.copy(.25f))) }
            }
            if (!cabinet && !freezer) Box(Modifier.fillMaxWidth(.56f).height(7.dp).clip(RoundedCornerShape(7.dp))
                .background(Brush.verticalGradient(listOf(Color(0xFFA6DAED),Color.White,Color(0xFFE1FAFF)))))
            Text("${stock.size} поз.",fontSize=11.sp,fontWeight=FontWeight.Medium,color=ink)
        }
        Kitchen.shelves.forEachIndexed { index, title ->
            if (index !in range) return@forEachIndexed
            val rows = stock.filter { (it.shelf.takeIf { shelf -> shelf in Kitchen.shelves.indices } ?: 3) == index }
            val slots = remember(index, rows) { Kitchen.slots(index, rows) }
            val panel = if (freezer) Modifier.padding(horizontal = 6.dp, vertical = 3.dp)
                .clip(RoundedCornerShape(14.dp)).background(glow.copy(.42f))
                .border(1.dp, Color.White.copy(.42f), RoundedCornerShape(14.dp)) else Modifier
            Column(Modifier.fillMaxWidth().then(panel).drawBehind {
                drawRect(Brush.verticalGradient(listOf(glow,Color.Transparent),endY=62.dp.toPx()))
                drawRect(Brush.horizontalGradient(0f to Color.Black.copy(.12f),.08f to Color.Transparent,
                    .92f to Color.Transparent,1f to Color.Black.copy(.12f)))
            }.then(if (freezer) Modifier.drawerFrost(index, dark) else Modifier)) {
                Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(title, Modifier.weight(1f).padding(top=6.dp,bottom=3.dp),color=ink.copy(.8f),
                        fontWeight=FontWeight.Medium,fontSize=11.sp)
                    if (slots.size == rows.size) {
                        Text("+ Ещё",Modifier.clip(RoundedCornerShape(8.dp)).clickable { onAdd(index, slots.size) }
                            .padding(horizontal=10.dp, vertical=8.dp), color=ink, fontWeight=FontWeight.SemiBold,fontSize=13.sp)
                    }
                }
                slots.chunked(columns).forEachIndexed { rowIndex, row ->
                    BoxWithConstraints(Modifier.fillMaxWidth()) {
                        val rowWidth = maxOf(maxWidth, (columns * maxOf(54f, 50f * scaleFactor) + 24f).dp)
                        Row(Modifier.horizontalScroll(rememberScrollState()).width(rowWidth)
                            .padding(horizontal=8.dp), horizontalArrangement=Arrangement.spacedBy(2.dp)) {
                            row.forEachIndexed { column, item ->
                                val place = ShelfPlace(index, rowIndex * columns + column)
                                DisposableEffect(drag, place) { onDispose { drag?.forget(place) } }
                                val highlighted = drag?.target == place
                                Box(Modifier.weight(1f).onGloballyPositioned { drag?.register(place, it, item) }
                                    .graphicsLayer { alpha = if (item != null && drag?.lifted?.id == item.id) .34f else 1f }
                                    .background(if (highlighted) ink.copy(.18f) else Color.Transparent, RoundedCornerShape(12.dp)),
                                    contentAlignment=Alignment.Center) {
                                    if (item == null) {
                                        Box(Modifier.fillMaxWidth().height(83.dp).semantics { contentDescription = "Добавить на полку «$title»" }
                                            .clip(RoundedCornerShape(10.dp)).clickable { onAdd(index, place.index) },contentAlignment=Alignment.Center) {
                                            Box(Modifier.size(32.dp).clip(RoundedCornerShape(11.dp)).background(ink.copy(.055f))
                                                .border(1.dp,ink.copy(.12f),RoundedCornerShape(11.dp)),contentAlignment=Alignment.Center) {
                                                Text("+",fontSize=19.sp,color=ink.copy(.64f))
                                            }
                                        }
                                    } else key(item.id) {
                                        val mark = item.id in selected
                                        val expired = item.expired(today)
                                        val focus = if (dark) Color(0xFF99F0D8) else Color(0xFF006D58)
                                        val edge = if(expired) (if(dark) Color(0xFFFFAD92) else Color(0xFF9C321F)) else focus
                                        val scale by animateFloatAsState(if (mark) 1.12f else 1f,
                                            if(LocalMotion.current) spring(.64f,550f) else snap(),label="С полки")
                                        val label = when {
                                            expired -> "Истёк срок"
                                            item.expires == today -> "До сегодня"
                                            item.expires == today+1 -> "До завтра"
                                            item.amount > 0 -> "${Cooking.amount(item.amount)} ${item.unit}".trim()
                                            else -> "В наличии"
                                        }
                                        Column(Modifier.fillMaxWidth().heightIn(min=83.dp).clip(RoundedCornerShape(12.dp))
                                            .background(if(mark) focus.copy(.13f) else Color.Transparent)
                                            .border(1.dp, if(mark || expired) edge.copy(.66f) else Color.Transparent, RoundedCornerShape(12.dp))
                                            .semantics {
                                                this.selected = mark
                                                contentDescription = "${item.name}, $label"
                                                onLongClick("Изменить") { onEdit(item); true }
                                            }
                                            .clickable(
                                                onClickLabel=if(editMode || expired) "Изменить" else "Выбрать для блюда",
                                                onClick = { if(editMode || expired) onEdit(item) else onPick(item) })
                                            .padding(horizontal=3.dp,vertical=3.dp),
                                            horizontalAlignment=Alignment.CenterHorizontally) {
                                            Box(Modifier.fillMaxWidth().height(46.dp),contentAlignment=Alignment.Center) {
                                                GroceryArt(item.name,Modifier.size(46.dp).graphicsLayer { scaleX=scale;scaleY=scale }, products.iconFor(item.name))
                                                if(mark || editMode) Box(Modifier.align(Alignment.TopEnd).size(17.dp)
                                                    .clip(RoundedCornerShape(10.dp)).background(edge),contentAlignment=Alignment.Center) {
                                                    Text(if (editMode) "⋯" else "✓", fontSize=11.sp,
                                                        fontWeight=FontWeight.Bold,color=wall)
                                                }
                                            }
                                            Text(item.name, color=ink, fontSize=11.sp, lineHeight=13.sp, fontWeight=FontWeight.SemiBold,
                                                maxLines=2,overflow=TextOverflow.Ellipsis,
                                                textAlign=androidx.compose.ui.text.style.TextAlign.Center)
                                            FitText(label,Modifier.fillMaxWidth(),color=if (expired) edge else ink.copy(.78f),
                                                fontSize=10.sp,textAlign=androidx.compose.ui.text.style.TextAlign.Center)
                                        }
                                    }
                                }
                            }
                        }
                    }
                    if (freezer) {
                        Box(Modifier.fillMaxWidth().height(15.dp)
                            .background(Brush.verticalGradient(listOf(Color.White.copy(.06f),rail.copy(.36f),glow))),
                            contentAlignment = Alignment.Center) {
                            Box(Modifier.fillMaxWidth(.26f).height(4.dp).clip(RoundedCornerShape(3.dp))
                                .background(ink.copy(.34f)))
                        }
                    } else Canvas(Modifier.fillMaxWidth().height(12.dp)) {
                        val h=size.height
                        val w=size.width
                        val deck=Path().apply { moveTo(w*.055f,0f); lineTo(w*.945f,0f);lineTo(w,h*.5f);lineTo(0f,h*.5f);close() }
                        drawPath(deck,Brush.verticalGradient(listOf(rail.copy(.56f),glow)))
                        if (cabinet) {
                            drawRect(Brush.verticalGradient(listOf(rail,wall,rail),h*.45f,h*.90f),
                                Offset(0f,h*.45f),Size(w,h*.45f))
                            drawLine(ink.copy(.13f),Offset(0f,.68f*h),Offset(w,.68f*h),.6.dp.toPx())
                        } else drawRect(Brush.verticalGradient(listOf(Color.White.copy(.91f),rail,glow,rail),h*.46f,h*.86f),
                            Offset(0f,h*.45f),Size(w,h*.44f))
                        drawLine(Color.Black.copy(.22f),Offset(0f,h*.94f),Offset(w,h*.94f),1.dp.toPx())
                    }
                }
            }
        }
        Box(Modifier.fillMaxWidth().height(20.dp).background(Brush.verticalGradient(listOf(rail,glow,wall))),
            contentAlignment=Alignment.Center) {
            Box(Modifier.fillMaxWidth(.32f).height(5.dp).clip(RoundedCornerShape(4.dp)).background(ink.copy(.25f)))
        }
    }
}

/** Иней на стекле. Рисунок неизменен при прокрутке и переносе продуктов. */
private fun Modifier.drawerFrost(index: Int, dark: Boolean) = drawWithCache {
    val rng = Random(index)
    val w = size.width
    val h = size.height
    val dp = 1.dp.toPx()
    val ice = if (dark) Color(0xFFBFEAFF) else Color(0xFF74B8DD)
    val mist = Brush.verticalGradient(listOf(ice.copy(.42f), ice.copy(0f)), endY = 16 * dp)
    val drift = Brush.radialGradient(listOf(ice.copy(.55f), ice.copy(0f)), Offset(w, 0f), 76 * dp)
    val crust = Path().apply {
        moveTo(0f, 0f)
        lineTo(w, 0f)
        var x = w
        while (x > 0) {
            val edge = (1f - (w - x) / (94 * dp)).coerceAtLeast(0f)
            lineTo(x, (1.2f + rng.nextFloat() * 2.4f + edge * (3 + rng.nextFloat() * 8)) * dp)
            x -= (1 + rng.nextFloat() * 3) * dp
        }
        close()
    }
    val crystals = Path()
    val shards = Path()
    fun twig(base: Offset, dir: Offset, length: Float, depth: Int) {
        val ray = dir * length
        val normal = Offset(-dir.y, dir.x)
        val tip = base + ray
        crystals.moveTo(base.x, base.y)
        crystals.lineTo(tip.x, tip.y)
        if (depth == 0) return
        for (i in 1..4) {
            val at = base + ray * (i * .19f)
            for (sign in listOf(-1f, 1f)) {
                twig(at, dir * .55f + normal * (.835f * sign),
                    length * (.41f - i * .052f) * (.8f + rng.nextFloat() * .4f), depth - 1)
            }
        }
    }
    repeat(5) { n ->
        val x = w - (10 + 16 * n + rng.nextFloat() * 9) * dp
        val len = (8 + rng.nextFloat() * 7 + (4 - n) * 3) * dp
        twig(Offset(x, 2 * dp), Offset(-.46f, .89f), len, 2)
        shards.moveTo(x - 3 * dp, 0f)
        shards.lineTo(x - dp, len * .73f)
        shards.lineTo(x + 2 * dp, 0f)
        shards.close()
    }
    repeat(4) { n ->
        twig(Offset(w - dp, (13 + n * 9) * dp), Offset(-.88f, .48f), (13 + rng.nextFloat() * 15) * dp, 2)
        twig(Offset(0f, h - (2 + n * 2) * dp), Offset(.88f, -.47f), (7 + rng.nextFloat() * 9) * dp, 2)
    }
    val grains = List(160) {
        val x = rng.nextFloat() * w
        val y = rng.nextFloat().let { it * it } * (if (x > w * .72f) 48 else 9)
        Offset(x, y * dp)
    }
    val bottom = Brush.verticalGradient(listOf(ice.copy(0f), ice.copy(.35f)), startY = h - 9 * dp, endY = h)
    onDrawBehind {
        drawRect(mist)
        drawRect(drift)
        drawRect(bottom)
        drawPath(crust, Color.White.copy(if (dark) .55f else .88f))
        drawPath(shards, Color.White.copy(.4f))
        drawPath(crystals, ice.copy(.36f), style = Stroke(dp * 1.5f))
        drawPath(crystals, Color.White.copy(if (dark) .73f else .98f), style = Stroke(dp * .62f))
        drawPoints(grains, PointMode.Points, Color.White.copy(.84f), dp * 1.25f, StrokeCap.Round)
    }
}
