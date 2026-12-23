package com.santech.autoscanid.ui

import com.santech.autoscanid.i18n.I18n
import com.santech.autoscanid.i18n.Lang
import com.santech.autoscanid.i18n.tr
import com.santech.autoscanid.monitor.MonId
import com.santech.autoscanid.monitor.MonReading
import com.santech.autoscanid.monitor.MonitorEngine
import com.santech.autoscanid.i18n.trf
import android.annotation.SuppressLint
import android.app.Application
import android.bluetooth.BluetoothManager
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.santech.autoscanid.elm.ElmClient
import com.santech.autoscanid.elm.Profiles
import com.santech.autoscanid.component.ComponentTestDef
import com.santech.autoscanid.component.ComponentTester
import com.santech.autoscanid.component.ComponentTests
import com.santech.autoscanid.component.RunProgress
import com.santech.autoscanid.component.TestId
import com.santech.autoscanid.component.TestResult
import com.santech.autoscanid.learning.LearnKind
import com.santech.autoscanid.learning.LearnProcedure
import com.santech.autoscanid.learning.LearnVerdict
import com.santech.autoscanid.learning.LearningProcedures
import com.santech.autoscanid.learning.LearningSession
import com.santech.autoscanid.learning.StepProgress
import com.santech.autoscanid.obd.ClearBackup
import com.santech.autoscanid.obd.ClearCheck
import com.santech.autoscanid.obd.ClearFaultFlow
import com.santech.autoscanid.obd.ClearResult
import com.santech.autoscanid.obd.EcuIdentity
import com.santech.autoscanid.obd.EcuIdentityParser
import com.santech.autoscanid.optimize.Specs
import com.santech.autoscanid.obd.CheckResult
import com.santech.autoscanid.obd.Dtc
import com.santech.autoscanid.obd.DtcCode
import com.santech.autoscanid.obd.FreezeFrame
import com.santech.autoscanid.obd.HealthReport
import com.santech.autoscanid.obd.ObdService
import com.santech.autoscanid.obd.PidDef
import com.santech.autoscanid.obd.Pids
import com.santech.autoscanid.obd.QuickCheck
import com.santech.autoscanid.obd.ReportFormatter
import com.santech.autoscanid.obd.TripLog
import com.santech.autoscanid.optimize.AiAdvisor
import com.santech.autoscanid.optimize.AiReport
import com.santech.autoscanid.optimize.OptItem
import com.santech.autoscanid.optimize.OptimizeSession
import com.santech.autoscanid.optimize.Test2500Result
import com.santech.autoscanid.report.FullScanner
import com.santech.autoscanid.report.PdfReportRenderer
import com.santech.autoscanid.report.ReportText
import com.santech.autoscanid.report.ScanReport
import com.santech.autoscanid.report.ScanReportBuilder
import com.santech.autoscanid.transport.BluetoothPairing
import com.santech.autoscanid.transport.BluetoothTransport
import com.santech.autoscanid.transport.Transport
import com.santech.autoscanid.transport.WifiTransport
import com.santech.autoscanid.vehicle.DetectedVehicle
import com.santech.autoscanid.vehicle.Make
import com.santech.autoscanid.vehicle.Market
import com.santech.autoscanid.vehicle.VehicleSelection
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

enum class Screen { HOME, OPTIMIZE, HEALTH, DTC, FREEZE, CHECK, LIVE, TRIP, TERMINAL, REPORT, LEARN, COMPONENT, ECU_INFO, CLEAR_FAULT, MONITOR, SETTINGS, NO_SCAN }
enum class LinkType { BLUETOOTH, WIFI }

/** Status koneksi yang ditampilkan di dashboard. */
enum class ConnState(val label: String) {
    DISCONNECTED("Tidak terhubung"),
    CONNECTING("Menghubungkan..."),
    ADAPTER_ONLY("Adaptor terhubung, ECU belum merespon"),
    CONNECTED("Terhubung ke ECU"),
}

data class BtDevice(val name: String, val address: String, val paired: Boolean = true)

data class LiveValue(val def: PidDef, val value: Double? = null, val min: Double? = null, val max: Double? = null) {
    fun update(v: Double?): LiveValue = if (v == null) copy(value = null) else copy(
        value = v,
        min = if (min == null || v < min) v else min,
        max = if (max == null || v > max) v else max,
    )
}

data class EcuInfo(
    val ecuReady: Boolean = false,
    val adapter: String = "",
    val adapterVersion: String = "",
    val profileName: String = "",
    val protocol: String = "",
    val voltage: String = "",
    val message: String = "",
)

class ScannerViewModel(app: Application) : AndroidViewModel(app) {

    private val prefs = Prefs(app)

    // ---------------------------------------------------------------- Bahasa & panduan per menu
    /** null = belum memilih bahasa (layar pemilih bahasa ditampilkan saat pertama dibuka). */
    var lang by mutableStateOf(Lang.fromCode(prefs.language).also { I18n.lang = it ?: Lang.ID })
        private set

    fun setLanguage(l: Lang) {
        I18n.lang = l
        prefs.language = l.code
        lang = l
        if (connState == ConnState.DISCONNECTED) status = tr("Belum terhubung")
    }

    /** Bahasa yang disarankan dari bahasa sistem HP. */
    val suggestedLang: Lang
        get() = when (java.util.Locale.getDefault().language) {
            "in", "id" -> Lang.ID
            "ja" -> Lang.JA
            else -> Lang.EN
        }

