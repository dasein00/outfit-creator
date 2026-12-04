package com.dasein.poryadok.system

import android.content.Context
import android.util.Log
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.dasein.poryadok.Graph
import com.dasein.poryadok.data.Txn
import com.dasein.poryadok.data.TxnType
import com.dasein.poryadok.logic.BankSms
import com.dasein.poryadok.logic.Dates
import com.dasein.poryadok.logic.FinanceCheckRules
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import java.io.File
import java.util.concurrent.TimeUnit

/**
 * ИИ-проверка операций из SMS и пушей: убирает дубли и рекламу, исправляет категории. Идёт сама, как только есть
 * интернет (WorkManager дождётся сети), или по кнопке. Каждое изменение записано, и его можно вернуть.
 */
object FinanceCheck {
    @Serializable
    data class Change(val txn: Txn, val what: String, val title: String, val at: Long)

    data class Report(val checked: Int, val removed: Int, val recategorized: Int)

    private val json = Json { ignoreUnknownKeys = true }
    private val lock = Mutex()
    val version = androidx.compose.runtime.mutableIntStateOf(0)

    private fun sp(ctx: Context) = ctx.getSharedPreferences("fin_check", Context.MODE_PRIVATE)
    fun autoOn(ctx: Context) = sp(ctx).getBoolean("auto", true)
    fun setAuto(ctx: Context, on: Boolean) {
        sp(ctx).edit().putBoolean("auto", on).apply()
        if (on) schedule(ctx) else WorkManager.getInstance(ctx).cancelUniqueWork("fin_check")
    }

    private fun ids(ctx: Context, key: String): Set<Long> = sp(ctx).getString(key, "").orEmpty().split(',').mapNotNull { it.toLongOrNull() }.toSet()
    private fun addIds(ctx: Context, key: String, more: Collection<Long>) =
        sp(ctx).edit().putString(key, (ids(ctx, key) + more).sorted().takeLast(2000).joinToString(",")).apply()

    private fun textsFile(ctx: Context) = File(ctx.filesDir, "sber_texts.json")
    private val textsSer = MapSerializer(String.serializer(), String.serializer())
    private fun texts(ctx: Context): Map<String, String> = runCatching { json.decodeFromString(textsSer, textsFile(ctx).readText()) }.getOrDefault(emptyMap())

    /** Исходное сообщение операции (остаются последние 400): по нему видно рекламу и разные остатки. */
    @Synchronized
    fun rememberText(ctx: Context, txnId: Long, text: String) {
        val m = LinkedHashMap(texts(ctx))
        m[txnId.toString()] = BankSms.normalize(text).take(400)
        while (m.size > 400) m.remove(m.keys.first())
        textsFile(ctx).writeText(json.encodeToString(textsSer, m))
    }

    fun log(ctx: Context): List<Change> = runCatching { json.decodeFromString(ListSerializer(Change.serializer()), sp(ctx).getString("log", "[]")!!) }.getOrDefault(emptyList())
    private fun writeLog(ctx: Context, l: List<Change>) {
        sp(ctx).edit().putString("log", json.encodeToString(ListSerializer(Change.serializer()), l.takeLast(60))).apply()
        version.intValue++
    }

    /** Вернуть, как было; эту операцию проверка больше не трогает. */
    suspend fun restore(ctx: Context, c: Change) = lock.withLock {
        addIds(ctx, "locked", listOf(c.txn.id))
        val now = Graph.dao.txnById(c.txn.id)
        if (c.what == "cat") now?.let { Graph.dao.upsertTxn(it.copy(categoryId = c.txn.categoryId)) }
        else if (now == null) Graph.dao.upsertTxn(c.txn)
        writeLog(ctx, log(ctx).filter { it != c })
    }

