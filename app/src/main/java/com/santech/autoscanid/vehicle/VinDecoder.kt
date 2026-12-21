package com.santech.autoscanid.vehicle

data class VinInfo(
    val vin: String,
    val make: Make?,
    val manufacturer: String,
    val country: String,
    /** Tahun model kandidat yang lolos (OBD2 >= 1996 dan <= tahun ini + 1). */
    val yearCandidates: List<Int>,
    /** Tahun yang paling mungkin, atau null bila kode tahun tidak valid. */
    val modelYear: Int?,
    val checkDigitValid: Boolean?,
    val notes: List<String>,
)

/**
 * Dekoder VIN 17 karakter (ISO 3779 / SAE J853).
 * - WMI (karakter 1–3): pabrikan & negara. Tabel diambil dari daftar WMI umum
 *   (Wikibooks "World Manufacturer Identifier"), termasuk WMI Indonesia.
 * - Karakter 10: kode tahun model. Kode berulang tiap 30 tahun (A = 1980 atau 2010),
 *   jadi dipilih kandidat yang masuk akal untuk mobil ber-OBD (≥ 1996).
 *   Di luar Amerika Utara kode tahun tidak wajib, jadi hasilnya diberi label perkiraan.
 * - Karakter 9: check digit (wajib di Amerika Utara, opsional di negara lain).
 * Model/tipe (karakter 4–8) spesifik pabrikan sehingga tidak ditebak.
 */
object VinDecoder {

    private val WMI_EXACT: Map<String, Pair<Make, String>> = buildMap {
        fun put(make: Make, mfr: String, vararg codes: String) = codes.forEach { put(it, make to mfr) }
        // Indonesia
        put(Make.TOYOTA, "PT Toyota Motor Manufacturing Indonesia / Toyota Astra Motor", "MHF")
        put(Make.DAIHATSU, "PT Astra Daihatsu Motor", "MHK")
        put(Make.HONDA, "PT Honda Prospect Motor (Indonesia)", "MHR")
        put(Make.MITSUBISHI, "PT Mitsubishi Motors Krama Yudha Indonesia", "MK2")
        put(Make.SUZUKI, "PT Suzuki Indomobil (Indonesia)", "MHD", "MHY")
        put(Make.HYUNDAI, "PT Hyundai Motor Manufacturing Indonesia", "MF3")
        put(Make.NISSAN, "PT Nissan Motor Indonesia", "MHB")
        put(Make.WULING, "PT SGMW Motor Indonesia (Wuling)", "MK3")
        // Thailand
        put(Make.TOYOTA, "Toyota Thailand", "MR0", "MR1", "MR2")
        put(Make.HONDA, "Honda Thailand", "MRH", "MLH")
        put(Make.MITSUBISHI, "Mitsubishi Thailand", "ML3", "MMA", "MMB", "MMC", "MMD", "MMT")
        put(Make.SUZUKI, "Suzuki Thailand", "MMS", "MLC")
        put(Make.NISSAN, "Nissan Thailand", "MNT")
        put(Make.MAZDA, "Mazda Thailand", "MM0", "MM6", "MM7", "MM8")
        // Jepang
        put(Make.TOYOTA, "Toyota (Jepang)", "JT1", "JT2", "JT3", "JT4", "JT5", "JTB", "JTD", "JTF", "JTG", "JTK", "JTL", "JTM", "JTN", "JTP")
        put(Make.LEXUS, "Lexus (Jepang)", "JT6", "JT8", "JTH")
        put(Make.HONDA, "Honda (Jepang)", "JHM", "JH1", "JH4")
        put(Make.MITSUBISHI, "Mitsubishi (Jepang)", "JA3", "JA4", "JA7", "JE4", "JMF", "JMY", "JMA", "JMB")
        put(Make.DAIHATSU, "Daihatsu (Jepang)", "JDA", "JD1", "JD2", "JD4")
        put(Make.SUZUKI, "Suzuki (Jepang)", "JS2", "JS3", "JS4")
        put(Make.NISSAN, "Nissan (Jepang)", "JN1", "JN3", "JN6", "JN8")
        put(Make.MAZDA, "Mazda (Jepang)", "JM1", "JM2", "JM0", "JMZ", "JM4", "JM6", "JM7")
        // Lainnya (Amerika, Malaysia, dll.)
        put(Make.TOYOTA, "Toyota (Amerika/lainnya)", "4T1", "4T3", "4T4", "4TA", "5TB", "5TD", "5TE", "5TF", "5YF", "2T1", "2T2", "2T3", "3TM", "3TY", "PN1", "PN2", "RL4", "6T1")
        put(Make.HONDA, "Honda (Amerika/lainnya)", "1HG", "19X", "2HG", "2HJ", "2HK", "3HG", "5FN", "5FP", "5J6", "7FA", "PAD", "PMH", "RLH", "LHG")
        put(Make.MITSUBISHI, "Mitsubishi (Amerika/lainnya)", "4A3", "4A4", "4P3", "6MM", "RLA", "LL6")
        put(Make.HYUNDAI, "Hyundai (Korea)", "KMH", "KM8", "KMF")
        put(Make.KIA, "Kia (Korea)", "KNA", "KNC", "KND", "KNE")
    }

