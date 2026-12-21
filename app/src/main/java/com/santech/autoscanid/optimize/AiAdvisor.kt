package com.santech.autoscanid.optimize

import com.santech.autoscanid.vehicle.Make
import java.util.Locale

enum class Confidence(val label: String, val rank: Int) { HIGH("Tinggi", 3), MEDIUM("Sedang", 2), LOW("Rendah", 1) }

/** Satu kesimpulan AI: menghubungkan beberapa data/kode menjadi dugaan penyebab utama. */
data class Insight(
    val title: String,
    val reasoning: String,
    val confidence: Confidence,
    val itemIds: List<String>,
    val actions: List<String>,
)

/** Hasil Tes 2500 rpm (membandingkan fuel trim idle vs 2500 rpm). */
data class Test2500Result(val idleTotal: Double, val highTotal: Double, val samples: Int)

data class AiReport(
    val score: Int,
    val grade: String,
    val headline: String,
    val insights: List<Insight>,
    /** Urutan id item yang disarankan dikerjakan dulu. */
    val priority: List<String>,
)

/**
 * "AI offline": sistem pakar berbasis aturan yang meniru cara mekanik membaca data —
 * menghubungkan fuel trim, MAF, suhu, kode kerusakan, dan hasil tes untuk menyimpulkan
 * penyebab paling mungkin beserta tingkat keyakinannya. Berjalan di HP, tanpa internet.
 */
object AiAdvisor {

    private fun f(v: Double, d: Int = 1) = String.format(Locale.US, "%.${d}f", v).replace('.', ',')

    fun score(items: List<OptItem>): Int {
        var s = 100
        for (i in items) s -= when (i.state) {
            OptState.CRITICAL -> 20
            OptState.ACTION -> 8
            OptState.VERIFY_DRIVE -> 3
            OptState.WAITING -> 1
            else -> 0
        }
        return s.coerceIn(0, 100)
    }

    fun grade(score: Int): String = when {
        score >= 90 -> "Sangat baik"
        score >= 75 -> "Baik"
        score >= 50 -> "Perlu perhatian"
        else -> "Perlu perbaikan"
    }

