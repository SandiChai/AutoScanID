package com.santech.autoscanid.obd

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ObdParserTest {

    @Test
    fun kwpRpmResponse() {
        val lines = ObdParser.cleanLines("BUS INIT: ...OK\r410C1AF8\r\r>", "010C")
        val msgs = ObdParser.messages(lines, isCan = false)
        val rpm = Pids.extract(Pids.byPid.getValue(0x0C), msgs)
        assertEquals(1726.0, rpm!!, 0.01)
    }

    @Test
    fun coolantWithSpaces() {
        val lines = ObdParser.cleanLines("41 05 7B \r\r>", "0105")
        val msgs = ObdParser.messages(lines, isCan = false)
        assertEquals(83.0, Pids.extract(Pids.byPid.getValue(0x05), msgs)!!, 0.01)
    }

    @Test
    fun noDataDetected() {
        val lines = ObdParser.cleanLines("SEARCHING...\rNO DATA\r\r>", "0133")
        assertTrue(ObdParser.isNoData(lines))
    }

    @Test
    fun busInitErrorDetected() {
        val lines = ObdParser.cleanLines("BUS INIT: ...ERROR\r\r>", "0100")
        assertNotNull(ObdParser.errorOf(lines))
    }

    @Test
    fun okLinesHaveNoError() {
        val lines = ObdParser.cleanLines("BUS INIT: ...OK\r4100BE3EB811\r>", "0100")
        assertNull(ObdParser.errorOf(lines))
    }

    @Test
    fun supportedPids() {
        val msgs = ObdParser.messages(listOf("4100BE3EB811"), isCan = false)
        val data = msgs[0].copyOfRange(2, 6)
        val set = Pids.decodeSupported(0x00, data)
        // 0xBE = 1011 1110 -> PID 01,03,04,05,06,07
        assertTrue(set.containsAll(listOf(0x01, 0x03, 0x04, 0x05, 0x06, 0x07)))
        assertTrue(0x02 !in set)
        // 0x11 last byte -> bits 4 and 8 -> PID 0x1C and 0x20
        assertTrue(set.contains(0x1C) && set.contains(0x20))
    }

    @Test
    fun dtcKline() {
        // K-line: tanpa byte jumlah. P0171, P0420, slot kosong
        val msgs = ObdParser.messages(listOf("430171042000 00".replace(" ", "")), isCan = false)
        assertEquals(listOf("P0171", "P0420"), Dtc.parse(msgs, 0x43, isCan = false))
    }

    @Test
    fun dtcKlineMultipleLines() {
        val msgs = ObdParser.messages(listOf("430301030203 03".replace(" ", ""), "430304000000"), isCan = false)
        assertEquals(listOf("P0301", "P0302", "P0303", "P0304"), Dtc.parse(msgs, 0x43, isCan = false))
    }

    @Test
    fun dtcCanSingleFrame() {
        val msgs = ObdParser.messages(listOf("4302030001710000"), isCan = true)
        assertEquals(listOf("P0300", "P0171"), Dtc.parse(msgs, 0x43, isCan = true))
    }

    @Test
    fun dtcCanMultiFrame() {
        val lines = listOf("00A", "0:4304013341", "1:23D0010042AAAA")
        val msgs = ObdParser.messages(lines, isCan = true)
        assertEquals(1, msgs.size)
        assertEquals(10, msgs[0].size)
        assertEquals(listOf("P0133", "C0123", "U1001", "P0042"), Dtc.parse(msgs, 0x43, isCan = true))
    }

    @Test
    fun dtcLetters() {
        assertEquals("P0171", Dtc.decode(0x01, 0x71))
        assertEquals("C0123", Dtc.decode(0x41, 0x23))
        assertEquals("B1234", Dtc.decode(0x92, 0x34))
        assertEquals("U0100", Dtc.decode(0xC1, 0x00))
        assertEquals("P2195", Dtc.decode(0x21, 0x95))
    }

    @Test
    fun monitorStatus() {
        // MIL nyala, 2 kode; spark; misfire/fuel/comp tersedia & selesai;
        // katalis, EVAP, O2, O2 heater tersedia; EVAP belum selesai
        val st = MonitorStatus.decode(intArrayOf(0x82, 0x07, 0x65, 0x04))
        assertTrue(st.milOn)
        assertEquals(2, st.dtcCount)
        val evap = st.monitors.first { it.name == "Sistem EVAP" }
        assertTrue(evap.available && !evap.complete)
        val cat = st.monitors.first { it.name == "Katalis" }
        assertTrue(cat.available && cat.complete)
    }

    @Test
    fun protocolNumbers() {
        assertEquals("5", ObdParser.protocolNumber("A5"))
        assertEquals("6", ObdParser.protocolNumber("6"))
        assertEquals("A", ObdParser.protocolNumber("A"))
        assertTrue(ObdParser.isCanProtocol("6"))
        assertTrue(!ObdParser.isCanProtocol("5"))
    }

    @Test
    fun echoRemoved() {
        val lines = ObdParser.cleanLines("010C\r410C0FA0\r\r>", "010C")
        assertEquals(listOf("410C0FA0"), lines)
    }
}
