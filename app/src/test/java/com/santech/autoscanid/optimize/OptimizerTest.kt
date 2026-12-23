package com.santech.autoscanid.optimize

import com.santech.autoscanid.elm.ElmClient
import com.santech.autoscanid.elm.Profiles
import com.santech.autoscanid.obd.EngineRunningException
import com.santech.autoscanid.obd.ObdService
import com.santech.autoscanid.safety.SafetyGuard
import com.santech.autoscanid.transport.Transport
import com.santech.autoscanid.vehicle.Make
import com.santech.autoscanid.vehicle.Market
import com.santech.autoscanid.vehicle.VehicleSelection
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.io.InputStream
import java.io.OutputStream
import java.util.concurrent.ConcurrentLinkedQueue

/** Mobil simulasi (CAN) yang jawabannya bisa diubah selama tes (meniru perbaikan & uji jalan). */
class MapElm(val answers: MutableMap<String, String>) : Transport {
    override val name = "MapElm"
    private val rx = ConcurrentLinkedQueue<Int>()
    private val line = StringBuilder()
    val received = mutableListOf<String>()
    override val input: InputStream = object : InputStream() {
        override fun read(): Int { while (true) { rx.poll()?.let { return it }; Thread.sleep(1) } } // blokir seperti socket asli
        override fun available(): Int = rx.size
    }
    override val output: OutputStream = object : OutputStream() {
        override fun write(b: Int) {
            if (b.toChar() == '\r') { respond(line.toString().trim().uppercase().replace(" ", "")); line.setLength(0) } else line.append(b.toChar())
        }
    }
    private fun reply(s: String) = "$s\r\r>".forEach { rx.add(it.code) }
    private fun respond(c: String) {
        received += c
        when {
            c == "ATZ" -> reply("ELM327 v1.5")
            c == "ATDPN" -> reply("A6")
            c == "ATRV" -> reply(answers["ATRV"] ?: "14.1V")
            c.startsWith("AT") -> reply("OK")
            else -> reply(answers[c] ?: "NO DATA")
        }
    }
    override fun close() {}
}

class OptimizerTest {

    private val harrier = VehicleSelection(Make.TOYOTA, Market.JDM, "Harrier 2.4", "2008")

    /** Harrier 2AZ-FE panas, idle, campuran kurus karena kebocoran vakum, kode P0171. */
    private fun leakyHarrier() = mutableMapOf(
        "0100" to "4100BE1F0813", "0120" to "412000009001", "0140" to "414004000000",
        "0101" to "410181076504", "03" to "43010171", "07" to "4700", "0103" to "41030200",
        "0104" to "410440", "0105" to "410580", "0106" to "410688", "0107" to "410793",
        "010C" to "410C0B40", "010D" to "410D00", "010E" to "410E90", "010F" to "410F4B",
        "0110" to "411000D2", "0115" to "41158CFF", "011F" to "411F0258", "0131" to "41310078",
        "0134" to "413480008000", "0146" to "414646", "04" to "44",
    )

    @Test
    fun specSelection() {
        assertEquals("toyota_2azfe", Specs.forVehicle(harrier).id)
        assertEquals("toyota", Specs.forVehicle(VehicleSelection(Make.TOYOTA, Market.STANDARD, "Avanza", "2020")).id)
        assertEquals("honda", Specs.forVehicle(VehicleSelection(Make.HONDA, Market.STANDARD, "Brio", "2021")).id)
        assertEquals("mitsubishi", Specs.forVehicle(VehicleSelection(Make.MITSUBISHI, Market.STANDARD, "Xpander", "2022")).id)
        assertEquals("generic", Specs.forVehicle(VehicleSelection(Make.DAIHATSU, Market.STANDARD, "Xenia", "2019")).id)
        // Spesifikasi pabrikan sesuai manual
        assertEquals(Range(650.0, 750.0), Specs.TOYOTA_2AZFE.idleRpm)
        assertEquals(Range(1.0, 3.0), Specs.TOYOTA_2AZFE.idleMaf)
        assertEquals(12.5, Specs.MITSUBISHI.trimLimit, 0.0)
        assertEquals(Range(13.2, 14.8), Specs.TOYOTA.charging)
    }

