package com.santech.autoscanid.report

import java.io.ByteArrayOutputStream
import java.util.Locale

/**
 * Penulis PDF minimal (PDF 1.4) tanpa library eksternal: teks Helvetica /
 * Helvetica-Bold (WinAnsiEncoding), kotak berwarna, dan garis. Koordinat
 * memakai sistem "dari atas" (y = 0 di tepi atas halaman) agar tata letak mudah.
 * Murni Kotlin sehingga bisa diuji tanpa Android.
 */
class SimplePdf(val pageWidth: Double = 595.0, val pageHeight: Double = 842.0) {

    data class Rgb(val r: Double, val g: Double, val b: Double) {
        companion object {
            fun hex(v: Int) = Rgb(((v shr 16) and 0xFF) / 255.0, ((v shr 8) and 0xFF) / 255.0, (v and 0xFF) / 255.0)
            val BLACK = Rgb(0.0, 0.0, 0.0)
            val WHITE = Rgb(1.0, 1.0, 1.0)
        }
    }

    private val pages = mutableListOf<StringBuilder>()
    val pageCount: Int get() = pages.size

    fun newPage() {
        pages += StringBuilder()
    }

    private fun current(): StringBuilder {
        if (pages.isEmpty()) newPage()
        return pages.last()
    }

    private fun n(v: Double) = String.format(Locale.US, "%.2f", v)
    private fun color(c: Rgb, stroke: Boolean) = "${n(c.r)} ${n(c.g)} ${n(c.b)} ${if (stroke) "RG" else "rg"}\n"

    fun text(x: Double, yTop: Double, s: String, size: Double, bold: Boolean = false, c: Rgb = Rgb.BLACK, page: Int = -1) {
        val sb = if (page >= 0) pages[page] else current()
        val y = pageHeight - yTop
        sb.append("BT\n").append(color(c, false))
            .append("/${if (bold) "F2" else "F1"} ${n(size)} Tf\n")
            .append("${n(x)} ${n(y)} Td\n")
            .append("<").append(toHex(encode(s))).append("> Tj\nET\n")
    }

    fun rect(x: Double, yTop: Double, w: Double, h: Double, fill: Rgb) {
        current().append(color(fill, false))
            .append("${n(x)} ${n(pageHeight - yTop - h)} ${n(w)} ${n(h)} re f\n")
    }

    fun line(x1: Double, y1Top: Double, x2: Double, y2Top: Double, c: Rgb, width: Double = 0.5) {
        current().append(color(c, true)).append("${n(width)} w\n")
            .append("${n(x1)} ${n(pageHeight - y1Top)} m ${n(x2)} ${n(pageHeight - y2Top)} l S\n")
    }

    fun toBytes(title: String = "Laporan"): ByteArray {
        if (pages.isEmpty()) newPage()
        val out = ByteArrayOutputStream()
        val offsets = mutableListOf<Int>()
        fun w(s: String) = out.write(s.toByteArray(Charsets.ISO_8859_1))
        fun obj(id: Int, body: String) {
            while (offsets.size < id) offsets += 0
            offsets[id - 1] = out.size()
            w("$id 0 obj\n$body\nendobj\n")
        }

        w("%PDF-1.4\n")
        out.write(byteArrayOf('%'.code.toByte(), 0xE2.toByte(), 0xE3.toByte(), 0xCF.toByte(), 0xD3.toByte(), '\n'.code.toByte()))

        val pageCount = pages.size
        // id 1 catalog, 2 pages, 3 F1, 4 F2, 5 info, then page/content pairs
        val firstPageId = 6
        val kids = (0 until pageCount).joinToString(" ") { "${firstPageId + it * 2} 0 R" }
        obj(1, "<< /Type /Catalog /Pages 2 0 R >>")
        obj(2, "<< /Type /Pages /Kids [$kids] /Count $pageCount >>")
        obj(3, "<< /Type /Font /Subtype /Type1 /BaseFont /Helvetica /Encoding /WinAnsiEncoding >>")
        obj(4, "<< /Type /Font /Subtype /Type1 /BaseFont /Helvetica-Bold /Encoding /WinAnsiEncoding >>")
        obj(5, "<< /Title <${toHex(encode(title))}> /Producer (AutoScan ID) >>")
        pages.forEachIndexed { i, content ->
            val pageId = firstPageId + i * 2
            val contentId = pageId + 1
            obj(
                pageId,
                "<< /Type /Page /Parent 2 0 R /MediaBox [0 0 ${n(pageWidth)} ${n(pageHeight)}] " +
                    "/Resources << /Font << /F1 3 0 R /F2 4 0 R >> >> /Contents $contentId 0 R >>",
            )
            val bytes = content.toString().toByteArray(Charsets.ISO_8859_1)
            offsets.let { while (it.size < contentId) it += 0 }
            offsets[contentId - 1] = out.size()
            w("$contentId 0 obj\n<< /Length ${bytes.size} >>\nstream\n")
            out.write(bytes)
            w("\nendstream\nendobj\n")
        }
        val xref = out.size()
        val total = offsets.size + 1
        w("xref\n0 $total\n0000000000 65535 f \n")
        offsets.forEach { w(String.format(Locale.US, "%010d 00000 n \n", it)) }
        w("trailer\n<< /Size $total /Root 1 0 R /Info 5 0 R >>\nstartxref\n$xref\n%%EOF\n")
        return out.toByteArray()
    }

