package com.santech.autoscanid.obd

import com.santech.autoscanid.elm.ElmClient
import com.santech.autoscanid.elm.Profiles
import com.santech.autoscanid.transport.Transport
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.InputStream
import java.io.OutputStream
import java.util.concurrent.ConcurrentLinkedQueue

/**
 * Simulasi adapter ELM327 + ECU Toyota JDM (K-line 9600 baud, alamat 13).
 * ECU hanya menjawab bila adapter diset ATIB96 dan header ke alamat 13,
 * meniru perilaku Harrier JDM yang tidak mau bicara di 10400 baud.
 */
class FakeJdmElm : Transport {
    override val name = "FakeELM"
    private val rx = ConcurrentLinkedQueue<Int>()
    private val line = StringBuilder()
    private var baud96 = false
    private var headerTo13 = false
    var cleared = false
    var engineRunning = true
    /** Semua perintah yang benar-benar sampai ke "mobil" (untuk uji keamanan). */
    val received = mutableListOf<String>()

    override val input: InputStream = object : InputStream() {
        override fun read(): Int { while (true) { rx.poll()?.let { return it }; Thread.sleep(1) } } // blokir seperti socket asli
        override fun available(): Int = rx.size
    }

    override val output: OutputStream = object : OutputStream() {
        override fun write(b: Int) {
            val c = b.toChar()
            if (c == '\r') {
                respond(line.toString().trim().uppercase())
                line.setLength(0)
            } else line.append(c)
        }
    }

    private fun reply(s: String) {
        ("$s\r\r>").forEach { rx.add(it.code) }
    }

    private fun respond(cmd: String) {
        val c = cmd.replace(" ", "")
        received += c
        when {
            c == "ATZ" -> { baud96 = false; headerTo13 = false; reply("\r\rELM327 v1.5") }
            c == "ATIB96" -> { baud96 = true; reply("OK") }
            c == "ATIB10" -> { baud96 = false; reply("OK") }
            c.startsWith("ATSH") -> { headerTo13 = c.length >= 8 && c.substring(6, 8) == "13"; reply("OK") }
            c == "ATDPN" -> reply("A5")
            c == "ATRV" -> reply("12.6V")
            c.startsWith("AT") -> reply("OK")
            !(baud96 && headerTo13) -> reply("BUS INIT: ...ERROR")
            c == "0100" -> reply("BUS INIT: ...OK\r4100BE3EB811")
            c == "0120" -> reply("412080000001")
            c == "0140" -> reply("414040000000")
            c == "0101" -> reply(if (cleared) "410100076504" else "410182076504")
            c == "03" -> reply(if (cleared) "NO DATA" else "43017104200000")
            c == "07" -> reply("NO DATA")
            c == "04" -> { cleared = true; reply("44") }
            c == "010C" -> reply(if (engineRunning) "410C1AF8" else "410C0000")
            c == "011C" -> reply("411C0A")
            c == "0902" || c == "090A" || c == "0A" -> reply("NO DATA")
            c == "0105" -> reply("41057B")
            c == "010D" -> reply("410D00")
            c == "0106" -> reply("410685")
            c == "0107" -> reply("410790")
            c == "0110" -> reply("41100118")
            c == "0111" -> reply("411120")
            c == "0104" -> reply("41044D")
            // Freeze frame: kode P0171 tercatat di 62 km/j
            c == "020200" -> reply(if (cleared) "4202000000" else "4202000171")
            c == "020000" -> reply("4200007E180000")
            c == "020300" -> reply("42030002")
            c == "020400" -> reply("4204006A")
            c == "020500" -> reply("4205007B")
            c == "020600" -> reply("42060085")
            c == "020700" -> reply("42070090")
            c == "020C00" -> reply("420C001AF8")
            c == "020D00" -> reply("420D003E")
            else -> reply("NO DATA")
        }
    }

    override fun close() {}
}

class ObdServiceSimTest {

