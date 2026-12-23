package com.santech.autoscanid.obd

/**
 * Membaca kode kerusakan TANPA alat scan: kode kedip lampu Check Engine (Toyota).
 *
 * Prosedur resmi Toyota (repair manual "DTC check using SST check wire"): hubungkan terminal
 * 13 (TC) dan 4 (CG) soket DLC3 dengan SST 09843-18040 (kawat penghubung), putar kunci kontak ON,
 * lalu baca kedipan lampu Check Engine. Umumnya didukung ECU Toyota JDM/non-AS era DLC3.
 *
 * Arti kode 2 digit di bawah = daftar umum Toyota bensin era DLC3 beserta padanan kode P
 * (dirangkum dari beberapa referensi; arti persis bisa berbeda per mesin, konfirmasi dengan
 * manual servis). Nomor yang sama bisa berbeda arti untuk ABS/airbag — daftar ini hanya untuk MESIN.
 */
data class BlinkCode(val code: Int, val meaning: String, val pCodes: List<String> = emptyList())

object BlinkCodes {

    val ENGINE: List<BlinkCode> = listOf(
        BlinkCode(12, "Sinyal putaran mesin (sensor posisi poros engkol/CKP) tidak terbaca saat starter", listOf("P0335")),
        BlinkCode(13, "Sinyal putaran mesin hilang saat mesin berputar (CKP/CMP)", listOf("P0335", "P1335")),
        BlinkCode(14, "Sinyal pengapian (igniter/koil) — koil no. 1/4", listOf("P1300", "P1315")),
        BlinkCode(15, "Sinyal pengapian (igniter/koil) — koil no. 2/3", listOf("P1305", "P1310")),
        BlinkCode(16, "Sinyal kontrol transmisi otomatis (komunikasi ECU mesin–transmisi)"),
        BlinkCode(18, "Sistem VVT-i (waktu katup / timing)", listOf("P1346")),
        BlinkCode(19, "Sensor posisi pedal gas (ETCS)", listOf("P1120", "P1121")),
        BlinkCode(21, "Sensor oksigen / A-F depan (sinyal atau pemanas)", listOf("P0135")),
        BlinkCode(22, "Sensor suhu air radiator (ECT)", listOf("P0115")),
        BlinkCode(24, "Sensor suhu udara masuk (IAT)", listOf("P0110")),
        BlinkCode(25, "Campuran terlalu kurus (lean)", listOf("P0171")),
        BlinkCode(26, "Campuran terlalu kaya (rich)", listOf("P0172")),
        BlinkCode(27, "Sensor oksigen belakang (setelah katalis)", listOf("P0136")),
        BlinkCode(31, "Sensor aliran udara MAF / tekanan intake MAP", listOf("P0100", "P0105")),
        BlinkCode(33, "Katup kontrol idle (ISC)", listOf("P0505")),
        BlinkCode(39, "Sistem VVT-i (respons/aktuator)"),
        BlinkCode(41, "Sensor posisi throttle (TPS)", listOf("P0120", "P0121")),
        BlinkCode(42, "Sensor kecepatan kendaraan (VSS)", listOf("P0500")),
        BlinkCode(43, "Sinyal starter (normal muncul bila mesin belum pernah distarter)"),
        BlinkCode(47, "Sensor posisi throttle ke-2 (sub-TPS)"),
        BlinkCode(51, "Status saklar (AC/netral/throttle tertutup) saat mode uji"),
        BlinkCode(52, "Sensor knocking (ketukan)", listOf("P0325")),
        BlinkCode(53, "Sinyal kontrol knocking di ECU"),
    )

    fun find(code: Int): BlinkCode? = ENGINE.firstOrNull { it.code == code }

    /**
     * Ubah ketikan pengguna menjadi daftar kode: "25", "2-5", "25, 31", "2 5 / 3 1".
     * Kode "1" (atau kedip cepat terus-menerus) = normal, tidak ada kerusakan.
     */
    fun parse(input: String): List<Int> {
        val out = mutableListOf<Int>()
        for (part in input.split(',', ';', '/', '\n')) {
            val digits = part.filter { it.isDigit() }
            if (digits.isEmpty()) continue
            if (digits.length % 2 == 0) {
                digits.chunked(2).forEach { out += it.toInt() }
            } else if (digits.length == 1) {
                out += digits.toInt()
            }
        }
        return out.distinct()
    }
}
