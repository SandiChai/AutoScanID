package com.santech.autoscanid.obd

import com.santech.autoscanid.elm.ElmClient
import com.santech.autoscanid.elm.ElmTimeoutException
import com.santech.autoscanid.elm.ElmProfile
import com.santech.autoscanid.elm.Profiles
import com.santech.autoscanid.vehicle.DetectedVehicle
import com.santech.autoscanid.vehicle.Make
import com.santech.autoscanid.vehicle.VinDecoder
import kotlinx.coroutines.delay
import java.io.IOException

class ObdException(message: String) : IOException(message)
class NoDataException : IOException("Tidak ada data dari ECU")
class EngineRunningException : IOException("Mesin masih hidup. Matikan mesin (kunci kontak tetap ON) sebelum menghapus kode.")

data class InitResult(
    val ok: Boolean,
    val profile: ElmProfile,
    val message: String,
    val adapterVersion: String = "",
    val protocol: String = "",
    val voltage: String = "",
)

data class HealthReport(
    val timestamp: Long,
    val profileName: String,
    val protocol: String,
    val voltage: String,
    val monitor: MonitorStatus?,
    val stored: List<DtcCode>,
    val pending: List<DtcCode>,
    val notes: List<String>,
)

/**
 * Lapisan OBD di atas ElmClient: inisialisasi profil, baca DTC, hapus DTC,
 * baca PID. Tidak bergantung pada Android.
 */
class ObdService(private val elm: ElmClient) {

    var isCan: Boolean = false
        private set
    var protocolNumber: String = ""
        private set
    var profile: ElmProfile = Profiles.HARRIER_JDM
        private set
    var supportedPids: Set<Int> = emptySet()
        private set

    /** Merk kendaraan (untuk deskripsi kode khusus pabrikan). */
    var make: Make = Make.OTHER

    /** Reset adapter, kirim perintah profil, lalu tes dengan "0100". */
    /**
     * Cek apakah adaptor benar-benar ELM327 yang membalas perintah (sebelum mencoba profil ECU).
     * Clone murah kadang butuh "dibangunkan" dengan CR kosong dan perlu waktu setelah ATZ.
     * @return versi adaptor, atau null bila adaptor sama sekali tidak membalas.
     */
    suspend fun probeAdapter(): String? {
        repeat(3) { attempt ->
            for (cmd in listOf("ATZ", "ATI")) {
                try {
                    val lines = ObdParser.cleanLines(elm.send(cmd, t(if (cmd == "ATZ") 4_000 else 2_000)), cmd)
                    val v = lines.lastOrNull { it.isNotBlank() } ?: ""
                    if (v.isNotEmpty() || cmd == "ATI") return v.ifEmpty { "ELM327" }
                } catch (e: ElmTimeoutException) {
                    // coba cara berikutnya
                }
            }
            delay(500L * (attempt + 1))
        }
        return null
    }

    /**
     * true bila adaptor mengabaikan AT IB 96 (tetap 10400 baud). Toyota JDM berkomunikasi K-line 9600 baud,
     * jadi adaptor seperti ini tidak akan pernah bisa terhubung ke ECU mobil tersebut.
     */
    var isoBaud9600Ignored: Boolean = false
        private set

    /**
     * Mode adaptor/ECU lambat: semua waktu tunggu saat menyambung dikali [SLOW_FACTOR], dan adaptor
     * diminta menunggu balasan ECU selama mungkin (ATAT0 + ATSTFF ≈ 1 detik per balasan, bawaan ±200 ms).
     */
    var slowMode: Boolean = false

    private fun t(ms: Long): Long = if (slowMode) ms * SLOW_FACTOR else ms

    companion object {
        const val SLOW_FACTOR = 3L
    }

