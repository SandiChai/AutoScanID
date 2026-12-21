package com.santech.autoscanid.optimize

import com.santech.autoscanid.obd.Dtc
import com.santech.autoscanid.obd.MonitorStatus
import com.santech.autoscanid.obd.RepairGuide
import com.santech.autoscanid.vehicle.Make
import java.util.Locale
import kotlin.math.abs

/** Status satu item optimasi. Warna di UI: abu-abu → (biru/oranye/merah) → hijau. */
enum class OptState(val label: String, val green: Boolean = false, val counted: Boolean = true) {
    QUEUED("Menunggu pindai"),
    SCANNING("Memindai..."),
    OK("Sesuai standar", green = true),
    OPTIMIZED("Sudah dioptimalkan", green = true),
    ACTION("Perlu optimasi"),
    CRITICAL("Perlu perbaikan segera"),
    WAITING("Butuh kondisi pengujian"),
    VERIFY_DRIVE("Menunggu uji jalan"),
    NOT_AVAILABLE("Tidak tersedia di mobil ini", counted = false),
}

/** Data yang perlu dibaca dari ECU. */
enum class Need(val pid: Int? = null, val sampled: Boolean = false) {
    RPM(0x0C, true), SPEED(0x0D), COOLANT(0x05), IAT(0x0F), AMBIENT(0x46), LOAD(0x04, true),
    STFT(0x06, true), LTFT(0x07, true), MAF(0x10, true), TIMING(0x0E, true), LAMBDA(0x34, true),
    O2S2(0x15, true), RUNTIME(0x1F), DIST_CLEAR(0x31),
    FUEL_SYS, VOLTAGE, MONITOR, DTC,
}

/** Kumpulan data hasil baca. Nilai "sampled" dibaca beberapa kali untuk rata-rata & min/maks. */
class Snapshot {
    val series = HashMap<Need, MutableList<Double>>()
    val unsupported = HashSet<Need>()
    var fuelSys: Int? = null
    var voltage: Double? = null
    var monitor: MonitorStatus? = null
    var stored: List<String>? = null
    var pending: List<String>? = null

    fun add(n: Need, v: Double) { series.getOrPut(n) { mutableListOf() }.add(v) }
    fun clear(n: Need) {
        series.remove(n); unsupported.remove(n)
        when (n) {
            Need.FUEL_SYS -> fuelSys = null
            Need.VOLTAGE -> voltage = null
            Need.MONITOR -> monitor = null
            Need.DTC -> { stored = null; pending = null }
            else -> Unit
        }
    }
    fun has(n: Need) = !series[n].isNullOrEmpty()
    fun avg(n: Need): Double? = series[n]?.takeIf { it.isNotEmpty() }?.average()
    fun min(n: Need): Double? = series[n]?.minOrNull()
    fun max(n: Need): Double? = series[n]?.maxOrNull()

    val running: Boolean get() = (avg(Need.RPM) ?: 0.0) > 400.0
}

data class OptItem(
    val id: String,
    val title: String,
    val state: OptState = OptState.QUEUED,
    val measured: String = "",
    val spec: String = "",
    val source: String = "",
    val finding: String = "",
    val steps: List<String> = emptyList(),
    /** Catatan analisa AI (korelasi antar data). */
    val aiNote: String = "",
    val confidence: String = "",
    val dtc: String? = null,
    /** True bila item pernah bermasalah (untuk menandai "Sudah dioptimalkan"). */
    val hadProblem: Boolean = false,
) {
    val needsAction: Boolean get() = state == OptState.ACTION || state == OptState.CRITICAL ||
        state == OptState.WAITING || state == OptState.VERIFY_DRIVE
}

/**
 * Evaluasi tiap item terhadap spesifikasi pabrikan. Murni Kotlin (tanpa Android), diuji unit.
 * Tidak ada item yang mengubah setelan ECU: "optimasi" = perbaikan oleh pengguna/mekanik
 * mengikuti langkah, lalu diverifikasi dengan pembacaan ulang.
 */
object Optimizer {

