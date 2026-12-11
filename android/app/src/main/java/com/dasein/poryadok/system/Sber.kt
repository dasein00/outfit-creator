package com.dasein.poryadok.system

import android.Manifest
import android.app.Notification
import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import android.util.Log
import androidx.core.content.ContextCompat
import com.dasein.poryadok.Graph
import com.dasein.poryadok.data.Account
import com.dasein.poryadok.data.Category
import com.dasein.poryadok.data.ImportRecord
import com.dasein.poryadok.data.Txn
import com.dasein.poryadok.data.TxnType
import com.dasein.poryadok.logic.BankSms
import com.dasein.poryadok.logic.Dates
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlin.math.abs

/**
 * Операции Сбербанка без официального API: из уведомлений приложения СберБанк Онлайн и SMS с номера 900.
 * Каждое сообщение превращается в операцию на счёте «Сбер» один раз.
 */
object Sber {
    const val ACCOUNT = "Сбер"
    private const val KIND = "sber"
    private val lock = Mutex()

    fun listenerEnabled(ctx: Context): Boolean {
        val flat = Settings.Secure.getString(ctx.contentResolver, "enabled_notification_listeners") ?: return false
        val me = ComponentName(ctx, SberNotificationListener::class.java).flattenToString()
        return flat.split(':').any { it == me }
    }

    fun smsAllowed(ctx: Context) = ContextCompat.checkSelfPermission(ctx, Manifest.permission.READ_SMS) == PackageManager.PERMISSION_GRANTED

    private suspend fun accountId(): Long {
        val dao = Graph.dao
        return dao.accountsNow().firstOrNull { it.name == ACCOUNT }?.id
            ?: dao.upsertAccount(Account(name = ACCOUNT, emoji = "ui:bank", color = 1, sort = 40))
    }

    /** Откуда пришло сообщение. Одна операция приходит и SMS, и пушем приложения — это разные каналы. */
    enum class Channel(val prefix: String) { SMS("sms"), SMS_NOTIFICATION("sn"), PUSH("p") }

    /** SMS из базы и уведомление SMS-приложения — одно и то же сообщение, поэтому для поиска дублей это один канал. */
    private fun channelOf(recordKey: String): String? {
        val k = recordKey.removePrefix("$KIND:")
        return when {
            k.startsWith("sms:") || k.startsWith("sn:") -> "sms"
            k.startsWith("p:") || k.startsWith("n:") -> "push"
            else -> null
        }
    }

    private fun group(c: Channel) = if (c == Channel.PUSH) "push" else "sms"

    /** Окно, в котором SMS и пуш об одной операции считаются одной операцией. */
    private const val SAME_OP_MS = 10 * 60_000L

    private fun textKey(text: String) = "$KIND:t:" + text.lowercase().replace(Regex("\\s+"), " ").trim().hashCode()