    @Test
    fun fullOptimizationFlow() = runBlocking {
        val car = leakyHarrier()
        val elm = MapElm(car)
        val obd = ObdService(ElmClient(elm)).also { it.make = Make.TOYOTA }
        assertTrue(obd.initialize(Profiles.AUTO).ok)
        val session = OptimizeSession(obd, harrier, stepDelayMs = 0)

        // ---- 1. Pindai: semua mulai abu-abu (QUEUED)
        assertTrue(session.items.all { it.state == OptState.QUEUED })
        val seenScanning = mutableSetOf<String>()
        session.scan { items, _ -> items.filter { it.state == OptState.SCANNING }.forEach { seenScanning += it.id } }
        assertTrue("Setiap item melewati status memindai", seenScanning.containsAll(Optimizer.plan.map { it.first }))
        val st = session.items.associateBy { it.id }

        assertEquals(OptState.CRITICAL, st.getValue(Optimizer.TRIM).state) // total 21,1 % > 20 %
        assertEquals(OptState.OK, st.getValue(Optimizer.IDLE).state)       // 720 rpm dalam 650–750
        assertEquals(OptState.OK, st.getValue(Optimizer.MAF).state)        // 2,1 g/s dalam 1–3
        assertEquals(OptState.OK, st.getValue(Optimizer.TIMING).state)     // 8° dalam 0–14
        assertEquals(OptState.OK, st.getValue(Optimizer.LOAD).state)
        assertEquals(OptState.OK, st.getValue(Optimizer.COOLANT).state)
        assertEquals(OptState.OK, st.getValue(Optimizer.LOOP).state)
        assertEquals(OptState.OK, st.getValue(Optimizer.O2).state)
        assertEquals(OptState.OK, st.getValue(Optimizer.CHARGE).state)
        assertEquals(OptState.ACTION, st.getValue(Optimizer.MIL).state)
        assertEquals(OptState.WAITING, st.getValue(Optimizer.READY).state) // EVAP belum selesai
        assertTrue("dtc:P0171" in st)
        assertTrue(Optimizer.DTC !in st) // ringkasan diganti item per kode
        assertTrue(st.getValue(Optimizer.TRIM).source.contains("2AZ-FE"))

        // ---- 2. Analisa AI: perlu tes 2500 rpm
        val r1 = session.report
        assertTrue(r1.insights.first().title.contains("Tes 2500"))
        assertEquals(Optimizer.TRIM, r1.priority.first())
        assertTrue(r1.score < 75)

        // ---- 3. Tes 2500 rpm: trim membaik di putaran tinggi -> kebocoran vakum (keyakinan tinggi)
        car["010C"] = "410C2710"; car["0106"] = "410680"
        val t = session.runTest2500(durationMs = 5_000) { _, _, _ -> }
        assertNotNull(t)
        val leak = session.report.insights.first()
        assertTrue(leak.title.contains("Kebocoran vakum"))
        assertEquals(Confidence.HIGH, leak.confidence)
        assertTrue(session.items.first { it.id == Optimizer.TRIM }.aiNote.contains("Kebocoran vakum"))

        // ---- 4. Perbaikan selang vakum -> trim normal -> verifikasi -> hijau "Dioptimalkan"
        car["010C"] = "410C0B40"; car["0106"] = "410680"; car["0107"] = "410780"
        assertEquals(OptState.OPTIMIZED, session.verify(Optimizer.TRIM).state)

        // ---- 5. Hapus kode: ditolak saat mesin hidup, perintah 04 tidak terkirim
        try { session.clearCodesAfterRepair(); fail() } catch (e: EngineRunningException) { }
        assertFalse(elm.received.contains("04"))

        // Mesin mati, kunci ON -> hapus kode
        car["010C"] = "410C0000"; car["03"] = "4300"; car["0101"] = "410100076504"
        assertTrue(session.clearCodesAfterRepair())
        assertEquals(OptState.VERIFY_DRIVE, session.items.first { it.id == "dtc:P0171" }.state)
        assertEquals(OptState.OPTIMIZED, session.items.first { it.id == Optimizer.MIL }.state)

        // Belum uji jalan (jarak sama) -> tetap menunggu, bukan hijau
        assertEquals(OptState.VERIFY_DRIVE, session.verify("dtc:P0171").state)

        // Setelah uji jalan 10 km dan kode tidak muncul -> hijau
        car["0131"] = "41310082"
        assertEquals(OptState.OPTIMIZED, session.verify("dtc:P0171").state)

        // ---- 6. Kode muncul lagi pada skenario lain -> kembali merah/oranye
        val counted = session.items.filter { it.state.counted }
        assertTrue(counted.count { it.state.green } >= counted.size - 1) // hanya readiness yang menunggu
        assertTrue(session.report.score > r1.score)

        // ---- Keamanan: semua perintah yang terkirim adalah layanan baca, kecuali 04 setelah konfirmasi
        elm.received.filter { !it.startsWith("AT") && it != "04" }.forEach {
            assertEquals(it, SafetyGuard.Kind.ALLOWED, SafetyGuard.check(it).kind)
        }
        assertEquals(1, elm.received.count { it == "04" })
    }