    companion object {
        /** Ubah teks Unicode ke byte WinAnsi; karakter yang tidak ada diganti padanannya. */
        fun encode(s: String): ByteArray {
            val out = ByteArrayOutputStream()
            for (ch in s) {
                val mapped: String? = REPLACE[ch]
                if (mapped != null) { mapped.forEach { out.write(it.code) }; continue }
                val special = WIN_ANSI_SPECIAL[ch]
                when {
                    special != null -> out.write(special)
                    ch.code in 0x20..0x7E -> out.write(ch.code)
                    ch.code in 0xA0..0xFF -> out.write(ch.code)
                    ch == '\t' -> out.write(' '.code)
                    else -> out.write('?'.code)
                }
            }
            return out.toByteArray()
        }

        private fun toHex(b: ByteArray): String = b.joinToString("") { String.format("%02X", it.toInt() and 0xFF) }

        private val WIN_ANSI_SPECIAL: Map<Char, Int> = mapOf(
            '€' to 0x80, '‚' to 0x82, '„' to 0x84, '…' to 0x85, '‘' to 0x91, '’' to 0x92,
            '“' to 0x93, '”' to 0x94, '•' to 0x95, '–' to 0x96, '—' to 0x97, '™' to 0x99,
        )
        private val REPLACE: Map<Char, String> = mapOf(
            '≥' to ">=", '≤' to "<=", 'λ' to "lambda", '→' to "->", '←' to "<-", '▲' to "^", '▼' to "v",
            '✓' to "v", '✔' to "v", '✗' to "x", '≈' to "~", '\u00A0' to " ",
        )

        /** Lebar teks (satuan pt). */
        fun width(s: String, size: Double, bold: Boolean): Double {
            val table = if (bold) HELVETICA_BOLD else HELVETICA
            var sum = 0
            for (b in encode(s)) sum += table[b.toInt() and 0xFF]
            return sum * size / 1000.0
        }

        /** Pecah teks menjadi beberapa baris yang muat dalam [maxWidth]. */
        fun wrap(s: String, size: Double, bold: Boolean, maxWidth: Double): List<String> {
            val result = mutableListOf<String>()
            for (paragraph in s.split('\n')) {
                var line = ""
                for (word in paragraph.split(' ')) {
                    val candidate = if (line.isEmpty()) word else "$line $word"
                    if (width(candidate, size, bold) <= maxWidth) {
                        line = candidate
                    } else {
                        if (line.isNotEmpty()) result += line
                        // Kata yang lebih panjang dari satu baris dipotong paksa
                        var rest = word
                        while (width(rest, size, bold) > maxWidth && rest.length > 1) {
                            var cut = rest.length - 1
                            while (cut > 1 && width(rest.substring(0, cut), size, bold) > maxWidth) cut--
                            result += rest.substring(0, cut)
                            rest = rest.substring(cut)
                        }
                        line = rest
                    }
                }
                result += line
            }
            return result
        }

        // Lebar glyph Helvetica (WinAnsiEncoding, satuan 1/1000 em) dari metrik AFM Adobe.
        private val HELVETICA = intArrayOf(
            0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0,
            0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0,
            278, 278, 355, 556, 556, 889, 667, 191, 333, 333, 389, 584, 278, 333, 278, 278,
            556, 556, 556, 556, 556, 556, 556, 556, 556, 556, 278, 278, 584, 584, 584, 556,
            1015, 667, 667, 722, 722, 667, 611, 778, 722, 278, 500, 667, 556, 833, 722, 778,
            667, 778, 722, 667, 611, 722, 667, 944, 667, 667, 611, 278, 278, 278, 469, 556,
            333, 556, 556, 500, 556, 556, 278, 556, 556, 222, 222, 500, 222, 833, 556, 556,
            556, 556, 333, 500, 278, 556, 500, 722, 500, 500, 500, 334, 260, 334, 584, 350,
            556, 350, 222, 556, 333, 1000, 556, 556, 333, 1000, 667, 333, 1000, 350, 611, 350,
            350, 222, 222, 333, 333, 350, 556, 1000, 333, 1000, 500, 333, 944, 350, 500, 667,
            278, 333, 556, 556, 556, 556, 260, 556, 333, 737, 370, 556, 584, 333, 737, 333,
            400, 584, 333, 333, 333, 556, 537, 278, 333, 333, 365, 556, 834, 834, 834, 611,
            667, 667, 667, 667, 667, 667, 1000, 722, 667, 667, 667, 667, 278, 278, 278, 278,
            722, 722, 778, 778, 778, 778, 778, 584, 778, 722, 722, 722, 722, 667, 667, 611,
            556, 556, 556, 556, 556, 556, 889, 500, 556, 556, 556, 556, 278, 278, 278, 278,
            556, 556, 556, 556, 556, 556, 556, 584, 611, 556, 556, 556, 556, 500, 556, 500,
        )
        private val HELVETICA_BOLD = intArrayOf(
            0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0,
            0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0,
            278, 333, 474, 556, 556, 889, 722, 238, 333, 333, 389, 584, 278, 333, 278, 278,
            556, 556, 556, 556, 556, 556, 556, 556, 556, 556, 333, 333, 584, 584, 584, 611,
            975, 722, 722, 722, 722, 667, 611, 778, 722, 278, 556, 722, 611, 833, 722, 778,
            667, 778, 722, 667, 611, 722, 667, 944, 667, 667, 611, 333, 278, 333, 584, 556,
            333, 556, 611, 556, 611, 556, 333, 611, 611, 278, 278, 556, 278, 889, 611, 611,
            611, 611, 389, 556, 333, 611, 556, 778, 556, 556, 500, 389, 280, 389, 584, 350,
            556, 350, 278, 556, 500, 1000, 556, 556, 333, 1000, 667, 333, 1000, 350, 611, 350,
            350, 278, 278, 500, 500, 350, 556, 1000, 333, 1000, 556, 333, 944, 350, 500, 667,
            278, 333, 556, 556, 556, 556, 280, 556, 333, 737, 370, 556, 584, 333, 737, 333,
            400, 584, 333, 333, 333, 611, 556, 278, 333, 333, 365, 556, 834, 834, 834, 611,
            722, 722, 722, 722, 722, 722, 1000, 722, 667, 667, 667, 667, 278, 278, 278, 278,
            722, 722, 778, 778, 778, 778, 778, 584, 778, 722, 722, 722, 722, 667, 667, 611,
            556, 556, 556, 556, 556, 556, 889, 556, 556, 556, 556, 556, 278, 278, 278, 278,
            611, 611, 611, 611, 611, 611, 611, 584, 611, 611, 611, 611, 611, 556, 611, 556,
        )
    }
}