    suspend fun initialize(p: ElmProfile): InitResult {
        profile = p
        val version = try {
            ObdParser.cleanLines(elm.send("ATZ", t(5_000)), "ATZ").lastOrNull() ?: ""
        } catch (e: IOException) {
            return InitResult(false, p, "Adaptor tidak menjawab ATZ: ${e.message}")
        }
        delay(300)
        val timing = if (slowMode) listOf("ATAT0", "ATSTFF") else emptyList()
        for (cmd in Profiles.BASE_INIT + timing + p.commands) {
            val lines = try {
                ObdParser.cleanLines(elm.send(cmd, t(3_000)), cmd)
            } catch (e: ElmTimeoutException) {
                return InitResult(false, p, "Adaptor tidak membalas perintah $cmd", version)
            }
            if (cmd == "ATIB96" && lines.any { it.contains("10400") }) {
                // ELM327 asli cukup membalas "OK" dan pindah ke 9600 baud. Beberapa clone membalas
                // "KBusBaud=10400" = perintah diabaikan. Coba sekali lagi dengan format berspasi.
                val retry = try { ObdParser.cleanLines(elm.send("AT IB 96", t(3_000)), "AT IB 96") } catch (e: ElmTimeoutException) { emptyList() }
                isoBaud9600Ignored = retry.isEmpty() || retry.any { it.contains("10400") || it.trim() == "?" }
            }
            if (lines.any { it.trim() == "?" } && cmd in Profiles.OPTIONAL) {
                continue // clone tidak mendukung perintah tambahan ini; lanjutkan dengan nilai bawaan
            }
            if (lines.any { it.trim() == "?" }) {
                // Adapter clone kadang tidak mendukung perintah tertentu
                return InitResult(false, p, "Adaptor tidak mendukung perintah $cmd (kemungkinan ELM327 tiruan)", version)
            }
        }
        val testCmd = "0100"
        var lines = try {
            ObdParser.cleanLines(elm.send(testCmd, t(p.firstRequestTimeoutMs)), testCmd)
        } catch (e: ElmTimeoutException) {
            return InitResult(false, p, "ECU tidak merespon (batas waktu habis)", version)
        }
        // Seperti aplikasi scan lain (mis. inCarDoc): ECU kadang melewatkan inisialisasi pertama
        // setelah kunci kontak ON. Tutup protokol (ATPC) lalu coba sekali lagi.
        if (ObdParser.errorOf(lines) != null || ObdParser.isNoData(lines)) {
            try {
                elm.send("ATPC", t(2_000))
                delay(300)
                lines = ObdParser.cleanLines(elm.send(testCmd, t(p.firstRequestTimeoutMs)), testCmd)
            } catch (e: ElmTimeoutException) {
                return InitResult(false, p, "ECU tidak merespon (batas waktu habis)", version)
            }
        }
        ObdParser.errorOf(lines)?.let { return InitResult(false, p, "ECU tidak merespon: $it", version) }
        if (ObdParser.isNoData(lines)) return InitResult(false, p, "ECU tidak merespon (tidak ada data)", version)

        val dpn = ObdParser.cleanLines(elm.send("ATDPN", t(2_000)), "ATDPN").firstOrNull() ?: ""
        protocolNumber = ObdParser.protocolNumber(dpn)
        isCan = ObdParser.isCanProtocol(protocolNumber)

        val msgs = ObdParser.messages(lines, isCan)
        // Pada CAN beberapa ECU (mesin, transmisi) bisa menjawab: gabungkan semua
        val answers = msgs.filter { it.size >= 6 && it[0] == 0x41 && it[1] == 0x00 }
        if (answers.isEmpty()) {
            return InitResult(false, p, "Respon 0100 tidak valid: ${lines.joinToString(" ")}", version)
        }
        supportedPids = answers.flatMap { Pids.decodeSupported(0x00, it.copyOfRange(2, 6)) }.toSet()
        // Lanjutkan ke 0120, 0140 ... bila didukung
        var base = 0x20
        while (base <= 0xA0 && supportedPids.contains(base)) {
            val more = try { query(String.format("01%02X", base)) } catch (e: IOException) { emptyList() }
            val ms = more.filter { it.size >= 6 && it[0] == 0x41 && it[1] == base }
            if (ms.isEmpty()) break
            supportedPids = supportedPids + ms.flatMap { Pids.decodeSupported(base, it.copyOfRange(2, 6)) }
            base += 0x20
        }

        val volt = readVoltage()
        return InitResult(
            ok = true,
            profile = p,
            message = "Terhubung ke ECU",
            adapterVersion = version,
            protocol = ObdParser.protocolName(protocolNumber),
            voltage = volt,
        )
    }

    /** Kirim perintah OBD heksadesimal dan kembalikan pesan-pesan respon. */
    suspend fun query(command: String, timeoutMs: Long = 6_000): List<IntArray> {
        val lines = ObdParser.cleanLines(elm.send(command, t(timeoutMs)), command)
        if (ObdParser.isNoData(lines)) throw NoDataException()
        ObdParser.errorOf(lines)?.let { throw ObdException(it) }
        return ObdParser.messages(lines, isCan)
    }

