package com.dasein.poryadok.logic

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlin.math.roundToInt

@Serializable
data class WeatherNow(
    val temp: Double = 0.0,
    val feels: Double = 0.0,
    val humidity: Int = 0,
    /** Давление на уровне станции, гПа. */
    val pressureHpa: Double = 0.0,
    val windMs: Double = 0.0,
    val windDir: Int = 0,
    val gustMs: Double = 0.0,
    val code: Int = 0,
    val isDay: Boolean = true,
    val precipMm: Double = 0.0,
    val cloud: Int = 0,
    val snowDepthM: Double? = null,
    val recentSnow: Boolean = false,
    val thawHours: Int = 0,
    val recentRain: Boolean = false,
    val visibilityM: Double? = null,
)

@Serializable
data class WeatherHour(
    val time: String, val temp: Double, val pop: Int, val code: Int, val isDay: Boolean = true,
    val feels: Double? = null, val humidity: Int? = null, val windMs: Double? = null,
    val gustMs: Double? = null, val precipMm: Double? = null, val cloud: Int? = null,
    val pressureHpa: Double? = null, val visibilityM: Double? = null, val uv: Double? = null,
)

@Serializable
data class WeatherDay(
    val date: String,
    val code: Int,
    val tMax: Double,
    val tMin: Double,
    val sunrise: String = "",
    val sunset: String = "",
    val uv: Double = 0.0,
    val pop: Int = 0,
    val precipMm: Double = 0.0,
    val windMs: Double = 0.0,
)

/** Прогноз с Open-Meteo, сохранённый в приложении: текущая погода, по часам и по дням. */
@Serializable
data class WeatherData(
    val place: String = "",
    val lat: Double = 0.0,
    val lon: Double = 0.0,
    val fetchedAt: Long = 0,
    val now: WeatherNow = WeatherNow(),
    val hours: List<WeatherHour> = emptyList(),
    val days: List<WeatherDay> = emptyList(),
    val timezone: String = "",
    val previousSunset: String = "",
    val history: List<WeatherDay> = emptyList(),
)

/** Вид погоды — для иконки. */
enum class Sky { CLEAR, PARTLY, CLOUDY, FOG, DRIZZLE, RAIN, SNOW, STORM }

object WeatherLogic {
    private val json = Json { ignoreUnknownKeys = true }

    /** Коды погоды ВМО (WMO 4677, как их отдаёт Open-Meteo). */
    fun describe(code: Int): String = when (code) {
        0 -> "Ясно"
        1 -> "Преимущественно ясно"
        2 -> "Переменная облачность"
        3 -> "Пасмурно"
        45 -> "Туман"
        48 -> "Туман с изморозью"
        51 -> "Слабая морось"
        53 -> "Морось"
        55 -> "Сильная морось"
        56, 57 -> "Ледяная морось"
        61 -> "Небольшой дождь"
        63 -> "Дождь"
        65 -> "Сильный дождь"
        66, 67 -> "Ледяной дождь"
        71 -> "Небольшой снег"
        73 -> "Снег"
        75 -> "Сильный снег"
        77 -> "Снежная крупа"
        80 -> "Небольшой ливень"
        81 -> "Ливень"
        82 -> "Сильный ливень"
        85 -> "Снегопад"
        86 -> "Сильный снегопад"
        95 -> "Гроза"
        96, 99 -> "Гроза с градом"
        else -> "—"
    }

    fun sky(code: Int): Sky = when (code) {
        0, 1 -> Sky.CLEAR
        2 -> Sky.PARTLY
        3 -> Sky.CLOUDY
        45, 48 -> Sky.FOG
        51, 53, 55, 56, 57 -> Sky.DRIZZLE
        61, 63, 65, 66, 67, 80, 81, 82 -> Sky.RAIN
        71, 73, 75, 77, 85, 86 -> Sky.SNOW
        95, 96, 99 -> Sky.STORM
        else -> Sky.CLOUDY
    }

