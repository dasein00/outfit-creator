package com.dasein.poryadok.system

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.util.Log
import androidx.core.content.ContextCompat
import androidx.health.connect.client.HealthConnectClient
import androidx.health.connect.client.permission.HealthPermission
import androidx.health.connect.client.records.ActiveCaloriesBurnedRecord
import androidx.health.connect.client.records.StepsRecord
import androidx.health.connect.client.request.AggregateGroupByDurationRequest
import com.dasein.poryadok.logic.StepHours
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import com.dasein.poryadok.logic.Movement
import com.dasein.poryadok.logic.WalkEnergy
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import androidx.health.connect.client.request.AggregateGroupByPeriodRequest
import androidx.health.connect.client.time.TimeRangeFilter
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.dasein.poryadok.Graph
import com.dasein.poryadok.data.DayEnergy
import com.dasein.poryadok.data.DayLog
import com.dasein.poryadok.logic.Dates
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import java.time.LocalDate
import java.time.Period
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume

/**
 * Шаги из двух источников:
 * 1) Health Connect — туда пишут Mi Fitness, Google Fit, Samsung Health, Huawei Health (через синхронизацию) и др.;
 * 2) встроенный датчик шагов телефона — работает без сторонних приложений, пока DASEIN установлен.
 * В дневник записывается большее из значений, чтобы источники не затирали друг друга.
 */
object Steps {
    private const val TAG = "Steps"
    val READ_STEPS: String = HealthPermission.getReadPermission(StepsRecord::class)
    val READ_ACTIVE: String = HealthPermission.getReadPermission(ActiveCaloriesBurnedRecord::class)
    val HC_PERMISSIONS = setOf(READ_STEPS, READ_ACTIVE)

    enum class HcStatus { AVAILABLE, NEEDS_UPDATE, UNAVAILABLE }

    fun hcStatus(ctx: Context): HcStatus = when (HealthConnectClient.getSdkStatus(ctx)) {
        HealthConnectClient.SDK_AVAILABLE -> HcStatus.AVAILABLE
        HealthConnectClient.SDK_UNAVAILABLE_PROVIDER_UPDATE_REQUIRED -> HcStatus.NEEDS_UPDATE
        else -> HcStatus.UNAVAILABLE
    }

    suspend fun hcGranted(ctx: Context): Boolean = runCatching {
        hcStatus(ctx) == HcStatus.AVAILABLE &&
            READ_STEPS in HealthConnectClient.getOrCreate(ctx).permissionController.getGrantedPermissions()
    }.getOrDefault(false)

    fun hasSensor(ctx: Context): Boolean =
        (ctx.getSystemService(Context.SENSOR_SERVICE) as SensorManager).getDefaultSensor(Sensor.TYPE_STEP_COUNTER) != null

    fun sensorAllowed(ctx: Context): Boolean =
        android.os.Build.VERSION.SDK_INT < 29 ||
            ContextCompat.checkSelfPermission(ctx, Manifest.permission.ACTIVITY_RECOGNITION) == PackageManager.PERMISSION_GRANTED

    /** Шаги по дням из Health Connect за последние [days] дней. */
    suspend fun readHealthConnect(ctx: Context, days: Int = 30): Map<Long, Int> {
        val client = HealthConnectClient.getOrCreate(ctx)
        val start = LocalDate.now().minusDays(days.toLong() - 1).atStartOfDay()
        val end = LocalDate.now().plusDays(1).atStartOfDay()
        val res = client.aggregateGroupByPeriod(
            AggregateGroupByPeriodRequest(
                metrics = setOf(StepsRecord.COUNT_TOTAL),
                timeRangeFilter = TimeRangeFilter.between(start, end),
                timeRangeSlicer = Period.ofDays(1),
            )
        )
        return res.associate { it.startTime.toLocalDate().toEpochDay() to (it.result[StepsRecord.COUNT_TOTAL] ?: 0L).toInt() }
    }

    /** Шаги по минутам за день из Health Connect (1440 значений) — для точного темпа и калорий. */
    suspend fun readHcMinutes(ctx: Context, day: Long): IntArray? {
        val s = Graph.prefs.now()
        if (!s.stepsHc || !hcGranted(ctx)) return null
        return runCatching {
            val client = HealthConnectClient.getOrCreate(ctx)
            val date = LocalDate.ofEpochDay(day)
            val zone = java.time.ZoneId.systemDefault()
            val start = date.atStartOfDay(zone)
            val res = client.aggregateGroupByDuration(
                AggregateGroupByDurationRequest(
                    metrics = setOf(StepsRecord.COUNT_TOTAL),
                    timeRangeFilter = TimeRangeFilter.between(start.toInstant(), date.plusDays(1).atStartOfDay(zone).toInstant()),
                    timeRangeSlicer = java.time.Duration.ofMinutes(1),
                )
            )
            val out = IntArray(1440)
            res.forEach { r ->
                val m = r.startTime.atZone(zone).toLocalTime().toSecondOfDay() / 60
                if (m in 0 until 1440) out[m] += (r.result[StepsRecord.COUNT_TOTAL] ?: 0L).toInt()
            }
            out
        }.onFailure { Log.w(TAG, "minutes", it) }.getOrNull()
    }

