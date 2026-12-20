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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.layout.*
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavHostController
import com.dasein.poryadok.Graph
import com.dasein.poryadok.data.*
import com.dasein.poryadok.logic.Cooking
import com.dasein.poryadok.ui.Routes
import com.dasein.poryadok.ui.common.*
import com.dasein.poryadok.ui.theme.LocalExtra
import kotlinx.coroutines.launch

private class Flight(val item: ShoppingItem, val start: Offset, val end: Offset) {
    val progress = Animatable(0f)
}

private fun LayoutCoordinates.midpoint() = positionInRoot() + Offset(size.width / 2f, size.height / 2f)

@Composable
private fun Basket(items: List<ShoppingItem>, products: List<FoodProduct>, modifier: Modifier) {
    Box(modifier, contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            drawOval(Color.Black.copy(.14f), Offset(.10f*w,.84f*h), Size(w*.80f,h*.12f))
            drawRoundRect(Color(0xFF77401F),Offset(w*.08f,h*.41f),Size(.84f*w,.40f*h),CornerRadius(w*.09f))
            drawArc(Color(0xFFB88149),180f,180f,false,Offset(.23f*w,.11f*h),Size(.54f*w,.70f*h),
                style=androidx.compose.ui.graphics.drawscope.Stroke(4.dp.toPx(),cap=StrokeCap.Round))
        }
        items.takeLast(3).forEachIndexed { i, item ->
            GroceryArt(item.name, Modifier.fillMaxSize(.49f).graphicsLayer {
                translationX = size.width * (i - 1) * .55f
                translationY = -size.height * if (i == 1) .38f else .24f
                rotationZ = (i-1)*23f
            }, products.iconFor(item.name))
        }
        Canvas(Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            val body = Path().apply {
                moveTo(w*.07f,h*.46f); lineTo(w*.93f,h*.46f)
                lineTo(w*.82f,h*.84f);quadraticTo(w*.80f,h*.91f,w*.72f,h*.91f)
                lineTo(w*.28f,h*.91f);quadraticTo(w*.20f,h*.91f,w*.18f,h*.84f);close()
            }
            drawPath(body, Brush.horizontalGradient(listOf(Color(0xFFB9622B),Color(0xFFF9B962),Color(0xFFCE7230))))
            repeat(5) { i ->
                val x = (.26f + i*.12f)*w
                drawLine(Color(0xFF8F4222).copy(.6f),Offset(x,h*.6f),Offset(x+(.5f*w-x)*.12f,h*.8f),3.dp.toPx(),StrokeCap.Round)
            }
            drawRoundRect(Brush.horizontalGradient(listOf(Color(0xFFE59641),Color(0xFFFFDB99),Color(0xFFE49548))),
                Offset(.035f*w,h*.41f), Size(.93f*w,h*.13f),CornerRadius(4.dp.toPx()))
        }
    }
}

@Composable
fun ShoppingScreen(nav: NavHostController) {
    val items by observe<List<ShoppingItem>?>(null) { Graph.extra.shopping() }
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var edit by remember { mutableStateOf<ShoppingItem?>(null) }
    var generate by remember { mutableStateOf(false) }
    var clear by remember { mutableStateOf(false) }
    val config = LocalConfiguration.current
    val compact = config.screenWidthDp / config.fontScale < 360f
    fun openFridge() {
        if (!nav.popBackStack(Routes.FRIDGE, false)) nav.navigate(Routes.FRIDGE)
    }
    Screen("Покупки", onBack = { nav.popBackStack() }, actions = {
        if (compact) IconAction("ui:salad", "Холодильник") { openFridge() }
        else KitchenAction("Холодильник") { openFridge() }
        if (items.orEmpty().any { it.bought }) IconAction(Ic.trash,"Убрать купленное") { clear = true }
    }) { pad ->
        ShoppingList(items, Modifier.padding(pad), onEdit = { edit = it }, onGenerate = { generate = true },
            onToggle = { item -> io { Kitchen.markBought(item.id, !item.bought) } },
            onOpenFridge = { openFridge() })
    }
    if (clear) AlertDialog(onDismissRequest = { clear = false }, title = { Text("Убрать купленное?") },
        text = { Text("Из списка исчезнут только купленные позиции. Запасы в холодильнике сохранятся.") },
        confirmButton = { TextButton(onClick = { io { Graph.extra.clearBought() }; clear=false }) { Text(btnLabel("Убрать")) } },
        dismissButton = { TextButton(onClick = { clear=false }) { Text(btnLabel("Отмена")) } })
    if (generate) GenerateShoppingDialog({ generate = false }) { from, to, useStock ->
        scope.launch {
            val n = RecipeRepo.shoppingFromMenu(from, to, useStock)
            Toast.makeText(ctx, if (n > 0) "Собрано позиций: $n" else "Нет недостающих продуктов за этот период", Toast.LENGTH_SHORT).show()
        }
    }
    edit?.let { ShoppingItemDialog(it) { edit = null } }
}

