package com.santech.autoscanid.component

import com.santech.autoscanid.obd.ObdService
import com.santech.autoscanid.obd.Pids
import com.santech.autoscanid.obd.QuickCheck
import com.santech.autoscanid.optimize.SpecSet
import kotlinx.coroutines.delay
import java.io.IOException
import java.util.Locale
import kotlin.math.abs

/**
 * Uji Komponen (pasif) — pengganti aman untuk "Actuator Test".
 *
 * Actuator test sungguhan (ECU diperintah menyalakan injektor, pompa bensin, kipas, VSV, dll.)
 * memakai layanan tulis/kontrol khusus pabrikan (Active Test Techstream, HDS, MUT-III). Perintah
 * itu DIBLOKIR SafetyGuard. Di sini pengguna yang menggerakkan komponen (starter, pedal gas,
 * beban listrik) dan aplikasi HANYA MEMBACA respons sensor lewat OBD standar, lalu
 * membandingkannya dengan nilai di manual servis.
 */
enum class TestId { CRANKING, CHARGING_LOAD, THROTTLE_SWEEP, O2_RESPONSE, WARMUP_THERMOSTAT }

enum class EngineNeed { OFF_IGNITION_ON, RUNNING, RUNNING_WARM, COLD_START }

enum class TestStatus { PASS, WARN, FAIL, NO_DATA }

/** pid = -1 berarti tegangan adaptor (ATRV). */
data class Signal(val pid: Int) {
    companion object {
        val VOLT = Signal(-1)
        val RPM = Signal(0x0C)
        val COOLANT = Signal(0x05)
        val THROTTLE = Signal(0x11)
        val PEDAL = Signal(0x49)
        val O2_FRONT = Signal(0x14)
        val O2_REAR = Signal(0x15)
        val AF_LAMBDA = Signal(0x34)
        val WR_LAMBDA = Signal(0x24)
    }
}

data class Phase(
    val instruction: String,
    val seconds: Int,
    val signals: List<Signal>,
    /** Jeda antar putaran baca (ms). 0 = secepat mungkin. */
    val intervalMs: Long = 0,
    /** Selesai lebih cepat bila kondisi terpenuhi. */
    val endWhen: ((Map<Signal, Double?>) -> Boolean)? = null,
    /** Hentikan uji (keselamatan) bila mengembalikan pesan. */
    val abortWhen: ((Map<Signal, Double?>) -> String?)? = null,
)

data class Sample(val phase: Int, val tMs: Long, val signal: Signal, val value: Double)

data class ComponentTestDef(
    val id: TestId,
    val title: String,
    val replaces: String,
    val purpose: String,
    val engine: EngineNeed,
    val conditions: List<String>,
    val phases: List<Phase>,
    val source: String,
)

data class TestResult(
    val id: TestId,
    val status: TestStatus,
    val summary: String,
    val details: List<String>,
    val advice: List<String>,
)

object ComponentTests {

    const val ACTIVE_TEST_NOTE =
        "Actuator test penuh (ECU menyalakan injektor, pompa bensin, kipas, VSV, dll.) hanya aman dengan alat resmi " +
            "pabrikan: Toyota Techstream (Active Test), Honda HDS, Mitsubishi MUT-III. Perintah kontrol seperti itu sengaja " +
            "diblokir aplikasi ini agar tidak ada risiko ECU atau komponen rusak. Uji di bawah memakai cara pasif: Anda " +
            "menggerakkan komponen, aplikasi membaca respons sensornya."

