package com.dasein.poryadok.system

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattCallback
import android.bluetooth.BluetoothGattCharacteristic
import android.bluetooth.BluetoothGattDescriptor
import android.bluetooth.BluetoothManager
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanResult
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.core.content.ContextCompat
import com.dasein.poryadok.Graph
import com.dasein.poryadok.data.BodyMetric
import com.dasein.poryadok.data.BodyProfile
import com.dasein.poryadok.logic.Dates
import kotlinx.coroutines.launch
import java.util.UUID

/**
 * Весы по Bluetooth LE напрямую (без Fitdays): поиск, подключение, запись замера.
 *
 * Разбираются стандартные профили (Weight Scale 0x181D, Body Composition 0x181B). Фирменный формат весов
 * Fitdays/Icomon у разных моделей свой, поэтому всё, что приходит от весов, пишется в журнал (hex) —
 * по нему формат подгоняется под конкретные весы.
 */
@SuppressLint("MissingPermission")
object ScaleBle {
    data class Dev(val address: String, val name: String, val rssi: Int, val adv: String)

    val found = mutableStateListOf<Dev>()
    val log = mutableStateListOf<String>()
    val scanning = mutableStateOf(false)
    val status = mutableStateOf("")
    val connected = mutableStateOf(false)

    /** Взвешивание, ожидающее решения пользователя: карточка с показателями (сохранить / удалить). */
    val pending = mutableStateOf<BodyMetric?>(null)
    @Volatile var foreground = false

    private val main = Handler(Looper.getMainLooper())
    private var scanCb: ScanCallback? = null
    private var gatt: BluetoothGatt? = null
    private var lastAdv = HashMap<String, String>()
    private var autoTarget: String? = null

    private fun prefs(ctx: Context) = ctx.getSharedPreferences("ui_state", Context.MODE_PRIVATE)
    fun savedAddress(ctx: Context): String? = prefs(ctx).getString("scale_ble_addr", null)
    fun savedName(ctx: Context): String? = prefs(ctx).getString("scale_ble_name", null)
    fun forget(ctx: Context) { prefs(ctx).edit().remove("scale_ble_addr").remove("scale_ble_name").apply(); disconnect(); say("Весы забыты") }

    fun permissions(): Array<String> =
        if (Build.VERSION.SDK_INT >= 31) arrayOf(Manifest.permission.BLUETOOTH_SCAN, Manifest.permission.BLUETOOTH_CONNECT)
        else arrayOf(Manifest.permission.ACCESS_FINE_LOCATION)

    fun hasPermissions(ctx: Context) = permissions().all { ContextCompat.checkSelfPermission(ctx, it) == PackageManager.PERMISSION_GRANTED }

    private fun adapter(ctx: Context): BluetoothAdapter? = (ctx.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager)?.adapter

    fun say(s: String) {
        main.post {
            status.value = s
            log.add(java.text.SimpleDateFormat("HH:mm:ss", java.util.Locale.getDefault()).format(java.util.Date()) + "  " + s)
            while (log.size > 400) log.removeAt(0)
        }
    }

    private fun hex(b: ByteArray?) = b?.joinToString(" ") { "%02X".format(it) } ?: ""

    // ---------- Поиск ----------

    fun scan(ctx: Context, onlyAddress: String? = null) {
        val ad = adapter(ctx)
        if (ad == null || !ctx.packageManager.hasSystemFeature(PackageManager.FEATURE_BLUETOOTH_LE)) { say("На этом телефоне нет Bluetooth LE"); return }
        if (!ad.isEnabled) { say("Включите Bluetooth"); return }
        if (!hasPermissions(ctx)) { say("Нет разрешения на Bluetooth"); return }
        stopScan(ctx)
        autoTarget = onlyAddress
        main.post { found.clear() }
        lastAdv.clear()
        val cb = object : ScanCallback() {
            override fun onScanResult(callbackType: Int, r: ScanResult) {
                val addr = r.device.address
                val name = r.scanRecord?.deviceName ?: runCatching { r.device.name }.getOrNull() ?: ""
                val adv = hex(r.scanRecord?.bytes)
                main.post {
                    val d = Dev(addr, name, r.rssi, adv)
                    val i = found.indexOfFirst { it.address == addr }
                    if (i >= 0) found[i] = d else found.add(d)
                }
                // Многие весы отдают вес прямо в рекламных пакетах — пишем их в журнал для выбранных весов.
                val watch = onlyAddress ?: savedAddress(ctx)
                if (addr == watch && lastAdv[addr] != adv) { lastAdv[addr] = adv; say("adv $addr: $adv") }
                if (onlyAddress != null && addr == onlyAddress && gatt == null) { stopScan(ctx); connect(ctx, addr, false) }
            }
            override fun onScanFailed(errorCode: Int) { say("Ошибка поиска: $errorCode") }
        }
        scanCb = cb
        runCatching {
            if (onlyAddress != null) ad.bluetoothLeScanner.startScan(
                listOf(android.bluetooth.le.ScanFilter.Builder().setDeviceAddress(onlyAddress).build()),
                android.bluetooth.le.ScanSettings.Builder().setScanMode(android.bluetooth.le.ScanSettings.SCAN_MODE_BALANCED).build(), cb,
            ) else ad.bluetoothLeScanner.startScan(cb)
        }.onFailure { say("Не удалось начать поиск: ${it.message}"); return }
        main.post { scanning.value = true }
        say(if (onlyAddress != null) "Жду включения весов…" else "Идёт поиск. Встаньте на весы или нажмите на платформу, чтобы они проснулись.")
        main.postDelayed({ if (scanCb === cb) stopScan(ctx) }, if (onlyAddress != null) 20 * 60_000L else 30_000L)
    }

