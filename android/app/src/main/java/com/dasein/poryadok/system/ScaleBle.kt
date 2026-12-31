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
import android.bluetooth.le.ScanFilter
import android.bluetooth.le.ScanResult
import android.bluetooth.le.ScanSettings
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.core.content.ContextCompat
import com.dasein.poryadok.Graph
import com.dasein.poryadok.data.BodyMetric
import com.dasein.poryadok.data.BodyProfile
import com.dasein.poryadok.logic.Dates
import com.dasein.poryadok.system.ScaleProtocol.Kind
import com.dasein.poryadok.system.ScaleProtocol.Mode
import kotlinx.coroutines.launch

/** Scanner and GATT callbacks share one owner (the main thread). */
@SuppressLint("MissingPermission")
object ScaleBle {
    internal data class Dev(
        val address: String, val name: String, val rssi: Int, val kind: Kind,
        val mode: Mode? = null, val connectable: Boolean = true,
    )
    internal val found = mutableStateListOf<Dev>()
    val log = mutableStateListOf<String>()
    val scanning = mutableStateOf(false)
    val status = mutableStateOf("")
    val connected = mutableStateOf(false)
    val checking = mutableStateOf<String?>(null)
    val listening = mutableStateOf<String?>(null)
    val pending = mutableStateOf<BodyMetric?>(null)
    @Volatile var foreground = false

    private val main = Handler(Looper.getMainLooper())
    private var scanCb: ScanCallback? = null
    private var gatt: BluetoothGatt? = null
    private var retry: Runnable? = null
    private val recent = mutableMapOf<String, Pair<Long, Double>>()
    private data class LastReading(val address: String, val kg: Double, val time: Long)
    private var lastResult: LastReading? = null
    private val selectionRevision = mutableStateOf(0)
    private fun prefs(ctx: Context) = ctx.getSharedPreferences("ui_state", Context.MODE_PRIVATE)
    fun savedAddress(ctx: Context): String? {
        selectionRevision.value
        return prefs(ctx).getString("scale_ble_addr", null)
    }
    fun savedName(ctx: Context): String? = prefs(ctx).getString("scale_ble_name", null)
    internal fun savedMode(ctx: Context): Mode? {
        val stored = prefs(ctx).getString("scale_ble_mode", null)
        return Mode.entries.find { it.name == stored }
    }
    private fun remember(ctx: Context, d: Dev, mode: Mode) {
        prefs(ctx).edit().putString("scale_ble_addr", d.address)
            .putString("scale_ble_name", d.name.ifBlank { mode.label })
            .putString("scale_ble_mode", mode.name).apply()
        selectionRevision.value++
        update(d.copy(kind = Kind.SUPPORTED, mode = mode))
    }

    fun forget(ctx: Context) {
        stopScan(ctx)
        disconnect()
        prefs(ctx).edit().remove("scale_ble_addr").remove("scale_ble_name").remove("scale_ble_mode").apply()
        selectionRevision.value++
        lastResult = null
        recent.clear()
        say("Весы забыты")
    }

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

    private fun update(d: Dev) {
        val i = found.indexOfFirst { it.address == d.address }
        if (i < 0) found.add(d) else if (found[i] != d) found[i] = d
    }

    private fun appearance(bytes: ByteArray?): Int? {
        bytes ?: return null
        var i = 0
        while (i < bytes.size) {
            val length = bytes[i].toInt() and 255
            if (length == 0 || i + length >= bytes.size) break
            if (length == 3 && bytes[i + 1].toInt() == 0x19)
                return (bytes[i + 2].toInt() and 255) or ((bytes[i + 3].toInt() and 255) shl 8)
            i += length + 1
        }
        return null
    }

    private fun broadcast(r: ScanResult): ScaleProtocol.Broadcast? {
        val record = r.scanRecord ?: return null
        record.serviceData?.forEach { (id, data) -> ScaleProtocol.mi(id.uuid, data)?.let { return it } }
        val fields = record.manufacturerSpecificData ?: return null
        for (i in 0 until fields.size()) {
            ScaleProtocol.manufacturer(fields.keyAt(i), fields.valueAt(i), r.device.address)?.let { return it }
        }
        return null
    }

