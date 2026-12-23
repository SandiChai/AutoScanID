package com.santech.autoscanid.obd

import com.santech.autoscanid.vehicle.Make
import java.util.Locale

data class DtcCode(val code: String, val description: String)

object Dtc {

    /** Ubah 2 byte mentah menjadi kode seperti "P0171". */
    fun decode(a: Int, b: Int): String {
        val letter = "PCBU"[(a shr 6) and 0x03]
        val d1 = (a shr 4) and 0x03
        val d2 = a and 0x0F
        return String.format(Locale.US, "%c%d%X%02X", letter, d1, d2, b)
    }

    /**
     * Ambil semua DTC dari pesan respon Mode 03 / 07 / 0A.
     * @param responseId 0x43 (tersimpan), 0x47 (pending), 0x4A (permanen)
     * @param isCan pada CAN ada byte jumlah kode setelah 0x43; pada K-line tidak ada.
     */
    fun parse(messages: List<IntArray>, responseId: Int, isCan: Boolean): List<String> {
        val codes = LinkedHashSet<String>()
        for (msg in messages) {
            if (msg.isEmpty() || msg[0] != responseId) continue
            val start = if (isCan) 2 else 1
            var i = start
            while (i + 1 < msg.size) {
                val a = msg[i]
                val b = msg[i + 1]
                if (a != 0 || b != 0) codes.add(decode(a, b))
                i += 2
            }
        }
        return codes.toList()
    }

    /**
     * Deskripsi kode. Kode generik SAE (P0xxx, P2xxx, U0xxx...) berlaku untuk semua
     * merk; kode khusus pabrikan (P1xxx, P3xxx) hanya diberi deskripsi bila merk
     * sesuai, karena arti P1xxx berbeda antar merk.
     */
    fun describe(code: String, make: Make = Make.OTHER): String {
        DESCRIPTIONS[code]?.let { return it }
        if (make.toyotaGroup) TOYOTA_SPECIFIC[code]?.let { return it }
        val system = when (code.firstOrNull()) {
            'P' -> "Mesin/transmisi"
            'C' -> "Sasis (ABS/rem/suspensi)"
            'B' -> "Bodi (airbag/AC/kunci pintu)"
            'U' -> "Jaringan komunikasi"
            else -> "Tidak diketahui"
        }
        val manufacturerSpecific = code.length >= 2 && (code[1] == '1' || code[1] == '3')
        return if (manufacturerSpecific) {
            val brand = if (make == Make.OTHER) "" else " ${make.display}"
            "$system — kode khusus pabrikan$brand. Arti kode ini berbeda tiap merk; cek manual servis resmi."
        } else {
            "$system — kode generik SAE, deskripsi belum ada di database aplikasi."
        }
    }

    fun withDescriptions(codes: List<String>, make: Make = Make.OTHER): List<DtcCode> =
        codes.map { DtcCode(it, describe(it, make)) }

