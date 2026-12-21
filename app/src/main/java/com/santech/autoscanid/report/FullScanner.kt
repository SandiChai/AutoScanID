package com.santech.autoscanid.report

import com.santech.autoscanid.elm.ElmTimeoutException
import com.santech.autoscanid.obd.Dtc
import com.santech.autoscanid.obd.FreezeFrame
import com.santech.autoscanid.obd.MonitorStatus
import com.santech.autoscanid.obd.ObdException
import com.santech.autoscanid.obd.ObdParser
import com.santech.autoscanid.obd.ObdService
import com.santech.autoscanid.obd.Pids
import com.santech.autoscanid.obd.QuickCheck
import com.santech.autoscanid.vehicle.DetectedVehicle
import com.santech.autoscanid.vehicle.VehicleSelection

/**
 * "Scan Lengkap": menjalankan semua pembacaan (baca saja) secara berurutan dan
 * mengumpulkan hasilnya untuk laporan. Kegagalan satu langkah (layanan tidak
 * didukung ECU, timeout) dicatat lalu scan berlanjut; hanya koneksi putus yang
 * menghentikan scan.
 */
class FullScanner(private val obd: ObdService) {

    suspend fun run(
        vehicle: VehicleSelection,
        adapter: String,
        profileName: String,
        currentYear: Int,
        cachedDetected: DetectedVehicle? = null,
        progress: (String) -> Unit = {},
    ): ScanData {
        val errors = mutableListOf<String>()

        suspend fun <T> step(label: String, fallback: T, block: suspend () -> T): T {
            progress(label)
            return try {
                block()
            } catch (e: ObdException) {
                errors += "$label: ${e.message}"; fallback
            } catch (e: ElmTimeoutException) {
                errors += "$label: tidak ada respon (timeout)"; fallback
            }
        }

        val detected = cachedDetected ?: step("Membaca identitas kendaraan (VIN)...", null as DetectedVehicle?) {
            obd.readVehicleInfo(currentYear)
        }
        val monitor = step("Membaca status lampu Check Engine...", null as MonitorStatus?) { obd.readMonitorStatus() }
        val stored = step("Membaca kode tersimpan...", emptyList<String>()) { obd.readDtcs(0x03) }
        val pending = step("Membaca kode pending...", emptyList<String>()) { obd.readDtcs(0x07) }
        // Kode permanen umumnya hanya ada di mobil CAN yang lebih baru
        val permanent = if (obd.isCan) step("Membaca kode permanen...", emptyList<String>()) { obd.readDtcs(0x0A) } else emptyList()
        val freeze = step("Membaca Freeze Frame...", null as FreezeFrame?) { obd.readFreezeFrame() }

        progress("Membaca data sensor...")
        val samples = mutableListOf<Map<Int, Double?>>()
        repeat(3) {
            try {
                samples += obd.readValues(QuickCheck.PIDS)
            } catch (e: ObdException) {
                errors += "Data sensor: ${e.message}"
            }
        }
        val avg = QuickCheck.average(samples)
        val voltage = obd.readVoltage()
        val checks = QuickCheck.evaluate(avg, QuickCheck.parseVoltage(voltage))
        val snapshot = QuickCheck.PIDS.mapNotNull { pid ->
            val v = avg[pid] ?: return@mapNotNull null
            val def = Pids.byPid[pid] ?: return@mapNotNull null
            def.name to "${def.format(v)} ${def.unit}"
        }

        val make = vehicle.make
        return ScanData(
            timestamp = System.currentTimeMillis(),
            vehicle = vehicle,
            detected = detected,
            adapter = adapter,
            profileName = profileName,
            protocol = ObdParser.protocolName(obd.protocolNumber),
            voltage = voltage,
            monitor = monitor,
            stored = Dtc.withDescriptions(stored, make),
            pending = Dtc.withDescriptions(pending, make),
            permanent = Dtc.withDescriptions(permanent, make),
            freezeFrame = freeze,
            checks = checks,
            snapshot = snapshot,
            errors = errors,
        )
    }
}