    var autoGuide by mutableStateOf(prefs.autoGuide)
        private set
    private var seenGuides by mutableStateOf(prefs.seenGuides)

    /** Strip panduan di atas layar menu: terbuka atau tertutup. */
    var guideExpanded by mutableStateOf(false)

    /** Waktu tunggu koneksi 3× lebih lama untuk adaptor/ECU yang lambat. */
    var slowAdapter by mutableStateOf(prefs.slowAdapter)
        private set

    var customInit by mutableStateOf(prefs.customInit)
        private set
    var tryAllProtocols by mutableStateOf(prefs.tryAllProtocols)
        private set

    fun changeCustomInit(t: String) { customInit = t; prefs.customInit = t }
    fun changeTryAllProtocols(on: Boolean) { tryAllProtocols = on; prefs.tryAllProtocols = on }

    fun changeSlowAdapter(on: Boolean) { slowAdapter = on; prefs.slowAdapter = on; obd?.slowMode = on }

    fun changeAutoGuide(on: Boolean) { autoGuide = on; prefs.autoGuide = on }

    fun resetGuides() { seenGuides = emptySet(); prefs.seenGuides = emptySet() }

    private var _screen by mutableStateOf(Screen.HOME)

    var screen: Screen
        get() = _screen
        set(value) {
            _screen = value
            // Panduan langkah terbuka otomatis saat menu pertama kali dibuka.
            guideExpanded = autoGuide && value != Screen.HOME && value.name !in seenGuides
            if (value != Screen.HOME && value.name !in seenGuides) {
                seenGuides = seenGuides + value.name
                prefs.seenGuides = seenGuides
            }
            if (value != Screen.MONITOR) stopMonitor()
        }

    /** Pop-up Cara Pakai: tampil otomatis saat aplikasi pertama kali dibuka. */
    var showGuide by mutableStateOf(!prefs.guideSeen)
        private set

    fun openGuide() { showGuide = true }

    fun closeGuide() {
        showGuide = false
        prefs.guideSeen = true
    }
    var busy by mutableStateOf(false)
        private set
    var status by mutableStateOf(tr("Belum terhubung"))
        private set
    val log = mutableStateListOf<String>()

    // ---------------------------------------------------------------- Kendaraan
    var vehicle by mutableStateOf(prefs.loadVehicle())
        private set
    var detected by mutableStateOf<DetectedVehicle?>(null)
        private set

    fun updateVehicle(v: VehicleSelection) {
        vehicle = v
        prefs.saveVehicle(v)
        obd?.make = v.make
    }

    fun setMake(m: Make) {
        if (m == vehicle.make) return
        val defaultMarket = if (m.toyotaGroup) vehicle.market else Market.STANDARD
        updateVehicle(vehicle.copy(make = m, market = defaultMarket, model = ""))
    }

    /** Pakai merk & tahun hasil baca VIN. */
    fun applyDetected() {
        val info = detected?.vinInfo ?: return
        updateVehicle(
            vehicle.copy(
                make = info.make ?: vehicle.make,
                year = info.modelYear?.toString() ?: vehicle.year,
            ),
        )
    }

    // ---------------------------------------------------------------- Adapter
    var linkType by mutableStateOf(LinkType.valueOf(prefs.linkType))
        private set
    var pairedDevices by mutableStateOf<List<BtDevice>>(emptyList())
        private set
    var discovered by mutableStateOf<List<BtDevice>>(emptyList())
        private set
    var discovering by mutableStateOf(false)
        private set
    var selectedAddress by mutableStateOf(prefs.adapterAddress)
        private set
    var wifiHost by mutableStateOf(prefs.wifiHost)
        private set
    var wifiPort by mutableStateOf(prefs.wifiPort)
        private set
    var forcedProfileId by mutableStateOf(prefs.forcedProfile)
        private set

    fun setLink(t: LinkType) { linkType = t; prefs.linkType = t.name }
    fun selectAdapter(address: String) { selectedAddress = address; prefs.adapterAddress = address }
    fun setWifi(host: String, port: String) { wifiHost = host; wifiPort = port; prefs.wifiHost = host; prefs.wifiPort = port }
    fun setForcedProfile(id: String?) { forcedProfileId = id; prefs.forcedProfile = id }

    val selectedAdapterName: String
        get() = when (linkType) {
            LinkType.WIFI -> "Wi-Fi $wifiHost:$wifiPort"
            LinkType.BLUETOOTH -> pairedDevices.firstOrNull { it.address == selectedAddress }?.name
                ?: selectedAddress ?: tr("Belum dipilih")
        }

    var connState by mutableStateOf(ConnState.DISCONNECTED)
        private set
    val connected: Boolean get() = connState == ConnState.CONNECTED || connState == ConnState.ADAPTER_ONLY
    var ecuInfo by mutableStateOf(EcuInfo())
        private set

    // ---------------------------------------------------------------- Hasil fitur
    var health by mutableStateOf<HealthReport?>(null)
        private set
    var storedDtcs by mutableStateOf<List<DtcCode>?>(null)
        private set
    var pendingDtcs by mutableStateOf<List<DtcCode>?>(null)
        private set
    var dtcMessage by mutableStateOf("")
        private set
    var freezeFrame by mutableStateOf<FreezeFrame?>(null)
        private set
    var checkResults by mutableStateOf<List<CheckResult>?>(null)
        private set
    val liveValues = mutableStateListOf<LiveValue>()
    var liveRunning by mutableStateOf(false)
        private set