    @Test
    fun autoProfileFailsButHarrierProfileWorks() = runBlocking {
        val fake = FakeJdmElm()
        val obd = ObdService(ElmClient(fake))

        val auto = obd.initialize(Profiles.AUTO)
        assertFalse(auto.ok)

        val harrier = obd.initialize(Profiles.HARRIER_JDM)
        assertTrue(harrier.message, harrier.ok)
        assertEquals("ISO 14230-4 KWP (inisialisasi cepat)", harrier.protocol)
        assertEquals("12.6V", harrier.voltage)
        assertTrue(obd.supportedPids.containsAll(listOf(0x0C, 0x05, 0x21, 0x40, 0x42)))
    }

    @Test
    fun healthReportDtcAndClear() = runBlocking {
        val fake = FakeJdmElm()
        val obd = ObdService(ElmClient(fake))
        assertTrue(obd.initialize(Profiles.HARRIER_JDM).ok)

        val report = obd.healthReport()
        assertEquals(listOf("P0171", "P0420"), report.stored.map { it.code })
        assertTrue(report.pending.isEmpty())
        assertTrue(report.monitor!!.milOn)
        assertEquals(2, report.monitor!!.dtcCount)

        assertEquals(1726.0, obd.readPid(Pids.byPid.getValue(0x0C))!!, 0.01)
        assertEquals(83.0, obd.readPid(Pids.byPid.getValue(0x05))!!, 0.01)
        assertEquals(null, obd.readPid(Pids.byPid.getValue(0x5C))) // NO DATA -> null

        // Mesin hidup -> hapus kode ditolak, perintah 04 tidak pernah dikirim
        try {
            obd.clearDtcs(); org.junit.Assert.fail("Harus ditolak saat mesin hidup")
        } catch (e: EngineRunningException) { }
        assertFalse(fake.received.contains("04"))

        fake.engineRunning = false
        assertTrue(obd.clearDtcs())
        assertTrue(fake.received.contains("04"))
        assertTrue(obd.readDtcs(0x03).isEmpty())
        assertFalse(obd.readMonitorStatus()!!.milOn)
    }

    @Test
    fun freezeFrame() = runBlocking {
        val fake = FakeJdmElm()
        val obd = ObdService(ElmClient(fake))
        assertTrue(obd.initialize(Profiles.HARRIER_JDM).ok)
        val ff = obd.readFreezeFrame()
        assertEquals("P0171", ff.dtc)
        assertEquals("62", ff.valueOf("Kecepatan kendaraan"))
        assertEquals("1726", ff.valueOf("Putaran mesin (RPM)"))
        assertEquals("12.5", ff.valueOf("Fuel trim jangka panjang B1"))
        assertTrue(ff.items.first().value.startsWith("Dengan umpan balik"))
        // PID yang tidak ada di bitmask freeze frame tidak diminta
        assertEquals(null, ff.valueOf("Aliran udara MAF"))

        fake.engineRunning = false
        obd.clearDtcs()
        assertEquals(null, obd.readFreezeFrame().dtc)
    }

    @Test
    fun quickCheckFromSimulatedIdle() = runBlocking {
        val obd = ObdService(ElmClient(FakeJdmElm()))
        obd.initialize(Profiles.HARRIER_JDM)
        val values = obd.readValues(QuickCheck.PIDS)
        assertEquals(1726.0, values[0x0C]!!, 0.01)
        val avg = QuickCheck.average(listOf(values, values))
        val results = QuickCheck.evaluate(avg, QuickCheck.parseVoltage("14.1V"))
        val trim = results.first { it.title == "Fuel trim" }
        assertEquals(CheckLevel.WARN, trim.level) // 3.9 + 12.5 = 16.4% kurus
        assertEquals(CheckLevel.OK, results.first { it.title == "Pengisian (alternator)" }.level)
    }

    @Test
    fun reportText() = runBlocking {
        val obd = ObdService(ElmClient(FakeJdmElm()))
        obd.initialize(Profiles.HARRIER_JDM)
        val text = ReportFormatter.format(obd.healthReport(), "Toyota Harrier 2.4 (2008)")
        assertTrue(text.contains("P0171"))
        assertTrue(text.contains("Lampu Check Engine"))
        assertTrue(text.contains("AutoScan ID"))
    }
}