    /** Гектопаскали → миллиметры ртутного столба. */
    fun mmHg(hPa: Double): Int = (hPa * 0.750062).roundToInt()

    /** Откуда дует ветер: «С», «СВ», … */
    fun windName(deg: Int): String = listOf("С", "СВ", "В", "ЮВ", "Ю", "ЮЗ", "З", "СЗ")[(((deg % 360) + 360) % 360 + 22) / 45 % 8]

    fun windFull(deg: Int): String = listOf("северный", "северо-восточный", "восточный", "юго-восточный", "южный", "юго-западный", "западный", "северо-западный")[(((deg % 360) + 360) % 360 + 22) / 45 % 8]

    fun temp(t: Double): String = t.roundToInt().let { if (it > 0) "+$it°" else "$it°" }

    /**
     * Осадки на оставшуюся часть сегодняшнего дня по часовому прогнозу: «Дождь 14:00–17:00, вероятность до 70%»
     * или «Без осадков, вероятность до 10%». [today] — дата «2026-09-30».
     */
    fun precipToday(hours: List<WeatherHour>, today: String, fromHour: Int = 0): String {
        val list = hours.filter { it.time.startsWith(today) && (it.time.substringAfter('T').take(2).toIntOrNull() ?: 0) >= fromHour }
        if (list.isEmpty()) return ""
        val maxPop = list.maxOf { it.pop }
        val wet = list.filter { it.pop >= 40 }
        if (wet.isEmpty()) return "Без осадков, вероятность до $maxPop%"
        // Отрезки подряд идущих «мокрых» часов.
        val ranges = mutableListOf<MutableList<WeatherHour>>()
        wet.forEach { h ->
            val last = ranges.lastOrNull()?.last()
            val hour = h.time.substringAfter('T').take(2).toIntOrNull() ?: 0
            val prev = last?.time?.substringAfter('T')?.take(2)?.toIntOrNull()
            if (prev != null && hour == prev + 1) ranges.last().add(h) else ranges.add(mutableListOf(h))
        }
        val kind = when {
            wet.any { sky(it.code) == Sky.STORM } -> "Гроза"
            wet.any { sky(it.code) == Sky.SNOW } -> "Снег"
            else -> "Дождь"
        }
        val times = ranges.take(2).joinToString(", ") { r ->
            val a = r.first().time.substringAfter('T').take(5)
            val endH = (r.last().time.substringAfter('T').take(2).toIntOrNull() ?: 0) + 1
            "$a–%02d:00".format(endH.coerceAtMost(24))
        }
        return "$kind $times, вероятность до ${wet.maxOf { it.pop }}%"
    }

    /** Совет на день по погоде. */
    fun advice(now: WeatherNow, today: WeatherDay?): String {
        val parts = mutableListOf<String>()
        val pop = today?.pop ?: 0
        when {
            sky(now.code) == Sky.STORM -> parts += "Гроза — лучше переждать в помещении"
            sky(now.code) == Sky.SNOW -> parts += "Снег — обувь с хорошей подошвой"
            pop >= 60 || sky(now.code) == Sky.RAIN || sky(now.code) == Sky.DRIZZLE -> parts += "Возьмите зонт"
        }
        when {
            now.feels <= -15 -> parts += "очень холодно, одевайтесь многослойно"
            now.feels <= 0 -> parts += "холодно — шапка и перчатки"
            now.feels >= 28 -> parts += "жарко — пейте больше воды"
        }
        if (now.gustMs >= 15) parts += "сильный ветер, порывы до ${now.gustMs.roundToInt()} м/с"
        if ((today?.uv ?: 0.0) >= 6) parts += "высокий УФ-индекс — нужен солнцезащитный крем"
        return parts.joinToString(", ").replaceFirstChar { it.uppercase() }
    }