    fun analyze(items: List<OptItem>, s: Snapshot, spec: SpecSet, make: Make, test: Test2500Result? = null): AiReport {
        val byId = items.associateBy { it.id }
        val codes = items.mapNotNull { it.dtc }.toSet()
        val out = mutableListOf<Insight>()
        fun bad(id: String) = byId[id]?.let { it.state == OptState.ACTION || it.state == OptState.CRITICAL } == true

        val lt = s.avg(Need.LTFT); val st = s.avg(Need.STFT)
        val total = if (lt != null || st != null) (lt ?: 0.0) + (st ?: 0.0) else null
        val lean = total != null && total > spec.trimWarn
        val rich = total != null && total < -spec.trimWarn
        val maf = s.avg(Need.MAF)
        val mafLow = maf != null && spec.idleMaf != null && maf < spec.idleMaf.min
        val coolant = s.avg(Need.COOLANT)
        val misfires = codes.filter { it.startsWith("P030") }

        // 1. Campuran kurus
        if (lean || "P0171" in codes) {
            val related = listOfNotNull(Optimizer.TRIM, "dtc:P0171".takeIf { it in byId }, Optimizer.MAF.takeIf { mafLow })
            when {
                test != null && test.samples >= 5 && test.highTotal < test.idleTotal - 5 -> out += Insight(
                    "Kebocoran vakum (udara palsu) paling mungkin",
                    "Fuel trim total ${f(test.idleTotal)} % saat idle turun menjadi ${f(test.highTotal)} % di 2500 rpm. " +
                        "Kebocoran udara berpengaruh besar saat aliran udara kecil (idle) dan mengecil di putaran tinggi — pola khas kebocoran vakum.",
                    Confidence.HIGH, related,
                    listOf("Periksa selang PCV dan katup PCV.", "Periksa selang vakum, selang udara setelah MAF, dan paking intake manifold.",
                        "Dengarkan bunyi desis saat idle; bengkel dapat melakukan tes asap (smoke test) untuk menemukan kebocoran dengan aman."),
                )
                test != null && test.samples >= 5 -> out += Insight(
                    "Suplai bensin kurang atau sensor MAF membaca terlalu rendah",
                    "Campuran tetap kurus di 2500 rpm (${f(test.highTotal)} %), tidak membaik dibanding idle (${f(test.idleTotal)} %). " +
                        "Pola ini mengarah ke kekurangan bensin (pompa/filter/tekanan) atau MAF yang meremehkan aliran udara.",
                    Confidence.MEDIUM, related,
                    listOf("Bersihkan sensor MAF.", "Periksa/ganti filter bensin; ukur tekanan bensin di bengkel.", "Periksa injektor tersumbat."),
                )
                mafLow -> out += Insight(
                    "Sensor MAF kotor atau ada udara bocor setelah MAF",
                    "MAF idle ${f(maf!!, 2)} g/s di bawah spesifikasi ${spec.idleMaf!!.text("g/s", 1)}, sementara ECU menambah bensin " +
                        "(fuel trim total ${f(total ?: 0.0)} %). Udara yang tidak terukur MAF membuat campuran kurus.",
                    Confidence.HIGH, related,
                    listOf("Bersihkan sensor MAF dengan cairan pembersih MAF.", "Periksa sambungan selang antara MAF dan throttle body."),
                )
                else -> out += Insight(
                    "Campuran kurus — perlu Tes 2500 rpm",
                    "ECU menambah bensin (fuel trim total ${f(total ?: 0.0)} %). Penyebab umum: kebocoran vakum, MAF kotor, atau suplai bensin. " +
                        "Tes 2500 rpm membantu membedakannya.",
                    Confidence.MEDIUM, related,
                    listOf("Jalankan Tes 2500 rpm di menu ini.", "Sementara itu periksa selang vakum & PCV yang retak."),
                )
            }
        }

        // 2. Campuran kaya
        if (rich || "P0172" in codes) {
            val coldEct = coolant != null && coolant < spec.coolantWarm.min && s.running
            out += Insight(
                if (coldEct) "Sensor suhu/termostat membuat campuran kaya" else "Campuran kaya: filter udara, injektor, atau purge EVAP",
                if (coldEct) "Mesin terbaca belum panas (${f(coolant!!, 0)} °C) sehingga ECU memperkaya campuran." else
                    "ECU mengurangi bensin (fuel trim total ${f(total ?: 0.0)} %). Filter udara tersumbat, injektor menetes, " +
                        "atau katup purge EVAP yang macet terbuka adalah penyebab yang umum.",
                Confidence.MEDIUM,
                listOfNotNull(Optimizer.TRIM, "dtc:P0172".takeIf { it in byId }, Optimizer.COOLANT.takeIf { coldEct }),
                if (coldEct) listOf("Periksa termostat dan sensor ECT.") else
                    listOf("Periksa filter udara.", "Periksa katup purge EVAP.", "Periksa injektor di bengkel."),
            )
        }

        // 3. Misfire
        if (misfires.isNotEmpty()) {
            val single = misfires.filter { it != "P0300" }
            out += if (single.size == 1 && !lean) Insight(
                "Masalah pengapian di satu silinder (${single.first()})",
                "Misfire hanya terjadi di satu silinder dan campuran normal — penyebab paling sering adalah koil atau busi silinder itu.",
                Confidence.HIGH, misfires.map { "dtc:$it" },
                listOf("Tukar koil silinder ${single.first().last()} dengan silinder lain, hapus kode, uji jalan. Bila misfire pindah → ganti koil.",
                    "Periksa kondisi busi silinder tersebut."),
            ) else Insight(
                if (lean) "Misfire akibat campuran kurus" else "Misfire beberapa silinder",
                if (lean) "Misfire disertai campuran kurus — kekurangan bensin/kebocoran udara memengaruhi semua silinder."
                else "Misfire di beberapa silinder biasanya karena busi aus, kualitas bensin, atau suplai bensin.",
                Confidence.MEDIUM, misfires.map { "dtc:$it" } + listOfNotNull(Optimizer.TRIM.takeIf { lean }),
                listOf("Ganti busi sesuai interval pabrikan.", "Selesaikan dulu masalah campuran kurus bila ada.", "Hindari beban berat sampai diperbaiki."),
            )
        }

        // 4. Katalis
        if ("P0420" in codes) {
            val lo = s.min(Need.O2S2); val hi = s.max(Need.O2S2)
            val swinging = lo != null && hi != null && hi - lo > 0.45
            out += Insight(
                if (swinging) "Katalis kemungkinan sudah lemah" else "P0420: periksa sensor O2 belakang & knalpot dulu",
                if (swinging) "Sensor O2 belakang berayun ${f(lo!!, 2)}–${f(hi!!, 2)} V seperti sensor depan; katalis yang sehat membuat sinyal belakang lebih stabil."
                else "Sinyal O2 belakang relatif stabil saat diperiksa; penyebab lain seperti kebocoran knalpot atau sensor belakang perlu dicek sebelum mengganti katalis.",
                if (swinging) Confidence.MEDIUM else Confidence.LOW,
                listOfNotNull("dtc:P0420", Optimizer.O2.takeIf { it in byId }),
                listOf("Selesaikan dulu misfire/campuran tidak normal (merusak katalis).", "Periksa kebocoran knalpot.", "Uji jalan lalu Verifikasi."),
            )
        }

        // 5. Termostat
        if (bad(Optimizer.COOLANT) && coolant != null && coolant < spec.coolantWarm.min) {
            out += Insight(
                "Termostat kemungkinan macet terbuka",
                "Mesin tidak mencapai suhu kerja ${spec.coolantWarm.text("°C")} walau sudah lama hidup. Ini membuat bensin boros dan campuran kaya.",
                Confidence.HIGH, listOfNotNull(Optimizer.COOLANT, "dtc:P0128".takeIf { it in byId }),
                listOf("Ganti termostat sesuai spesifikasi suhu pabrikan.", "Periksa level air radiator."),
            )
        }

        // 6. Pengisian
        if (bad(Optimizer.CHARGE)) {
            val v = s.voltage ?: 0.0
            out += Insight(
                if (v < spec.charging.min) "Pengisian alternator lemah" else "Pengisian berlebih",
                "Tegangan ${f(v, 1)} V di luar ${spec.charging.text("V", 1)}. Tegangan tidak normal memengaruhi sensor dan umur aki.",
                Confidence.MEDIUM, listOf(Optimizer.CHARGE),
                if (v < spec.charging.min) listOf("Periksa tali kipas, terminal aki, dan alternator.") else listOf("Periksa regulator alternator."),
            )
        }

        // 7. Idle tidak stabil
        if (bad(Optimizer.IDLE)) {
            val rpm = s.avg(Need.RPM) ?: 0.0
            out += Insight(
                if (rpm > spec.idleRpm.max) "Idle tinggi: kebocoran udara atau throttle" else "Idle rendah: throttle body kotor/beban",
                "Idle ${f(rpm, 0)} rpm di luar spesifikasi ${spec.idleRpm.text("rpm")}." +
                    if (lean && rpm > spec.idleRpm.max) " Disertai campuran kurus — menguatkan dugaan kebocoran vakum." else "",
                if (lean && rpm > spec.idleRpm.max) Confidence.HIGH else Confidence.MEDIUM,
                listOfNotNull(Optimizer.IDLE, Optimizer.TRIM.takeIf { lean }),
                listOf("Bersihkan throttle body.", "Periksa kebocoran vakum.", "Pastikan AC & beban listrik mati saat diukur."),
            )
        }

        val critical = items.filter { it.state == OptState.CRITICAL }.map { it.id }
        val fromInsights = out.sortedByDescending { it.confidence.rank }.flatMap { it.itemIds }
        val rest = items.filter { it.state == OptState.ACTION }.map { it.id }
        val priority = (critical + fromInsights + rest).distinct().filter { id -> byId[id]?.let { !it.state.green } == true }

        val sc = score(items)
        val headline = when {
            items.any { it.state == OptState.SCANNING || it.state == OptState.QUEUED } -> "Pemindaian belum selesai."
            priority.isEmpty() && items.none { it.state == OptState.WAITING || it.state == OptState.VERIFY_DRIVE } ->
                "Semua sistem yang terbaca sesuai standar ${spec.name}. Kendaraan dalam kondisi optimal menurut data OBD."
            priority.isEmpty() -> "Tidak ada kerusakan. Beberapa item menunggu kondisi uji (mesin panas / uji jalan)."
            else -> "Ditemukan ${priority.size} item yang perlu dioptimalkan. Kerjakan sesuai urutan prioritas di bawah."
        }
        return AiReport(sc, grade(sc), headline, out.sortedByDescending { it.confidence.rank }, priority)
    }

