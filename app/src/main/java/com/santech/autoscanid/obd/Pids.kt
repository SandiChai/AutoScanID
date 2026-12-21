package com.santech.autoscanid.obd

import java.util.Locale

/** Definisi satu PID Mode 01 (data real-time). */
class PidDef(
    val pid: Int,
    val name: String,
    val unit: String,
    /** Jumlah byte data yang dibutuhkan (A, B, C, D). */
    val bytes: Int,
    val decimals: Int,
    val decode: (IntArray) -> Double,
) {
    val command: String get() = String.format(Locale.US, "01%02X", pid)
    fun format(value: Double?): String =
        if (value == null) "--" else String.format(Locale.US, "%.${decimals}f", value)
}

object Pids {

    private fun word(d: IntArray) = d[0] * 256 + d[1]

    /** PID yang umum didukung ECU mesin 2AZ-FE dan mobil OBD2 lain. */
    val all: List<PidDef> = listOf(
        PidDef(0x0C, "Putaran mesin (RPM)", "rpm", 2, 0) { word(it) / 4.0 },
        PidDef(0x0D, "Kecepatan kendaraan", "km/j", 1, 0) { it[0].toDouble() },
        PidDef(0x05, "Suhu air radiator (coolant)", "°C", 1, 0) { it[0] - 40.0 },
        PidDef(0x0F, "Suhu udara masuk (IAT)", "°C", 1, 0) { it[0] - 40.0 },
        PidDef(0x04, "Beban mesin (calculated load)", "%", 1, 1) { it[0] * 100.0 / 255 },
        PidDef(0x11, "Posisi throttle", "%", 1, 1) { it[0] * 100.0 / 255 },
        PidDef(0x0E, "Timing pengapian (advance)", "°", 1, 1) { it[0] / 2.0 - 64 },
        PidDef(0x10, "Aliran udara MAF", "g/s", 2, 2) { word(it) / 100.0 },
        PidDef(0x0B, "Tekanan intake (MAP)", "kPa", 1, 0) { it[0].toDouble() },
        PidDef(0x06, "Fuel trim jangka pendek B1", "%", 1, 1) { it[0] * 100.0 / 128 - 100 },
        PidDef(0x07, "Fuel trim jangka panjang B1", "%", 1, 1) { it[0] * 100.0 / 128 - 100 },
        PidDef(0x14, "Sensor O2 B1S1 (tegangan)", "V", 2, 3) { it[0] / 200.0 },
        PidDef(0x15, "Sensor O2 B1S2 (tegangan)", "V", 2, 3) { it[0] / 200.0 },
        PidDef(0x24, "Sensor O2 S1 wide-range (lambda)", "λ", 4, 3) { word(it) * 2.0 / 65536 },
        PidDef(0x34, "Sensor A/F B1S1 (lambda)", "λ", 4, 3) { word(it) * 2.0 / 65536 },
        PidDef(0x44, "Rasio ekuivalen yang diperintahkan", "λ", 2, 3) { word(it) * 2.0 / 65536 },
        PidDef(0x3C, "Suhu katalis B1S1", "°C", 2, 0) { word(it) / 10.0 - 40 },
        PidDef(0x42, "Tegangan modul kontrol (aki)", "V", 2, 2) { word(it) / 1000.0 },
        PidDef(0x43, "Beban absolut", "%", 2, 1) { word(it) * 100.0 / 255 },
        PidDef(0x45, "Posisi throttle relatif", "%", 1, 1) { it[0] * 100.0 / 255 },
        PidDef(0x47, "Posisi throttle absolut B", "%", 1, 1) { it[0] * 100.0 / 255 },
        PidDef(0x49, "Posisi pedal gas D", "%", 1, 1) { it[0] * 100.0 / 255 },
        PidDef(0x4A, "Posisi pedal gas E", "%", 1, 1) { it[0] * 100.0 / 255 },
        PidDef(0x4C, "Aktuator throttle diperintahkan", "%", 1, 1) { it[0] * 100.0 / 255 },
        PidDef(0x33, "Tekanan barometrik", "kPa", 1, 0) { it[0].toDouble() },
        PidDef(0x46, "Suhu udara luar", "°C", 1, 0) { it[0] - 40.0 },
        PidDef(0x2F, "Level bahan bakar", "%", 1, 1) { it[0] * 100.0 / 255 },
        PidDef(0x1F, "Waktu sejak mesin hidup", "detik", 2, 0) { word(it).toDouble() },
        PidDef(0x21, "Jarak tempuh dengan MIL menyala", "km", 2, 0) { word(it).toDouble() },
        PidDef(0x31, "Jarak sejak kode dihapus", "km", 2, 0) { word(it).toDouble() },
        PidDef(0x5C, "Suhu oli mesin", "°C", 1, 0) { it[0] - 40.0 },
        PidDef(0x62, "Torsi mesin aktual", "%", 1, 0) { it[0] - 125.0 },
        PidDef(0x63, "Torsi referensi mesin", "Nm", 2, 0) { word(it).toDouble() },
    )

    val byPid: Map<Int, PidDef> = all.associateBy { it.pid }

    /** Dipakai bila daftar PID yang didukung tidak bisa dibaca. */
    val FALLBACK = setOf(0x0C, 0x0D, 0x05, 0x0F, 0x04, 0x11, 0x0E)

    /**
     * Decode bitmask PID yang didukung (respon 0100, 0120, 0140, ...).
     * @param base 0x00, 0x20, 0x40, ...
     * @param data 4 byte A..D
     */
    fun decodeSupported(base: Int, data: IntArray): Set<Int> {
        val out = mutableSetOf<Int>()
        for (byteIndex in 0 until minOf(4, data.size)) {
            for (bit in 0 until 8) {
                if (data[byteIndex] and (0x80 shr bit) != 0) {
                    out.add(base + byteIndex * 8 + bit + 1)
                }
            }
        }
        return out
    }

    /**
     * Cari pesan "41 <pid> ..." di daftar pesan dan decode nilainya.
     * Mengembalikan null bila tidak ada/terlalu pendek.
     */
    fun extract(def: PidDef, messages: List<IntArray>): Double? {
        val minBytes = minBytes(def)
        val msg = messages.firstOrNull { it.size >= 2 + minBytes && it[0] == 0x41 && it[1] == def.pid }
            ?: return null
        val data = msg.copyOfRange(2, msg.size)
        return def.decode(data)
    }

    /**
     * Sama seperti [extract] tetapi untuk respon Freeze Frame (Mode 02):
     * "42 <pid> <frame> data...". Bila ECU tidak menyertakan byte frame,
     * data dibaca langsung setelah PID.
     */
    fun extractFreeze(def: PidDef, messages: List<IntArray>): Double? {
        val minBytes = minBytes(def)
        val msg = messages.firstOrNull { it.size >= 2 + minBytes && it[0] == 0x42 && it[1] == def.pid }
            ?: return null
        val offset = if (msg.size >= 3 + minBytes) 3 else 2
        return def.decode(msg.copyOfRange(offset, msg.size))
    }

    private fun minBytes(def: PidDef): Int = when (def.pid) {
        0x14, 0x15 -> 1 // byte B (trim) kadang tidak dipakai
        0x24, 0x34 -> 2 // hanya butuh lambda (A,B)
        else -> def.bytes
    }
}
