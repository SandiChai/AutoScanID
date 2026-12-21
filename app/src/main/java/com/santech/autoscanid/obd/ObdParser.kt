package com.santech.autoscanid.obd

/**
 * Parser respon teks dari ELM327 (dengan ATE0, ATS0, ATH0).
 * Murni Kotlin tanpa ketergantungan Android, sehingga bisa diuji unit.
 */
object ObdParser {

    /** Pesan status/error dari ELM327 yang bukan data. */
    private val ERROR_MARKERS = listOf(
        "UNABLE TO CONNECT", "BUS INIT", "BUS ERROR", "BUS BUSY", "CAN ERROR",
        "DATA ERROR", "FB ERROR", "BUFFER FULL", "LV RESET", "ACT ALERT",
        "STOPPED", "ERROR",
    )

    private val HEX_ONLY = Regex("^[0-9A-F]+$")
    private val CAN_LEN_LINE = Regex("^[0-9A-F]{3}$")
    private val CAN_FRAME_LINE = Regex("^([0-9A-F]):([0-9A-F]*)$")

    /** Pecah respon mentah menjadi baris bersih (tanpa echo, prompt, SEARCHING...). */
    fun cleanLines(raw: String, sentCommand: String = ""): List<String> {
        val echo = sentCommand.replace(" ", "").uppercase()
        return raw.split('\r', '\n')
            .map { it.trim().replace(">", "") }
            .filter { it.isNotEmpty() }
            .filterNot { it.replace(" ", "").uppercase() == echo && echo.isNotEmpty() }
            .filterNot { it.uppercase().startsWith("SEARCHING") }
            .filterNot { it.uppercase().let { u -> u.startsWith("BUS INIT") && u.endsWith("OK") } }
    }

    /** True jika ECU menjawab "NO DATA" (bukan error komunikasi). */
    fun isNoData(lines: List<String>): Boolean =
        lines.any { it.uppercase().replace(" ", "") == "NODATA" }

    /** Kembalikan keterangan error ELM327 (Bahasa Indonesia) bila ada, atau null. */
    fun errorOf(lines: List<String>): String? {
        if (lines.any { it.trim() == "?" }) return "Perintah tidak dikenali adaptor (?)"
        val err = lines.firstOrNull { line ->
            val u = line.uppercase()
            ERROR_MARKERS.any { u.contains(it) }
        } ?: return null
        return "${translateError(err)} ($err)"
    }

    /** Terjemahan pesan error standar ELM327 ke Bahasa Indonesia. */
    fun translateError(raw: String): String {
        val u = raw.uppercase()
        return when {
            u.contains("UNABLE TO CONNECT") -> "Tidak dapat terhubung ke ECU"
            u.contains("BUS INIT") -> "Inisialisasi jalur komunikasi gagal"
            u.contains("BUS BUSY") -> "Jalur komunikasi sibuk"
            u.contains("CAN ERROR") -> "Gangguan jalur CAN"
            u.contains("BUS ERROR") -> "Gangguan jalur komunikasi"
            u.contains("DATA ERROR") -> "Data dari ECU rusak/tidak valid"
            u.contains("FB ERROR") -> "Gangguan umpan balik jalur komunikasi"
            u.contains("BUFFER FULL") -> "Memori penyangga adaptor penuh"
            u.contains("LV RESET") -> "Tegangan turun, adaptor memulai ulang"
            u.contains("ACT ALERT") -> "Adaptor masuk mode siaga"
            u.contains("STOPPED") -> "Proses dihentikan"
            else -> "Kesalahan komunikasi"
        }
    }

    /**
     * Ubah baris data menjadi daftar pesan (array byte 0..255).
     * - Non-CAN (K-line): setiap baris = satu pesan.
     * - CAN: baris tunggal = satu pesan; multi-frame berbentuk
     *   "014" / "0:4902013147..." / "1:..." digabung jadi satu pesan.
     */
    fun messages(lines: List<String>, isCan: Boolean): List<IntArray> {
        val result = mutableListOf<IntArray>()
        var multiLen = -1
        val multiBuf = StringBuilder()

        fun flushMulti() {
            if (multiLen >= 0) {
                val bytes = hexToBytes(multiBuf.toString())
                if (bytes != null) {
                    result.add(if (bytes.size > multiLen) bytes.copyOfRange(0, multiLen) else bytes)
                }
            }
            multiLen = -1
            multiBuf.setLength(0)
        }

        for (rawLine in lines) {
            val line = rawLine.replace(" ", "").uppercase()
            if (isCan && CAN_LEN_LINE.matches(line)) {
                flushMulti()
                multiLen = line.toInt(16)
                continue
            }
            val frame = CAN_FRAME_LINE.matchEntire(line)
            if (isCan && frame != null) {
                multiBuf.append(frame.groupValues[2])
                continue
            }
            if (!HEX_ONLY.matches(line)) continue
            flushMulti()
            hexToBytes(line)?.let { result.add(it) }
        }
        flushMulti()
        return result
    }

    fun hexToBytes(hex: String): IntArray? {
        val h = hex.replace(" ", "")
        if (h.isEmpty() || h.length % 2 != 0 || !HEX_ONLY.matches(h.uppercase())) return null
        return IntArray(h.length / 2) { i -> h.substring(i * 2, i * 2 + 2).toInt(16) }
    }

    /** Kode protokol dari "ATDPN" (mis. "A5" -> "5", "6" -> "6"). */
    fun protocolNumber(dpnResponse: String): String {
        val p = dpnResponse.trim().uppercase()
        return if (p.length == 2 && p[0] == 'A') p.substring(1) else p
    }

    fun isCanProtocol(protocolNumber: String): Boolean =
        protocolNumber in setOf("6", "7", "8", "9", "A", "B", "C")

    fun protocolName(protocolNumber: String): String = when (protocolNumber) {
        "1" -> "SAE J1850 PWM"
        "2" -> "SAE J1850 VPW"
        "3" -> "ISO 9141-2"
        "4" -> "ISO 14230-4 KWP (inisialisasi 5-baud)"
        "5" -> "ISO 14230-4 KWP (inisialisasi cepat)"
        "6" -> "ISO 15765-4 CAN 11bit 500k"
        "7" -> "ISO 15765-4 CAN 29bit 500k"
        "8" -> "ISO 15765-4 CAN 11bit 250k"
        "9" -> "ISO 15765-4 CAN 29bit 250k"
        "A" -> "SAE J1939 CAN"
        "B", "C" -> "CAN khusus pengguna"
        else -> "Tidak diketahui ($protocolNumber)"
    }
}