    private val minutesLock = Mutex()

    suspend fun refreshMinutes(ctx: Context, day: Long): IntArray? = minutesLock.withLock {
        val minutes = readHcMinutes(ctx, day) ?: return@withLock null
        Graph.prefs.update { it.copy(hcMinutes = Movement.saveMinutes(it.hcMinutes, day, minutes)) }
        minutes
    }

    private suspend fun updatePace(ctx: Context) {
        if (!Graph.prefs.now().stepsHc) return
        val today = Dates.today()
        val current = refreshMinutes(ctx, today) ?: return
        if (System.currentTimeMillis() - paceCheckedAt < 6 * 3600_000L) return
        val previous = (1..2).mapNotNull { refreshMinutes(ctx, today - it) }
        val minutes = (listOf(current) + previous).flatMap { it.asList() }.toIntArray()
        val pace = WalkEnergy.typicalPace(minutes, Graph.dao.profileNow()?.heightCm)
        if (pace != null) Graph.prefs.update { it.copy(walkPace = pace) }
        paceCheckedAt = System.currentTimeMillis()
    }

    /** Активные калории по дням из Health Connect (если разрешено). */
    suspend fun readActiveKcal(ctx: Context, days: Int = 30): Map<Long, Int> {
        val client = HealthConnectClient.getOrCreate(ctx)
        if (READ_ACTIVE !in client.permissionController.getGrantedPermissions()) return emptyMap()
        val start = LocalDate.now().minusDays(days.toLong() - 1).atStartOfDay()
        val end = LocalDate.now().plusDays(1).atStartOfDay()
        val res = client.aggregateGroupByPeriod(
            AggregateGroupByPeriodRequest(
                metrics = setOf(ActiveCaloriesBurnedRecord.ACTIVE_CALORIES_TOTAL),
                timeRangeFilter = TimeRangeFilter.between(start, end),
                timeRangeSlicer = Period.ofDays(1),
            )
        )
        return res.mapNotNull { r ->
            r.result[ActiveCaloriesBurnedRecord.ACTIVE_CALORIES_TOTAL]?.let { r.startTime.toLocalDate().toEpochDay() to it.inKilocalories.toInt() }
        }.toMap()
    }

    /** Текущее значение аппаратного счётчика (шаги с момента включения телефона). */
    private data class Reading(val count: Long, val time: Long)

    private fun reading(event: SensorEvent): Reading {
        val age = android.os.SystemClock.elapsedRealtime() - event.timestamp / 1_000_000L
        return Reading(event.values[0].toLong(), System.currentTimeMillis() - age.coerceAtLeast(0))
    }

    private suspend fun readCounter(ctx: Context): Reading? {
        val sm = ctx.getSystemService(Context.SENSOR_SERVICE) as SensorManager
        val sensor = sm.getDefaultSensor(Sensor.TYPE_STEP_COUNTER) ?: return null
        return withTimeoutOrNull(5_000) {
            suspendCancellableCoroutine { cont ->
                val l = object : SensorEventListener {
                    override fun onSensorChanged(e: SensorEvent) {
                        sm.unregisterListener(this)
                        if (cont.isActive) cont.resume(reading(e))
                    }

                    override fun onAccuracyChanged(s: Sensor?, a: Int) {}
                }
                sm.registerListener(l, sensor, SensorManager.SENSOR_DELAY_NORMAL)
                cont.invokeOnCancellation { sm.unregisterListener(l) }
            }
        }
    }

    private val sensorLock = Mutex()