    /** Deskripsi kode generik SAE J2012 yang paling relevan untuk mesin 2AZ-FE + transmisi otomatis. */
    private val DESCRIPTIONS: Map<String, String> = mapOf(
        "P0010" to "Rangkaian aktuator noken as \"A\" (VVT/OCV) bank 1",
        "P0011" to "Waktu noken as \"A\" terlalu maju / performa sistem (bank 1)",
        "P0012" to "Waktu noken as \"A\" terlalu mundur (bank 1)",
        "P0016" to "Korelasi posisi kruk as dan noken as (bank 1 sensor A)",
        "P0031" to "Rangkaian pemanas sensor O2/A-F B1S1 rendah",
        "P0032" to "Rangkaian pemanas sensor O2/A-F B1S1 tinggi",
        "P0037" to "Rangkaian pemanas sensor O2 B1S2 rendah",
        "P0038" to "Rangkaian pemanas sensor O2 B1S2 tinggi",
        "P0100" to "Rangkaian sensor aliran udara (MAF)",
        "P0101" to "Sensor MAF rentang/performa tidak normal",
        "P0102" to "Sensor MAF sinyal rendah",
        "P0103" to "Sensor MAF sinyal tinggi",
        "P0110" to "Rangkaian sensor suhu udara masuk (IAT)",
        "P0112" to "Sensor IAT sinyal rendah",
        "P0113" to "Sensor IAT sinyal tinggi",
        "P0115" to "Rangkaian sensor suhu air radiator (ECT)",
        "P0116" to "Sensor ECT rentang/performa tidak normal",
        "P0117" to "Sensor ECT sinyal rendah",
        "P0118" to "Sensor ECT sinyal tinggi",
        "P0120" to "Rangkaian sensor posisi katup gas/pedal \"A\"",
        "P0121" to "Sensor posisi katup gas \"A\" rentang/performa",
        "P0122" to "Sensor posisi katup gas \"A\" sinyal rendah",
        "P0123" to "Sensor posisi katup gas \"A\" sinyal tinggi",
        "P0125" to "Suhu air radiator belum cukup untuk kendali umpan balik sensor",
        "P0128" to "Termostat: suhu air radiator di bawah suhu kerja",
        "P0130" to "Rangkaian sensor O2/A-F B1S1",
        "P0133" to "Sensor O2/A-F B1S1 respon lambat",
        "P0134" to "Sensor O2/A-F B1S1 tidak ada aktivitas",
        "P0136" to "Rangkaian sensor O2 B1S2",
        "P0137" to "Sensor O2 B1S2 tegangan rendah",
        "P0138" to "Sensor O2 B1S2 tegangan tinggi",
        "P0139" to "Sensor O2 B1S2 respon lambat",
        "P0141" to "Rangkaian pemanas sensor O2 B1S2",
        "P0171" to "Campuran terlalu kurus (bank 1)",
        "P0172" to "Campuran terlalu kaya (bank 1)",
        "P0220" to "Rangkaian sensor posisi katup gas/pedal \"B\"",
        "P0222" to "Sensor posisi katup gas \"B\" sinyal rendah",
        "P0223" to "Sensor posisi katup gas \"B\" sinyal tinggi",
        "P0300" to "Salah pengapian acak / beberapa silinder",
        "P0301" to "Salah pengapian silinder 1",
        "P0302" to "Salah pengapian silinder 2",
        "P0303" to "Salah pengapian silinder 3",
        "P0304" to "Salah pengapian silinder 4",
        "P0325" to "Rangkaian sensor knock 1 (bank 1)",
        "P0327" to "Sensor knock 1 sinyal rendah",
        "P0328" to "Sensor knock 1 sinyal tinggi",
        "P0335" to "Rangkaian sensor posisi kruk as \"A\"",
        "P0339" to "Sensor posisi kruk as \"A\" sinyal terputus-putus",
        "P0340" to "Rangkaian sensor posisi noken as \"A\" (bank 1)",
        "P0351" to "Rangkaian coil pengapian \"A\" (silinder 1)",
        "P0352" to "Rangkaian coil pengapian \"B\" (silinder 2)",
        "P0353" to "Rangkaian coil pengapian \"C\" (silinder 3)",
        "P0354" to "Rangkaian coil pengapian \"D\" (silinder 4)",
        "P0420" to "Efisiensi katalis di bawah ambang (bank 1)",
        "P0440" to "Sistem EVAP (uap bensin) malfungsi",
        "P0441" to "Aliran purge EVAP tidak benar",
        "P0442" to "Kebocoran kecil sistem EVAP",
        "P0446" to "Rangkaian kontrol vent EVAP",
        "P0455" to "Kebocoran besar sistem EVAP (cek tutup tangki)",
        "P0456" to "Kebocoran sangat kecil sistem EVAP",
        "P0500" to "Sensor kecepatan kendaraan \"A\"",
        "P0505" to "Sistem kontrol stasioner",
        "P0560" to "Tegangan sistem (aki/charging)",
        "P0562" to "Tegangan sistem rendah",
        "P0563" to "Tegangan sistem tinggi",
        "P0600" to "Link komunikasi serial",
        "P0606" to "Prosesor modul kontrol (ECM)",
        "P0607" to "Performa modul kontrol",
        "P0700" to "Sistem kontrol transmisi (ada kode di ECU transmisi)",
        "P0705" to "Rangkaian sensor posisi tuas transmisi (PRNDL)",
        "P0710" to "Rangkaian sensor suhu oli transmisi \"A\"",
        "P0711" to "Sensor suhu oli transmisi \"A\" rentang/performa",
        "P0715" to "Rangkaian sensor kecepatan masukan/turbin \"A\"",
        "P0720" to "Rangkaian sensor kecepatan keluaran",
        "P0741" to "Kopling konverter torsi: performa / macet tidak mengunci",
        "P0750" to "Solenoid shift \"A\"",
        "P0755" to "Solenoid shift \"B\"",
        "P0760" to "Solenoid shift \"C\"",
        "P0765" to "Solenoid shift \"D\"",
        "P0770" to "Solenoid shift \"E\"",
        "P2102" to "Rangkaian motor aktuator katup gas rendah",
        "P2103" to "Rangkaian motor aktuator katup gas tinggi",
        "P2111" to "Sistem aktuator katup gas macet terbuka",
        "P2112" to "Sistem aktuator katup gas macet tertutup",
        "P2118" to "Arus motor aktuator katup gas rentang/performa",
        "P2119" to "Katup gas elektronik (ETCS) rentang/performa",
        "P2135" to "Korelasi tegangan sensor katup gas/pedal A-B",
        "P2138" to "Korelasi tegangan sensor pedal gas D-E",
        "P2195" to "Sensor O2/A-F B1S1 sinyal macet kurus",
        "P2196" to "Sensor O2/A-F B1S1 sinyal macet kaya",
        "P2238" to "Sensor O2/A-F B1S1 rangkaian kontrol arus positif rendah",
        "P2239" to "Sensor O2/A-F B1S1 rangkaian kontrol arus positif tinggi",
    )