    private fun JsonObject.d(k: String) = (this[k] as? JsonPrimitive)?.doubleOrNull ?: 0.0
    private fun JsonObject.i(k: String) = (this[k] as? JsonPrimitive)?.let { it.intOrNull ?: it.doubleOrNull?.roundToInt() } ?: 0
    private fun JsonObject.arr(k: String): JsonArray = (this[k] as? JsonArray) ?: JsonArray(emptyList())
    private fun JsonArray.d(i: Int) = (getOrNull(i) as? JsonPrimitive)?.doubleOrNull ?: 0.0
    private fun JsonArray.i(i: Int) = (getOrNull(i) as? JsonPrimitive)?.let { it.intOrNull ?: it.doubleOrNull?.roundToInt() } ?: 0
    private fun JsonArray.s(i: Int) = (getOrNull(i) as? JsonPrimitive)?.content ?: ""

    /** Разбор ответа Open-Meteo /v1/forecast. [nowIso] — текущее местное время «2026-09-29T14:00» для отбора часов. */
    fun parse(text: String, place: String, fetchedAt: Long, nowIso: String? = null): WeatherData {
        val root = json.parseToJsonElement(text).jsonObject
        val c = root["current"]?.jsonObject ?: JsonObject(emptyMap())
        require(listOf("temperature_2m", "weather_code", "is_day").all {
            (c[it] as? JsonPrimitive)?.doubleOrNull != null
        }) { "В ответе нет текущей погоды" }
        val now = WeatherNow(
            temp = c.d("temperature_2m"), feels = c.d("apparent_temperature"), humidity = c.i("relative_humidity_2m"),
            pressureHpa = c.d("surface_pressure").takeIf { it > 0 } ?: c.d("pressure_msl"),
            windMs = c.d("wind_speed_10m"), windDir = c.i("wind_direction_10m"), gustMs = c.d("wind_gusts_10m"),
            code = c.i("weather_code"), isDay = c.i("is_day") == 1, precipMm = c.d("precipitation"), cloud = c.i("cloud_cover"),
        )
        val h = root["hourly"]?.jsonObject ?: JsonObject(emptyMap())
        val ht = h.arr("time")
        fun hourly(key: String, index: Int) = (h.arr(key).getOrNull(index) as? JsonPrimitive)?.doubleOrNull
        val start = (c["time"] as? JsonPrimitive)?.content ?: nowIso
        // Часы в ответе идут по местному времени города. Не учитываем будущие осадки.
        val currentHour = ht.indices.lastOrNull { start != null && ht.s(it) <= start }
        val from = runCatching { java.time.LocalDateTime.parse(start).minusHours(48).toString() }.getOrNull()
        val past = if (currentHour == null || from == null) emptyList() else
            (0..currentHour).filter { ht.s(it) >= from }
        // A new snowfall starts a fresh melt cycle. Cold hours pause it.
        var warmHours = 0
        var sawSnow = false
        if (currentHour != null) for (i in 0..currentHour) {
            val falling = (hourly("snowfall", i) ?: 0.0) > 0 ||
                sky(h.arr("weather_code").i(i)) == Sky.SNOW
            if (falling || (hourly("snow_depth", i) ?: 0.0) > 0 && !sawSnow) {
                sawSnow = true
                warmHours = 0
            } else if (sawSnow && (hourly("temperature_2m", i) ?: 0.0) >= 1.0) {
                warmHours++
            }
        }
        val observed = now.copy(
            thawHours = warmHours,
            snowDepthM = currentHour?.let { hourly("snow_depth", it) },
            visibilityM = currentHour?.let { hourly("visibility", it) },
            recentSnow = past.any { (hourly("snowfall", it) ?: 0.0) > 0 ||
                sky(h.arr("weather_code").i(it)) == Sky.SNOW },
            recentRain = past.takeLast(4).any { sky(h.arr("weather_code").i(it)) in
                listOf(Sky.RAIN, Sky.DRIZZLE, Sky.STORM) },
        )
        val hours = ht.indices.asSequence().filter { start == null || ht.s(it) >= start.take(13) }.take(24).map { i ->
            WeatherHour(
                ht.s(i), h.arr("temperature_2m").d(i), h.arr("precipitation_probability").i(i),
                h.arr("weather_code").i(i), h.arr("is_day").i(i) != 0,
                feels = hourly("apparent_temperature", i), humidity = hourly("relative_humidity_2m", i)?.roundToInt(),
                windMs = hourly("wind_speed_10m", i), gustMs = hourly("wind_gusts_10m", i),
                precipMm = hourly("precipitation", i), cloud = hourly("cloud_cover", i)?.roundToInt(),
                pressureHpa = hourly("surface_pressure", i), visibilityM = hourly("visibility", i), uv = hourly("uv_index", i),
            )
        }.toList()
        val d = root["daily"]?.jsonObject ?: JsonObject(emptyMap())
        val dt = d.arr("time")
        fun day(i: Int) =
            WeatherDay(
                dt.s(i), d.arr("weather_code").i(i), d.arr("temperature_2m_max").d(i), d.arr("temperature_2m_min").d(i),
                d.arr("sunrise").s(i), d.arr("sunset").s(i), d.arr("uv_index_max").d(i), d.arr("precipitation_probability_max").i(i),
                d.arr("precipitation_sum").d(i), d.arr("wind_speed_10m_max").d(i),
            )
        val (pastDays, forward) = dt.indices.partition { start != null && dt.s(it) < start.take(10) }
        val days = forward.map(::day)
        val history = pastDays.takeLast(90).filter { i ->
            runCatching { java.time.LocalDate.parse(dt.s(i)) }.isSuccess &&
                listOf("temperature_2m_max", "temperature_2m_min", "precipitation_sum", "wind_speed_10m_max").all {
                    (d.arr(it).getOrNull(i) as? JsonPrimitive)?.doubleOrNull?.isFinite() == true
                }
        }.map(::day)
        return WeatherData(place, root.d("latitude"), root.d("longitude"), fetchedAt, observed, hours, days,
            history = history, previousSunset = dt.indices.lastOrNull { start != null && dt.s(it) < start.take(10) }
                ?.let { d.arr("sunset").s(it) }.orEmpty(),
            timezone = (root["timezone"] as? JsonPrimitive)?.content.orEmpty())
    }

