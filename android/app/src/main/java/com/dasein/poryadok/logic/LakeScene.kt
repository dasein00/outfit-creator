package com.dasein.poryadok.logic

import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.temporal.ChronoUnit

internal enum class LakeLight { MORNING, DAY, DUSK, NIGHT }

internal data class LakeScene(
    val file: String,
    val light: LakeLight,
    val sunProgress: Float?,
    val mist: Float,
    val seed: Int,
)

internal fun WeatherData.lakeScene(instant: Instant): LakeScene {
    val zone = runCatching { ZoneId.of(timezone) }.getOrElse { ZoneId.systemDefault() }
    val local = instant.atZone(zone)
    val month = (local.monthValue + if (lat < 0) 6 else 0) % 12
    val day = days.find { it.date == local.toLocalDate().toString() }
    fun solar(value: String?): ZonedDateTime? = value?.let {
        runCatching { LocalDateTime.parse(it).atZone(zone) }.getOrNull()
    }
    val rise = solar(day?.sunrise)
    val set = solar(day?.sunset)
    val light = if (rise != null && set != null && set.isAfter(rise)) {
        val duration = ChronoUnit.MINUTES.between(rise, set)
        val morningEnd = rise.plusMinutes(minOf(180L, duration / 3))
        val duskStart = set.minusMinutes(minOf(35L, duration / 4))
        when {
            local.isBefore(rise.minusMinutes(35)) -> LakeLight.NIGHT
            local.isBefore(morningEnd) -> LakeLight.MORNING
            local.isBefore(duskStart) -> LakeLight.DAY
            local.isBefore(set.plusMinutes(45)) -> LakeLight.DUSK
            else -> LakeLight.NIGHT
        }
    } else when {
        !now.isDay -> LakeLight.NIGHT
        local.hour < 10 -> LakeLight.MORNING
        local.hour >= 18 -> LakeLight.DUSK
        else -> LakeLight.DAY
    }
    val sun = if (rise != null && set != null && set.isAfter(rise)) {
        (ChronoUnit.SECONDS.between(rise, local).toFloat() / ChronoUnit.SECONDS.between(rise, set))
            .takeIf { it in 0f..1f }
    } else if (now.isDay) ((local.hour + local.minute / 60f - 6) / 12).coerceIn(0f, 1f) else null
    val mist = when {
        WeatherLogic.sky(now.code) == Sky.FOG -> 1f
        now.visibilityM != null -> (1f - now.visibilityM.toFloat() / 7500f).coerceIn(0f, 1f)
        now.humidity >= 96 && now.windMs < 3 -> .45f
        else -> 0f
    }
    val seed = 31 * (31 * lat.hashCode() + lon.hashCode()) + local.toLocalDate().hashCode()
    return LakeScene(now.landscape(month, light, mist), light, sun, mist, seed)
}

// В южном полушарии месяц уже сдвинут на полгода. Декабрь = 0.
private fun WeatherNow.landscape(month: Int, light: LakeLight, mist: Float): String {
    val part = light.name.lowercase()
    val sky = WeatherLogic.sky(code)
    val storm = sky == Sky.STORM
    val rain = sky == Sky.RAIN || sky == Sky.DRIZZLE
    val grey = rain || storm || sky == Sky.CLOUDY || sky == Sky.FOG || cloud >= 85
    val hazy = mist > .2f
    val snowy = sky == Sky.SNOW
    val ground = (snowDepthM ?: 0.0) > 0
    val frozenRain = code == 56 || code == 57 || code == 66 || code == 67

    // Состояние берега и летящие осадки независимы. При оттепели на берегу ещё есть снег.
    if (!snowy && (ground || recentSnow) && temp >= .5 && (temp < 5.5 || ground)) {
        return when {
            light == LakeLight.MORNING -> when {
                temp < 1.5 -> "T10_morning"
                temp < 2.5 -> "T07_morning"
                temp < 3.5 -> "T11_morning"
                temp < 4.5 -> "T08_morning"
                else -> "T06_morning"
            }
            light == LakeLight.NIGHT || temp < 3 -> "T07_$part"
            else -> "T06_$part"
        }
    }
    if (snowy || ground || (recentSnow && snowDepthM == null && temp < .5)) {
        if (frozenRain && (light == LakeLight.DUSK || light == LakeLight.NIGHT)) return "W13_$part"
        return when (light) {
            LakeLight.MORNING -> when {
                grey || snowy -> "overcast_winter_morning"
                hazy -> "H10"
                else -> "winter_morning"
            }
            LakeLight.DAY -> when {
                hazy -> "H11"
                grey || snowy -> "overcast_winter_day"
                else -> "winter_day"
            }
            LakeLight.DUSK -> when {
                snowy && windMs >= 9 -> "W11_dusk"
                rain || (snowy && temp > 0) -> "W12_dusk"
                snowy -> "W10_dusk"
                hazy -> "H12"
                cloud >= 95 -> "W02_dusk"
                grey -> "overcast_winter_dusk"
                sky == Sky.PARTLY -> "W01_dusk"
                else -> "winter_dusk"
            }
            LakeLight.NIGHT -> if (grey || snowy) "W10_night" else "winter_night"
        }
    }

    // Сухие берега даже в мороз. Тёплая погода в календарную зиму допускает зелень.
    val warm = temp >= 22 || (month in 6..8 && temp >= 9) || (month !in 3..10 && temp >= 16)
    if (warm) return when {
        light == LakeLight.DAY && (code == 96 || code == 99) -> "W16_day"
        light == LakeLight.DUSK && (storm || code == 65 || code == 82) -> "W05_dusk"
        grey -> "overcast_summer_$part"
        hazy && light == LakeLight.MORNING -> "H04"
        hazy && light == LakeLight.DAY -> "H05"
        hazy && light == LakeLight.DUSK -> "H06"
        light == LakeLight.DAY && windMs >= 10 -> "W15_day"
        light == LakeLight.DAY && temp >= 30 -> "W14_day"
        else -> "summer_$part"
    }
    if (month in 2..5) return when {
        temp < 5 -> "T13_$part"
        temp < 11 -> "T14_$part"
        light == LakeLight.MORNING && sky == Sky.FOG -> "F01"
        light == LakeLight.MORNING && hazy -> "H01"
        light == LakeLight.DAY && (hazy || grey || recentRain) -> "H02"
        light == LakeLight.DUSK && hazy -> "H03"
        grey && (light == LakeLight.DUSK || light == LakeLight.MORNING) -> "overcast_spring_$part"
        else -> "spring_$part"
    }
    if (temp < 5 || month <= 1 || month == 11) return when {
        light == LakeLight.DUSK || (light == LakeLight.DAY && temp <= 0) -> "T05_$part"
        else -> "T03_$part"
    }
    return when {
        storm && (light == LakeLight.DUSK || light == LakeLight.NIGHT) -> "W08_$part"
        light == LakeLight.NIGHT -> if (hazy || recentRain || rain) "H09" else "autumn_night"
        light == LakeLight.DUSK && rain -> "W06_dusk"
        light == LakeLight.DUSK && hazy -> "W09_dusk"
        light == LakeLight.DUSK && recentRain -> "W07_dusk"
        light == LakeLight.MORNING && hazy -> "H07"
        light == LakeLight.DAY && (rain || hazy) -> "H08"
        grey -> "overcast_autumn_$part"
        else -> "autumn_$part"
    }
}