@Composable
internal fun ShoppingList(items: List<ShoppingItem>?, modifier: Modifier,
    onEdit: (ShoppingItem) -> Unit, onGenerate: () -> Unit,
    onToggle: (ShoppingItem) -> Unit, onOpenFridge: () -> Unit) {
    val extra = LocalExtra.current
    val motion = LocalMotion.current
    val scope = rememberCoroutineScope()
    val products by observe(emptyList()) { Graph.extra.products() }
    var library by remember { mutableStateOf(false) }
    if (library) ProductPickerDialog(onDismiss = { library = false })
    val flights = remember { mutableStateListOf<Flight>() }
    val bump = remember { Animatable(1f) }
    var basket by remember { mutableStateOf(Offset.Zero) }
    var origin by remember { mutableStateOf(Offset.Zero) }
    val list = items.orEmpty()
    val bought = list.filter { it.bought }
    fun toggle(item: ShoppingItem, source: Offset) {
        val old = flights.firstOrNull { it.item.id == item.id }
        if (old != null) {
            if (!item.bought) return
            flights.remove(old)
        }
        if (motion && !item.bought && basket != Offset.Zero) {
            val f = Flight(item, source - origin, basket - origin)
            flights.add(f)
            scope.launch {
                f.progress.animateTo(1f, tween(490, easing = CubicBezierEasing(.24f,.08f,.52f,1f)))
                if (flights.remove(f)) {
                    bump.snapTo(.86f)
                    bump.animateTo(1f, spring(dampingRatio = .42f, stiffness = 520f))
                }
            }
        }
        onToggle(item)
    }
    Box(modifier.fillMaxSize().onGloballyPositioned { origin = it.positionInRoot() }.clipToBounds()) {
        Column(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
            Tile(padding = 10.dp, caps = false) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Basket(bought.filterNot { b -> flights.any { it.item.id == b.id } }, products,
                        Modifier.size(72.dp).onGloballyPositioned { basket = it.midpoint() }
                            .graphicsLayer { scaleX = 2f-bump.value; scaleY = bump.value; transformOrigin = TransformOrigin(.5f,.94f) })
                    Column(Modifier.weight(1f).padding(start = 12.dp)) {
                        Text(if (bought.isEmpty()) "Корзина пуста" else "В корзине  ${bought.size} из ${list.size}",
                            fontWeight = FontWeight.SemiBold, fontSize = 17.sp)
                        Gap(6.dp)
                        Bar(bought.size.toFloat()/list.size.coerceAtLeast(1),extra.ok,height=5.dp)
                        if (bought.isEmpty()) Text("Нажмите на продукт, чтобы купить",color=extra.dim,fontSize=12.sp,
                            modifier=Modifier.padding(top=6.dp))
                        else {
                            Gap(6.dp)
                            KitchenAction("На полках  ›", onClick = onOpenFridge)
                        }
                    }
                }
            }
            Gap(8.dp)
            @OptIn(ExperimentalLayoutApi::class)
            FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(7.dp, Alignment.CenterHorizontally),
                verticalArrangement = Arrangement.spacedBy(4.dp)) {
                KitchenAction("+ Добавить", halo = true) { onEdit(ShoppingItem(name="")) }
                KitchenAction("По меню", onClick = onGenerate)
                KitchenAction("Ингредиенты") { library = true }
            }
            Gap(4.dp)
            LazyColumn(Modifier.fillMaxWidth().weight(1f),contentPadding=PaddingValues(bottom=46.dp)) {
                if (items == null) return@LazyColumn
                if (list.isEmpty()) item {
                    SectionTitle("Часто покупают")
                    listOf("Молоко","Яйца","Куриное филе","Творог","Помидоры","Яблоки").chunked(3).forEach { group ->
                        Row(Modifier.evenRow(),horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                            group.forEach { name ->
                                Tile(Modifier.weight(1f).evenCell(), onClick = { onEdit(ShoppingItem(name=name)) }, padding=7.dp,caps=false) {
                                    GroceryArt(name, Modifier.size(50.dp).align(Alignment.CenterHorizontally), products.iconFor(name))
                                    Text(name,Modifier.fillMaxWidth(),fontSize=12.sp,lineHeight=14.sp,textAlign=androidx.compose.ui.text.style.TextAlign.Center)
                                }
                            }
                        }
                        Gap(8.dp)
                    }
                }
                val groups = list.filterNot { it.bought }.groupBy { it.category }
                    .toList().sortedBy { it.first == "Другое" }
                (groups + listOf("В корзине" to bought)).forEach { (category, rows) ->
                    if (rows.isEmpty()) return@forEach
                    item(key="section$category") {
                        Box(if (motion) Modifier.animateItem(null, Motion.placement, null) else Modifier) {
                            SectionTitle("$category · ${rows.size}")
                        }
                    }
                    items(rows, key = { "${it.id}:${it.bought}" }) { s ->
                        var center by remember { mutableStateOf(Offset.Zero) }
                        Column(if (motion) Modifier.animateItem(null, Motion.placement, null) else Modifier) {
                            Row(Modifier.fillMaxWidth().heightIn(min = 60.dp),verticalAlignment=Alignment.CenterVertically) {
                                Row(Modifier.weight(1f).clip(RoundedCornerShape(14.dp)).clickable(
                                    onClickLabel=if(s.bought) "Вернуть в список" else "Положить в корзину"
                                ){ toggle(s,center) }.padding(vertical=7.dp),verticalAlignment=Alignment.CenterVertically) {
                                    GroceryArt(s.name,Modifier.size(44.dp).onGloballyPositioned { center = it.midpoint() }
                                        .graphicsLayer { alpha=if(s.bought) .56f else 1f }, products.iconFor(s.name))
                                    Column(Modifier.weight(1f).padding(horizontal=10.dp)) {
                                        Text(s.name, fontSize=15.sp,fontWeight=FontWeight.Medium,
                                            color=if(s.bought)extra.dim else MaterialTheme.colorScheme.onSurface)
                                        val info = listOfNotNull(if(s.amount>0) "${Cooking.amount(s.amount)} ${s.unit}".trim() else null,
                                            if (s.fromMenu) "Из меню" else s.note.takeIf { it.isNotBlank() }).joinToString(" · ")
                                        if (info.isNotBlank()) Text(info,color=extra.dim,fontSize=12.sp,maxLines=2)
                                    }
                                    CheckDot(s.bought,extra.ok,{toggle(s,center)},24.dp)
                                }
                                IconAction(Ic.sliders,"Изменить ${s.name}"){ onEdit(s) }
                            }
                            Box(Modifier.fillMaxWidth().height(1.dp).background(extra.line.copy(.25f)))
                        }
                    }
                }
                item { HowTo("shopping") }
            }
        }
        flights.forEach { f ->
            key(f) {
                GroceryArt(f.item.name,Modifier.size(52.dp).graphicsLayer {
                    val t=f.progress.value
                    val arc=4*t*(1-t)
                    translationX=f.start.x+(f.end.x-f.start.x)*t+arc*42.dp.toPx()-size.width/2
                    translationY=f.start.y+(f.end.y-f.start.y)*t-arc*86.dp.toPx()-size.height/2
                    rotationZ=arc*24f-12f*t
                    scaleX=1f+arc*.42f-.50f*t
                    scaleY=scaleX
                    alpha=((1f-t)*10).coerceIn(0f,1f)
                }, products.iconFor(f.item.name))
            }
        }
    }
}