    fun definitions(useLambda: Boolean): List<ComponentTestDef> = listOf(
        ComponentTestDef(
            TestId.CRANKING, "Uji Aki & Starter (cranking)", "Active Test starter/aki",
            "Mengukur tegangan terendah saat starter berputar untuk menilai aki, kabel, dan motor starter.",
            EngineNeed.OFF_IGNITION_ON,
            listOf("Mesin mati, kunci kontak ON.", "Transmisi P/N, rem tangan ditarik.", "Jangan menstarter lebih dari 10 detik."),
            listOf(
                Phase("Biarkan kunci kontak ON (mesin mati). Mengukur tegangan aki diam...", 4, listOf(Signal.VOLT, Signal.RPM), 250,
                    abortWhen = { m -> m[Signal.RPM]?.let { if (it > 300) "Mesin hidup. Matikan mesin lalu ulangi uji." else null } }),
                Phase("STARTER SEKARANG dan hidupkan mesin (maks. 10 detik).", 12, listOf(Signal.VOLT)),
            ),
            "Toyota Starting & Charging System training: bila tegangan saat cranking di bawah 9,6 V aki kemungkinan lemah; " +
                "batas umum minimum 9,6 V saat cranking (Bosch).",
        ),
        ComponentTestDef(
            TestId.CHARGING_LOAD, "Uji Pengisian dengan Beban", "Active Test alternator",
            "Membandingkan tegangan pengisian tanpa beban dan dengan beban listrik besar.",
            EngineNeed.RUNNING,
            listOf("Mesin idle, kendaraan diam, rem tangan ditarik."),
            listOf(
                Phase("Matikan semua beban listrik (AC, lampu, blower). Mengukur...", 15, listOf(Signal.VOLT, Signal.RPM), 500),
                Phase("Nyalakan lampu utama (jauh), blower maksimum, dan defogger belakang. Mengukur...", 20,
                    listOf(Signal.VOLT, Signal.RPM), 500),
            ),
            "Manual servis Toyota – Charging System Inspection (tegangan standar tanpa beban; dengan beban arus ≥ 30 A diukur " +
                "dengan tang ampere). Batas 13,0 V dengan beban = pedoman umum.",
        ),
        ComponentTestDef(
            TestId.THROTTLE_SWEEP, "Uji Sensor Throttle & Pedal Gas", "Active Test throttle/ETCS",
            "Mendeteksi sinyal sensor posisi throttle/pedal yang putus-putus atau tidak penuh.",
            EngineNeed.OFF_IGNITION_ON,
            listOf("Mesin MATI, kunci kontak ON."),
            listOf(
                Phase("Lepaskan pedal gas sepenuhnya. Mengukur posisi tertutup...", 3, listOf(Signal.THROTTLE, Signal.PEDAL, Signal.RPM),
                    abortWhen = { m -> m[Signal.RPM]?.let { if (it > 300) "Mesin hidup. Uji ini harus dengan mesin MATI." else null } }),
                Phase("Injak pedal gas PERLAHAN sampai mentok, lalu lepas perlahan. Ulangi 2 kali.", 15,
                    listOf(Signal.THROTTLE, Signal.PEDAL)),
            ),
            "Prinsip uji sweep sensor posisi throttle di manual servis (sinyal harus naik-turun halus tanpa putus); " +
                "data dibaca lewat OBD PID 11/49.",
        ),
        ComponentTestDef(
            TestId.O2_RESPONSE, if (useLambda) "Uji Respons Sensor A/F & O2" else "Uji Respons Sensor O2",
            "Active Test injection volume",
            "Memeriksa apakah sensor oksigen depan bereaksi normal saat 2.500 rpm dan saat gas disentak.",
            EngineNeed.RUNNING_WARM,
            listOf("Mesin panas (≥ 80 °C), kendaraan diam, transmisi P/N.", "Tidak ada kode sensor O2/A-F aktif."),
            listOf(
                Phase("Tahan 2.500 rpm selama 90 detik untuk memanaskan sensor.", 90, listOf(Signal.RPM, Signal.COOLANT), 1000,
                    abortWhen = { m -> m[Signal.COOLANT]?.let { if (it < 75) "Mesin belum panas. Panaskan dulu sampai ≥ 80 °C." else null } }),
                Phase("Tetap tahan 2.500 rpm. Mengukur sensor 10 detik...", 10,
                    if (useLambda) listOf(Signal.AF_LAMBDA, Signal.WR_LAMBDA) else listOf(Signal.O2_FRONT)),
                Phase("Sentak pedal gas cepat lalu lepas, 2 kali (jangan melebihi 4.000 rpm).", 12,
                    if (useLambda) listOf(Signal.AF_LAMBDA, Signal.WR_LAMBDA, Signal.O2_REAR) else listOf(Signal.O2_FRONT, Signal.O2_REAR)),
            ),
            "Manual servis Toyota – inspeksi sensor oksigen: setelah 2.500 rpm ± 90 detik, tegangan berfluktuasi 8 kali atau " +
                "lebih per 10 detik (0,40 ↔ 0,55 V); logika DTC Toyota P2195/P2196 untuk sensor A/F.",
        ),
        ComponentTestDef(
            TestId.WARMUP_THERMOSTAT, "Uji Thermostat & Pendinginan", "Active Test kipas radiator",
            "Memantau pemanasan dari mesin dingin untuk mendeteksi thermostat macet terbuka atau overheat.",
            EngineNeed.COLD_START,
            listOf("Mulai saat mesin DINGIN (suhu < 50 °C).", "Mesin idle, kendaraan diam, di tempat terbuka.",
                "Bila suhu ≥ 105 °C uji berhenti otomatis — segera matikan mesin."),
            listOf(
                Phase("Hidupkan mesin dan biarkan idle. Aplikasi memantau suhu (maks. 25 menit)...", 1500,
                    listOf(Signal.COOLANT, Signal.RPM), 5000,
                    endWhen = { m -> (m[Signal.COOLANT] ?: 0.0) >= 92 },
                    abortWhen = { m -> m[Signal.COOLANT]?.let { if (it >= 105) "Suhu ${it.toInt()} °C — OVERHEAT. Matikan mesin sekarang!" else null } }),
            ),
            "Manual servis Toyota 2AZ-FE – Thermostat: mulai membuka 80–84 °C, bukaan ≥ 10 mm pada 95 °C.",
        ),
    )

