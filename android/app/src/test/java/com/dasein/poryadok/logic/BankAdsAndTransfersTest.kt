package com.dasein.poryadok.logic

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Все имена и суммы здесь выдуманные. */
class BankAdsAndTransfersTest {
    @Test fun adsAreNotOperations() {
        assertNull(BankSms.parse("Зарплатным клиентам кредит до 1 500 000 ₽. А ещё возможность выбрать дату платежа"))
        assertNull(BankSms.parse("Получите 700 000 ₽ на зарплатную карту. А ещё возможность отсрочки"))
        assertNull(BankSms.parse("Вам доступно зачисление до 300 000р"))
        assertTrue(BankSms.isAd("Подключите автоплатёж: перевод 100 ₽ в подарок"))
    }

    @Test fun realOperationsStay() {
        assertNotNull(BankSms.parse("Зарплата +4 000 ₽ МИР Золотая: 10 000 ₽"))
        assertNotNull(BankSms.parse("MIR-1111 10:00 Покупка 300р LENTA Баланс: 1 000р Подробнее в приложении"))
        assertFalse(BankSms.isAd("MIR-1111 10:00 зачисление 500р Баланс: 1 500р"))
    }

    @Test fun transfersHaveOwnCategory() {
        assertEquals("Переводы", BankSms.parse("Пётр Петрович П. Входящий перевод +100 ₽ МИР Золотая: 900 ₽")!!.category)
        assertEquals("Переводы", BankSms.parse("Игорь Игоревич И. Перевод по запросу СБП 200 ₽ МИР Золотая: 700 ₽")!!.category)
        assertEquals("Продукты", BankSms.parse("Оплата по СБП 200р MAGNIT Баланс: 700р")!!.category)
        assertTrue(BankSms.noteLooksTransfer("Сбер: от Пётр Петрович П"))
        assertTrue(BankSms.noteLooksTransfer("Сбер: по СБП от ПЕТРА"))
        assertFalse(BankSms.noteLooksTransfer("Сбер: Кафе"))
        assertTrue(BankSms.noteLooksAd("Сбер: А ещё возможность"))
    }

    private fun row(id: Long, at: Long = 0, auto: Boolean = true, text: String? = null, note: String = "Сбер: Кафе") =
        FinanceCheckRules.Row(id, 0, 100.0, 1, 10, at, auto, note, text)

    @Test fun duplicateGuards() {
        assertTrue(FinanceCheckRules.canDropDuplicate(row(1), row(2, at = 60_000)))
        assertTrue(FinanceCheckRules.canDropDuplicate(row(1), row(2, at = 9_000_000, auto = false)))
        assertFalse(FinanceCheckRules.canDropDuplicate(row(1), row(2, at = 9_000_000)))
        assertFalse(FinanceCheckRules.canDropDuplicate(row(1, auto = false), row(2)))
        assertFalse(
            FinanceCheckRules.canDropDuplicate(row(1, text = "Покупка 100р Баланс: 900р"), row(2, text = "Покупка 100р Баланс: 800р")),
        )
        assertFalse(FinanceCheckRules.canDropNonOperation(row(1, text = "Покупка 100р Баланс: 900р")))
        assertFalse(FinanceCheckRules.canDropNonOperation(row(1)))
        assertTrue(FinanceCheckRules.canDropNonOperation(row(1, note = "Сбер: А ещё возможность")))
    }
}
