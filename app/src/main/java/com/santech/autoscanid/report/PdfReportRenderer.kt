package com.santech.autoscanid.report

import com.santech.autoscanid.report.SimplePdf.Rgb
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Menyusun [ScanReport] menjadi dokumen PDF A4. */
object PdfReportRenderer {

    private val RED = Rgb.hex(0xD32F2F)
    private val DARK = Rgb.hex(0x212121)
    private val GREY = Rgb.hex(0x616161)
    private val LIGHT = Rgb.hex(0xF5F5F5)
    private val LINE = Rgb.hex(0xE0E0E0)
    private val ORANGE = Rgb.hex(0xE65100)

    fun severityColor(s: Severity): Rgb = when (s) {
        Severity.OK -> Rgb.hex(0x2E7D32)
        Severity.INFO -> Rgb.hex(0x1565C0)
        Severity.WARNING -> Rgb.hex(0xEF6C00)
        Severity.CRITICAL -> Rgb.hex(0xC62828)
    }

    private fun severityBg(s: Severity): Rgb = when (s) {
        Severity.OK -> Rgb.hex(0xE8F5E9)
        Severity.INFO -> Rgb.hex(0xE3F2FD)
        Severity.WARNING -> Rgb.hex(0xFFF3E0)
        Severity.CRITICAL -> Rgb.hex(0xFFEBEE)
    }

    private class Layout(val pdf: SimplePdf, val title: String) {
        val margin = 40.0
        val width = pdf.pageWidth - 2 * margin
        val bottom = pdf.pageHeight - 50.0
        var y = margin

        fun newPage() {
            pdf.newPage()
            y = margin
            pdf.text(margin, y + 8, title, 8.0, c = GREY)
            pdf.line(margin, y + 12, margin + width, y + 12, LINE)
            y += 24
        }

        fun ensure(h: Double) {
            if (y + h > bottom) newPage()
        }

        fun paragraph(
            text: String, size: Double = 10.0, bold: Boolean = false, c: Rgb = DARK,
            indent: Double = 0.0, gapAfter: Double = 2.0, prefix: String = "",
        ) {
            val lh = size * 1.35
            val prefixW = if (prefix.isEmpty()) 0.0 else SimplePdf.width("$prefix ", size, bold)
            val lines = SimplePdf.wrap(text, size, bold, width - indent - prefixW)
            lines.forEachIndexed { i, line ->
                ensure(lh)
                if (i == 0 && prefix.isNotEmpty()) pdf.text(margin + indent, y + size, prefix, size, bold, c)
                pdf.text(margin + indent + prefixW, y + size, line, size, bold, c)
                y += lh
            }
            y += gapAfter
        }

        fun heading(text: String) {
            ensure(40.0)
            y += 8
            pdf.rect(margin, y, 4.0, 16.0, RED)
            pdf.text(margin + 10, y + 12.5, text, 13.0, bold = true, c = DARK)
            y += 24
        }

        /** Tabel 2 kolom (label | nilai) dengan baris selang-seling. */
        fun table(rows: List<Pair<String, String>>, labelWidth: Double = 170.0, size: Double = 9.5) {
            val lh = size * 1.35
            rows.forEachIndexed { i, (label, value) ->
                val valueLines = SimplePdf.wrap(value, size, false, width - labelWidth - 12)
                val labelLines = SimplePdf.wrap(label, size, true, labelWidth - 8)
                val h = maxOf(valueLines.size, labelLines.size) * lh + 6
                ensure(h)
                if (i % 2 == 0) pdf.rect(margin, y, width, h, LIGHT)
                labelLines.forEachIndexed { j, l -> pdf.text(margin + 6, y + 3 + size + j * lh, l, size, true, GREY) }
                valueLines.forEachIndexed { j, l -> pdf.text(margin + labelWidth, y + 3 + size + j * lh, l, size, false, DARK) }
                y += h
            }
            y += 6
        }
    }

