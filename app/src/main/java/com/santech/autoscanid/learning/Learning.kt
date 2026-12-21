package com.santech.autoscanid.learning

import com.santech.autoscanid.elm.ElmTimeoutException
import com.santech.autoscanid.obd.ObdException
import com.santech.autoscanid.obd.ObdService
import com.santech.autoscanid.obd.Pids
import com.santech.autoscanid.optimize.SpecSet
import com.santech.autoscanid.optimize.Specs
import com.santech.autoscanid.vehicle.Make
import com.santech.autoscanid.vehicle.VehicleSelection
import kotlinx.coroutines.delay
import java.util.Locale

/** Jenis langkah: apa yang dipantau aplikasi. */
enum class LearnKind {
    /** Pengguna melakukan sesuatu lalu menekan "Sudah". */
    CONFIRM,
    /** Kunci kontak ON (mesin mati) lalu tunggu beberapa detik. */
    IGNITION_ON_WAIT,
    /** Mesin idle sampai suhu air radiator mencapai batas. */
    WARMUP,
    /** Tahan putaran di rentang tertentu sampai suhu/kipas menyala. */
    HOLD_RPM,
    /** Idle tanpa menyentuh pedal gas selama durasi tertentu. */
    IDLE,
    /** Kunci kontak OFF, tunggu, lalu hidupkan lagi (aplikasi menyambung ulang ke ECU). */
    IGNITION_CYCLE,
    /** Periksa hasil: idle sesuai spesifikasi dan stabil. */
    VERIFY,
}

data class LearnStep(
    val kind: LearnKind,
    val title: String,
    val instruction: String,
    val seconds: Int = 0,
    val minCoolant: Double = 0.0,
    val rpmMin: Double = 0.0,
    val rpmMax: Double = 0.0,
    /** Bila tidak null, pengguna boleh menyelesaikan langkah dengan konfirmasi ini (mis. kipas menyala). */
    val userFinishLabel: String? = null,
)

data class LearnProcedure(
    val id: String,
    val name: String,
    val source: String,
    val whenNeeded: List<String>,
    /** Bagian prosedur resmi yang butuh alat pabrikan dan TIDAK dilakukan aplikasi. */
    val dealerOnly: List<String>,
    val steps: List<LearnStep>,
)

data class StepProgress(val fraction: Float, val message: String, val done: Boolean, val warning: String? = null)

data class LearnVerdict(val success: Boolean, val measured: String, val messages: List<String>)

object LearningProcedures {

    private val LOADS_OFF = LearnStep(
        LearnKind.CONFIRM, "Matikan semua beban listrik",
        "Matikan AC, lampu, blower, defogger, dan audio. Transmisi di P (matik) atau netral (manual), rem tangan ditarik, " +
            "kendaraan diam. Mesin hanya boleh dihidupkan di tempat terbuka/berventilasi.",
    )

    val TOYOTA = LearnProcedure(
        id = "toyota",
        name = "Toyota – Idle learning (ETCS) setelah membersihkan throttle body / melepas aki",
        source = "Toyota Tech Tip T-TT-0362-15 (idle mesin panas minimal 3 menit setelah throttle body dibersihkan); " +
            "Toyota Repair Manual – Data List (target idle).",
        whenNeeded = listOf(
            "Setelah throttle body dibersihkan atau diganti.",
            "Setelah aki dilepas/diganti dan idle menjadi rendah atau tidak stabil.",
        ),
        dealerOnly = listOf(
            "Beberapa mesin Toyota mensyaratkan \"Learning Value Reset\" dengan Techstream sebelum idle learning. " +
                "Fungsi tulis ini tidak dilakukan aplikasi; bila idle tetap tidak normal, lakukan di bengkel resmi.",
        ),
        steps = listOf(
            LearnStep(LearnKind.CONFIRM, "Persiapan",
                "Throttle body sudah bersih/terpasang benar, selang udara terpasang rapat, dan tidak ada kode kerusakan aktif " +
                    "(periksa di menu Baca / Hapus Kode)."),
            LOADS_OFF,
            LearnStep(LearnKind.WARMUP, "Panaskan mesin",
                "Hidupkan mesin dan biarkan idle tanpa menginjak pedal gas sampai suhu air radiator ≥ 80 °C.", minCoolant = 80.0),
            LearnStep(LearnKind.IDLE, "Idle learning",
                "Biarkan mesin idle tanpa menyentuh pedal gas. Toyota mensyaratkan minimal 3 menit; aplikasi menghitung 5 menit.",
                seconds = 300, minCoolant = 75.0),
            LearnStep(LearnKind.VERIFY, "Verifikasi hasil", "Aplikasi memeriksa putaran idle dan kestabilannya."),
        ),
    )

