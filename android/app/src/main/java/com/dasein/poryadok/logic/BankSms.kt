package com.dasein.poryadok.logic

/**
 * Разбор уведомлений и SMS Сбербанка (номер 900). Официального API для частных лиц у Сбера нет,
 * поэтому операции берутся из текста: «MIR-1234 14:05 Покупка 350р PYATEROCHKA Баланс: 12 000р».
 */
object BankSms {
    enum class Kind { EXPENSE, INCOME }

    data class Op(val kind: Kind, val amount: Double, val merchant: String, val card: String, val category: String?, val text: String)

    private val AMOUNT = Regex("""(\d{1,3}(?:[  ]\d{3})*(?:[.,]\d{1,2})?|\d+(?:[.,]\d{1,2})?)\s?(?:руб|р(?![а-яА-ЯёЁa-zA-Z])|₽|RUB|RUR)""", RegexOption.IGNORE_CASE)
    /**
     * Где начинается остаток после операции: «Баланс: 5 230р» в SMS 900 или «МИР Золотая: 139 003,82 ₽» в пуше
     * СберБанк Онлайн. Суммы после него — не операция.
     */
    private val BALANCE = Regex(
        """(баланс|доступно|остаток)[:\s]|(?<![\p{L}])(?:мир|mir|visa|виза|mastercard|ecmc|maestro|сберкарта|платёжный счёт|платежный счет|счёт|счет|карта)(?![\p{L}\d-])[^:\d\n]{0,30}:\s?[+−–-]?\d""",
        RegexOption.IGNORE_CASE,
    )
    private val CARD = Regex("""\b((?:MIR|VISA|ECMC|MC|СЧЁТ|СЧЕТ|КАРТА)[-\s*]?\d{4})\b""", RegexOption.IGNORE_CASE)
    private val TIME = Regex("""\b\d{1,2}:\d{2}\b""")

    /** Одноразовые коды и прочее, что не операция. «Код» — только отдельным словом: «ЗАВОД КОДЕКС» — операция. */
    private val SKIP_WORD = Regex("""(?<![\p{L}])(?:код|кодом|коды)(?![\p{L}])""", RegexOption.IGNORE_CASE)
    private val SKIP = listOf("пароль", "никому не сообщайте", "отказ", "недостаточно", "отклонен", "не выполнен", "не прошла", "подтвердите", "запрос на перевод", "поступил запрос", "одобрен кредит", "предлагаем")
    private val INCOME = listOf(
        "зачислен", "зачисление", "начислен", "начисление", "поступлен", "поступил", "поступление", "пополнение", "возврат", "кэшбэк", "кешбэк", "cashback",
        "зарплат", "заработн", "аванс", "оплата труда", "отпускн", "входящий",
        "вам перевели", "получен перевод", "входящий перевод", "перевёл вам", "перевел вам", "перевела вам", "перевёл(а) вам", "перевел(а) вам",
        "отправил вам", "отправила вам", "отправил(а) вам",
    )
    /** Начисления, которые слабее явной покупки или списания: «Выплата пособия» — доход, «Списание … выплата по кредиту» — нет. */
    private val INCOME_WEAK = listOf(
        "больничн", "пенси", "стипенди", "пособи", "выплат", "премия", "премии", "компенсац", "дивиденд", "капитализац",
        "проценты по вклад", "проценты на остаток", "алимент",
    )
    private val EXPENSE_STRONG = listOf("покупка", "списан", "оплата", "снятие", "выдача", "комиссия", "погашени")

    /** «Перевод от …», «Перевод из Т-Банка …», «Перевод 1 000р от Екатерина Щ.» — входящие; «на запрос от» — наоборот, оплата по запросу. */
    private val TRANSFER_FROM = Regex("""перевод(?:\s+\S+){0,6}?\s+(?:от|из)(?![а-яё])""")
    /** Знак прямо перед суммой: «+1 000 ₽» — доход, «−350 ₽» — расход. */
    private val SIGNED = Regex("""([+−–-])\s?\d""")
    private val EXPENSE = listOf("покупка", "оплата", "списан", "списание", "перевод ", "перевод:", "выдача", "платёж", "платеж", "оплатили", "снятие", "мобильный банк", "комиссия")