    suspend fun trackWhileVisible(ctx: Context) {
        if (!sensorAllowed(ctx)) return
        val manager = ctx.getSystemService(Context.SENSOR_SERVICE) as SensorManager
        val sensor = manager.getDefaultSensor(Sensor.TYPE_STEP_COUNTER) ?: return
        callbackFlow<Reading> {
            val listener = object : SensorEventListener {
                override fun onSensorChanged(event: SensorEvent) { trySend(reading(event)) }
                override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}
            }
            if (!manager.registerListener(listener, sensor, SensorManager.SENSOR_DELAY_NORMAL)) close()
            awaitClose { manager.unregisterListener(listener) }
        }.conflate().collect { sample ->
            withContext(Dispatchers.Default) { sampleSensor(ctx, sample) }
        }
    }

    private suspend fun sampleSensor(ctx: Context, live: Reading? = null): Int? = sensorLock.withLock {
        if (!hasSensor(ctx) || !sensorAllowed(ctx)) return@withLock null
        val sample = live ?: readCounter(ctx) ?: return@withLock null
        val s = Graph.prefs.now()
        if (!s.stepsSensor) return@withLock null
        val elapsed = sample.time - s.sensorTime
        val today = Dates.today()
        val saved = if (s.sensorDay == today) s.sensorSteps else 0
        if (elapsed < 0 || (live != null && elapsed < 20_000)) return@withLock saved
        val reset = sample.count < s.sensorLast
        val delta = when {
            s.sensorLast < 0 -> 0
            reset -> sample.count.toInt()
            else -> (sample.count - s.sensorLast).toInt()
        }
        val daySteps = saved + delta
        val hour = Dates.minutesOf(sample.time) / 60
        val cadence = if (reset) null else Movement.cadence(delta, elapsed)
        val pace = if (cadence != null && cadence in 60..140) {
            WalkEnergy.speedKmh(cadence.toDouble(), Graph.dao.profileNow()?.heightCm)
        } else null
        Graph.prefs.update {
            it.copy(
                sensorLast = sample.count, sensorTime = sample.time, sensorDay = today, sensorSteps = daySteps,
                sensorHours = StepHours.add(it.sensorHours, today, hour, delta),
                sensorCadence = Movement.sensorInterval(it.sensorCadence, today, hour, delta, cadence),
                walkPace = if (pace == null) it.walkPace else (it.walkPace * 0.8 + pace * 0.2).coerceIn(2.5, 8.0),
            )
        }
        if (delta > 0 || live == null) store(today, daySteps, "датчик телефона")
        daySteps
    }

    private val storeLock = Mutex()

    private suspend fun store(day: Long, steps: Int, source: String) = storeLock.withLock {
        if (steps <= 0) return@withLock
        val d = Graph.dao.dayLogNow(day) ?: DayLog(day)
        if (steps > d.steps) Graph.dao.upsertDayLog(d.copy(steps = steps))
        Graph.prefs.update { it.copy(stepsSyncedAt = System.currentTimeMillis(), stepsSource = source) }
    }

    /** Синхронизация всех включённых источников. Возвращает шаги за сегодня или null. */
    private var paceCheckedAt = 0L

    suspend fun sync(ctx: Context): Int? {
        val r = syncInner(ctx)
        runCatching { updatePace(ctx) }.onFailure { Log.w(TAG, "pace", it) }
        runCatching { Widgets.refresh(ctx) }
        return r
    }

    private suspend fun syncInner(ctx: Context): Int? {
        val s = Graph.prefs.now()
        var today: Int? = null
        if (s.stepsHc && hcGranted(ctx)) {
            runCatching { readHealthConnect(ctx) }
                .onSuccess { map -> map.forEach { (d, v) -> store(d, v, "Health Connect") }; today = map[Dates.today()] }
                .onFailure { Log.w(TAG, "Health Connect", it) }
            runCatching { readActiveKcal(ctx) }
                .onSuccess { map -> map.forEach { (d, v) -> if (v > 0) Graph.extra.upsertDayEnergy(DayEnergy(d, v)) } }
                .onFailure { Log.w(TAG, "active kcal", it) }
        }
        if (s.stepsSensor) {
            runCatching { sampleSensor(ctx) }
                .onSuccess { v -> if (v != null) { today = maxOf(today ?: 0, v) } }
                .onFailure { Log.w(TAG, "sensor", it) }
        }
        return today
    }

    fun schedule(ctx: Context) {
        val req = PeriodicWorkRequestBuilder<StepsWorker>(15, TimeUnit.MINUTES).build()
        WorkManager.getInstance(ctx).enqueueUniquePeriodicWork("steps", ExistingPeriodicWorkPolicy.KEEP, req)
    }

    fun cancel(ctx: Context) = WorkManager.getInstance(ctx).cancelUniqueWork("steps")

    /** Включить или выключить фоновый замер в зависимости от настроек. */
    suspend fun ensureScheduled(ctx: Context) {
        val s = Graph.prefs.now()
        if (s.stepsSensor || s.stepsHc || s.bodyHc) schedule(ctx) else cancel(ctx)
    }
}

class StepsWorker(ctx: Context, params: WorkerParameters) : CoroutineWorker(ctx, params) {
    override suspend fun doWork(): Result {
        Graph.init(applicationContext)
        runCatching { Steps.sync(applicationContext) }
        // В фоне Health Connect отдаёт данные только при разрешении «чтение в фоне»; без него — при открытии приложения.
        runCatching { Body.syncHealthConnect(applicationContext, 7) }
        return Result.success()
    }
}
