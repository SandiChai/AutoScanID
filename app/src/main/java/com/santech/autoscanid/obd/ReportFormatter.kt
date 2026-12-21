package com.santech.autoscanid.obd

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Susun laporan kesehatan menjadi teks untuk dibagikan / dicetak. */
object ReportFormatter {

    fun format(r: HealthReport, vehicle: String): String = buildString {
        val time = SimpleDateFormat("dd-MM-yyyy HH:mm", Locale.forLanguageTag("id-ID")).format(Date(r.timestamp))
        appendLine("LAPORAN KESEHATAN KENDARAAN")
        appendLine("Kendaraan : $vehicle")
        appendLine("Waktu     : $time")
        appendLine("Profil    : ${r.profileName}")
        appendLine("Protokol  : ${r.protocol}")
        appendLine("Tegangan  : ${r.voltage}")
        appendLine()
        appendLine("SISTEM: ECU mesin")
        val m = r.monitor
        if (m != null) {
            appendLine("Lampu Check Engine: ${if (m.milOn) "MENYALA" else "mati"}")
            appendLine("Jumlah kode menurut ECU : ${m.dtcCount}")
        }
        appendLine()
        appendLine("Kode tersimpan (${r.stored.size}):")
        if (r.stored.isEmpty()) appendLine("  Tidak ada kode kerusakan")
        r.stored.forEach { appendLine("  ${it.code}  ${it.description}") }
        appendLine("Kode pending (${r.pending.size}):")
        if (r.pending.isEmpty()) appendLine("  Tidak ada")
        r.pending.forEach { appendLine("  ${it.code}  ${it.description}") }
        if (m != null) {
            appendLine()
            appendLine("Monitor kesiapan:")
            m.monitors.filter { it.available }.forEach {
                appendLine("  ${it.name.padEnd(22)} ${if (it.complete) "selesai" else "BELUM selesai"}")
            }
        }
        if (r.notes.isNotEmpty()) {
            appendLine()
            appendLine("Catatan:")
            r.notes.forEach { appendLine("  - $it") }
        }
        appendLine()
        appendLine("Dibuat dengan AutoScan ID (OBD2/ELM327)")
    }
}
