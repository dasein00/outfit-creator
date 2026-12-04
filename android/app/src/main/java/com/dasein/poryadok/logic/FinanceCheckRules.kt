package com.dasein.poryadok.logic

import kotlin.math.abs

/** Предохранители автопроверки: ИИ только предлагает, а удалить можно лишь то, что проходит эти правила. */
object FinanceCheckRules {
    private const val CLOSE_MS = 30 * 60_000L

    /** [auto] — записано из SMS или пуша; [text] — исходное сообщение, если сохранилось. */
    data class Row(
        val id: Long, val type: Int, val amount: Double, val accountId: Long, val day: Long, val createdAt: Long,
        val auto: Boolean, val note: String, val text: String?,
    )

    /** Удаляется только автозапись. Ручные записи и выписки остаются всегда. */
    fun canDropDuplicate(drop: Row, keep: Row): Boolean {
        if (!drop.auto || drop.id == keep.id) return false
        if (drop.type != keep.type || drop.accountId != keep.accountId || abs(drop.amount - keep.amount) >= 0.005) return false
        if (abs(drop.day - keep.day) > 1) return false
        if (keep.auto && abs(drop.createdAt - keep.createdAt) > CLOSE_MS) return false
        // Разный остаток в сообщениях — это две настоящие операции.
        val a = drop.text?.let { BankSms.balanceOf(it) }
        val b = keep.text?.let { BankSms.balanceOf(it) }
        return a == null || b == null || abs(a - b) < 0.005
    }

    /** «Не операция» (реклама): у настоящей операции в сообщении есть остаток по счёту. */
    fun canDropNonOperation(row: Row): Boolean =
        row.auto && (if (row.text == null) BankSms.noteLooksAd(row.note) else BankSms.balanceOf(row.text) == null)
}
