package com.santech.autoscanid.obd

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FeaturesTest {

    @Test
    fun guideMatching() {
        assertEquals("Sensor O2 belakang (setelah katalis)", RepairGuide.forCode("P0137")!!.title)
        assertEquals("Sensor A/F (O2 depan, sebelum katalis)", RepairGuide.forCode("P0133")!!.title)
        assertEquals("Salah pengapian (pembakaran gagal)", RepairGuide.forCode("P0302")!!.title)
        assertEquals("Sistem VVT-i (pengatur waktu noken as)", RepairGuide.forCode("P1349", com.santech.autoscanid.vehicle.Make.TOYOTA)!!.title)
        assertEquals("Penguncian (lock-up) konverter torsi", RepairGuide.forCode("P0741")!!.title)
        assertNotNull(RepairGuide.forCode("P0420"))
        assertNull(RepairGuide.forCode("B1234"))
        // Semua kode yang punya deskripsi utama sebaiknya punya panduan
        val missing = listOf("P0171", "P0172", "P0300", "P0351", "P0441", "P0101", "P0128", "P2111", "P0500")
            .filter { RepairGuide.forCode(it) == null }
        assertTrue("Tanpa panduan: $missing", missing.isEmpty())
    }

    @Test
    fun quickCheckOverheatAndLean() {
        val r = QuickCheck.evaluate(mapOf(0x0C to 750.0, 0x0D to 0.0, 0x05 to 108.0), 14.0)
        assertEquals(CheckLevel.BAD, r.first { it.title == "Suhu mesin" }.level)

        val lean = QuickCheck.evaluate(mapOf(0x0C to 700.0, 0x05 to 88.0, 0x06 to 8.0, 0x07 to 15.0), 14.0)
        assertEquals(CheckLevel.BAD, lean.first { it.title == "Fuel trim" }.level)

        val cold = QuickCheck.evaluate(mapOf(0x0C to 1200.0, 0x05 to 40.0, 0x06 to 8.0, 0x07 to 15.0), 14.0)
        assertEquals(CheckLevel.INFO, cold.first { it.title == "Fuel trim" }.level)

        val engineOff = QuickCheck.evaluate(mapOf(0x0C to 0.0, 0x05 to 30.0), 11.8)
        assertEquals(CheckLevel.BAD, engineOff.first { it.title == "Aki (mesin mati)" }.level)
    }

    @Test
    fun voltageParse() {
        assertEquals(12.6, QuickCheck.parseVoltage("12.6V")!!, 0.001)
        assertEquals(14.0, QuickCheck.parseVoltage(" 14V ")!!, 0.001)
        assertNull(QuickCheck.parseVoltage("?"))
    }

    @Test
    fun tripCsv() {
        val defs = listOf(0x0D, 0x0C, 0x05).map { Pids.byPid.getValue(it) }
        val log = TripLog(defs, 1_000)
        log.addRow(2_000, mapOf(0x0D to 55.0, 0x0C to 2100.0, 0x05 to 88.0))
        log.addRow(3_500, mapOf(0x0D to 62.0, 0x0C to null, 0x05 to 89.0))
        log.addEvent(3_500, "Lampu Check Engine MENYALA")
        val csv = log.toCsv().lines()
        assertEquals("waktu_detik,kecepatan_kendaraan_km_per_j,putaran_mesin_rpm,suhu_air_radiator_C", csv[0])
        assertEquals("1.0,55,2100,88", csv[1])
        assertEquals("2.5,62,,89", csv[2])
        assertTrue(csv.any { it.startsWith("# 2.5 detik: Lampu Check Engine") })
        assertEquals(62.0, log.maxSpeed, 0.0)
        assertTrue(log.conditionText().startsWith("62 km/j"))
    }
}
