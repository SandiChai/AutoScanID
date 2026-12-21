package com.santech.autoscanid.obd

import com.santech.autoscanid.vehicle.Make

/**
 * Identitas software ECU dari Mode 09 (SAE J1979):
 * - PID 04 Calibration ID (CALID): versi kalibrasi/software ECU, 16 karakter ASCII per CALID.
 * - PID 06 Calibration Verification Number (CVN): checksum 4 byte per kalibrasi.
 * Bengkel resmi memakai Calibration ID untuk mengecek apakah ada update software (reprogramming).
 */
data class EcuIdentity(
    val vin: String?,
    val ecuName: String?,
    val calibrationIds: List<String>,
    val cvns: List<String>,
    val protocol: String,
)

/** Jalur update software resmi per merk (aplikasi TIDAK melakukan reprogramming). */
data class UpdatePath(val tool: String, val steps: List<String>, val warnings: List<String>)

object EcuIdentityParser {

    private fun payload(messages: List<IntArray>, pid: Int, isCan: Boolean): List<Int> {
        val relevant = messages.filter { it.size >= 3 && it[0] == 0x49 && it[1] == pid }
        if (relevant.isEmpty()) return emptyList()
        return if (isCan) relevant.first().drop(3) else relevant.sortedBy { it[2] }.flatMap { it.drop(3) }
    }

    /** CALID: tiap 16 byte satu ID; byte 0x00 = pengisi. */
    fun parseCalibrationIds(messages: List<IntArray>, isCan: Boolean): List<String> =
        payload(messages, 0x04, isCan).chunked(16).mapNotNull { chunk ->
            chunk.filter { it in 0x20..0x7E }.map { it.toChar() }.joinToString("").trim().ifEmpty { null }
        }

    /** CVN: tiap 4 byte satu nilai heksadesimal. */
    fun parseCvns(messages: List<IntArray>, isCan: Boolean): List<String> =
        payload(messages, 0x06, isCan).chunked(4).filter { it.size == 4 }
            .map { it.joinToString("") { b -> String.format("%02X", b) } }
            .filter { it != "00000000" }

    fun updatePath(make: Make): UpdatePath = when {
        make.toyotaGroup -> UpdatePath(
            tool = "Toyota Techstream (atau interface J2534 resmi) + Toyota TIS / Calibration Update Wizard",
            steps = listOf(
                "Bawa Calibration ID di atas ke bengkel resmi Toyota/Lexus/Daihatsu.",
                "Teknisi menjalankan Health Check Techstream; Techstream mencari service bulletin di TIS berdasarkan Calibration ID.",
                "Bila ada kalibrasi baru, ECU di-flash dengan Calibration Update Wizard memakai catu daya stabil.",
            ),
            warnings = listOf("Flash calibration hanya untuk kombinasi kendaraan/ECU yang sesuai; ECU memakai pengaman tanda tangan (security signature)."),
        )
        make == Make.HONDA -> UpdatePath(
            tool = "Honda i-HDS + J2534 Rewrite / Honda ECU Reprogramming (DST-i, MVCI, atau Honda Antares Capsule)",
            steps = listOf(
                "Bawa Calibration ID di atas ke bengkel resmi Honda.",
                "Software Honda memeriksa otomatis apakah ada update untuk ECU tersebut.",
                "Setelah update, teknisi melakukan ECM/PCM Idle Learn.",
            ),
            warnings = listOf(
                "Honda: aki 12 V harus terisi penuh; bila update gagal, jangan lepas aki atau mematikan kunci kontak.",
                "Kerusakan modul akibat update tidak tuntas (kunci diputar terlalu cepat, tegangan rendah, kabel lepas) tidak ditanggung garansi.",
            ),
        )
        make == Make.MITSUBISHI -> UpdatePath(
            tool = "Mitsubishi MUT-III SE (alat diagnosa resmi Mitsubishi)",
            steps = listOf(
                "Bawa Calibration ID di atas ke bengkel resmi Mitsubishi.",
                "Teknisi memeriksa update software engine-ECU dengan MUT-III dan service bulletin terkait.",
            ),
            warnings = listOf("Reprogramming hanya dengan alat & file resmi pabrikan."),
        )
        else -> UpdatePath(
            tool = "Alat diagnosa resmi pabrikan atau interface SAE J2534 dengan software resmi",
            steps = listOf("Bawa Calibration ID di atas ke bengkel resmi merk kendaraan Anda."),
            warnings = listOf("Reprogramming hanya dengan alat & file resmi pabrikan."),
        )
    }

    /** Teks untuk dibagikan ke bengkel resmi. */
    fun shareText(vehicle: String, id: EcuIdentity, path: UpdatePath): String = buildString {
        appendLine("*Data ECU — $vehicle*")
        appendLine("VIN: ${id.vin ?: "tidak tersedia dari ECU"}")
        id.ecuName?.let { appendLine("Nama ECU: $it") }
        appendLine("Protokol: ${id.protocol}")
        if (id.calibrationIds.isEmpty()) appendLine("Calibration ID: tidak tersedia dari ECU")
        id.calibrationIds.forEachIndexed { i, c -> appendLine("Calibration ID ${i + 1}: $c") }
        id.cvns.forEachIndexed { i, c -> appendLine("CVN ${i + 1}: $c") }
        appendLine()
        appendLine("Mohon dicek apakah tersedia update software ECU (${path.tool}).")
        append("Dibuat dengan AutoScan ID.")
    }
}