    private fun f1(v: Double) = String.format(Locale.US, "%.1f", v).replace('.', ',')
    private fun f2(v: Double) = String.format(Locale.US, "%.2f", v).replace('.', ',')

    private fun values(s: List<Sample>, phase: Int, sig: Signal) = s.filter { it.phase == phase && it.signal == sig }.map { it.value }

    fun evaluate(id: TestId, samples: List<Sample>, spec: SpecSet): TestResult = when (id) {
        TestId.CRANKING -> cranking(samples)
        TestId.CHARGING_LOAD -> charging(samples, spec)
        TestId.THROTTLE_SWEEP -> throttle(samples)
        TestId.O2_RESPONSE -> o2(samples)
        TestId.WARMUP_THERMOSTAT -> warmup(samples, spec)
    }

    private fun cranking(s: List<Sample>): TestResult {
        val rest = values(s, 0, Signal.VOLT)
        val crank = values(s, 1, Signal.VOLT)
        if (rest.isEmpty() || crank.isEmpty()) return TestResult(TestId.CRANKING, TestStatus.NO_DATA,
            "Tegangan tidak terbaca.", emptyList(), listOf("Pastikan adaptor terpasang dan ulangi."))
        val restV = rest.average(); val minV = crank.min()
        val started = crank.takeLast(4).let { t -> t.isNotEmpty() && t.average() >= 13.0 }
        val details = listOf("Tegangan aki diam: ${f2(restV)} V", "Tegangan terendah saat starter: ${f2(minV)} V",
            "Mesin hidup setelah starter: ${if (started) "ya (pengisian terdeteksi)" else "tidak terdeteksi"}")
        if (restV - minV < 0.5) return TestResult(TestId.CRANKING, TestStatus.NO_DATA,
            "Starter tidak terdeteksi.", details, listOf("Starter mesin saat instruksi \"STARTER SEKARANG\" muncul, lalu ulangi."))
        val advice = mutableListOf<String>()
        if (restV < 12.4) advice += "Tegangan aki diam rendah (< 12,4 V): isi/cek aki terlebih dahulu."
        // Banyak adaptor ELM327 mati sesaat bila tegangan < ±7 V; nilai yang hilang berarti drop sangat dalam.
        val status = when {
            minV >= 9.6 && restV >= 12.4 -> TestStatus.PASS
            minV >= 9.6 -> TestStatus.WARN
            else -> TestStatus.FAIL
        }
        if (minV < 9.6) advice += listOf(
            "Tegangan saat starter di bawah 9,6 V: aki kemungkinan lemah. Lakukan uji beban aki (battery tester) di bengkel/toko aki.",
            "Bila aki sehat, periksa terminal aki dan kabel massa/starter (kendor/korosi) lalu motor starter.",
        )
        advice += "Catatan: ATRV diukur di soket OBD (pin 16), sedikit lebih rendah dari terminal aki."
        return TestResult(TestId.CRANKING, status,
            if (status == TestStatus.FAIL) "Tegangan cranking ${f2(minV)} V — di bawah 9,6 V." else "Tegangan cranking ${f2(minV)} V (≥ 9,6 V).",
            details, advice)
    }

