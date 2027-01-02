package com.dasein.poryadok.ui.common

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.animation.core.*
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ButtonColors
import androidx.compose.material3.LocalMinimumInteractiveComponentSize
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ButtonElevation
import com.dasein.poryadok.ui.common.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dasein.poryadok.data.CustomNames
import com.dasein.poryadok.data.UiTexts
import com.dasein.poryadok.ui.theme.LocalExtra
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.math.abs

/**
 * Кнопки приложения: удержание в режиме редактора открывает правку — сменить иконку (если она есть) и название.
 * Название хранится в CustomNames под ключом «btn:<исходный текст>» и меняется везде, где стоит такая надпись.
 */
class LabelHolder(val action: Boolean = false, val defaultLight: Boolean = false) {
    /** Исходная надпись кнопки (первый текст внутри). */
    var progress by mutableStateOf<androidx.compose.animation.core.Animatable<Float, androidx.compose.animation.core.AnimationVector1D>?>(null)
    var label: String? by mutableStateOf(null)
    /** Иконка кнопки (исходный ключ, до замены). */
    var icon: String? by mutableStateOf(null)
    var symbol: String? by mutableStateOf(null)
    val lightKey: String? get() = if (!action) null else when {
        label != null -> "halo:label:$label"
        icon != null -> "halo:icon:$icon"
        symbol != null -> "halo:action:$symbol"
        else -> null
    }
}

/** Кнопка, внутри которой рисуется содержимое: надпись и иконка сообщают ей о себе. */
val LocalLabelHolder = compositionLocalOf<LabelHolder?> { null }

/** Надпись с учётом переименования. Внутри кнопки — ещё и запоминает исходный текст для окна правки. */
@Composable
fun btnLabel(text: String): String {
    if (text.none { it.isLetter() }) return text
    LocalLabelHolder.current?.let { if (it.label == null) it.label = text }
    // Сам перевод делает Text — иначе надпись подменялась бы дважды.
    return text
}

object LabelEdit {
    data class Target(val label: String?, val icon: String?, val lightKey: String?, val defaultLight: Boolean)
    val target = mutableStateOf<Target?>(null)
    /** Касание, которое уже взял самый внутренний редактируемый элемент (кнопка внутри карточки) — карточка его не трогает. */
    internal var claimed: Pair<androidx.compose.ui.input.pointer.PointerId, Long>? = null
}

/**
 * Несколько кнопок в ряд (низ диалога и т.п.): если не помещаются — кнопка целиком переходит на следующую строку,
 * а не сжимается так, что слово ломается посередине («Разобр-ать»).
 */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
fun ButtonsRow(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    androidx.compose.foundation.layout.FlowRow(
        modifier, horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(Space.s, Alignment.End),
        verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(Space.xs),
    ) { content() }
}

/** Текст на кнопках: по центру, переносы по словам и ровными строками, без «висящего» слова. */
private val ButtonText = androidx.compose.ui.text.TextStyle(
    fontSize = 13.sp, lineHeight = 17.sp,
    textAlign = androidx.compose.ui.text.style.TextAlign.Center,
    lineBreak = androidx.compose.ui.text.style.LineBreak.Heading,
    fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold,
)

/** Уменьшаем саму плашку. Compose расширяет область касания до системного минимума. */
private val ButtonPadding = PaddingValues(horizontal = 15.dp, vertical = 8.dp)
private val TextButtonPadding = PaddingValues(horizontal = 9.dp, vertical = 7.dp)

@Composable
private fun ButtonContent(holder: LabelHolder, scope: RowScope, content: @Composable RowScope.() -> Unit) {
    CompositionLocalProvider(
        LocalLabelHolder provides holder,
        androidx.compose.material3.LocalTextStyle provides androidx.compose.material3.LocalTextStyle.current.merge(ButtonText),
    ) { MotionLabel(holder) { scope.content() } }
}

/** Любой блок, который можно править удержанием: первая надпись (btnLabel) и первая иконка внутри него. */
@Composable
fun Editable(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    val holder = remember { LabelHolder() }
    Box(if (LocalIconEditable.current) modifier.labelLongPress(holder) else modifier) {
        CompositionLocalProvider(LocalLabelHolder provides holder) { content() }
    }
}

