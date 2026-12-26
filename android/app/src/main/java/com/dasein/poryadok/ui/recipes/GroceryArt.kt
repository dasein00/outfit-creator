package com.dasein.poryadok.ui.recipes

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.runtime.getValue
import com.dasein.poryadok.data.FoodProduct
import com.dasein.poryadok.ui.common.rememberImage
import androidx.compose.ui.unit.dp
import com.dasein.poryadok.ui.common.GlyphRaw
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.*
import com.dasein.poryadok.data.Kitchen
import com.dasein.poryadok.logic.Fridge

// Тот же набор иллюстраций, что у блюд в каталоге.
private enum class ProductArt(val asset: String? = null) {
    MILK("mixed/90"),
    PANCAKES("vbreakfast/023"),
    CURD("protein/02"),
    EGG("protein/07"),
    FISH("protein/08"),
    SALMON("protein/04"),
    SHRIMP("protein/09"),
    STEAK("protein/05"),
    BIRD("protein/03"),
    BREAD("bakery/00"),
    RICE("mixed/24"),
    BUTTER("vprep/008"),
    YOGURT("protein/17"),
    TOFU("protein/10"),
    NUTS("protein/15"),
    GRAIN("protein/13"),
    OATS("protein/14"),
    HONEY("mixed/80"),
    JAM("mixed/91"),
    OIL("mixed/82"),
    COFFEE("mixed/83"),
    MEATBALLS("mixed/46"),
    SAUSAGE("mixed/48"),
    CORN("vside/029"),
    CHICKPEAS("protein/12"),
    CHEESE, RIBS, APPLE, CITRUS, TOMATO, CARROT, CUCUMBER, GREENS, BANANA, POTATO, BERRIES, PEAS, BAG
}

private fun productArt(name: String): ProductArt {
    val n = Fridge.norm(name)
    fun has(vararg words: String) = words.any { it in n }
    return when {
        has("блины","блинчик","панкейк") -> ProductArt.PANCAKES
        has("ребрыш","ребра","ребер") -> ProductArt.RIBS
        has("сливочное масло","масло сливоч","топленое масло","масло топлен") -> ProductArt.BUTTER
        has("масло") -> ProductArt.OIL
        has("варенье","джем") -> ProductArt.JAM
        has("мед ") || n == "мед" -> ProductArt.HONEY
        has("кофе") -> ProductArt.COFFEE
        has("орех","миндал","фундук","арахис") -> ProductArt.NUTS
        has("овсян","хлопья") -> ProductArt.OATS
        has("кукуруз") -> ProductArt.CORN
        n.startsWith("нут") -> ProductArt.CHICKPEAS
        has("тофу") -> ProductArt.TOFU
        has("йогурт","сметан") -> ProductArt.YOGURT
        has("тефтел","фрикадел") -> ProductArt.MEATBALLS
        has("колбас","сосиск") -> ProductArt.SAUSAGE
        has("лосос","семг","форел") -> ProductArt.SALMON
        has("кревет") -> ProductArt.SHRIMP
        has("ягод","смородин","черник","малин","ежевик","голубик") -> ProductArt.BERRIES
        has("горошек") -> ProductArt.PEAS
        has("хлеб", "батон", "багет") -> ProductArt.BREAD
        n == "рис" || n.startsWith("рис ") -> ProductArt.RICE
        has("яйц","яичн") -> ProductArt.EGG
        has("сыр","моцарел","фета") -> ProductArt.CHEESE
        has("творог","рикотт") -> ProductArt.CURD
        has("кури","индей","грудк","окорок") -> ProductArt.BIRD
        has("банан") -> ProductArt.BANANA
        has("огур","кабач") -> ProductArt.CUCUMBER
        has("карто","лук") -> ProductArt.POTATO
        has("морков") -> ProductArt.CARROT
        has("лимон","апельсин","мандарин","персик") -> ProductArt.CITRUS
        has("томат","помидор","перец") -> ProductArt.TOMATO
        else -> when (Kitchen.category(name)) {
            "Крупы" -> ProductArt.GRAIN
            "Рыба" -> ProductArt.FISH
            "Мясо" -> ProductArt.STEAK
            "Фрукты" -> ProductArt.APPLE
            "Овощи" -> ProductArt.GREENS
            "Молочные продукты" -> ProductArt.MILK
            else -> ProductArt.BAG
        }
    }
}

