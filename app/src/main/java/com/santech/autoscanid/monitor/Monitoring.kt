package com.santech.autoscanid.monitor

import com.santech.autoscanid.i18n.I18n
import com.santech.autoscanid.i18n.Lang
import com.santech.autoscanid.i18n.Msg
import com.santech.autoscanid.obd.ObdService
import com.santech.autoscanid.obd.Pids
import com.santech.autoscanid.obd.QuickCheck
import com.santech.autoscanid.optimize.SpecSet
import java.io.IOException
import java.util.Locale
import kotlin.math.abs

/**
 * Monitoring Real-Time: 14 parameter utama (sesuai daftar pengguna) + indikator tambahan.
 * Semua dibaca lewat SAE J1979 Mode 01 (baca saja) dan ATRV.
 *
 * Acuan nilai normal (lihat [MonitorRules]):
 * - Toyota Repair Manual, DATA LIST "Normal Condition" (2AZ-FE/2GR-FE): coolant 80–100 °C setelah panas;
 *   intake air ≈ suhu udara luar; Calc Load idle 10–30 %; MAF idle 1–3 g/s (2AZ-FE); FUEL SYS idle panas = CLOSED;
 *   MAP throttle tertutup 20–48 kPa; Short/Long FT −20…+20 %; −40 °C = sirkuit sensor putus, 140 °C = korsleting.
 * - Honda PGM-FI ECM/PCM Data: MAP idle ± 20–34 kPa; ECT panas 80–100 °C; CLV idle 12–34 %; TP idle 4–20 % (DBW).
 * - Mitsubishi Service Specifications: tegangan sensor O2 saat digas (racing) 0,6–1,0 V.
 * - Toyota Charging System Inspection: 13,2–14,8 V (mesin hidup).
 */
enum class MonId(val no: Int, val nameKey: String, val unit: String, val functionKey: String, val fast: Boolean) {
    RPM(1, "Engine RPM", "rpm", "Memantau putaran mesin", true),
    SPEED(2, "Vehicle Speed", "km/h", "Memantau kecepatan kendaraan", true),
    COOLANT(3, "Engine Coolant Temperature", "°C", "Memantau suhu air radiator", false),
    IAT(4, "Intake Air Temperature (IAT)", "°C", "Memantau suhu udara masuk", false),
    THROTTLE(5, "Throttle Position", "%", "Mengetahui bukaan throttle", true),
    ENGINE_LOAD(6, "Engine Load", "%", "Mengetahui beban kerja mesin", true),
    CALC_LOAD(7, "Calculated Engine Load", "%", "Mengetahui estimasi beban mesin", true),
    MAP(8, "Intake Manifold Pressure (MAP)", "kPa", "Memantau tekanan intake manifold", true),
    MAF(9, "Mass Air Flow (MAF)", "g/s", "Mengukur aliran udara masuk", true),
    FUEL_SYS(10, "Fuel System Status", "", "Memantau kondisi sistem bahan bakar", false),
    STFT(11, "Short Term Fuel Trim (STFT)", "%", "Koreksi bahan bakar jangka pendek", true),
    LTFT(12, "Long Term Fuel Trim (LTFT)", "%", "Koreksi bahan bakar jangka panjang", false),
    O2(13, "O2 Sensor Voltage", "V", "Memantau tegangan sensor oksigen", true),
    BATTERY(14, "Battery Voltage", "V", "Memantau tegangan sistem kelistrikan", false),

    // Indikator penting tambahan (tampil bila ECU mendukung)
    TORQUE(15, "Engine Torque", "Nm", "Memantau torsi yang dihasilkan mesin", true),
    FUEL_LEVEL(16, "Fuel Level", "%", "Memantau sisa bahan bakar di tangki", false),
    TIMING(17, "Ignition Timing Advance", "°", "Memantau sudut pengapian sebelum TMA", true),
    OIL_TEMP(18, "Engine Oil Temperature", "°C", "Memantau suhu oli mesin", false),
    MIL(19, "Check Engine (MIL)", "", "Status lampu Check Engine dan jumlah kode", false),
}

