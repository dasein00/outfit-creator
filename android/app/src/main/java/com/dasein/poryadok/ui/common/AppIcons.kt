package com.dasein.poryadok.ui.common

import androidx.annotation.DrawableRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import com.dasein.poryadok.ui.common.IconButton
import androidx.compose.material3.MaterialTheme
import com.dasein.poryadok.ui.common.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.dasein.poryadok.R
import com.dasein.poryadok.ui.theme.LocalExtra
import com.dasein.poryadok.ui.theme.Palette

/** Набор иконок приложения (из фирменного спрайта DASEIN). */
object Ic {
    val home = R.drawable.ic_home
    val calendar = R.drawable.ic_calendar
    val check = R.drawable.ic_check
    val stats = R.drawable.ic_stats
    val pie = R.drawable.ic_pie
    val grid = R.drawable.ic_grid
    val search = R.drawable.ic_search
    val settings = R.drawable.ic_settings
    val flame = R.drawable.ic_flame
    val target = R.drawable.ic_target
    val timer = R.drawable.ic_timer
    val salad = R.drawable.ic_salad
    val scale = R.drawable.ic_scale
    val dumbbell = R.drawable.ic_dumbbell
    val smile = R.drawable.ic_smile
    val moon = R.drawable.ic_moon
    val drop = R.drawable.ic_drop
    val notebook = R.drawable.ic_notebook
    val trophy = R.drawable.ic_trophy
    val hanger = R.drawable.ic_hanger
    val wheel = R.drawable.ic_wheel
    val review = R.drawable.ic_review
    val bell = R.drawable.ic_bell
    val sliders = R.drawable.ic_sliders
    val wallet = R.drawable.ic_wallet
    val coins = R.drawable.ic_coins
    val bank = R.drawable.ic_bank
    val card = R.drawable.ic_card
    val receipt = R.drawable.ic_receipt
    val leaves = R.drawable.ic_leaves
    val heart = R.drawable.ic_heart
    val people = R.drawable.ic_people
    val cart = R.drawable.ic_cart
    val globe = R.drawable.ic_globe
    val pin = R.drawable.ic_pin
    val map = R.drawable.ic_map
    val camera = R.drawable.ic_camera
    val image = R.drawable.ic_image
    val document = R.drawable.ic_document
    val folder = R.drawable.ic_folder
    val archive = R.drawable.ic_archive
    val sun = R.drawable.ic_sun
    val rain = R.drawable.ic_rain
    val thermo = R.drawable.ic_thermo
    val book = R.drawable.ic_book
    val bulb = R.drawable.ic_bulb
    val cap = R.drawable.ic_cap
    val gift = R.drawable.ic_gift
    val trash = R.drawable.ic_trash

    private val all by lazy {
        mapOf(
            "home" to home, "calendar" to calendar, "check" to check, "stats" to stats, "pie" to pie, "grid" to grid,
            "search" to search, "settings" to settings, "flame" to flame, "target" to target, "timer" to timer, "salad" to salad,
            "scale" to scale, "dumbbell" to dumbbell, "smile" to smile, "moon" to moon, "drop" to drop, "notebook" to notebook,
            "trophy" to trophy, "hanger" to hanger, "wheel" to wheel, "review" to review, "bell" to bell, "sliders" to sliders,
            "wallet" to wallet, "coins" to coins, "bank" to bank, "card" to card, "receipt" to receipt, "leaves" to leaves,
            "heart" to heart, "people" to people, "cart" to cart, "globe" to globe, "pin" to pin, "map" to map, "camera" to camera,
            "image" to image, "document" to document, "folder" to folder, "archive" to archive, "sun" to sun, "rain" to rain, "thermo" to thermo,
            "book" to book, "bulb" to bulb, "cap" to cap, "gift" to gift, "trash" to trash,
            // Нарисованы вручную векторами.
            "v_film" to R.drawable.ic_v_film, "v_pot" to R.drawable.ic_v_pot, "v_pulse" to R.drawable.ic_v_pulse,
            "v_plan" to R.drawable.ic_v_plan, "v_bookopen" to R.drawable.ic_v_bookopen, "v_steps" to R.drawable.ic_v_steps,
            "v_weight" to R.drawable.ic_v_weight, "v_mountain" to R.drawable.ic_v_mountain, "v_spark" to R.drawable.ic_v_spark,
            "v_chart" to R.drawable.ic_v_chart,
        )
    }

    fun byName(name: String): Int = all[name] ?: grid

    private val names by lazy { all.entries.associate { (k, v) -> v to k } }

