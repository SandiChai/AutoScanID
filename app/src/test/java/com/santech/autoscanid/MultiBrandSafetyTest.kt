package com.santech.autoscanid

import com.santech.autoscanid.elm.ElmClient
import com.santech.autoscanid.elm.Profiles
import com.santech.autoscanid.obd.Dtc
import com.santech.autoscanid.obd.FakeJdmElm
import com.santech.autoscanid.obd.ObdParser
import com.santech.autoscanid.obd.ObdService
import com.santech.autoscanid.obd.RepairGuide
import com.santech.autoscanid.obd.VehicleInfoParser
import com.santech.autoscanid.safety.SafetyException
import com.santech.autoscanid.safety.SafetyGuard
import com.santech.autoscanid.transport.Transport
import com.santech.autoscanid.vehicle.Make
import com.santech.autoscanid.vehicle.Market
import com.santech.autoscanid.vehicle.VinDecoder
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

/**
 * Simulasi mobil Honda/Mitsubishi modern (ISO 15765-4 CAN 11bit 500k) yang
 * menyediakan VIN lewat Mode 09 dan dua ECU (mesin 7E8 + transmisi 7E9).
 */
class FakeCanElm(private val vinFrames: List<String>) : Transport {
    override val name = "FakeCAN"
    private val rx = ConcurrentLinkedQueue<Int>()
    private val line = StringBuilder()
    val received = mutableListOf<String>()

    override val input: InputStream = object : InputStream() {
        override fun read(): Int { while (true) { rx.poll()?.let { return it }; Thread.sleep(1) } } // blokir seperti socket asli
        override fun available(): Int = rx.size
    }
    override val output: OutputStream = object : OutputStream() {
        override fun write(b: Int) {
            if (b.toChar() == '\r') { respond(line.toString().trim().uppercase()); line.setLength(0) } else line.append(b.toChar())
        }
    }
    private fun reply(s: String) = "$s\r\r>".forEach { rx.add(it.code) }
    private fun respond(cmd: String) {
        val c = cmd.replace(" ", "")
        received += c
        when {
            c == "ATZ" -> reply("\r\rELM327 v1.5")
            c == "ATDPN" -> reply("A6")
            c == "ATRV" -> reply("14.2V")
            c.startsWith("AT") -> reply("OK")
            // Dua ECU menjawab: mesin (PID 0C, 0D, 05 ...) dan transmisi (PID 05, 0D)
            c == "0100" -> reply("SEARCHING...\r4100BE3FA813\r4100 98180001".replace(" ", ""))
            c == "0120" -> reply("NO DATA")
            c == "0101" -> reply("410100076500")
            c == "011C" -> reply("411C06")
            c == "03" -> reply("4300")
            c == "07" -> reply("4701030100") // P0301 pending
            c == "0A" -> reply("4A00")
            c == "0902" -> reply(vinFrames.joinToString("\r"))
            c == "090A" -> reply("NO DATA")
            c == "010C" -> reply("410C0BB8")
            c == "0105" -> reply("41055A")
            else -> reply("NO DATA")
        }
    }
    override fun close() {}
}

class MultiBrandSafetyTest {

    // ------------------------------------------------------------ SafetyGuard

    @Test
    fun allProfileCommandsAreAllowed() {
        val all = Profiles.BASE_INIT + Profiles.all.flatMap { it.commands } +
            listOf("ATZ", "ATDPN", "ATRV", "ATI", "0100", "0101", "010C", "03", "07", "0A", "0902", "090A",
                "020200", "020C00", "011C", "01 0C")
        all.forEach { assertEquals("$it harus diizinkan", SafetyGuard.Kind.ALLOWED, SafetyGuard.check(it).kind) }
    }

    @Test
    fun dangerousServicesAreBlocked() {
        val blocked = listOf(
            "08", "0801", "10", "1003", "1101", "14FF00", "2701", "2E1234AA", "2F123403", "3101FF00",
            "3B01", "3400", "3601", "21", "22F190", "1A80", "1902", "3E00", "85", // layanan pabrikan / UDS / KWP
            "ATWM8213F13E", "ATPP0CSV23", "ATBRD23", "ATLP", "ATMA", // adapter berisiko
            "0", "0G", "010C0D0E0F101112", "XYZ", "",
        )
        blocked.forEach { assertEquals("$it harus diblokir", SafetyGuard.Kind.BLOCKED, SafetyGuard.check(it).kind) }
    }

    @Test
    fun clearNeedsPermission() {
        assertEquals(SafetyGuard.Kind.NEEDS_CLEAR_PERMISSION, SafetyGuard.check("04").kind)
        try { SafetyGuard.enforce("04", clearPermission = false); fail() } catch (e: SafetyException) { }
        SafetyGuard.enforce("04", clearPermission = true)
        assertEquals(SafetyGuard.Kind.BLOCKED, SafetyGuard.check("0401").kind)
    }

    @Test
    fun blockedCommandNeverReachesCar() = runBlocking {
        val fake = FakeJdmElm()
        val elm = ElmClient(fake)
        for (cmd in listOf("2E0101FF", "3101FF00", "04", "ATWM8213F13E", "1101")) {
            try { elm.send(cmd); fail("$cmd harus diblokir") } catch (e: SafetyException) { }
        }
        assertTrue("Tidak boleh ada yang terkirim: ${fake.received}", fake.received.isEmpty())
        elm.send("ATI")
        assertEquals(listOf("ATI"), fake.received)
    }

    // ------------------------------------------------------------ VIN

    @Test
    fun vinNorthAmericaHonda() {
        val v = VinDecoder.decode("1HGCM82633A004352", currentYear = 2026)!!
        assertEquals(Make.HONDA, v.make)
        assertEquals("Amerika Serikat", v.country)
        assertEquals(2003, v.modelYear)
        assertEquals(true, v.checkDigitValid)
    }