internal fun List<FoodProduct>.iconFor(name: String): String? {
    val n = Fridge.norm(name)
    return firstOrNull { it.icon != null && Fridge.norm(it.name) == n }?.icon
}

/** Рисуем одну и ту же миниатюру на полке, в списке и в полёте. */
@Composable
internal fun GroceryArt(name: String, modifier: Modifier, icon: String? = null) {
    if (!icon.isNullOrBlank()) {
        if (icon.startsWith("/")) {
            val photo by rememberImage(icon, 256)
            if (photo != null) {
                Image(photo!!, null, modifier, contentScale = androidx.compose.ui.layout.ContentScale.Fit)
                return
            }
        } else {
            GlyphRaw(icon, null, 48.dp, modifier, badge = false)
            return
        }
    }
    val ingredient = remember(name) { com.dasein.poryadok.logic.IngredientIcons.find(name) }
    if (ingredient != null) {
        GlyphRaw(ingredient, null, 48.dp, modifier, badge = false)
        return
    }
    val type = remember(name) { productArt(name) }
    if (type.asset != null) {
        GlyphRaw("dish/${type.asset}", null, 48.dp, modifier, badge = false)
        return
    }
    Canvas(modifier) {
        val factor = size.minDimension / 100f
        translate((size.width - size.minDimension)/2, (size.height - size.minDimension)/2) {
            scale(factor, factor, Offset.Zero) { drawFood(type) }
        }
    }
}