    val HONDA = LearnProcedure(
        id = "honda",
        name = "Honda – ECM/PCM Idle Learn Procedure",
        source = "Honda Service Manual – ECM/PCM Idle Learn Procedure (lakukan setelah ganti/reset/update ECM/PCM atau ganti/bersihkan throttle body).",
        whenNeeded = listOf(
            "Setelah ECM/PCM diganti, di-reset, atau di-update.",
            "Setelah throttle body diganti atau dibersihkan.",
            "Catatan Honda: menghapus kode (DTC) TIDAK memerlukan idle learn.",
        ),
        dealerOnly = listOf(
            "Langkah \"Reset ECM/PCM dengan HDS\" memerlukan alat Honda dan tidak dilakukan aplikasi. " +
                "Bila ECM sudah di-reset di bengkel/oleh pelepasan aki, lanjutkan langkah berikut.",
        ),
        steps = listOf(
            LOADS_OFF,
            LearnStep(LearnKind.IGNITION_ON_WAIT, "Kunci kontak ON (II), tunggu 2 detik",
                "Putar kunci ke ON (II) tanpa menghidupkan mesin, lalu tekan Mulai. Aplikasi menghitung 2 detik.", seconds = 2),
            LearnStep(LearnKind.HOLD_RPM, "Tahan 3.000 rpm sampai kipas menyala",
                "Hidupkan mesin. Tahan 3.000 rpm tanpa beban (P/N) sampai kipas radiator menyala atau suhu air radiator 90 °C.",
                minCoolant = 90.0, rpmMin = 2600.0, rpmMax = 3400.0, userFinishLabel = "Kipas radiator sudah menyala"),
            LearnStep(LearnKind.IDLE, "Idle ± 5 menit",
                "Lepaskan pedal gas. Biarkan mesin idle sekitar 5 menit dengan pedal gas tidak diinjak sama sekali.", seconds = 300),
            LearnStep(LearnKind.VERIFY, "Verifikasi hasil", "Aplikasi memeriksa putaran idle dan kestabilannya."),
        ),
    )

    val MITSUBISHI = LearnProcedure(
        id = "mitsubishi",
        name = "Mitsubishi – Learning Procedure for Idling (MFI/MPI engine)",
        source = "Mitsubishi Service Manual – Engine Idling Learning Procedure: panaskan ≥ 80 °C, kunci LOCK (OFF) ≥ 10 detik, " +
            "hidupkan lagi, idle 10 menit dengan transmisi N/P dan aksesori tidak dioperasikan.",
        whenNeeded = listOf(
            "Setelah engine-ECU diganti atau nilai learning di-reset (mis. aki dilepas).",
            "Saat idle tidak stabil setelah servis throttle body.",
        ),
        dealerOnly = listOf(
            "Setelah membersihkan/mengganti throttle body, manual mensyaratkan \"Initialization Procedure for Learning Value\" " +
                "dengan MUT-III lebih dulu. Fungsi tulis ini tidak dilakukan aplikasi.",
        ),
        steps = listOf(
            LearnStep(LearnKind.CONFIRM, "Persiapan",
                "Transmisi di N (P untuk matik/CVT), rem tangan ditarik. Lampu, kipas, dan semua aksesori tidak dioperasikan selama prosedur."),
            LearnStep(LearnKind.WARMUP, "Panaskan mesin ≥ 80 °C",
                "Hidupkan mesin dan panaskan sampai suhu air radiator ≥ 80 °C.", minCoolant = 80.0),
            LearnStep(LearnKind.IGNITION_CYCLE, "Kunci LOCK (OFF) ≥ 10 detik, lalu hidupkan lagi",
                "Putar kunci ke LOCK (OFF) lalu tekan Mulai. Aplikasi menghitung 10 detik, lalu hidupkan mesin lagi.", seconds = 10),
            LearnStep(LearnKind.IDLE, "Idle 10 menit",
                "Biarkan idle 10 menit tanpa menginjak pedal gas; suhu air radiator tetap ≥ 80 °C.", seconds = 600, minCoolant = 80.0),
            LearnStep(LearnKind.VERIFY, "Verifikasi hasil", "Aplikasi memeriksa apakah mesin idle normal."),
        ),
    )

