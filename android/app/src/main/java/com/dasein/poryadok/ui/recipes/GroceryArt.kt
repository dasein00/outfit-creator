package com.dasein.poryadok.ui.recipes

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.*
import com.dasein.poryadok.data.Kitchen
import com.dasein.poryadok.logic.Fridge

private enum class ProductArt { MILK, CURD, EGG, CHEESE, FISH, STEAK, BIRD, APPLE, CITRUS, TOMATO, CARROT, CUCUMBER, GREENS, BANANA, POTATO, BREAD, RICE, BERRIES, PEAS, BAG }

private fun productArt(name: String): ProductArt {
    val n = Fridge.norm(name)
    fun has(vararg words: String) = words.any { it in n }
    return when {
        has("ягод","смородин","черник","малин","ежевик","голубик") -> ProductArt.BERRIES
        has("горошек") -> ProductArt.PEAS
        has("хлеб", "батон", "багет") -> ProductArt.BREAD
        n == "рис" || n.startsWith("рис ") -> ProductArt.RICE
        has("яйц","яичн") -> ProductArt.EGG
        has("сыр","моцарел","фета") -> ProductArt.CHEESE
        has("творог","йогурт","сметан","рикотт") -> ProductArt.CURD
        has("кури","индей","грудк","окорок") -> ProductArt.BIRD
        has("банан") -> ProductArt.BANANA
        has("огур","кабач") -> ProductArt.CUCUMBER
        has("карто","лук") -> ProductArt.POTATO
        has("морков") -> ProductArt.CARROT
        has("лимон","апельсин","мандарин","персик") -> ProductArt.CITRUS
        has("томат","помидор","перец") -> ProductArt.TOMATO
        else -> when (Kitchen.category(name)) {
            "Рыба" -> ProductArt.FISH
            "Мясо" -> ProductArt.STEAK
            "Фрукты" -> ProductArt.APPLE
            "Овощи" -> ProductArt.GREENS
            "Молочные продукты" -> ProductArt.MILK
            else -> ProductArt.BAG
        }
    }
}

