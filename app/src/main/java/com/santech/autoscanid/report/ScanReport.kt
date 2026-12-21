package com.santech.autoscanid.report

import com.santech.autoscanid.obd.CheckLevel
import com.santech.autoscanid.obd.CheckResult
import com.santech.autoscanid.obd.DtcCode
import com.santech.autoscanid.obd.FreezeFrame
import com.santech.autoscanid.obd.MonitorStatus
import com.santech.autoscanid.obd.RepairGuide
import com.santech.autoscanid.vehicle.DetectedVehicle
import com.santech.autoscanid.vehicle.VehicleSelection

enum class Severity(val label: String, val rank: Int) {
    OK("BAIK", 0),
    INFO("INFO", 1),
    WARNING("PERLU PERHATIAN", 2),
    CRITICAL("PERLU SEGERA DIPERBAIKI", 3),
}

/** Satu temuan (issue) beserta solusi perbaikannya. */
data class Finding(
    val severity: Severity,
    val title: String,
    val detail: String,
    val causes: List<String> = emptyList(),
    val solutions: List<String> = emptyList(),
    val urgency: String = "",
)

/** Bahan mentah hasil Scan Lengkap. */
data class ScanData(
    val timestamp: Long,
    val vehicle: VehicleSelection,
    val detected: DetectedVehicle?,
    val adapter: String,
    val profileName: String,
    val protocol: String,
    val voltage: String,
    val monitor: MonitorStatus?,
    val stored: List<DtcCode>,
    val pending: List<DtcCode>,
    val permanent: List<DtcCode>,
    val freezeFrame: FreezeFrame?,
    val checks: List<CheckResult>,
    /** (nama parameter, nilai + satuan) saat scan. */
    val snapshot: List<Pair<String, String>>,
    val errors: List<String> = emptyList(),
)

data class ScanReport(
    val data: ScanData,
    val overall: Severity,
    val summary: String,
    val findings: List<Finding>,
    val coverageNote: String,
)

object ScanReportBuilder {

    /** Kode yang dianggap kritis (bisa merusak mesin/katalis bila dibiarkan). */
    private val CRITICAL_PREFIXES = listOf("P030", "P0217", "P0218", "P0335", "P0340", "P0524")

    private val GENERIC_SOLUTION = listOf(
        "Catat kode dan data Freeze Frame (sudah ada di laporan ini).",
        "Periksa konektor dan kabel komponen yang disebut pada deskripsi kode.",
        "Konsultasikan dengan bengkel resmi/manual servis merk untuk prosedur uji komponen.",
        "Setelah perbaikan: hapus kode, lalu tes jalan dan scan ulang untuk memastikan kode tidak muncul lagi.",
    )

    fun build(d: ScanData): ScanReport {
        val f = mutableListOf<Finding>()
        val make = d.vehicle.make

        // 1. Lampu Check Engine
        d.monitor?.let { m ->
            if (m.milOn) {
                f += Finding(
                    Severity.WARNING,
                    "Lampu Check Engine menyala",
                    "ECU melaporkan ${m.dtcCount} kode yang menyalakan lampu Check Engine.",
                    solutions = listOf("Lihat temuan kode kerusakan di bawah untuk penyebab dan solusinya."),
                )
            }
        }

        // 2. Kode tersimpan, pending, permanen
        fun dtcFinding(code: DtcCode, kind: String, base: Severity): Finding {
            val guide = RepairGuide.forCode(code.code, make)
            val critical = CRITICAL_PREFIXES.any { code.code.startsWith(it) }
            val sev = if (critical && base == Severity.WARNING) Severity.CRITICAL else base
            return Finding(
                severity = sev,
                title = "${code.code} — ${guide?.title ?: code.description}",
                detail = "$kind: ${code.description}",
                causes = guide?.causes ?: emptyList(),
                solutions = guide?.checks ?: GENERIC_SOLUTION,
                urgency = guide?.urgency ?: "",
            )
        }
        d.stored.forEach { f += dtcFinding(it, "Kode tersimpan (aktif)", Severity.WARNING) }
        d.pending.filter { p -> d.stored.none { it.code == p.code } }
            .forEach { f += dtcFinding(it, "Kode pending (terdeteksi, belum menyalakan lampu)", Severity.WARNING) }
        d.permanent.filter { p -> d.stored.none { it.code == p.code } }.forEach {
            f += Finding(
                Severity.INFO,
                "${it.code} — kode permanen",
                "Kode permanen: ${it.description}. Kode ini tidak bisa dihapus alat scan; ECU menghapusnya " +
                    "sendiri setelah memastikan kerusakan sudah diperbaiki (beberapa siklus berkendara).",
            )
        }

        // 3. Analisa cepat
        d.checks.filter { it.level == CheckLevel.BAD || it.level == CheckLevel.WARN }.forEach { c ->
            f += Finding(
                if (c.level == CheckLevel.BAD) Severity.CRITICAL else Severity.WARNING,
                "${c.title}: ${c.value}".trimEnd(':', ' '),
                "Hasil analisa data sensor.",
                solutions = listOf(c.detail),
            )
        }

        // 4. Monitor kesiapan yang belum selesai
        d.monitor?.let { m ->
            val incomplete = m.monitors.filter { it.available && !it.complete }.map { it.name }
            if (incomplete.isNotEmpty()) {
                f += Finding(
                    Severity.INFO,
                    "Monitor kesiapan belum selesai: ${incomplete.joinToString()}",
                    "Normal setelah aki dilepas atau kode dihapus. ECU butuh beberapa kali perjalanan " +
                        "(dalam kota & jalan stabil) untuk menyelesaikan tes ini.",
                    solutions = listOf("Kendarai normal beberapa hari, lalu scan ulang."),
                )
            }
        }

        val sorted = f.sortedByDescending { it.severity.rank }
        val overall = sorted.maxByOrNull { it.severity.rank }?.severity ?: Severity.OK
        val dtcTotal = (d.stored + d.pending).map { it.code }.distinct().size
        val summary = when (overall) {
            Severity.OK -> "Tidak ditemukan kode kerusakan atau kejanggalan pada sistem mesin yang dapat dibaca lewat OBD."
            Severity.INFO -> "Tidak ada kode kerusakan aktif. Ada catatan informasi yang perlu diketahui."
            Severity.WARNING -> "Ditemukan $dtcTotal kode kerusakan dan/atau kejanggalan yang perlu diperiksa."
            Severity.CRITICAL -> "Ditemukan masalah yang sebaiknya segera diperbaiki untuk mencegah kerusakan lanjutan."
        }
        return ScanReport(
            data = d,
            overall = overall,
            summary = summary,
            findings = sorted,
            coverageNote = "Cakupan: ECU mesin/mesin/transmisi melalui layanan OBD standar (SAE J1979), mode baca saja. " +
                "Sistem ABS, airbag (SRS), bodi, dan setelan customize tidak termasuk. Aplikasi tidak mengubah " +
                "program maupun setelan ECU.",
        )
    }
}