    /** Имя иконки по ресурсу — чтобы и её можно было заменить долгим нажатием. */
    fun nameOf(res: Int): String? = names[res]
}

/** Иконка из набора по ресурсу; её тоже можно заменить долгим нажатием (идёт через [Glyph]). */
@Composable
fun AppIcon(
    @DrawableRes res: Int,
    size: Dp = 24.dp,
    modifier: Modifier = Modifier,
    badge: Boolean = false,
    dimmed: Boolean = false,
) {
    val name = Ic.nameOf(res)
    if (name != null) Glyph("ui:$name", size, modifier, badge = badge, dimmed = dimmed)
    else AppIconRaw(res, size, modifier, badge, dimmed)
}

/** Иконка-ресурс как есть, перекрашенная под оформление. */
@Composable
internal fun AppIconRaw(
    @DrawableRes res: Int,
    size: Dp = 24.dp,
    modifier: Modifier = Modifier,
    badge: Boolean = false,
    dimmed: Boolean = false,
) {
    val a = if (dimmed) .5f else 1f
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val tone = iconTone(onPlate = badge, gold = Ic.nameOf(res)?.let { "ui:$it" in GOLD_ICONS } == true)
    val img = rememberBitmap("res:$res|${tone.key}", { IconTint.peek("res:$res", tone) }) { IconTint.res(ctx, res, tone) }
    val inner = @Composable { m: Modifier -> if (img != null) Image(img, null, m) else Image(painterResource(res), null, m) }
    if (badge) {
        Box(
            modifier.size(size * 1.45f).clip(RoundedCornerShape(size * .4f)).background(Palette.Ink2).alpha(a),
            contentAlignment = Alignment.Center,
        ) { inner(Modifier.size(size)) }
    } else {
        inner(modifier.size(size).alpha(a))
    }
}

/** Кнопка с иконкой фирменного набора по ключу (см. Glyphs). */
@Composable
fun IconAction(glyph: String, description: String, onClick: () -> Unit) {
    if (glyph == "ui:pencil") return MovingAction(ActionMotion.Write, description, onClick)
    if (glyph == "ui:trash") return MovingAction(ActionMotion.Delete, description, onClick)
    val source = androidx.compose.runtime.remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
    IconButton(onClick = onClick, interactionSource = source, modifier = Modifier.pressFeedback(source, .96f)) {
        Glyph(glyph, 24.dp, badge = false)
    }
}

/** Кнопка с иконкой набора для верхней панели. */
@Composable
fun IconAction(@DrawableRes res: Int, description: String, onClick: () -> Unit) {
    if (res == Ic.trash) return MovingAction(ActionMotion.Delete, description, onClick)
    val source = androidx.compose.runtime.remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
    IconButton(onClick = onClick, interactionSource = source, modifier = Modifier.pressFeedback(source, .96f)) { AppIcon(res, 24.dp, badge = false) }
}

@Composable
fun Empty(@DrawableRes icon: Int, title: String, text: String, modifier: Modifier = Modifier) {
    Column(
        modifier.fadeUp().fillMaxWidth().padding(vertical = 48.dp, horizontal = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        AppIcon(icon, 44.dp, badge = true)
        Spacer(Modifier.height(12.dp))
        Text(title, style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center)
        Spacer(Modifier.height(4.dp))
        Text(text, color = LocalExtra.current.dim, textAlign = TextAlign.Center, style = MaterialTheme.typography.bodyMedium)
    }
}

/**
 * Подпись с фирменной иконкой вместо эмодзи («📷 По камере» → иконка камеры + «По камере»):
 * иконка перекрашивается вместе с оформлением, текст идёт через «Тексты интерфейса».
 */
@Composable
fun GlyphLabel(
    glyph: String,
    text: String,
    modifier: Modifier = Modifier,
    size: Dp = 18.dp,
    color: androidx.compose.ui.graphics.Color = androidx.compose.ui.graphics.Color.Unspecified,
    fontSize: androidx.compose.ui.unit.TextUnit = androidx.compose.ui.unit.TextUnit.Unspecified,
    fontWeight: androidx.compose.ui.text.font.FontWeight? = null,
    maxLines: Int = Int.MAX_VALUE,
) {
    androidx.compose.foundation.layout.Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        Glyph(glyph, size, badge = false)
        androidx.compose.foundation.layout.Spacer(Modifier.size(6.dp))
        Text(text, color = color, fontSize = fontSize, fontWeight = fontWeight, maxLines = maxLines)
    }
}
