package com.dasein.poryadok.logic

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class WeatherLogicTest {
    @Test fun pastDaysExcludeTodayAndIncompleteObservations() {
        val raw = """{"current":{"time":"2026-03-01T04:00","temperature_2m":3,"weather_code":0,"is_day":0},
            "daily":{"time":["2026-02-27","2026-02-28","2026-03-01","2026-03-02"],
            "temperature_2m_min":[-5,-2,0,1],"temperature_2m_max":[-1,2,4,7],
            "precipitation_sum":[0,null,1,2],"wind_speed_10m_max":[5,7,6,8]}}"""
        val result = WeatherLogic.parse(raw, "Город", 1L)
        assertEquals(listOf("2026-02-27"), result.history.map { it.date })
        assertEquals(listOf("2026-03-01", "2026-03-02"), result.days.map { it.date })
        assertTrue(WeatherLogic.forecastUrl(0.0, 0.0).contains("past_days=90"))
    }

    @Test fun ninetyCompletedDaysStaySeparateFromForecast() {
        val today = java.time.LocalDate.of(2026, 12, 28)
        val dates = (-91L..0L).joinToString { "\"${today.plusDays(it)}\"" }
        val series = (0..91).joinToString { it.toString() }
        val raw = """{"current":{"time":"${today}T10:00","temperature_2m":3,"weather_code":0,"is_day":1},
            "daily":{"time":[$dates],"temperature_2m_min":[$series],"temperature_2m_max":[$series],
            "precipitation_sum":[$series],"wind_speed_10m_max":[$series]}}"""
        val result = WeatherLogic.parse(raw, "Город", 1L)
        assertEquals(90, result.history.size)
        assertEquals(today.minusDays(90).toString(), result.history.first().date)
        assertEquals(today.minusDays(1).toString(), result.history.last().date)
        assertEquals(today.toString(), result.days.single().date)
    }

    @Test fun lakeUsesForecastZoneAndSunTimes() {
        val forecast = WeatherLogic.parse(sample.replace("{\"latitude\"", "{\"timezone\":\"Asia/Tokyo\",\"latitude\""), "Токио", 1L)
        fun scene(utc: String) = forecast.lakeScene(java.time.Instant.parse(utc)).file
        assertEquals("autumn_dusk", scene("2026-09-28T21:15:00Z"))
        assertEquals("autumn_morning", scene("2026-09-28T21:45:00Z"))
        assertEquals("autumn_day", scene("2026-09-29T04:00:00Z"))
        assertEquals("autumn_dusk", scene("2026-09-29T09:30:00Z"))
        assertEquals("autumn_night", scene("2026-09-29T12:00:00Z"))
        assertEquals("spring_day", forecast.copy(lat = -33.0).lakeScene(java.time.Instant.parse("2026-09-29T04:00:00Z")).file)
    }

    private val sample = """
        {"latitude":55.75,"longitude":37.62,"current":{"time":"2026-09-29T14:15","temperature_2m":12.4,"relative_humidity_2m":71,
        "apparent_temperature":9.8,"is_day":1,"precipitation":0.0,"weather_code":2,"cloud_cover":40,"pressure_msl":1018.2,
        "surface_pressure":996.1,"wind_speed_10m":4.2,"wind_direction_10m":225,"wind_gusts_10m":9.1},
        "hourly":{"time":["2026-09-29T13:00","2026-09-29T14:00","2026-09-29T15:00"],"temperature_2m":[11.9,12.4,12.8],
        "precipitation_probability":[5,10,20],"weather_code":[1,2,3],"is_day":[1,1,1]},
        "daily":{"time":["2026-09-29","2026-09-30"],"weather_code":[2,61],"temperature_2m_max":[14.1,11.0],"temperature_2m_min":[6.2,5.0],
        "sunrise":["2026-09-29T06:35","2026-09-30T06:37"],"sunset":["2026-09-29T18:21","2026-09-30T18:18"],"uv_index_max":[2.5,1.1],
        "precipitation_probability_max":[20,80],"precipitation_sum":[0.0,6.4],"wind_speed_10m_max":[5.1,7.3]}}
    """.trimIndent()

    @Test fun parsesForecast() {
        val w = WeatherLogic.parse(sample, "Москва", 1L)
        assertEquals(12.4, w.now.temp, 0.01)
        assertEquals(747, WeatherLogic.mmHg(w.now.pressureHpa))
        assertEquals("ЮЗ", WeatherLogic.windName(w.now.windDir))
        assertEquals(2, w.hours.size) // час 13:00 уже прошёл
        assertEquals(2, w.days.size)
        assertEquals(80, w.days[1].pop)
        assertEquals("Москва", w.place)
    }

    @Test fun hourlyDetailsMatchLocalForecastTime() {
        val detailed = sample.replace(""""is_day":[1,1,1]""", """
            "is_day":[1,1,0],"apparent_temperature":[7,8.5,9],"relative_humidity_2m":[50,61,72],
            "wind_speed_10m":[1,2.4,3],"wind_gusts_10m":[5,6,7],"precipitation":[0,0.2,null],"cloud_cover":[10,20,30]
        """.trimIndent())
        val hours = WeatherLogic.parse(detailed, "Москва", 1L, "2026-09-29T22:00").hours
        assertEquals(WeatherHour("2026-09-29T14:00", 12.4, 10, 2, true, 8.5, 61, 2.4, 6.0, 0.2, 20), hours.first())
        assertTrue(!hours.last().isDay && hours.last().precipMm == null)
        assertTrue(WeatherLogic.parse(sample, "Москва", 1L).hours.all { it.feels == null })
    }

    @Test fun codesAndText() {
        assertEquals(Sky.RAIN, WeatherLogic.sky(63))
        assertEquals(Sky.STORM, WeatherLogic.sky(95))
        assertEquals("Дождь", WeatherLogic.describe(63))
        assertEquals("+12°", WeatherLogic.temp(12.4))
        assertEquals("-3°", WeatherLogic.temp(-3.2))
        assertEquals("С", WeatherLogic.windName(350))
        assertEquals("В", WeatherLogic.windName(90))
        assertTrue(WeatherLogic.advice(WeatherNow(temp = -5.0, feels = -9.0, code = 71), null).contains("холодно"))
    }

    @Test fun precipitationToday() {
        val h = listOf(
            WeatherHour("2026-09-30T13:00", 12.0, 10, 2), WeatherHour("2026-09-30T14:00", 12.0, 60, 61),
            WeatherHour("2026-09-30T15:00", 11.0, 70, 63), WeatherHour("2026-09-30T16:00", 11.0, 20, 3),
            WeatherHour("2026-10-01T09:00", 9.0, 90, 63),
        )
        assertEquals("Дождь 14:00–16:00, вероятность до 70%", WeatherLogic.precipToday(h, "2026-09-30"))
        assertEquals("Без осадков, вероятность до 10%", WeatherLogic.precipToday(h.take(1), "2026-09-30"))
    }

    @Test fun parsesPlaces() {
        val p = WeatherLogic.parsePlaces("""{"results":[{"name":"Ереван","latitude":40.18,"longitude":44.51,"admin1":"Ереван","country":"Армения"}]}""")
        assertEquals("Ереван", p.single().name)
        assertTrue(WeatherLogic.parsePlaces("{}").isEmpty())
    }
}
