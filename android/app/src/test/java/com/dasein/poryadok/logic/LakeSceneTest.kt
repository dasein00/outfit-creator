package com.dasein.poryadok.logic

import java.io.File
import java.time.Instant
import org.junit.Assert.*
import org.junit.Test

class LakeSceneTest {
    private fun scene(now: WeatherNow, date: String = "12-01", hour: Int = 12): LakeScene {
        val today = "2026-$date"
        val day = WeatherDay(today, 0, 10.0, 1.0, "${today}T06:00", "${today}T18:00")
        return WeatherData(now = now, days = listOf(day), timezone = "UTC")
            .lakeScene(Instant.parse("${today}T00:00:00Z").plusSeconds(hour * 3600L))
    }

    @Test fun pastSnowAndCurrentDepthBelongToThisForecastOnly() {
        fun forecast(code: Int, amount: Double) = WeatherLogic.parse("""
            {"current":{"time":"2026-12-01T01:15","temperature_2m":4,"weather_code":61,"is_day":0},
             "hourly":{"time":["2026-11-29T01:00","2026-11-30T23:00","2026-12-01T01:00","2026-12-01T02:00"],
                       "weather_code":[73,$code,61,75],"snowfall":[1,$amount,0,2],
                       "snow_depth":[0.03,0.01,0,0.04],"visibility":[100,500,7000,100]},
             "daily":{"time":["2026-11-29","2026-11-30","2026-12-01","2026-12-02"]}}
        """, "Город", 1L, "2026-12-01T10:00")
        val wet = forecast(71, 0.0)
        assertTrue(wet.now.recentSnow)
        assertTrue(forecast(0, .1).now.recentSnow)
        assertEquals(7000.0, wet.now.visibilityM!!, .01)
        assertEquals("T06_day", scene(wet.now).file)
        assertEquals(listOf("2026-12-01", "2026-12-02"), wet.days.map { it.date })
        assertEquals(2, wet.hours.size)
        val dry = forecast(0, 0.0)
        assertFalse(dry.now.recentSnow)
        assertEquals("T03_day", scene(dry.now).file)
    }

    @Test fun thawAndDrySeasonTransitions() {
        val cold = WeatherNow(temp = -3.0)
        assertEquals("T05_day", scene(cold).file)
        assertEquals("T13_day", scene(cold, "03-01").file)
        assertEquals("winter_day", scene(cold.copy(snowDepthM = .03), "10-01").file)
        assertEquals("overcast_winter_day", scene(cold.copy(code = 73), "05-01").file)
        for (t in 1..5) {
            val warm = WeatherNow(temp = t.toDouble(), recentSnow = true)
            assertEquals(if (t < 3) "T07_day" else "T06_day", scene(warm).file)
            assertEquals("T07_night", scene(warm, "03-01", 23).file)
        }
    }

    @Test fun winterDawnAndMoonFollowLocalSunrise() {
        val day = WeatherDay("2026-12-01", 0, 0.0, 0.0, "2026-12-01T09:30", "2026-12-01T16:00")
        fun at(time: String) = WeatherData(days = listOf(day), timezone = "UTC")
            .lakeScene(Instant.parse("2026-12-01T${time}:00Z"))
        assertEquals(LakeLight.NIGHT, at("08:00").light)
        assertTrue(at("02:00").moonProgress < at("08:00").moonProgress)
        assertTrue(at("08:45").dawn!! < at("09:20").dawn!!)
        assertNull(at("09:20").sunProgress)
        assertEquals(LakeLight.MORNING, at("09:30").light)
    }

    @Test fun accumulatedThawResetsOnFreshSnow() {
        fun melt(hours: Int, snowAt: Int = 0): WeatherNow {
            val t = java.time.LocalDateTime.parse("2026-12-01T00:00")
            val times = (0..hours).joinToString { kotlinx.serialization.json.JsonPrimitive(t.plusHours(it.toLong()).toString()).toString() }
            val temperatures = (0..hours).joinToString { "1" }
            val codes = (0..hours).joinToString { if (it == snowAt || it == 0) "73" else "0" }
            return WeatherLogic.parse("""
                {"current":{"time":"${t.plusHours(hours.toLong())}","temperature_2m":1,"weather_code":0,"is_day":1},
                "hourly":{"time":[$times],"temperature_2m":[$temperatures],"weather_code":[$codes]}}
            """, "Тест", 0).now
        }
        assertEquals("T07_day", scene(melt(12)).file)
        assertEquals("T06_day", scene(melt(32)).file)
        assertTrue(scene(melt(53)).transitionAlpha > scene(melt(32)).transitionAlpha)
        assertEquals("T03_day", scene(melt(72)).file)
        assertEquals(2, melt(74, 72).thawHours)
    }

    @Test fun sunFollowsLocalDaylight() {
        val clear = WeatherNow()
        assertNull(scene(clear, hour = 5).sunProgress)
        assertEquals(.5f, scene(clear).sunProgress!!, .001f)
        assertTrue(scene(clear, hour = 7).sunProgress!! < scene(clear, hour = 17).sunProgress!!)
        assertNull(scene(clear, hour = 22).sunProgress)
    }

    @Test fun allLakeBackgroundsAreReachableAndPackaged() {
        val names = mutableSetOf<String>()
        val cases = listOf(WeatherNow(), WeatherNow(code = 2), WeatherNow(code = 3), WeatherNow(cloud = 100),
            WeatherNow(code = 45), WeatherNow(visibilityM = 3000.0), WeatherNow(code = 65), WeatherNow(code = 96),
            WeatherNow(recentRain = true), WeatherNow(windMs = 12.0), WeatherNow(recentSnow = true),
            WeatherNow(snowDepthM = .2), WeatherNow(snowDepthM = .2, code = 66), WeatherNow(code = 75),
            WeatherNow(code = 75, windMs = 12.0), WeatherNow(snowDepthM = .1, cloud = 98), WeatherNow(snowDepthM = .1, code = 3),
            WeatherNow(snowDepthM = .1, code = 2), WeatherNow(snowDepthM = .1, visibilityM = 2000.0))
        for (date in listOf("03-01", "07-01", "10-01", "12-01"))
            for (hour in listOf(7, 12, 18, 22))
                for (temp in listOf(-2, 1, 2, 3, 4, 5, 9, 14, 24, 32))
                    for (n in cases) names += scene(n.copy(temp = temp.toDouble()), date, hour).file
        val files = File("src/main/assets/weather").listFiles()!!.filter { it.extension == "webp" && !it.name.startsWith("cloud") }
        val packaged = files.map { it.nameWithoutExtension }.toSet()
        assertEquals("Unreachable backgrounds", emptySet<String>(), packaged - names)
        assertEquals("Missing backgrounds", emptySet<String>(), names - packaged)
    }
}