    const val CONN = "conn"; const val MIL = "mil"; const val DTC = "dtc"; const val READY = "readiness"
    const val COOLANT = "coolant"; const val LOOP = "loop"; const val TRIM = "trim"; const val IDLE = "idle"
    const val LOAD = "load"; const val MAF = "maf"; const val TIMING = "timing"; const val IAT = "iat"
    const val O2 = "o2"; const val CHARGE = "charge"

    /** Urutan pemindaian (judul tampil di daftar). */
    val plan: List<Pair<String, String>> = listOf(
        CONN to "Komunikasi ECU & spesifikasi acuan",
        MIL to "Lampu Check Engine (MIL)",
        DTC to "Kode kerusakan (DTC stored & pending)",
        READY to "Monitor kesiapan (readiness)",
        COOLANT to "Suhu mesin & termostat",
        LOOP to "Status Fuel System (closed loop)",
        TRIM to "Fuel trim (campuran udara-bensin)",
        IDLE to "Putaran idle",
        LOAD to "Beban mesin saat idle",
        MAF to "Aliran udara MAF saat idle",
        TIMING to "Timing pengapian saat idle",
        IAT to "Sensor suhu udara masuk (IAT)",
        O2 to "Sensor O2 / A-F",
        CHARGE to "Aki & sistem pengisian",
    )

    fun titleOf(id: String): String = plan.firstOrNull { it.first == id }?.second ?: id

    fun needs(id: String): Set<Need> = when (id) {
        CONN -> emptySet()
        MIL, READY -> setOf(Need.MONITOR)
        DTC -> setOf(Need.DTC)
        COOLANT -> setOf(Need.COOLANT, Need.RPM, Need.RUNTIME)
        LOOP -> setOf(Need.FUEL_SYS, Need.COOLANT, Need.RPM)
        TRIM -> setOf(Need.STFT, Need.LTFT, Need.COOLANT, Need.RPM, Need.SPEED)
        IDLE -> setOf(Need.RPM, Need.SPEED, Need.COOLANT)
        LOAD -> setOf(Need.LOAD, Need.RPM, Need.SPEED, Need.COOLANT)
        MAF -> setOf(Need.MAF, Need.RPM, Need.SPEED, Need.COOLANT)
        TIMING -> setOf(Need.TIMING, Need.RPM, Need.SPEED, Need.COOLANT)
        IAT -> setOf(Need.IAT, Need.AMBIENT, Need.RPM)
        O2 -> setOf(Need.LAMBDA, Need.O2S2, Need.COOLANT, Need.RPM, Need.SPEED)
        CHARGE -> setOf(Need.VOLTAGE, Need.RPM)
        else -> if (id.startsWith("dtc:")) setOf(Need.DTC, Need.MONITOR, Need.DIST_CLEAR) else emptySet()
    }

    private fun f(v: Double, d: Int = 1) = String.format(Locale.US, "%.${d}f", v).replace('.', ',')

    private fun base(id: String) = OptItem(id = id, title = titleOf(id))

    private fun warmIdle(s: Snapshot, spec: SpecSet): String? {
        val rpm = s.avg(Need.RPM) ?: return "Data RPM tidak terbaca."
        val coolant = s.avg(Need.COOLANT)
        val speed = s.avg(Need.SPEED) ?: 0.0
        return when {
            rpm < 400 -> "Mesin belum hidup. Hidupkan mesin. ${spec.warmup}"
            speed > 2 -> "Kendaraan bergerak. Pemeriksaan ini dilakukan saat diam (P/N, rem tangan)."
            rpm > 1300 -> "Putaran terlalu tinggi untuk pemeriksaan idle. Lepaskan pedal gas."
            coolant != null && coolant < spec.coolantWarm.min - 5 -> "Mesin belum panas (${f(coolant, 0)} °C). ${spec.warmup}"
            else -> null
        }
    }

    private fun waiting(id: String, reason: String, measured: String = "") =
        base(id).copy(state = OptState.WAITING, finding = reason, measured = measured,
            steps = listOf(reason, "Setelah kondisi terpenuhi, tekan Verifikasi."))

    private fun notAvailable(id: String, why: String = "ECU tidak menyediakan data ini lewat OBD standar.") =
        base(id).copy(state = OptState.NOT_AVAILABLE, finding = why)