    private val MERCHANT_CATEGORIES = listOf(
        "Продукты" to listOf("пятерочка", "пятёрочка", "pyaterochka", "magnit", "магнит", "перекресток", "перекрёсток", "perekrestok", "вкусвилл", "vkusvill", "лента", "lenta", "ашан", "auchan", "дикси", "dixy", "окей", "okey", "spar", "спар", "metro", "fix price", "светофор", "чижик", "самокат", "samokat", "лавка", "продукт"),
        "Кафе и рестораны" to listOf("кафе", "cafe", "coffee", "кофе", "ресторан", "restoran", "kfc", "вкусно и точка", "бургер", "burger", "додо", "dodo", "шоколадница", "теремок", "суши", "sushi", "пицц", "pizza", "delivery club", "яндекс еда"),
        "Транспорт" to listOf("такси", "taxi", "yandex go", "яндекс go", "uber", "ситимобил", "метро", "metro mos", "транспорт", "тройка", "лукойл", "lukoil", "роснефть", "rosneft", "газпромнефть", "gazpromneft", "азс", "shell", "татнефть", "парковк", "ржд", "rzd", "аэрофлот"),
        "Здоровье" to listOf("аптека", "apteka", "ригла", "36,6", "здравсити", "клиник", "стоматолог", "медси", "инвитро", "гемотест"),
        "Связь и интернет" to listOf("мтс", "mts", "билайн", "beeline", "мегафон", "megafon", "tele2", "теле2", "ростелеком", "rostelecom", "yota", "йота", "интернет"),
        "Жильё и ЖКХ" to listOf("жку", "жкх", "квартплат", "мосэнерго", "энергосбыт", "водоканал", "газ ", "управляющ"),
        "Одежда" to listOf("wildberries", "вайлдберриз", "ozon", "озон", "lamoda", "ламода", "zara", "h&m", "gloria", "спортмастер", "sportmaster", "obuv", "обувь"),
        "Развлечения" to listOf("кино", "cinema", "театр", "концерт", "steam", "playstation", "игр"),
        "Подписки" to listOf("яндекс плюс", "yandex plus", "okko", "ivi", "кинопоиск", "spotify", "apple.com", "google", "сберпрайм", "sberprime", "подписк"),
        "Красота" to listOf("золотое яблоко", "летуаль", "letoile", "салон", "барбер", "парикмахер"),
        "Спорт" to listOf("фитнес", "fitness", "спортзал", "world class", "x-fit"),
    )

    /** Категория по названию магазина или подписи операции (для выписок и ИИ-анализа). */
    fun guessCategory(text: String, income: Boolean): String? {
        val l = text.lowercase()
        return if (income) {
            if (SALARY.any { it in l }) "Зарплата" else if ("кэшбэк" in l || "кешбэк" in l || "cashback" in l) "Кэшбэк"
            else if ("капитализац" in l || "начисленные %" in l || "проценты" in l || "процентов" in l) "Проценты" else null
        } else MERCHANT_CATEGORIES.firstOrNull { (_, words) -> words.any { it in l } }?.first
    }

    fun isSberSource(pkg: String, title: String): Boolean {
        val p = pkg.lowercase()
        val t = title.lowercase().trim()
        return "sber" in p || t == "900" || t == "сбербанк" || t == "sberbank" || t == "сбер" || t.startsWith("сбербанк")
    }

    /** Пробелы, которыми банки разделяют разряды: обычный, неразрывный, узкий неразрывный (СберБанк Онлайн), тонкий. */
    private val SPACES = Regex("""[\s\u00A0\u2007\u2008\u2009\u200A\u202F\u205F\u3000]+""")
    private val INVISIBLE = Regex("""[\u200B\u200C\u200D\u2060\uFEFF]""")

    fun normalize(text: String) = text.replace(INVISIBLE, "").replace(SPACES, " ").trim()

    private val SALARY = listOf("зарплат", "заработн", "аванс", "оплата труда", "отпускн", "оклад", "преми")

    /** Приметы рекламы и предложений банка. */
    private val AD = listOf(
        "а ещё", "а еще", "подключите", "оформите", "оформить", "получите", "получайте", "возможност", "предодобр", "вам доступ",
        "вам одобр", "ставка от", "узнайте", "по ссылке", "http://", "https://", "sberbank.ru/", "выгодн",
        "розыгрыш", "выиграйте", "участвуйте", "реклама", "кредит наличными", "кредитную карту",
    )
    private val UP_TO = Regex("""(?<![\p{L}])до\s*$""", RegexOption.IGNORE_CASE)
    private val TRANSFER = Regex("""(?<![\p{L}])(?:перевод|перев[её]л)""")

    /**
     * Реклама, а не операция: есть рекламные слова и нет ничего от настоящей операции — ни остатка на счёте,
     * ни номера карты, ни суммы со знаком. «Получайте до 500 000 ₽» — как раз такой случай.
     */
    fun isAd(text: String): Boolean {
        val t = normalize(text)
        val low = t.lowercase()
        if (BALANCE.containsMatchIn(t) || CARD.containsMatchIn(t)) return false
        val amounts = AMOUNT.findAll(t).toList()
        if (amounts.any { m -> SIGNED.findAll(t).any { it.range.last == m.range.first } }) return false
        return AD.any { it in low } || (amounts.isNotEmpty() && amounts.all { UP_TO.containsMatchIn(t.substring(0, it.range.first)) })
    }

