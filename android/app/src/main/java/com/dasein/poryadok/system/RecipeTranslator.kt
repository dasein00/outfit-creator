package com.dasein.poryadok.system

import android.content.Context
import android.util.Log
import com.dasein.poryadok.Graph
import com.dasein.poryadok.data.Recipe
import com.dasein.poryadok.data.RecipeIngredient
import com.dasein.poryadok.data.RecipeRepo
import com.dasein.poryadok.logic.RecipeLanguage
import com.dasein.poryadok.logic.RecipeStyle
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.Serializable
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.put
import java.io.File

/**
 * Автоперевод иностранных рецептов на русский через ИИ (нужен ключ из «ИИ-помощника»). Запускается после любого
 * сохранения рецепта, при старте приложения и при открытии карточки. Меняются только тексты: количества, единицы,
 * КБЖУ и фото остаются. Оригинал сохраняется, его можно вернуть — тогда этот рецепт сам больше не переводится.
 */
object RecipeTranslator {
    @Serializable
    private data class Original(
        val name: String, val tags: String, val notes: String, val tips: String, val swaps: String,
        val ingredients: List<String>, val steps: List<String>,
    )

    private class Card(val recipe: Recipe, val ingredients: List<RecipeIngredient>, val steps: List<String>) {
        val foreign get() = RecipeLanguage.needsTranslation(recipe.name, ingredients.map { it.name }, steps)
        fun texts() = Original(recipe.name, recipe.tags, recipe.notes, recipe.tips, recipe.swaps, ingredients.map { it.name }, steps)
    }

    /** Рецепты, которые переводятся прямо сейчас. */
    val running = MutableStateFlow<Set<Long>>(emptySet())
    private val mutex = Mutex()
    /** Что уже пробовали за этот запуск: неудачный перевод сам по кругу не повторяется. */
    private val tried = java.util.concurrent.ConcurrentHashMap.newKeySet<String>()
    private val json = Json { ignoreUnknownKeys = true }

    private fun file(ctx: Context, id: Long) = File(ctx.filesDir, "recipe_detail/original_$id.json")
    private fun sp(ctx: Context) = ctx.getSharedPreferences("recipe_translate", Context.MODE_PRIVATE)
    private fun kept(ctx: Context, id: Long) = sp(ctx).getBoolean("keep_$id", false)
    // Отдельный флаг на рецепт: наборы строк в резервную копию не попадают.
    private fun keep(ctx: Context, id: Long, on: Boolean) = sp(ctx).edit().putBoolean("keep_$id", on).apply()
    fun hasOriginal(ctx: Context, id: Long) = file(ctx, id).isFile

    private suspend fun card(id: Long): Card? {
        val x = Graph.extra
        val r = x.recipeNow(id) ?: return null
        return Card(r, x.ingredientsOfNow(id), x.stepsOfNow(id).map { it.text })
    }

    /** Перевести в фоне, если рецепт иностранный и есть ключ ИИ. */
    fun enqueue(id: Long) {
        Graph.scope.launch { translate(id, manual = false) }
    }

    /** Уже сохранённые иностранные рецепты — понемногу, чтобы не израсходовать дневной лимит бесплатного ИИ. */
    suspend fun sweep(limit: Int = 15) {
        if (!Ai.enabled(Graph.app)) return
        var done = 0
        for (r in Graph.extra.recipesNow()) {
            if (done >= limit) break
            if (kept(Graph.app, r.id) || card(r.id)?.foreign != true) continue
            // ИИ не ответил — остальные подождут следующего запуска.
            if (translate(r.id, manual = false).isFailure) break
            done++
        }
    }