    val GENERIC = LearnProcedure(
        id = "generic",
        name = "Idle relearn umum",
        source = "Pedoman umum (bukan prosedur pabrikan). Utamakan prosedur di manual servis merk Anda.",
        whenNeeded = listOf("Setelah aki dilepas, throttle body dibersihkan, atau perbaikan kebocoran udara."),
        dealerOnly = listOf("Beberapa merk memerlukan reset nilai learning dengan alat resmi pabrikan."),
        steps = listOf(
            LOADS_OFF,
            LearnStep(LearnKind.WARMUP, "Panaskan mesin", "Hidupkan mesin dan panaskan sampai suhu air radiator ≥ 80 °C.", minCoolant = 80.0),
            LearnStep(LearnKind.IDLE, "Idle 10 menit", "Biarkan idle 10 menit tanpa menginjak pedal gas.", seconds = 600),
            LearnStep(LearnKind.VERIFY, "Verifikasi hasil", "Aplikasi memeriksa putaran idle dan kestabilannya."),
        ),
    )

    fun forMake(make: Make): LearnProcedure = when (make) {
        Make.TOYOTA, Make.LEXUS -> TOYOTA
        Make.HONDA -> HONDA
        Make.MITSUBISHI -> MITSUBISHI
        else -> GENERIC
    }
}

/** Logika murni: dari data terbaru → kemajuan langkah. Diuji unit. */
object LearnLogic {

    private fun f(v: Double) = String.format(Locale.US, "%.0f", v)

    fun warmup(step: LearnStep, rpm: Double?, coolant: Double?): StepProgress {
        if (rpm == null || rpm < 400) return StepProgress(0f, "Hidupkan mesin.", false)
        if (coolant == null) return StepProgress(0f, "Suhu air radiator tidak terbaca.", false)
        val frac = (coolant / step.minCoolant).coerceIn(0.0, 1.0).toFloat()
        val warn = if (rpm > 1300) "Jangan injak pedal gas saat pemanasan." else null
        return if (coolant >= step.minCoolant) StepProgress(1f, "Suhu ${f(coolant)} °C — tercapai.", true)
        else StepProgress(frac, "Suhu ${f(coolant)} °C, target ≥ ${f(step.minCoolant)} °C.", false, warn)
    }

    /** @param secondsInRange lama putaran berada di rentang target. */
    fun holdRpm(step: LearnStep, rpm: Double?, coolant: Double?, secondsInRange: Int, userFinished: Boolean): StepProgress {
        val inRange = rpm != null && rpm >= step.rpmMin && rpm <= step.rpmMax
        val msg = "RPM ${rpm?.let { f(it) } ?: "-"} (target ${f(step.rpmMin)}–${f(step.rpmMax)}), suhu ${coolant?.let { f(it) } ?: "-"} °C"
        if ((coolant != null && coolant >= step.minCoolant && secondsInRange >= 10) || (userFinished && secondsInRange >= 10)) {
            return StepProgress(1f, "$msg — selesai.", true)
        }
        val warn = when {
            rpm == null || rpm < 400 -> "Mesin belum hidup."
            !inRange -> "Atur pedal gas agar putaran sekitar 3.000 rpm."
            else -> null
        }
        val frac = coolant?.let { (it / step.minCoolant).coerceIn(0.0, 0.99).toFloat() } ?: 0f
        return StepProgress(frac, msg, false, warn)
    }