enum class Level { OK, INFO, WARN, ALERT, NA }

data class MonStatus(val level: Level, val note: Msg)

/** Kondisi kendaraan saat ini — menentukan nilai normal mana yang berlaku. */
data class MonContext(
    val rpm: Double?,
    val speed: Double?,
    val coolant: Double?,
    val throttle: Double?,
    val fuelStatus: Int?,
) {
    val engineOn: Boolean get() = (rpm ?: 0.0) > 400
    val warm: Boolean get() = (coolant ?: 0.0) >= 75
    val stopped: Boolean get() = (speed ?: 0.0) < 2
    val idle: Boolean get() = engineOn && stopped && (rpm ?: 0.0) < 1200
    val closedLoop: Boolean get() = fuelStatus == 2
}

object MonitorRules {

    fun fmt(v: Double, d: Int = 1): String {
        val s = String.format(Locale.US, "%.${d}f", v)
        return if (I18n.lang == Lang.ID) s.replace('.', ',') else s
    }

    private fun range(min: Double, max: Double, unit: String, d: Int = 0) = "${fmt(min, d)}–${fmt(max, d)} $unit".trim()

    /** Rentang MAP idle (kPa) per acuan pabrikan. */
    fun mapIdle(spec: SpecSet): Pair<Double, Double> = if (spec.id == "honda") 20.0 to 34.0 else 20.0 to 48.0

    /** Nilai normal yang ditampilkan di kartu detail (sudah memperhitungkan merk/mesin). */
    fun reference(id: MonId, spec: SpecSet): Msg = when (id) {
        MonId.RPM -> Msg("Idle mesin panas: %s (%s)", range(spec.idleRpm.min, spec.idleRpm.max, "rpm"), spec.name)
        MonId.SPEED -> Msg("Sesuai speedometer (selisih kecil wajar).")
        MonId.COOLANT -> Msg("Setelah mesin panas: %s. Thermostat Toyota 2AZ-FE mulai membuka 80–84 °C.",
            range(spec.coolantWarm.min, spec.coolantWarm.max, "°C"))
        MonId.IAT -> Msg("Kurang lebih sama dengan suhu udara luar (mesin dingin); -40 °C = sensor/kabel putus.")
        MonId.THROTTLE -> Msg("Pedal dilepas (idle): ± 8–25 %. Naik halus saat pedal diinjak.")
        MonId.ENGINE_LOAD -> Msg("Beban absolut (PID 43). Idle umumnya rendah; mendekati 100 % saat gas penuh.")
        MonId.CALC_LOAD -> spec.idleLoad?.let { Msg("Idle mesin panas: %s (%s)", range(it.min, it.max, "%"), spec.name) }
            ?: Msg("Idle mesin panas: umumnya 10–30 %.")
        MonId.MAP -> mapIdle(spec).let { (a, b) -> Msg("Mesin mati ≈ tekanan udara luar (± 100 kPa). Idle: %s.", range(a, b, "kPa")) }
        MonId.MAF -> spec.idleMaf?.let { Msg("Idle mesin panas: %s (%s)", range(it.min, it.max, "g/s", 1), spec.name) }
            ?: Msg("Naik seiring putaran mesin; idle umumnya beberapa g/s.")
        MonId.FUEL_SYS -> Msg("Setelah mesin panas saat idle: CLOSED LOOP (memakai umpan balik sensor O2).")
        MonId.STFT -> Msg("Berfluktuasi di sekitar 0 %; normal −20 … +20 %.")
        MonId.LTFT -> Msg("Mendekati 0 %%; perhatian di atas ±%s %%, di luar standar di atas ±%s %%.", fmt(spec.trimWarn, 0), fmt(spec.trimLimit, 0))
        MonId.O2 -> Msg("Sensor narrowband: naik-turun 0,1–0,9 V saat closed loop; saat digas 0,6–1,0 V. Sensor A/F: λ ≈ 1,00.")
        MonId.BATTERY -> Msg("Mesin hidup: %s. Mesin mati: %s.", range(spec.charging.min, spec.charging.max, "V", 1),
            range(spec.batteryRest.min, spec.batteryRest.max, "V", 1))
        MonId.TORQUE -> Msg("Hanya tersedia di sebagian mobil (umumnya CAN 2008+).")
        MonId.FUEL_LEVEL -> Msg("Isi ulang bila di bawah 15 %.")
        MonId.TIMING -> spec.idleTiming?.let { Msg("Idle mesin panas: %s (%s)", range(it.min, it.max, "°"), spec.name) }
            ?: Msg("Idle umumnya 5–15° sebelum TMA.")
        MonId.OIL_TEMP -> Msg("Normal ± 80–120 °C setelah panas.")
        MonId.MIL -> Msg("Lampu mati dan 0 kode.")
    }