    /** [manual] — по кнопке: повторяет и после неудачи, и после возврата оригинала. */
    suspend fun translate(id: Long, manual: Boolean): Result<Unit> = mutex.withLock {
        val ctx = Graph.app
        runCatching {
            if (!Ai.enabled(ctx)) return@runCatching
            if (!manual && kept(ctx, id)) return@runCatching
            val before = card(id) ?: return@runCatching
            if (!before.foreign) return@runCatching
            val stamp = "$id:${before.texts().hashCode()}"
            if (!tried.add(stamp) && !manual) return@runCatching
            running.update { it + id }
            try {
                val translated = ask(ctx, before)
                // Пока ИИ думал, рецепт могли изменить или удалить — тогда чужие правки не затираем.
                val now = card(id) ?: return@runCatching
                if (now.texts() != before.texts()) return@runCatching
                file(ctx, id).apply { parentFile?.mkdirs() }.writeText(json.encodeToString(before.texts()))
                keep(ctx, id, false)
                save(now, translated)
            } finally {
                running.update { it - id }
            }
        }.onFailure { Log.w("DASEIN", "recipe translate", it) }
    }

    /** Вернуть текст, каким он был до перевода. */
    suspend fun restore(id: Long) = mutex.withLock {
        val ctx = Graph.app
        val o = runCatching { json.decodeFromString<Original>(file(ctx, id).readText()) }.getOrNull() ?: return@withLock
        val now = card(id) ?: return@withLock
        keep(ctx, id, true)
        save(now, o)
        file(ctx, id).delete()
    }

    private suspend fun save(c: Card, t: Original) {
        RecipeRepo.saveRecipe(
            c.recipe.copy(name = t.name, tags = t.tags, notes = t.notes, tips = t.tips, swaps = t.swaps),
            // Продукты сохраняются по порядку; если состав успел разойтись с оригиналом, лишние названия не трогаем.
            c.ingredients.mapIndexed { i, ing -> ing.copy(name = t.ingredients.getOrNull(i) ?: ing.name) },
            t.steps,
        )
    }

    private suspend fun ask(ctx: Context, c: Card): Original {
        val o = c.texts()
        val input = buildJsonObject {
            put("name", o.name)
            put("tags", o.tags)
            put("notes", o.notes.take(6000))
            put("tips", o.tips)
            put("swaps", o.swaps)
            put("ingredients", buildJsonArray { o.ingredients.forEach { add(JsonPrimitive(it)) } })
            put("steps", buildJsonArray { o.steps.forEach { add(JsonPrimitive(it)) } })
        }.toString()
        val system = "Переведи рецепт на русский язык — точно и естественно, как в русской кулинарной книге. Тебе дан JSON. " +
            "Верни ТОЛЬКО JSON с теми же ключами. Массивы ingredients и steps — той же длины и в том же порядке, ничего не объединяй и не пропускай. " +
            "Названия продуктов — в именительном падеже. Меры внутри текста переведи в метрические (1 cup ≈ 240 мл, tbsp = ст.л., tsp = ч.л., oz = 28 г, °F → °C). " +
            "Пустые строки оставь пустыми."
        val a = Ai.extractJson(Ai.ask(ctx, system, input)) ?: throw Ai.AiError("ИИ ответил не в том формате")
        fun text(key: String, was: String) = (a[key] as? JsonPrimitive)?.contentOrNull?.trim()?.takeIf { it.isNotEmpty() } ?: was
        fun list(key: String, size: Int): List<String> {
            val out = with(Ai) { a.arr(key) }.orEmpty().map { (it as? JsonPrimitive)?.contentOrNull?.trim().orEmpty() }
            if (out.size != size || out.any { it.isEmpty() }) throw Ai.AiError("ИИ перевёл не все строки — попробуйте ещё раз")
            return out
        }
        val ingredients = list("ingredients", o.ingredients.size).map { RecipeStyle.ingredient(it).ifBlank { it } }
        val steps = list("steps", o.steps.size).map { RecipeStyle.step(it) }
        val result = Original(
            RecipeStyle.title(text("name", o.name)), text("tags", o.tags),
            if (o.notes.length > 6000) o.notes else text("notes", o.notes), text("tips", o.tips), text("swaps", o.swaps), ingredients, steps,
        )
        if (RecipeLanguage.needsTranslation(result.name, result.ingredients, result.steps)) throw Ai.AiError("ИИ вернул текст не на русском")
        return result
    }
}