    /** Остаток на счёте из сообщения: у двух разных операций он разный. */
    fun balanceOf(text: String): Double? {
        val t = normalize(text)
        val at = BALANCE.find(t)?.range?.first ?: return null
        return AMOUNT.findAll(t).firstOrNull { it.range.first >= at }?.groupValues?.get(1)?.replace(" ", "")?.replace(',', '.')?.toDoubleOrNull()
    }

    /** Перевод между людьми (в том числе по СБП); оплата в магазине через СБП — не перевод. */
    private fun isTransfer(low: String): Boolean = "комиссия за" !in low &&
        (TRANSFER.containsMatchIn(low) || ("отправил" in low && "вам" in low) || ("сбп" in low && "покупка" !in low && "оплата" !in low))

    fun parse(text: String): Op? {
        val t = normalize(text)
        val low = t.lowercase()
        if (t.isEmpty() || SKIP.any { it in low } || SKIP_WORD.containsMatchIn(low) || isAd(t)) return null
        val balanceAt = BALANCE.find(t)?.range?.first ?: Int.MAX_VALUE
        // «до 100 000 ₽» — это лимит или обещание, а не сумма операции.
        val match = AMOUNT.findAll(t).firstOrNull { it.range.first < balanceAt && !UP_TO.containsMatchIn(t.substring(0, it.range.first)) } ?: return null
        val sign = SIGNED.findAll(t).firstOrNull { it.range.last == match.range.first }?.groupValues?.get(1)
        val request = "запрос" in low
        val kind = when {
            sign == "+" -> Kind.INCOME
            sign != null -> Kind.EXPENSE
            INCOME.any { it in low } -> Kind.INCOME
            INCOME_WEAK.any { it in low } && EXPENSE_STRONG.none { it in low } -> Kind.INCOME
            !request && TRANSFER_FROM.containsMatchIn(low.substring(0, minOf(balanceAt, low.length))) -> Kind.INCOME
            EXPENSE.any { it in low } -> Kind.EXPENSE
            else -> return null
        }
        val amount = match.groupValues[1].replace(" ", "").replace(',', '.').toDoubleOrNull() ?: return null
        if (amount <= 0) return null
        val card = CARD.find(t)?.value?.uppercase().orEmpty()
        val after = clean(t.substring(match.range.last + 1, minOf(balanceAt, t.length)))
        // Пуш СберБанк Онлайн: «ФИЛИАЛ ФБУЗ … Зарплата +4 784 ₽» — плательщик стоит перед суммой.
        val merchant = after.ifEmpty { clean(LABELS.replace(CARD.replace(t.substring(0, match.range.first), ""), " ")) }
            .let { if (it.length > 60) it.take(60) else it }
        // Переводы проверяются раньше магазинов: «Игорь» не должен стать «Развлечениями».
        val category = if (kind == Kind.INCOME) {
            if (SALARY.any { it in low }) "Зарплата" else if ("кэшбэк" in low || "кешбэк" in low || "cashback" in low) "Кэшбэк"
            else if (isTransfer(low)) TRANSFERS else null
        } else if (isTransfer(low)) TRANSFERS else {
            val m = (merchant + " " + low).lowercase()
            MERCHANT_CATEGORIES.firstOrNull { (_, words) -> words.any { it in m } }?.first
        }
        return Op(kind, amount, merchant, card, category, t)
    }

    /** Слова-ярлыки операции, которые не являются именем плательщика или магазина. */
    private val LABELS = Regex(
        """(?<![\p{L}])(?:входящий перевод|перевод|зачисление|зачислено|поступление|зарплата|заработная плата|аванс|покупка|оплата|списание|возврат|кэшбэк|пополнение|сбербанк|сбер|900)(?![\p{L}])""",
        RegexOption.IGNORE_CASE,
    )

    private fun clean(s: String) = s.replace(TIME, "").replace(SPACES, " ").trim { it.isWhitespace() || it in ".,;:-—–•+−" }

    const val TRANSFERS = "Переводы"

    /** По подписи уже записанной операции видно, что это перевод. */
    fun noteLooksTransfer(note: String): Boolean {
        val low = note.lowercase().removePrefix("сбер:").trim()
        return low.startsWith("от ") || "сбп" in low || TRANSFER.containsMatchIn(low)
    }

    /** Подпись, оставшаяся от рекламы, которую старая версия записала доходом. */
    fun noteLooksAd(note: String): Boolean {
        val low = note.lowercase().removePrefix("сбер:").trim()
        return listOf("а ещё", "а еще", "возможност", "подключите", "оформите", "получите", "предодобр").any { it in low }
    }

    /**
     * Исправляет тип уже записанной операции по её подписи: раньше «Перевод 1 000р от Екатерина Щ.» считался расходом.
     * Возвращает true, если подпись говорит о входящем переводе.
     */
    fun noteLooksIncoming(note: String): Boolean {
        val low = note.lowercase().removePrefix("сбер:").trim()
        if ("запрос" in low) return false
        return low.startsWith("от ")
    }
}