    /** @param validSeconds lama idle yang memenuhi syarat (pedal tidak diinjak, mesin hidup, diam). */
    fun idle(step: LearnStep, rpm: Double?, coolant: Double?, speed: Double?, validSeconds: Int): StepProgress {
        val left = (step.seconds - validSeconds).coerceAtLeast(0)
        val timeText = String.format(Locale.US, "%d:%02d", left / 60, left % 60)
        val warn = when {
            rpm == null || rpm < 400 -> "Mesin mati/tidak terbaca — hitungan berhenti. Hidupkan mesin."
            rpm > 1300 -> "Putaran terlalu tinggi — lepaskan pedal gas. Hitungan berhenti."
            (speed ?: 0.0) > 2 -> "Kendaraan bergerak — prosedur harus dalam keadaan diam."
            step.minCoolant > 0 && coolant != null && coolant < step.minCoolant -> "Suhu turun di bawah ${f(step.minCoolant)} °C."
            else -> null
        }
        return if (validSeconds >= step.seconds) StepProgress(1f, "Idle learning selesai.", true)
        else StepProgress(validSeconds.toFloat() / step.seconds, "Sisa waktu $timeText · RPM ${rpm?.let { f(it) } ?: "-"}", false, warn)
    }

    fun idleSampleValid(step: LearnStep, rpm: Double?, coolant: Double?, speed: Double?): Boolean =
        rpm != null && rpm in 400.0..1300.0 && (speed ?: 0.0) <= 2 &&
            (step.minCoolant <= 0 || coolant == null || coolant >= step.minCoolant)

    fun verify(rpms: List<Double>, trimTotal: Double?, spec: SpecSet): LearnVerdict {
        if (rpms.isEmpty() || rpms.average() < 400) return LearnVerdict(false, "-", listOf("Mesin tidak hidup saat verifikasi."))
        val avg = rpms.average(); val spread = rpms.max() - rpms.min()
        val msgs = mutableListOf<String>()
        val inSpec = avg in spec.idleRpm
        val stable = spread <= 150
        msgs += if (inSpec) "Idle ${f(avg)} rpm sesuai spesifikasi ${spec.idleRpm.text("rpm")} (${spec.name})."
        else "Idle ${f(avg)} rpm di luar spesifikasi ${spec.idleRpm.text("rpm")}. Pastikan semua beban listrik mati, periksa " +
            "kebocoran udara/throttle body, lalu ulangi prosedur."
        msgs += if (stable) "Putaran stabil (naik-turun ${f(spread)} rpm)." else "Putaran naik-turun ${f(spread)} rpm (belum stabil)."
        val trimOk = trimTotal == null || kotlin.math.abs(trimTotal) <= spec.trimLimit
        if (!trimOk) msgs += "Fuel trim total ${String.format(Locale.US, "%.1f", trimTotal)} % di luar batas — periksa kebocoran udara/MAF (menu Optimalkan Kendaraan)."
        return LearnVerdict(inSpec && stable && trimOk, "${f(avg)} rpm (±${f(spread / 2)})", msgs)
    }
}

/**
 * Menjalankan prosedur learning sambil memantau data ECU. Aplikasi hanya MEMBACA data;
 * semua aksi (kunci kontak, pedal gas) dilakukan pengguna sesuai instruksi.
 */
