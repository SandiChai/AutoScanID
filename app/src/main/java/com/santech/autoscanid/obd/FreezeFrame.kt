package com.santech.autoscanid.obd

data class FreezeItem(val name: String, val value: String, val unit: String)

/**
 * Freeze Frame = "foto" kondisi mesin yang disimpan ECU tepat saat kode
 * kerusakan pertama kali tercatat (kecepatan, RPM, beban, suhu, fuel trim...).
 */
data class FreezeFrame(
    val dtc: String?,
    val items: List<FreezeItem>,
    val note: String = "",
) {
    /** Nilai mentah kecepatan bila ada, untuk ringkasan. */
    fun valueOf(name: String): String? = items.firstOrNull { it.name == name }?.value
}

object FreezeFrames {

    /** PID yang dicoba dibaca dari freeze frame, urut sesuai kepentingan. */
    val PIDS: List<Int> = listOf(
        0x0D, 0x0C, 0x04, 0x05, 0x06, 0x07, 0x11, 0x10, 0x0B, 0x0E, 0x0F, 0x44, 0x42, 0x1F,
    )

    /** "42 02 00 A B" -> kode yang memicu freeze frame, atau null bila 0000. */
    fun parseDtc(messages: List<IntArray>): String? {
        val msg = messages.firstOrNull { it.size >= 4 && it[0] == 0x42 && it[1] == 0x02 } ?: return null
        val offset = if (msg.size >= 5) 3 else 2
        val a = msg[offset]
        val b = msg[offset + 1]
        return if (a == 0 && b == 0) null else Dtc.decode(a, b)
    }

    /** "42 00 00 A B C D" -> PID yang tersedia di freeze frame. */
    fun parseSupported(messages: List<IntArray>): Set<Int>? {
        val msg = messages.firstOrNull { it.size >= 6 && it[0] == 0x42 && it[1] == 0x00 } ?: return null
        val offset = if (msg.size >= 7) 3 else 2
        return Pids.decodeSupported(0x00, msg.copyOfRange(offset, offset + 4))
    }

    /** PID 03: status sistem bahan bakar (byte A). */
    fun fuelSystemStatus(a: Int): String = when (a) {
        0 -> "Tidak ada data"
        1 -> "Tanpa umpan balik sensor (mesin belum panas)"
        2 -> "Dengan umpan balik sensor O2/A-F (normal)"
        4 -> "Tanpa umpan balik sensor (beban tinggi / perlambatan)"
        8 -> "Tanpa umpan balik sensor (ada kerusakan sistem)"
        16 -> "Dengan umpan balik, tetapi ada kerusakan sensor"
        else -> "Kode $a"
    }

    fun parseFuelStatus(messages: List<IntArray>): String? {
        val msg = messages.firstOrNull { it.size >= 3 && it[0] == 0x42 && it[1] == 0x03 } ?: return null
        val offset = if (msg.size >= 4) 3 else 2
        return fuelSystemStatus(msg[offset])
    }
}