    /** Kode khusus Toyota/Lexus/Daihatsu yang umum (hanya dipakai untuk merk grup Toyota). */
    private val TOYOTA_SPECIFIC: Map<String, String> = mapOf(
        "P1135" to "(Toyota) Rangkaian pemanas sensor A/F B1S1",
        "P1120" to "(Toyota) Rangkaian sensor posisi pedal gas",
        "P1121" to "(Toyota) Sensor posisi pedal gas rentang/performa",
        "P1300" to "(Toyota) Rangkaian igniter/koil no. 1",
        "P1305" to "(Toyota) Rangkaian igniter/koil no. 2",
        "P1310" to "(Toyota) Rangkaian igniter/koil no. 3",
        "P1315" to "(Toyota) Rangkaian igniter/koil no. 4",
        "P1335" to "(Toyota) Sinyal sensor posisi poros engkol hilang saat mesin hidup",
        "P1346" to "(Toyota) Sensor VVT/noken as rentang/performa (bank 1)",
        "P1349" to "(Toyota) Sistem VVT malfungsi (bank 1)",
    )
}

/** Status MIL & monitor kesiapan dari Mode 01 PID 01. */
data class MonitorEntry(val name: String, val available: Boolean, val complete: Boolean)

data class MonitorStatus(
    val milOn: Boolean,
    val dtcCount: Int,
    val compressionIgnition: Boolean,
    val monitors: List<MonitorEntry>,
) {
    companion object {
        private val SPARK_MONITORS = listOf(
            "Katalis", "Katalis berpemanas", "Sistem EVAP", "Udara sekunder",
            "Refrigeran AC", "Sensor O2", "Pemanas sensor O2", "Sistem EGR/VVT",
        )
        private val DIESEL_MONITORS = listOf(
            "Katalis NMHC", "Katalis NOx/SCR", "Sistem EVAP (cadangan)", "Tekanan turbo",
            "Cadangan", "Sensor gas buang", "Filter partikel (DPF)", "Sistem EGR/VVT",
        )

        /** @param d 4 byte data A..D dari respon "41 01 A B C D". */
        fun decode(d: IntArray): MonitorStatus {
            require(d.size >= 4) { "PID 01 butuh 4 byte" }
            val a = d[0]; val b = d[1]; val c = d[2]; val dd = d[3]
            val diesel = b and 0x08 != 0
            val list = mutableListOf<MonitorEntry>()
            // Monitor kontinu (byte B): bit0..2 = tersedia, bit4..6 = belum selesai
            val continuous = listOf("Deteksi salah pengapian", "Sistem bahan bakar", "Komponen")
            for (i in 0 until 3) {
                val avail = b and (1 shl i) != 0
                val incomplete = b and (1 shl (i + 4)) != 0
                list.add(MonitorEntry(continuous[i], avail, avail && !incomplete))
            }
            val names = if (diesel) DIESEL_MONITORS else SPARK_MONITORS
            for (i in 0 until 8) {
                val avail = c and (1 shl i) != 0
                val incomplete = dd and (1 shl i) != 0
                list.add(MonitorEntry(names[i], avail, avail && !incomplete))
            }
            return MonitorStatus(
                milOn = a and 0x80 != 0,
                dtcCount = a and 0x7F,
                compressionIgnition = diesel,
                monitors = list,
            )
        }
    }
}
