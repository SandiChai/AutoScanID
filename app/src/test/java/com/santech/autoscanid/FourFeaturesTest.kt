package com.santech.autoscanid

import com.santech.autoscanid.component.ComponentTester
import com.santech.autoscanid.component.ComponentTests
import com.santech.autoscanid.component.Sample
import com.santech.autoscanid.component.Signal
import com.santech.autoscanid.component.TestId
import com.santech.autoscanid.component.TestStatus
import com.santech.autoscanid.elm.ElmClient
import com.santech.autoscanid.elm.Profiles
import com.santech.autoscanid.learning.LearnKind
import com.santech.autoscanid.learning.LearnLogic
import com.santech.autoscanid.learning.LearnStep
import com.santech.autoscanid.learning.LearningProcedures
import com.santech.autoscanid.learning.LearningSession
import com.santech.autoscanid.obd.ClearFaultFlow
import com.santech.autoscanid.obd.EcuIdentityParser
import com.santech.autoscanid.obd.EngineRunningException
import com.santech.autoscanid.obd.ObdService
import com.santech.autoscanid.optimize.Specs
import com.santech.autoscanid.safety.SafetyGuard
import com.santech.autoscanid.transport.Transport
import com.santech.autoscanid.vehicle.Make
import com.santech.autoscanid.vehicle.Market
import com.santech.autoscanid.vehicle.VehicleSelection
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.io.InputStream
import java.io.OutputStream
import java.util.concurrent.ConcurrentLinkedQueue

/** Mobil simulasi CAN dengan kait (hook) per perintah agar kondisi bisa berubah (mis. kode terhapus). */
class HookElm(val answers: MutableMap<String, String>, val hook: (String, HookElm) -> Unit = { _, _ -> }) : Transport {
    override val name = "HookElm"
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
        hook(c, this)
        when {
            c == "ATZ" -> reply("ELM327 v1.5")
            c == "ATDPN" -> reply("A6")
            c == "ATRV" -> reply(answers["ATRV"] ?: "12.6V")
            c.startsWith("AT") -> reply("OK")
            else -> reply(answers[c] ?: "NO DATA")
        }
    }
    override fun close() {}
}

class FourFeaturesTest {

    private val harrier = VehicleSelection(Make.TOYOTA, Market.JDM, "Harrier 2.4", "2008")

    private fun baseCar() = mutableMapOf(
        "0100" to "4100BE1F8813", "0120" to "412000009001", "0140" to "414004000000",
        "0101" to "410181076504", "03" to "43010171", "07" to "4700", "0A" to "4A00",
        "0102" to "41020171", "020000" to "42000098180000", "020200" to "4202000171", "020300" to "4203000200",
        "020400" to "42040040", "020500" to "42050080", "020C00" to "420C000B40", "020D00" to "420D0000",
        "010C" to "410C0000", "0105" to "410578", "04" to "44",
    )

    private fun allSafe(cmds: List<String>) {
        cmds.forEach {
            val v = SafetyGuard.check(it).kind
            assertTrue("Perintah tidak aman terkirim: $it", v != SafetyGuard.Kind.BLOCKED)
        }
        // Tidak ada layanan kontrol/tulis: 08 (test on-board), 2E/2F/30/31/34/36/3B/27 (KWP/UDS)
        assertFalse(cmds.any { !it.startsWith("AT") && it.length >= 2 && it.substring(0, 2) in setOf("08", "2E", "2F", "30", "31", "34", "36", "3B", "27") })
    }

    // ---------------- Reprogramming → ECU Info ----------------

