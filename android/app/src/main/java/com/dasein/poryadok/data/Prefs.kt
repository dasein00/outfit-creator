package com.dasein.poryadok.data

import android.content.Context
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.doublePreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.store by preferencesDataStore("settings")

@kotlinx.serialization.Serializable
data class Settings(
    val theme: String = "system",
    val accent: Int = 0,
    val name: String = "",
    val currency: String = "₽",
    val pinHash: String = "",
    val biometric: Boolean = false,
    val focusWork: Int = 25,
    val focusBreak: Int = 5,
    val focusLong: Int = 15,
    val summaryHour: Int = 8,
    val summaryOn: Boolean = true,
    val eveningReviewOn: Boolean = true,
    val lastRecurringDay: Long = 0,
    val wardrobeSeed: Int = 0,
    val onboarded: Boolean = false,
    val focusEndsAt: Long = 0,
    val focusPhase: String = "",
    val focusTaskId: Long = 0,
    val focusCycle: Int = 0,
    val stepsHc: Boolean = false,
    /** Обычный темп ходьбы, км/ч — для расчёта калорий по шагам. */
    val walkPace: Double = 4.8,
    /** Совместимость со старыми резервными копиями. */
    val walkPaceAuto: Boolean = true,
    val stepsSensor: Boolean = false,
    val sensorLast: Long = -1L,
    val sensorDay: Long = 0L,
    val sensorSteps: Int = 0,
    /** Шаги с датчика по часам за последние дни (см. StepHours). */
    val sensorTime: Long = 0L,
    val sensorCadence: String = "",
    val hcMinutes: String = "",
    val sensorHours: String = "",
    val stepsSyncedAt: Long = 0L,
    val stepsSource: String = "",
    val sberOn: Boolean = false,
    val sberImported: Int = 0,
    val sberLastAt: Long = 0L,
    val glyphsMigrated: Boolean = false,
    val sleepAuto: Boolean = false,
    val bodyHc: Boolean = false,
    val kinopoiskToken: String = "",
    /** Бесплатный ключ TMDB (themoviedb.org → Настройки → API): русские названия и описания, много дорам. */
    val tmdbToken: String = "",
    val factsHistory: String = "",
    val factsPos: Int = 0,
    val factsRound: Int = 0,
    /** Small Talks: выбранные сферы фактов (через запятую, пусто — все) и избранное. */
    val talkSpheres: String = "",
    val talkFavorites: String = "",
    /** Холодильник для подбора рецептов: logic.Fridge.encode. */
    val fridge: String = "",
    /** Small Talks: свои истории из конструктора. */
    val talkStories: String = "",
)

class Prefs(private val context: Context) {
    private object K {
        val theme = stringPreferencesKey("theme")
        val accent = intPreferencesKey("accent")
        val name = stringPreferencesKey("name")
        val currency = stringPreferencesKey("currency")
        val pinHash = stringPreferencesKey("pinHash")
        val biometric = booleanPreferencesKey("biometric")
        val focusWork = intPreferencesKey("focusWork")
        val focusBreak = intPreferencesKey("focusBreak")
        val focusLong = intPreferencesKey("focusLong")
        val summaryHour = intPreferencesKey("summaryHour")
        val summaryOn = booleanPreferencesKey("summaryOn")
        val eveningReviewOn = booleanPreferencesKey("eveningReviewOn")
        val lastRecurringDay = longPreferencesKey("lastRecurringDay")
        val wardrobeSeed = intPreferencesKey("wardrobeSeed")
        val onboarded = booleanPreferencesKey("onboarded")
        val focusEndsAt = longPreferencesKey("focusEndsAt")
        val focusPhase = stringPreferencesKey("focusPhase")
        val focusTaskId = longPreferencesKey("focusTaskId")
        val focusCycle = intPreferencesKey("focusCycle")
        val stepsHc = booleanPreferencesKey("stepsHc")
        val walkPace = doublePreferencesKey("walkPace")
        val walkPaceAuto = booleanPreferencesKey("walkPaceAuto")
        val stepsSensor = booleanPreferencesKey("stepsSensor")
        val sensorLast = longPreferencesKey("sensorLast")
        val sensorDay = longPreferencesKey("sensorDay")
        val sensorTime = longPreferencesKey("sensorTime")
        val sensorCadence = stringPreferencesKey("sensorCadence")
        val hcMinutes = stringPreferencesKey("hcMinutes")
        val sensorHours = stringPreferencesKey("sensorHours")
        val sensorSteps = intPreferencesKey("sensorSteps")
        val stepsSyncedAt = longPreferencesKey("stepsSyncedAt")
        val stepsSource = stringPreferencesKey("stepsSource")
        val sberOn = booleanPreferencesKey("sberOn")
        val sberImported = intPreferencesKey("sberImported")
        val sberLastAt = longPreferencesKey("sberLastAt")
        val glyphsMigrated = booleanPreferencesKey("glyphsMigrated")
        val sleepAuto = booleanPreferencesKey("sleepAuto")
        val bodyHc = booleanPreferencesKey("bodyHc")
        val kinopoiskToken = stringPreferencesKey("kinopoiskToken")
        val tmdbToken = stringPreferencesKey("tmdbToken")
        val factsHistory = stringPreferencesKey("factsHistory")
        val factsPos = intPreferencesKey("factsPos")
        val factsRound = intPreferencesKey("factsRound")
        val talkSpheres = stringPreferencesKey("talkSpheres")
        val talkFavorites = stringPreferencesKey("talkFavorites")
        val fridge = stringPreferencesKey("fridge")
        val talkStories = stringPreferencesKey("talkStories")
    }