    fun source(id: MonId, spec: SpecSet): String = when (id) {
        MonId.RPM -> spec.idleRpmSource
        MonId.COOLANT, MonId.IAT, MonId.CALC_LOAD, MonId.MAF, MonId.TIMING, MonId.FUEL_SYS -> spec.dataListSource
        MonId.MAP -> if (spec.id == "honda") "Honda ECM/PCM Data – MAP idle ± 20–34 kPa"
            else "Toyota Data List – MAP: throttle fully closed 20–48 kPa"
        MonId.THROTTLE -> "Honda PGM-FI parameter spec – TP (DBW) idle 4–20 %; Toyota ETCS TP No.1 closed 0,5–1,1 V"
        MonId.STFT, MonId.LTFT -> spec.trimSource
        MonId.O2 -> "Mitsubishi Service Specifications – O2 sensor output (racing) 0,6–1,0 V; Toyota HO2S 0,40/0,55 V"
        MonId.BATTERY -> spec.chargingSource
        else -> "SAE J1979 Mode 01"
    }

    fun evaluate(id: MonId, v: Double?, ctx: MonContext, spec: SpecSet, history: List<Double> = emptyList()): MonStatus {
        if (v == null) return MonStatus(Level.NA, Msg("Tidak didukung ECU / tidak terbaca"))
        return when (id) {
            MonId.RPM -> when {
                !ctx.engineOn -> MonStatus(Level.INFO, Msg("Mesin mati"))
                ctx.idle && ctx.warm && v in spec.idleRpm -> MonStatus(Level.OK, Msg("Idle sesuai standar"))
                ctx.idle && ctx.warm -> MonStatus(Level.WARN, Msg("Idle di luar standar %s", range(spec.idleRpm.min, spec.idleRpm.max, "rpm")))
                ctx.idle -> MonStatus(Level.INFO, Msg("Mesin belum panas: idle tinggi itu normal"))
                v > 6500 -> MonStatus(Level.WARN, Msg("Putaran sangat tinggi"))
                else -> MonStatus(Level.OK, Msg("Normal"))
            }
            MonId.SPEED -> MonStatus(Level.INFO, if (v < 1) Msg("Kendaraan diam") else Msg("Kendaraan berjalan"))
            MonId.COOLANT -> when {
                v <= -39 -> MonStatus(Level.ALERT, Msg("-40 °C: kemungkinan sensor/kabel putus"))
                v >= 139 -> MonStatus(Level.ALERT, Msg("140 °C: kemungkinan korsleting sensor"))
                v > 105 -> MonStatus(Level.ALERT, Msg("OVERHEAT! Hentikan kendaraan dan matikan mesin"))
                v > spec.coolantWarm.max -> MonStatus(Level.WARN, Msg("Suhu tinggi, pantau kipas & air radiator"))
                v >= spec.coolantWarm.min -> MonStatus(Level.OK, Msg("Suhu kerja normal"))
                ctx.engineOn -> MonStatus(Level.INFO, Msg("Mesin belum panas"))
                else -> MonStatus(Level.INFO, Msg("Mesin mati"))
            }
            MonId.IAT -> when {
                v <= -39 -> MonStatus(Level.ALERT, Msg("-40 °C: kemungkinan sensor/kabel putus"))
                v >= 139 -> MonStatus(Level.ALERT, Msg("140 °C: kemungkinan korsleting sensor"))
                v > 75 -> MonStatus(Level.WARN, Msg("Udara masuk sangat panas (cek saluran udara)"))
                else -> MonStatus(Level.OK, Msg("Normal"))
            }
            MonId.THROTTLE -> when {
                ctx.idle && ctx.warm && v > 25 -> MonStatus(Level.WARN, Msg("Bukaan idle tinggi: cek throttle body/sensor"))
                ctx.idle && v < 3 -> MonStatus(Level.WARN, Msg("Nilai tertutup terlalu rendah: cek sensor throttle"))
                else -> MonStatus(Level.OK, Msg("Normal"))
            }
            MonId.ENGINE_LOAD -> MonStatus(Level.INFO, Msg("Beban absolut"))
            MonId.CALC_LOAD -> {
                val r = spec.idleLoad
                when {
                    r != null && ctx.idle && ctx.warm && v > r.max -> MonStatus(Level.WARN, Msg("Beban idle tinggi: cek kebocoran vakum/beban AC"))
                    r != null && ctx.idle && ctx.warm && v < r.min -> MonStatus(Level.WARN, Msg("Beban idle rendah: cek sensor MAF"))
                    r != null && ctx.idle && ctx.warm -> MonStatus(Level.OK, Msg("Sesuai standar idle"))
                    else -> MonStatus(Level.OK, Msg("Normal"))
                }
            }
            MonId.MAP -> {
                val (a, b) = mapIdle(spec)
                when {
                    !ctx.engineOn -> MonStatus(Level.INFO, Msg("Mesin mati: sama dengan tekanan udara luar"))
                    ctx.idle && ctx.warm && v > b -> MonStatus(Level.WARN, Msg("Vakum idle lemah: cek kebocoran vakum/kompresi"))
                    ctx.idle && ctx.warm && v < a - 5 -> MonStatus(Level.WARN, Msg("Tekanan idle sangat rendah: cek sensor MAP"))
                    ctx.idle && ctx.warm -> MonStatus(Level.OK, Msg("Sesuai standar idle"))
                    else -> MonStatus(Level.OK, Msg("Normal"))
                }
            }
            MonId.MAF -> {
                val r = spec.idleMaf
                when {
                    ctx.engineOn && v < 0.3 -> MonStatus(Level.ALERT, Msg("MAF hampir 0 saat mesin hidup: cek sensor/konektor MAF"))
                    r != null && ctx.idle && ctx.warm && v < r.min -> MonStatus(Level.WARN, Msg("MAF idle rendah: sensor kotor atau kebocoran udara"))
                    r != null && ctx.idle && ctx.warm && v > r.max -> MonStatus(Level.WARN, Msg("MAF idle tinggi: cek beban mesin/sensor"))
                    r != null && ctx.idle && ctx.warm -> MonStatus(Level.OK, Msg("Sesuai standar idle"))
                    else -> MonStatus(Level.OK, Msg("Normal"))
                }
            }
            MonId.FUEL_SYS -> fuelStatus(v.toInt(), ctx)
            MonId.STFT -> when {
                !ctx.closedLoop -> MonStatus(Level.INFO, Msg("Open loop: koreksi belum aktif"))
                abs(v) > 20 -> MonStatus(Level.WARN, Msg("Koreksi besar: campuran %s", if (v > 0) Msg("terlalu kurus (lean)") else Msg("terlalu kaya (rich)")))
                else -> MonStatus(Level.OK, Msg("Normal"))
            }
            MonId.LTFT -> when {
                abs(v) > spec.trimLimit -> MonStatus(Level.ALERT, Msg("Di luar standar: campuran %s (risiko kode P0171/P0172)",
                    if (v > 0) Msg("terlalu kurus (lean)") else Msg("terlalu kaya (rich)")))
                abs(v) > spec.trimWarn -> MonStatus(Level.WARN, Msg("Perlu perhatian: koreksi mendekati batas"))
                else -> MonStatus(Level.OK, Msg("Normal"))
            }
            MonId.O2 -> o2Status(v, ctx, history)
            MonId.BATTERY -> when {
                ctx.engineOn && v > spec.charging.max + 0.5 -> MonStatus(Level.ALERT, Msg("Pengisian berlebih: cek regulator alternator"))
                ctx.engineOn && v > spec.charging.max -> MonStatus(Level.WARN, Msg("Pengisian sedikit tinggi"))
                ctx.engineOn && v < 12.8 -> MonStatus(Level.ALERT, Msg("Alternator tidak mengisi: cek V-belt/alternator"))
                ctx.engineOn && v < spec.charging.min -> MonStatus(Level.WARN, Msg("Pengisian rendah"))
                ctx.engineOn -> MonStatus(Level.OK, Msg("Pengisian normal"))
                v < 11.8 -> MonStatus(Level.ALERT, Msg("Aki sangat lemah: mesin mungkin sulit hidup"))
                v < spec.batteryRest.min -> MonStatus(Level.WARN, Msg("Aki kurang terisi"))
                else -> MonStatus(Level.OK, Msg("Aki baik"))
            }
            MonId.TORQUE -> MonStatus(Level.INFO, Msg("Torsi aktual"))
            MonId.FUEL_LEVEL -> if (v < 15) MonStatus(Level.WARN, Msg("Bensin hampir habis")) else MonStatus(Level.OK, Msg("Normal"))
            MonId.TIMING -> {
                val r = spec.idleTiming
                if (r != null && ctx.idle && ctx.warm && (v < r.min - 3 || v > r.max + 5)) MonStatus(Level.WARN, Msg("Di luar kisaran idle normal"))
                else MonStatus(Level.OK, Msg("Normal"))
            }
            MonId.OIL_TEMP -> when {
                v > 130 -> MonStatus(Level.ALERT, Msg("Oli terlalu panas"))
                v > 120 -> MonStatus(Level.WARN, Msg("Oli panas"))
                else -> MonStatus(Level.OK, Msg("Normal"))
            }
            MonId.MIL -> if (v >= 1) MonStatus(Level.ALERT, Msg("Check Engine MENYALA: buka menu Baca Kode"))
                else MonStatus(Level.OK, Msg("Check Engine mati"))
        }
    }

