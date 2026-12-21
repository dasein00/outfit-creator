package com.dasein.poryadok.logic

import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.temporal.ChronoUnit

internal enum class LakeLight { MORNING, DAY, DUSK, NIGHT }

internal data class LakeScene(val season: String, val light: LakeLight) {
    val file get() = season + "_" + light.name.lowercase()
}

internal fun WeatherData.lakeScene(instant: Instant): LakeScene {
    val zone = runCatching { ZoneId.of(timezone) }.getOrElse { ZoneId.systemDefault() }
    val local = instant.atZone(zone)
    val month = (local.monthValue + if (lat < 0) 6 else 0) % 12
    val season = listOf("winter", "spring", "summer", "autumn")[month / 3]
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
    return LakeScene(season, light)
}