    private fun charging(s: List<Sample>, spec: SpecSet): TestResult {
        val v0 = values(s, 0, Signal.VOLT); val v1 = values(s, 1, Signal.VOLT)
        val rpm = values(s, 0, Signal.RPM) + values(s, 1, Signal.RPM)
        if (v0.isEmpty() || v1.isEmpty()) return TestResult(TestId.CHARGING_LOAD, TestStatus.NO_DATA, "Tegangan tidak terbaca.", emptyList(), emptyList())
        if (rpm.isNotEmpty() && rpm.average() < 400) return TestResult(TestId.CHARGING_LOAD, TestStatus.NO_DATA,
            "Mesin tidak hidup.", emptyList(), listOf("Hidupkan mesin lalu ulangi."))
        val a = v0.average(); val b = v1.takeLast(maxOf(1, v1.size / 2)).average()
        val details = listOf("Tanpa beban: ${f2(a)} V (standar ${spec.charging.text("V", 1)})", "Dengan beban: ${f2(b)} V", "Turun: ${f2(a - b)} V")
        val advice = mutableListOf<String>()
        val noLoadOk = a in spec.charging
        val status = when {
            b < 12.6 || a < spec.charging.min - 0.4 || a > spec.charging.max + 0.3 -> TestStatus.FAIL
            !noLoadOk || b < 13.0 -> TestStatus.WARN
            else -> TestStatus.PASS
        }
        if (a > spec.charging.max) advice += "Tegangan terlalu tinggi: regulator/IC alternator kemungkinan rusak — dapat merusak aki & lampu."
        if (a < spec.charging.min) advice += "Tegangan pengisian rendah: periksa tali kipas (V-belt), sekring/kabel alternator, dan alternator."
        if (b < 13.0) advice += "Tegangan turun di bawah 13 V saat beban: alternator kurang kuat atau tali kipas selip; ukur arus dengan tang ampere (Toyota ≥ 30 A)."
        if (status == TestStatus.PASS) advice += "Pengisian normal dengan dan tanpa beban."
        return TestResult(TestId.CHARGING_LOAD, status, "Pengisian: ${f2(a)} V → ${f2(b)} V dengan beban.", details, advice)
    }

    /** Hitung "glitch": nilai anjlok ≥ 20 poin lalu kembali dalam 1 sampel (ciri sensor aus/kotor). */
    fun glitches(v: List<Double>): Int {
        var n = 0
        var i = 1
        while (i < v.size - 1) {
            val dip = v[i - 1] - v[i] >= 20 && v[i + 1] - v[i] >= 20
            val spike = v[i] - v[i - 1] >= 20 && v[i] - v[i + 1] >= 20
            if (dip || spike) { n++; i += 2 } else i++
        }
        return n
    }