    @Test
    fun calibrationIdCan() = runBlocking {
        val car = baseCar().apply {
            put("0904", "013\r0:490401383936\r1:36332D34324135\r2:31000000000000")
            put("0906", "4906011A2B3C4D")
            put("0902", "014\r0:490201534341\r1:41435533303030\r2:30313233343536")
        }
        val elm = HookElm(car)
        val obd = ObdService(ElmClient(elm))
        assertTrue(obd.initialize(Profiles.AUTO).ok)
        val id = obd.readEcuIdentity()
        assertEquals(listOf("89663-42A51"), id.calibrationIds)
        assertEquals(listOf("1A2B3C4D"), id.cvns)
        allSafe(elm.received)
        val text = EcuIdentityParser.shareText("Toyota Harrier", id, EcuIdentityParser.updatePath(Make.TOYOTA))
        assertTrue(text.contains("89663-42A51")); assertTrue(text.contains("Techstream"))
    }

    @Test
    fun calibrationIdKline() {
        val msgs = listOf(
            intArrayOf(0x49, 0x04, 0x02, 0x34, 0x32, 0x41, 0x35),
            intArrayOf(0x49, 0x04, 0x01, 0x38, 0x39, 0x36, 0x36),
            intArrayOf(0x49, 0x04, 0x03, 0x31, 0x00, 0x00, 0x00),
            intArrayOf(0x49, 0x04, 0x04, 0x00, 0x00, 0x00, 0x00),
        )
        assertEquals(listOf("896642A51"), EcuIdentityParser.parseCalibrationIds(msgs, false))
        assertEquals(SafetyGuard.Kind.ALLOWED, SafetyGuard.check("0904").kind)
        assertEquals(SafetyGuard.Kind.ALLOWED, SafetyGuard.check("0906").kind)
        // Reprogramming/flash dan kontrol aktuator tetap diblokir
        listOf("34", "3601", "2F", "3101FF00", "2701", "08", "3B01", "1002").forEach {
            assertEquals("harus diblokir: $it", SafetyGuard.Kind.BLOCKED, SafetyGuard.check(it).kind)
        }
        assertTrue(EcuIdentityParser.updatePath(Make.HONDA).warnings.any { it.contains("aki") })
        assertTrue(EcuIdentityParser.updatePath(Make.MITSUBISHI).tool.contains("MUT-III"))
    }

    // ---------------- Clear Fault ----------------

    @Test
    fun clearFaultFullFlow() = runBlocking {
        val car = baseCar()
        val elm = HookElm(car) { c, e ->
            if (c == "04") { // ECU menghapus: kode hilang, MIL mati, monitor belum siap
                e.answers["03"] = "4300"; e.answers["0101"] = "4101000765E4"
            }
        }
        val obd = ObdService(ElmClient(elm)).also { it.make = Make.TOYOTA }
        assertTrue(obd.initialize(Profiles.AUTO).ok)
        val flow = ClearFaultFlow(obd, Make.TOYOTA)

        val b = flow.backup()
        assertEquals("P0171", b.stored.single().code)
        assertEquals(true, b.monitor?.milOn)
        assertNotNull(b.freeze)
        assertTrue(flow.backupText("Harrier", b).contains("P0171"))
        assertFalse("hapus belum boleh terkirim saat backup", elm.received.contains("04"))

        val checks = flow.preChecks()
        assertTrue(checks.filter { it.blocking }.all { it.ok })

        val r = flow.clearAndVerify(b)
        assertTrue(r.success)
        assertTrue(r.afterStored.isEmpty())
        assertEquals(false, r.milOn)
        assertTrue(r.messages.any { it.contains("berhasil dihapus") })
        assertTrue(r.messages.any { it.contains("Lampu Check Engine sudah mati") })
        assertTrue(r.incompleteMonitors.isNotEmpty())
        assertEquals(1, elm.received.count { it == "04" })
        allSafe(elm.received)
    }

    @Test
    fun clearFaultBlockedWhenEngineRunningAndCodeReturns() = runBlocking {
        val car = baseCar().apply { put("010C", "410C0B40") }
        val elm = HookElm(car)
        val obd = ObdService(ElmClient(elm))
        assertTrue(obd.initialize(Profiles.AUTO).ok)
        val flow = ClearFaultFlow(obd, Make.TOYOTA)
        assertFalse(flow.preChecks().first { it.blocking }.ok)
        try { flow.clearAndVerify(flow.backup()); fail("harus ditolak") } catch (e: EngineRunningException) { }
        assertFalse(elm.received.contains("04"))

        // Mesin dimatikan, tapi kerusakan masih aktif → kode muncul lagi
        car["010C"] = "410C0000"
        val r = flow.clearAndVerify(flow.backup())
        assertTrue(r.messages.any { it.contains("muncul lagi") })
    }

