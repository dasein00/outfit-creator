@file:OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)

package com.dasein.poryadok.ui.recipes

import android.widget.Toast
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.layout.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavHostController
import com.dasein.poryadok.Graph
import com.dasein.poryadok.data.*
import com.dasein.poryadok.logic.Cooking
import com.dasein.poryadok.logic.Dates
import com.dasein.poryadok.logic.Fridge
import com.dasein.poryadok.ui.Routes
import com.dasein.poryadok.ui.common.*
import com.dasein.poryadok.ui.theme.LocalExtra
import kotlinx.coroutines.launch



@Composable
internal fun ColdShelves(
    stock: List<StockItem>, selected: Set<Long>, today: Long, editMode: Boolean,
    onAdd: (Int) -> Unit, onEdit: (StockItem) -> Unit, onPick: (StockItem) -> Unit,
) {
    val dark = LocalExtra.current.dark
    val ink = if (dark) Color(0xFFEAF7FF) else Color(0xFF173344)
    val rail = if (dark) Color(0xFF6D8493) else Color(0xFFA1B7C4)
    val wall = if (dark) Color(0xFF243542) else Color(0xFFE5F0F5)
    val glow = if (dark) Color(0xFF3B5867) else Color(0xFFF9FCFD)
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
            Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                repeat(7) { Box(Modifier.size(3.dp,12.dp).clip(RoundedCornerShape(2.dp)).background(ink.copy(.25f))) }
            }
            Box(Modifier.fillMaxWidth(.56f).height(7.dp).clip(RoundedCornerShape(7.dp))
                .background(Brush.verticalGradient(listOf(Color(0xFFA6DAED),Color.White,Color(0xFFE1FAFF)))))
            Text("${stock.size} поз.",fontSize=11.sp,fontWeight=FontWeight.Medium,color=ink)
        }
        Kitchen.shelves.forEachIndexed { index, title ->
            val rows = stock.filter { it.shelf == index }
            val slots: List<StockItem?> = rows + List(if (rows.isEmpty()) 4 else (4 - rows.size % 4) % 4) { null }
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
                slots.chunked(4).forEach { row ->
                    Row(Modifier.fillMaxWidth().padding(horizontal=10.dp),horizontalArrangement=Arrangement.spacedBy(4.dp)) {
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
                                            GroceryArt(item.name,Modifier.size(46.dp).graphicsLayer { scaleX=scale;scaleY=scale })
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
                    Canvas(Modifier.fillMaxWidth().height(12.dp)) {
                        val h=size.height
                        val w=size.width
                        val deck=Path().apply { moveTo(w*.055f,0f); lineTo(w*.945f,0f);lineTo(w,h*.5f);lineTo(0f,h*.5f);close() }
                        drawPath(deck,Brush.verticalGradient(listOf(rail.copy(.56f),glow)))
                        drawRect(Brush.verticalGradient(listOf(Color.White.copy(.91f),rail,glow,rail),h*.46f,h*.86f),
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
