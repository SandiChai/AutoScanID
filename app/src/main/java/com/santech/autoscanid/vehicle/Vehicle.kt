package com.santech.autoscanid.vehicle

/** Merk kendaraan. [toyotaGroup] = memakai profil Toyota (JDM) bila pasar JDM. */
enum class Make(val display: String, val toyotaGroup: Boolean = false) {
    TOYOTA("Toyota", true),
    LEXUS("Lexus", true),
    DAIHATSU("Daihatsu", true),
    MITSUBISHI("Mitsubishi"),
    HONDA("Honda"),
    SUZUKI("Suzuki"),
    NISSAN("Nissan"),
    MAZDA("Mazda"),
    HYUNDAI("Hyundai"),
    KIA("Kia"),
    WULING("Wuling"),
    OTHER("Lainnya");

    companion object {
        /** Merk yang ditampilkan sebagai tombol utama di dashboard. */
        val PRIMARY = listOf(TOYOTA, MITSUBISHI, HONDA, OTHER)
        fun byName(name: String?): Make = entries.firstOrNull { it.name == name } ?: TOYOTA
    }
}

/** Pasar asal kendaraan menentukan protokol yang dicoba lebih dulu. */
enum class Market(val display: String, val description: String) {
    STANDARD("Standar (Indonesia/Global)", "Mobil resmi Indonesia & mobil OBD2/EOBD"),
    JDM("JDM (impor Jepang)", "Mobil impor bekas dari Jepang, protokol bisa non-standar");

    companion object {
        fun byName(name: String?): Market = entries.firstOrNull { it.name == name } ?: STANDARD
    }
}

/** Data kendaraan yang dipilih pengguna (disimpan di perangkat). */
data class VehicleSelection(
    val make: Make = Make.TOYOTA,
    val market: Market = Market.STANDARD,
    val model: String = "",
    val year: String = "",
) {
    val title: String get() = listOf(make.display, model, year).filter { it.isNotBlank() }.joinToString(" ")
}

/** Info yang terbaca langsung dari ECU. */
data class DetectedVehicle(
    val vin: String? = null,
    val vinInfo: VinInfo? = null,
    val ecuName: String? = null,
    val obdStandard: String? = null,
    val protocol: String = "",
) {
    val hasVin: Boolean get() = vin != null
}

object ModelSuggestions {
    val byMake: Map<Make, List<String>> = mapOf(
        Make.TOYOTA to listOf(
            "Avanza", "Veloz", "Kijang Innova", "Innova Zenix", "Fortuner", "Rush", "Agya", "Calya", "Raize",
            "Yaris", "Vios", "Corolla Altis", "Corolla Cross", "Camry", "C-HR", "RAV4", "Harrier 2.4", "Alphard",
            "Vellfire", "Voxy", "NAV1", "Sienta", "Hilux", "Land Cruiser",
        ),
        Make.MITSUBISHI to listOf(
            "Xpander", "Xpander Cross", "Pajero Sport", "Outlander", "Outlander Sport", "Mirage", "Triton",
            "L300", "Lancer", "Delica", "Grandis", "Colt",
        ),
        Make.HONDA to listOf(
            "Brio", "Jazz", "City", "City Hatchback", "Civic", "Accord", "HR-V", "CR-V", "BR-V", "WR-V",
            "Mobilio", "Freed", "Odyssey", "Stream",
        ),
    )
}