    /**
     * Сохраняет операцию, если такой ещё не было. Возвращает true, если добавлена.
     * Дубли отсекаются трижды: по ключу источника, по тексту сообщения (SMS и её уведомление)
     * и по сумме и времени, если та же операция уже пришла по другому каналу (SMS и пуш СберБанк Онлайн).
     */
    suspend fun record(
        text: String, at: Long, sourceKey: String, channel: Channel = Channel.SMS, sameText: String = text,
        opOverride: BankSms.Op? = null,
    ): Boolean = lock.withLock {
        // Не разобрали, но в сообщении есть сумма — сохраняем в «Не распознано» (разобрать можно ИИ по кнопке).
        val op = opOverride ?: BankSms.parse(text) ?: run {
            // Рекламу не показываем даже в «Не распознано».
            if (!BankSms.isAd(text)) runCatching { SmsAi.remember(text, at, sourceKey, channel.prefix) }
            return false
        }
        val key = "$KIND:${channel.prefix}:$sourceKey"
        val x = Graph.extra
        val dao = Graph.dao
        val income = op.kind == BankSms.Kind.INCOME
        val type = if (income) TxnType.INCOME else TxnType.EXPENSE
        x.importRecord(key)?.let { r -> fix(r.targetId, op, type); return false }
        val tKey = textKey(sameText)
        x.importRecord(tKey)?.let { r ->
            if (abs(r.at - at) <= SAME_OP_MS) {
                fix(r.targetId, op, type)
                x.putImportRecord(ImportRecord(key, KIND, r.targetId, at))
                return false
            }
        }
        val acc = accountId()
        val records = x.importRecordsOf(KIND)
        val channels = records.groupBy({ it.targetId }, { channelOf(it.key) })
        val twin = dao.txnsNow().filter { t ->
            t.accountId == acc && t.type == type && abs(t.amount - op.amount) < 0.005 && abs(t.createdAt - at) <= SAME_OP_MS &&
                channels[t.id].orEmpty().filterNotNull().let { it.isNotEmpty() && group(channel) !in it }
        }.minByOrNull { abs(it.createdAt - at) }
        if (twin != null) {
            // Та же операция по другому каналу: запоминаем источник и, если у новой подписи есть магазин, берём её.
            if (op.merchant.isNotBlank() && label(twin.note).isEmpty()) dao.upsertTxn(twin.copy(note = noteOf(op)))
            x.putImportRecord(ImportRecord(key, KIND, twin.id, at))
            x.putImportRecord(ImportRecord(tKey, KIND, twin.id, at))
            return false
        }
        // Операция уже есть из банковской выписки (та же сумма, ±1 день) — выписка точнее, SMS не добавляем.
        val stmtIds = x.importRecordsOf(StatementImport.KIND).mapTo(HashSet()) { it.targetId }
        if (stmtIds.isNotEmpty()) {
            val day = Dates.dayOf(at)
            val fromStmt = dao.txnsNow().filter { t ->
                t.id in stmtIds && abs(t.amount - op.amount) < 0.005 && abs(t.day - day) <= 1 && (t.type == type || t.type == TxnType.TRANSFER) &&
                    records.none { it.targetId == t.id }
            }.minByOrNull { abs(it.day - day) }
            if (fromStmt != null) {
                x.putImportRecord(ImportRecord(key, KIND, fromStmt.id, at))
                x.putImportRecord(ImportRecord(tKey, KIND, fromStmt.id, at))
                return false
            }
        }
        val id = dao.upsertTxn(
            Txn(type = type, amount = op.amount, accountId = acc, categoryId = categoryOf(op), day = Dates.dayOf(at), note = noteOf(op), createdAt = at)
        )
        x.putImportRecord(ImportRecord(key, KIND, id, at))
        x.putImportRecord(ImportRecord(tKey, KIND, id, at))
        Graph.prefs.update { it.copy(sberImported = it.sberImported + 1, sberLastAt = maxOf(it.sberLastAt, at)) }
        // Когда появится интернет, ИИ перепроверит дубли и категорию.
        runCatching { FinanceCheck.rememberText(Graph.app, id, text); FinanceCheck.schedule(Graph.app) }
        true
    }

    /** Категория по имени: «Зарплата» найдёт и «Зарплата/ежедневный доход». Иначе — «Другое». */
    private suspend fun categoryOf(op: BankSms.Op): Long? {
        val cats = Graph.dao.categoriesNow().filter { it.income == (op.kind == BankSms.Kind.INCOME) }
        val name = op.category
        if (name == BankSms.TRANSFERS) return transferCategory(op.kind == BankSms.Kind.INCOME)
        return (name?.let { n -> cats.firstOrNull { it.name.equals(n, true) } ?: cats.firstOrNull { it.name.startsWith(n, true) } ?: cats.firstOrNull { n.lowercase() in it.name.lowercase() } }
            ?: cats.firstOrNull { it.name == "Другое" })?.id
    }

    /** Категория «Переводы» (для доходов подойдёт и «Переводы от людей» из выписки); нет — создаётся. */
    suspend fun transferCategory(income: Boolean): Long {
        val dao = Graph.dao
        val cats = dao.categoriesNow()
        val same = cats.filter { it.income == income }
        return (same.firstOrNull { it.name.equals(BankSms.TRANSFERS, true) } ?: same.firstOrNull { it.name.startsWith(BankSms.TRANSFERS, true) })?.id
            ?: dao.upsertCategory(Category(name = BankSms.TRANSFERS, emoji = "ui:card", color = cats.size, income = income, sort = 50 + cats.size))
    }

    /**
     * Сообщение уже записано, но старая версия разобрала его неверно (не та сумма из-за узких пробелов в «56 555,43 ₽»,
     * доход как расход, зарплата в «Другое»). Исправляет только записи, созданные из Сбера и не правленные вручную.
     */
    private suspend fun fix(id: Long, op: BankSms.Op, type: Int) {
        val dao = Graph.dao
        val t = dao.txnById(id) ?: return
        if (!t.note.startsWith("Сбер")) return
        val wrongAmount = abs(t.amount - op.amount) >= 0.005
        val wrongType = t.type != type && (t.type == TxnType.INCOME || t.type == TxnType.EXPENSE)
        val cats = dao.categoriesNow()
        val curCat = cats.firstOrNull { it.id == t.categoryId }
        val wrongCat = op.category != null && (curCat == null || curCat.name == "Другое" || curCat.income != (type == TxnType.INCOME))
        if (!wrongAmount && !wrongType && !wrongCat) return
        dao.upsertTxn(
            t.copy(
                amount = op.amount, type = type,
                categoryId = if (wrongCat || wrongType) categoryOf(op) else t.categoryId,
                note = if (op.merchant.isNotBlank() && label(t.note).isEmpty()) noteOf(op) else t.note,
            )
        )
        fixed++
    }