    fun stopScan(ctx: Context) {
        val cb = scanCb ?: return
        scanCb = null
        runCatching { adapter(ctx)?.bluetoothLeScanner?.stopScan(cb) }
        main.post { scanning.value = false }
    }

    /** При открытии приложения: если весы уже выбраны — ждём их и подключаемся сами. */
    fun autoConnect(ctx: Context) {
        val addr = savedAddress(ctx) ?: return
        if (gatt != null || scanning.value || !hasPermissions(ctx)) return
        scan(ctx.applicationContext, addr)
    }

    // ---------- Подключение ----------

    fun connect(ctx: Context, address: String, remember: Boolean = true) {
        val ad = adapter(ctx) ?: return
        stopScan(ctx)
        disconnect()
        val dev = runCatching { ad.getRemoteDevice(address) }.getOrNull() ?: run { say("Неверный адрес весов"); return }
        if (remember) prefs(ctx).edit().putString("scale_ble_addr", address)
            .putString("scale_ble_name", found.firstOrNull { it.address == address }?.name.orEmpty()).apply()
        say("Подключаюсь к $address…")
        val app = ctx.applicationContext
        Graph.scope.launch { profileSnap = runCatching { Graph.dao.profileNow() }.getOrNull() ?: BodyProfile() }
        gatt = dev.connectGatt(app, false, object : BluetoothGattCallback() {
            private val queue = ArrayDeque<BluetoothGattCharacteristic>()

            override fun onConnectionStateChange(g: BluetoothGatt, status: Int, newState: Int) {
                if (newState == android.bluetooth.BluetoothProfile.STATE_CONNECTED) {
                    resetSession()
                    main.post { connected.value = true }
                    say("Подключено, ищу службы…"); g.discoverServices()
                } else {
                    main.post { connected.value = false }
                    say("Отключено (код $status)")
                    runCatching { g.close() }
                    if (gatt === g) gatt = null
                    if (foreground && savedAddress(app) != null) main.postDelayed({ autoConnect(app) }, 3000)
                }
            }

            override fun onServicesDiscovered(g: BluetoothGatt, status: Int) {
                for (s in g.services) {
                    say("служба ${s.uuid}")
                    for (c in s.characteristics) {
                        val p = c.properties
                        val flags = buildList {
                            if (p and BluetoothGattCharacteristic.PROPERTY_READ != 0) add("read")
                            if (p and BluetoothGattCharacteristic.PROPERTY_WRITE != 0 || p and BluetoothGattCharacteristic.PROPERTY_WRITE_NO_RESPONSE != 0) add("write")
                            if (p and BluetoothGattCharacteristic.PROPERTY_NOTIFY != 0) add("notify")
                            if (p and BluetoothGattCharacteristic.PROPERTY_INDICATE != 0) add("indicate")
                        }
                        say("   ${c.uuid} [${flags.joinToString(",")}]")
                        if (p and (BluetoothGattCharacteristic.PROPERTY_NOTIFY or BluetoothGattCharacteristic.PROPERTY_INDICATE) != 0) queue.add(c)
                    }
                }
                next(g)
            }

            private fun next(g: BluetoothGatt) {
                val c = queue.removeFirstOrNull() ?: run {
                    say("Готово. Встаньте на весы босыми ногами и дождитесь результата.")
                    sendProfile(g)
                    return
                }
                g.setCharacteristicNotification(c, true)
                val d = c.getDescriptor(CCCD)
                if (d == null) { next(g); return }
                @Suppress("DEPRECATION")
                d.value = if (c.properties and BluetoothGattCharacteristic.PROPERTY_NOTIFY != 0) BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE else BluetoothGattDescriptor.ENABLE_INDICATION_VALUE
                @Suppress("DEPRECATION")
                if (!g.writeDescriptor(d)) next(g)
            }

            override fun onDescriptorWrite(g: BluetoothGatt, d: BluetoothGattDescriptor, status: Int) { next(g) }

            override fun onCharacteristicWrite(g: BluetoothGatt, c: BluetoothGattCharacteristic, status: Int) {
                if (c.uuid == FFB1) writeNext(g)
            }

            @Suppress("DEPRECATION", "OVERRIDE_DEPRECATION")
            override fun onCharacteristicChanged(g: BluetoothGatt, c: BluetoothGattCharacteristic) {
                val v = c.value ?: return
                say("${c.uuid.toString().substring(4, 8)}: ${hex(v)}")
                decode(app, g, c.uuid, v)
            }
        })
    }