/** Удержание кнопки: если есть что править — открываем окно, а нажатие на саму кнопку не срабатывает. */
fun Modifier.labelLongPress(holder: LabelHolder): Modifier = pointerInput(holder) {
    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false)
        // Внутренний элемент получает касание раньше внешнего: если он уже взял его, внешний молчит.
        if (!UiTexts.editorMode.value || holder.label == null && holder.icon == null && holder.lightKey == null) return@awaitEachGesture
        val touch = down.id to down.uptimeMillis
        if (LabelEdit.claimed == touch) return@awaitEachGesture
        LabelEdit.claimed = touch
        val slop = viewConfiguration.touchSlop
        val released = withTimeoutOrNull(viewConfiguration.longPressTimeoutMillis) {
            while (true) {
                val ev = awaitPointerEvent()
                val c = ev.changes.firstOrNull { it.id == down.id } ?: return@withTimeoutOrNull true
                if (!c.pressed) return@withTimeoutOrNull true
                if (abs(c.position.x - down.position.x) > slop || abs(c.position.y - down.position.y) > slop) return@withTimeoutOrNull true
            }
        }
        if (released == null && UiTexts.editorMode.value) {
            LabelEdit.target.value = LabelEdit.Target(holder.label, holder.icon, holder.lightKey, holder.defaultLight)
            while (true) {
                val ev = awaitPointerEvent(PointerEventPass.Initial)
                ev.changes.forEach { it.consume() }
                if (ev.changes.none { it.pressed }) break
            }
        }
    }
}

@Composable
internal fun rememberHolderModifier(modifier: Modifier, enabled: Boolean, shape: Shape = CircleShape,
    defaultLight: Boolean = false, drawLight: Boolean = true): Pair<LabelHolder, Modifier> {
    val holder = remember(defaultLight) { LabelHolder(action = true, defaultLight = defaultLight) }
    val editable = LocalIconEditable.current
    val style = if (enabled && drawLight) modifier.buttonLight(holder, shape) else modifier
    return holder to if (editable && enabled) style.labelLongPress(holder) else style
}

// Внешний зазор сохраняется и в плотных рядах, и между соседними кнопками в Column.
private fun Modifier.buttonSpacing() = padding(horizontal = 1.dp, vertical = 3.dp)

@Composable
fun Button(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    shape: Shape = ButtonDefaults.shape,
    colors: ButtonColors = ButtonDefaults.buttonColors(),
    elevation: ButtonElevation? = ButtonDefaults.buttonElevation(),
    border: BorderStroke? = null,
    contentPadding: PaddingValues = ButtonPadding,
    interactionSource: MutableInteractionSource? = null,
    content: @Composable RowScope.() -> Unit,
) {
    @OptIn(ExperimentalMaterial3Api::class)
    CompositionLocalProvider(LocalMinimumInteractiveComponentSize provides 40.dp) {
        val source = interactionSource ?: remember { MutableInteractionSource() }
        val frame = modifier.buttonSpacing()
        val (holder, m) = rememberHolderModifier(if (enabled) frame.pressFeedback(source) else frame, enabled, shape)
        val activate = labelClick(holder, onClick)
        val finish = m.eclipseFinish(shape, solid = true, enabled = enabled, base = colors.containerColor)
        val cinema = com.dasein.poryadok.ui.theme.LocalLook.current.eclipse == com.dasein.poryadok.ui.theme.EclipseMode.Cinema
        val paint = if (isEclipse) colors.copy(containerColor = Color.Transparent,
            contentColor = if (cinema && colors.containerColor == androidx.compose.material3.MaterialTheme.colorScheme.primary) Color.White else colors.contentColor) else colors
        androidx.compose.material3.Button(onClick = activate, modifier = finish, enabled = enabled, shape = shape, colors = paint, elevation = elevation, border = border, contentPadding = contentPadding, interactionSource = source) {
            ButtonContent(holder, this, content)
        }
    }
}

/** Рамка «как у обычной OutlinedButton» — тогда передаём её не задавая. */
private val DefaultOutline = BorderStroke(0.dp, Color.Unspecified)