    /** SAE J1979 PID 03 byte A. */
    fun fuelStatusText(code: Int): Msg = when (code) {
        1 -> Msg("OPEN LOOP (mesin dingin)")
        2 -> Msg("CLOSED LOOP (normal)")
        4 -> Msg("OPEN LOOP (beban/deselerasi)")
        8 -> Msg("OPEN LOOP (kerusakan sistem)")
        16 -> Msg("CLOSED LOOP (ada kerusakan sensor O2)")
        0 -> Msg("Mesin mati")
        else -> Msg("Kode %s", code)
    }

    private fun fuelStatus(code: Int, ctx: MonContext): MonStatus = when (code) {
        2 -> MonStatus(Level.OK, fuelStatusText(code))
        1 -> if (ctx.warm && ctx.idle) MonStatus(Level.WARN, Msg("Masih open loop padahal mesin panas: cek sensor O2/suhu"))
            else MonStatus(Level.INFO, fuelStatusText(code))
        4 -> MonStatus(Level.INFO, fuelStatusText(code))
        8 -> MonStatus(Level.ALERT, fuelStatusText(code))
        16 -> MonStatus(Level.WARN, fuelStatusText(code))
        else -> MonStatus(Level.INFO, fuelStatusText(code))
    }

    private fun o2Status(v: Double, ctx: MonContext, history: List<Double>): MonStatus {
        if (!ctx.engineOn) return MonStatus(Level.INFO, Msg("Mesin mati"))
        if (!(ctx.warm && ctx.closedLoop)) return MonStatus(Level.INFO, Msg("Menunggu closed loop"))
        val recent = history.takeLast(20)
        if (recent.size >= 10) {
            val span = recent.max() - recent.min()
            if (span < 0.25) {
                return when {
                    recent.max() < 0.45 -> MonStatus(Level.WARN, Msg("Selalu rendah (lean): cek kebocoran udara/sensor"))
                    recent.min() > 0.45 -> MonStatus(Level.WARN, Msg("Selalu tinggi (rich): cek injektor/sensor"))
                    else -> MonStatus(Level.WARN, Msg("Sensor kurang aktif (tidak naik-turun)"))
                }
            }
        }
        return MonStatus(Level.OK, Msg("Naik-turun normal"))
    }
}