    /** Сколько записей исправил последний импорт. */
    @Volatile var fixed = 0

    private fun noteOf(op: BankSms.Op) = "Сбер: " + listOf(op.merchant, op.card).filter { it.isNotBlank() }.joinToString(" · ").ifBlank { "Сбер" }

    /**
     * Чинит уже записанные операции: входящие переводы, сохранённые как расход, и дубли,
     * когда одна покупка пришла и SMS, и пушем. Возвращает (исправлено типов, убрано дублей).
     */
    suspend fun repair(): Pair<Int, Int> = lock.withLock {
        val dao = Graph.dao
        val x = Graph.extra
        val acc = dao.accountsNow().firstOrNull { it.name == ACCOUNT }?.id ?: return 0 to 0
        val cats = dao.categoriesNow()
        val incomeCat = cats.filter { it.income }.let { l -> l.firstOrNull { it.name == "Другое" } ?: l.firstOrNull() }
        var flipped = 0
        dao.txnsNow().filter { it.accountId == acc && it.type == TxnType.EXPENSE && it.note.startsWith("Сбер") && BankSms.noteLooksIncoming(it.note) }.forEach { t ->
            dao.upsertTxn(t.copy(type = TxnType.INCOME, categoryId = incomeCat?.id))
            flipped++
        }
        // Реклама, записанная доходом старой версией («Сбер: А ещё возможность»), убирается.
        dao.txnsNow().filter { it.accountId == acc && it.type == TxnType.INCOME && it.note.startsWith("Сбер") && BankSms.noteLooksAd(it.note) }
            .forEach { dao.deleteTxn(it) }
        // Запрос маркетплейса на перевод («Поступил запрос на перевод 344р по СБП на ваш счёт в Wildberries») старая версия записала
        // доходом. Настоящая операция — списание той же суммы; доход при таком же расходе в тот же день убирается.
        val shops = listOf("вайлдберриз", "wildberries", "ozon", "озон", "яндекс маркет", "market", "мегамаркет", "aliexpress")
        val all = dao.txnsNow().filter { it.accountId == acc }
        all.filter { it.type == TxnType.INCOME && it.note.startsWith("Сбер") && shops.any { w -> w in it.note.lowercase() } }.forEach { inc ->
            val pair = all.any { it.type == TxnType.EXPENSE && it.day == inc.day && Math.round(it.amount * 100) == Math.round(inc.amount * 100) }
            if (pair) dao.deleteTxn(inc)
        }
        // Переводы, попавшие в «Другое», — в «Переводы».
        val other = dao.categoriesNow().filter { it.name == "Другое" }.mapTo(HashSet()) { it.id }
        dao.txnsNow().filter {
            it.accountId == acc && it.type != TxnType.TRANSFER && it.note.startsWith("Сбер") && BankSms.noteLooksTransfer(it.note) &&
                (it.categoryId == null || it.categoryId in other)
        }.forEach { dao.upsertTxn(it.copy(categoryId = transferCategory(it.type == TxnType.INCOME))) }
        val records = x.importRecordsOf(KIND)
        val byTxn = records.groupBy { it.targetId }
        fun channels(id: Long) = byTxn[id].orEmpty().mapNotNull { channelOf(it.key) }.toSet()
        val removed = mutableSetOf<Long>()
        // Записи из банковских выписок не трогаем: они точные, а время записи у них общее (момент загрузки).
        val stmtIds = x.importRecordsOf(StatementImport.KIND).mapTo(HashSet()) { it.targetId }
        dao.txnsNow().filter { it.accountId == acc && it.id !in stmtIds }.groupBy { it.type to Math.round(it.amount * 100) }.values.forEach { same ->
            val sorted = same.sortedBy { it.createdAt }
            for (i in sorted.indices) {
                val a = sorted[i]
                if (a.id in removed) continue
                for (j in i + 1 until sorted.size) {
                    val b = sorted[j]
                    if (b.createdAt - a.createdAt > SAME_OP_MS) break
                    if (b.id in removed) continue
                    val ca = channels(a.id); val cb = channels(b.id)
                    // Разные каналы — точно одна операция. Один канал, за 2 минуты и у одной из записей нет магазина —
                    // это SMS и пуш, которые старая версия записала как два уведомления.
                    val dup = (ca.isNotEmpty() && cb.isNotEmpty() && ca.intersect(cb).isEmpty()) ||
                        (b.createdAt - a.createdAt <= 2 * 60_000L && a.note != b.note && (label(a.note).isEmpty() || label(b.note).isEmpty()))
                    if (!dup) continue
                    val (keep, drop) = if (label(b.note).length > label(a.note).length) b to a else a to b
                    byTxn[drop.id].orEmpty().forEach { x.putImportRecord(it.copy(targetId = keep.id)) }
                    dao.deleteTxn(drop)
                    removed += drop.id
                    if (drop.id == a.id) break
                }
            }
        }
        if (removed.isNotEmpty()) Graph.prefs.update { it.copy(sberImported = (it.sberImported - removed.size).coerceAtLeast(0)) }
        flipped to removed.size
    }