@Composable
fun OutlinedButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    shape: Shape = ButtonDefaults.outlinedShape,
    colors: ButtonColors = ButtonDefaults.outlinedButtonColors(),
    elevation: ButtonElevation? = null,
    border: BorderStroke? = DefaultOutline,
    contentPadding: PaddingValues = ButtonPadding,
    interactionSource: MutableInteractionSource? = null,
    content: @Composable RowScope.() -> Unit,
) {
    @OptIn(ExperimentalMaterial3Api::class)
    CompositionLocalProvider(LocalMinimumInteractiveComponentSize provides 40.dp) {
        val source = interactionSource ?: remember { MutableInteractionSource() }
        val frame = modifier.buttonSpacing()
        val (holder, m) = rememberHolderModifier(if (enabled) frame.pressFeedback(source) else frame, enabled, shape)
        val activate = labelClick(holder, onClick)
        val inner: @Composable RowScope.() -> Unit = {
            ButtonContent(holder, this, content)
        }
        if (isEclipse) {
            androidx.compose.material3.OutlinedButton(onClick = activate, modifier = m.eclipseFinish(shape, enabled = enabled, base = colors.containerColor),
                enabled = enabled, shape = shape, colors = colors.copy(containerColor = Color.Transparent), elevation = elevation,
                border = if (border === DefaultOutline) null else border, contentPadding = contentPadding,
                interactionSource = source, content = inner)
        } else if (border === DefaultOutline) androidx.compose.material3.OutlinedButton(
            onClick = activate, modifier = m, enabled = enabled, shape = shape, colors = colors, elevation = elevation,
            contentPadding = contentPadding, interactionSource = source, content = inner,
        ) else androidx.compose.material3.OutlinedButton(onClick = activate, modifier = m, enabled = enabled, shape = shape, colors = colors, elevation = elevation, border = border, contentPadding = contentPadding, interactionSource = source, content = inner)
    }
}

@Composable
fun TextButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    shape: Shape = ButtonDefaults.textShape,
    colors: ButtonColors = ButtonDefaults.textButtonColors(),
    elevation: ButtonElevation? = null,
    border: BorderStroke? = null,
    contentPadding: PaddingValues = TextButtonPadding,
    interactionSource: MutableInteractionSource? = null,
    content: @Composable RowScope.() -> Unit,
) {
    @OptIn(ExperimentalMaterial3Api::class)
    CompositionLocalProvider(LocalMinimumInteractiveComponentSize provides 40.dp) {
        val source = interactionSource ?: remember { MutableInteractionSource() }
        val frame = modifier.buttonSpacing()
        val (holder, m) = rememberHolderModifier(if (enabled) frame.pressFeedback(source) else frame, enabled, shape)
        val activate = labelClick(holder, onClick)
        androidx.compose.material3.TextButton(onClick = activate, modifier = m.eclipseFinish(shape, enabled = enabled, subtle = true), enabled = enabled, shape = shape, colors = colors, elevation = elevation, border = border, contentPadding = contentPadding, interactionSource = source) {
            ButtonContent(holder, this, content)
        }
    }
}