    fun scan(ctx: Context, onlyAddress: String? = null) {
        val app = ctx.applicationContext
        if (!hasPermissions(app)) { say("Нет разрешения на Bluetooth"); return }
        val ad = adapter(app)
        if (ad == null || !app.packageManager.hasSystemFeature(PackageManager.FEATURE_BLUETOOTH_LE)) { say("На этом телефоне нет Bluetooth LE"); return }
        if (!ad.isEnabled) { say("Включите Bluetooth"); return }
        stopScan(app)
        disconnect()
        val known = savedMode(app)
        val selected = savedAddress(app)
        if (onlyAddress == null) { found.clear(); recent.clear() }
        else Graph.scope.launch { profileSnap = runCatching { Graph.dao.profileNow() }.getOrNull() }
        val cb = object : ScanCallback() {
            override fun onScanResult(callbackType: Int, r: ScanResult) {
                if (scanCb !== this) return
                val addr = r.device.address
                if (onlyAddress != null && addr != onlyAddress) return
                val prev = found.firstOrNull { it.address == addr }
                val record = r.scanRecord
                val name = record?.deviceName?.takeIf { it.isNotBlank() } ?: prev?.name?.takeIf { it.isNotBlank() }
                    ?: runCatching { r.device.name }.getOrNull().orEmpty()
                val services = buildSet {
                    record?.serviceUuids?.forEach { add(it.uuid) }
                    record?.serviceData?.keys?.forEach { add(it.uuid) }
                }
                val packet = broadcast(r)
                val hint = ScaleProtocol.classify(name, services, appearance(record?.bytes))
                val mode = packet?.mode ?: prev?.mode ?: known?.takeIf { addr == selected }
                val kind = when {
                    mode != null -> prev?.kind?.takeIf { packet == null && prev.mode == mode } ?: Kind.SUPPORTED
                    prev?.kind == Kind.SCALE || hint == Kind.SCALE -> Kind.SCALE
                    hint == Kind.UNKNOWN && prev != null -> prev.kind
                    else -> hint
                }
                val device = Dev(addr, name, r.rssi, kind, mode, r.isConnectable)
                update(device)
                if (packet != null && onlyAddress == null) {
                    if (packet.kg != null) recent[addr] = SystemClock.elapsedRealtime() to packet.kg
                    else recent.remove(addr)
                }
                // Discovery never collects measurements from passers-by into the diary.
                if (onlyAddress == null) return
                if (packet != null) {
                    if (savedMode(app) == null) remember(app, device, packet.mode)
                    if (packet.mode == known || known == null) packet.kg?.let { receive(addr, it) }
                } else if (known?.broadcast != true && r.isConnectable && kind != Kind.OTHER) {
                    connect(app, device)
                }
            }

            override fun onScanFailed(errorCode: Int) {
                if (scanCb !== this) return
                stopScan(app)
                say("Не удалось найти весы (код $errorCode). Повторите поиск позже.")
            }
        }
        scanCb = cb
        runCatching {
            val scanner = ad.bluetoothLeScanner ?: error("Bluetooth недоступен")
            val filters = onlyAddress?.let { listOf(ScanFilter.Builder().setDeviceAddress(it).build()) }
            val speed = if (onlyAddress == null) ScanSettings.SCAN_MODE_LOW_LATENCY else ScanSettings.SCAN_MODE_BALANCED
            scanner.startScan(filters, ScanSettings.Builder().setScanMode(speed).build(), cb)
        }.onFailure { scanCb = null; say("Не удалось начать поиск: ${it.message}"); return }
        scanning.value = onlyAddress == null
        listening.value = onlyAddress
        say(if (onlyAddress == null) "Идёт поиск весов…" else "Жду сигнал весов. Встаньте на платформу.")
        main.postDelayed({
            if (scanCb === cb) {
                stopScan(app)
                say(if (onlyAddress == null) "Поиск завершён" else "Ожидание завершено. Можно подключиться снова.")
            }
        }, if (onlyAddress != null) 20 * 60_000L else 30_000L)
    }