/** Рисуем одну и ту же миниатюру на полке, в списке и в полёте. */
@Composable
internal fun GroceryArt(name: String, modifier: Modifier) {
    val type = remember(name) { productArt(name) }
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
        drawOval(Color.White.copy(.28f), Offset(x-r*.58f,y-r*.65f), Size(r*.45f,r*.25f))
    }
    fun leaf(x: Float,y: Float) = shape(grad(0x95D94C,0x126340)) {
        moveTo(x,y); quadraticTo(x+2,y-21,x+26,y-17); quadraticTo(x+22,y+2,x,y)
    }
    val cream = grad(0xFFFAED,0xD6DCE5)
    val blue = grad(0x63D6E4,0x2068BD)
    drawOval(Color.Black.copy(.13f),Offset(18f,83f),Size(66f,9f))
    when (type) {
        ProductArt.MILK -> {
            drawRoundRect(cream, Offset(28f,28f),Size(45f,61f),CornerRadius(6f))
            shape(blue) { moveTo(28f,31f);lineTo(38f,13f);lineTo(62f,13f);lineTo(73f,31f) }
            drawRoundRect(col(0x3D88CC),Offset(37f,7f),Size(26f,8f),CornerRadius(2f))
            drawRoundRect(blue,Offset(28f,48f),Size(45f,26f),CornerRadius(3f))
            shape(SolidColor(Color.White)) { moveTo(50f,50f);cubicTo(48f,56f,35f,68f,50f,70f);cubicTo(65f,68f,52f,56f,50f,50f) }
            drawRoundRect(Color.White.copy(.38f),Offset(31f,33f),Size(5f,50f),CornerRadius(2f))
        }
        ProductArt.CURD -> {
            shape(cream) { moveTo(12f,33f);lineTo(88f,33f);lineTo(79f,83f);quadraticTo(50f,94f,21f,83f) }
            shape(blue) { moveTo(15f,49f);quadraticTo(50f,60f,85f,49f);lineTo(81f,74f);quadraticTo(50f,85f,19f,74f) }
            drawOval(blue,Offset(9f,22f),Size(82f,23f))
            drawOval(cream,Offset(13f,20f),Size(74f,20f))
            for(i in 0..4) ball(25f+12*i,27f-i%2*6,10f,0xFFFFFF,0xE2DFD1)
            drawOval(Color.White,Offset(35f,57f),Size(30f,17f))
            leaf(45f,68f)
        }
        ProductArt.CHEESE -> {
            shape(grad(0xFFEA82,0xF5A51C)){moveTo(9f,44f);lineTo(72f,16f);lineTo(91f,34f);lineTo(91f,75f);lineTo(9f,86f)}
            shape(grad(0xFFF9BD,0xFFCE49)){moveTo(9f,44f);lineTo(72f,16f);quadraticTo(89f,19f,91f,34f)}
            listOf(27f to 64f,58f to 49f,73f to 65f,68f to 29f).forEachIndexed { i,p ->
                drawCircle(col(0xDF8317), if(i==0) 9f else 5f,Offset(p.first,p.second))
            }
        }
        ProductArt.EGG -> {
            for(i in 0..2) {
                val x = listOf(33f,65f,49f)[i]
                val y = if(i==2) 32f else 13f
                shape(if(i==0) grad(0xFFE0B5,0xC97436) else cream) {
                    moveTo(x,y);cubicTo(x-21,y,x-33,y+57,x,y+57);cubicTo(x+33,y+57,x+21,y,x,y)
                }
            }
        }
        ProductArt.BIRD -> rotate(-39f,Offset(50f,50f)) {
            drawRoundRect(cream,Offset(9f,43f),Size(54f,14f),CornerRadius(6f))
            repeat(2){drawCircle(cream,9f,Offset(12f,43f+14*it))}
            shape(grad(0xFFCE99,0xAC411F)){
                moveTo(30f,41f); cubicTo(101f,-25f,120f,117f,30f,60f);quadraticTo(21f,50f,30f,41f)
            }
            drawOval(Color.White.copy(.4f),Offset(52f,30f),Size(20f,8f))
        }
        ProductArt.STEAK -> {
            val meat=Path().apply { moveTo(15f,49f);cubicTo(23f,15f,85f,-9f,92f,48f);cubicTo(98f,87f,74f,77f,55f,84f);cubicTo(15f,98f,1f,81f,15f,49f);close() }
            drawPath(meat,grad(0xFF9781,0xB7223D))
            drawPath(meat,col(0xFFD8B6),style=Stroke(5f))
            drawCircle(col(0xFFE5C8),14f,Offset(65f,41f))
            drawCircle(col(0xCA4255),7f,Offset(65f,41f))
            drawArc(col(0xFFBFAC),175f,92f,false,Offset(24f,35f),Size(66f,78f),style=Stroke(4f))
        }
        ProductArt.FISH -> rotate(-25f,Offset(50f,50f)) {
            shape(blue){ moveTo(3f,28f);lineTo(29f,49f);lineTo(3f,71f);lineTo(9f,49f) }
            drawOval(grad(0x288AC7,0xC4F1F1),Offset(17f,24f),Size(80f,49f))
            drawCircle(Color.White,7f,Offset(80f,44f)); drawCircle(col(0x173445),4f,Offset(81f,44f))
            drawArc(col(0x397794),110f,144f,false,Offset(60f,26f),Size(22f,45f),style=Stroke(3f))
        }
        ProductArt.APPLE, ProductArt.CITRUS, ProductArt.TOMATO -> {
            if(type==ProductArt.CITRUS) ball(50f,54f,36f,0xFFEA6A,0xFA7C02)
            else if(type==ProductArt.APPLE) {
                ball(37f,58f,29f,0xFF8A65,0xB6102B);ball(63f,58f,29f,0xFF654C,0xB6102B)
            } else ball(50f,55f,37f,0xFF7651,0xC42122)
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
            drawRoundRect(grad(0x79CF41,0x075936),Offset(32f,0f),Size(36f,100f),CornerRadius(18f))
            repeat(6){drawCircle(Color.White.copy(.36f),2f,Offset(43f+it%2*6,15f+13f*it))}
        }
        ProductArt.GREENS -> {
            drawLine(col(0x8EBD4B),Offset(50f,88f),Offset(49f,40f),20f,StrokeCap.Round)
            repeat(3){ball(26f+it*24f,45f-it%2*19f,22f,0x8DDA47,0x197147)}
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
                    ball(23f+row*13+col*26, 36f+20*row, 16f, 0xA093DB, 0x302362)
                }
            }
        }
        ProductArt.PEAS -> rotate(-32f, Offset(50f,50f)) {
            shape(grad(0xBEED63,0x20874C)) {
                moveTo(2f,43f); quadraticTo(50f,7f,98f,43f);quadraticTo(54f,107f,2f,43f)
            }
            repeat(3){ball(24f+it*25,44f+it%2*4,13f,0xDEFD83,0x328127)}
        }
        ProductArt.BREAD -> rotate(-16f,Offset(50f,50f)) {
            drawRoundRect(grad(0xFFD579, 0x9E4616), Offset(5f,24f), Size(90f,58f), CornerRadius(27f))
            repeat(3) { i ->
                val x=22f + i*20f
                shape(grad(0xFFF7CA,0xF5A245)) {
                    moveTo(x,28f); quadraticTo(x+8,20f,x+12,26f)
                    quadraticTo(x+24,40f,x+14,52f); quadraticTo(x+12,37f,x,28f)
                }
            }
        }
        ProductArt.RICE -> {
            drawOval(blue,Offset(9f,31f),Size(82f,24f))
            drawOval(cream,Offset(14f,19f),Size(72f,36f))
            repeat(17) { i ->
                val x=18f + i%6*11f + i/6*2f
                val y=38f - i/6*9f + kotlin.math.abs(3-i%6)*1.5f
                drawOval(cream,Offset(x,y),Size(10f,6f))
            }
            shape(blue) { moveTo(9f,43f);quadraticTo(50f,57f,91f,43f);quadraticTo(86f,88f,50f,88f);quadraticTo(14f,88f,9f,43f) }
            drawArc(Color.White.copy(.65f),18f,144f,false,Offset(11f,40f),Size(78f,22f),style=Stroke(3f))
        }
        ProductArt.BAG -> {
            drawRoundRect(grad(0xF9D798,0xB47843),Offset(20f,14f),Size(60f,77f),CornerRadius(6f))
            drawRoundRect(col(0xA76A36),Offset(18f,11f),Size(64f,12f),CornerRadius(4f))
            drawCircle(cream,21f,Offset(50f,54f));leaf(37f,64f)
        }
    }
}
