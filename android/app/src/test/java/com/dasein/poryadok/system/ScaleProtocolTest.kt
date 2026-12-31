package com.dasein.poryadok.system

import com.dasein.poryadok.system.ScaleProtocol.Kind
import com.dasein.poryadok.system.ScaleProtocol.Mode
import com.dasein.poryadok.system.ScaleProtocol.uuid
import org.junit.Assert.*
import org.junit.Test

class ScaleProtocolTest {
    private val address = "A8:01:02:03:04:05"
    private fun bytes(vararg v: Int) = ByteArray(v.size) { v[it].toByte() }

    @Test fun namesAreNotProofAndCommonBluetoothDevicesAreHidden() {
        for (name in listOf("Mi Watch", "HUAWEI Band 9", "Redmi Buds 4", "AirPods Pro", "Наушники")) {
            assertEquals(Kind.OTHER, ScaleProtocol.classify(name, setOf(uuid(0xffe0))))
        }
        for (name in listOf("MIBCS-SCALE", "Kitfort KT-809", "RENPHO-Scale", "Yunmai", "Chipsea-BLE", "iCOMON")) {
            assertEquals(Kind.POSSIBLE, ScaleProtocol.classify(name, emptySet()))
        }
        assertEquals(Kind.UNKNOWN, ScaleProtocol.classify("Xiaomi", setOf(uuid(0xfff0))))
        assertEquals(Kind.SCALE, ScaleProtocol.classify("", setOf(uuid(0x181d))))
        assertEquals(Kind.SCALE, ScaleProtocol.classify("", setOf(uuid(0x181b))))
        assertEquals(Kind.SCALE, ScaleProtocol.classify("", emptySet(), 0x0c80))
        assertEquals(Kind.OTHER, ScaleProtocol.classify("", emptySet(), 0x00c0))
    }

    @Test fun serviceAndCharacteristicMustAgree() {
        fun port(s: Int, c: Int, n: String = "", write: Boolean = false) =
            ScaleProtocol.channel(uuid(s), uuid(c), n, write)
        assertNull(port(0xffb0, 0xffb2, "Kitfort"))
        assertNull(port(0xffb0, 0x2a9d, "Scale"))
        assertNull(port(0x180d, 0xffb2, "Scale", true))
        assertNull(port(0xffe0, 0xffe1, "LED"))
        assertEquals(Mode.WEIGHT, port(0x181d, 0x2a9d))
        assertEquals(Mode.BODY, port(0x181b, 0x2a9c))
        assertEquals(Mode.FIT, port(0xffb0, 0xffb2, write = true))
        assertEquals(Mode.QN, port(0xffe0, 0xffe1, "QN-Scale"))
        assertEquals(Mode.QN, port(0xfff0, 0xfff1, "RENPHO-Scale"))
    }

    @Test fun standardMeasurementsUseUnitsAndSkipOptionalFields() {
        assertEquals(70.0, ScaleProtocol.standard(Mode.WEIGHT, bytes(0, 0xb0, 0x36))!!.kg, .001)
        assertEquals(45.359, ScaleProtocol.standard(Mode.WEIGHT, bytes(1, 0x10, 0x27))!!.kg, .001)
        assertNull(ScaleProtocol.standard(Mode.WEIGHT, bytes(0,255,255)))
        assertNull(ScaleProtocol.standard(Mode.WEIGHT, bytes(0,1)))
        assertNull(ScaleProtocol.standard(Mode.BODY, bytes(0,0,180,0)))
        val body = bytes(6,6,180,0, 0xea,7,12,31,9,30,0, 3, 0x84,3, 0xb0,0x36)
        assertEquals(ScaleProtocol.Reading(70.0,18.0), ScaleProtocol.standard(Mode.BODY, body))
        assertNull(ScaleProtocol.standard(Mode.BODY, body.copyOf(14)))
    }