    fun stopScan(ctx: Context) {
        val cb = scanCb ?: return
        scanCb = null
        runCatching { adapter(ctx)?.bluetoothLeScanner?.stopScan(cb) }
        scanning.value = false
        listening.value = null
    }

    fun autoConnect(ctx: Context) {
        if (Looper.myLooper() != Looper.getMainLooper()) { main.post { autoConnect(ctx) }; return }
        val addr = savedAddress(ctx) ?: return
        if (gatt != null || scanCb != null || !hasPermissions(ctx)) return
        scan(ctx.applicationContext, addr)
    }

    internal fun select(ctx: Context, device: Dev) {
        if (!hasPermissions(ctx)) { say("Нет разрешения на Bluetooth"); return }
        val mode = device.mode
        if (device.kind == Kind.OTHER || device.kind == Kind.UNSUPPORTED) return
        if (mode != null && mode.broadcast) {
            remember(ctx, device, mode)
            scan(ctx.applicationContext, device.address)
            recent.remove(device.address)?.let { (at, weight) ->
                if (SystemClock.elapsedRealtime() - at < 10000) receive(device.address, weight)
            }
        } else if (device.connectable) connect(ctx.applicationContext, device, probe = mode == null)
    }

    private fun connect(app: Context, device: Dev, probe: Boolean = false) {
        val ad = adapter(app) ?: return
        stopScan(app)
        disconnect()
        val address = device.address
        val dev = runCatching { ad.getRemoteDevice(address) }.getOrNull() ?: run { say("Неверный адрес весов"); return }
        checking.value = address
        say("Проверяю службы устройства…")
        resetSession()
        Graph.scope.launch { profileSnap = runCatching { Graph.dao.profileNow() }.getOrNull() }
        val cb = object : BluetoothGattCallback() {
            private val queue = ArrayDeque<Pair<BluetoothGattCharacteristic, Mode>>()
            private val qn = ScaleProtocol.QnSession()
            private var subscribed: Mode? = null
            private var trying: Mode? = null
            private var confirmed = false

            private fun fail(reason: String, unsupported: Boolean = false) {
                if (unsupported) update(device.copy(kind = Kind.UNSUPPORTED, mode = null))
                disconnect()
                say(reason)
            }

            private fun confirm(mode: Mode) {
                if (confirmed) return
                confirmed = true
                remember(app, device, mode)
                connected.value = true
                checking.value = null
                say("Весы подключены · ${mode.label}. Встаньте на платформу.")
            }

            override fun onConnectionStateChange(g: BluetoothGatt, status: Int, newState: Int) {
                main.post {
                    if (gatt !== g) return@post
                    if (newState == android.bluetooth.BluetoothProfile.STATE_CONNECTED && status == BluetoothGatt.GATT_SUCCESS) {
                        if (!runCatching { g.discoverServices() }.getOrDefault(false)) fail("Не удалось проверить службы. Повторите поиск.")
                    } else if (newState == android.bluetooth.BluetoothProfile.STATE_DISCONNECTED || status != 0) {
                        fail("Соединение прервано. Разбудите весы и повторите попытку.")
                        if (foreground && confirmed && savedAddress(app) == address) {
                            retry = Runnable { if (foreground) autoConnect(app) }.also { main.postDelayed(it, 3000) }
                        }
                    }
                }
            }

            override fun onServicesDiscovered(g: BluetoothGatt, status: Int) {
                main.post {
                    if (gatt !== g) return@post
                    if (status != BluetoothGatt.GATT_SUCCESS) { fail("Не удалось проверить службы. Повторите попытку."); return@post }
                    for (service in g.services) {
                        val writable = (service.getCharacteristic(FFB1)?.properties ?: 0) and BluetoothGattCharacteristic.PROPERTY_WRITE != 0
                        for (c in service.characteristics) {
                            val mode = ScaleProtocol.channel(service.uuid, c.uuid, device.name, writable) ?: continue
                            if (c.properties and (BluetoothGattCharacteristic.PROPERTY_NOTIFY or BluetoothGattCharacteristic.PROPERTY_INDICATE) == 0) continue
                            if (c.getDescriptor(CCCD) != null) queue.add(c to mode)
                        }
                    }
                    // Do not send a user profile through a second service when standard weight is available.
                    val candidate = queue.firstOrNull { it.second == Mode.WEIGHT }?.second
                        ?: queue.firstOrNull { it.second == Mode.FIT }?.second ?: queue.firstOrNull()?.second
                    queue.removeAll { it.second != candidate && !(candidate == Mode.WEIGHT && it.second == Mode.BODY) }
                    when {
                        candidate == null -> fail("Поддерживаемой службы весов нет. Устройство не выбрано.", true)
                        probe -> {
                            disconnect()
                            val kind = if (candidate == Mode.WEIGHT || candidate == Mode.FIT) Kind.SUPPORTED else Kind.SCALE
                            update(device.copy(kind = kind, mode = candidate))
                            say("Найден профиль ${candidate.label}. Для получения веса выберите устройство.")
                        }
                        else -> next(g)
                    }
                }
            }

            private fun next(g: BluetoothGatt) {
                val pair = queue.removeFirstOrNull()
                if (pair == null) {
                    val mode = subscribed ?: return fail("Не удалось включить получение замеров. Проверьте сопряжение и повторите попытку.")
                    if (mode == Mode.FIT || mode == Mode.WEIGHT) confirm(mode)
                    else if (!confirmed) say("Проверяю формат замера. Встаньте на весы.")
                    if (mode == Mode.FIT) sendProfile(g)
                    return
                }
                val (c, mode) = pair
                trying = mode
                val started = runCatching {
                    val d = c.getDescriptor(CCCD) ?: return@runCatching false
                    if (!g.setCharacteristicNotification(c, true)) return@runCatching false
                    @Suppress("DEPRECATION")
                    d.value = if (c.properties and BluetoothGattCharacteristic.PROPERTY_NOTIFY != 0)
                        BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE else BluetoothGattDescriptor.ENABLE_INDICATION_VALUE
                    @Suppress("DEPRECATION")
                    g.writeDescriptor(d)
                }.getOrDefault(false)
                if (!started) next(g)
            }

            override fun onDescriptorWrite(g: BluetoothGatt, d: BluetoothGattDescriptor, status: Int) {
                main.post {
                    if (gatt !== g) return@post
                    if (status == BluetoothGatt.GATT_SUCCESS && (subscribed == null || trying == Mode.WEIGHT || trying == Mode.FIT))
                        subscribed = trying
                    next(g)
                }
            }

            override fun onCharacteristicWrite(g: BluetoothGatt, c: BluetoothGattCharacteristic, status: Int) {
                main.post { if (gatt === g && c.uuid == FFB1) writeNext(g) }
            }

            private fun incoming(g: BluetoothGatt, c: BluetoothGattCharacteristic, data: ByteArray) {
                main.post {
                    if (gatt !== g) return@post
                    val mode = ScaleProtocol.channel(c.service.uuid, c.uuid, device.name, true) ?: return@post
                    when (mode) {
                        Mode.FIT -> decodeIcomon(g, data)
                        Mode.QN -> qn.accept(data)?.let { confirm(mode); receive(address, it) }
                        else -> ScaleProtocol.standard(mode, data)?.let {
                            confirm(mode)
                            receive(address, it.kg, it.fat)
                        }
                    }
                }
            }
            @Suppress("DEPRECATION", "OVERRIDE_DEPRECATION")
            override fun onCharacteristicChanged(g: BluetoothGatt, c: BluetoothGattCharacteristic) {
                c.value?.copyOf()?.let { incoming(g, c, it) }
            }
            override fun onCharacteristicChanged(g: BluetoothGatt, c: BluetoothGattCharacteristic, value: ByteArray) = incoming(g, c, value)
        }
        gatt = runCatching { dev.connectGatt(app, false, cb, android.bluetooth.BluetoothDevice.TRANSPORT_LE) }.getOrNull()
        val attempt = gatt
        if (attempt == null) { checking.value = null; say("Подключиться не удалось"); return }
        main.postDelayed({
            if (gatt === attempt && checking.value != null) {
                disconnect()
                say("Весы не передали данные. Разбудите их и повторите проверку.")
            }
        }, 30000)
    }