    suspend fun readVoltage(): String = try {
        ObdParser.cleanLines(elm.send("ATRV", 2_000), "ATRV").firstOrNull() ?: "?"
    } catch (e: IOException) { "?" }

    suspend fun readMonitorStatus(): MonitorStatus? = try {
        val msg = query("0101").firstOrNull { it.size >= 6 && it[0] == 0x41 && it[1] == 0x01 }
        msg?.let { MonitorStatus.decode(it.copyOfRange(2, 6)) }
    } catch (e: NoDataException) { null }

    /** mode: 0x03 tersimpan, 0x07 pending, 0x0A permanen. */
    suspend fun readDtcs(mode: Int): List<String> {
        val cmd = String.format("%02X", mode)
        val msgs = try { query(cmd, 8_000) } catch (e: NoDataException) { return emptyList() }
        return Dtc.parse(msgs, 0x40 + mode, isCan)
    }

    /** Mode 01 PID 03: status sistem bahan bakar (1 open loop dingin, 2 closed loop, 4 open loop beban, 8/16 kerusakan). */
    suspend fun readFuelSystemStatus(): Int? = try {
        query("0103").firstOrNull { it.size >= 3 && it[0] == 0x41 && it[1] == 0x03 }?.get(2)
    } catch (e: NoDataException) { null }

    /**
     * Mode 04: hapus DTC + matikan MIL. Demi keamanan, hanya dijalankan bila
     * mesin MATI (RPM = 0 atau tidak terbaca) — sesuai prosedur bengkel: kunci
     * kontak ON, mesin mati. Kembalikan true jika ECU membalas 44.
     * @throws EngineRunningException bila mesin masih hidup.
     */
    suspend fun clearDtcs(): Boolean {
        val rpm = try { readPid(Pids.byPid.getValue(0x0C)) } catch (e: ObdException) { null }
        if (rpm != null && rpm > 0.0) throw EngineRunningException()
        val lines = ObdParser.cleanLines(elm.send("04", 10_000, allowClearDtc = true), "04")
        if (ObdParser.isNoData(lines)) return false
        ObdParser.errorOf(lines)?.let { throw ObdException(it) }
        return ObdParser.messages(lines, isCan).any { it.isNotEmpty() && it[0] == 0x44 }
    }

    suspend fun readPid(def: PidDef): Double? = try {
        Pids.extract(def, query(def.command))
    } catch (e: NoDataException) { null }

    suspend fun healthReport(): HealthReport {
        val notes = mutableListOf<String>()
        val monitor = try { readMonitorStatus() } catch (e: ObdException) { notes.add("Status lampu Check Engine: ${e.message}"); null }
        val stored = try { readDtcs(0x03) } catch (e: ObdException) { notes.add("Kode tersimpan: ${e.message}"); emptyList() }
        val pending = try { readDtcs(0x07) } catch (e: ObdException) {
            notes.add("Kode pending tidak didukung ECU"); emptyList()
        }
        return HealthReport(
            timestamp = System.currentTimeMillis(),
            profileName = profile.name,
            protocol = ObdParser.protocolName(protocolNumber),
            voltage = readVoltage(),
            monitor = monitor,
            stored = Dtc.withDescriptions(stored, make),
            pending = Dtc.withDescriptions(pending, make),
            notes = notes,
        )
    }

