package com.santech.autoscanid.report

import com.santech.autoscanid.FakeCanElm
import com.santech.autoscanid.elm.ElmClient
import com.santech.autoscanid.elm.Profiles
import com.santech.autoscanid.obd.FakeJdmElm
import com.santech.autoscanid.obd.ObdService
import com.santech.autoscanid.safety.SafetyGuard
import com.santech.autoscanid.vehicle.Make
import com.santech.autoscanid.vehicle.Market
import com.santech.autoscanid.vehicle.VehicleSelection
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class ReportTest {

    private fun outDir(): File = File(System.getProperty("report.out") ?: System.getProperty("java.io.tmpdir"))

    @Test
    fun harrierFullScanReport() = runBlocking {
        val fake = FakeJdmElm()
        val obd = ObdService(ElmClient(fake))
        obd.make = Make.TOYOTA
        assertTrue(obd.initialize(Profiles.HARRIER_JDM).ok)
        val vehicle = VehicleSelection(Make.TOYOTA, Market.JDM, "Harrier 2.4", "2008")
        val progress = mutableListOf<String>()
        val data = FullScanner(obd).run(vehicle, "OBDII (Bluetooth)", Profiles.HARRIER_JDM.name, 2026) { progress += it }

        assertEquals(listOf("P0171", "P0420"), data.stored.map { it.code })
        assertEquals("P0171", data.freezeFrame?.dtc)
        assertTrue(data.detected?.vin == null) // JDM: tidak ada VIN
        assertEquals("JOBD (Jepang)", data.detected?.obdStandard)
        assertTrue(progress.isNotEmpty())

        val report = ScanReportBuilder.build(data)
        assertTrue(report.overall.rank >= Severity.WARNING.rank)
        val titles = report.findings.map { it.title }
        assertTrue(titles.any { it.startsWith("P0171") })
        assertTrue(titles.any { it.startsWith("P0420") })
        assertTrue(titles.any { it.contains("Check Engine") })
        // P0171 punya solusi dari panduan
        assertTrue(report.findings.first { it.title.startsWith("P0171") }.solutions.size >= 2)

        // Scan lengkap hanya mengirim perintah aman (tidak ada layanan 04 atau tulis)
        fake.received.filter { !it.startsWith("AT") }.forEach {
            assertEquals(it, SafetyGuard.Kind.ALLOWED, SafetyGuard.check(it).kind)
        }
        assertFalse(fake.received.contains("04"))

        val pdf = PdfReportRenderer.render(report)
        assertTrue(String(pdf, 0, 8, Charsets.ISO_8859_1).startsWith("%PDF-1.4"))
        assertTrue(String(pdf, Charsets.ISO_8859_1).trimEnd().endsWith("%%EOF"))
        File(outDir(), "report_harrier.pdf").writeBytes(pdf)
        File(outDir(), "report_harrier_wa.txt").writeText(ReportText.whatsappSummary(report))
        assertTrue(ReportText.fileName(report), ReportText.fileName(report).startsWith("Laporan_Toyota_Harrier_2.4_2008_"))
    }

    @Test
    fun hondaCanReport() = runBlocking {
        val fake = FakeCanElm(listOf("014", "0:490201314847", "1:434D3832363333", "2:41303034333532"))
        val obd = ObdService(ElmClient(fake))
        obd.make = Make.HONDA
        assertTrue(obd.initialize(Profiles.AUTO).ok)
        val vehicle = VehicleSelection(Make.HONDA, Market.STANDARD, "Accord", "2003")
        val data = FullScanner(obd).run(vehicle, "Wi-Fi 192.168.0.10:35000", Profiles.AUTO.name, 2026)
        assertEquals("1HGCM82633A004352", data.detected?.vin)
        val report = ScanReportBuilder.build(data)
        // Pending P0301 (misfire) -> kritis
        assertEquals(Severity.CRITICAL, report.overall)
        File(outDir(), "report_honda.pdf").writeBytes(PdfReportRenderer.render(report))
    }

    @Test
    fun wrapAndEncode() {
        val lines = SimplePdf.wrap("Suhu ≥ 80 °C — sensor λ normal", 10.0, false, 1000.0)
        assertEquals(1, lines.size)
        val enc = SimplePdf.encode("≥ ° — λ •")
        assertEquals(">= \u00B0 \u0097 lambda \u0095", String(enc, Charsets.ISO_8859_1))
        val many = SimplePdf.wrap("kata ".repeat(200), 10.0, false, 200.0)
        assertTrue(many.size > 5)
        many.forEach { assertTrue(SimplePdf.width(it, 10.0, false) <= 200.0) }
        // Kata sangat panjang dipotong paksa
        SimplePdf.wrap("X".repeat(300), 10.0, true, 100.0).forEach { assertTrue(SimplePdf.width(it, 10.0, true) <= 100.0) }
    }
}