    fun disconnect() {
        runCatching { gatt?.disconnect(); gatt?.close() }
        gatt = null
        main.post { connected.value = false }
    }

    // ---------- Разбор стандартных профилей ----------

    private val CCCD: UUID = UUID.fromString("00002902-0000-1000-8000-00805f9b34fb")
    private fun u16(v: ByteArray, i: Int) = (v[i].toInt() and 0xFF) or ((v[i + 1].toInt() and 0xFF) shl 8)

    private fun decode(ctx: Context, g: BluetoothGatt, uuid: UUID, v: ByteArray) {
        val short = uuid.toString().substring(4, 8).lowercase()
        when (short) {
            "ffb2" -> decodeIcomon(ctx, g, v)
            "2a9d" -> if (v.size >= 3) {   // Weight Measurement
                val flags = v[0].toInt() and 0xFF
                val imperial = flags and 1 != 0
                val raw = u16(v, 1)
                val kg = if (imperial) raw * 0.01 * 0.45359237 else raw * 0.005
                if (kg in 2.0..500.0) saveResult(ctx, kg, 0.0, 0)
            }
            "2a9c" -> if (v.size >= 4) {   // Body Composition Measurement: жир, %
                val fat = u16(v, 2) * 0.1
                say("жир ${"%.1f".format(fat)} %")
            }
        }
    }

    private val FFB0: UUID = UUID.fromString("0000ffb0-0000-1000-8000-00805f9b34fb")
    private val FFB1: UUID = UUID.fromString("0000ffb1-0000-1000-8000-00805f9b34fb")

    @Volatile private var profileSnap: BodyProfile? = null
    private val outFrames = ArrayDeque<ByteArray>()
    private var lockKg = 0.0
    private var resultDone = false

    private fun resetSession() {
        lockKg = 0.0
        resultDone = false
        outFrames.clear()
    }

    private fun frame(vararg head: Int, tail: Int, sum: Boolean): ByteArray {
        val f = ByteArray(20)
        head.forEachIndexed { i, b -> f[i] = b.toByte() }
        f[18] = tail.toByte()
        if (sum) { var t = 0; for (i in 2..18) t += f[i].toInt() and 0xFF; f[19] = (t and 0xFF).toByte() }
        return f
    }

    /**
     * Как Fitdays: после подписки на FFB2 отправляем на весы профиль (время, рост, возраст, пол) — «D0», потом «DF 01», потом
     * «D0» ещё раз. Без этого весы не считают состав тела и показывают прочерки.
     */
    private fun sendProfile(g: BluetoothGatt) {
        if (g.getService(FFB0)?.getCharacteristic(FFB1) == null) return
        val p = profileSnap ?: BodyProfile()
        val t = System.currentTimeMillis() / 1000
        val d0 = frame(0xAC, 0x27, ((t shr 24) and 0xFF).toInt(), ((t shr 16) and 0xFF).toInt(), ((t shr 8) and 0xFF).toInt(), (t and 0xFF).toInt(),
            0x08, 0x00, 0x00, p.heightCm.toInt().coerceIn(0, 255), 0, 0, p.age.coerceIn(0, 255), if (p.male) 1 else 2, 0, 0, 0x03, tail = 0xD0, sum = true)
        val df = ByteArray(20).also { it[0] = 0xAC.toByte(); it[1] = 0x27; it[2] = 0x01; it[18] = 0xDF.toByte(); it[19] = 0xE0.toByte() }
        outFrames.clear()
        outFrames.add(d0); outFrames.add(df); outFrames.add(d0)
        say("Отправляю на весы рост ${p.heightCm.toInt()} см, возраст ${p.age}, ${if (p.male) "мужчина" else "женщина"}")
        writeNext(g)
    }

    private fun writeNext(g: BluetoothGatt) {
        val c = g.getService(FFB0)?.getCharacteristic(FFB1) ?: return
        val f = outFrames.removeFirstOrNull() ?: return
        c.writeType = BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT
        @Suppress("DEPRECATION")
        c.value = f
        @Suppress("DEPRECATION")
        if (!g.writeCharacteristic(c)) say("Весы не приняли запись")
    }

