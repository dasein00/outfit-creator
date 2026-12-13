package com.dasein.poryadok.logic

import kotlin.math.roundToInt

/** Сожжённые за день калории: активность (шаги или данные Health Connect) плюс тренировки из журнала. */
object Energy {
    /**
     * Активные калории за шаги по скорости ходьбы — метод MET (Компендиум физической активности), см. [WalkEnergy].
     * [paceKmh] — обычный темп: определяется сам по минутам из Health Connect или коротким интервалам счётчика.
     */
    fun stepsKcal(steps: Int, weightKg: Double, heightCm: Double? = null, paceKmh: Double = WalkEnergy.DEFAULT_PACE): Int =
        WalkEnergy.kcalAtPace(steps, weightKg, heightCm, paceKmh).roundToInt()

    /** [rest] — калории покоя (базовый обмен), набежавшие к этому часу; [restDay] — за целые сутки. */
    data class Burned(val total: Int, val activity: Int, val workouts: Int, val fromHealthConnect: Boolean, val rest: Int = 0, val restDay: Int = 0)

    /**
     * Базовый обмен за сутки: из последнего замера весов (если есть и правдоподобен), иначе по формуле Миффлина — Сан-Жеора
     * по росту, возрасту, полу и весу.
     */
    fun restDay(measuredBmr: Double?, male: Boolean, heightCm: Double, age: Int, weightKg: Double): Double =
        measuredBmr?.takeIf { it in 800.0..3500.0 } ?: Nutrition.bmr(male, heightCm, age, weightKg)

    /** Какая часть суток уже прошла (0…1): покой «набегает» равномерно, а не списывается весь с утра. */
    fun dayFractionNow(): Double = java.time.LocalTime.now().toSecondOfDay() / 86400.0

    /**
     * Сожжённое за день = покой (базовый обмен) + шаги/активность + тренировки.
     * Если Health Connect дал активные калории — берём большее из них и оценки по шагам
     * (часы и браслеты считают точнее), затем прибавляем тренировки, записанные в приложении.
     */
    fun burned(
        steps: Int, weightKg: Double, workoutsKcal: Int, hcActiveKcal: Int?,
        heightCm: Double? = null, paceKmh: Double = WalkEnergy.DEFAULT_PACE,
        restDayKcal: Double = 0.0, dayFraction: Double = 1.0,
        movement: Movement.Day? = null,
    ): Burned {
        val est = movement?.kcal ?: stepsKcal(steps, weightKg, heightCm, paceKmh)
        val act = maxOf(est, hcActiveKcal ?: 0)
        val rest = (restDayKcal * dayFraction.coerceIn(0.0, 1.0)).roundToInt()
        return Burned(act + workoutsKcal + rest, act, workoutsKcal, hcActiveKcal != null && hcActiveKcal >= est, rest, restDayKcal.roundToInt())
    }
}
