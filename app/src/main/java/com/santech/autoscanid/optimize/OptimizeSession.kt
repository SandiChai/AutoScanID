package com.santech.autoscanid.optimize

import com.santech.autoscanid.elm.ElmTimeoutException
import com.santech.autoscanid.obd.NoDataException
import com.santech.autoscanid.obd.ObdException
import com.santech.autoscanid.obd.ObdService
import com.santech.autoscanid.obd.Pids
import com.santech.autoscanid.obd.QuickCheck
import com.santech.autoscanid.vehicle.VehicleSelection
import kotlinx.coroutines.delay

/**
 * Satu sesi "Optimalkan Kendaraan": pindai → analisa AI → optimasi langkah demi langkah → verifikasi.
 * Hanya memakai layanan baca OBD, kecuali [clearCodesAfterRepair] (layanan 04) yang dipanggil
 * setelah pengguna konfirmasi dan ditolak ObdService bila mesin hidup.
 */
class OptimizeSession(
    private val obd: ObdService,
    val vehicle: VehicleSelection,
    private val stepDelayMs: Long = 150,
) {
    val spec: SpecSet = Specs.forVehicle(vehicle)
    val snapshot = Snapshot()
    var items: List<OptItem> = Optimizer.plan.map { OptItem(it.first, it.second) }
        private set
    var report: AiReport = AiAdvisor.analyze(items, snapshot, spec, vehicle.make)
        private set
    var test2500: Test2500Result? = null
        private set
    var codesCleared = false
        private set
    private var distanceAtClear: Double? = null

    private val sampleCount = 5

    // ------------------------------------------------------------------ baca data

    private suspend fun read(needs: Set<Need>, fresh: Boolean) {
        if (fresh) needs.forEach { snapshot.clear(it) }
        val supported = obd.supportedPids
        val sampled = needs.filter { it.sampled && it.pid != null && !snapshot.has(it) && it !in snapshot.unsupported }
        val single = needs.filter { !it.sampled && it.pid != null && !snapshot.has(it) && it !in snapshot.unsupported }

        fun usable(n: Need): Boolean {
            if (supported.isEmpty() || n.pid in supported) return true
            if (n == Need.LAMBDA && 0x24 in supported) return true
            snapshot.unsupported += n
            return false
        }

        suspend fun readPid(n: Need): Double? {
            val pid = if (n == Need.LAMBDA && supported.isNotEmpty() && 0x34 !in supported) 0x24 else n.pid!!
            val def = Pids.byPid[pid] ?: return null
            return try {
                obd.readPid(def)
            } catch (e: ObdException) { null } catch (e: ElmTimeoutException) { null }
        }

        val sampledUsable = sampled.filter { usable(it) }
        repeat(if (sampledUsable.isEmpty()) 0 else sampleCount) {
            for (n in sampledUsable) readPid(n)?.let { snapshot.add(n, it) }
        }
        for (n in single.filter { usable(it) }) readPid(n)?.let { snapshot.add(n, it) }

        if (Need.FUEL_SYS in needs && (fresh || snapshot.fuelSys == null) && Need.FUEL_SYS !in snapshot.unsupported) {
            if (supported.isNotEmpty() && 0x03 !in supported) snapshot.unsupported += Need.FUEL_SYS
            else snapshot.fuelSys = try { obd.readFuelSystemStatus() } catch (e: ObdException) { null }
        }
        if (Need.VOLTAGE in needs && (fresh || snapshot.voltage == null)) {
            snapshot.voltage = QuickCheck.parseVoltage(obd.readVoltage())
        }
        if (Need.MONITOR in needs && (fresh || snapshot.monitor == null)) {
            snapshot.monitor = try { obd.readMonitorStatus() } catch (e: ObdException) { null }
        }
        if (Need.DTC in needs && (fresh || snapshot.stored == null)) {
            snapshot.stored = try { obd.readDtcs(0x03) } catch (e: ObdException) { emptyList() }
            snapshot.pending = try { obd.readDtcs(0x07) } catch (e: ObdException) { emptyList() }
        }
    }

    private fun refreshReport() {
        report = AiAdvisor.analyze(items, snapshot, spec, vehicle.make, test2500)
        items = AiAdvisor.annotate(items.map { it.copy(aiNote = "", confidence = "") }, report)
    }

    private fun replace(item: OptItem) {
        items = items.map { if (it.id == item.id) item else it }
    }

    // ------------------------------------------------------------------ pindai

    /** Pindai semua item berurutan. [onUpdate] dipanggil tiap kali status item berubah. */
    suspend fun scan(onUpdate: (List<OptItem>, String) -> Unit) {
        items = Optimizer.plan.map { OptItem(it.first, it.second) }
        codesCleared = false
        test2500 = null
        onUpdate(items, "Memulai pemindaian...")
        for ((id, title) in Optimizer.plan) {
            replace(items.first { it.id == id }.copy(state = OptState.SCANNING))
            onUpdate(items, "Memindai: $title")
            read(Optimizer.needs(id), fresh = false)
            val evaluated = Optimizer.evaluate(id, snapshot, spec, vehicle.make)
            if (id == Optimizer.DTC) {
                val children = Optimizer.dtcItems(snapshot, vehicle.make)
                val idx = items.indexOfFirst { it.id == id }
                items = if (children.isEmpty()) items.map { if (it.id == id) evaluated else it }
                else items.take(idx) + children + items.drop(idx + 1)
            } else {
                replace(evaluated)
            }
            onUpdate(items, "Memindai: $title")
            if (stepDelayMs > 0) delay(stepDelayMs)
        }
        refreshReport()
        onUpdate(items, "Analisa AI selesai")
    }

    // ------------------------------------------------------------------ verifikasi

    /** Baca ulang data satu item dan evaluasi lagi. */
    suspend fun verify(id: String): OptItem {
        val old = items.firstOrNull { it.id == id } ?: return OptItem(id, id)
        read(Optimizer.needs(id), fresh = true)
        val new = if (id.startsWith("dtc:")) {
            Optimizer.verifyDtc(old, snapshot, vehicle.make, codesCleared, distanceAtClear)
        } else {
            Optimizer.mergeVerified(old, Optimizer.evaluate(id, snapshot, spec, vehicle.make))
        }
        replace(new)
        // Item MIL ikut diperbarui karena bergantung pada kode
        if (id.startsWith("dtc:") && items.any { it.id == Optimizer.MIL }) {
            replace(Optimizer.mergeVerified(items.first { it.id == Optimizer.MIL },
                Optimizer.evaluate(Optimizer.MIL, snapshot, spec, vehicle.make)))
        }
        refreshReport()
        return items.first { it.id == id }
    }

    suspend fun verifyAll(onUpdate: (List<OptItem>, String) -> Unit) {
        for (item in items.filter { !it.state.green && it.state.counted }) {
            onUpdate(items, "Verifikasi: ${item.title}")
            verify(item.id)
            onUpdate(items, "Verifikasi: ${item.title}")
        }
        onUpdate(items, "Verifikasi selesai")
    }

    /**
     * Hapus kode setelah perbaikan (pengguna sudah konfirmasi). Kode lalu menunggu uji jalan
     * sebelum bisa hijau — menghapus kode saja tidak dianggap "dioptimalkan".
     */
    suspend fun clearCodesAfterRepair(): Boolean {
        val ok = obd.clearDtcs()
        if (!ok) return false
        codesCleared = true
        distanceAtClear = try {
            obd.readPid(Pids.byPid.getValue(0x31))
        } catch (e: ObdException) { null } catch (e: NoDataException) { null }
        items = items.map {
            if (it.dtc != null && !it.state.green) it.copy(
                state = OptState.VERIFY_DRIVE,
                finding = "Kode dihapus. Uji jalan diperlukan untuk membuktikan perbaikan.",
                steps = listOf(
                    "Kendarai normal 15–30 menit: campuran jalan kota dan jalan stabil 60–90 km/jam.",
                    "Lalu tekan Verifikasi. Item akan hijau bila kode tidak muncul lagi.",
                ),
            ) else it
        }
        snapshot.clear(Need.MONITOR); snapshot.clear(Need.DTC)
        read(setOf(Need.MONITOR, Need.DTC), fresh = true)
        replace(Optimizer.mergeVerified(items.first { it.id == Optimizer.MIL } ,
            Optimizer.evaluate(Optimizer.MIL, snapshot, spec, vehicle.make)))
        refreshReport()
        return true
    }

    // ------------------------------------------------------------------ tes 2500 rpm

    /**
     * Tes 2500 rpm (prosedur bengkel umum): bandingkan fuel trim saat idle dan saat mesin
     * ditahan ±2500 rpm tanpa beban. Pengguna yang menahan pedal gas; aplikasi hanya membaca.
     * @return null bila sampel di 2200–2800 rpm kurang dari 5.
     */
    suspend fun runTest2500(durationMs: Long = 30_000, onProgress: (secondsLeft: Int, rpm: Double?, valid: Int) -> Unit): Test2500Result? {
        val idleTotal = (snapshot.avg(Need.STFT) ?: 0.0) + (snapshot.avg(Need.LTFT) ?: 0.0)
        val rpmDef = Pids.byPid.getValue(0x0C)
        val stDef = Pids.byPid.getValue(0x06)
        val ltDef = Pids.byPid.getValue(0x07)
        val totals = mutableListOf<Double>()
        val start = System.currentTimeMillis()
        while (System.currentTimeMillis() - start < durationMs) {
            val rpm = try { obd.readPid(rpmDef) } catch (e: ObdException) { null }
            if (rpm != null && rpm in 2200.0..2800.0) {
                val st = try { obd.readPid(stDef) } catch (e: ObdException) { null }
                val lt = try { obd.readPid(ltDef) } catch (e: ObdException) { null }
                if (st != null || lt != null) totals += (st ?: 0.0) + (lt ?: 0.0)
            }
            val left = ((durationMs - (System.currentTimeMillis() - start)) / 1000).toInt().coerceAtLeast(0)
            onProgress(left, rpm, totals.size)
            if (totals.size >= 15) break
            delay(200)
        }
        if (totals.size < 5) return null
        val result = Test2500Result(idleTotal, totals.average(), totals.size)
        test2500 = result
        refreshReport()
        return result
    }
}