    fun evaluate(id: String, s: Snapshot, spec: SpecSet, make: Make): OptItem = when (id) {
        CONN -> base(id).copy(
            state = OptState.OK, measured = "Terhubung", spec = "Acuan: ${spec.name}",
            finding = "Komunikasi dengan ECU mesin berjalan normal.",
        )
        MIL -> evalMil(s)
        DTC -> evalDtcSummary(s)
        READY -> evalReadiness(s)
        COOLANT -> evalCoolant(s, spec)
        LOOP -> evalLoop(s, spec)
        TRIM -> evalTrim(s, spec)
        IDLE -> evalIdle(s, spec)
        LOAD -> evalRange(id, s, spec, Need.LOAD, spec.idleLoad, "%", 1, spec.dataListSource)
        MAF -> evalRange(id, s, spec, Need.MAF, spec.idleMaf, "g/s", 2, spec.dataListSource)
        TIMING -> evalRange(id, s, spec, Need.TIMING, spec.idleTiming, "° BTDC", 1, spec.dataListSource)
        IAT -> evalIat(s)
        O2 -> evalO2(s, spec)
        CHARGE -> evalCharge(s, spec)
        else -> base(id)
    }

    // ------------------------------------------------------------------ item

    private fun evalMil(s: Snapshot): OptItem {
        val m = s.monitor ?: return notAvailable(MIL)
        return if (m.milOn) base(MIL).copy(
            state = OptState.ACTION, measured = "MENYALA (${m.dtcCount} kode)", spec = "Mati",
            source = "SAE J1979 Mode 01 PID 01",
            finding = "ECU menyalakan lampu Check Engine karena ada kode kerusakan aktif.",
            steps = listOf(
                "Perbaiki item kode kerusakan (DTC) di daftar ini sesuai urutan prioritas.",
                "Setelah perbaikan, hapus kode lalu uji jalan; lampu akan tetap mati bila masalah sudah teratasi.",
            ),
        ) else base(MIL).copy(state = OptState.OK, measured = "Mati", spec = "Mati", source = "SAE J1979 Mode 01 PID 01")
    }

    private fun evalDtcSummary(s: Snapshot): OptItem {
        val codes = ((s.stored ?: emptyList()) + (s.pending ?: emptyList())).distinct()
        return if (s.stored == null) notAvailable(DTC)
        else if (codes.isEmpty()) base(DTC).copy(
            state = OptState.OK, measured = "Tidak ada kode", spec = "Tidak ada kode", source = "SAE J1979 Mode 03 & 07",
        ) else base(DTC).copy(state = OptState.ACTION, measured = "${codes.size} kode", spec = "Tidak ada kode")
    }

    private val CRITICAL_PREFIXES = listOf("P030", "P0217", "P0218", "P0335", "P0340", "P0524")

    /** Item per kode kerusakan (stored & pending). */
    fun dtcItems(s: Snapshot, make: Make): List<OptItem> {
        val stored = s.stored ?: emptyList()
        val pending = (s.pending ?: emptyList()).filter { it !in stored }
        return (stored.map { it to true } + pending.map { it to false }).map { (code, isStored) ->
            val guide = RepairGuide.forCode(code, make)
            val critical = isStored && CRITICAL_PREFIXES.any { code.startsWith(it) }
            OptItem(
                id = "dtc:$code",
                title = "$code — ${guide?.title ?: Dtc.describe(code, make)}",
                state = if (critical) OptState.CRITICAL else OptState.ACTION,
                measured = if (isStored) "Kode stored (aktif)" else "Kode pending",
                spec = "Tidak ada kode",
                source = "SAE J1979 Mode ${if (isStored) "03" else "07"}",
                finding = Dtc.describe(code, make) + (guide?.urgency?.let { "\n$it" } ?: ""),
                steps = (guide?.causes?.map { "Kemungkinan penyebab: $it" } ?: emptyList()) +
                    (guide?.checks ?: listOf("Periksa komponen/kabel sesuai deskripsi kode dan manual servis.")) +
                    "Setelah perbaikan: tekan \"Hapus kode setelah perbaikan\", lalu uji jalan dan Verifikasi.",
                dtc = code,
                hadProblem = true,
            )
        }
    }

