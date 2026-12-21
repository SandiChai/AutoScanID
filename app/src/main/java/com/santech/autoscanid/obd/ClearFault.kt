package com.santech.autoscanid.obd

import com.santech.autoscanid.elm.ElmTimeoutException
import com.santech.autoscanid.vehicle.Make
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class ClearCheck(val title: String, val ok: Boolean, val detail: String, val blocking: Boolean)

/** Cadangan data sebelum kode dihapus (Freeze Frame & monitor ikut hilang saat dihapus). */
data class ClearBackup(
    val time: Long,
    val stored: List<DtcCode>,
    val pending: List<DtcCode>,
    val permanent: List<DtcCode>,
    val freeze: FreezeFrame?,
    val monitor: MonitorStatus?,
)

data class ClearResult(
    val success: Boolean,
    val afterStored: List<String>,
    val afterPending: List<String>,
    val afterPermanent: List<String>,
    val milOn: Boolean?,
    val incompleteMonitors: List<String>,
    val messages: List<String>,
)

/**
 * Clear Fault terpandu: 1) baca & cadangkan, 2) cek syarat, 3) hapus (Mode 04, setelah
 * konfirmasi), 4) verifikasi. Hanya ECU mesin/powertrain lewat OBD standar.
 */
class ClearFaultFlow(private val obd: ObdService, private val make: Make) {

    suspend fun backup(): ClearBackup {
        val stored = safe { obd.readDtcs(0x03) } ?: emptyList()
        val pending = safe { obd.readDtcs(0x07) } ?: emptyList()
        val permanent = if (obd.isCan) safe { obd.readDtcs(0x0A) } ?: emptyList() else emptyList()
        val freeze = if (stored.isNotEmpty() || pending.isNotEmpty()) safe { obd.readFreezeFrame() } else null
        val monitor = safe { obd.readMonitorStatus() }
        return ClearBackup(
            System.currentTimeMillis(),
            Dtc.withDescriptions(stored, make), Dtc.withDescriptions(pending, make), Dtc.withDescriptions(permanent, make),
            freeze, monitor,
        )
    }

    suspend fun preChecks(): List<ClearCheck> {
        val rpm = safe { obd.readPid(Pids.byPid.getValue(0x0C)) }
        val volt = com.santech.autoscanid.obd.QuickCheck.parseVoltage(obd.readVoltage())
        val comm = safe { obd.readMonitorStatus() } != null || safe { obd.readDtcs(0x03) } != null
        return listOf(
            ClearCheck(
                "Mesin mati, kunci kontak ON",
                rpm == null || rpm == 0.0,
                if (rpm != null && rpm > 0) "Mesin masih hidup (${rpm.toInt()} rpm). Matikan mesin, biarkan kunci kontak ON." else "OK",
                blocking = true,
            ),
            ClearCheck(
                "Komunikasi dengan ECU",
                comm,
                if (comm) "OK" else "ECU tidak menjawab. Pastikan kunci kontak ON.",
                blocking = true,
            ),
            ClearCheck(
                "Tegangan aki cukup",
                volt == null || volt >= 11.5,
                if (volt != null && volt < 11.5) "Tegangan ${volt} V rendah — isi aki dulu agar komunikasi stabil." else "OK${volt?.let { " ($it V)" } ?: ""}",
                blocking = false,
            ),
        )
    }

    /** Panggil hanya setelah pengguna konfirmasi. ObdService tetap menolak bila mesin hidup. */
    suspend fun clearAndVerify(before: ClearBackup): ClearResult {
        val ok = obd.clearDtcs()
        val stored = safe { obd.readDtcs(0x03) } ?: emptyList()
        val pending = safe { obd.readDtcs(0x07) } ?: emptyList()
        val permanent = if (obd.isCan) safe { obd.readDtcs(0x0A) } ?: emptyList() else emptyList()
        val monitor = safe { obd.readMonitorStatus() }
        val msgs = mutableListOf<String>()
        if (!ok) msgs += "ECU tidak mengonfirmasi perintah hapus. Coba lagi dengan mesin mati dan kunci kontak ON."
        if (ok && stored.isEmpty() && pending.isEmpty()) msgs += "Semua kode tersimpan & pending berhasil dihapus."
        if (stored.isNotEmpty() || pending.isNotEmpty()) {
            msgs += "Kode ${(stored + pending).distinct().joinToString()} langsung muncul lagi: kerusakannya masih aktif dan perlu diperbaiki."
        }
        if (permanent.isNotEmpty()) {
            msgs += "Kode permanen ${permanent.joinToString()} tidak bisa dihapus alat scan (sesuai standar OBD). ECU menghapusnya " +
                "sendiri setelah memastikan perbaikan berhasil selama beberapa siklus berkendara."
        }
        monitor?.let { m ->
            if (m.milOn) msgs += "Lampu Check Engine masih menyala."
            else if (before.monitor?.milOn == true) msgs += "Lampu Check Engine sudah mati."
        }
        val incomplete = monitor?.monitors?.filter { it.available && !it.complete }?.map { it.name } ?: emptyList()
        if (incomplete.isNotEmpty()) {
            msgs += "Monitor kesiapan direset (${incomplete.joinToString()}). Kendarai normal beberapa hari sebelum uji emisi."
        }
        msgs += "Program & setelan ECU tidak berubah — hanya kode, Freeze Frame, dan status monitor yang dihapus."
        return ClearResult(ok, stored, pending, permanent, monitor?.milOn, incomplete, msgs)
    }

    fun backupText(vehicle: String, b: ClearBackup): String = textOf(vehicle, b)

    companion object {
        fun textOf(vehicle: String, b: ClearBackup): String = buildString {
            val t = SimpleDateFormat("dd-MM-yyyy HH:mm", Locale.forLanguageTag("id-ID")).format(Date(b.time))
            appendLine("CADANGAN KODE SEBELUM CLEAR FAULT — $vehicle")
            appendLine("Waktu: $t")
            appendLine("Lampu Check Engine: ${b.monitor?.let { if (it.milOn) "MENYALA" else "mati" } ?: "tidak terbaca"}")
            fun list(title: String, l: List<DtcCode>) {
                appendLine("$title (${l.size}):")
                if (l.isEmpty()) appendLine("  -")
                l.forEach { appendLine("  ${it.code}  ${it.description}") }
            }
            list("Kode stored", b.stored)
            list("Kode pending", b.pending)
            list("Kode permanen", b.permanent)
            b.freeze?.let { ff ->
                if (ff.dtc != null) {
                    appendLine("Freeze Frame (kode ${ff.dtc}):")
                    ff.items.forEach { appendLine("  ${it.name}: ${it.value} ${it.unit}".trimEnd()) }
                }
            }
            append("Dibuat dengan AutoScan ID.")
        }
    }

    private suspend fun <T> safe(block: suspend () -> T): T? = try {
        block()
    } catch (e: java.io.IOException) { null }
}