    fun disconnect() {
        retry?.let { main.removeCallbacks(it) }
        retry = null
        val old = gatt
        gatt = null
        runCatching { old?.disconnect() }
        runCatching { old?.close() }
        connected.value = false
        checking.value = null
    }

    private val CCCD = ScaleProtocol.uuid(0x2902)
    private val FFB0 = ScaleProtocol.fitService
    private val FFB1 = ScaleProtocol.fitWrite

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
        if (!runCatching { g.writeCharacteristic(c) }.getOrDefault(false)) say("Весы не приняли запись")
    }

    /**
     * Фирменный поток весов (служба FFB0, FFB2), кадры по 20 байт `AC 27 … <тип> <сумма>`, тип в байте [18]:
     *  - D5: вес идёт; [2] & 0x80 — вес зафиксирован; вес = 18 бит `[3..5]` в граммах (старшие 6 бит — флаги);
     *  - D0: баланс ног; D6: результат — сопротивление в [4..5] (Ом), [17] — номер формулы состава тела;
     *  - D7: пульс в [3].
     * Формулы состава тела («WLA07») — по открытой реконструкции openScale; на весах этого семейства совпадают с экраном и Fitdays.
     */
    private fun decodeIcomon(g: BluetoothGatt, v: ByteArray) {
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
                receive(g.device.address, kg, ohm = ohm, algo = u(17))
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

    private fun receive(address: String, kg: Double, fat: Double? = null, ohm: Double = 0.0, algo: Int = 0) {
        if (kg !in 2.0..500.0) return
        val time = SystemClock.elapsedRealtime()
        val previous = lastResult
        val duplicate = previous != null && previous.address == address && previous.kg == kg && time - previous.time < 45000
        if (duplicate || pending.value != null) {
            if (duplicate) lastResult = LastReading(address, kg, time)
            val current = pending.value
            if (duplicate && current != null && fat != null && current.fatPct == null)
                pending.value = current.copy(fatPct = fat, fatKg = Math.round(kg * fat / 10) / 10.0)
            return
        }
        lastResult = LastReading(address, kg, time)
        val p = profileSnap ?: BodyProfile()
        val c = if (ohm in 200.0..1200.0 && algo == 0x07) BodyFormula.wla07(kg, p.heightCm.toInt(), ohm, p.age, p.male) else null
        val now = System.currentTimeMillis()
        val hm = p.heightCm / 100
        fun r1(x: Double) = Math.round(x * 10) / 10.0
        val m = BodyMetric(
            at = now, day = Dates.today(), weight = r1(kg), source = "Bluetooth",
            fatPct = fat ?: c?.fat, fatKg = (fat ?: c?.fat)?.let { r1(kg * it / 100) },
            musclePct = c?.muscle, muscleKg = c?.let { r1(kg * it.muscle / 100) },
            waterPct = c?.water, waterKg = c?.let { r1(kg * it.water / 100) },
            proteinPct = c?.let { r1(it.muscle - it.water) }, proteinKg = c?.let { r1(kg * (it.muscle - it.water) / 100) },
            boneKg = c?.bone, leanKg = c?.let { r1(kg * (100 - it.fat) / 100) },
            scaleBmi = if (hm > 0.5) r1(kg / (hm * hm)) else null,
            idealWeight = if (hm > 0.5) r1(22 * hm * hm) else null,
            heightCm = p.heightCm,
        )
        say("Взвешивание: ${"%.1f".format(kg)} кг" + (c?.let { ", жир ${it.fat} %, вода ${it.water} %, мышцы ${it.muscle} %, кость ${it.bone} кг" } ?: "") + if (ohm > 0) " (сопротивление ${ohm.toInt()} Ом)" else "")
        pending.value = m
    }

    /** Пользователь нажал «Сохранить» в карточке взвешивания. */
    fun savePending(m: BodyMetric) {
        pending.value = null
        Graph.scope.launch { runCatching { Body.save(m); say("Замер сохранён") } }
    }

    fun discardPending() { pending.value = null; say("Замер удалён") }

    fun logText(): String = log.joinToString("\n")
}