    /**
     * Фирменный поток весов (служба FFB0, FFB2), кадры по 20 байт `AC 27 … <тип> <сумма>`, тип в байте [18]:
     *  - D5: вес идёт; [2] & 0x80 — вес зафиксирован; вес = 18 бит `[3..5]` в граммах (старшие 6 бит — флаги);
     *  - D0: баланс ног; D6: результат — сопротивление в [4..5] (Ом), [17] — номер формулы состава тела;
     *  - D7: пульс в [3].
     * Формулы состава тела («WLA07») — по открытой реконструкции openScale; на весах этого семейства совпадают с экраном и Fitdays.
     */
    private fun decodeIcomon(ctx: Context, g: BluetoothGatt, v: ByteArray) {
        if (v.size < 20 || (v[0].toInt() and 0xFF) != 0xAC || (v[1].toInt() and 0xFF) != 0x27) return
        val t = v[2].toInt() and 0xFF
        val type = v[18].toInt() and 0xFF
        fun u(i: Int) = v[i].toInt() and 0xFF
        when (type) {
            0xD5 -> {
                val grams = ((u(3) shl 16) or (u(4) shl 8) or u(5)) and 0x3FFFF
                if (t and 0x80 != 0) { lockKg = grams / 1000.0 }
                else if (resultDone) { resultDone = false; lockKg = 0.0 }   // новое взвешивание
            }
            0xD6 -> if (t == 0x01) {
                outFrames.add(ByteArray(20).also { it[0] = 0xAC.toByte(); it[1] = 0x27; it[2] = 0x04; it[3] = 0xD6.toByte(); it[18] = 0xDF.toByte(); it[19] = 0xB9.toByte() })
                if (outFrames.size == 1) writeNext(g)
                val own = if (u(7) and 0x80 != 0) (((u(8) shl 16) or (u(9) shl 8) or u(10)) and 0x3FFFF) / 1000.0 else 0.0
                val kg = if (own > 0) own else lockKg
                if (kg <= 0 || resultDone) return
                resultDone = true
                val raw = (u(4) shl 8) or u(5)
                val ohm = if (raw < 1500) raw.toDouble() else maxOf(0.0, (raw - 1000 - 4 * kg) / 6.0)
                saveResult(ctx, kg, ohm, u(17))
            }
            0xD7 -> {
                val hr = u(3)
                if (hr in 30..220) main.post {
                    val m = pending.value
                    if (m != null && m.heartRate == null) pending.value = m.copy(heartRate = hr.toDouble())
                    say("Пульс: $hr уд/мин")
                }
            }
        }
    }

    private fun saveResult(ctx: Context, kg: Double, ohm: Double, algo: Int) {
        val p = profileSnap ?: BodyProfile()
        val c = if (ohm in 200.0..1200.0 && algo == 0x07) BodyFormula.wla07(kg, p.heightCm.toInt(), ohm, p.age, p.male) else null
        val now = System.currentTimeMillis()
        val hm = p.heightCm / 100
        fun r1(x: Double) = Math.round(x * 10) / 10.0
        val m = BodyMetric(
            at = now, day = Dates.today(), weight = r1(kg), source = "Bluetooth",
            fatPct = c?.fat, fatKg = c?.let { r1(kg * it.fat / 100) },
            musclePct = c?.muscle, muscleKg = c?.let { r1(kg * it.muscle / 100) },
            waterPct = c?.water, waterKg = c?.let { r1(kg * it.water / 100) },
            proteinPct = c?.let { r1(it.muscle - it.water) }, proteinKg = c?.let { r1(kg * (it.muscle - it.water) / 100) },
            boneKg = c?.bone, leanKg = c?.let { r1(kg * (100 - it.fat) / 100) },
            scaleBmi = if (hm > 0.5) r1(kg / (hm * hm)) else null,
            idealWeight = if (hm > 0.5) r1(22 * hm * hm) else null,
            heightCm = p.heightCm,
        )
        say("Взвешивание: ${"%.1f".format(kg)} кг" + (c?.let { ", жир ${it.fat} %, вода ${it.water} %, мышцы ${it.muscle} %, кость ${it.bone} кг" } ?: "") + " (сопротивление ${ohm.toInt()} Ом)")
        main.post { pending.value = m }
    }

    /** Пользователь нажал «Сохранить» в карточке взвешивания. */
    fun savePending(m: BodyMetric) {
        pending.value = null
        Graph.scope.launch { runCatching { Body.save(m); say("Замер сохранён") } }
    }

    fun discardPending() { pending.value = null; say("Замер удалён") }

    fun logText(): String = log.joinToString("\n")
}
