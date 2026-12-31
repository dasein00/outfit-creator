package com.dasein.poryadok.system

import java.util.UUID

/** Protocol evidence is independent of the product name. A name alone only suggests a candidate. */
internal object ScaleProtocol {
    fun uuid(id: Int): UUID = UUID.fromString("0000${id.toString(16).padStart(4, '0')}-0000-1000-8000-00805f9b34fb")
    val weightService = uuid(0x181d)
    val bodyService = uuid(0x181b)
    val fitService = uuid(0xffb0)
    val fitWrite = uuid(0xffb1)
    private val weight = uuid(0x2a9d)
    private val body = uuid(0x2a9c)
    private val fitRead = uuid(0xffb2)
    private val qnPorts = mapOf(uuid(0xffe0) to uuid(0xffe1), uuid(0xfff0) to uuid(0xfff1))

    enum class Mode(val label: String, val broadcast: Boolean = false) {
        WEIGHT("Bluetooth Weight Scale"), BODY("Bluetooth Body Composition"),
        FIT("Fitdays / Icomon"), QN("QN / Renpho"),
        MI1("Mi Scale", true), MI2("Mi Scale 2", true),
        OK20("OKOK V20", true), OK11("OKOK V11", true), OKC0("OKOK C0", true),
        YUNMAI("Yunmai X", true), SCALEUP("Scale Up", true)
    }

    enum class Kind { SUPPORTED, SCALE, POSSIBLE, UNKNOWN, OTHER, UNSUPPORTED }
    private val unrelated = Regex("watch|band|buds|airpods|earphone|earbud|ear[- ]?pods|headphone|headset|speaker|наушник|колонк|часы|браслет|гарнитур")
    private val scaleName = Regex("scale|весы|体脂秤|体重秤|好轻|fitdays|icomon|mibcs|mibfs|^ymbs|kitfort|китфорт|yunmai|renpho|fitindex|picooc|senssun|okok|chipsea|yolanda|yoda[01]|bb-am-d6|^aaa[0-9a-f]{3}$|^fit plus$|^adv$|^cf[0-9]{3,}|^ic[-_][a-z0-9]")
    private val qnName = Regex("qn[-_ ]?scale|renpho|fitindex|yolanda|seb[-_ ]?scale|^fit plus$")

    fun classify(name: String, services: Set<UUID>, appearance: Int? = null): Kind {
        val n = name.trim().lowercase()
        val category = appearance?.shr(6)
        return when {
            weightService in services || bodyService in services || category == 50 -> Kind.SCALE
            category == 3 || unrelated.containsMatchIn(n) -> Kind.OTHER
            fitService in services || scaleName.containsMatchIn(n) -> Kind.POSSIBLE
            else -> Kind.UNKNOWN
        }
    }

    // Only subscribe to a measurement characteristic in its own service. Serial UUIDs
    // such as FFE0/FFF0 alone are also used by lights and other unrelated devices.
    fun channel(service: UUID, characteristic: UUID, name: String, writableFit: Boolean): Mode? = when {
        service == weightService && characteristic == weight -> Mode.WEIGHT
        service == bodyService && characteristic == body -> Mode.BODY
        service == fitService && characteristic == fitRead && writableFit -> Mode.FIT
        qnPorts[service] == characteristic && qnName.containsMatchIn(name.trim().lowercase()) -> Mode.QN
        else -> null
    }

    private fun ByteArray.u(i: Int) = this[i].toInt() and 255
    private fun ByteArray.le(i: Int) = u(i) + 256 * u(i + 1)
    private fun ByteArray.be(i: Int) = u(i) * 256 + u(i + 1)
    private fun Double.valid() = takeIf { it in 2.0..500.0 }
    private const val POUND = 0.45359237
    data class Reading(val kg: Double, val fat: Double? = null)
    data class Broadcast(val mode: Mode, val kg: Double?)

    // Bluetooth SIG Weight Measurement and Body Composition Measurement.
    fun standard(mode: Mode, data: ByteArray): Reading? = with(data) {
        if (size < 3) return null
        val flags = u(0)
        val offset = when (mode) {
            Mode.WEIGHT -> {
                if (flags and 0xf0 != 0) return null
                1
            }
            Mode.BODY -> {
                if (size < 6 || le(0) and 0x400 == 0) return null
                val time = if (flags and 2 != 0) 7 else 0
                val user = if (flags and 4 != 0) 1 else 0
                4 + time + user + 2 * (le(0) and 0x3f8).countOneBits()
            }
            else -> return null
        }
        if (offset + 2 > size) return null
        val raw = le(offset)
        if (raw == 65535) return null
        val kg = (raw * (if (flags and 1 == 0) .005 else .01 * POUND)).valid() ?: return null
        val fat = if (mode == Mode.BODY) (le(2) / 10.0).takeIf { it in 0.1..100.0 } else null
        Reading(kg, fat)
    }

