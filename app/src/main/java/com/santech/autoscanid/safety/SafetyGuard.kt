package com.santech.autoscanid.safety

import java.io.IOException

/** Dilempar bila ada perintah yang diblokir demi keamanan mobil. */
class SafetyException(message: String) : IOException(message)

/**
 * PENGAMAN UTAMA APLIKASI.
 *
 * Semua perintah yang dikirim ke adapter ELM327 (dari fitur mana pun, termasuk
 * Terminal) WAJIB lolos pemeriksaan ini di [com.santech.autoscanid.elm.ElmClient].
 *
 * Prinsip: daftar-izin (allowlist), bukan daftar-larangan. Yang diizinkan hanya:
 *  1. Perintah AT yang mengatur adapter (bukan mobil) dan tidak bisa membuat
 *     adapter mengirim data bebas ke mobil (mis. ATWM diblokir).
 *  2. Layanan baca standar SAE J1979 / ISO 15031-5:
 *     01 data live, 02 freeze frame, 03 kode tersimpan, 05 hasil tes sensor O2,
 *     06 hasil monitor, 07 kode pending, 09 info kendaraan (VIN), 0A kode permanen.
 *  3. Layanan 04 (hapus kode) HANYA bila pemanggil memberi izin eksplisit
 *     (pengguna sudah konfirmasi). Layanan ini tidak menulis program ECU, tetapi
 *     menghapus kode, freeze frame, dan status monitor kesiapan.
 *
 * Diblokir total: layanan 08 (kontrol komponen) dan semua layanan pabrikan
 * (0x10 ke atas: sesi diagnosa, reset ECU, security access, tulis data,
 * kontrol I/O/aktuator, rutin, download/upload program, dst).
 */
object SafetyGuard {

    enum class Kind { ALLOWED, NEEDS_CLEAR_PERMISSION, BLOCKED }

    data class Verdict(val kind: Kind, val reason: String = "")

    /** Layanan OBD baca-saja yang diizinkan (byte pertama permintaan). */
    val READ_ONLY_SERVICES: Set<Int> = setOf(0x01, 0x02, 0x03, 0x05, 0x06, 0x07, 0x09, 0x0A)

    const val CLEAR_DTC_SERVICE = 0x04

    private val AT_ALLOWED: List<Regex> = listOf(
        "ATZ", "ATWS", "ATD", "ATI", "AT@1", "ATRV", "ATDP", "ATDPN", "ATPC", "ATFI", "ATSI",
        "ATE[01]", "ATL[01]", "ATS[01]", "ATH[01]", "ATM[01]", "ATAL", "ATNL", "ATCAF[01]",
        "ATAT[012]", "ATST[0-9A-F]{2}", "ATSPA?[0-9A-C]", "ATTPA?[0-9A-C]",
        "ATSH([0-9A-F]{3}|[0-9A-F]{6}|[0-9A-F]{8})", "ATIB(10|96|48)", "ATIIA[0-9A-F]{2}",
        "ATSW[0-9A-F]{2}", "ATKW[01]", "ATCRA([0-9A-FX]{3}|[0-9A-FX]{8})?", "ATSR[0-9A-F]{2}",
    ).map { Regex("^$it$") }

    private val HEX = Regex("^[0-9A-F]+$")

    /** Normalisasi: huruf besar, tanpa spasi. */
    fun normalize(command: String): String = command.uppercase().replace(" ", "").trim()

    fun check(command: String): Verdict {
        val c = normalize(command)
        if (c.isEmpty()) return Verdict(Kind.BLOCKED, "Perintah kosong")

        if (c.startsWith("AT")) {
            return if (AT_ALLOWED.any { it.matches(c) }) Verdict(Kind.ALLOWED)
            else Verdict(Kind.BLOCKED, "Perintah adaptor $c tidak ada di daftar aman")
        }

        if (!HEX.matches(c)) return Verdict(Kind.BLOCKED, "Format perintah tidak valid")
        if (c.length % 2 != 0) return Verdict(Kind.BLOCKED, "Jumlah digit heksadesimal harus genap")
        if (c.length > 14) return Verdict(Kind.BLOCKED, "Perintah terlalu panjang untuk layanan baca standar")

        val service = c.substring(0, 2).toInt(16)
        return when {
            service in READ_ONLY_SERVICES -> Verdict(Kind.ALLOWED)
            service == CLEAR_DTC_SERVICE ->
                if (c.length == 2) Verdict(Kind.NEEDS_CLEAR_PERMISSION, "Hapus kode butuh konfirmasi pengguna")
                else Verdict(Kind.BLOCKED, "Format layanan 04 tidak valid")
            service == 0x08 -> Verdict(Kind.BLOCKED, "Layanan 08 (kontrol komponen) diblokir demi keamanan")
            else -> Verdict(
                Kind.BLOCKED,
                String.format("Layanan 0x%02X bukan layanan baca standar OBD dan diblokir demi keamanan", service),
            )
        }
    }

    /**
     * Lempar [SafetyException] bila perintah tidak boleh dikirim.
     * @param clearPermission true hanya bila pengguna sudah menyetujui hapus kode.
     */
    fun enforce(command: String, clearPermission: Boolean) {
        val v = check(command)
        when (v.kind) {
            Kind.ALLOWED -> Unit
            Kind.NEEDS_CLEAR_PERMISSION -> if (!clearPermission) throw SafetyException(v.reason)
            Kind.BLOCKED -> throw SafetyException("Diblokir: ${v.reason}")
        }
    }
}