    /** Tempelkan catatan AI ke item terkait. */
    fun annotate(items: List<OptItem>, report: AiReport): List<OptItem> = items.map { item ->
        val ins = report.insights.firstOrNull { item.id in it.itemIds } ?: return@map item
        if (item.state.green) item else item.copy(
            aiNote = "${ins.title}. ${ins.reasoning}",
            confidence = ins.confidence.label,
        )
    }

    /** Ringkasan teks untuk dibagikan (WhatsApp). */
    fun shareText(vehicle: String, items: List<OptItem>, r: AiReport): String = buildString {
        appendLine("*Hasil Optimalkan Kendaraan — $vehicle*")
        appendLine("Skor kesehatan: *${r.score}/100* (${r.grade})")
        appendLine(r.headline)
        val counted = items.filter { it.state.counted }
        appendLine("Sesuai standar: ${counted.count { it.state.green }}/${counted.size} item")
        if (r.insights.isNotEmpty()) {
            appendLine()
            appendLine("Analisa AI:")
            r.insights.forEach { appendLine("• ${it.title} (keyakinan ${it.confidence.label})") }
        }
        val todo = items.filter { !it.state.green && it.state.counted }
        if (todo.isNotEmpty()) {
            appendLine()
            appendLine("Perlu dioptimalkan:")
            todo.forEach { appendLine("• ${it.title}: ${it.measured}") }
        }
        appendLine()
        append("Dibuat dengan AutoScan ID (analisa offline; tidak mengubah setelan ECU).")
    }
}