    /** Monitor kesiapan yang membuktikan perbaikan suatu kode (null = monitor kontinu). */
    fun monitorFor(code: String): String? {
        val n = code.drop(1).toIntOrNull() ?: return null
        if (!code.startsWith("P0") && !code.startsWith("P2")) return null
        return when {
            code.startsWith("P04") && n in 420..439 -> "Katalis"
            code.startsWith("P04") && n in 440..457 -> "Sistem EVAP"
            code.startsWith("P04") && n in 400..409 -> "Sistem EGR/VVT"
            code.startsWith("P00") && n in 30..64 -> "Pemanas sensor O2"
            code.startsWith("P01") && n in 130..167 -> "Sensor O2"
            code in setOf("P2195", "P2196", "P2238", "P2239") -> "Sensor O2"
            else -> null
        }
    }

    /**
     * Verifikasi kode setelah dihapus & uji jalan.
     * @param distanceAtClear jarak (PID 31) saat kode dihapus; null bila tidak didukung.
     */
    fun verifyDtc(item: OptItem, s: Snapshot, make: Make, cleared: Boolean, distanceAtClear: Double?): OptItem {
        val code = item.dtc ?: return item
        val present = code in (s.stored ?: emptyList()) || code in (s.pending ?: emptyList())
        if (present) {
            val again = dtcItems(Snapshot().also { it.stored = s.stored; it.pending = s.pending }, make)
                .firstOrNull { it.dtc == code } ?: item
            return if (cleared) again.copy(finding = "Kode muncul lagi setelah dihapus — perbaikan belum tuntas.\n" + again.finding)
            else again
        }
        if (!cleared) {
            // Kode sudah tidak ada tanpa dihapus lewat aplikasi (mis. dihapus alat lain) — tetap butuh uji jalan
            return item.copy(state = OptState.VERIFY_DRIVE, finding = "Kode tidak terbaca lagi. Lakukan uji jalan lalu Verifikasi.")
        }
        val monitorName = monitorFor(code)
        val monitor = monitorName?.let { name -> s.monitor?.monitors?.firstOrNull { it.name == name && it.available } }
        val dist = s.avg(Need.DIST_CLEAR)
        val drove = when {
            dist != null && distanceAtClear != null -> dist - distanceAtClear >= 5.0
            dist != null -> dist >= 5.0
            else -> null
        }
        val waitingFor = mutableListOf<String>()
        if (monitor != null && !monitor.complete) waitingFor += "tes \"${monitor.name}\" oleh ECU belum selesai"
        if (drove == false) waitingFor += "jarak tempuh sejak kode dihapus belum 5 km"
        return if (waitingFor.isEmpty()) item.copy(
            state = OptState.OPTIMIZED,
            measured = "Kode tidak muncul lagi",
            finding = "Perbaikan terverifikasi: kode tidak muncul setelah uji jalan" +
                (if (monitor != null) " dan tes ${monitor.name} selesai." else "."),
        ) else item.copy(
            state = OptState.VERIFY_DRIVE,
            measured = "Belum muncul lagi",
            finding = "Menunggu: ${waitingFor.joinToString("; ")}.",
            steps = listOf(
                "Kendarai normal 15–30 menit: campuran jalan kota dan jalan stabil 60–90 km/jam, termasuk berhenti idle beberapa kali.",
                "Lalu tekan Verifikasi. Item akan hijau bila kode tidak muncul lagi.",
            ),
        )
    }