data class MonReading(
    val id: MonId,
    val value: Double? = null,
    val min: Double? = null,
    val max: Double? = null,
    val history: List<Double> = emptyList(),
    val status: MonStatus = MonStatus(Level.NA, Msg("Menunggu data")),
    /** Unit yang benar-benar dipakai (mis. O2 sensor A/F memakai λ, torsi % bila torsi referensi tak ada). */
    val unit: String = id.unit,
    val supported: Boolean = true,
)

/**
 * Pembaca monitoring: menentukan sumber data tiap parameter berdasarkan PID yang didukung ECU,
 * lalu membaca parameter cepat tiap siklus dan parameter lambat tiap [slowEvery] siklus agar
 * tetap responsif di koneksi lambat (K-line ± 5–10 data/detik).
 */
class MonitorEngine(private val obd: ObdService, private val spec: SpecSet, private val slowEvery: Int = 5) {

    private val sup: Set<Int> = obd.supportedPids
    private fun has(pid: Int) = sup.isEmpty() || pid in sup

    /** Sumber O2: narrowband (V) atau A/F (λ). */
    val o2Pid: Int? = when {
        has(0x14) -> 0x14
        sup.contains(0x34) -> 0x34
        sup.contains(0x24) -> 0x24
        else -> null
    }
    private val refTorque: Boolean = sup.contains(0x63)