    @Test
    fun vinIndonesiaBrands() {
        val honda = VinDecoder.decode("MHRGK5850JJ200123", 2026)!!
        assertEquals(Make.HONDA, honda.make)
        assertEquals("Indonesia", honda.country)
        assertEquals(2018, honda.modelYear)
        assertNull(honda.checkDigitValid) // check digit opsional di luar Amerika Utara
        assertEquals(Make.MITSUBISHI, VinDecoder.decode("MK2NCXTARKJ000123", 2026)!!.make)
        assertEquals(Make.TOYOTA, VinDecoder.decode("MHFAB1BY5N3025283", 2026)!!.make)
        assertEquals(2022, VinDecoder.decode("MHFAB1BY5N3025283", 2026)!!.modelYear)
    }

    @Test
    fun vinYearAmbiguity() {
        // 'T' = 1996 atau 2026: CAN -> pilih 2026, K-line -> 1996
        val can = VinDecoder.decode("JTEBU5JR0T5000001", 2026, isCan = true)!!
        assertEquals(listOf(1996, 2026), can.yearCandidates)
        assertEquals(2026, can.modelYear)
        assertEquals(1996, VinDecoder.decode("JTEBU5JR0T5000001", 2026, isCan = false)!!.modelYear)
        // Format salah (huruf I/O/Q dilarang, panjang salah)
        assertNull(VinDecoder.decode("JTEBU5JR0O5000001", 2026))
        assertNull(VinDecoder.decode("ABC", 2026))
    }

    @Test
    fun vinFromKlineMessages() {
        // Non-CAN: 5 pesan, pesan pertama diisi 3 byte 0x00
        val vin = "1HGCM82633A004352"
        val bytes = listOf(0, 0, 0) + vin.map { it.code }
        val msgs = (0 until 5).map { i -> intArrayOf(0x49, 0x02, i + 1) + bytes.subList(i * 4, i * 4 + 4).toIntArray() }
        assertEquals(vin, VehicleInfoParser.parseVin(msgs.reversed(), isCan = false))
    }

    @Test
    fun vinFromCanMultiFrame() {
        val lines = listOf("014", "0:490201314847", "1:434D3832363333", "2:41303034333532")
        val msgs = ObdParser.messages(lines, isCan = true)
        assertEquals("1HGCM82633A004352", VehicleInfoParser.parseVin(msgs, isCan = true))
    }

    // ------------------------------------------------------------ Multi merk

    @Test
    fun profileOrderPerBrand() {
        assertEquals("toyota_jdm_torque", Profiles.orderFor(Make.TOYOTA, Market.JDM).first().id)
        assertTrue(Profiles.orderFor(Make.TOYOTA, Market.STANDARD).any { it.id == "toyota_jdm_torque" })
        assertEquals("obd2_auto", Profiles.orderFor(Make.TOYOTA, Market.STANDARD).first().id)
        assertEquals(listOf("obd2_auto"), Profiles.orderFor(Make.HONDA, Market.STANDARD).map { it.id })
        assertEquals("mitsubishi", Profiles.orderFor(Make.MITSUBISHI, Market.JDM).first().id)
        assertEquals("obd2_auto", Profiles.orderFor(Make.MITSUBISHI, Market.STANDARD).first().id)
        val forced = Profiles.orderFor(Make.HONDA, Market.STANDARD, forcedId = "toyota_jdm_common")
        assertEquals(listOf("toyota_jdm_common", "obd2_auto"), forced.map { it.id })
    }

    @Test
    fun manufacturerCodesAreBrandScoped() {
        assertTrue(Dtc.describe("P1349", Make.TOYOTA).contains("VVT"))
        val honda = Dtc.describe("P1349", Make.HONDA)
        assertFalse(honda.contains("VVT"))
        assertTrue(honda.contains("Honda"))
        assertNotNull(RepairGuide.forCode("P1349", Make.TOYOTA))
        assertNull(RepairGuide.forCode("P1349", Make.MITSUBISHI))
        // Kode generik berlaku untuk semua merk
        assertEquals(Dtc.describe("P0420", Make.HONDA), Dtc.describe("P0420", Make.TOYOTA))
        assertNotNull(RepairGuide.forCode("P0301", Make.MITSUBISHI))
    }

    @Test
    fun canCarWithTwoEcusAndVin() = runBlocking {
        val fake = FakeCanElm(listOf("014", "0:490201314847", "1:434D3832363333", "2:41303034333532"))
        val obd = ObdService(ElmClient(fake))
        obd.make = Make.HONDA
        val r = obd.initialize(Profiles.AUTO)
        assertTrue(r.message, r.ok)
        assertTrue(obd.isCan)
        // Gabungan PID dari 2 ECU
        assertTrue(obd.supportedPids.containsAll(listOf(0x0C, 0x05, 0x1C, 0x0D)))
        val info = obd.readVehicleInfo(2026)
        assertEquals("1HGCM82633A004352", info.vin)
        assertEquals(Make.HONDA, info.vinInfo!!.make)
        assertEquals("EOBD (Eropa)", info.obdStandard)
        assertEquals(listOf("P0301"), obd.readDtcs(0x07))
        assertTrue(obd.readDtcs(0x03).isEmpty())
        assertTrue(obd.readDtcs(0x0A).isEmpty())
        // Tidak ada layanan selain yang aman yang pernah dikirim
        fake.received.filter { !it.startsWith("AT") }.forEach {
            assertEquals(it, SafetyGuard.Kind.ALLOWED, SafetyGuard.check(it).kind)
        }
    }
}