@Composable
internal fun KitchenAction(label: String, halo: Boolean = false, onClick: () -> Unit) {
    val source = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
    val dark = LocalExtra.current.dark
    val ink = MaterialTheme.colorScheme.onSurface
    val wash = if (halo) ink.copy(.12f) else ink.copy(.052f)
    val shine = if (dark) Color.White.copy(if (halo) .16f else .045f) else Color.White.copy(.36f)
    val edge = ink.copy(if (halo) .28f else .13f)
    Editable {
        Box(Modifier.pressFeedback(source)
            .then(if (halo) Modifier.travellingLight() else Modifier)
            .clip(CircleShape)
            .background(Brush.verticalGradient(listOf(shine, wash, ink.copy(.04f))))
            .border(.8.dp, edge, CircleShape)
            .clickable(interactionSource = source, indication = LocalIndication.current,
                role = androidx.compose.ui.semantics.Role.Button, onClick = onClick)
            .heightIn(min = 32.dp).padding(horizontal = 12.dp, vertical = 5.dp),
            contentAlignment = Alignment.Center) {
            Text(btnLabel(label), fontSize = 12.sp, lineHeight = 16.sp, fontWeight = FontWeight.SemiBold, color = ink)
        }
    }
}

// Distance along the outline keeps the highlight moving evenly through the round ends.
@Composable
private fun Modifier.travellingLight(): Modifier {
    if (!LocalMotion.current) return this
    val progress = rememberInfiniteTransition(label = "Блик").animateFloat(0f,1f,
        infiniteRepeatable(tween(3700, easing = LinearEasing)), label = "По контуру")
    val tint = if (LocalExtra.current.dark) Color.White else MaterialTheme.colorScheme.onSurface
    return drawWithCache {
        val width = 1.25.dp.toPx()
        val r = size.height / 2f
        val path = Path().apply {
            addRoundRect(RoundRect(Rect(Offset.Zero, size).deflate(width / 2), CornerRadius(r)))
        }
        val track = PathMeasure().apply { setPath(path, true) }
        val stroke = Stroke(width)
        val halo = Stroke(4.dp.toPx())
        onDrawWithContent {
            drawContent()
            val center = track.getPosition((1f - progress.value) * track.length)
            val brush = Brush.radialGradient(listOf(tint, tint.copy(.64f), tint.copy(0f)), center, r * 2.25f)
            drawPath(path, brush, alpha = .12f, style = halo)
            drawPath(path, brush, style = stroke)
        }
    }
}