class LearningSession(
    private val obd: ObdService,
    val vehicle: VehicleSelection,
    private val tickMs: Long = 1_000,
) {
    val procedure: LearnProcedure = LearningProcedures.forMake(vehicle.make)
    val spec: SpecSet = Specs.forVehicle(vehicle)

    private suspend fun pid(p: Int): Double? = try {
        obd.readPid(Pids.byPid.getValue(p))
    } catch (e: java.io.IOException) { null }

    /**
     * Jalankan satu langkah (kecuali CONFIRM). Kembali bila langkah selesai.
     * @param userFinished dibaca tiap detik (mis. pengguna menekan "Kipas sudah menyala").
     */
    suspend fun runStep(step: LearnStep, userFinished: () -> Boolean = { false }, onProgress: (StepProgress) -> Unit): LearnVerdict? {
        when (step.kind) {
            LearnKind.CONFIRM -> return null
            LearnKind.IGNITION_ON_WAIT -> countdown(step.seconds, "Kunci kontak ON", onProgress)
            LearnKind.WARMUP -> while (true) {
                val p = LearnLogic.warmup(step, pid(0x0C), pid(0x05))
                onProgress(p); if (p.done) break
                delay(tickMs)
            }
            LearnKind.HOLD_RPM -> {
                var inRange = 0
                while (true) {
                    val rpm = pid(0x0C); val cool = pid(0x05)
                    if (rpm != null && rpm >= step.rpmMin && rpm <= step.rpmMax) inRange++
                    val p = LearnLogic.holdRpm(step, rpm, cool, inRange, userFinished())
                    onProgress(p); if (p.done) break
                    delay(tickMs)
                }
            }
            LearnKind.IDLE -> {
                var valid = 0
                while (true) {
                    val rpm = pid(0x0C); val cool = if (step.minCoolant > 0) pid(0x05) else null; val spd = pid(0x0D)
                    if (LearnLogic.idleSampleValid(step, rpm, cool, spd)) valid++
                    val p = LearnLogic.idle(step, rpm, cool, spd, valid)
                    onProgress(p); if (p.done) break
                    delay(tickMs)
                }
            }
            LearnKind.IGNITION_CYCLE -> {
                countdown(step.seconds, "Kunci LOCK (OFF)", onProgress)
                onProgress(StepProgress(0.9f, "Hidupkan mesin sekarang. Menunggu ECU...", false))
                var tries = 0
                while (true) {
                    val rpm = pid(0x0C) ?: run { if (obd.reinitialize()) pid(0x0C) else null }
                    if (rpm != null && rpm > 400) break
                    tries++
                    onProgress(StepProgress(0.9f, "Menunggu mesin hidup kembali...", false,
                        if (tries > 60) "Belum terdeteksi. Pastikan mesin sudah hidup dan adaptor tersambung." else null))
                    delay(tickMs)
                }
                onProgress(StepProgress(1f, "Mesin hidup kembali, ECU tersambung.", true))
            }
            LearnKind.VERIFY -> {
                val rpms = mutableListOf<Double>()
                var st: Double? = null; var lt: Double? = null
                repeat(10) { i ->
                    pid(0x0C)?.let { rpms += it }
                    if (i == 0) { st = pid(0x06); lt = pid(0x07) }
                    onProgress(StepProgress((i + 1) / 10f, "Mengukur idle ${i + 1}/10...", false))
                    delay(tickMs / 2)
                }
                val trim = if (st != null || lt != null) (st ?: 0.0) + (lt ?: 0.0) else null
                val v = LearnLogic.verify(rpms, trim, spec)
                onProgress(StepProgress(1f, v.messages.first(), true))
                return v
            }
        }
        return null
    }

    private suspend fun countdown(seconds: Int, label: String, onProgress: (StepProgress) -> Unit) {
        for (s in seconds downTo 1) {
            onProgress(StepProgress((seconds - s).toFloat() / seconds, "$label — $s detik", false))
            delay(tickMs)
        }
        onProgress(StepProgress(1f, "$label — selesai", true))
    }
}