    // Laporan lengkap
    var report by mutableStateOf<ScanReport?>(null)
        private set
    var reportFile by mutableStateOf<File?>(null)
        private set

    // Optimalkan Kendaraan (AI Optimizer)
    private var optSession: OptimizeSession? = null
    var optItems by mutableStateOf<List<OptItem>>(emptyList())
        private set
    var optReport by mutableStateOf<AiReport?>(null)
        private set
    var optBusy by mutableStateOf(false)
        private set
    var optStatus by mutableStateOf("")
        private set
    var optScanned by mutableStateOf(false)
        private set
    var optSpecName by mutableStateOf("")
        private set
    var testRunning by mutableStateOf(false)
        private set
    var testSecondsLeft by mutableStateOf(0)
        private set
    var testRpm by mutableStateOf<Double?>(null)
        private set
    var testValid by mutableStateOf(0)
        private set
    var testResult by mutableStateOf<Test2500Result?>(null)
        private set
    var testMessage by mutableStateOf("")
        private set

    // Perekam perjalanan
    var tripRunning by mutableStateOf(false)
        private set
    var tripRows by mutableStateOf(0)
        private set
    var tripCondition by mutableStateOf("")
        private set
    var tripMaxSpeed by mutableStateOf(0.0)
        private set
    var tripSeconds by mutableStateOf(0.0)
        private set
    val tripEvents = mutableStateListOf<String>()
    private var tripLog: TripLog? = null
    private var tripJob: Job? = null

    private var client: ElmClient? = null
    private var obd: ObdService? = null
    private var liveJob: Job? = null
    private var keepAliveJob: Job? = null
    private var connectJob: Job? = null
    private var pairing: BluetoothPairing? = null

    private val timeFmt = SimpleDateFormat("HH:mm:ss", Locale.US)

    private fun addLog(line: String) {
        val stamped = "${timeFmt.format(Date())}  $line"
        viewModelScope.launch(Dispatchers.Main.immediate) {
            log.add(stamped)
            while (log.size > 600) log.removeAt(0)
        }
    }

    private fun currentYear(): Int = Calendar.getInstance().get(Calendar.YEAR)

    // ---------------------------------------------------------------- Bluetooth: daftar & pairing

    private val adapterKeywords = listOf("OBD", "ELM", "VLINK", "V-LINK", "VGATE", "ICAR", "KONNWEI", "SCAN", "OBDII")

    private fun looksLikeObd(name: String) = adapterKeywords.any { name.uppercase().contains(it) }

    @SuppressLint("MissingPermission")
    fun loadPairedDevices() {
        try {
            val adapter = getApplication<Application>().getSystemService(BluetoothManager::class.java)?.adapter
            if (adapter == null) { status = tr("Perangkat ini tidak punya Bluetooth"); return }
            if (!adapter.isEnabled) { status = tr("Bluetooth mati. Nyalakan dulu Bluetooth."); return }
            pairedDevices = adapter.bondedDevices
                .map { BtDevice(it.name ?: tr("(tanpa nama)"), it.address) }
                .sortedByDescending { looksLikeObd(it.name) }
            if (selectedAddress == null || pairedDevices.none { it.address == selectedAddress }) {
                pairedDevices.firstOrNull { looksLikeObd(it.name) }?.let { selectAdapter(it.address) }
            }
        } catch (e: SecurityException) {
            status = tr("Izin Bluetooth belum diberikan")
        }
    }

    private fun pairingHelper(): BluetoothPairing = pairing ?: BluetoothPairing(
        getApplication<Application>(),
        onFound = { name, address ->
            if (pairedDevices.none { it.address == address } && discovered.none { it.address == address }) {
                discovered = (discovered + BtDevice(name, address, paired = false)).sortedByDescending { looksLikeObd(it.name) }
            }
        },
        onBondChanged = { address, bonded ->
            loadPairedDevices()
            if (bonded) {
                discovered = discovered.filter { it.address != address }
                selectAdapter(address)
                status = tr("Pairing berhasil. Tekan CONNECT.")
            } else {
                status = tr("Pairing dibatalkan/gagal. Coba lagi (PIN umum: 1234 atau 0000).")
            }
        },
        onDiscoveryFinished = { discovering = false; loadPairedDevices() },
    ).also { pairing = it }

    fun startDiscovery() {
        discovered = emptyList()
        val err = try { pairingHelper().startDiscovery() } catch (e: SecurityException) { tr("Izin Bluetooth belum diberikan") }
        discovering = err == null
        status = err ?: tr("Mencari adaptor di sekitar... (pastikan adaptor tercolok & menyala)")
        // Beberapa HP (mis. Xiaomi) tidak selalu mengirim "pencarian selesai": hentikan otomatis.
        if (err == null) viewModelScope.launch {
            delay(20_000)
            if (discovering) {
                stopDiscovery()
                loadPairedDevices()
                status = tr("Pencarian selesai. Adaptor yang sudah di-pair ada di daftar \"Sudah di-pair\".")
            }
        }
    }

    fun stopDiscovery() {
        pairing?.stopDiscovery()
        discovering = false
    }

    fun pair(address: String) {
        val err = try { pairingHelper().pair(address) } catch (e: SecurityException) { tr("Izin Bluetooth belum diberikan") }
        status = err ?: tr("Masukkan PIN adaptor di dialog Android (umumnya 1234 atau 0000).")
    }