    val settings: Flow<Settings> = context.store.data.map { p -> p.toSettings() }

    suspend fun now(): Settings = settings.first()

    private fun Preferences.toSettings() = Settings(
        theme = this[K.theme] ?: "system",
        accent = this[K.accent] ?: 0,
        name = this[K.name] ?: "",
        currency = this[K.currency] ?: "₽",
        pinHash = this[K.pinHash] ?: "",
        biometric = this[K.biometric] ?: false,
        focusWork = this[K.focusWork] ?: 25,
        focusBreak = this[K.focusBreak] ?: 5,
        focusLong = this[K.focusLong] ?: 15,
        summaryHour = this[K.summaryHour] ?: 8,
        summaryOn = this[K.summaryOn] ?: true,
        eveningReviewOn = this[K.eveningReviewOn] ?: true,
        lastRecurringDay = this[K.lastRecurringDay] ?: 0,
        wardrobeSeed = this[K.wardrobeSeed] ?: 0,
        onboarded = this[K.onboarded] ?: false,
        focusEndsAt = this[K.focusEndsAt] ?: 0,
        focusPhase = this[K.focusPhase] ?: "",
        focusTaskId = this[K.focusTaskId] ?: 0,
        focusCycle = this[K.focusCycle] ?: 0,
        stepsHc = this[K.stepsHc] ?: false,
        walkPace = if (this[K.walkPaceAuto] == false) 4.8 else this[K.walkPace] ?: 4.8,
        sensorTime = this[K.sensorTime] ?: 0L,
        sensorCadence = this[K.sensorCadence] ?: "",
        hcMinutes = this[K.hcMinutes] ?: "",
        stepsSensor = this[K.stepsSensor] ?: false,
        sensorLast = this[K.sensorLast] ?: -1L,
        sensorDay = this[K.sensorDay] ?: 0L,
        sensorSteps = this[K.sensorSteps] ?: 0,
        sensorHours = this[K.sensorHours] ?: "",
        stepsSyncedAt = this[K.stepsSyncedAt] ?: 0L,
        stepsSource = this[K.stepsSource] ?: "",
        sberOn = this[K.sberOn] ?: false,
        sberImported = this[K.sberImported] ?: 0,
        sberLastAt = this[K.sberLastAt] ?: 0L,
        glyphsMigrated = this[K.glyphsMigrated] ?: false,
        sleepAuto = this[K.sleepAuto] ?: false,
        bodyHc = this[K.bodyHc] ?: false,
        kinopoiskToken = this[K.kinopoiskToken] ?: "",
        tmdbToken = this[K.tmdbToken] ?: "",
        factsHistory = this[K.factsHistory] ?: "",
        factsPos = this[K.factsPos] ?: 0,
        factsRound = this[K.factsRound] ?: 0,
        talkSpheres = this[K.talkSpheres] ?: "",
        talkFavorites = this[K.talkFavorites] ?: "",
        fridge = this[K.fridge] ?: "",
        talkStories = this[K.talkStories] ?: "",
    )

    suspend fun update(block: (Settings) -> Settings) {
        context.store.edit { p ->
            val s = block(p.toSettings())
            p[K.theme] = s.theme
            p[K.accent] = s.accent
            p[K.name] = s.name
            p[K.currency] = s.currency
            p[K.pinHash] = s.pinHash
            p[K.biometric] = s.biometric
            p[K.focusWork] = s.focusWork
            p[K.focusBreak] = s.focusBreak
            p[K.focusLong] = s.focusLong
            p[K.summaryHour] = s.summaryHour
            p[K.summaryOn] = s.summaryOn
            p[K.eveningReviewOn] = s.eveningReviewOn
            p[K.lastRecurringDay] = s.lastRecurringDay
            p[K.wardrobeSeed] = s.wardrobeSeed
            p[K.onboarded] = s.onboarded
            p[K.focusEndsAt] = s.focusEndsAt
            p[K.focusPhase] = s.focusPhase
            p[K.focusTaskId] = s.focusTaskId
            p[K.focusCycle] = s.focusCycle
            p[K.stepsHc] = s.stepsHc
            p[K.walkPace] = s.walkPace
            p[K.walkPaceAuto] = true
            p[K.sensorTime] = s.sensorTime
            p[K.sensorCadence] = s.sensorCadence
            p[K.hcMinutes] = s.hcMinutes
            p[K.stepsSensor] = s.stepsSensor
            p[K.sensorLast] = s.sensorLast
            p[K.sensorDay] = s.sensorDay
            p[K.sensorSteps] = s.sensorSteps
            p[K.sensorHours] = s.sensorHours
            p[K.stepsSyncedAt] = s.stepsSyncedAt
            p[K.stepsSource] = s.stepsSource
            p[K.sberOn] = s.sberOn
            p[K.sberImported] = s.sberImported
            p[K.sberLastAt] = s.sberLastAt
            p[K.glyphsMigrated] = s.glyphsMigrated
            p[K.sleepAuto] = s.sleepAuto
            p[K.bodyHc] = s.bodyHc
            p[K.kinopoiskToken] = s.kinopoiskToken
            p[K.tmdbToken] = s.tmdbToken
            p[K.factsHistory] = s.factsHistory
            p[K.factsPos] = s.factsPos
            p[K.factsRound] = s.factsRound
            p[K.talkSpheres] = s.talkSpheres
            p[K.talkFavorites] = s.talkFavorites
            p[K.fridge] = s.fridge
            p[K.talkStories] = s.talkStories
        }
    }
}