    fun render(r: ScanReport): ByteArray {
        val d = r.data
        val pdf = SimplePdf()
        val dateText = SimpleDateFormat("dd MMMM yyyy, HH:mm", Locale.forLanguageTag("id-ID")).format(Date(d.timestamp))
        val vehicleTitle = d.vehicle.title
        val l = Layout(pdf, "Laporan Diagnosa — $vehicleTitle — $dateText")

        // ---------- Halaman 1: kop
        pdf.newPage()
        pdf.rect(0.0, 0.0, pdf.pageWidth, 92.0, RED)
        pdf.text(l.margin, 38.0, "LAPORAN DIAGNOSA KENDARAAN", 20.0, bold = true, c = Rgb.WHITE)
        pdf.text(l.margin, 58.0, vehicleTitle, 12.0, c = Rgb.WHITE)
        pdf.text(l.margin, 76.0, "Dibuat dengan AutoScan ID (OBD2/ELM327) • $dateText", 9.0, c = Rgb.WHITE)
        l.y = 108.0

        // ---------- Status keseluruhan
        val sev = r.overall
        val summaryLines = SimplePdf.wrap(r.summary, 10.0, false, l.width - 24)
        val boxH = 34.0 + summaryLines.size * 13.5
        pdf.rect(l.margin, l.y, l.width, boxH, severityBg(sev))
        pdf.rect(l.margin, l.y, 5.0, boxH, severityColor(sev))
        pdf.text(l.margin + 14, l.y + 20, "STATUS: ${sev.label}", 14.0, bold = true, c = severityColor(sev))
        summaryLines.forEachIndexed { i, s -> pdf.text(l.margin + 14, l.y + 38 + i * 13.5, s, 10.0, c = DARK) }
        l.y += boxH + 10

        // ---------- Data kendaraan
        l.heading("Data Kendaraan")
        val det = d.detected
        val vin = det?.vinInfo
        val rows = mutableListOf(
            "Merk / Tipe / Tahun" to vehicleTitle,
            "Pasar" to d.vehicle.market.display,
            "VIN (dari ECU)" to (det?.vin ?: "Tidak tersedia (umum pada mobil JDM/lama)"),
        )
        if (vin != null) {
            rows += "Pabrikan (WMI)" to (vin.make?.display?.let { "$it — ${vin.manufacturer}" } ?: vin.manufacturer)
            rows += "Negara pembuat" to vin.country
            rows += "Tahun model (VIN)" to (vin.modelYear?.let { "$it (perkiraan)" } ?: "-")
            if (vin.make != null && vin.make != d.vehicle.make) {
                rows += "Catatan" to "Merk dari VIN (${vin.make.display}) berbeda dengan pilihan (${d.vehicle.make.display})."
            }
        }
        det?.obdStandard?.let { rows += "Standar OBD" to it }
        det?.ecuName?.let { rows += "Nama ECU" to it }
        rows += "Protokol" to d.protocol.ifEmpty { "-" }
        rows += "Profil koneksi" to d.profileName
        rows += "Adaptor" to d.adapter
        rows += "Tegangan aki" to d.voltage
        l.table(rows)

        // ---------- Ringkasan
        l.heading("Ringkasan Hasil Scan")
        val m = d.monitor
        val counts = Severity.entries.reversed().filter { s -> r.findings.any { it.severity == s } }
            .joinToString(", ") { s -> "${r.findings.count { it.severity == s }} ${s.label.lowercase()}" }
        l.table(
            listOf(
                "Lampu Check Engine" to (m?.let { if (it.milOn) "MENYALA" else "Mati" } ?: "Tidak terbaca"),
                "Kode tersimpan" to d.stored.size.toString(),
                "Kode pending" to d.pending.size.toString(),
                "Kode permanen" to d.permanent.size.toString(),
                "Jumlah temuan" to if (r.findings.isEmpty()) "0" else "${r.findings.size} ($counts)",
            ),
        )

        // ---------- Temuan & solusi
        l.heading("Temuan dan Solusi Perbaikan")
        if (r.findings.isEmpty()) {
            l.paragraph("Tidak ada temuan. Sistem mesin dalam kondisi baik menurut data OBD.", c = severityColor(Severity.OK))
        }
        r.findings.forEachIndexed { i, f ->
            l.ensure(60.0)
            val tag = f.severity.label
            val tagW = SimplePdf.width(tag, 8.0, true) + 10
            pdf.rect(l.margin, l.y, tagW, 13.0, severityColor(f.severity))
            pdf.text(l.margin + 5, l.y + 9.5, tag, 8.0, bold = true, c = Rgb.WHITE)
            l.y += 17
            l.paragraph("${i + 1}. ${f.title}", 11.0, bold = true)
            if (f.detail.isNotEmpty()) l.paragraph(f.detail, 9.5, c = GREY)
            if (f.causes.isNotEmpty()) {
                l.paragraph("Kemungkinan penyebab:", 9.5, bold = true, gapAfter = 0.0)
                f.causes.forEachIndexed { j, c -> l.paragraph(c, 9.5, indent = 10.0, gapAfter = 0.0, prefix = "${j + 1}.") }
                l.y += 3
            }
            if (f.solutions.isNotEmpty()) {
                l.paragraph("Solusi / langkah perbaikan:", 9.5, bold = true, gapAfter = 0.0)
                f.solutions.forEach { s -> l.paragraph(s, 9.5, indent = 10.0, gapAfter = 0.0, prefix = "•") }
                l.y += 3
            }
            if (f.urgency.isNotEmpty()) l.paragraph(f.urgency, 9.5, c = ORANGE)
            l.ensure(10.0)
            pdf.line(l.margin, l.y + 2, l.margin + l.width, l.y + 2, LINE)
            l.y += 10
        }

        // ---------- Freeze frame
        val ff = d.freezeFrame
        if (ff != null && ff.dtc != null && ff.items.isNotEmpty()) {
            l.heading("Freeze Frame (kode ${ff.dtc})")
            l.table(ff.items.map { it.name to "${it.value} ${it.unit}".trim() })
        }

        // ---------- Monitor kesiapan
        if (m != null) {
            val avail = m.monitors.filter { it.available }
            if (avail.isNotEmpty()) {
                l.heading("Monitor Kesiapan")
                l.table(avail.map { it.name to if (it.complete) "Selesai" else "Belum selesai" })
            }
        }

        // ---------- Data sensor
        if (d.snapshot.isNotEmpty()) {
            l.heading("Data Sensor Saat Scan")
            l.table(d.snapshot)
        }

        // ---------- Catatan
        l.heading("Catatan")
        l.paragraph(r.coverageNote, 9.0, c = GREY)
        d.errors.forEach { l.paragraph(it, 9.0, c = GREY, prefix = "•") }
        l.paragraph(
            "Laporan ini adalah alat bantu diagnosa awal berdasarkan data dari ECU. Keputusan penggantian " +
                "komponen sebaiknya dikonfirmasi dengan pengecekan langsung oleh mekanik.",
            9.0, c = GREY,
        )

        // ---------- Nomor halaman
        val total = pdf.pageCount
        for (i in 0 until total) {
            pdf.text(l.margin, pdf.pageHeight - 22, "AutoScan ID • $dateText", 8.0, c = GREY, page = i)
            val label = "Halaman ${i + 1} dari $total"
            pdf.text(pdf.pageWidth - l.margin - SimplePdf.width(label, 8.0, false), pdf.pageHeight - 22, label, 8.0, c = GREY, page = i)
        }
        return pdf.toBytes("Laporan Diagnosa $vehicleTitle")
    }
}
