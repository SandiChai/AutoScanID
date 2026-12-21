package com.santech.autoscanid.optimize

import com.santech.autoscanid.vehicle.Make
import com.santech.autoscanid.vehicle.VehicleSelection
import java.util.Locale

/** Rentang nilai standar (inklusif). */
data class Range(val min: Double, val max: Double) {
    operator fun contains(v: Double): Boolean = v >= min && v <= max
    fun text(unit: String, decimals: Int = 0): String {
        val f = "%.${decimals}f"
        val a = String.format(Locale.US, f, min).replace('.', ',')
        val b = String.format(Locale.US, f, max).replace('.', ',')
        return "$a–$b $unit".trim()
    }
}

/**
 * Spesifikasi acuan per pabrikan/mesin. Nilai diambil dari manual servis resmi
 * (tabel "Data List" / "Normal Condition", prosedur inspeksi pengisian) dan
 * kriteria DTC pabrikan. Manual menyebut nilai ini sebagai REFERENSI — bukan
 * satu-satunya dasar mengganti komponen.
 *
 * null = pabrikan tidak memberi angka umum (tergantung mesin) → item hanya
 * ditampilkan sebagai informasi.
 */
data class SpecSet(
    val id: String,
    val name: String,
    /** Putaran idle mesin panas, tanpa beban listrik/AC (rpm). */
    val idleRpm: Range,
    val idleRpmSource: String,
    /** Beban terhitung saat idle (%). */
    val idleLoad: Range?,
    /** Aliran udara MAF saat idle (g/s). */
    val idleMaf: Range?,
    /** Sudut pengapian saat idle (° sebelum TMA). */
    val idleTiming: Range?,
    val dataListSource: String,
    /** Suhu air radiator setelah mesin panas (°C). */
    val coolantWarm: Range,
    /** Batas fuel trim jangka panjang: di atas [trimWarn] = perlu perhatian, di atas [trimLimit] = di luar standar. */
    val trimWarn: Double,
    val trimLimit: Double,
    val trimSource: String,
    /** Tegangan pengisian saat mesin hidup (V). */
    val charging: Range,
    val chargingSource: String,
    /** Tegangan aki diam (mesin mati) (V). */
    val batteryRest: Range,
    /** Cara memanaskan mesin sebelum pemeriksaan, sesuai prosedur pabrikan. */
    val warmup: String,
)

object Specs {

    private const val TOYOTA_NOTE = "Nilai \"Normal Condition\" adalah referensi pabrikan."

    /** Toyota 2AZ-FE 2,4 L (Harrier ACU30/35, RAV4, Camry, Alphard 2.4). */
    val TOYOTA_2AZFE = SpecSet(
        id = "toyota_2azfe",
        name = "Toyota 2AZ-FE (2,4 L)",
        idleRpm = Range(650.0, 750.0),
        idleRpmSource = "Toyota Repair Manual 2AZ-FE – SFI System, Data List: Engine Spd 650–750 rpm (idle). $TOYOTA_NOTE",
        idleLoad = Range(10.0, 30.0),
        idleMaf = Range(1.0, 3.0),
        idleTiming = Range(0.0, 14.0),
        dataListSource = "Toyota Repair Manual 2AZ-FE – SFI System, Data List (Calc Load 10–30 %, MAF 1–3 g/s, " +
            "Ign Advance BTDC 0–14°, saat idle). $TOYOTA_NOTE",
        coolantWarm = Range(80.0, 100.0),
        trimWarn = 15.0,
        trimLimit = 20.0,
        trimSource = "Toyota Repair Manual 2AZ-FE – Data List: Short FT & Long FT -20 s/d 20 %; " +
            "pemeriksaan DTC: total Short+Long FT antara -20 % dan 20 %.",
        charging = Range(13.2, 14.8),
        chargingSource = "Toyota Repair Manual – Charging System, On-Vehicle Inspection: 13,2–14,8 V (idle s/d 2.000 rpm).",
        batteryRest = Range(12.5, 12.9),
        warmup = "Panaskan mesin sampai suhu air radiator 80–100 °C, lalu biarkan idle dengan AC, lampu, dan beban listrik mati.",
    )

    /** Toyota umum: gabungan Data List beberapa mesin Toyota (1ZR-FAE, 2AZ-FE, 1GR/2GR, 3UR, dll.). */
    val TOYOTA = SpecSet(
        id = "toyota",
        name = "Toyota (umum)",
        idleRpm = Range(580.0, 800.0),
        idleRpmSource = "Gabungan Toyota Repair Manual – Data List (mis. 1ZR-FAE 580–680, 2AZ-FE 650–750, 3UR-FE 650–800 rpm).",
        idleLoad = Range(3.3, 30.0),
        idleMaf = null,
        idleTiming = null,
        dataListSource = "Gabungan Toyota Repair Manual – Data List (Calc Load idle 3,3–30 % tergantung mesin). " +
            "MAF & timing tergantung mesin, hanya ditampilkan sebagai informasi.",
        coolantWarm = Range(80.0, 100.0),
        trimWarn = 15.0,
        trimLimit = 20.0,
        trimSource = "Toyota Repair Manual – Data List: Short/Long FT umumnya -20 s/d 20 % (beberapa mesin -15 s/d 15 %).",
        charging = Range(13.2, 14.8),
        chargingSource = "Toyota Repair Manual – Charging System, On-Vehicle Inspection: 13,2–14,8 V.",
        batteryRest = Range(12.5, 12.9),
        warmup = "Panaskan mesin sampai suhu air radiator 80–100 °C, lalu biarkan idle dengan AC, lampu, dan beban listrik mati.",
    )