    /** Поставить в очередь: выполнится через минуту после появления интернета. */
    fun schedule(ctx: Context) {
        if (!autoOn(ctx) || !Ai.enabled(ctx)) return
        val work = OneTimeWorkRequestBuilder<FinanceCheckWorker>()
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
            .setInitialDelay(1, TimeUnit.MINUTES)
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 10, TimeUnit.MINUTES)
            .build()
        WorkManager.getInstance(ctx).enqueueUniqueWork("fin_check", ExistingWorkPolicy.REPLACE, work)
    }

    /** [all] — по кнопке: все автозаписи за 60 дней; иначе только ещё не проверенные. */
    suspend fun run(ctx: Context, all: Boolean): Report = lock.withLock {
        Sber.repair()
        if (!Ai.enabled(ctx)) throw Ai.AiError("Нет ключа ИИ — добавьте его в «Настройки» → «ИИ-помощник».")
        val dao = Graph.dao
        val auto = Graph.extra.importRecordsOf("sber").mapTo(HashSet()) { it.targetId }
        val fromStatement = Graph.extra.importRecordsOf(StatementImport.KIND).mapTo(HashSet()) { it.targetId }
        val skip = ids(ctx, "locked") + if (all) emptySet() else ids(ctx, "checked")
        val since = Dates.today() - if (all) 60 else 30
        val txns = dao.txnsNow().filter { it.type != TxnType.TRANSFER }
        val check = txns.filter { it.id in auto && it.id !in fromStatement && it.id !in skip && it.day >= since }
            .sortedByDescending { it.createdAt }.take(80)
        if (check.isEmpty()) return@withLock Report(0, 0, 0)

        // Категория переводов должна быть в списке, который увидит ИИ.
        Sber.transferCategory(false); Sber.transferCategory(true)
        val cats = dao.categoriesNow()
        val catName = cats.associate { it.id to it.name }
        val saved = texts(ctx)
        val from = check.minOf { it.day } - 1
        val to = check.maxOf { it.day } + 1
        val around = txns.filter { t -> t.day in from..to && check.any { it.accountId == t.accountId } }.sortedBy { it.createdAt }.takeLast(200)
        val targets = check.mapTo(HashSet()) { it.id }
        val time = java.text.SimpleDateFormat("HH:mm", java.util.Locale.ROOT)
        val lines = around.joinToString("\n") { t ->
            val source = when { t.id in fromStatement -> "выписка"; t.id in auto -> "авто"; else -> "вручную" }
            "${t.id}|${if (t.id in targets) "проверить" else "для сравнения"}|${Dates.label(t.day)} ${time.format(java.util.Date(t.createdAt))}|" +
                "${if (t.type == TxnType.INCOME) "+" else "-"}${t.amount}|${catName[t.categoryId] ?: "-"}|$source|${(saved[t.id.toString()] ?: t.note).take(200)}"
        }
        val system = "Ты проверяешь личный учёт расходов: операции записаны автоматически из SMS и уведомлений банка. Формат строки: " +
            "id|нужно ли проверять|дата и время|±сумма|категория|источник|текст сообщения. Найди только среди помеченных «проверить»: " +
            "1) дубли — одна и та же операция записана дважды (две одинаковые покупки с разным остатком — НЕ дубль; сомневаешься — не включай); " +
            "2) записи, которые не являются операцией (реклама, предложение кредита, информирование); " +
            "3) неверную категорию — переводы людям и от людей относятся к «Переводы». Категории расходов: ${cats.filter { !it.income }.joinToString { it.name }}. " +
            "Категории доходов: ${cats.filter { it.income }.joinToString { it.name }}. Ответ строго JSON: " +
            "{\"duplicates\":[{\"id\":лишняя,\"twin\":оставить}],\"not_operations\":[id],\"categories\":[{\"id\":1,\"category\":\"…\"}]}"
        val answer = Ai.extractJson(Ai.ask(ctx, system, lines)) ?: throw Ai.AiError("ИИ ответил не по формату — попробуйте ещё раз.")
        // Применение не прерывается на середине, даже если задачу заменили новой.
        withContext(NonCancellable) {
            val rows = around.associate { t ->
                t.id to FinanceCheckRules.Row(
                    t.id, t.type, t.amount, t.accountId, t.day, t.createdAt, t.id in auto && t.id !in fromStatement, t.note, saved[t.id.toString()],
                )
            }
            fun number(e: Any?) = (e as? JsonPrimitive)?.contentOrNull?.toLongOrNull()
            fun array(k: String) = (answer[k] as? JsonArray).orEmpty()
            val changes = ArrayList<Change>()
            val gone = HashSet<Long>()
            val now = System.currentTimeMillis()
            suspend fun drop(id: Long, what: String, title: String) {
                val t = dao.txnById(id) ?: return
                dao.deleteTxn(t); gone += id
                changes += Change(t, what, title, now)
            }
            array("duplicates").forEach { e ->
                val o = e as? JsonObject ?: return@forEach
                val d = rows[number(o["id"])] ?: return@forEach
                val k = rows[number(o["twin"])] ?: return@forEach
                if (d.id !in targets || d.id in gone || k.id in gone || !FinanceCheckRules.canDropDuplicate(d, k)) return@forEach
                // Повторные SMS об удалённой копии должны вести на оставшуюся запись.
                Graph.extra.importRecordsOf("sber").filter { it.targetId == d.id }.forEach { Graph.extra.putImportRecord(it.copy(targetId = k.id)) }
                drop(d.id, "dup", "Убран дубль")
            }
            array("not_operations").forEach { e ->
                val row = rows[number(e)] ?: return@forEach
                if (row.id in targets && row.id !in gone && FinanceCheckRules.canDropNonOperation(row)) drop(row.id, "ad", "Убрана не операция")
            }
            var moved = 0
            array("categories").forEach { e ->
                val o = e as? JsonObject ?: return@forEach
                val id = number(o["id"]) ?: return@forEach
                if (id !in targets || id in gone) return@forEach
                val t = dao.txnById(id) ?: return@forEach
                val name = (o["category"] as? JsonPrimitive)?.contentOrNull?.trim().orEmpty()
                val c = cats.firstOrNull { it.income == (t.type == TxnType.INCOME) && it.name.equals(name, true) } ?: return@forEach
                if (c.id == t.categoryId || c.name == "Другое") return@forEach
                dao.upsertTxn(t.copy(categoryId = c.id))
                changes += Change(t, "cat", "${catName[t.categoryId] ?: "Без категории"} → ${c.name}", now)
                moved++
            }
            addIds(ctx, "checked", targets)
            if (changes.isNotEmpty()) writeLog(ctx, log(ctx) + changes)
            Report(targets.size, gone.size, moved)
        }
    }
}

class FinanceCheckWorker(ctx: Context, params: WorkerParameters) : CoroutineWorker(ctx, params) {
    override suspend fun doWork(): Result {
        Graph.init(applicationContext)
        if (!FinanceCheck.autoOn(applicationContext) || !Ai.enabled(applicationContext)) return Result.success()
        return try {
            // Сначала сообщения, которые программа не поняла (если включён их разбор ИИ).
            SmsAi.autoRun(applicationContext)
            FinanceCheck.run(applicationContext, all = false)
            Result.success()
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w("DASEIN", "finance check", e)
            if (runAttemptCount < 5) Result.retry() else Result.success()
        }
    }
}
