package com.santech.autoscanid.report

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Ringkasan singkat untuk pesan WhatsApp (menyertai file PDF). */
object ReportText {
    fun whatsappSummary(r: ScanReport): String = buildString {
        val d = r.data
        val date = SimpleDateFormat("dd-MM-yyyy HH:mm", Locale.forLanguageTag("id-ID")).format(Date(d.timestamp))
        appendLine("*Laporan Diagnosa ${d.vehicle.title}*")
        appendLine(date)
        appendLine("Status: *${r.overall.label}*")
        appendLine(r.summary)
        val codes = (d.stored + d.pending).distinctBy { it.code }
        if (codes.isNotEmpty()) {
            appendLine()
            appendLine("Kode kerusakan:")
            codes.forEach { appendLine("• ${it.code} – ${it.description}") }
        }
        appendLine()
        append("Detail temuan & solusi ada di PDF terlampir.")
    }

    fun fileName(r: ScanReport): String {
        val v = r.data.vehicle
        val stamp = SimpleDateFormat("yyyyMMdd_HHmm", Locale.US).format(Date(r.data.timestamp))
        val name = "Laporan_${v.make.display}_${v.model}_${v.year}_$stamp"
            .replace(Regex("[^A-Za-z0-9_.-]+"), "_").replace(Regex("_+"), "_")
        return "$name.pdf"
    }
}
