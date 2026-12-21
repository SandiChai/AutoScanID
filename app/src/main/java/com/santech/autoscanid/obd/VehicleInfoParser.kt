package com.santech.autoscanid.obd

/**
 * Parser Mode 09 (info kendaraan).
 * - CAN: satu pesan multi-frame "49 <pid> <jumlah> data..."
 * - K-line/J1850: beberapa pesan "49 <pid> <urutan> 4 byte data", diurutkan
 *   berdasar nomor urut; byte 0x00 adalah pengisi.
 */
object VehicleInfoParser {

    fun asciiPayload(messages: List<IntArray>, pid: Int, isCan: Boolean): String? {
        val relevant = messages.filter { it.size >= 3 && it[0] == 0x49 && it[1] == pid }
        if (relevant.isEmpty()) return null
        val bytes = if (isCan) {
            relevant.first().drop(3)
        } else {
            relevant.sortedBy { it[2] }.flatMap { it.drop(3) }
        }
        val text = bytes.filter { it in 0x20..0x7E }.map { it.toChar() }.joinToString("").trim()
        return text.ifEmpty { null }
    }

    /** VIN 17 karakter, atau null bila tidak ada/format salah. */
    fun parseVin(messages: List<IntArray>, isCan: Boolean): String? {
        val raw = asciiPayload(messages, 0x02, isCan) ?: return null
        val cleaned = raw.uppercase().filter { it.isLetterOrDigit() }
        if (cleaned.length < 17) return null
        val vin = cleaned.takeLast(17)
        return if (Regex("^[A-HJ-NPR-Z0-9]{17}$").matches(vin)) vin else null
    }

    fun parseEcuName(messages: List<IntArray>, isCan: Boolean): String? =
        asciiPayload(messages, 0x0A, isCan)?.replace(Regex("\\s+"), " ")

    /** Mode 01 PID 1C (standar OBD) → nilai byte A. */
    fun parseObdStandard(messages: List<IntArray>): Int? =
        messages.firstOrNull { it.size >= 3 && it[0] == 0x41 && it[1] == 0x1C }?.get(2)
}