    // Xiaomi Mi Scale v1/v2 service data, distinct from GATT measurements.
    fun mi(service: UUID, data: ByteArray): Broadcast? = with(data) {
        val v2 = service == bodyService && size == 13
        if (!v2 && (service != weightService || size != 10)) return null
        val unit = if (v2) u(0) else u(0) and 0x0f
        if (unit !in 2..3) return null
        val flags = u(if (v2) 1 else 0)
        val locked = flags and 0xa0 == 0x20
        val kg = le(if (v2) 11 else 1) * (if (unit == 2) .005 else .01 * POUND)
        Broadcast(if (v2) Mode.MI2 else Mode.MI1, if (locked) kg.valid() else null)
    }

    // Protocol layout references: ESPHome xiaomi_miscale and openScale's
    // OkOkHandler, ScaleupHandler, YunmaiXHandler and QNHandler.
    fun manufacturer(id: Int, data: ByteArray, address: String): Broadcast? = with(data) {
        val flag = id and 255
        if (size == 14 && u(8) in 1..3) {
            // Yunmai X / Mini 2S: the company id and payload start with the reversed address.
            val signature = (be(4) shl 8) or u(6)
            if (signature == 0x0b7417 || signature == 0x065211) {
                val mac = address.split(':').map { it.toIntOrNull(16) ?: return null }
                if (mac.size != 6 || (mac[4] * 256 + mac[5]) != id || (0..3).any { u(it) != mac[3 - it] }) return null
                if ((7..13).fold(0) { x, i -> x xor u(i) } != 0) return null
                return Broadcast(Mode.YUNMAI, if (u(8) == 3) (be(9) / 100.0).valid() else null)
            }
        }
        if (size >= 9 && (flag == 0xd0 || flag == 0xe0)) {
            val mac = address.split(':').map { it.toIntOrNull(16) ?: return null }
            if (mac.size != 6) return null
            val forward = mac.indices.all { mac[it] == u(3 + it) }
            val reverse = mac.indices.all { mac[it] == u(8 - it) }
            if (!forward && !reverse) return null
            val kg = ((id and 0xff00) + u(0)) / 100.0
            return Broadcast(Mode.SCALEUP, if (flag == 0xe0) kg.valid() else null)
        }
        okok(id, data, address)
    }

    // OKOK / Chipsea advertisements. The company id is separate from the payload on Android.
    private fun okok(id: Int, data: ByteArray, address: String): Broadcast? = with(data) {
        fun validCheck(end: Int, seed: Int) = (0 until end).fold(seed) { x, i -> x xor u(i) } == u(end)
        val mode: Mode
        val flags: Int
        val raw: Int
        when {
            id == 0x20ca && size == 19 && validCheck(12, 0x20) -> {
                val kg = be(8) / (if (u(6) and 4 != 0) 100.0 else 10.0)
                return Broadcast(Mode.OK20, if (u(6) and 1 != 0) kg.valid() else null)
            }
            id == 0x11ca && size == 23 && validCheck(16, 0xca xor 0x11) -> {
                mode = Mode.OK11
                flags = u(9)
                raw = be(3)
            }
            id and 255 == 0xc0 && size >= 13 -> {
                val bytes = address.split(':')
                if (bytes.size != 6 || bytes.indices.any { bytes[it].toIntOrNull(16) != u(it + 7) }) return null
                mode = Mode.OKC0
                flags = u(6)
                raw = be(0)
            }
            else -> return null
        }
        val divisor = when ((flags shr 1) and 3) {
            0 -> 10.0
            1 -> 1.0
            2 -> 100.0
            else -> return null
        }
        val kg = when ((flags shr 3) and 3) {
            0 -> raw / divisor
            1 -> raw / divisor / 2
            2 -> raw / divisor * POUND
            else -> ((raw shr 8) * 14 + (raw and 255) / divisor) * POUND
        }
        Broadcast(mode, if (flags and 1 != 0) kg.valid() else null)
    }

    /** QN devices that stream scale information (12) and unencoded weight frames (10).
     * Never guess the decimal point from the person's apparent weight. */
    class QnSession {
        private var divisor = 0
        private var variant = -1
        fun accept(frame: ByteArray): Double? = with(frame) {
            if (size < 11 || u(1) != size || (0 until lastIndex).sumOf { u(it) } and 255 != u(lastIndex)) return null
            if (u(0) == 0x12 && size >= 12) {
                variant = u(2)
                divisor = when {
                    variant == 255 && size >= 20 && u(18) and 32 != 0 -> 0
                    u(10) == 1 -> 100
                    else -> 10
                }
                return null
            }
            if (u(0) != 0x10 || u(2) != variant || divisor == 0) return null
            val raw = if (divisor == 10 && u(4) <= 2) {
                if (size < 12 || u(4) == 0 || (variant == 255 && u(4) != 2)) return null
                be(5)
            } else {
                if (u(5) != 1) return null
                be(3)
            }
            (raw.toDouble() / divisor).valid()
        }
    }
}