    fun pidFor(id: MonId): Int? = when (id) {
        MonId.RPM -> 0x0C
        MonId.SPEED -> 0x0D
        MonId.COOLANT -> 0x05
        MonId.IAT -> 0x0F
        MonId.THROTTLE -> 0x11
        MonId.ENGINE_LOAD -> 0x43
        MonId.CALC_LOAD -> 0x04
        MonId.MAP -> 0x0B
        MonId.MAF -> 0x10
        MonId.FUEL_SYS -> 0x03
        MonId.STFT -> 0x06
        MonId.LTFT -> 0x07
        MonId.O2 -> o2Pid
        MonId.BATTERY -> if (sup.contains(0x42)) 0x42 else null // null = ATRV (selalu ada)
        MonId.TORQUE -> 0x62
        MonId.FUEL_LEVEL -> 0x2F
        MonId.TIMING -> 0x0E
        MonId.OIL_TEMP -> 0x5C
        MonId.MIL -> 0x01
    }

    fun isSupported(id: MonId): Boolean = when (id) {
        MonId.BATTERY -> true
        MonId.MIL -> true
        MonId.O2 -> o2Pid != null
        MonId.TORQUE, MonId.FUEL_LEVEL, MonId.OIL_TEMP, MonId.ENGINE_LOAD -> sup.contains(pidFor(id))
        else -> pidFor(id)?.let { has(it) } ?: false
    }

    fun unitFor(id: MonId): String = when {
        id == MonId.O2 && o2Pid != 0x14 -> "λ"
        id == MonId.TORQUE && !refTorque -> "%"
        id == MonId.BATTERY && !sup.contains(0x42) -> "V (OBD)"
        else -> id.unit
    }

    val params: List<MonId> = MonId.entries.filter { it.no <= 14 || isSupported(it) }

    private var cycle = 0
    private var refNm: Double? = null
    val readings = LinkedHashMap<MonId, MonReading>().apply {
        params.forEach { put(it, MonReading(it, unit = unitFor(it), supported = isSupported(it))) }
    }

    fun due(id: MonId, cycle: Int): Boolean = id.fast || cycle % slowEvery == 0