    // ---------------- Engine Learning ----------------

    @Test
    fun learningProceduresFollowManufacturer() {
        val mit = LearningProcedures.forMake(Make.MITSUBISHI)
        val cyc = mit.steps.first { it.kind == LearnKind.IGNITION_CYCLE }
        assertTrue(cyc.seconds >= 10)
        val idle = mit.steps.first { it.kind == LearnKind.IDLE }
        assertEquals(600, idle.seconds); assertEquals(80.0, idle.minCoolant, 0.0)

        val honda = LearningProcedures.forMake(Make.HONDA)
        val hold = honda.steps.first { it.kind == LearnKind.HOLD_RPM }
        assertEquals(90.0, hold.minCoolant, 0.0)
        assertTrue(3000.0 in hold.rpmMin..hold.rpmMax)
        assertTrue(honda.whenNeeded.any { it.contains("TIDAK memerlukan") })

        val toyota = LearningProcedures.forMake(Make.TOYOTA)
        assertTrue(toyota.steps.first { it.kind == LearnKind.IDLE }.seconds >= 180)
        assertTrue(toyota.dealerOnly.single().contains("Techstream"))
        assertEquals("generic", LearningProcedures.forMake(Make.SUZUKI).id)
        // Semua prosedur diakhiri verifikasi
        listOf(mit, honda, toyota, LearningProcedures.GENERIC).forEach { assertEquals(LearnKind.VERIFY, it.steps.last().kind) }
    }

    @Test
    fun learningLogic() {
        val idle = LearnStep(LearnKind.IDLE, "Idle", "", seconds = 300, minCoolant = 80.0)
        assertTrue(LearnLogic.idleSampleValid(idle, 700.0, 85.0, 0.0))
        assertFalse(LearnLogic.idleSampleValid(idle, 2000.0, 85.0, 0.0)) // pedal diinjak
        assertFalse(LearnLogic.idleSampleValid(idle, 0.0, 85.0, 0.0))    // mesin mati
        assertFalse(LearnLogic.idleSampleValid(idle, 700.0, 70.0, 0.0))  // dingin
        assertFalse(LearnLogic.idleSampleValid(idle, 700.0, 85.0, 20.0)) // bergerak
        assertNotNull(LearnLogic.idle(idle, 2000.0, 85.0, 0.0, 10).warning)
        assertTrue(LearnLogic.idle(idle, 700.0, 85.0, 0.0, 300).done)

        val spec = Specs.TOYOTA_2AZFE
        assertTrue(LearnLogic.verify(listOf(690.0, 700.0, 710.0, 705.0), 2.0, spec).success)
        assertFalse(LearnLogic.verify(listOf(880.0, 900.0, 890.0), 2.0, spec).success)       // idle tinggi
        assertFalse(LearnLogic.verify(listOf(560.0, 760.0, 650.0), 2.0, spec).success)       // tidak stabil
        assertFalse(LearnLogic.verify(listOf(700.0, 700.0), 26.0, spec).success)             // trim di luar batas
        assertFalse(LearnLogic.verify(emptyList(), null, spec).success)
    }