    private fun throttle(s: List<Sample>): TestResult {
        val closed = values(s, 0, Signal.THROTTLE)
        val sweep = values(s, 1, Signal.THROTTLE)
        if (closed.isEmpty() || sweep.size < 5) return TestResult(TestId.THROTTLE_SWEEP, TestStatus.NO_DATA,
            "Data posisi throttle tidak tersedia dari ECU.", emptyList(), emptyList())
        val c = closed.average(); val max = sweep.max(); val g = glitches(sweep)
        val details = mutableListOf("Throttle tertutup: ${f1(c)} %", "Throttle maksimum: ${f1(max)} %", "Sinyal putus/lompat: $g kali",
            "Jumlah sampel: ${sweep.size}")
        val pedal = values(s, 1, Signal.PEDAL)
        if (pedal.size >= 5) details += "Pedal gas: ${f1(values(s, 0, Signal.PEDAL).average())} → ${f1(pedal.max())} %, putus/lompat ${glitches(pedal)} kali"
        val pedalGlitch = if (pedal.size >= 5) glitches(pedal) else 0
        val advice = mutableListOf<String>()
        val status = when {
            g > 0 || pedalGlitch > 0 -> TestStatus.FAIL
            max - c < 15 -> TestStatus.NO_DATA
            max - c < 40 || c > 30 -> TestStatus.WARN
            else -> TestStatus.PASS
        }
        when (status) {
            TestStatus.FAIL -> advice += listOf(
                "Sinyal anjlok sesaat saat pedal digerakkan: periksa konektor sensor throttle/pedal, lalu sensornya.",
                "Bersihkan throttle body bila kotor, kemudian jalankan Engine Learning.")
            TestStatus.NO_DATA -> advice += "Throttle hampir tidak bergerak. Pastikan pedal diinjak saat instruksi muncul; beberapa ECU membatasi bukaan saat mesin mati."
            TestStatus.WARN -> advice += "Bukaan tidak penuh atau posisi tertutup tinggi: cek kerak pada throttle body dan karpet yang mengganjal pedal."
            else -> advice += "Sinyal halus tanpa putus — sensor throttle/pedal normal."
        }
        return TestResult(TestId.THROTTLE_SWEEP, status, "Throttle ${f1(c)} % → ${f1(max)} %, glitch $g.", details, advice)
    }

    /** Siklus kaya↔miskin sensor O2 narrowband (ambang Toyota 0,40 / 0,55 V). */
    fun o2Cycles(v: List<Double>): Int {
        var state = 0; var transitions = 0
        for (x in v) {
            val ns = when { x > 0.55 -> 1; x < 0.40 -> -1; else -> state }
            if (state != 0 && ns != state) transitions++
            state = ns
        }
        return transitions / 2
    }

