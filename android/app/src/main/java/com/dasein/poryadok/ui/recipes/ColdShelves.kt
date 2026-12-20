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
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.platform.LocalConfiguration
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
    onAdd: (Int) -> Unit, onEdit: (StockItem) -> Unit, onPick: (StockItem) -> Unit,
    products: List<FoodProduct> = emptyList(),
) {
    val split = remember(stock) { stock.partition { it.shelf in Kitchen.CABINET..Kitchen.shelves.lastIndex } }
    ShelfUnit(split.second, selected, today, editMode, onAdd, onEdit, onPick, products, cabinet = false)
    Gap(16.dp)
    ShelfUnit(split.first, selected, today, editMode, onAdd, onEdit, onPick, products, cabinet = true)
}

@Composable
private fun ShelfUnit(
    stock: List<StockItem>, selected: Set<Long>, today: Long, editMode: Boolean,
    onAdd: (Int) -> Unit, onEdit: (StockItem) -> Unit, onPick: (StockItem) -> Unit,
    products: List<FoodProduct>, cabinet: Boolean,
) {
    val columns = Kitchen.SLOTS
    val scaleFactor = LocalConfiguration.current.fontScale
    val dark = LocalExtra.current.dark
    val ink = if (cabinet) (if (dark) Color(0xFFFFEFDA) else Color(0xFF432C19))
        else if (dark) Color(0xFFEAF7FF) else Color(0xFF173344)
    val rail = if (cabinet) (if (dark) Color(0xFF815E43) else Color(0xFFC79462))
        else if (dark) Color(0xFF6D8493) else Color(0xFFA1B7C4)
    val wall = if (cabinet) (if (dark) Color(0xFF38281F) else Color(0xFFF0D8B9))
        else if (dark) Color(0xFF243542) else Color(0xFFE5F0F5)
    val glow = if (cabinet) (if (dark) Color(0xFF684831) else Color(0xFFFFF1D9))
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
            if (cabinet) Text("Шкафчик", fontWeight = FontWeight.SemiBold, fontSize = 16.sp, color = ink)
            else Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                repeat(7) { Box(Modifier.size(3.dp,12.dp).clip(RoundedCornerShape(2.dp)).background(ink.copy(.25f))) }
            }
            if (!cabinet) Box(Modifier.fillMaxWidth(.56f).height(7.dp).clip(RoundedCornerShape(7.dp))
                .background(Brush.verticalGradient(listOf(Color(0xFFA6DAED),Color.White,Color(0xFFE1FAFF)))))
            Text("${stock.size} поз.",fontSize=11.sp,fontWeight=FontWeight.Medium,color=ink)
        }
        Kitchen.shelves.forEachIndexed { index, title ->
            if ((index >= Kitchen.CABINET) != cabinet) return@forEachIndexed
            val rows = stock.filter { (it.shelf.takeIf { shelf -> shelf in Kitchen.shelves.indices } ?: 3) == index }
            val emptySlots = Kitchen.capacity(index, rows.size) - rows.size
            val slots: List<StockItem?> = rows + List(emptySlots) { null }
            Column(Modifier.fillMaxWidth().drawBehind {
                drawRect(Brush.verticalGradient(listOf(glow,Color.Transparent),endY=62.dp.toPx()))
                drawRect(Brush.horizontalGradient(0f to Color.Black.copy(.12f),.08f to Color.Transparent,
                    .92f to Color.Transparent,1f to Color.Black.copy(.12f)))
            }) {
                Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(title, Modifier.weight(1f).padding(top=6.dp,bottom=3.dp),color=ink.copy(.8f),
                        fontWeight=FontWeight.Medium,fontSize=11.sp)
                    if (slots.size == rows.size) {
                        Text("+ Ещё",Modifier.clip(RoundedCornerShape(8.dp)).clickable { onAdd(index) }
                            .padding(horizontal=10.dp, vertical=8.dp), color=ink, fontWeight=FontWeight.SemiBold,fontSize=13.sp)
                    }
                }
                slots.chunked(columns).forEach { row ->
                    BoxWithConstraints(Modifier.fillMaxWidth()) {
                        val rowWidth = maxOf(maxWidth, (columns * maxOf(54f, 50f * scaleFactor) + 24f).dp)
                        Row(Modifier.horizontalScroll(rememberScrollState()).width(rowWidth)
                            .padding(horizontal=8.dp), horizontalArrangement=Arrangement.spacedBy(2.dp)) {
                            row.forEach { item ->
                                Box(Modifier.weight(1f),contentAlignment=Alignment.Center) {
                                    if (item == null) {
                                        Box(Modifier.fillMaxWidth().height(83.dp).semantics { contentDescription = "Добавить на полку «$title»" }
                                            .clip(RoundedCornerShape(10.dp)).clickable { onAdd(index) },contentAlignment=Alignment.Center) {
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
                                            .semantics { this.selected = mark; contentDescription = "${item.name}, $label" }
                                            .combinedClickable(
                                                onLongClickLabel = "Изменить", onLongClick = {onEdit(item)},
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
                    Canvas(Modifier.fillMaxWidth().height(12.dp)) {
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