    @Test fun miScaleIgnoresUnstableAndUnloadedFrames() {
        val v1 = bytes(0x22,0xb0,0x36,0xea,7,12,31,10,20,20)
        val v2 = bytes(2,0x22,0xea,7,12,31,10,20,20,0x12,2,0xb0,0x36)
        assertEquals(70.0, ScaleProtocol.mi(uuid(0x181d), v1)!!.kg!!, .001)
        assertEquals(70.0, ScaleProtocol.mi(uuid(0x181b), v2)!!.kg!!, .001)
        assertNull(ScaleProtocol.mi(uuid(0x181b), v1))
        v2[1] = 2
        assertNull(ScaleProtocol.mi(uuid(0x181b), v2)!!.kg)
        v1[0] = 0xa2.toByte()
        assertNull(ScaleProtocol.mi(uuid(0x181d), v1)!!.kg)
    }

    @Test fun okokRequiresVerifiedPayloadAndChecksUnits() {
        val v20 = bytes(0,0,0,0,0,0,5,0,0x1b,0x58,0,0,0x66).copyOf(19)
        assertEquals(70.0, ScaleProtocol.manufacturer(0x20ca, v20, address)!!.kg!!, .001)
        v20[9] = 0
        assertNull(ScaleProtocol.manufacturer(0x20ca, v20, address))
        val v11 = bytes(0,0,0,0x05,0x78,0,0,0,0,9).copyOf(23)
        v11[16] = (0xca xor 0x11 xor 5 xor 0x78 xor 9).toByte()
        assertEquals(70.0, ScaleProtocol.manufacturer(0x11ca, v11, address)!!.kg!!, .001)
        val c0 = bytes(2,188,0,0,0,0,1,0xa8,1,2,3,4,5)
        assertEquals(70.0, ScaleProtocol.manufacturer(0x31c0, c0, address)!!.kg!!, .001)
        assertNull(ScaleProtocol.manufacturer(0x31c0, c0, "A8:01:02:03:04:06"))
        c0[6] = 0
        assertNull(ScaleProtocol.manufacturer(0x31c0, c0, address)!!.kg)
    }

    @Test fun addressEchoPreventsUnrelatedBluetoothDevicesFromMatching() {
        val yunmai = bytes(3,2,1,0xa8, 6,0x52,0x11, 4,3,0x1b,0x58,0,0,0x44)
        assertEquals(70.0, ScaleProtocol.manufacturer(0x0405, yunmai, address)!!.kg!!, .001)
        assertNull(ScaleProtocol.manufacturer(0x0406, yunmai, address))
        yunmai[13] = 0
        assertNull(ScaleProtocol.manufacturer(0x0405, yunmai, address))
        val scaleUp = bytes(0x58,0,0,0xa8,1,2,3,4,5)
        assertEquals(70.0, ScaleProtocol.manufacturer(0x1be0, scaleUp, address)!!.kg!!, .001)
        assertNull(ScaleProtocol.manufacturer(0x1bd0, scaleUp, address)!!.kg)
        assertNull(ScaleProtocol.manufacturer(0x1be0, scaleUp, "00:00:00:00:00:00"))
    }

    @Test fun qnRequiresScaleInfoAndFinalFrameOfSameSession() {
        val qn = ScaleProtocol.QnSession()
        fun packet(vararg body: Int) = bytes(*body, body.sum())
        val weight = packet(0x10,11,3,0x1b,0x58,1,0,0,0,0)
        assertNull(qn.accept(weight))
        assertNull(qn.accept(packet(0x12,12,3,0,0,0,0,0,0,0,1)))
        assertNull(qn.accept(packet(0x10,11,3,0x1b,0x58,0,0,0,0,0)))
        assertEquals(70.0, qn.accept(weight)!!, .001)
        weight[4] = 0
        assertNull(qn.accept(weight))
        assertNull(qn.accept(packet(0x12,12,255,0,0,0,0,0,0,0,0)))
        assertNull(qn.accept(packet(0x10,12,255,0,1,2,188,0,0,0,0)))
        assertEquals(70.0, qn.accept(packet(0x10,12,255,0,2,2,188,0,0,0,0))!!, .001)
    }
}