    private fun o2(s: List<Sample>): TestResult {
        val warm = values(s, 0, Signal.RPM)
        val details = mutableListOf<String>()
        val advice = mutableListOf<String>()
        if (warm.isNotEmpty()) details += "RPM rata-rata saat pemanasan: ${warm.average().toInt()}"
        val nb = values(s, 1, Signal.O2_FRONT)
        val lam = values(s, 1, Signal.AF_LAMBDA).ifEmpty { values(s, 1, Signal.WR_LAMBDA) }
        val rear = values(s, 2, Signal.O2_REAR)
        if (rear.size >= 3) details += "Sensor O2 belakang saat sentak gas: ${f2(rear.min())}–${f2(rear.max())} V"
        if (nb.size >= 5) {
            val cycles = o2Cycles(nb)
            val rate = nb.size / 10.0
            val snap = values(s, 2, Signal.O2_FRONT)
            details += "Sensor O2 depan: ${f2(nb.min())}–${f2(nb.max())} V, $cycles siklus/10 detik (Toyota: ≥ 8)"
            details += "Kecepatan baca: ${f1(rate)} sampel/detik"
            if (snap.size >= 3) details += "Saat sentak gas: ${f2(snap.min())}–${f2(snap.max())} V"
            val snapOk = snap.size >= 3 && snap.max() >= 0.8 && snap.min() <= 0.2
            val status = when {
                cycles >= 8 && snapOk -> TestStatus.PASS
                nb.max() < 0.45 || nb.min() > 0.45 -> TestStatus.FAIL
                cycles >= 8 -> TestStatus.WARN
                rate < 4 && cycles >= 2 -> TestStatus.WARN
                else -> TestStatus.FAIL
            }
            when {
                nb.max() < 0.45 -> advice += "Sensor selalu miskin (< 0,45 V): cek kebocoran udara/knalpot sebelum sensor, lalu sensor O2."
                nb.min() > 0.45 -> advice += "Sensor selalu kaya (> 0,45 V): cek tekanan bensin, injektor bocor, atau sensor O2."
                status == TestStatus.WARN && rate < 4 -> advice += "Koneksi adaptor lambat (${f1(rate)} sampel/detik) sehingga siklus bisa terlewat. Hasil indikatif; konfirmasi di bengkel."
                status == TestStatus.FAIL -> advice += "Respons sensor lambat: sensor O2 depan kemungkinan sudah lemah/kotor."
                status == TestStatus.WARN -> advice += "Siklus normal, tetapi respons sentak gas tidak penuh. Ulangi dengan sentakan lebih tegas."
                else -> advice += "Sensor O2 depan merespons normal."
            }
            return TestResult(TestId.O2_RESPONSE, status, "Sensor O2 depan: $cycles siklus per 10 detik.", details, advice)
        }
        if (lam.size >= 5) {
            val snap = values(s, 2, Signal.AF_LAMBDA).ifEmpty { values(s, 2, Signal.WR_LAMBDA) }
            val mean = lam.average()
            details += "Sensor A/F (λ) saat 2.500 rpm: ${f2(lam.min())}–${f2(lam.max())} (rata-rata ${f2(mean)})"
            if (snap.isNotEmpty()) details += "Saat sentak gas: λ ${f2(snap.min())}–${f2(snap.max())}"
            val reacts = snap.isNotEmpty() && (snap.min() <= 0.95 || snap.max() >= 1.05)
            val status = when {
                mean in 0.97..1.03 && reacts -> TestStatus.PASS
                mean < 0.90 || mean > 1.10 -> TestStatus.FAIL
                !reacts && snap.isNotEmpty() && abs(snap.max() - snap.min()) < 0.01 -> TestStatus.FAIL
                else -> TestStatus.WARN
            }
            advice += when (status) {
                TestStatus.PASS -> "Sensor A/F menjaga λ ≈ 1 dan bereaksi saat gas disentak — normal."
                TestStatus.FAIL -> if (mean < 0.90) "Campuran sangat kaya terus-menerus: cek injektor/tekanan bensin, lalu sensor A/F."
                    else if (mean > 1.10) "Campuran sangat miskin terus-menerus: cek kebocoran udara/MAF, lalu sensor A/F."
                    else "Nilai λ tidak berubah sama sekali saat gas disentak: sensor A/F kemungkinan macet."
                else -> "Respons kurang jelas. Ulangi dengan sentakan gas lebih tegas, atau cek di bengkel resmi."
            }
            return TestResult(TestId.O2_RESPONSE, status, "Sensor A/F: λ rata-rata ${f2(mean)}.", details, advice)
        }
        return TestResult(TestId.O2_RESPONSE, TestStatus.NO_DATA, "ECU tidak mengirim data sensor O2/A-F lewat OBD standar.",
            details, listOf("Gunakan menu Optimalkan Kendaraan untuk menilai fuel trim."))
    }

    private fun warmup(s: List<Sample>, spec: SpecSet): TestResult {
        val c = values(s, 0, Signal.COOLANT)
        if (c.size < 3) return TestResult(TestId.WARMUP_THERMOSTAT, TestStatus.NO_DATA, "Suhu tidak terbaca.", emptyList(), emptyList())
        val t = s.filter { it.signal == Signal.COOLANT }
        val start = c.first(); val peak = c.max()
        val minutes = (t.last().tMs - t.first().tMs) / 60000.0
        val reach80 = t.firstOrNull { it.value >= 80 }?.let { (it.tMs - t.first().tMs) / 60000.0 }
        val details = mutableListOf("Suhu awal: ${start.toInt()} °C", "Suhu tertinggi: ${peak.toInt()} °C",
            "Lama pemantauan: ${f1(minutes)} menit")
        reach80?.let { details += "Mencapai 80 °C setelah ${f1(it)} menit" }
        val advice = mutableListOf<String>()
        val status = when {
            peak >= 105 -> TestStatus.FAIL
            start >= 70 -> TestStatus.NO_DATA
            reach80 != null && peak >= spec.coolantWarm.min -> TestStatus.PASS
            minutes >= 20 && peak < 75 -> TestStatus.FAIL
            minutes < 20 && reach80 == null -> TestStatus.NO_DATA
            else -> TestStatus.WARN
        }
        advice += when (status) {
            TestStatus.FAIL -> if (peak >= 105) "Overheat: periksa level air radiator, kebocoran, kipas radiator, pompa air, dan thermostat. Jangan dikendarai."
                else "Mesin tidak mencapai suhu kerja setelah 20 menit idle: thermostat kemungkinan macet terbuka (standar buka 80–84 °C). Ini juga membuat konsumsi BBM boros."
            TestStatus.NO_DATA -> if (start >= 70) "Mesin sudah panas di awal. Ulangi saat mesin dingin (setelah parkir beberapa jam)."
                else "Pemantauan dihentikan sebelum hasil jelas. Ulangi sampai suhu stabil."
            TestStatus.WARN -> "Pemanasan lambat. Pantau lagi; bila suhu kerja tetap rendah saat berjalan, periksa thermostat."
            TestStatus.PASS -> "Pemanasan normal; thermostat bekerja (suhu kerja ${spec.coolantWarm.text("°C")})."
        }
        return TestResult(TestId.WARMUP_THERMOSTAT, status, "Suhu ${start.toInt()} → ${peak.toInt()} °C.", details, advice)
    }
}