    /** Ключ уведомления: текст и минута. Повторные показы того же уведомления не создают дублей. */
    fun notificationKey(text: String, at: Long) = "${at / 60_000}:${text.hashCode()}"

    private fun label(note: String) = note.removePrefix("Сбер: ").let { if (it == "Сбер" || !it.any(Char::isLetter)) "" else it }

    /** Разовый импорт уже полученных SMS от 900 (нужно разрешение на чтение SMS). */
    suspend fun importSms(ctx: Context, days: Int = 90): Pair<Int, Int> {
        if (!smsAllowed(ctx)) return 0 to 0
        fixed = 0
        val since = if (days <= 0) 0L else System.currentTimeMillis() - days * 86_400_000L
        var seen = 0
        var added = 0
        val rows = mutableListOf<Triple<String, String, Long>>()
        ctx.contentResolver.query(
            Uri.parse("content://sms/inbox"), arrayOf("_id", "address", "body", "date"),
            "date > ?", arrayOf(since.toString()), "date ASC",
        )?.use { c ->
            while (c.moveToNext()) {
                val address = c.getString(1).orEmpty()
                if (address != "900" && !address.contains("sber", true) && !address.contains("сбер", true)) continue
                rows += Triple(c.getString(0), c.getString(2).orEmpty(), c.getLong(3))
            }
        }
        rows.forEach { (id, body, date) ->
            seen++
            if (record(body, date, id, Channel.SMS)) added++
        }
        repair()
        return seen to added
    }
}

class SberNotificationListener : NotificationListenerService() {
    override fun onNotificationPosted(sbn: StatusBarNotification) {
        val extras = sbn.notification?.extras ?: return
        val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty()
        if (!BankSms.isSberSource(sbn.packageName, title)) return
        if (sbn.notification.flags and Notification.FLAG_GROUP_SUMMARY != 0) return
        val text = (extras.getCharSequence(Notification.EXTRA_BIG_TEXT) ?: extras.getCharSequence(Notification.EXTRA_TEXT))?.toString().orEmpty()
        // Свёрнутые уведомления (InboxStyle) держат по операции в строке: «Зарплата +995,72 ₽», «Зарплата +4 784 ₽».
        val lines = extras.getCharSequenceArray(Notification.EXTRA_TEXT_LINES)?.map { it.toString() }?.filter { it.isNotBlank() }.orEmpty()
        val parts = if (lines.size > 1) lines else listOf(text)
        if (parts.all { it.isBlank() }) return
        Graph.init(applicationContext)
        Graph.scope.launch {
            runCatching {
                if (!Graph.prefs.now().sberOn) return@launch
                // SMS от 900 в уведомлении SMS-приложения и та же SMS из базы — одно сообщение: сверяем их по тексту.
                val fromSms = "sber" !in sbn.packageName.lowercase()
                parts.forEach { part ->
                    // Заголовок — часто плательщик («ФИЛИАЛ ФБУЗ …»); если сумма только в нём, берём его отдельно.
                    val full = "$title $part".trim()
                    Sber.record(
                        full, sbn.postTime, Sber.notificationKey(part, sbn.postTime),
                        if (fromSms) Sber.Channel.SMS_NOTIFICATION else Sber.Channel.PUSH, sameText = part,
                    )
                }
            }.onFailure { Log.w("Sber", "notification", it) }
        }
    }
}