    val HONDA = SpecSet(
        id = "honda",
        name = "Honda (umum)",
        idleRpm = Range(670.0, 810.0),
        idleRpmSource = "Honda Service Manual – Idle Speed Inspection (mis. Civic R18Z1 720±50 rpm, CR-V 760±50 rpm, tanpa beban).",
        idleLoad = null,
        idleMaf = null,
        idleTiming = null,
        dataListSource = "Honda tidak memberi angka umum untuk beban/MAF/timing via OBD; nilai ditampilkan sebagai informasi.",
        coolantWarm = Range(80.0, 100.0),
        trimWarn = 10.0,
        trimLimit = 20.0,
        trimSource = "Pedoman umum OBD (Honda tidak mempublikasikan batas fuel trim umum).",
        charging = Range(13.0, 15.1),
        chargingSource = "Honda Service Bulletin Charging System Testing: 13,9–15,1 V di 2.000 rpm (model lama). " +
            "Honda modern mengatur pengisian lewat ECM, tegangan idle bisa lebih rendah (batas bawah 13,0 V dipakai).",
        batteryRest = Range(12.4, 12.9),
        warmup = "Prosedur Honda: tahan 3.000 rpm tanpa beban (P/N) sampai kipas radiator menyala, lalu biarkan idle. " +
            "Lampu, blower, AC, dan audio mati.",
    )

    val MITSUBISHI = SpecSet(
        id = "mitsubishi",
        name = "Mitsubishi (umum)",
        idleRpm = Range(550.0, 850.0),
        idleRpmSource = "Mitsubishi Service Manual – Data List Reference Table (4B11 600–800, 4B12 550–750, " +
            "model lain 650–850 r/min pada suhu 80 °C).",
        idleLoad = null,
        idleMaf = null,
        idleTiming = null,
        dataListSource = "Mitsubishi memakai nilai per mesin; beban/MAF/timing ditampilkan sebagai informasi.",
        coolantWarm = Range(80.0, 100.0),
        trimWarn = 8.0,
        trimLimit = 12.5,
        trimSource = "Mitsubishi Service Manual – kriteria DTC P0171/P0172: long-term fuel trim lebih dari ±12,5 % selama 5 detik.",
        charging = Range(13.4, 14.9),
        chargingSource = "Mitsubishi Service Manual – Charging System: regulated voltage ±14,4 V (13,9–14,9 V pada 20 °C, " +
            "13,4–14,6 V pada 60 °C).",
        batteryRest = Range(12.4, 12.9),
        warmup = "Panaskan mesin sampai suhu air radiator 80–95 °C; lampu, kipas, dan semua aksesori mati; transmisi di P/N.",
    )

    val GENERIC = SpecSet(
        id = "generic",
        name = "Standar umum OBD",
        idleRpm = Range(550.0, 900.0),
        idleRpmSource = "Pedoman umum mesin bensin injeksi (bukan spesifikasi pabrikan).",
        idleLoad = null,
        idleMaf = null,
        idleTiming = null,
        dataListSource = "Tidak ada spesifikasi pabrikan untuk merk ini; nilai ditampilkan sebagai informasi.",
        coolantWarm = Range(80.0, 100.0),
        trimWarn = 10.0,
        trimLimit = 20.0,
        trimSource = "Pedoman umum OBD (bukan spesifikasi pabrikan).",
        charging = Range(13.2, 14.8),
        chargingSource = "Pedoman umum sistem pengisian 12 V.",
        batteryRest = Range(12.4, 12.9),
        warmup = "Panaskan mesin sampai suhu kerja (±80 °C ke atas), lalu biarkan idle dengan AC dan beban listrik mati.",
    )

    private val AZ_MODELS = listOf("harrier 2.4", "rav4 2.4", "camry 2.4", "alphard 2.4", "estima 2.4", "previa 2.4")

    /** Pilih spesifikasi berdasar merk & tipe kendaraan. */
    fun forVehicle(v: VehicleSelection): SpecSet = when {
        v.make.toyotaGroup && AZ_MODELS.any { v.model.lowercase().contains(it) } -> TOYOTA_2AZFE
        v.make == Make.TOYOTA || v.make == Make.LEXUS -> TOYOTA
        v.make == Make.HONDA -> HONDA
        v.make == Make.MITSUBISHI -> MITSUBISHI
        else -> GENERIC
    }
}