    @Test
    fun learningSessionMonitorsWarmupIdleAndVerify() = runBlocking {
        var coolant = 60
        val car = baseCar().apply {
            put("010C", "410C0AF0"); put("010D", "410D00"); put("0106", "410680"); put("0107", "410782")
        }
        val elm = HookElm(car) { c, e -> if (c == "0105") { coolant += 5; e.answers["0105"] = "4105%02X".format(coolant + 40) } }
        val obd = ObdService(ElmClient(elm))
        assertTrue(obd.initialize(Profiles.AUTO).ok)
        val s = LearningSession(obd, harrier, tickMs = 0)
        assertEquals("toyota", s.procedure.id)
        var last = ""
        s.runStep(LearnStep(LearnKind.WARMUP, "W", "", minCoolant = 80.0)) { last = it.message }
        assertTrue(last, last.contains("tercapai"))
        var finished = false
        s.runStep(LearnStep(LearnKind.IDLE, "I", "", seconds = 5, minCoolant = 75.0)) { if (it.done) finished = true }
        assertTrue(finished)
        val v = s.runStep(s.procedure.steps.last()) { }
        assertNotNull(v); assertTrue(v!!.messages.first(), v.success) // 700 rpm, trim +2 %
        allSafe(elm.received)
    }

    // ---------------- Actuator Test → Uji Komponen pasif ----------------

    private fun samples(phase: Int, sig: Signal, vararg v: Double) = v.mapIndexed { i, x -> Sample(phase, i * 100L, sig, x) }

    @Test
    fun crankingVoltage() {
        val spec = Specs.TOYOTA_2AZFE
        val good = samples(0, Signal.VOLT, 12.6, 12.6) + samples(1, Signal.VOLT, 12.5, 10.3, 10.1, 10.6, 13.9, 14.1, 14.1, 14.2)
        assertEquals(TestStatus.PASS, ComponentTests.evaluate(TestId.CRANKING, good, spec).status)
        val weak = samples(0, Signal.VOLT, 12.3, 12.3) + samples(1, Signal.VOLT, 9.1, 8.8, 9.0, 12.0)
        val r = ComponentTests.evaluate(TestId.CRANKING, weak, spec)
        assertEquals(TestStatus.FAIL, r.status)
        assertTrue(r.advice.any { it.contains("9,6 V") })
        val none = samples(0, Signal.VOLT, 12.6) + samples(1, Signal.VOLT, 12.6, 12.5, 12.6)
        assertEquals(TestStatus.NO_DATA, ComponentTests.evaluate(TestId.CRANKING, none, spec).status)
    }

    @Test
    fun chargingUnderLoad() {
        val spec = Specs.TOYOTA_2AZFE
        val rpm = samples(0, Signal.RPM, 700.0, 700.0)
        val ok = rpm + samples(0, Signal.VOLT, 14.2, 14.1) + samples(1, Signal.VOLT, 13.7, 13.6, 13.6)
        assertEquals(TestStatus.PASS, ComponentTests.evaluate(TestId.CHARGING_LOAD, ok, spec).status)
        val weak = rpm + samples(0, Signal.VOLT, 13.9, 13.9) + samples(1, Signal.VOLT, 12.6, 12.4, 12.3)
        assertEquals(TestStatus.FAIL, ComponentTests.evaluate(TestId.CHARGING_LOAD, weak, spec).status)
        val over = rpm + samples(0, Signal.VOLT, 15.4, 15.5) + samples(1, Signal.VOLT, 15.2)
        val r = ComponentTests.evaluate(TestId.CHARGING_LOAD, over, spec)
        assertEquals(TestStatus.FAIL, r.status); assertTrue(r.advice.any { it.contains("regulator") })
    }

    @Test
    fun throttleSweepDetectsGlitch() {
        val spec = Specs.TOYOTA_2AZFE
        val smooth = samples(0, Signal.THROTTLE, 15.0, 15.0) +
            samples(1, Signal.THROTTLE, 15.0, 25.0, 40.0, 55.0, 70.0, 80.0, 70.0, 50.0, 30.0, 15.0)
        assertEquals(TestStatus.PASS, ComponentTests.evaluate(TestId.THROTTLE_SWEEP, smooth, spec).status)
        val glitch = samples(0, Signal.THROTTLE, 15.0) +
            samples(1, Signal.THROTTLE, 15.0, 25.0, 40.0, 5.0, 55.0, 70.0, 80.0, 60.0, 30.0, 15.0)
        assertEquals(TestStatus.FAIL, ComponentTests.evaluate(TestId.THROTTLE_SWEEP, glitch, spec).status)
        assertEquals(1, ComponentTests.glitches(listOf(15.0, 40.0, 5.0, 55.0)))
    }

