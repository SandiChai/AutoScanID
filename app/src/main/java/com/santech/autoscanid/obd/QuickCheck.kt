package com.santech.autoscanid.obd

import java.util.Locale

enum class CheckLevel { OK, INFO, WARN, BAD }

data class CheckResult(val title: String, val level: CheckLevel, val value: String, val detail: String)

/**
 * Analisa cepat dari data live: membandingkan nilai sensor dengan batas umum
 * mesin bensin injeksi (2AZ-FE 2.4 L). Ini panduan awal, bukan pengganti
 * spesifikasi manual servis.
 */
object QuickCheck {

    /** PID yang dibaca untuk analisa cepat. */
    val PIDS = listOf(0x0C, 0x0D, 0x05, 0x0F, 0x06, 0x07, 0x10, 0x11, 0x04, 0x0E)

    private fun f(v: Double, d: Int = 1) = String.format(Locale.US, "%.${d}f", v)

    /** "12.6V" -> 12.6 */
    fun parseVoltage(text: String): Double? =
        Regex("([0-9]+(?:\\.[0-9]+)?)").find(text)?.groupValues?.get(1)?.toDoubleOrNull()

    fun evaluate(v: Map<Int, Double>, batteryVolts: Double?): List<CheckResult> {
        val out = mutableListOf<CheckResult>()
        val rpm = v[0x0C]
        val speed = v[0x0D]
        val coolant = v[0x05]
        val running = rpm != null && rpm > 400
        val warm = coolant != null && coolant >= 75
        val idle = running && rpm!! < 1100 && (speed == null || speed < 1.0)

        // 1. Suhu mesin
        if (coolant != null) {
            out += when {
                coolant > 105 -> CheckResult("Suhu mesin", CheckLevel.BAD, "${f(coolant, 0)} °C",
                    "Terlalu panas! Matikan mesin. Cek air radiator, kipas, tutup radiator, pompa air.")
                coolant > 100 -> CheckResult("Suhu mesin", CheckLevel.WARN, "${f(coolant, 0)} °C",
                    "Agak tinggi. Perhatikan kipas radiator dan level air radiator.")
                coolant >= 75 -> CheckResult("Suhu mesin", CheckLevel.OK, "${f(coolant, 0)} °C",
                    "Suhu kerja normal.")
                running -> CheckResult("Suhu mesin", CheckLevel.INFO, "${f(coolant, 0)} °C",
                    "Mesin belum panas. Tunggu sampai ≥ 80 °C agar analisa koreksi bensin akurat. " +
                        "Jika lama sekali tidak naik (> 15 menit jalan), termostat mungkin macet terbuka.")
                else -> CheckResult("Suhu mesin", CheckLevel.INFO, "${f(coolant, 0)} °C", "Mesin mati.")
            }
        }

        // 2. Tegangan aki / pengisian
        if (batteryVolts != null) {
            out += if (running) when {
                batteryVolts > 15.0 -> CheckResult("Pengisian (alternator)", CheckLevel.BAD, "${f(batteryVolts)} V",
                    "Tegangan terlalu tinggi; regulator alternator mungkin rusak.")
                batteryVolts < 13.2 -> CheckResult("Pengisian (alternator)", CheckLevel.WARN, "${f(batteryVolts)} V",
                    "Pengisian lemah. Cek tali kipas, terminal aki, alternator.")
                else -> CheckResult("Pengisian (alternator)", CheckLevel.OK, "${f(batteryVolts)} V", "Pengisian normal (13,2–14,8 V).")
            } else when {
                batteryVolts < 12.0 -> CheckResult("Aki (mesin mati)", CheckLevel.BAD, "${f(batteryVolts)} V",
                    "Aki lemah/soak. Isi ulang atau ganti.")
                batteryVolts < 12.4 -> CheckResult("Aki (mesin mati)", CheckLevel.WARN, "${f(batteryVolts)} V",
                    "Aki kurang penuh.")
                else -> CheckResult("Aki (mesin mati)", CheckLevel.OK, "${f(batteryVolts)} V", "Kondisi aki baik.")
            }
        }

        // 3. Fuel trim (campuran bensin-udara)
        val stft = v[0x06]
        val ltft = v[0x07]
        if (running && (stft != null || ltft != null)) {
            val total = (stft ?: 0.0) + (ltft ?: 0.0)
            val value = "Jangka pendek ${f(stft ?: 0.0)}% + jangka panjang ${f(ltft ?: 0.0)}% = ${f(total)}%"
            out += when {
                !warm -> CheckResult("Fuel trim", CheckLevel.INFO, value, "Belum valid: tunggu mesin panas.")
                total > 20 -> CheckResult("Fuel trim", CheckLevel.BAD, value,
                    "Campuran sangat KURUS (ECU menambah banyak bensin). Cari kebocoran vakum/selang PCV, " +
                        "MAF kotor, tekanan bensin rendah (pompa/filter).")
                total > 10 -> CheckResult("Fuel trim", CheckLevel.WARN, value,
                    "Cenderung KURUS. Bandingkan saat stasioner dan 2500 rpm: jika hilang di rpm tinggi → kebocoran vakum; " +
                        "jika makin besar di rpm tinggi → suplai bensin/MAF.")
                total < -20 -> CheckResult("Fuel trim", CheckLevel.BAD, value,
                    "Campuran sangat KAYA. Cek injektor bocor, tekanan bensin terlalu tinggi, purge EVAP macet terbuka, filter udara.")
                total < -10 -> CheckResult("Fuel trim", CheckLevel.WARN, value, "Cenderung KAYA. Cek filter udara, injektor, sensor A/F.")
                else -> CheckResult("Fuel trim", CheckLevel.OK, value, "Campuran normal (±10%).")
            }
        }

        // 4. Putaran idle
        if (idle && warm) {
            out += when {
                rpm!! > 1000 -> CheckResult("Putaran idle", CheckLevel.WARN, "${f(rpm, 0)} rpm",
                    "Putaran stasioner tinggi saat mesin panas. Cek kebocoran vakum, katup gas (throttle body), AC/beban listrik.")
                rpm < 550 -> CheckResult("Putaran idle", CheckLevel.WARN, "${f(rpm, 0)} rpm",
                    "Putaran stasioner rendah. Katup gas (throttle body) kotor atau beban berlebih.")
                else -> CheckResult("Putaran idle", CheckLevel.OK, "${f(rpm, 0)} rpm", "Putaran stasioner normal.")
            }
        }

        // 5. MAF saat idle. Batas sengaja lebar karena nilai normal tergantung kapasitas mesin
        //    (manual Toyota: 1ZR-FAE 1,6 L & 2AZ-FE 2,4 L = 1–3 g/s; 3UR-FE 5,7 L = 3,4–6,2 g/s).
        //    Spesifikasi per mesin dipakai di menu Optimalkan Kendaraan.
        val maf = v[0x10]
        if (idle && warm && maf != null) {
            out += when {
                maf < 0.8 -> CheckResult("Sensor MAF (idle)", CheckLevel.WARN, "${f(maf, 2)} g/s",
                    "Sangat rendah untuk mesin bensin (umumnya ≥ 1 g/s saat idle). Kemungkinan MAF kotor/rusak atau ada udara " +
                        "bocor setelah MAF. Bersihkan dengan cairan pembersih MAF (jangan disentuh/disikat).")
                maf > 7.0 -> CheckResult("Sensor MAF (idle)", CheckLevel.WARN, "${f(maf, 2)} g/s",
                    "Lebih tinggi dari perkiraan. Matikan AC/beban lalu ulangi; cek sensor MAF.")
                else -> CheckResult("Sensor MAF (idle)", CheckLevel.OK, "${f(maf, 2)} g/s", "Dalam kisaran wajar (perkiraan).")
            }
        }

        // 6. Beban mesin saat idle
        val load = v[0x04]
        if (idle && warm && load != null && load > 45) {
            out += CheckResult("Beban mesin (idle)", CheckLevel.WARN, "${f(load)} %",
                "Beban saat stasioner tinggi. Bisa karena AC, kebocoran vakum, atau MAF.")
        }

        if (!running) {
            out += CheckResult("Catatan", CheckLevel.INFO, "",
                "Hidupkan mesin dan tunggu panas (≥ 80 °C), lalu jalankan Analisa Cepat lagi saat stasioner.")
        }
        if (out.isEmpty()) out += CheckResult("Data", CheckLevel.INFO, "", "Data tidak cukup untuk dianalisa.")
        return out
    }

    /** Rata-rata beberapa sampel per PID. */
    fun average(samples: List<Map<Int, Double?>>): Map<Int, Double> {
        val sums = HashMap<Int, Double>()
        val counts = HashMap<Int, Int>()
        for (s in samples) for ((k, v) in s) if (v != null) {
            sums[k] = (sums[k] ?: 0.0) + v
            counts[k] = (counts[k] ?: 0) + 1
        }
        return sums.mapValues { (k, sum) -> sum / counts.getValue(k) }
    }
}