    fun forecastUrl(lat: Double, lon: Double): String =
        "https://api.open-meteo.com/v1/forecast?latitude=${"%.4f".format(java.util.Locale.US, lat)}&longitude=${"%.4f".format(java.util.Locale.US, lon)}" +
            "&current=temperature_2m,relative_humidity_2m,apparent_temperature,is_day,precipitation,weather_code,cloud_cover,pressure_msl,surface_pressure,wind_speed_10m,wind_direction_10m,wind_gusts_10m" +
            "&hourly=temperature_2m,precipitation_probability,weather_code,is_day,apparent_temperature,relative_humidity_2m,wind_speed_10m,wind_gusts_10m,precipitation,cloud_cover,snow_depth,snowfall,visibility,surface_pressure,uv_index" +
            "&daily=weather_code,temperature_2m_max,temperature_2m_min,sunrise,sunset,uv_index_max,precipitation_probability_max,precipitation_sum,wind_speed_10m_max" +
            "&timezone=auto&past_days=90&forecast_days=14&wind_speed_unit=ms"

    @Serializable
    data class Place(val name: String, val lat: Double, val lon: Double, val region: String = "", val country: String = "")

    fun geocodeUrl(query: String): String =
        "https://geocoding-api.open-meteo.com/v1/search?count=8&language=ru&format=json&name=" + java.net.URLEncoder.encode(query.trim(), "UTF-8")

    fun parsePlaces(text: String): List<Place> {
        val root = json.parseToJsonElement(text).jsonObject
        return (root["results"] as? JsonArray ?: return emptyList()).mapNotNull { e ->
            val o = e as? JsonObject ?: return@mapNotNull null
            Place(
                (o["name"] as? JsonPrimitive)?.content ?: return@mapNotNull null, o.d("latitude"), o.d("longitude"),
                (o["admin1"] as? JsonPrimitive)?.content ?: "", (o["country"] as? JsonPrimitive)?.content ?: "",
            )
        }
    }
}