/** Окно правки кнопки: иконка (если есть) и название. Ставится один раз в корне приложения. */
@Composable
fun LabelEditHost() {
    val t = LabelEdit.target.value ?: return
    val extra = LocalExtra.current
    CompositionLocalProvider(LocalIconEditable provides false) {
        val label = t.label
        var name by remember(t) { mutableStateOf(label?.let { UiTexts.tr(it) }.orEmpty()) }
        val renamed = label != null && UiTexts.tr(label) != label
        var glowing by remember(t) { mutableStateOf(lightEnabled(t.lightKey, t.defaultLight)) }
        AlertDialog(
            onDismissRequest = { LabelEdit.target.value = null },
            title = { Text("Кнопка") },
            text = {
                Column {
                    t.icon?.let { icon ->
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(bottom = 10.dp)) {
                            Box(Modifier.size(56.dp).clip(RoundedCornerShape(14.dp)).background(extra.card), contentAlignment = Alignment.Center) { Glyph(icon, 34.dp) }
                            androidx.compose.material3.OutlinedButton(
                                onClick = { LabelEdit.target.value = null; IconEdit.target.value = icon },
                                modifier = Modifier.padding(start = 12.dp).weight(1f),
                            ) { Text("Сменить или изменить иконку") }
                        }
                    }
                    if (label != null) {
                        TextInput(name, { name = it.take(40) }, "Название кнопки")
                        Text("Исходное: «$label». Новое название появится везде, где стоит такая надпись.", fontSize = 12.sp, color = extra.dim, modifier = Modifier.padding(top = 6.dp))
                    }
                    if (t.lightKey != null) {
                        Row(Modifier.fillMaxWidth().padding(top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text("Мерцающий контур", Modifier.weight(1f), fontSize = 15.sp)
                            Switch(glowing, { glowing = it })
                        }
                        Text(if (label != null) "Для кнопок с такой же исходной надписью."
                            else "Для кнопок с таким же значком.", fontSize = 12.sp, color = extra.dim)
                    }
                }
            },
            confirmButton = {
                androidx.compose.material3.TextButton(onClick = {
                    if (label != null && name != UiTexts.tr(label)) {
                        val v = name.trim()
                        // Совпало с вариантом по умолчанию — своя правка не нужна.
                        CustomNames.set("btn:$label", null)
                        if (v.isNotEmpty() && v != UiTexts.tr(label)) CustomNames.set("btn:$label", v)
                    }
                    t.lightKey?.let { CustomNames.set(it, glowing.toString()) }
                    LabelEdit.target.value = null
                }) { Text("Сохранить") }
            },
            dismissButton = {
                if (renamed) androidx.compose.material3.TextButton(onClick = { CustomNames.set("btn:$label", label); LabelEdit.target.value = null }) { Text("Вернуть исходное") }
                else androidx.compose.material3.TextButton(onClick = { LabelEdit.target.value = null }) { Text("Отмена") }
            },
        )
    }
}

/** Цвет плавающих кнопок «+ …»: полупрозрачный — под кнопкой видно текст списка. */
@androidx.compose.runtime.Composable
fun fabColor(): androidx.compose.ui.graphics.Color = androidx.compose.material3.MaterialTheme.colorScheme.primary.copy(alpha = .72f)

/** Без тени: у полупрозрачной кнопки тень просвечивала бы квадратом. */
@androidx.compose.runtime.Composable
fun fabElevation() = androidx.compose.material3.FloatingActionButtonDefaults.elevation(0.dp, 0.dp, 0.dp, 0.dp)

private fun lightEnabled(key: String?, default: Boolean) =
    if (key == null) default else CustomNames.get(key, default.toString()).toBoolean()

/** Animate the distance along the real outline, including non-circular FAB corners. */
@Composable
internal fun Modifier.buttonLight(holder: LabelHolder, shape: Shape): Modifier {
    if (!LocalMotion.current || !lightEnabled(holder.lightKey, holder.defaultLight)) return this
    val progress = rememberInfiniteTransition(label = "Блик").animateFloat(0f,1f,
        infiniteRepeatable(tween(3700, easing = LinearEasing)), label = "По контуру")
    val tint = if (LocalExtra.current.dark) Color.White else androidx.compose.material3.MaterialTheme.colorScheme.onSurface
    return drawWithCache {
        val width = 1.25.dp.toPx()
        val path = Path().apply {
            when (val outline = shape.createOutline(size, layoutDirection, this@drawWithCache)) {
                is Outline.Rectangle -> addRect(outline.rect.deflate(width / 2))
                is Outline.Rounded -> addRoundRect(outline.roundRect)
                is Outline.Generic -> addPath(outline.path)
            }
        }
        val track = PathMeasure().apply { setPath(path, true) }
        val stroke = Stroke(width * 1.5f)
        val halo = Stroke(4.dp.toPx())
        onDrawWithContent {
            drawContent()
            if (track.length > 0) {
                val center = track.getPosition((1f - progress.value) * track.length)
                val brush = Brush.radialGradient(listOf(tint, tint.copy(.64f), tint.copy(0f)), center, size.minDimension * 1.1f)
                drawPath(path, brush, alpha = .12f, style = halo)
                drawPath(path, brush, style = stroke)
            }
        }
    }
}