    private val COUNTRY_PREFIX: List<Pair<Regex, String>> = listOf(
        Regex("^J") to "Jepang",
        Regex("^M[F-K]") to "Indonesia",
        Regex("^M[L-R]") to "Thailand",
        Regex("^M[A-E]") to "India",
        Regex("^K[L-R]") to "Korea Selatan",
        Regex("^[HL]") to "Tiongkok",
        Regex("^P[L-R]") to "Malaysia",
        Regex("^P[A-C]") to "Filipina",
        Regex("^R[L-N]") to "Vietnam",
        Regex("^R[F-K]") to "Taiwan",
        Regex("^[145]") to "Amerika Serikat",
        Regex("^2") to "Kanada",
        Regex("^3") to "Meksiko",
        Regex("^[6]") to "Australia",
        Regex("^[S-Z]") to "Eropa",
        Regex("^[89]") to "Amerika Selatan",
    )

    /** Kode tahun karakter ke-10 → tahun pada siklus 1980–2009. */
    private val YEAR_CODES = "ABCDEFGHJKLMNPRSTVWXY123456789"

    private val TRANSLIT: Map<Char, Int> = buildMap {
        "ABCDEFGH".forEachIndexed { i, c -> put(c, i + 1) }
        "JKLMN".forEachIndexed { i, c -> put(c, i + 1) }
        put('P', 7); put('R', 9)
        "STUVWXYZ".forEachIndexed { i, c -> put(c, i + 2) }
        "0123456789".forEach { put(it, it - '0') }
    }
    private val WEIGHTS = intArrayOf(8, 7, 6, 5, 4, 3, 2, 10, 0, 9, 8, 7, 6, 5, 4, 3, 2)

    private val VIN_REGEX = Regex("^[A-HJ-NPR-Z0-9]{17}$")

    fun isValidFormat(vin: String): Boolean = VIN_REGEX.matches(vin)

    fun checkDigitValid(vin: String): Boolean {
        var sum = 0
        for (i in 0 until 17) sum += (TRANSLIT[vin[i]] ?: return false) * WEIGHTS[i]
        val r = sum % 11
        val expected = if (r == 10) 'X' else ('0' + r)
        return vin[8] == expected
    }

    /**
     * @param currentYear tahun sekarang (untuk batas atas tahun model).
     * @param isCan protokol CAN membantu memilih siklus tahun bila dua kandidat lolos.
     */
    fun decode(rawVin: String, currentYear: Int, isCan: Boolean? = null): VinInfo? {
        val vin = rawVin.trim().uppercase()
        if (!isValidFormat(vin)) return null
        val notes = mutableListOf<String>()

        val wmi = vin.substring(0, 3)
        val exact = WMI_EXACT[wmi]
        val country = COUNTRY_PREFIX.firstOrNull { it.first.containsMatchIn(vin) }?.second ?: "Tidak diketahui"
        if (exact == null) notes += "WMI $wmi tidak ada di tabel aplikasi; merk perlu dipilih manual."

        val idx = YEAR_CODES.indexOf(vin[9])
        val candidates = if (idx < 0) emptyList() else listOf(1980 + idx, 2010 + idx)
            .filter { it in 1996..(currentYear + 1) }
        val year = when {
            candidates.isEmpty() -> null
            candidates.size == 1 -> candidates[0]
            isCan == true -> candidates.max()
            isCan == false -> candidates.min()
            else -> candidates.max()
        }
        if (idx < 0) notes += "Karakter ke-10 bukan kode tahun yang valid."
        if (candidates.size > 1) notes += "Kode tahun bisa berarti ${candidates.joinToString(" atau ")}."
        if (!vin.startsWith("1") && !vin.startsWith("4") && !vin.startsWith("5") &&
            !vin.startsWith("2") && !vin.startsWith("3")
        ) {
            notes += "Di luar Amerika Utara kode tahun pada VIN tidak wajib; cocokkan dengan STNK/BPKB."
        }

        val northAmerica = vin[0] in "12345"
        val check = checkDigitValid(vin)
        val checkResult: Boolean? = if (northAmerica) check else if (check) true else null
        if (northAmerica && !check) notes += "Digit pemeriksa VIN tidak cocok — VIN mungkin salah baca."

        return VinInfo(
            vin = vin,
            make = exact?.first,
            manufacturer = exact?.second ?: "WMI $wmi",
            country = country,
            yearCandidates = candidates,
            modelYear = year,
            checkDigitValid = checkResult,
            notes = notes,
        )
    }

    /** Nama standar OBD dari Mode 01 PID 1C (hanya nilai yang umum). */
    fun obdStandardName(value: Int): String = when (value) {
        1 -> "OBD-II (CARB)"
        2 -> "OBD (EPA)"
        3 -> "OBD dan OBD-II"
        4 -> "OBD-I"
        5 -> "Tidak sesuai OBD"
        6 -> "EOBD (Eropa)"
        7 -> "EOBD dan OBD-II"
        10 -> "JOBD (Jepang)"
        11 -> "JOBD dan OBD-II"
        12 -> "JOBD dan EOBD"
        13 -> "JOBD, EOBD, dan OBD-II"
        else -> "Kode standar $value"
    }
}