    private fun evalReadiness(s: Snapshot): OptItem {
        val m = s.monitor ?: return notAvailable(READY)
        val avail = m.monitors.filter { it.available }
        if (avail.isEmpty()) return notAvailable(READY)
        val incomplete = avail.filter { !it.complete }.map { it.name }
        return if (incomplete.isEmpty()) base(READY).copy(
            state = OptState.OK, measured = "Semua selesai (${avail.size})", spec = "Semua tes selesai",
            source = "SAE J1979 Mode 01 PID 01",
        ) else base(READY).copy(
            state = OptState.WAITING,
            measured = "Belum selesai: ${incomplete.joinToString()}",
            spec = "Semua tes selesai",
            source = "SAE J1979 Mode 01 PID 01",
            finding = "Normal setelah aki dilepas atau kode dihapus. ECU butuh beberapa perjalanan untuk menyelesaikan tes.",
            steps = listOf(
                "Mulai dari mesin dingin (didiamkan > 6 jam), hidupkan dan idle 2–3 menit.",
                "Kendarai di dalam kota 10 menit, lalu jalan stabil 60–90 km/jam selama ±10 menit.",
                "Lepas gas perlahan (deselerasi) beberapa kali, lalu berhenti dan idle 1–2 menit.",
                "Ulangi pada hari berbeda bila perlu, lalu tekan Verifikasi.",
            ),
        )
    }

    private fun evalCoolant(s: Snapshot, spec: SpecSet): OptItem {
        val t = s.avg(Need.COOLANT) ?: return notAvailable(COOLANT)
        val runtime = s.avg(Need.RUNTIME)
        val b = base(COOLANT).copy(measured = "${f(t, 0)} °C", spec = spec.coolantWarm.text("°C"),
            source = "Manual servis pabrikan (suhu kerja setelah panas)")
        return when {
            t <= -39 -> b.copy(state = OptState.CRITICAL, finding = "Nilai -40 °C: rangkaian sensor suhu terputus.",
                steps = listOf("Periksa konektor dan kabel sensor suhu air radiator (ECT).", "Ganti sensor bila rangkaian baik."))
            t > 105 -> b.copy(state = OptState.CRITICAL, finding = "Mesin terlalu panas.",
                steps = listOf("Matikan mesin dan tunggu dingin sebelum membuka tutup radiator.",
                    "Periksa level air radiator/reservoir, kipas radiator, tutup radiator, pompa air, dan termostat."))
            t > spec.coolantWarm.max -> b.copy(state = OptState.ACTION, finding = "Suhu di atas rentang normal.",
                steps = listOf("Pastikan kipas radiator menyala saat suhu naik.", "Periksa level dan kualitas air radiator."))
            t >= spec.coolantWarm.min -> b.copy(state = OptState.OK)
            !s.running -> waiting(COOLANT, "Mesin mati. Hidupkan mesin. ${spec.warmup}", "${f(t, 0)} °C")
            runtime != null && runtime >= 900 -> b.copy(state = OptState.ACTION,
                finding = "Mesin sudah hidup ${f(runtime / 60, 0)} menit tetapi belum mencapai suhu kerja.",
                steps = listOf("Kemungkinan termostat macet terbuka (sering disertai kode P0128/P0125).",
                    "Periksa level air radiator dan sensor suhu (ECT).", "Ganti termostat sesuai spesifikasi pabrikan bila perlu."))
            else -> waiting(COOLANT, "Mesin belum panas. ${spec.warmup}", "${f(t, 0)} °C")
        }
    }

    private fun evalLoop(s: Snapshot, spec: SpecSet): OptItem {
        if (Need.FUEL_SYS in s.unsupported) return notAvailable(LOOP)
        val st = s.fuelSys ?: return notAvailable(LOOP)
        warmIdle(s, spec)?.let { return waiting(LOOP, it) }
        val b = base(LOOP).copy(spec = "Closed loop setelah mesin panas", source = "SAE J1979 Mode 01 PID 03; manual Toyota: Fuel Sys CL saat idle panas")
        return when (st) {
            2 -> b.copy(state = OptState.OK, measured = "Closed loop (normal)")
            4 -> waiting(LOOP, "ECU sedang open loop karena beban/perlambatan. Biarkan idle stabil lalu Verifikasi.", "Open loop (beban)")
            1 -> b.copy(state = OptState.ACTION, measured = "Open loop (belum panas)",
                finding = "Mesin sudah panas tetapi ECU belum masuk closed loop.",
                steps = listOf("Periksa sensor suhu air radiator (ECT) — nilai yang salah membuat ECU mengira mesin dingin.",
                    "Periksa pemanas & sinyal sensor O2/A-F depan."))
            8, 16 -> b.copy(state = OptState.CRITICAL, measured = if (st == 8) "Open loop (kerusakan sistem)" else "Closed loop dengan kerusakan sensor",
                finding = "ECU mendeteksi kerusakan pada sistem umpan balik bahan bakar.",
                steps = listOf("Lihat kode kerusakan sensor O2/A-F di daftar.", "Periksa sensor O2/A-F, pemanasnya, dan kabelnya."))
            else -> b.copy(state = OptState.NOT_AVAILABLE, measured = "Kode $st")
        }
    }