    private suspend fun read(id: MonId): Double? = try {
        when (id) {
            MonId.FUEL_SYS -> obd.readFuelSystemStatus()?.toDouble()
            MonId.BATTERY -> if (sup.contains(0x42)) obd.readPid(Pids.byPid.getValue(0x42)) else QuickCheck.parseVoltage(obd.readVoltage())
            MonId.MIL -> obd.readMonitorStatus()?.let { if (it.milOn) 1.0 + it.dtcCount else 0.0 }
            MonId.TORQUE -> {
                val pct = obd.readPid(Pids.byPid.getValue(0x62))
                if (refTorque && refNm == null) refNm = obd.readPid(Pids.byPid.getValue(0x63))
                if (pct != null && refNm != null) pct * refNm!! / 100.0 else pct
            }
            else -> pidFor(id)?.let { p -> Pids.byPid[p]?.let { obd.readPid(it) } }
        }
    } catch (e: IOException) { null }

    /** Satu siklus pembacaan. Mengembalikan jumlah nilai yang dibaca. */
    suspend fun tick(): Int {
        var n = 0
        for (id in params) {
            val r = readings.getValue(id)
            if (!r.supported || !due(id, cycle)) continue
            val v = read(id)
            n++
            readings[id] = r.copy(
                value = v,
                min = if (v == null) r.min else minOf(r.min ?: v, v),
                max = if (v == null) r.max else maxOf(r.max ?: v, v),
                history = if (v == null) r.history else (r.history + v).takeLast(60),
            )
        }
        cycle++
        evaluateAll()
        return n
    }

    fun context(): MonContext = MonContext(
        rpm = readings[MonId.RPM]?.value,
        speed = readings[MonId.SPEED]?.value,
        coolant = readings[MonId.COOLANT]?.value,
        throttle = readings[MonId.THROTTLE]?.value,
        fuelStatus = readings[MonId.FUEL_SYS]?.value?.toInt(),
    )

    fun evaluateAll() {
        val ctx = context()
        for ((id, r) in readings.toList()) {
            val status = when {
                !r.supported -> MonStatus(Level.NA, Msg("Tidak didukung ECU / tidak terbaca"))
                id == MonId.O2 && o2Pid != 0x14 -> lambdaStatus(r.value, ctx)
                else -> MonitorRules.evaluate(id, r.value, ctx, spec, r.history)
            }
            readings[id] = r.copy(status = status)
        }
    }

    private fun lambdaStatus(v: Double?, ctx: MonContext): MonStatus = when {
        v == null -> MonStatus(Level.NA, Msg("Tidak didukung ECU / tidak terbaca"))
        !(ctx.warm && ctx.closedLoop) -> MonStatus(Level.INFO, Msg("Menunggu closed loop"))
        v < 0.90 -> MonStatus(Level.WARN, Msg("λ < 0,90: campuran kaya"))
        v > 1.10 -> MonStatus(Level.WARN, Msg("λ > 1,10: campuran kurus"))
        else -> MonStatus(Level.OK, Msg("λ ≈ 1: normal"))
    }

    fun resetMinMax() {
        for ((id, r) in readings.toList()) readings[id] = r.copy(min = r.value, max = r.value)
    }

    val alerts: List<MonReading> get() = readings.values.filter { it.status.level == Level.ALERT }

    /** Format nilai untuk ditampilkan. */
    fun display(r: MonReading): String {
        val v = r.value ?: return "--"
        return when (r.id) {
            MonId.FUEL_SYS -> MonitorRules.fuelStatusText(v.toInt()).text()
            MonId.MIL -> if (v >= 1) Msg("MENYALA (%s kode)", (v - 1).toInt()).text() else Msg("Mati").text()
            MonId.RPM, MonId.SPEED, MonId.COOLANT, MonId.IAT, MonId.OIL_TEMP, MonId.MAP, MonId.TORQUE -> MonitorRules.fmt(v, 0)
            MonId.O2 -> MonitorRules.fmt(v, 3)
            MonId.MAF, MonId.BATTERY -> MonitorRules.fmt(v, if (r.id == MonId.BATTERY) 2 else 1)
            else -> MonitorRules.fmt(v, 1)
        }
    }
}