    /**
     * Mode 02: baca freeze frame #0 (kondisi mesin saat kode pertama tercatat).
     */
    suspend fun readFreezeFrame(): FreezeFrame {
        val dtcMsgs = try { query("020200") } catch (e: NoDataException) {
            return FreezeFrame(null, emptyList(), "ECU tidak menyimpan data Freeze Frame (biasanya karena belum ada kode tersimpan).")
        }
        val dtc = FreezeFrames.parseDtc(dtcMsgs)
            ?: return FreezeFrame(null, emptyList(), "Tidak ada data Freeze Frame tersimpan.")

        val ffSupported = try { FreezeFrames.parseSupported(query("020000")) } catch (e: IOException) { null }
        fun available(pid: Int): Boolean = when {
            ffSupported != null -> pid in ffSupported
            supportedPids.isNotEmpty() -> pid in supportedPids
            else -> true
        }

        val items = mutableListOf<FreezeItem>()
        if (available(0x03)) {
            try {
                FreezeFrames.parseFuelStatus(query("020300"))?.let { items += FreezeItem("Status sistem bahan bakar", it, "") }
            } catch (_: IOException) { }
        }
        for (pid in FreezeFrames.PIDS) {
            if (!available(pid)) continue
            val def = Pids.byPid[pid] ?: continue
            val v = try {
                Pids.extractFreeze(def, query(String.format("02%02X00", pid)))
            } catch (e: IOException) { null }
            if (v != null) items += FreezeItem(def.name, def.format(v), def.unit)
        }
        val note = if (items.isEmpty()) "ECU menyimpan kode data Freeze Frame tetapi tidak mengirim data sensornya." else ""
        return FreezeFrame(dtc, items, note)
    }

    /**
     * Baca identitas kendaraan dari ECU: VIN (09 02), nama ECU (09 0A) dan
     * standar OBD (01 1C). Banyak mobil JDM/lama tidak menyediakan VIN — normal.
     */
    suspend fun readVehicleInfo(currentYear: Int): DetectedVehicle {
        val vin = try { VehicleInfoParser.parseVin(query("0902", 8_000), isCan) } catch (e: IOException) { null }
        val ecuName = try { VehicleInfoParser.parseEcuName(query("090A", 8_000), isCan) } catch (e: IOException) { null }
        val std = if (supportedPids.isEmpty() || 0x1C in supportedPids) {
            try { VehicleInfoParser.parseObdStandard(query("011C")) } catch (e: IOException) { null }
        } else null
        return DetectedVehicle(
            vin = vin,
            vinInfo = vin?.let { VinDecoder.decode(it, currentYear, isCan) },
            ecuName = ecuName,
            obdStandard = std?.let { VinDecoder.obdStandardName(it) },
            protocol = ObdParser.protocolName(protocolNumber),
        )
    }

    /** Baca VIN, nama ECU, Calibration ID (09 04) dan CVN (09 06). Semua layanan baca. */
    suspend fun readEcuIdentity(): EcuIdentity {
        val vin = try { VehicleInfoParser.parseVin(query("0902", 8_000), isCan) } catch (e: IOException) { null }
        val name = try { VehicleInfoParser.parseEcuName(query("090A", 8_000), isCan) } catch (e: IOException) { null }
        val cal = try { EcuIdentityParser.parseCalibrationIds(query("0904", 8_000), isCan) } catch (e: IOException) { emptyList() }
        val cvn = try { EcuIdentityParser.parseCvns(query("0906", 8_000), isCan) } catch (e: IOException) { emptyList() }
        return EcuIdentity(vin, name, cal, cvn, ObdParser.protocolName(protocolNumber))
    }

    /** Sambung ulang ke ECU dengan profil yang sama (mis. setelah kunci kontak OFF → ON). */
    suspend fun reinitialize(): Boolean = try { initialize(profile).ok } catch (e: IOException) { false }

    /** Baca sekumpulan PID sekali jalan (PID yang tidak didukung dilewati). */
    suspend fun readValues(pids: List<Int>): Map<Int, Double?> {
        val out = LinkedHashMap<Int, Double?>()
        for (pid in pids) {
            if (supportedPids.isNotEmpty() && pid !in supportedPids) continue
            val def = Pids.byPid[pid] ?: continue
            out[pid] = try {
                readPid(def)
            } catch (e: ObdException) {
                null
            } catch (e: ElmTimeoutException) {
                null // satu PID lambat tidak menghentikan perekaman
            }
        }
        return out
    }

    /**
     * Sesi K-line (KWP) di ECU Toyota putus bila tidak ada permintaan sekitar 5 detik,
     * dan profil JDM mematikan wakeup bawaan adapter (ATSW00). Panggil ini berkala
     * saat aplikasi diam agar sesi tetap hidup.
     */
    suspend fun keepAliveIfIdle(idleMs: Long = 2_500) {
        if (isCan) return
        if (System.currentTimeMillis() - elm.lastActivityMs < idleMs) return
        try { elm.send("0100", 4_000, quiet = true) } catch (_: IOException) { }
    }

    /** Kirim perintah mentah (terminal). */
    suspend fun raw(command: String): String = elm.send(command, 8_000)
}
