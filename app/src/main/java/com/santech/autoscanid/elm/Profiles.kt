package com.santech.autoscanid.elm

import com.santech.autoscanid.vehicle.Make
import com.santech.autoscanid.vehicle.Market

/**
 * Profil inisialisasi ELM327.
 *
 * Mobil Toyota pasar Jepang (JDM) seperti Harrier ACU30/ACU35 2008 umumnya
 * memakai K-line (ISO 14230 / KWP) dengan kecepatan 9600 baud (bukan 10400
 * seperti standar OBD2) dan alamat ECU mesin 0x13. Karena itu adapter harus
 * diberi perintah AT khusus sebelum bisa "ngobrol" dengan ECU.
 *
 * String inisialisasi di bawah dikumpulkan dari komunitas pengguna ELM327
 * (Torque Pro "Very Advanced ELM327" untuk Toyota JDM). Aplikasi akan mencoba
 * profil satu per satu sampai ada yang direspon ECU.
 */
data class ElmProfile(
    val id: String,
    val name: String,
    val description: String,
    val commands: List<String>,
    /** Timeout untuk permintaan pertama (init K-line 5-baud bisa beberapa detik). */
    val firstRequestTimeoutMs: Long = 15_000,
)

object Profiles {

    val HARRIER_JDM = ElmProfile(
        id = "toyota_jdm_harrier",
        name = "Toyota JDM (KWP 9600, ECU 13) – Harrier/Nadia",
        description = "Profil utama untuk Harrier JDM 2003-2013 (ACU30/ACU35/MCU3x).",
        commands = listOf("ATIB96", "ATIIA13", "ATSH8213F1", "ATSPA5", "ATSW00"),
    )

    val JDM_KWP_SLOW = ElmProfile(
        id = "toyota_jdm_kwp_slow",
        name = "Toyota JDM KWP inisialisasi lambat (9600, ECU 13)",
        description = "Alternatif bila inisialisasi cepat gagal (dipakai di banyak Toyota JDM VVT-i).",
        commands = listOf("ATIB96", "ATIIA13", "ATSH8213F0", "ATSP4"),
    )

    val JDM_COMMON = ElmProfile(
        id = "toyota_jdm_common",
        name = "Toyota JDM Common (KWP 10400, ECU 13)",
        description = "Untuk Toyota JDM yang memakai baud standar 10400.",
        commands = listOf("ATIB10", "ATIIA13", "ATSH8013F1", "ATSPA4", "ATSW00"),
    )

    val JDM_ISO9141 = ElmProfile(
        id = "toyota_jdm_iso9141",
        name = "Toyota JDM ISO 9141",
        description = "Untuk ECU Toyota JDM lama berbasis ISO 9141.",
        commands = listOf("ATSP3", "ATAL", "ATIIA33", "ATIB10", "ATSH686AF1", "ATST32", "ATSW00"),
    )

    val AUTO = ElmProfile(
        id = "obd2_auto",
        name = "OBD2/EOBD standar (deteksi otomatis)",
        description = "Untuk semua merk yang mengikuti OBD2/EOBD (CAN, KWP 10400, ISO 9141, J1850).",
        commands = listOf("ATSP0"),
        firstRequestTimeoutMs = 20_000,
    )

    /**
     * String komunitas untuk Mitsubishi (pada dasarnya OBD otomatis + pesan panjang).
     * Catatan: protokol MUT lama (± 1995–2003, 15625 baud) tidak didukung chip ELM327.
     */
    val MITSUBISHI = ElmProfile(
        id = "mitsubishi",
        name = "Mitsubishi (ATSP0 + ATAL)",
        description = "Alternatif untuk Mitsubishi; MUT lama (± 1995–2003) tidak didukung ELM327.",
        commands = listOf("ATSP0", "ATAL", "ATIB10"),
        firstRequestTimeoutMs = 20_000,
    )

    val all: List<ElmProfile> = listOf(AUTO, HARRIER_JDM, JDM_KWP_SLOW, JDM_COMMON, JDM_ISO9141, MITSUBISHI)

    private val TOYOTA_JDM = listOf(HARRIER_JDM, JDM_KWP_SLOW, JDM_COMMON, JDM_ISO9141)

    /**
     * Urutan profil yang dicoba berdasarkan merk & pasar.
     * @param forcedId bila pengguna memilih profil manual di pengaturan lanjutan.
     */
    fun orderFor(make: Make, market: Market, forcedId: String? = null): List<ElmProfile> {
        val base = when {
            make.toyotaGroup && market == Market.JDM -> TOYOTA_JDM + AUTO
            make.toyotaGroup -> listOf(AUTO) + TOYOTA_JDM
            make == Make.MITSUBISHI && market == Market.JDM -> listOf(MITSUBISHI, AUTO)
            make == Make.MITSUBISHI -> listOf(AUTO, MITSUBISHI)
            else -> listOf(AUTO)
        }
        val forced = forcedId?.let { id -> all.firstOrNull { it.id == id } } ?: return base
        return listOf(forced) + base.filter { it.id != forced.id }
    }

    fun byId(id: String): ElmProfile = all.firstOrNull { it.id == id } ?: HARRIER_JDM

    /** Urutan percobaan: profil pilihan dulu, lalu sisanya. */
    fun tryOrder(firstId: String): List<ElmProfile> {
        val first = byId(firstId)
        return listOf(first) + all.filter { it.id != first.id }
    }

    /** Perintah dasar sebelum profil: reset, matikan echo/linefeed/spasi/header. */
    val BASE_INIT = listOf("ATE0", "ATL0", "ATS0", "ATH0", "ATAT1")
}
