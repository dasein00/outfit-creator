package com.dasein.poryadok.ui.weather

import android.graphics.BitmapFactory
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dasein.poryadok.logic.*
import com.dasein.poryadok.ui.common.LocalMotion
import com.dasein.poryadok.ui.common.TabAnim
import com.dasein.poryadok.ui.common.Text
import com.dasein.poryadok.ui.theme.LocalBg
import com.dasein.poryadok.ui.theme.LocalLook
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.time.Instant
import kotlin.math.roundToInt

@Composable
private fun lakeBitmap(name: String?, sample: Int): ImageBitmap? {
    val assets = LocalContext.current.assets
    return key(name, sample) {
        produceState<ImageBitmap?>(null) {
            if (name != null) value = withContext(Dispatchers.IO) {
                val options = BitmapFactory.Options().apply { inSampleSize = sample }
                assets.open("weather/$name.webp").use { BitmapFactory.decodeStream(it, null, options)?.asImageBitmap() }
            }
        }.value
    }
}

@Composable
internal fun WeatherCover(data: WeatherData, scroll: ScrollState) {
    var visible by remember { mutableStateOf(true) }
    val context = LocalContext.current
    val scene by key(data) { produceState(data.lakeScene(Instant.now()), visible) {
        while (visible) {
            value = data.lakeScene(Instant.now())
            delay(30_000)
        }
    } }
    val now = data.now
    val sky = WeatherLogic.sky(now.code)
    val cloudFile = when (sky) {
        Sky.CLEAR -> if (now.code == 1 || now.cloud > 8) "cloud1" else null
        Sky.PARTLY -> "cloud2"
        Sky.FOG -> null
        else -> "cloud3"
    }
    val clouds = lakeBitmap(cloudFile, 2)
    // У переходных пейзажей есть только ясные варианты. В ненастье приглушаем голубое небо.
    val filter = remember(scene.file, sky) {
        if (scene.file.startsWith("T") && sky != Sky.CLEAR && sky != Sky.PARTLY)
            ColorFilter.colorMatrix(ColorMatrix().apply { setToSaturation(.25f) })
        else null
    }
    val motion = LocalMotion.current && visible
    val seconds = remember { mutableFloatStateOf(0f) }
    val tap = remember { mutableStateOf(Offset(.5f, .8f)) }
    val tappedAt = remember { mutableFloatStateOf(-100f) }
    val effects = remember(scene.seed) { LakeEffects(scene.seed) }
    LaunchedEffect(motion) {
        if (motion) {
            // Экономим кадры, сохраняя скорость осадков по времени кадра.
            val interval = if (TabAnim.saving(context)) 48L else 22L
            val start = withFrameMillis { it }
            val initial = seconds.floatValue
            while (true) {
                withFrameMillis { seconds.floatValue = initial + (it - start) / 1000f }
                delay(interval)
            }
        }
    }
    val shade = Color(0xFF091D37)
    BoxWithConstraints(Modifier.fillMaxWidth()
        .onGloballyPositioned { visible = !it.boundsInWindow().isEmpty }
        .clip(RoundedCornerShape(LocalLook.current.cardRound.dp)).background(shade)) {
        val coverWidth = maxWidth.value
        val sample = if (constraints.maxWidth <= 800) 2 else 1
        val backdrop = lakeBitmap(scene.file, sample)
        val overlay = lakeBitmap(scene.transitionFile, sample)
        Box(Modifier.fillMaxWidth().aspectRatio(4f / 3f)) {
            // Keep the landscape, hit coordinates and atmospheric effects in one moving layer.
            Box(Modifier.matchParentSize().graphicsLayer {
                translationY = if (motion) .45f * scroll.value.coerceAtMost(size.height.toInt()) else 0f
            }.pointerInput(motion) {
                if (motion) detectTapGestures { point ->
                    tap.value = Offset(point.x / size.width, point.y / size.height)
                    tappedAt.floatValue = seconds.floatValue
                }
            }) {
                if (backdrop != null) Image(backdrop, null, Modifier.matchParentSize(), colorFilter = filter)
                if (overlay != null) Image(overlay, null, Modifier.matchParentSize(),
                    alpha = scene.transitionAlpha, colorFilter = filter)
                Canvas(Modifier.matchParentSize()) {
                    with(effects) {
                        paintLake(now, sky, scene, clouds, seconds.floatValue, tap.value,
                            seconds.floatValue - tappedAt.floatValue, motion)
                    }
                }
            }
            Box(Modifier.matchParentSize().background(Brush.verticalGradient(
                0f to shade.copy(alpha = .46f), .19f to Color.Transparent,
                .54f to Color.Transparent, .84f to shade.copy(alpha = .62f), 1f to shade.copy(alpha = .86f),
            )))
            val label = TextStyle(color = Color.White, shadow = Shadow(Color.Black.copy(alpha = .65f), Offset(0f, 2f), 6f))
            CompositionLocalProvider(LocalBg provides shade) {
                Text(data.place.ifBlank { "Моё местоположение" }, style = label, color = Color.White,
                    fontWeight = FontWeight.Medium, fontSize = 16.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.align(Alignment.TopCenter).padding(horizontal = 16.dp, vertical = 10.dp))
                Row(Modifier.align(Alignment.BottomStart).fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    val temp = "${now.temp.roundToInt()}°"
                    val font = (coverWidth * if (temp.length > 3) .175f else .21f).coerceAtMost(86f) / LocalDensity.current.fontScale
                    Text(temp, style = label, fontSize = font.sp, color = Color.White,
                        fontWeight = FontWeight.Light, letterSpacing = (-font * .045f).sp, maxLines = 1,
                        modifier = Modifier.graphicsLayer {
                            val factor = if (!motion) 1f else 1f - .15f * (scroll.value / size.height.coerceAtLeast(1f)).coerceIn(0f, 1f)
                            scaleX = factor
                            scaleY = factor
                        })
                    Column(Modifier.weight(1f).padding(start = 12.dp), horizontalAlignment = Alignment.End) {
                        Text(WeatherLogic.describe(now.code), style = label, fontSize = 16.sp,
                            color = Color.White, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        Text("Ощущается как ${WeatherLogic.temp(now.feels)}", style = label, color = Color.White, fontSize = 13.sp)
                        data.days.firstOrNull()?.let {
                            Text("↑ ${WeatherLogic.temp(it.tMax)}    ↓ ${WeatherLogic.temp(it.tMin)}",
                                style = label, color = Color.White, fontSize = 13.sp)
                        }
                    }
                }
            }
        }
    }
}