private fun DrawScope.drawFood(type: ProductArt) {
    fun col(rgb: Int) = Color(rgb or 0xFF000000.toInt())
    fun grad(a: Int,b: Int) = Brush.linearGradient(listOf(col(a),col(b)),Offset(29f,20f),Offset(70f,87f))
    fun shape(brush: Brush, block: Path.() -> Unit) = drawPath(Path().apply { block(); close() },brush)
    fun ball(x: Float,y: Float,r: Float,a: Int,b: Int) {
        drawCircle(Brush.radialGradient(listOf(col(a),col(b)),Offset(x-r*.36f,y-r*.46f),r*1.52f),r,Offset(x,y))
        drawOval(Color(0xFFF8D795).copy(.38f), Offset(x-r*.58f,y-r*.65f), Size(r*.45f,r*.25f))
    }
    fun leaf(x: Float,y: Float) = shape(grad(0xA1B24A,0x38491D)) {
        moveTo(x,y); quadraticTo(x+2,y-21,x+26,y-17); quadraticTo(x+22,y+2,x,y)
    }
    val cream = grad(0xFFFAED,0xD6DCE5)
    drawOval(Color(0x244D250D),Offset(13f,80f),Size(74f,12f))
    when (type) {
        ProductArt.RIBS -> rotate(-17f,Offset(50f,50f)) {
            repeat(4) { i ->
                drawRoundRect(grad(0xFFF0D7,0xC59869),Offset(17f+i*18,10f),Size(10f,76f),CornerRadius(5f))
            }
            drawRoundRect(grad(0x95482F,0x612F26),Offset(7f,30f),Size(86f,50f),CornerRadius(14f))
            repeat(4) { i ->
                val x = 8f+i*20
                drawRoundRect(grad(0xEA9B68,0x953D2A),Offset(x,23f+i%2*4),Size(24f,44f),CornerRadius(10f))
                drawLine(col(0xFFD8B2),Offset(x+5,37f),Offset(x+7,51f),3f, StrokeCap.Round)
                drawLine(col(0x713121),Offset(x+13,47f),Offset(x+19,40f),3f, StrokeCap.Round)
            }
        }
        ProductArt.CHEESE -> {
            shape(grad(0xFFEA82,0xF5A51C)){moveTo(9f,44f);lineTo(72f,16f);lineTo(91f,34f);lineTo(91f,75f);lineTo(9f,86f)}
            shape(grad(0xFFF9BD,0xFFCE49)){moveTo(9f,44f);lineTo(72f,16f);quadraticTo(89f,19f,91f,34f)}
            listOf(27f to 64f,58f to 49f,73f to 65f,68f to 29f).forEachIndexed { i,p ->
                drawCircle(col(0xDF8317), if(i==0) 9f else 5f,Offset(p.first,p.second))
            }
        }
        ProductArt.APPLE, ProductArt.CITRUS, ProductArt.TOMATO -> {
            if(type==ProductArt.CITRUS) ball(50f,54f,36f,0xFFEA6A,0xFA7C02)
            else if(type==ProductArt.APPLE) {
                ball(37f,58f,29f,0xED894A,0x962C1E);ball(63f,58f,29f,0xEF6E38,0x962C1E)
            } else ball(50f,55f,37f,0xEF7C40,0xAD301A)
            drawLine(col(0x674420),Offset(49f,32f),Offset(45f,9f),5f,StrokeCap.Round)
            leaf(48f,25f)
            if(type==ProductArt.TOMATO) rotate(190f,Offset(50f,26f)){leaf(50f,26f)}
        }
        ProductArt.CARROT -> {
            leaf(68f,28f);leaf(56f,23f)
            shape(grad(0xFFBA39,0xFB6414)) {moveTo(9f,90f);quadraticTo(29f,19f,53f,19f);cubicTo(74f,15f,89f,44f,67f,57f);quadraticTo(36f,79f,9f,90f)}
            repeat(3){drawLine(col(0xD95D13),Offset(42f+11*it,71f-8*it),Offset(35f+11*it,64f-8*it),3f)}
        }
        ProductArt.CUCUMBER -> rotate(36f,Offset(50f,50f)) {
            drawRoundRect(grad(0x90A644,0x334119),Offset(32f,0f),Size(36f,100f),CornerRadius(18f))
            repeat(6){drawCircle(Color.White.copy(.36f),2f,Offset(43f+it%2*6,15f+13f*it))}
        }
        ProductArt.GREENS -> {
            drawLine(col(0x8EBD4B),Offset(50f,88f),Offset(49f,40f),20f,StrokeCap.Round)
            repeat(3){ball(26f+it*24f,45f-it%2*19f,22f,0x8DB34C,0x364B1C)}
        }
        ProductArt.POTATO -> {
            ball(37f,53f,31f,0xFFE29D,0xB77634);ball(66f,62f,27f,0xFFF1B2,0xC3873D)
            repeat(4){drawCircle(col(0xA96936),2f,Offset(28f+15f*it,59f+it%2*12f))}
        }
        ProductArt.BANANA -> shape(grad(0xFFF886,0xE79912)){
            moveTo(10f,65f);quadraticTo(72f,81f,77f,10f);lineTo(86f,10f);cubicTo(110f,75f,41f,116f,10f,65f)
        }
        ProductArt.BERRIES -> {
            leaf(43f, 27f)
            repeat(3) { row ->
                repeat(3 - row) { col ->
                    ball(23f+row*13+col*26, 36f+20*row, 16f, 0x736587, 0x242037)
                }
            }
        }
        ProductArt.PEAS -> rotate(-32f, Offset(50f,50f)) {
            shape(grad(0xBEED63,0x20874C)) {
                moveTo(2f,43f); quadraticTo(50f,7f,98f,43f);quadraticTo(54f,107f,2f,43f)
            }
            repeat(3){ball(24f+it*25,44f+it%2*4,13f,0xDEFD83,0x328127)}
        }
        ProductArt.BAG -> {
            drawRoundRect(grad(0xF9D798,0xB47843),Offset(20f,14f),Size(60f,77f),CornerRadius(6f))
            drawRoundRect(col(0xA76A36),Offset(18f,11f),Size(64f,12f),CornerRadius(4f))
            drawCircle(cream,21f,Offset(50f,54f));leaf(37f,64f)
        }
        else -> Unit
    }
}
