package com.santech.autoscanid.obd

import java.util.Locale

data class TripEvent(val seconds: Double, val text: String)

/**
 * Perekam data perjalanan: menyimpan baris data live dengan waktu, plus
 * catatan kejadian (lampu Check Engine menyala, kode pending baru).
 * Hasilnya diekspor ke CSV (bisa dibuka di Excel/Google Sheets).
 */
class TripLog(val pids: List<PidDef>, private val startMs: Long) {

    private val rows = ArrayList<String>()
    val events = ArrayList<TripEvent>()

    /** Nilai terakhir per PID, untuk ringkasan & catatan kejadian. */
    val latest = HashMap<Int, Double>()
    var maxSpeed = 0.0
        private set

    val rowCount: Int get() = rows.size

    fun seconds(nowMs: Long): Double = (nowMs - startMs) / 1000.0

    fun addRow(nowMs: Long, values: Map<Int, Double?>) {
        if (rows.size >= MAX_ROWS) rows.removeAt(0)
        val sb = StringBuilder(String.format(Locale.US, "%.1f", seconds(nowMs)))
        for (def in pids) {
            sb.append(',')
            val v = values[def.pid]
            if (v != null) {
                sb.append(String.format(Locale.US, "%.${def.decimals}f", v))
                latest[def.pid] = v
            }
        }
        rows.add(sb.toString())
        values[0x0D]?.let { if (it > maxSpeed) maxSpeed = it }
    }

    fun addEvent(nowMs: Long, text: String) {
        events.add(TripEvent(seconds(nowMs), text))
    }

    /** Deskripsi kondisi saat ini, mis. "62 km/j, 2100 rpm, beban 45%". */
    fun conditionText(): String {
        val parts = mutableListOf<String>()
        latest[0x0D]?.let { parts += String.format(Locale.US, "%.0f km/j", it) }
        latest[0x0C]?.let { parts += String.format(Locale.US, "%.0f rpm", it) }
        latest[0x04]?.let { parts += String.format(Locale.US, "beban %.0f%%", it) }
        latest[0x05]?.let { parts += String.format(Locale.US, "suhu %.0f°C", it) }
        return parts.joinToString(", ")
    }

    fun header(): String = "waktu_detik," + pids.joinToString(",") { csvName(it) }

    fun toCsv(): String = buildString {
        append(header()).append('\n')
        rows.forEach { append(it).append('\n') }
        if (events.isNotEmpty()) {
            append('\n').append("# KEJADIAN\n")
            events.forEach {
                append(String.format(Locale.US, "# %.1f detik: %s\n", it.seconds, it.text.replace('\n', ' ')))
            }
        }
    }

    companion object {
        const val MAX_ROWS = 50_000

        /** PID yang direkam, bila didukung ECU. */
        val PIDS = listOf(0x0D, 0x0C, 0x04, 0x11, 0x05, 0x06, 0x07, 0x10, 0x0E, 0x34, 0x24, 0x14, 0x15, 0x44, 0x0F)

        fun csvName(def: PidDef): String {
            val base = def.name
                .replace(Regex("\\(.*?\\)"), "")
                .trim()
                .lowercase(Locale.ROOT)
                .replace(Regex("[^a-z0-9]+"), "_")
                .trim('_')
            val unit = def.unit
                .replace("°C", "C").replace("%", "pct").replace("/", "_per_").replace("λ", "lambda")
                .replace(Regex("[^A-Za-z0-9_]"), "")
            return if (unit.isEmpty()) base else "${base}_$unit"
        }
    }
}