    private fun evalTrim(s: Snapshot, spec: SpecSet): OptItem {
        val lt = s.avg(Need.LTFT)
        val st = s.avg(Need.STFT)
        if (lt == null && st == null) return notAvailable(TRIM)
        warmIdle(s, spec)?.let { return waiting(TRIM, it) }
        val total = (lt ?: 0.0) + (st ?: 0.0)
        val worst = maxOf(abs(lt ?: 0.0), abs(total))
        val dir = if (total > 0) "kurus (ECU menambah bensin)" else "kaya (ECU mengurangi bensin)"
        val b = base(TRIM).copy(
            measured = "Short ${f(st ?: 0.0)} % · Long ${f(lt ?: 0.0)} % · Total ${f(total)} %",
            spec = "±${f(spec.trimWarn, 1)} % ideal, batas ±${f(spec.trimLimit, 1)} %",
            source = spec.trimSource,
        )
        val steps = if (total > 0) listOf(
            "Periksa kebocoran vakum: selang PCV, selang udara masuk setelah sensor MAF, paking intake manifold.",
            "Bersihkan sensor MAF dengan cairan pembersih MAF.",
            "Periksa filter bensin & tekanan bensin (pompa bensin).",
            "Jalankan \"Tes 2500 rpm\" agar AI bisa membedakan kebocoran vakum vs suplai bensin.",
        ) else listOf(
            "Periksa filter udara (sangat kotor membuat campuran kaya).",
            "Periksa injektor bocor/menetes dan katup purge EVAP yang macet terbuka.",
            "Periksa sensor suhu air radiator (ECT) dan sensor O2/A-F depan.",
        )
        return when {
            worst > spec.trimLimit -> b.copy(state = OptState.CRITICAL, finding = "Campuran $dir melewati batas pabrikan.", steps = steps)
            worst > spec.trimWarn -> b.copy(state = OptState.ACTION, finding = "Campuran cenderung $dir.", steps = steps)
            else -> b.copy(state = OptState.OK, finding = "Campuran udara-bensin seimbang.")
        }
    }

    private fun evalIdle(s: Snapshot, spec: SpecSet): OptItem {
        val rpm = s.avg(Need.RPM) ?: return notAvailable(IDLE)
        warmIdle(s, spec)?.let { return waiting(IDLE, it, "${f(rpm, 0)} rpm") }
        val b = base(IDLE).copy(measured = "${f(rpm, 0)} rpm", spec = spec.idleRpm.text("rpm"), source = spec.idleRpmSource)
        return when {
            rpm in spec.idleRpm -> b.copy(state = OptState.OK)
            rpm > spec.idleRpm.max -> b.copy(state = OptState.ACTION, finding = "Putaran idle di atas spesifikasi.",
                steps = listOf("Matikan AC, lampu, blower, lalu Verifikasi lagi (beban listrik menaikkan idle).",
                    "Periksa kebocoran vakum dan selang PCV.",
                    "Bersihkan throttle body (kunci kontak OFF); setelahnya biarkan idle beberapa menit agar ECU belajar ulang " +
                        "(Honda: lakukan Idle Learn sesuai manual)."))
            else -> b.copy(state = OptState.ACTION, finding = "Putaran idle di bawah spesifikasi.",
                steps = listOf("Bersihkan throttle body yang berkerak.", "Periksa busi/koil bila mesin bergetar.",
                    "Pastikan tidak ada beban berat (AC, lampu) saat pemeriksaan."))
        }
    }

