package com.santech.autoscanid

import com.santech.autoscanid.component.ComponentTests
import com.santech.autoscanid.elm.ElmClient
import com.santech.autoscanid.elm.Profiles
import com.santech.autoscanid.guide.MenuGuides
import com.santech.autoscanid.guide.UsageGuide
import com.santech.autoscanid.i18n.I18n
import com.santech.autoscanid.i18n.Lang
import com.santech.autoscanid.i18n.trf
import com.santech.autoscanid.learning.LearningProcedures
import com.santech.autoscanid.monitor.Level
import com.santech.autoscanid.monitor.MonContext
import com.santech.autoscanid.monitor.MonId
import com.santech.autoscanid.monitor.MonitorEngine
import com.santech.autoscanid.monitor.MonitorRules
import com.santech.autoscanid.obd.MonitorStatus
import com.santech.autoscanid.obd.ObdService
import com.santech.autoscanid.obd.Pids
import com.santech.autoscanid.optimize.Confidence
import com.santech.autoscanid.optimize.OptState
import com.santech.autoscanid.optimize.Optimizer
import com.santech.autoscanid.optimize.Specs
import com.santech.autoscanid.report.Severity
import com.santech.autoscanid.safety.SafetyGuard
import com.santech.autoscanid.vehicle.Make
import com.santech.autoscanid.vehicle.Market
import com.santech.autoscanid.vehicle.VehicleSelection
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class I18nMonitorTest {

    @After
    fun resetLang() { I18n.lang = Lang.ID }

    private fun src(rel: String): String =
        listOf(File("app/src/main/java/com/santech/autoscanid/$rel"), File("src/main/java/com/santech/autoscanid/$rel"))
            .first { it.exists() }.readText()

    /** Kunci mentah (seperti tertulis di kode sumber) dari tabel terjemahan. */
    private val tableRaw: Set<String> by lazy {
        Regex("""T\("((?:[^"\\]|\\.)*)", """).findAll(src("i18n/Translations.kt")).map { it.groupValues[1] }.toSet()
    }

    private val uiFiles = listOf("ui/Screens.kt", "ui/ServiceScreens.kt", "ui/ScannerViewModel.kt", "ui/MonitorScreens.kt", "ui/NoScanScreen.kt", "monitor/Monitoring.kt")

    // ------------------------------------------------------------------ Bahasa

    @Test
    fun everyUiTextHasEnglishAndJapanese() {
        val call = Regex("""\b(?:tr|trf|Msg)\("((?:[^"\\]|\\.)*)"""")
        val missing = uiFiles.flatMap { f -> call.findAll(src(f)).map { it.groupValues[1] }.filter { it !in tableRaw }.map { "$f: $it" } }
        assertTrue("Belum diterjemahkan:\n" + missing.joinToString("\n"), missing.isEmpty())
        // Tidak ada string kosong dan format %s/%d/%.1f identik di ketiga bahasa
        val spec = Regex("""%(?:\.\d+)?[sdf]""")
        I18n.table.forEach { t ->
            assertTrue(t.id, t.en.isNotBlank() && t.ja.isNotBlank())
            val a = spec.findAll(t.id).map { it.value }.sorted().toList()
            assertEquals("Format EN: ${t.id}", a, spec.findAll(t.en).map { it.value }.sorted().toList())
            assertEquals("Format JA: ${t.id}", a, spec.findAll(t.ja).map { it.value }.sorted().toList())
        }
        assertEquals("Ada kunci ganda", I18n.table.size, I18n.table.map { it.id }.toSet().size)
    }

    @Test
    fun dataLabelsAreTranslated() {
        val labels = mutableListOf<String>()
        labels += MonId.entries.flatMap { listOf(it.nameKey, it.functionKey) }
        labels += OptState.entries.map { it.label }
        labels += Severity.entries.map { it.label }
        labels += Confidence.entries.map { it.label }
        labels += Market.entries.map { it.display } + Make.OTHER.display
        labels += Pids.all.map { it.name }
        labels += MonitorStatus.decode(intArrayOf(0x00, 0x07, 0xFF, 0x00)).monitors.map { it.name }
        labels += Optimizer.plan.map { it.second }
        labels += Make.entries.flatMap { m -> LearningProcedures.forMake(m).let { p -> p.steps.map { it.title } + p.name } }
        labels += ComponentTests.definitions(false).map { it.title } + ComponentTests.definitions(true).map { it.title }
        labels += Regex("""^\s+[A-Z_]+\("([^"]+)"\),?$""", RegexOption.MULTILINE)
            .findAll(src("ui/ScannerViewModel.kt")).map { it.groupValues[1] } // ConnState
        val missing = labels.distinct().filter { !I18n.has(it) }
        assertTrue("Label data belum diterjemahkan: $missing", missing.isEmpty())
    }

    @Test
    fun switchingLanguageChangesText() {
        I18n.lang = Lang.EN
        assertEquals("Read codes", com.santech.autoscanid.i18n.tr("Baca kode"))
        assertEquals("Stored codes (3)", trf("Kode tersimpan (%s)", 3))
        I18n.lang = Lang.JA
        assertEquals("コード読み取り", com.santech.autoscanid.i18n.tr("Baca kode"))
        assertEquals("確定コード(3)", trf("Kode tersimpan (%s)", 3))
        I18n.lang = Lang.ID
        assertEquals("Baca kode", com.santech.autoscanid.i18n.tr("Baca kode"))
        // Teks tanpa terjemahan tidak pernah kosong/crash
        I18n.lang = Lang.JA
        assertEquals("teks belum ada", com.santech.autoscanid.i18n.tr("teks belum ada"))
        assertEquals(Lang.JA, Lang.fromCode("ja")); assertEquals(null, Lang.fromCode("xx"))
    }

    // ------------------------------------------------------------------ Panduan setiap menu

    @Test
    fun everyMenuHasGuideInThreeLanguages() {
        val screens = Regex("""enum class Screen \{([^}]*)\}""").find(src("ui/ScannerViewModel.kt"))!!.groupValues[1]
            .split(",").map { it.trim() }.filter { it.isNotEmpty() && it != "HOME" }
        assertTrue(screens.containsAll(listOf("MONITOR", "SETTINGS", "LEARN", "COMPONENT", "ECU_INFO", "CLEAR_FAULT")))
        screens.forEach { sc ->
            val n = MenuGuides.rawSteps(sc, Lang.ID).size
            assertTrue("Menu $sc belum punya panduan", n >= 2)
            assertEquals("Jumlah langkah EN $sc", n, MenuGuides.rawSteps(sc, Lang.EN).size)
            assertEquals("Jumlah langkah JA $sc", n, MenuGuides.rawSteps(sc, Lang.JA).size)
        }
        assertEquals(UsageGuide.rawSteps(Lang.ID).size, UsageGuide.rawSteps(Lang.EN).size)
        assertEquals(UsageGuide.rawSteps(Lang.ID).size, UsageGuide.rawSteps(Lang.JA).size)
    }

    @Test
    fun guideLabelsMatchButtonsInEveryLanguage() {
        val ui = uiFiles.joinToString("\n") { src(it) }
        val labels = (UsageGuide.referencedLabels + MenuGuides.referencedLabels).distinct()
        labels.forEach { label ->
            assertTrue("Label «$label» tidak ada di layar", ui.contains("\"$label\""))
            assertTrue("Label «$label» belum diterjemahkan", I18n.has(label))
        }
        // Dirender dengan label bahasa yang sama dengan tombolnya
        val ja = MenuGuides.steps("DTC", Lang.JA).joinToString { it.body }
        assertTrue(ja.contains("「コード読み取り」"))
        val en = MenuGuides.steps("MONITOR", Lang.EN).joinToString { it.body }
        assertTrue(en.contains("\"START MONITORING\""))
        assertFalse(en.contains("«"))
    }

    // ------------------------------------------------------------------ Monitoring Real-Time

    /** Bitmap PID didukung untuk respon 0100/0120/0140. */
    private fun bitmap(base: Int, pids: Set<Int>): String {
        var v = 0L
        for (p in pids) if (p in base + 1..base + 32) v = v or (1L shl (32 - (p - base)))
        return String.format("41%02X%08X", base, v)
    }

    private fun harrierWarm(): MutableMap<String, String> {
        val pids = setOf(0x01, 0x03, 0x04, 0x05, 0x06, 0x07, 0x0B, 0x0C, 0x0D, 0x0E, 0x0F, 0x10, 0x11, 0x14, 0x15, 0x1C, 0x20,
            0x2F, 0x40, 0x42, 0x46)
        return mutableMapOf(
            "0100" to bitmap(0x00, pids), "0120" to bitmap(0x20, pids), "0140" to bitmap(0x40, pids),
            "0101" to "410100076500", "0103" to "41030200", "0104" to "410433", "0105" to "410582",
            "0106" to "410680", "0107" to "410782", "010B" to "410B1E", "010C" to "410C0AF0", "010D" to "410D00",
            "010E" to "410E90", "010F" to "410F4B", "0110" to "411000FA", "0111" to "411126", "0114" to "411414FF",
            "012F" to "412F80", "0142" to "414236B0", "ATRV" to "14.1V",
        )
    }

    @Test
    fun monitoringWarmIdleHarrierIsNormal() = runBlocking {
        var rich = false
        val car = harrierWarm()
        val elm = HookElm(car) { c, e -> if (c == "0114") { rich = !rich; e.answers["0114"] = if (rich) "4114A0FF" else "411414FF" } }
        val obd = ObdService(ElmClient(elm))
        assertTrue(obd.initialize(Profiles.AUTO).ok)
        val spec = Specs.forVehicle(VehicleSelection(Make.TOYOTA, Market.JDM, "Harrier 2.4", "2008"))
        val m = MonitorEngine(obd, spec)
        // Semua 14 parameter utama tampil (yang tidak didukung ditandai), plus indikator tambahan yang didukung
        assertTrue(m.params.containsAll(MonId.entries.filter { it.no <= 14 }))
        assertTrue(MonId.FUEL_LEVEL in m.params && MonId.MIL in m.params)
        assertFalse(MonId.TORQUE in m.params)
        repeat(25) { m.tick() }
        val r = m.readings
        assertEquals(700.0, r.getValue(MonId.RPM).value!!, 0.1)
        assertEquals(90.0, r.getValue(MonId.COOLANT).value!!, 0.1)
        assertEquals(2.5, r.getValue(MonId.MAF).value!!, 0.01)
        assertEquals(30.0, r.getValue(MonId.MAP).value!!, 0.1)
        assertEquals(2.0, r.getValue(MonId.FUEL_SYS).value!!, 0.0)
        assertEquals(14.0, r.getValue(MonId.BATTERY).value!!, 0.01) // PID 42 = 0x3716 mV
        assertFalse("Engine Load (PID 43) tidak didukung mobil ini", r.getValue(MonId.ENGINE_LOAD).supported)
        assertEquals(Level.NA, r.getValue(MonId.ENGINE_LOAD).status.level)
        listOf(MonId.RPM, MonId.COOLANT, MonId.CALC_LOAD, MonId.MAP, MonId.MAF, MonId.FUEL_SYS, MonId.STFT, MonId.LTFT, MonId.O2, MonId.BATTERY)
            .forEach { assertEquals("$it: ${r.getValue(it).status.note.text()}", Level.OK, r.getValue(it).status.level) }
        assertTrue(m.alerts.isEmpty())
        // Parameter lambat dibaca lebih jarang (suhu: tiap 5 siklus)
        val coolantReads = elm.received.count { it == "0105" }
        val rpmReads = elm.received.count { it == "010C" }
        assertTrue("coolant $coolantReads vs rpm $rpmReads", coolantReads in 4..6 && rpmReads >= 25)
        allReadOnly(elm.received)
        // Tampilan & teks dalam 3 bahasa
        assertEquals("CLOSED LOOP (normal)", m.display(r.getValue(MonId.FUEL_SYS)))
        I18n.lang = Lang.JA
        assertEquals("クローズドループ(正常)", m.display(r.getValue(MonId.FUEL_SYS)))
        assertEquals("正常", r.getValue(MonId.IAT).status.note.text())
        I18n.lang = Lang.EN
        assertTrue(MonitorRules.reference(MonId.RPM, spec).text().startsWith("Warm idle: 650–750 rpm"))
    }

    @Test
    fun monitoringRaisesAlerts() = runBlocking {
        val car = harrierWarm().apply {
            put("0105", "410596")   // 110 °C
            put("0107", "4107A0")   // LTFT +25 %
            put("0142", "414230D4") // 12,5 V saat mesin hidup
        }
        val obd = ObdService(ElmClient(HookElm(car)))
        assertTrue(obd.initialize(Profiles.AUTO).ok)
        val m = MonitorEngine(obd, Specs.TOYOTA_2AZFE)
        m.tick()
        val ids = m.alerts.map { it.id }.toSet()
        assertTrue(ids.toString(), ids.containsAll(setOf(MonId.COOLANT, MonId.LTFT, MonId.BATTERY)))
        assertTrue(m.readings.getValue(MonId.COOLANT).status.note.text().contains("OVERHEAT"))
        assertTrue(m.readings.getValue(MonId.LTFT).status.note.text().contains("kurus"))
        I18n.lang = Lang.EN
        assertTrue(m.readings.getValue(MonId.LTFT).status.note.text().contains("lean"))
    }

    @Test
    fun monitoringRules() {
        val spec = Specs.TOYOTA_2AZFE
        val cold = MonContext(rpm = 1100.0, speed = 0.0, coolant = 40.0, throttle = 15.0, fuelStatus = 1)
        val warm = MonContext(rpm = 700.0, speed = 0.0, coolant = 90.0, throttle = 15.0, fuelStatus = 2)
        val off = MonContext(rpm = 0.0, speed = 0.0, coolant = 30.0, throttle = 15.0, fuelStatus = 0)
        assertEquals(Level.INFO, MonitorRules.evaluate(MonId.RPM, 1100.0, cold, spec).level)       // idle tinggi saat dingin normal
        assertEquals(Level.WARN, MonitorRules.evaluate(MonId.RPM, 900.0, warm, spec).level)        // di luar 650–750
        assertEquals(Level.ALERT, MonitorRules.evaluate(MonId.COOLANT, -40.0, warm, spec).level)   // sensor putus
        assertEquals(Level.WARN, MonitorRules.evaluate(MonId.MAP, 60.0, warm, spec).level)         // vakum lemah
        assertEquals(Level.INFO, MonitorRules.evaluate(MonId.MAP, 100.0, off, spec).level)
        assertEquals(Level.WARN, MonitorRules.evaluate(MonId.MAF, 0.7, warm, spec).level)          // < 1 g/s
        assertEquals(Level.WARN, MonitorRules.evaluate(MonId.FUEL_SYS, 1.0, warm, spec).level)     // open loop padahal panas
        assertEquals(Level.INFO, MonitorRules.evaluate(MonId.FUEL_SYS, 1.0, cold, spec).level)
        assertEquals(Level.ALERT, MonitorRules.evaluate(MonId.FUEL_SYS, 8.0, warm, spec).level)
        assertEquals(Level.INFO, MonitorRules.evaluate(MonId.STFT, 25.0, cold, spec).level)        // open loop
        assertEquals(Level.WARN, MonitorRules.evaluate(MonId.STFT, 25.0, warm, spec).level)
        assertEquals(Level.WARN, MonitorRules.evaluate(MonId.O2, 0.1, warm, spec, List(20) { 0.1 }).level)
        assertEquals(Level.OK, MonitorRules.evaluate(MonId.BATTERY, 12.6, off, spec).level)
        assertEquals(Level.ALERT, MonitorRules.evaluate(MonId.BATTERY, 15.6, warm, spec).level)
        // Honda memakai acuan MAP 20–34 kPa
        val honda = Specs.forVehicle(VehicleSelection(Make.HONDA, Market.STANDARD, "Jazz", "2010"))
        assertEquals(Level.WARN, MonitorRules.evaluate(MonId.MAP, 40.0, warm, honda).level)
        assertEquals(Level.OK, MonitorRules.evaluate(MonId.MAP, 40.0, warm, spec).level)
        // Semua pesan punya terjemahan
        MonId.entries.forEach { id ->
            for (l in Lang.entries) {
                val t = MonitorRules.reference(id, spec).text(l)
                assertFalse("$id $l: $t", t.contains("%s") || t.isBlank())
            }
            assertTrue(I18n.has(MonitorRules.reference(id, spec).key))
        }
        assertNotEquals(MonitorRules.fuelStatusText(2).text(Lang.ID), MonitorRules.fuelStatusText(2).text(Lang.JA))
    }

    @Test
    fun lambdaSensorCarUsesLambdaUnit() = runBlocking {
        val pids = setOf(0x01, 0x03, 0x05, 0x0C, 0x0D, 0x20, 0x34)
        val car = mutableMapOf("0100" to bitmap(0x00, pids), "0120" to bitmap(0x20, pids), "010C" to "410C0AF0",
            "0105" to "410582", "0103" to "41030200", "0134" to "413480008000", "010D" to "410D00")
        val obd = ObdService(ElmClient(HookElm(car)))
        assertTrue(obd.initialize(Profiles.AUTO).ok)
        val m = MonitorEngine(obd, Specs.TOYOTA_2AZFE, slowEvery = 1)
        assertEquals("λ", m.unitFor(MonId.O2))
        m.tick()
        assertEquals(1.0, m.readings.getValue(MonId.O2).value!!, 0.01)
        assertEquals(Level.OK, m.readings.getValue(MonId.O2).status.level)
        assertEquals("V (OBD)", m.unitFor(MonId.BATTERY)) // tanpa PID 42 → ATRV
    }

    private fun allReadOnly(cmds: List<String>) = cmds.forEach {
        assertTrue("tidak aman: $it", SafetyGuard.check(it).kind == SafetyGuard.Kind.ALLOWED)
    }

    @Test
    fun blinkCodesParseAndMapToObd2() {
        assertEquals(listOf(25), com.santech.autoscanid.obd.BlinkCodes.parse("2-5"))
        assertEquals(listOf(25, 31), com.santech.autoscanid.obd.BlinkCodes.parse("25, 31"))
        assertEquals(listOf(1), com.santech.autoscanid.obd.BlinkCodes.parse("1"))
        val lean = com.santech.autoscanid.obd.BlinkCodes.find(25)!!
        assertEquals(listOf("P0171"), lean.pCodes)
        // Setiap padanan kode P punya penjelasan di kamus DTC aplikasi
        com.santech.autoscanid.obd.BlinkCodes.ENGINE.flatMap { it.pCodes }.forEach { c ->
            assertTrue(c, com.santech.autoscanid.obd.Dtc.describe(c, Make.TOYOTA).isNotBlank())
        }
    }
}