    @Test
    fun o2Response() {
        val spec = Specs.TOYOTA_2AZFE
        // 9 siklus dalam 10 detik (0,1 ↔ 0,8 V)
        val wave = (0 until 100).map { if ((it / 5) % 2 == 0) 0.15 else 0.8 }.toDoubleArray()
        assertEquals(9, ComponentTests.o2Cycles(wave.toList()))
        val good = samples(1, Signal.O2_FRONT, *wave) + samples(2, Signal.O2_FRONT, 0.5, 0.88, 0.9, 0.1, 0.05)
        assertEquals(TestStatus.PASS, ComponentTests.evaluate(TestId.O2_RESPONSE, good, spec).status)
        val lazy = samples(1, Signal.O2_FRONT, *DoubleArray(40) { 0.12 + (it % 3) * 0.05 })
        val r = ComponentTests.evaluate(TestId.O2_RESPONSE, lazy, spec)
        assertEquals(TestStatus.FAIL, r.status); assertTrue(r.advice.first().contains("miskin"))
        val af = samples(1, Signal.AF_LAMBDA, 1.0, 0.99, 1.01, 1.0, 0.995) + samples(2, Signal.AF_LAMBDA, 1.0, 0.88, 1.2, 1.0)
        assertEquals(TestStatus.PASS, ComponentTests.evaluate(TestId.O2_RESPONSE, af, spec).status)
        assertEquals(TestStatus.NO_DATA, ComponentTests.evaluate(TestId.O2_RESPONSE, emptyList(), spec).status)
    }

    @Test
    fun thermostat() {
        val spec = Specs.TOYOTA_2AZFE
        fun run(vararg t: Double) = t.mapIndexed { i, x -> Sample(0, i * 60_000L, Signal.COOLANT, x) }
        assertEquals(TestStatus.PASS, ComponentTests.evaluate(TestId.WARMUP_THERMOSTAT, run(35.0, 50.0, 65.0, 78.0, 84.0, 88.0, 92.0), spec).status)
        val stuck = run(*DoubleArray(22) { minOf(30.0 + it * 3, 70.0) })
        val r = ComponentTests.evaluate(TestId.WARMUP_THERMOSTAT, stuck, spec)
        assertEquals(TestStatus.FAIL, r.status); assertTrue(r.advice.first().contains("thermostat"))
        assertEquals(TestStatus.FAIL, ComponentTests.evaluate(TestId.WARMUP_THERMOSTAT, run(40.0, 80.0, 100.0, 106.0), spec).status)
        assertEquals(TestStatus.NO_DATA, ComponentTests.evaluate(TestId.WARMUP_THERMOSTAT, run(85.0, 88.0, 90.0), spec).status)
    }

    @Test
    fun testerAbortsUnsafeConditionAndOnlyReads() = runBlocking {
        val car = baseCar().apply { put("010C", "410C0B40"); put("0111", "41112A") }
        val elm = HookElm(car)
        val obd = ObdService(ElmClient(elm))
        assertTrue(obd.initialize(Profiles.AUTO).ok)
        val def = ComponentTests.definitions(false).first { it.id == TestId.THROTTLE_SWEEP }
        val quick = def.copy(phases = def.phases.map { it.copy(seconds = 1) })
        val (_, abort) = ComponentTester(obd).run(quick, { _, _ -> }) { }
        assertNotNull(abort); assertTrue(abort!!.contains("MATI"))

        car["010C"] = "410C0000"
        val (s, ok) = ComponentTester(obd).run(quick, { _, _ -> }) { }
        assertNull(ok)
        assertTrue(s.any { it.signal == Signal.THROTTLE })
        allSafe(elm.received)
        assertTrue(ComponentTests.ACTIVE_TEST_NOTE.contains("Techstream"))
    }
}