    private fun evalRange(id: String, s: Snapshot, spec: SpecSet, need: Need, range: Range?, unit: String, d: Int, source: String): OptItem {
        if (need in s.unsupported || !s.has(need)) return notAvailable(id)
        val v = s.avg(need)!!
        val measured = "${f(v, d)} $unit"
        warmIdle(s, spec)?.let { return waiting(id, it, measured) }
        if (range == null) return base(id).copy(state = OptState.NOT_AVAILABLE, measured = measured,
            finding = "Nilai terbaca, tetapi pabrikan tidak memberi spesifikasi umum untuk merk ini.", source = source)
        val b = base(id).copy(measured = measured, spec = range.text(unit, d), source = source)
        if (v in range) return b.copy(state = OptState.OK)
        val steps = when (id) {
            LOAD -> listOf("Matikan AC dan beban listrik lalu Verifikasi.", "Periksa kebocoran vakum dan sensor MAF.")
            MAF -> if (v < range.min) listOf("Bersihkan sensor MAF dengan cairan pembersih MAF.",
                "Periksa kebocoran udara antara MAF dan throttle body.", "Periksa filter udara.")
            else listOf("Matikan AC/beban lalu Verifikasi.", "Periksa sensor MAF dan konektornya.")
            TIMING -> listOf("Gunakan bensin dengan oktan sesuai rekomendasi pabrikan.",
                "Periksa sensor knock dan kebersihan ruang bakar (kerak karbon).", "Pastikan idle tanpa beban saat diperiksa.")
            else -> emptyList()
        }
        return b.copy(state = OptState.ACTION, finding = if (v < range.min) "Di bawah spesifikasi." else "Di atas spesifikasi.", steps = steps)
    }

    private fun evalIat(s: Snapshot): OptItem {
        val iat = s.avg(Need.IAT) ?: return notAvailable(IAT)
        val amb = s.avg(Need.AMBIENT)
        val b = base(IAT).copy(measured = "${f(iat, 0)} °C" + (amb?.let { " (udara luar ${f(it, 0)} °C)" } ?: ""),
            spec = "Mendekati suhu udara luar", source = "Manual Toyota – Data List: Intake Air ≈ suhu udara luar")
        return when {
            iat <= -39 -> b.copy(state = OptState.CRITICAL, finding = "Nilai -40 °C: rangkaian sensor IAT terputus.",
                steps = listOf("Periksa konektor sensor IAT (umumnya menyatu dengan sensor MAF).", "Ganti sensor bila rangkaian baik."))
            iat > 75 -> b.copy(state = OptState.ACTION, finding = "Suhu udara masuk sangat tinggi.",
                steps = listOf("Periksa saluran udara masuk tidak mengambil udara panas mesin.", "Periksa sensor IAT."))
            amb != null && iat < amb - 8 -> b.copy(state = OptState.ACTION, finding = "Lebih dingin dari udara luar — sensor mungkin tidak akurat.",
                steps = listOf("Periksa sensor IAT dan konektornya."))
            else -> b.copy(state = OptState.OK)
        }
    }

    private fun evalO2(s: Snapshot, spec: SpecSet): OptItem {
        val hasLambda = s.has(Need.LAMBDA)
        val hasRear = s.has(Need.O2S2)
        if (!hasLambda && !hasRear) return notAvailable(O2)
        warmIdle(s, spec)?.let { return waiting(O2, it) }
        val parts = mutableListOf<String>()
        val problems = mutableListOf<String>()
        if (hasLambda) {
            val l = s.avg(Need.LAMBDA)!!
            parts += "Lambda depan ${f(l, 2)}"
            if (l < 0.9 || l > 1.1) problems += "Lambda sensor depan jauh dari 1,00 saat idle panas."
        }
        if (hasRear) {
            val lo = s.min(Need.O2S2)!!; val hi = s.max(Need.O2S2)!!
            parts += "O2 belakang ${f(lo, 2)}–${f(hi, 2)} V"
            if (hi < 0.05) problems += "Sensor O2 belakang diam di 0 V (sensor/pemanas rusak atau knalpot bocor)."
            if (lo > 1.0) problems += "Sensor O2 belakang di atas 1,0 V (sinyal tidak wajar)."
        }
        val b = base(O2).copy(measured = parts.joinToString(" · "),
            spec = "Lambda ±1,00 (0,90–1,10); O2 belakang 0,1–0,9 V",
            source = "Prinsip campuran stoikiometri; manual Toyota 2AZ-FE: O2S B1S2 0,1–0,9 V")
        return if (problems.isEmpty()) b.copy(state = OptState.OK) else b.copy(state = OptState.ACTION,
            finding = problems.joinToString(" "),
            steps = listOf("Periksa konektor & kabel sensor O2/A-F.", "Periksa kebocoran knalpot sebelum/di sekitar sensor.",
                "Periksa sekring pemanas sensor O2.", "Ganti sensor bila sinyal tetap tidak wajar."))
    }