data class RunProgress(val phase: Int, val phaseCount: Int, val instruction: String, val secondsLeft: Int, val live: String)

/** Menjalankan uji: hanya membaca data (ATRV dan PID Mode 01). */
class ComponentTester(private val obd: ObdService, private val clock: () -> Long = System::currentTimeMillis) {

    private suspend fun read(sig: Signal): Double? = try {
        if (sig == Signal.VOLT) QuickCheck.parseVoltage(obd.readVoltage())
        else Pids.byPid[sig.pid]?.let { obd.readPid(it) }
    } catch (e: IOException) { null }

    /** @param waitUser dipanggil sebelum tiap fase (UI menampilkan instruksi & tombol Mulai). */
    suspend fun run(
        def: ComponentTestDef,
        waitUser: suspend (Int, Phase) -> Unit,
        onProgress: (RunProgress) -> Unit,
    ): Pair<List<Sample>, String?> {
        val samples = mutableListOf<Sample>()
        val supported = obd.supportedPids
        val t0 = clock()
        for ((i, ph) in def.phases.withIndex()) {
            waitUser(i, ph)
            val sigs = ph.signals.filter { it == Signal.VOLT || supported.isEmpty() || it.pid in supported }
            val start = clock()
            while (clock() - start < ph.seconds * 1000L) {
                val now = mutableMapOf<Signal, Double?>()
                for (s in sigs) {
                    val v = read(s); now[s] = v
                    if (v != null) samples += Sample(i, clock() - t0, s, v)
                }
                ph.abortWhen?.invoke(now)?.let { return samples to it }
                val left = (ph.seconds - (clock() - start) / 1000).toInt().coerceAtLeast(0)
                onProgress(RunProgress(i, def.phases.size, ph.instruction, left,
                    now.entries.filter { it.value != null }.joinToString("  ") { (k, v) -> label(k, v!!) }))
                if (ph.endWhen?.invoke(now) == true) break
                if (ph.intervalMs > 0) delay(ph.intervalMs)
            }
        }
        // Setelah cranking adaptor bisa reset (tegangan drop) → sambung ulang ke ECU.
        if (def.id == TestId.CRANKING && read(Signal.RPM) == null) obd.reinitialize()
        return samples to null
    }

    private fun label(s: Signal, v: Double): String = when (s) {
        Signal.VOLT -> String.format(Locale.US, "%.2f V", v)
        Signal.RPM -> "${v.toInt()} rpm"
        Signal.COOLANT -> "${v.toInt()} °C"
        Signal.THROTTLE -> String.format(Locale.US, "TPS %.0f%%", v)
        Signal.PEDAL -> String.format(Locale.US, "Pedal %.0f%%", v)
        Signal.O2_FRONT -> String.format(Locale.US, "O2 depan %.2f V", v)
        Signal.O2_REAR -> String.format(Locale.US, "O2 belakang %.2f V", v)
        else -> String.format(Locale.US, "λ %.3f", v)
    }
}
