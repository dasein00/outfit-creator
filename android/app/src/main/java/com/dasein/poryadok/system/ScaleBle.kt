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
        runCatching { ad.bluetoothLeScanner.startScan(cb) }.onFailure { say("Не удалось начать поиск: ${it.message}"); return }
        main.post { scanning.value = true }
        say(if (onlyAddress != null) "Жду включения весов…" else "Идёт поиск. Встаньте на весы или нажмите на платформу, чтобы они проснулись.")
        main.postDelayed({ if (scanCb === cb) stopScan(ctx) }, if (onlyAddress != null) 60_000 else 30_000)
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
        gatt = dev.connectGatt(app, false, object : BluetoothGattCallback() {
            private val queue = ArrayDeque<BluetoothGattCharacteristic>()

            override fun onConnectionStateChange(g: BluetoothGatt, status: Int, newState: Int) {
                if (newState == android.bluetooth.BluetoothProfile.STATE_CONNECTED) {
                    stableRaw = null
                    main.post { connected.value = true }
                    say("Подключено, ищу службы…"); g.discoverServices()
                } else {
                    main.post { connected.value = false }
                    say("Отключено (код $status)")
                    runCatching { g.close() }
                    if (gatt === g) gatt = null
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
                val c = queue.removeFirstOrNull() ?: run { say("Готово. Встаньте на весы босыми ногами и дождитесь результата."); return }
                g.setCharacteristicNotification(c, true)
                val d = c.getDescriptor(CCCD)
                if (d == null) { next(g); return }
                @Suppress("DEPRECATION")
                d.value = if (c.properties and BluetoothGattCharacteristic.PROPERTY_NOTIFY != 0) BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE else BluetoothGattDescriptor.ENABLE_INDICATION_VALUE
                @Suppress("DEPRECATION")
                if (!g.writeDescriptor(d)) next(g)
            }

            override fun onDescriptorWrite(g: BluetoothGatt, d: BluetoothGattDescriptor, status: Int) { next(g) }

            @Suppress("DEPRECATION", "OVERRIDE_DEPRECATION")
            override fun onCharacteristicChanged(g: BluetoothGatt, c: BluetoothGattCharacteristic) {
                val v = c.value ?: return
                say("${c.uuid.toString().substring(4, 8)}: ${hex(v)}")
                decode(app, c.uuid, v)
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

    private fun decode(ctx: Context, uuid: UUID, v: ByteArray) {
        val short = uuid.toString().substring(4, 8).lowercase()
        when (short) {
            "ffb2" -> decodeIcomon(ctx, v)
            "2a9d" -> if (v.size >= 3) {   // Weight Measurement
                val flags = v[0].toInt() and 0xFF
                val imperial = flags and 1 != 0
                val raw = u16(v, 1)
                val kg = if (imperial) raw * 0.01 * 0.45359237 else raw * 0.005
                if (kg in 2.0..500.0) saveWeight(ctx, kg, null)
            }
            "2a9c" -> if (v.size >= 4) {   // Body Composition Measurement: жир, %
                val fat = u16(v, 2) * 0.1
                say("жир ${"%.1f".format(fat)} %")
                pendingFat = fat
            }
        }
    }

    /** Последний «устоявшийся» вес из потока весов (в единицах 0,005 кг). */
    private var stableRaw: Int? = null

    /**
     * Фирменный поток весов KT-808 (служба FFB0, характеристика FFB2), кадры по 20 байт `AC 27 …`:
     *  - `06 8D hh ll` — вес идёт, `86 8D hh ll` — вес устоялся; вес = (hh·256+ll) · 0,005 кг;
     *  - `00 …` — идёт замер сопротивления, `01 …` с ненулевыми данными — замер завершён.
     * Вес записывается, когда замер завершён: так не сохраняется «эхо» прошлого взвешивания при подключении.
     */
    private fun decodeIcomon(ctx: Context, v: ByteArray) {
        if (v.size < 8 || (v[0].toInt() and 0xFF) != 0xAC || (v[1].toInt() and 0xFF) != 0x27) return
        val t = v[2].toInt() and 0xFF
        val b3 = v[3].toInt() and 0xFF
        if ((t and 0x7F) == 0x06 && b3 == 0x8D) {
            val raw = ((v[4].toInt() and 0xFF) shl 8) or (v[5].toInt() and 0xFF)
            if (t and 0x80 != 0) stableRaw = raw
        } else if (t == 0x01 && b3 != 0) {
            val raw = stableRaw ?: return
            stableRaw = null
            val kg = raw * 0.005
            if (kg in 5.0..300.0) saveWeight(ctx, kg, null)
        }
    }

    private var pendingFat: Double? = null
    private var lastSaved = 0L

    private fun saveWeight(ctx: Context, kg: Double, fat: Double?) {
        val now = System.currentTimeMillis()
        if (now - lastSaved < 60_000) return
        lastSaved = now
        val f = fat ?: pendingFat
        Graph.scope.launch {
            runCatching {
                Body.save(BodyMetric(at = now, day = Dates.today(), weight = Math.round(kg * 10) / 10.0, fatPct = f, source = "Bluetooth"))
                say("Записан вес: ${"%.1f".format(kg)} кг")
            }
        }
    }

    fun logText(): String = log.joinToString("\n")
}