    private fun evalCharge(s: Snapshot, spec: SpecSet): OptItem {
        val v = s.voltage ?: return notAvailable(CHARGE)
        val b = base(CHARGE).copy(measured = "${f(v, 1)} V", source = spec.chargingSource)
        if (!s.running) {
            val rest = b.copy(spec = spec.batteryRest.text("V", 1) + " (mesin mati)")
            return when {
                v < 12.0 -> rest.copy(state = OptState.CRITICAL, finding = "Aki lemah/soak.",
                    steps = listOf("Isi ulang aki lalu ukur lagi.", "Bila tetap rendah, tes/ganti aki."))
                v < spec.batteryRest.min -> rest.copy(state = OptState.ACTION, finding = "Aki kurang penuh.",
                    steps = listOf("Isi ulang aki atau kendarai lebih lama.", "Periksa terminal aki kendor/berkarat."))
                else -> waiting(CHARGE, "Aki baik (${f(v, 1)} V). Hidupkan mesin untuk memeriksa pengisian alternator.", "${f(v, 1)} V")
            }
        }
        val run = b.copy(spec = spec.charging.text("V", 1) + " (mesin hidup)")
        return when {
            v > spec.charging.max + 0.3 -> run.copy(state = OptState.CRITICAL, finding = "Pengisian berlebih — dapat merusak aki & komponen listrik.",
                steps = listOf("Periksa regulator tegangan/alternator.", "Periksa kabel massa (ground) mesin & bodi."))
            v > spec.charging.max -> run.copy(state = OptState.ACTION, finding = "Tegangan sedikit di atas spesifikasi.",
                steps = listOf("Ukur ulang dengan voltmeter di terminal aki.", "Periksa regulator alternator."))
            v < spec.charging.min - 0.4 -> run.copy(state = OptState.CRITICAL, finding = "Alternator tidak mengisi dengan baik.",
                steps = listOf("Periksa tali kipas (V-belt) kendor/aus.", "Periksa terminal aki & kabel alternator.", "Tes alternator di bengkel."))
            v < spec.charging.min -> run.copy(state = OptState.ACTION, finding = "Pengisian sedikit di bawah spesifikasi.",
                steps = listOf("Ukur saat 2.000 rpm tanpa beban (prosedur pabrikan).", "Periksa tali kipas dan terminal aki.",
                    "Mobil baru dengan pengisian dikendalikan ECU bisa menurunkan tegangan saat beban kecil — ukur ulang dengan lampu menyala."))
            else -> run.copy(state = OptState.OK)
        }
    }

    /** Tandai "Sudah dioptimalkan" bila sebelumnya bermasalah dan kini sesuai. */
    fun mergeVerified(old: OptItem, new: OptItem): OptItem {
        // WAITING (mis. mesin belum panas) bukan masalah, hanya kondisi uji belum terpenuhi
        val wasProblem = old.hadProblem || old.state == OptState.ACTION || old.state == OptState.CRITICAL ||
            old.state == OptState.VERIFY_DRIVE
        return if (new.state == OptState.OK && wasProblem && old.state != OptState.QUEUED && old.state != OptState.SCANNING)
            new.copy(state = OptState.OPTIMIZED, hadProblem = true, finding = "Sudah sesuai standar setelah dioptimalkan.")
        else new.copy(hadProblem = wasProblem)
    }
}