    @Test
    fun codeComesBackAfterClear() = runBlocking {
        val car = leakyHarrier()
        car["010C"] = "410C0000" // mesin mati
        val obd = ObdService(ElmClient(MapElm(car))).also { it.make = Make.TOYOTA }
        assertTrue(obd.initialize(Profiles.AUTO).ok)
        val session = OptimizeSession(obd, harrier, stepDelayMs = 0)
        session.scan { _, _ -> }
        assertTrue(session.clearCodesAfterRepair())
        // ECU mendeteksi lagi saat uji jalan (pending)
        car["07"] = "47010171"
        val item = session.verify("dtc:P0171")
        assertEquals(OptState.ACTION, item.state)
        assertTrue(item.finding.contains("muncul lagi"))
    }

    @Test
    fun coldEngineWaitsInsteadOfFailing() = runBlocking {
        val car = leakyHarrier()
        car["0105"] = "410541" // 25 °C
        car["011F"] = "411F003C" // 60 detik
        val obd = ObdService(ElmClient(MapElm(car))).also { it.make = Make.TOYOTA }
        assertTrue(obd.initialize(Profiles.AUTO).ok)
        val session = OptimizeSession(obd, harrier, stepDelayMs = 0)
        session.scan { _, _ -> }
        val st = session.items.associateBy { it.id }
        // Mesin dingin: item idle tidak divonis rusak, tapi menunggu kondisi
        listOf(Optimizer.TRIM, Optimizer.IDLE, Optimizer.MAF, Optimizer.COOLANT).forEach {
            assertEquals(it, OptState.WAITING, st.getValue(it).state)
        }
        assertTrue(st.getValue(Optimizer.IDLE).finding.contains("belum panas"))
    }

    @Test
    fun monitorMapping() {
        assertEquals("Katalis", Optimizer.monitorFor("P0420"))
        assertEquals("Sistem EVAP", Optimizer.monitorFor("P0455"))
        assertEquals("Sensor O2", Optimizer.monitorFor("P0133"))
        assertEquals(null, Optimizer.monitorFor("P0171"))
        assertEquals(null, Optimizer.monitorFor("P0301"))
    }

    private fun warmIdle(ltft: Double, maf: Double? = null) = Snapshot().apply {
        repeat(5) { add(Need.RPM, 720.0); add(Need.STFT, 0.0); add(Need.LTFT, ltft); maf?.let { m -> add(Need.MAF, m) } }
        add(Need.COOLANT, 88.0); add(Need.SPEED, 0.0)
    }

    @Test
    fun brandSpecificTrimLimits() {
        // LTFT +10 %: Toyota (batas ±20, perhatian >15) masih OK; Mitsubishi (kriteria DTC ±12,5, perhatian >8) perlu optimasi
        assertEquals(OptState.OK, Optimizer.evaluate(Optimizer.TRIM, warmIdle(10.0), Specs.TOYOTA, Make.TOYOTA).state)
        assertEquals(OptState.ACTION, Optimizer.evaluate(Optimizer.TRIM, warmIdle(10.0), Specs.MITSUBISHI, Make.MITSUBISHI).state)
        assertEquals(OptState.CRITICAL, Optimizer.evaluate(Optimizer.TRIM, warmIdle(13.0), Specs.MITSUBISHI, Make.MITSUBISHI).state)
        // Honda: tidak ada spesifikasi MAF umum -> nilai hanya informasi
        val hondaMaf = Optimizer.evaluate(Optimizer.MAF, warmIdle(0.0, 2.5), Specs.HONDA, Make.HONDA)
        assertEquals(OptState.NOT_AVAILABLE, hondaMaf.state)
        assertTrue(hondaMaf.measured.startsWith("2,50"))
    }

    @Test
    fun aiDetectsDirtyMaf() {
        val snap = warmIdle(18.0, 0.7) // kurus + MAF di bawah 1–3 g/s (2AZ-FE)
        val items = listOf(Optimizer.TRIM, Optimizer.MAF).map { Optimizer.evaluate(it, snap, Specs.TOYOTA_2AZFE, Make.TOYOTA) }
        assertEquals(OptState.ACTION, items[1].state)
        val r = AiAdvisor.analyze(items, snap, Specs.TOYOTA_2AZFE, Make.TOYOTA)
        assertTrue(r.insights.first().title.contains("MAF"))
        assertEquals(Confidence.HIGH, r.insights.first().confidence)
        val text = AiAdvisor.shareText("Toyota Harrier 2.4 2008", items, r)
        assertTrue(text.contains("Skor kesehatan") && text.contains("tidak mengubah setelan ECU"))
    }
}