    // ---------------------------------------------------------------- Connect / Disconnect

    fun connect() {
        if (busy || connState == ConnState.CONNECTING || connected) return
        stopDiscovery()
        connectJob = viewModelScope.launch {
            busy = true
            connState = ConnState.CONNECTING
            try {
                status = tr("Menghubungkan ke adaptor...")
                val transport: Transport = withContext(Dispatchers.IO) {
                    when (linkType) {
                        LinkType.BLUETOOTH -> {
                            val address = selectedAddress ?: throw IllegalStateException(tr("Pilih adaptor Bluetooth dulu"))
                            val adapter = getApplication<Application>().getSystemService(BluetoothManager::class.java)?.adapter
                                ?: throw IllegalStateException(tr("Bluetooth tidak tersedia"))
                            BluetoothTransport.connect(adapter, address)
                        }
                        LinkType.WIFI -> WifiTransport.connect(
                            getApplication<Application>(), wifiHost.trim(), wifiPort.trim().toIntOrNull() ?: 35000,
                        )
                    }
                }
                addLog("Adaptor terhubung: ${transport.name}")
                val elm = ElmClient(transport) { addLog(it) }
                val service = ObdService(elm).also { it.make = vehicle.make; it.slowMode = slowAdapter }
                client = elm
                obd = service

                // Beri waktu adaptor clone siap setelah socket terbuka, lalu pastikan adaptor membalas.
                delay(600)
                status = tr("Memeriksa adaptor ELM327...")
                val version = service.probeAdapter()
                if (version == null) {
                    addLog("Adaptor tidak membalas ATZ/ATI sama sekali")
                    throw IllegalStateException(tr("Adaptor terhubung lewat Bluetooth, tetapi tidak membalas perintah. Cabut lalu colok lagi adaptor, matikan-nyalakan Bluetooth HP, lalu coba lagi. Pastikan adaptor adalah ELM327 Bluetooth klasik (bukan versi BLE/iOS)."))
                }
                addLog("Adaptor membalas: $version")

                val (custom, rejected) = Profiles.custom(customInit)
                if (rejected.isNotEmpty()) addLog("Init kustom: perintah ditolak SafetyGuard: ${rejected.joinToString()}")
                val order = listOfNotNull(custom) + Profiles.orderFor(vehicle.make, vehicle.market, forcedProfileId) +
                    (if (tryAllProtocols) Profiles.PROTOCOL_SWEEP else emptyList())
                var info = EcuInfo(adapter = transport.name, adapterVersion = version, message = tr("ECU belum merespon"))
                val results = mutableListOf<String>()
                for ((i, p) in order.withIndex()) {
                    status = trf("Mencoba profil %s/%s: %s", i + 1, order.size, p.name)
                    val r = service.initialize(p)
                    results += r.message
                    addLog((if (r.ok) "BERHASIL: " else "Gagal: ") + "${p.name} — ${r.message}")
                    info = EcuInfo(
                        ecuReady = r.ok,
                        adapter = transport.name,
                        adapterVersion = r.adapterVersion,
                        profileName = p.name,
                        protocol = r.protocol,
                        voltage = r.voltage,
                        message = r.message,
                    )
                    if (r.ok) break
                }
                ecuInfo = info
                val kLineFailedAll = !info.ecuReady && results.isNotEmpty() && results.all { it.contains("BUS INIT") || it.contains("tidak merespon") }
                if (info.ecuReady) {
                    connState = ConnState.CONNECTED
                    status = tr("Membaca identitas kendaraan...")
                    detected = try { service.readVehicleInfo(currentYear()) } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) { null }
                    startKeepAlive()
                    status = tr("Terhubung ke ECU mesin")
                } else {
                    connState = ConnState.ADAPTER_ONLY
                    status = if (service.isoBaud9600Ignored) tr("Adaptor ini mengabaikan perintah ATIB96 (membalas \"KBusBaud=10400\"), jadi tidak bisa berkomunikasi 9600 baud yang dipakai ECU Toyota JDM. Ini batasan firmware adaptor tiruan, bukan pengaturan aplikasi. Gunakan adaptor yang benar-benar mendukung ATIB96, mis. OBDLink LX/MX+ atau ELM327 v1.5 chip PIC18F25K80 asli.")
                        else if (kLineFailedAll) tr("Semua profil gagal (BUS INIT / tidak ada respon). Coba: 1) hidupkan mesin lalu CONNECT lagi; 2) bila tetap gagal, kemungkinan adaptor ELM327 murah ini hanya mendukung CAN dan tidak punya jalur K-line (pin 7) yang dipakai Toyota JDM sebelum ± 2009 — gunakan adaptor yang mendukung K-line/KWP (mis. ELM327 v1.5 chip PIC18F25K80, OBDLink, Vgate iCar Pro).")
                        else tr("Adaptor terhubung, tapi ECU tidak merespon. Pastikan kunci kontak ON, cek merk & pasar kendaraan, lalu DISCONNECT dan CONNECT lagi.")
                }
                liveValues.clear()
            } catch (e: CancellationException) {
                closeConnection()
                throw e
            } catch (e: Exception) {
                status = trf("Gagal: %s", e.message)
                addLog("Kesalahan: ${e.message}")
                closeConnection()
            } finally {
                busy = false
            }
        }
    }

    fun disconnect() {
        connectJob?.cancel()
        connectJob = null
        stopLive()
        stopTrip()
        closeConnection()
        busy = false
        status = tr("Koneksi diputus")
        screen = Screen.HOME
    }

    private fun startKeepAlive() {
        keepAliveJob?.cancel()
        keepAliveJob = viewModelScope.launch {
            while (isActive) {
                delay(1_000)
                val s = obd ?: break
                if (!busy && !optBusy && !toolBusy && !liveRunning && !tripRunning && !monRunning) {
                    try { s.keepAliveIfIdle() } catch (e: CancellationException) { throw e } catch (_: Exception) { }
                }
            }
        }
    }

    private fun closeConnection() {
        keepAliveJob?.cancel()
        keepAliveJob = null
        client?.close()
        client = null
        obd = null
        connState = ConnState.DISCONNECTED
        ecuInfo = EcuInfo()
        detected = null
        health = null
        storedDtcs = null
        pendingDtcs = null
        freezeFrame = null
        checkResults = null
        optSession = null
        optItems = emptyList()
        optReport = null
        optScanned = false
        optStatus = ""
        cancelTool()
        ecuIdentity = null
        resetClearFault()
        stopMonitor()
        monitorEngine = null
        monReadings.clear()
    }

    // ---------------------------------------------------------------- Fitur diagnosa

    private fun runTask(label: String, block: suspend (ObdService) -> Unit) {
        val service = obd ?: return
        if (busy || optBusy || toolBusy) return
        viewModelScope.launch {
            busy = true
            status = label
            try {
                block(service)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                status = trf("Gagal: %s", e.message)
                addLog("Kesalahan: ${e.message}")
            } finally {
                busy = false
            }
        }
    }

    fun runHealthReport() = runTask(tr("Memindai sistem (Health Report)...")) { s ->
        health = s.healthReport()
        status = tr("Health Report selesai")
    }

    fun readDtcs() = runTask(tr("Membaca kode kerusakan...")) { s ->
        val stored = s.readDtcs(0x03)
        val pending = try { s.readDtcs(0x07) } catch (e: CancellationException) { throw e } catch (e: Exception) { emptyList() }
        storedDtcs = Dtc.withDescriptions(stored, vehicle.make)
        pendingDtcs = Dtc.withDescriptions(pending, vehicle.make)
        dtcMessage = if (stored.isEmpty() && pending.isEmpty()) tr("Tidak ada kode kerusakan") else ""
        status = tr("Selesai membaca kode")
    }

    /** Dipanggil setelah pengguna konfirmasi. ObdService menolak bila mesin hidup. */
    fun clearDtcs() = runTask(tr("Menghapus kode kerusakan...")) { s ->
        val ok = s.clearDtcs()
        dtcMessage = if (ok) tr("Kode berhasil dihapus. Lampu Check Engine akan mati bila masalah sudah diperbaiki.")
        else tr("ECU tidak mengonfirmasi penghapusan.")
        storedDtcs = Dtc.withDescriptions(s.readDtcs(0x03), vehicle.make)
        pendingDtcs = Dtc.withDescriptions(
            try { s.readDtcs(0x07) } catch (e: CancellationException) { throw e } catch (e: Exception) { emptyList() },
            vehicle.make,
        )
        freezeFrame = null
        report = null
        status = dtcMessage
    }

    fun readFreezeFrame() = runTask(tr("Membaca Freeze Frame...")) { s ->
        freezeFrame = s.readFreezeFrame()
        status = tr("Freeze Frame selesai")
    }

    fun runQuickCheck() = runTask(tr("Analisa cepat: membaca sensor...")) { s ->
        val samples = (1..3).map { s.readValues(QuickCheck.PIDS) }
        val volts = QuickCheck.parseVoltage(s.readVoltage())
        checkResults = QuickCheck.evaluate(QuickCheck.average(samples), volts)
        status = tr("Analisa selesai")
    }

    fun healthText(): String = health?.let { ReportFormatter.format(it, vehicle.title) } ?: ""

    // ---------------------------------------------------------------- Scan lengkap + PDF

    fun runFullScan() {
        stopLive()
        stopTrip()
        report = null
        reportFile = null
        runTask(tr("Memulai scan lengkap...")) { s ->
            val data = FullScanner(s).run(
                vehicle = vehicle,
                adapter = listOf(ecuInfo.adapter, ecuInfo.adapterVersion).filter { it.isNotBlank() }.joinToString(" "),
                profileName = ecuInfo.profileName,
                currentYear = currentYear(),
                cachedDetected = detected,
            ) { msg -> status = msg }
            val r = ScanReportBuilder.build(data)
            report = r
            status = tr("Membuat PDF...")
            reportFile = withContext(Dispatchers.IO) {
                val bytes = PdfReportRenderer.render(r)
                val dir = File(getApplication<Application>().cacheDir, "reports").apply { mkdirs() }
                File(dir, ReportText.fileName(r)).apply { writeBytes(bytes) }
            }
            status = tr("Scan lengkap & PDF selesai")
        }
    }

    fun whatsappText(): String = report?.let { ReportText.whatsappSummary(it) } ?: ""

    // ---------------------------------------------------------------- Optimalkan Kendaraan

    private fun runOpt(label: String, block: suspend (OptimizeSession) -> Unit) {
        val s = optSession ?: return
        if (busy || optBusy || toolBusy) return
        viewModelScope.launch {
            optBusy = true
            optStatus = label
            try {
                block(s)
                optItems = s.items
                optReport = s.report
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                optStatus = trf("Gagal: %s", e.message)
                addLog("Kesalahan optimasi: ${e.message}")
            } finally {
                optBusy = false
            }
        }
    }

    /** Langkah 1–2: pindai semua item lalu analisa AI. */
    fun startOptimize() {
        val service = obd ?: return
        if (busy || optBusy || toolBusy) return
        stopLive()
        stopTrip()
        val session = OptimizeSession(service, vehicle)
        optSession = session
        optSpecName = session.spec.name
        optItems = session.items
        optReport = null
        optScanned = false
        testResult = null
        testMessage = ""
        runOpt(tr("Memulai pemindaian...")) { s ->
            s.scan { items, msg ->
                optItems = items
                optStatus = msg
            }
            optScanned = true
            optStatus = tr("Pemindaian & analisa AI selesai")
        }
    }

    /** Langkah 4: baca ulang satu item setelah perbaikan. */
    fun verifyOptItem(id: String) = runOpt(tr("Verifikasi...")) { s ->
        val item = s.verify(id)
        optStatus = "${tr(item.title)}: ${tr(item.state.label)}"
    }

    fun verifyAllOpt() = runOpt(tr("Verifikasi semua item...")) { s ->
        s.verifyAll { items, msg -> optItems = items; optStatus = msg }
    }

    /** Hapus kode setelah perbaikan (sudah dikonfirmasi pengguna; ditolak bila mesin hidup). */
    fun clearCodesOpt() = runOpt(tr("Menghapus kode...")) { s ->
        optStatus = if (s.clearCodesAfterRepair()) tr("Kode dihapus. Lakukan uji jalan, lalu Verifikasi.")
        else tr("ECU tidak mengonfirmasi penghapusan kode.")
    }

    /** Tes 2500 rpm: pengguna menahan pedal gas, aplikasi hanya membaca. */
    fun runTest2500() = runOpt(tr("Tes 2500 rpm berjalan...")) { s ->
        testRunning = true
        testResult = null
        testMessage = ""
        try {
            val r = s.runTest2500 { left, rpm, valid ->
                testSecondsLeft = left; testRpm = rpm; testValid = valid
            }
            testResult = r
            testMessage = if (r == null) tr("Data kurang: tahan putaran di 2.200–2.800 rpm lebih lama, lalu ulangi.")
            else tr("Selesai. Hasil sudah dimasukkan ke analisa AI.")
        } finally {
            testRunning = false
        }
    }

    fun optimizeShareText(): String {
        val r = optReport ?: return ""
        return AiAdvisor.shareText(vehicle.title, optItems, r)
    }


    // ================================================================ 4 menu servis (aman, baca saja)

    /** Proses interaktif panjang (Engine Learning, Uji Komponen). Bukan dialog modal. */
    var toolBusy by mutableStateOf(false)
        private set
    private var toolJob: Job? = null

    fun cancelTool() {
        toolJob?.cancel()
        toolJob = null
        toolBusy = false
        phaseGate?.cancel()
        phaseGate = null
        compWaitingPhase = -1
    }

    private fun launchTool(block: suspend (ObdService) -> Unit) {
        val s = obd ?: return
        if (busy || optBusy || toolBusy) return
        stopLive(); stopTrip()
        toolJob = viewModelScope.launch {
            toolBusy = true
            try {
                block(s)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                status = trf("Gagal: %s", e.message)
                addLog("Kesalahan: ${e.message}")
            } finally {
                toolBusy = false
            }
        }
    }

    // ---------------------------------------------------------------- 1. Engine Learning
    val learnProcedure: LearnProcedure get() = LearningProcedures.forMake(vehicle.make)
    var learnIndex by mutableStateOf(0)
        private set
    var learnProgress by mutableStateOf<StepProgress?>(null)
        private set
    var learnVerdict by mutableStateOf<LearnVerdict?>(null)
        private set
    private var learnUserDone = false

    fun learnReset() {
        cancelTool()
        learnIndex = 0; learnProgress = null; learnVerdict = null
    }

    /** CONFIRM: pengguna sudah melakukan instruksi. Langkah lain: mulai pemantauan. */
    fun learnRunCurrent() {
        val proc = learnProcedure
        val step = proc.steps.getOrNull(learnIndex) ?: return
        if (step.kind == LearnKind.CONFIRM) {
            learnIndex++; learnProgress = null
            return
        }
        launchTool { s ->
            learnUserDone = false
            learnProgress = StepProgress(0f, tr("Memulai..."), false)
            val session = LearningSession(s, vehicle)
            val v = session.runStep(step, { learnUserDone }) { p -> learnProgress = p }
            if (v != null) learnVerdict = v
            learnIndex++
        }
    }

    fun learnUserFinished() { learnUserDone = true }

    // ---------------------------------------------------------------- 2. Uji Komponen (pengganti Actuator Test)
    var compResult by mutableStateOf<TestResult?>(null)
        private set
    var compAbort by mutableStateOf<String?>(null)
        private set
    var compRunning by mutableStateOf<TestId?>(null)
        private set
    var lastCompId by mutableStateOf<TestId?>(null)
        private set
    var compProgress by mutableStateOf<RunProgress?>(null)
        private set
    /** Indeks fase yang menunggu tombol "Mulai" dari pengguna; -1 bila tidak menunggu. */
    var compWaitingPhase by mutableStateOf(-1)
        private set
    private var phaseGate: CompletableDeferred<Unit>? = null

    fun compDefinitions(): List<ComponentTestDef> {
        val sup = obd?.supportedPids ?: emptySet()
        val useLambda = 0x14 !in sup && (0x34 in sup || 0x24 in sup)
        return ComponentTests.definitions(useLambda)
    }

    fun compStart(def: ComponentTestDef) {
        launchTool { s ->
            compResult = null; compAbort = null; compProgress = null
            compRunning = def.id
            lastCompId = def.id
            try {
                val (samples, abort) = ComponentTester(s).run(def, { i, _ ->
                    val gate = CompletableDeferred<Unit>()
                    phaseGate = gate
                    compWaitingPhase = i
                    gate.await()
                    compWaitingPhase = -1
                }) { p -> compProgress = p }
                if (abort != null) compAbort = abort
                else compResult = ComponentTests.evaluate(def.id, samples, Specs.forVehicle(vehicle))
            } finally {
                compRunning = null
                compWaitingPhase = -1
            }
        }
    }

    fun compContinue() { phaseGate?.complete(Unit) }

    fun compStop() { cancelTool(); compRunning = null }

    // ---------------------------------------------------------------- 3. ECU Info & Update (pengganti Reprogramming)
    var ecuIdentity by mutableStateOf<EcuIdentity?>(null)
        private set

    fun readEcuIdentity() = runTask(tr("Membaca identitas & Calibration ID ECU...")) { s ->
        ecuIdentity = s.readEcuIdentity()
        status = tr("Data ECU terbaca")
    }

    fun ecuShareText(): String = ecuIdentity?.let {
        EcuIdentityParser.shareText(vehicle.title, it, EcuIdentityParser.updatePath(vehicle.make))
    } ?: ""

    // ---------------------------------------------------------------- 4. Clear Fault ECU (terpandu)
    var cfBackup by mutableStateOf<ClearBackup?>(null)
        private set
    var cfChecks by mutableStateOf<List<ClearCheck>?>(null)
        private set
    var cfResult by mutableStateOf<ClearResult?>(null)
        private set

    fun resetClearFault() { cfBackup = null; cfChecks = null; cfResult = null }

    /** Langkah 1–2: cadangkan kode + Freeze Frame, lalu cek syarat. Tidak menghapus apa pun. */
    fun cfPrepare() {
        resetClearFault()
        runTask(tr("Mencadangkan kode & Freeze Frame...")) { s ->
            val flow = ClearFaultFlow(s, vehicle.make)
            cfBackup = flow.backup()
            status = tr("Memeriksa syarat...")
            cfChecks = flow.preChecks()
            status = tr("Siap")
        }
    }

    fun cfRecheck() = runTask(tr("Memeriksa syarat...")) { s ->
        cfChecks = ClearFaultFlow(s, vehicle.make).preChecks()
    }

    /** Langkah 3–4: dipanggil setelah konfirmasi pengguna. */
    fun cfClear() {
        val backup = cfBackup ?: return
        if (cfChecks?.any { it.blocking && !it.ok } != false) return
        runTask(tr("Menghapus kode & memverifikasi...")) { s ->
            cfResult = ClearFaultFlow(s, vehicle.make).clearAndVerify(backup)
            storedDtcs = null; pendingDtcs = null; freezeFrame = null; report = null
            status = tr("Clear Fault selesai")
        }
    }

    fun cfBackupText(): String = cfBackup?.let { ClearFaultFlow.textOf(vehicle.title, it) } ?: ""


    // ================================================================ Monitoring Real-Time
    private var monitorEngine: MonitorEngine? = null
    private var monitorJob: Job? = null
    val monReadings = mutableStateListOf<MonReading>()
    var monRunning by mutableStateOf(false)
        private set
    var monRate by mutableStateOf(0.0)
        private set
    var monSpecName by mutableStateOf("")
        private set
    var monO2Unit by mutableStateOf("V")
        private set

    fun monEngine(): MonitorEngine? = monitorEngine

    fun startMonitor() {
        val s = obd ?: return
        if (monRunning || busy || optBusy || toolBusy) return
        stopLive(); stopTrip()
        val spec = Specs.forVehicle(vehicle)
        val engine = monitorEngine ?: MonitorEngine(s, spec).also { monitorEngine = it }
        monSpecName = spec.name
        monO2Unit = engine.unitFor(MonId.O2)
        monitorJob = viewModelScope.launch {
            monRunning = true
            try {
                var t0 = System.currentTimeMillis()
                var count = 0
                while (isActive) {
                    count += engine.tick()
                    monReadings.clear()
                    monReadings.addAll(engine.readings.values)
                    val now = System.currentTimeMillis()
                    if (now - t0 >= 2_000) {
                        monRate = count * 1000.0 / (now - t0)
                        t0 = now; count = 0
                    }
                    delay(20)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                status = trf("Monitoring berhenti: %s", e.message)
                addLog("Kesalahan monitoring: ${e.message}")
            } finally {
                monRunning = false
            }
        }
    }

    fun stopMonitor() {
        monitorJob?.cancel()
        monitorJob = null
        monRunning = false
    }

    fun resetMonitorMinMax() {
        val e = monitorEngine ?: return
        e.resetMinMax()
        monReadings.clear()
        monReadings.addAll(e.readings.values)
    }

    // ---------------------------------------------------------------- Live data

    fun startLive() {
        val s = obd ?: return
        if (liveRunning) return
        stopTrip()
        liveJob = viewModelScope.launch {
            liveRunning = true
            try {
                if (liveValues.isEmpty()) {
                    val supported = s.supportedPids
                    var defs = Pids.all.filter { it.pid in supported }
                    if (defs.isEmpty()) defs = Pids.all.filter { it.pid in Pids.FALLBACK }
                    liveValues.addAll(defs.map { LiveValue(it) })
                }
                status = tr("Live data berjalan")
                while (isActive) {
                    for (i in liveValues.indices) {
                        if (!isActive) break
                        val item = liveValues[i]
                        val v = s.readPid(item.def)
                        liveValues[i] = item.update(v)
                    }
                    delay(50)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                status = trf("Live data berhenti: %s", e.message)
                addLog("Kesalahan live data: ${e.message}")
            } finally {
                liveRunning = false
            }
        }
    }

    fun stopLive() {
        liveJob?.cancel()
        liveJob = null
        liveRunning = false
    }

    fun resetMinMax() {
        for (i in liveValues.indices) liveValues[i] = LiveValue(liveValues[i].def, liveValues[i].value)
    }

    // ---------------------------------------------------------------- Perekam perjalanan

    fun startTrip() {
        val s = obd ?: return
        if (tripRunning) return
        stopLive()
        tripJob = viewModelScope.launch {
            tripRunning = true
            tripEvents.clear()
            val supported = s.supportedPids
            var defs = TripLog.PIDS.mapNotNull { Pids.byPid[it] }.filter { supported.isEmpty() || it.pid in supported }
            if (defs.isEmpty()) defs = Pids.all.filter { it.pid in Pids.FALLBACK }
            val log = TripLog(defs, System.currentTimeMillis())
            tripLog = log
            var lastCheck = 0L
            var lastMil: Boolean? = null
            var knownCodes = emptySet<String>()
            val make = vehicle.make

            fun event(text: String) {
                val now = System.currentTimeMillis()
                log.addEvent(now, text)
                val t = log.seconds(now).toInt()
                tripEvents.add(String.format(Locale.US, "%02d:%02d  %s", t / 60, t % 60, text))
            }

            try {
                status = tr("Perekam perjalanan berjalan")
                while (isActive) {
                    val values = s.readValues(defs.map { it.pid })
                    val now = System.currentTimeMillis()
                    log.addRow(now, values)
                    tripRows = log.rowCount
                    tripCondition = log.conditionText()
                    tripMaxSpeed = log.maxSpeed
                    tripSeconds = log.seconds(now)

                    if (now - lastCheck >= 10_000) {
                        lastCheck = now
                        val mon = try { s.readMonitorStatus() } catch (e: CancellationException) { throw e } catch (e: Exception) { null }
                        val stored = try { s.readDtcs(0x03) } catch (e: CancellationException) { throw e } catch (e: Exception) { emptyList() }
                        val pending = try { s.readDtcs(0x07) } catch (e: CancellationException) { throw e } catch (e: Exception) { emptyList() }
                        val codes = (stored + pending).toSet()
                        val cond = log.conditionText()
                        if (lastMil == null) {
                            event(trf("Mulai merekam. Lampu Check Engine: %s", if (mon?.milOn == true) tr("MENYALA") else tr("mati")) +
                                if (codes.isEmpty()) tr(", tidak ada kode.") else trf(", kode: %s", codes.joinToString()))
                        } else {
                            if (mon?.milOn == true && lastMil == false) {
                                event("⚠ " + trf("LAMPU CHECK ENGINE MENYALA saat %s. Kode: %s", cond, stored.joinToString().ifEmpty { "-" }))
                            }
                            val newCodes = codes - knownCodes
                            if (newCodes.isNotEmpty()) {
                                event("⚠ " + trf("Kode baru: %s saat %s", newCodes.joinToString { "$it (${Dtc.describe(it, make)})" }, cond))
                            }
                        }
                        lastMil = mon?.milOn ?: lastMil ?: false
                        knownCodes = knownCodes + codes
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                status = trf("Perekam berhenti: %s", e.message)
                addLog("Kesalahan perekam: ${e.message}")
                event(trf("Perekam berhenti karena kesalahan: %s", e.message))
            } finally {
                tripRunning = false
            }
        }
    }

    fun stopTrip() {
        tripJob?.cancel()
        tripJob = null
        tripRunning = false
    }

    fun writeTripCsv(): File? {
        val log = tripLog ?: return null
        if (log.rowCount == 0) return null
        val dir = File(getApplication<Application>().cacheDir, "logs").apply { mkdirs() }
        val name = "rekaman_" + SimpleDateFormat("yyyyMMdd_HHmm", Locale.US).format(Date()) + ".csv"
        return File(dir, name).apply { writeText(log.toCsv()) }
    }

    // ---------------------------------------------------------------- Terminal

    /** Kirim perintah manual. SafetyGuard di ElmClient tetap memblokir perintah berbahaya. */
    fun sendRaw(command: String) {
        val elm = client ?: return
        val cmd = command.trim().uppercase()
        if (cmd.isEmpty()) return
        viewModelScope.launch {
            try {
                elm.send(cmd, 10_000)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                addLog("Kesalahan: ${e.message}")
            }
        }
    }

    fun goBack() {
        if (screen == Screen.LIVE) stopLive()
        if (screen == Screen.LEARN || screen == Screen.COMPONENT) cancelTool()
        screen = Screen.HOME
    }

    override fun onCleared() {
        stopMonitor()
        stopLive()
        stopTrip()
        pairing?.release()
        client?.close()
        super.onCleared()
    }
}
