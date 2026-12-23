package com.santech.autoscanid.ui

import com.santech.autoscanid.i18n.tr
import com.santech.autoscanid.i18n.trf
import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.key
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.core.content.ContextCompat
import androidx.lifecycle.viewmodel.compose.viewModel
import com.santech.autoscanid.elm.Profiles
import com.santech.autoscanid.guide.UsageGuide
import com.santech.autoscanid.i18n.I18n
import com.santech.autoscanid.optimize.Confidence
import com.santech.autoscanid.optimize.OptItem
import com.santech.autoscanid.optimize.OptState
import com.santech.autoscanid.obd.CheckLevel
import com.santech.autoscanid.obd.CheckResult
import com.santech.autoscanid.obd.Dtc
import com.santech.autoscanid.obd.DtcCode
import com.santech.autoscanid.obd.RepairGuide
import com.santech.autoscanid.report.Severity
import com.santech.autoscanid.safety.SafetyGuard
import com.santech.autoscanid.vehicle.Make
import com.santech.autoscanid.vehicle.Market
import com.santech.autoscanid.vehicle.ModelSuggestions

// ============================================================== Kerangka

private fun titleOf(screen: Screen): String = when (screen) {
    Screen.HOME -> "AutoScan ID"
    Screen.OPTIMIZE -> tr("Optimalkan Kendaraan")
    Screen.HEALTH -> tr("Health Report")
    Screen.DTC -> tr("Kode Kerusakan")
    Screen.FREEZE -> tr("Freeze Frame")
    Screen.CHECK -> tr("Analisa Cepat")
    Screen.LIVE -> tr("Data Stream")
    Screen.TRIP -> tr("Perekam Perjalanan")
    Screen.TERMINAL -> tr("Terminal ELM327")
    Screen.REPORT -> tr("Scan Lengkap & PDF")
    Screen.LEARN -> tr("Engine Learning")
    Screen.COMPONENT -> tr("Actuator Test")
    Screen.ECU_INFO -> tr("ECU Info & Update")
    Screen.CLEAR_FAULT -> tr("Clear Fault ECU")
    Screen.MONITOR -> tr("Monitoring Real-Time")
    Screen.SETTINGS -> tr("Pengaturan")
    Screen.NO_SCAN -> tr("Kode Tanpa Scan")
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AutoScanApp(vm: ScannerViewModel = viewModel()) {
    val lang = vm.lang
    if (lang == null) {
        // Pertama kali dibuka: pilih bahasa dulu.
        LanguagePickerScreen(suggested = vm.suggestedLang) { vm.setLanguage(it) }
        return
    }
    // key(lang): seluruh tampilan disusun ulang saat bahasa diganti.
    key(lang) { AppContent(vm) }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AppContent(vm: ScannerViewModel) {
    BackHandler(enabled = vm.screen != Screen.HOME) { vm.goBack() }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(titleOf(vm.screen), fontWeight = FontWeight.Medium) },
                actions = {
                    if (vm.screen == Screen.HOME) {
                        TextButton(onClick = { vm.openGuide() }) {
                            Text(tr("CARA PAKAI"), color = Color.White, fontWeight = FontWeight.Bold)
                        }
                        IconButton(onClick = { vm.screen = Screen.SETTINGS }) {
                            Icon(Icons.Filled.Settings, contentDescription = tr("PENGATURAN"))
                        }
                    } else {
                        TextButton(onClick = { vm.guideExpanded = !vm.guideExpanded }) {
                            Text(tr("PANDUAN"), color = Color.White, fontWeight = FontWeight.Bold)
                        }
                    }
                },
                navigationIcon = {
                    if (vm.screen != Screen.HOME) {
                        IconButton(onClick = { vm.goBack() }) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = tr("Kembali"))
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = ScanRed,
                    titleContentColor = Color.White,
                    navigationIconContentColor = Color.White,
                    actionIconContentColor = Color.White,
                ),
            )
        },
    ) { padding ->
        Column(
            Modifier
                .padding(padding)
                .fillMaxSize()
        ) {
            Breadcrumb(vm)
            if (vm.screen != Screen.HOME) GuideStrip(vm)
            Box(Modifier.weight(1f)) {
                when (vm.screen) {
                    Screen.HOME -> HomeScreen(vm)
                    Screen.OPTIMIZE -> OptimizeScreen(vm)
                    Screen.HEALTH -> HealthScreen(vm)
                    Screen.DTC -> DtcScreen(vm)
                    Screen.FREEZE -> FreezeScreen(vm)
                    Screen.CHECK -> CheckScreen(vm)
                    Screen.LIVE -> LiveScreen(vm)
                    Screen.TRIP -> TripScreen(vm)
                    Screen.TERMINAL -> TerminalScreen(vm)
                    Screen.REPORT -> ReportScreen(vm)
                    Screen.LEARN -> LearnScreen(vm)
                    Screen.COMPONENT -> ComponentScreen(vm)
                    Screen.ECU_INFO -> EcuInfoScreen(vm)
                    Screen.CLEAR_FAULT -> ClearFaultScreen(vm)
                    Screen.MONITOR -> MonitorScreen(vm)
                    Screen.SETTINGS -> SettingsScreen(vm)
                    Screen.NO_SCAN -> NoScanScreen(vm)
                }
            }
        }
    }

    if (vm.showGuide) GuideDialog(onClose = { vm.closeGuide() })
    if (vm.busy) BusyDialog(vm.status, onCancel = if (vm.connState == ConnState.CONNECTING) ({ vm.disconnect() }) else null)
}

@Composable
private fun Breadcrumb(vm: ScannerViewModel) {
    val v = vm.vehicle
    val path = buildString {
        append(v.make.display.uppercase())
        if (v.market == Market.JDM) append(" (JDM)")
        if (v.model.isNotBlank() || v.year.isNotBlank()) append(" > ${v.model} ${v.year}".trimEnd())
        if (vm.screen != Screen.HOME) append(" > ${titleOf(vm.screen)}")
    }
    Text(
        text = path,
        modifier = Modifier
            .fillMaxWidth()
            .background(ScanGrey)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        fontSize = 13.sp,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        color = Color(0xFF424242),
    )
}

@Composable
private fun BusyDialog(text: String, onCancel: (() -> Unit)?) {
    Dialog(onDismissRequest = {}) {
        Card(shape = RoundedCornerShape(4.dp)) {
            Column {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .background(ScanRed)
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(tr("Mohon tunggu"), color = Color.White, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                    if (onCancel != null) {
                        Text(
                            tr("BATAL"),
                            color = Color.White,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.clickable(onClick = onCancel),
                        )
                    }
                }
                Row(Modifier.padding(20.dp), verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(Modifier.size(24.dp), color = ScanRed, strokeWidth = 3.dp)
                    Spacer(Modifier.width(16.dp))
                    Text(text)
                }
            }
        }
    }
}

@Composable
internal fun SectionTitle(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.titleSmall,
        color = ScanRedDark,
        fontWeight = FontWeight.Bold,
        modifier = Modifier.padding(top = 8.dp, bottom = 2.dp),
    )
}

@Composable
internal fun InfoLine(label: String, value: String) {
    Row(Modifier.padding(top = 2.dp)) {
        Text("$label: ", style = MaterialTheme.typography.bodySmall, color = Color.Gray)
        Text(value, style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
internal fun HomeCard(title: String, content: @Composable () -> Unit) {
    Card(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 6.dp),
        colors = CardDefaults.cardColors(containerColor = Color(0xFFFAFAFA)),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
    ) {
        Column(Modifier.padding(12.dp)) {
            Text(title, fontWeight = FontWeight.Bold, color = ScanRedDark, fontSize = 16.sp)
            Spacer(Modifier.height(6.dp))
            content()
        }
    }
}

// ============================================================== Dashboard (Tampilan awal)

@Composable
private fun HomeScreen(vm: ScannerViewModel) {
    val context = LocalContext.current
    var showAdapterDialog by remember { mutableStateOf(false) }
    var showAdvanced by remember { mutableStateOf(false) }
    var showLog by remember { mutableStateOf(false) }

    val connectPerms = remember {
        if (Build.VERSION.SDK_INT >= 31) arrayOf(Manifest.permission.BLUETOOTH_CONNECT) else emptyArray<String>()
    }
    val connectLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        vm.loadPairedDevices()
    }
    fun granted(perms: Array<String>) = perms.all {
        ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED
    }
    LaunchedEffect(vm.linkType) {
        if (vm.linkType == LinkType.BLUETOOTH) {
            if (granted(connectPerms)) vm.loadPairedDevices() else connectLauncher.launch(connectPerms)
        }
    }

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(vertical = 6.dp)
    ) {
        OutlinedButton(
            onClick = { vm.openGuide() },
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 4.dp),
        ) { Text(tr("📖  Cara Pakai Aplikasi"), fontWeight = FontWeight.Bold, color = ScanRed) }

        // ---------- 1. Koneksi
        HomeCard(tr("Koneksi ELM327")) {
            val dotColor = when (vm.connState) {
                ConnState.CONNECTED -> OkGreen
                ConnState.ADAPTER_ONLY, ConnState.CONNECTING -> WarnAmber
                ConnState.DISCONNECTED -> Color(0xFFBDBDBD)
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier
                        .size(12.dp)
                        .background(dotColor, CircleShape)
                )
                Spacer(Modifier.width(8.dp))
                Text(tr(vm.connState.label), fontWeight = FontWeight.Bold)
            }
            Spacer(Modifier.height(8.dp))
            Row {
                FilterChip(
                    selected = vm.linkType == LinkType.BLUETOOTH,
                    onClick = { vm.setLink(LinkType.BLUETOOTH) },
                    enabled = !vm.connected,
                    label = { Text("Bluetooth") },
                )
                Spacer(Modifier.width(8.dp))
                FilterChip(
                    selected = vm.linkType == LinkType.WIFI,
                    onClick = { vm.setLink(LinkType.WIFI) },
                    enabled = !vm.connected,
                    label = { Text("Wi-Fi") },
                )
            }
            if (vm.linkType == LinkType.BLUETOOTH) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(trf("Adaptor: %s", vm.selectedAdapterName), Modifier.weight(1f))
                    TextButton(onClick = { showAdapterDialog = true }, enabled = !vm.connected) { Text(tr("Pilih / Pair")) }
                }
            } else {
                Row {
                    OutlinedTextField(
                        value = vm.wifiHost,
                        onValueChange = { vm.setWifi(it, vm.wifiPort) },
                        label = { Text("IP") },
                        singleLine = true,
                        enabled = !vm.connected,
                        modifier = Modifier.weight(1.6f),
                    )
                    Spacer(Modifier.width(8.dp))
                    OutlinedTextField(
                        value = vm.wifiPort,
                        onValueChange = { vm.setWifi(vm.wifiHost, it.filter { c -> c.isDigit() }) },
                        label = { Text("Port") },
                        singleLine = true,
                        enabled = !vm.connected,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f),
                    )
                }
                Text(
                    tr("Sambungkan HP ke Wi-Fi milik adaptor (mis. \"WiFi_OBDII\") dulu."),
                    style = MaterialTheme.typography.bodySmall, color = Color.Gray,
                )
            }
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = {
                        if (vm.linkType == LinkType.BLUETOOTH && !granted(connectPerms)) connectLauncher.launch(connectPerms)
                        else vm.connect()
                    },
                    enabled = !vm.connected && vm.connState != ConnState.CONNECTING && !vm.busy,
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = ScanRed),
                ) { Text(tr("CONNECT"), fontWeight = FontWeight.Bold) }
                OutlinedButton(
                    onClick = { vm.disconnect() },
                    enabled = vm.connected || vm.connState == ConnState.CONNECTING,
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp),
                ) { Text(tr("DISCONNECT"), fontWeight = FontWeight.Bold) }
            }
            val info = vm.ecuInfo
            if (vm.connected) {
                Spacer(Modifier.height(6.dp))
                InfoLine(tr("Adaptor"), "${info.adapter} ${info.adapterVersion}".trim())
                if (info.profileName.isNotEmpty()) InfoLine(tr("Profil"), info.profileName)
                if (info.protocol.isNotEmpty()) InfoLine(tr("Protokol"), info.protocol)
                if (info.voltage.isNotEmpty()) InfoLine(tr("Tegangan aki"), info.voltage)
                if (!info.ecuReady) Text(info.message, style = MaterialTheme.typography.bodySmall, color = ScanRedDark)
            } else {
                Text(
                    tr("Colok adaptor ke soket OBD 16-pin (bawah dasbor sisi pengemudi), putar kunci kontak ke ON, lalu tekan CONNECT."),
                    style = MaterialTheme.typography.bodySmall, color = Color.Gray,
                    modifier = Modifier.padding(top = 6.dp),
                )
            }
            Text(vm.status, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 4.dp))
        }

        // ---------- 2. Kendaraan
        HomeCard(tr("Kendaraan")) { VehicleSection(vm) }

        // ---------- Fitur unggulan: Optimalkan Kendaraan
        FeaturedOptimizeCard(vm)

        // ---------- Servis & perbaikan (4 fitur bengkel, versi aman)
        HomeCard(tr("Servis & Perbaikan")) {
            val ready = vm.connState == ConnState.CONNECTED
            MenuItem(tr("Clear Fault ECU (hapus kode terpandu)"), ready) { vm.resetClearFault(); vm.screen = Screen.CLEAR_FAULT }
            MenuItem(tr("Engine Learning (idle relearn)"), ready) { vm.learnReset(); vm.screen = Screen.LEARN }
            MenuItem(tr("Actuator Test (Uji Komponen)"), ready) { vm.screen = Screen.COMPONENT }
            MenuItem(tr("ECU Info & Reprogramming"), ready) { vm.screen = Screen.ECU_INFO; vm.readEcuIdentity() }
            Text(
                tr("Semua fitur ini hanya membaca data ECU. Flash ECU dan perintah aktuator langsung tidak dilakukan aplikasi."),
                style = MaterialTheme.typography.bodySmall, color = Color.Gray, modifier = Modifier.padding(top = 6.dp),
            )
        }

        // ---------- 3. Menu diagnosa
        HomeCard(tr("Menu Diagnosa")) {
            val ready = vm.connState == ConnState.CONNECTED
            if (!ready) {
                Text(
                    tr("Hubungkan ke ECU untuk membuka menu."),
                    style = MaterialTheme.typography.bodySmall, color = Color.Gray,
                )
            }
            MenuItem(tr("📖 Kamus Kode & Baca Kode Tanpa Scan (tanpa koneksi ECU)"), true) { vm.screen = Screen.NO_SCAN }
            MenuItem(tr("★ Scan Lengkap & Laporan PDF (Kirim WA)"), ready, highlight = true) { vm.screen = Screen.REPORT }
            MenuItem(tr("📈 Monitoring Real-Time"), ready, highlight = true) { vm.screen = Screen.MONITOR; vm.startMonitor() }
            MenuItem(tr("Health Report (pindai cepat)"), ready) { vm.screen = Screen.HEALTH; vm.runHealthReport() }
            MenuItem(tr("Baca / Hapus Kode Kerusakan"), ready) { vm.screen = Screen.DTC; vm.readDtcs() }
            MenuItem(tr("Freeze Frame"), ready) { vm.screen = Screen.FREEZE; vm.readFreezeFrame() }
            MenuItem(tr("Analisa Cepat (sensor & campuran)"), ready) { vm.screen = Screen.CHECK; vm.runQuickCheck() }
            MenuItem(tr("Data Stream"), ready) { vm.screen = Screen.LIVE; vm.startLive() }
            MenuItem(
                if (vm.tripRunning) tr("Perekam Perjalanan (SEDANG MEREKAM)") else tr("Perekam Perjalanan"),
                ready,
            ) { vm.screen = Screen.TRIP }
            MenuItem(tr("Terminal ELM327 (mode aman)"), vm.connected) { vm.screen = Screen.TERMINAL }
        }

        // ---------- 4. Pengaturan lanjutan
        HomeCard(tr("Pengaturan Lanjutan")) {
            TextButton(onClick = { vm.screen = Screen.SETTINGS }) { Text(tr("🌐 Bahasa / Language / 言語")) }
            TextButton(onClick = { showAdvanced = !showAdvanced }) {
                Text(if (showAdvanced) tr("▲ Sembunyikan profil protokol") else tr("▼ Profil protokol (jika gagal tersambung)"))
            }
            if (showAdvanced) {
                Text(
                    tr("Biasanya biarkan Otomatis. Aplikasi memilih urutan profil sesuai merk & pasar kendaraan."),
                    style = MaterialTheme.typography.bodySmall, color = Color.Gray,
                )
                SelectRow(vm.forcedProfileId == null, tr("Otomatis (sesuai merk & pasar)"), "") { vm.setForcedProfile(null) }
                Profiles.all.forEach { p ->
                    SelectRow(vm.forcedProfileId == p.id, p.name, p.description) { vm.setForcedProfile(p.id) }
                }
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 8.dp)) {
                    Text(tr("Coba juga setiap protokol satu per satu (ATSP1–9, lebih lama)"), modifier = Modifier.weight(1f))
                    Switch(checked = vm.tryAllProtocols, onCheckedChange = { vm.changeTryAllProtocols(it) })
                }
                OutlinedTextField(
                    value = vm.customInit,
                    onValueChange = { vm.changeCustomInit(it.take(300)) },
                    label = { Text(tr("Init kustom (opsional)")) },
                    placeholder = { Text("ATIB96\nATIIA13\nATSH8113F1\nATSPA4") },
                    modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
                    minLines = 3,
                )
                Text(
                    tr("Satu perintah AT per baris, dicoba paling awal saat CONNECT (seperti Torque Pro). Hanya perintah AT yang aman yang dikirim."),
                    style = MaterialTheme.typography.bodySmall, color = Color.Gray,
                )
            }
            TextButton(onClick = { showLog = !showLog }) {
                Text(if (showLog) tr("▲ Sembunyikan catatan komunikasi") else tr("▼ Catatan komunikasi"))
            }
            if (showLog) {
                OutlinedButton(onClick = {
                    ShareUtil.shareText(context, "AutoScan ID log", vm.log.joinToString("\n"))
                }) { Text(tr("Bagikan catatan lengkap")) }
                vm.log.takeLast(40).forEach { line -> Text(line, fontFamily = FontFamily.Monospace, fontSize = 10.sp) }
            }
        }
        Text(
            tr("Keamanan: aplikasi hanya mengirim perintah baca standar OBD. Perintah tulis/aktuator diblokir."),
            style = MaterialTheme.typography.bodySmall,
            color = Color.Gray,
            modifier = Modifier.padding(16.dp),
        )
    }

    if (showAdapterDialog) AdapterDialog(vm) { showAdapterDialog = false }
}

@Composable
private fun GuideDialog(onClose: () -> Unit) {
    val steps = UsageGuide.steps(I18n.lang)
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text(UsageGuide.TITLE, fontWeight = FontWeight.Bold) },
        text = {
            Column(
                Modifier
                    .heightIn(max = 460.dp)
                    .verticalScroll(rememberScrollState())
            ) {
                steps.forEachIndexed { i, step ->
                    Row(Modifier.padding(bottom = 10.dp)) {
                        Box(
                            Modifier
                                .size(24.dp)
                                .background(ScanRed, CircleShape),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text("${i + 1}", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }
                        Spacer(Modifier.width(10.dp))
                        Column(Modifier.weight(1f)) {
                            Text(step.title, fontWeight = FontWeight.Bold)
                            Text(step.body, fontSize = 14.sp, color = Color(0xFF424242))
                        }
                    }
                }
                Text(tr("Penting"), fontWeight = FontWeight.Bold, color = ScanRedDark, modifier = Modifier.padding(top = 4.dp))
                UsageGuide.notes(I18n.lang).forEach { n ->
                    Text("• $n", fontSize = 13.sp, color = Color(0xFF424242))
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onClose) { Text(tr("MENGERTI"), color = ScanRed, fontWeight = FontWeight.Bold) }
        },
    )
}

@Composable
private fun VehicleSection(vm: ScannerViewModel) {
    val v = vm.vehicle
    var showOtherMakes by remember { mutableStateOf(v.make !in Make.PRIMARY) }

    Text(tr("Merk"), style = MaterialTheme.typography.labelMedium, color = Color.Gray)
    Row(Modifier.horizontalScroll(rememberScrollState())) {
        Make.PRIMARY.forEach { m ->
            val selected = if (m == Make.OTHER) v.make !in Make.PRIMARY || v.make == Make.OTHER else v.make == m
            FilterChip(
                selected = selected,
                onClick = {
                    if (m == Make.OTHER) showOtherMakes = true else { showOtherMakes = false; vm.setMake(m) }
                },
                label = { Text(tr(m.display)) },
                modifier = Modifier.padding(end = 6.dp),
            )
        }
    }
    if (showOtherMakes) {
        Row(Modifier.horizontalScroll(rememberScrollState())) {
            Make.entries.filter { it !in Make.PRIMARY || it == Make.OTHER }.forEach { m ->
                FilterChip(
                    selected = v.make == m,
                    onClick = { vm.setMake(m) },
                    label = { Text(tr(m.display)) },
                    modifier = Modifier.padding(end = 6.dp),
                )
            }
        }
    }

    Text(tr("Pasar / asal mobil"), style = MaterialTheme.typography.labelMedium, color = Color.Gray)
    Row {
        Market.entries.forEach { mk ->
            FilterChip(
                selected = v.market == mk,
                onClick = { vm.updateVehicle(v.copy(market = mk)) },
                label = { Text(tr(mk.display)) },
                modifier = Modifier.padding(end = 6.dp),
            )
        }
    }

    Row {
        OutlinedTextField(
            value = v.model,
            onValueChange = { vm.updateVehicle(v.copy(model = it)) },
            label = { Text(tr("Tipe / model")) },
            singleLine = true,
            modifier = Modifier.weight(1.6f),
        )
        Spacer(Modifier.width(8.dp))
        OutlinedTextField(
            value = v.year,
            onValueChange = { vm.updateVehicle(v.copy(year = it.filter { c -> c.isDigit() }.take(4))) },
            label = { Text(tr("Tahun")) },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            modifier = Modifier.weight(1f),
        )
    }
    val suggestions = ModelSuggestions.byMake[v.make].orEmpty()
        .filter { v.model.isBlank() || it.contains(v.model, ignoreCase = true) }
        .filter { !it.equals(v.model, ignoreCase = true) }
    if (suggestions.isNotEmpty()) {
        Row(
            Modifier
                .horizontalScroll(rememberScrollState())
                .padding(top = 4.dp)
        ) {
            suggestions.take(12).forEach { s ->
                AssistChip(onClick = { vm.updateVehicle(v.copy(model = s)) }, label = { Text(s) }, modifier = Modifier.padding(end = 6.dp))
            }
        }
    }

    // Data yang terbaca dari ECU
    val det = vm.detected
    if (vm.connState == ConnState.CONNECTED) {
        Spacer(Modifier.height(8.dp))
        Text(tr("Terbaca dari ECU"), style = MaterialTheme.typography.labelMedium, color = Color.Gray)
        if (det?.vin != null) {
            val vi = det.vinInfo
            InfoLine("VIN", det.vin)
            if (vi != null) {
                InfoLine(tr("Pabrikan"), vi.make?.let { "${it.display} — ${vi.manufacturer}" } ?: vi.manufacturer)
                InfoLine(tr("Negara pembuat"), vi.country)
                vi.modelYear?.let { InfoLine(tr("Tahun model (VIN)"), trf("%s (perkiraan)", it)) }
                vi.notes.forEach { Text("• $it", style = MaterialTheme.typography.bodySmall, color = Color.Gray) }
                val differs = (vi.make != null && vi.make != v.make) ||
                    (vi.modelYear != null && vi.modelYear.toString() != v.year)
                if (differs) {
                    OutlinedButton(onClick = { vm.applyDetected() }, modifier = Modifier.padding(top = 4.dp)) {
                        Text(tr("Gunakan merk & tahun dari VIN"))
                    }
                }
            }
        } else {
            Text(
                tr("VIN tidak tersedia dari ECU (umum pada mobil JDM/lama). Pilih merk, tipe, dan tahun secara manual sesuai STNK."),
                style = MaterialTheme.typography.bodySmall, color = Color.Gray,
            )
        }
        det?.obdStandard?.let { InfoLine(tr("Standar OBD"), it) }
        det?.ecuName?.let { InfoLine(tr("Nama ECU"), it) }
    }
}

@Composable
private fun AdapterDialog(vm: ScannerViewModel, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val scanPerms = remember {
        if (Build.VERSION.SDK_INT >= 31) arrayOf(Manifest.permission.BLUETOOTH_SCAN, Manifest.permission.BLUETOOTH_CONNECT)
        else arrayOf(Manifest.permission.ACCESS_FINE_LOCATION)
    }
    val scanLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { result ->
        if (result.values.all { it }) vm.startDiscovery()
    }
    LaunchedEffect(Unit) { vm.loadPairedDevices() }
    AlertDialog(
        onDismissRequest = { vm.stopDiscovery(); onDismiss() },
        title = { Text(tr("Pilih adaptor ELM327")) },
        text = {
            Column(
                Modifier
                    .heightIn(max = 420.dp)
                    .verticalScroll(rememberScrollState())
            ) {
                Text(tr("Sudah di-pair"), fontWeight = FontWeight.Bold)
                if (vm.pairedDevices.isEmpty()) {
                    Text(tr("Belum ada. Tekan \"Cari adaptor baru\"."), style = MaterialTheme.typography.bodySmall)
                }
                vm.pairedDevices.forEach { d ->
                    SelectRow(vm.selectedAddress == d.address, d.name, d.address) { vm.selectAdapter(d.address) }
                }
                Spacer(Modifier.height(8.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Button(
                        onClick = {
                            val ok = scanPerms.all {
                                ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED
                            }
                            if (ok) vm.startDiscovery() else scanLauncher.launch(scanPerms)
                        },
                        enabled = !vm.discovering,
                        colors = ButtonDefaults.buttonColors(containerColor = ScanRed),
                    ) { Text(tr("Cari adaptor baru")) }
                    if (vm.discovering) {
                        Spacer(Modifier.width(12.dp))
                        CircularProgressIndicator(Modifier.size(20.dp), color = ScanRed, strokeWidth = 2.dp)
                    }
                }
                vm.discovered.forEach { d ->
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(d.name)
                            Text(d.address, style = MaterialTheme.typography.bodySmall, color = Color.Gray)
                        }
                        TextButton(onClick = { vm.pair(d.address) }) { Text(tr("PAIR")) }
                    }
                }
                Text(
                    tr("PIN adaptor ELM327 umumnya 1234 atau 0000. ") + vm.status,
                    style = MaterialTheme.typography.bodySmall, color = Color.Gray,
                    modifier = Modifier.padding(top = 8.dp),
                )
            }
        },
        confirmButton = { TextButton(onClick = { vm.stopDiscovery(); onDismiss() }) { Text(tr("SELESAI")) } },
    )
}

@Composable
private fun SelectRow(selected: Boolean, title: String, subtitle: String, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RadioButton(selected = selected, onClick = onClick)
        Column(Modifier.padding(start = 4.dp)) {
            Text(title, fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal)
            if (subtitle.isNotEmpty()) Text(subtitle, style = MaterialTheme.typography.bodySmall, color = Color.Gray)
        }
    }
}

@Composable
internal fun MenuItem(text: String, enabled: Boolean, highlight: Boolean = false, onClick: () -> Unit) {
    Text(
        text,
        modifier = Modifier
            .fillMaxWidth()
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 4.dp, vertical = 14.dp),
        fontSize = 16.sp,
        fontWeight = if (highlight) FontWeight.Bold else FontWeight.Normal,
        color = when {
            !enabled -> Color(0xFFBDBDBD)
            highlight -> ScanRed
            else -> Color(0xFF212121)
        },
    )
    HorizontalDivider()
}

// ============================================================== Scan lengkap & PDF

@Composable
private fun ReportScreen(vm: ScannerViewModel) {
    val context = LocalContext.current
    val r = vm.report
    val file = vm.reportFile
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(12.dp)) {
        item {
            Text(
                tr("Scan lengkap membaca: identitas kendaraan (VIN), status lampu Check Engine, kode tersimpan/pending/permanen, Freeze Frame, monitor kesiapan, dan data sensor — lalu menyusun laporan PDF berisi temuan dan solusi perbaikan. Semua langkah hanya MEMBACA data; tidak ada yang diubah di ECU."),
                style = MaterialTheme.typography.bodySmall,
                color = Color.Gray,
            )
        }
        item {
            Button(
                onClick = { vm.runFullScan() },
                enabled = vm.connState == ConnState.CONNECTED && !vm.busy,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 10.dp)
                    .height(52.dp),
                colors = ButtonDefaults.buttonColors(containerColor = ScanRed),
            ) { Text(if (r == null) tr("MULAI SCAN LENGKAP") else tr("SCAN ULANG"), fontWeight = FontWeight.Bold) }
        }
        if (r != null) {
            item {
                val (bg, fg) = severityColors(r.overall)
                Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = bg)) {
                    Column(Modifier.padding(12.dp)) {
                        Text(trf("STATUS: %s", tr(r.overall.label)), color = fg, fontWeight = FontWeight.Bold, fontSize = 17.sp)
                        Text(r.summary)
                        Spacer(Modifier.height(4.dp))
                        InfoLine(tr("Kendaraan"), r.data.vehicle.title)
                        InfoLine(tr("Kode tersimpan / pending"), "${r.data.stored.size} / ${r.data.pending.size}")
                        InfoLine(tr("Temuan"), r.findings.size.toString())
                    }
                }
            }
            if (file != null) {
                item {
                    Column(Modifier.padding(vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = { ShareUtil.shareToWhatsApp(context, file, vm.whatsappText()) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(50.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF25D366)),
                        ) { Text(tr("KIRIM PDF KE WHATSAPP"), fontWeight = FontWeight.Bold) }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(onClick = { ShareUtil.openPdf(context, file) }, modifier = Modifier.weight(1f)) {
                                Text(tr("Buka PDF"))
                            }
                            OutlinedButton(
                                onClick = {
                                    ShareUtil.shareFile(context, file, "application/pdf", vm.whatsappText(), tr("Bagikan laporan PDF"))
                                },
                                modifier = Modifier.weight(1f),
                            ) { Text(tr("Bagikan lainnya")) }
                        }
                        Text(file.name, style = MaterialTheme.typography.bodySmall, color = Color.Gray)
                    }
                }
            }
            item { SectionTitle(tr("Temuan & solusi")) }
            if (r.findings.isEmpty()) {
                item { Text(tr("Tidak ada temuan. Sistem mesin dalam kondisi baik menurut data OBD."), color = OkGreen) }
            }
            items(r.findings) { f ->
                val (bg, fg) = severityColors(f.severity)
                var open by remember(f.title) { mutableStateOf(false) }
                Card(
                    Modifier
                        .fillMaxWidth()
                        .padding(vertical = 4.dp)
                        .clickable { open = !open },
                    colors = CardDefaults.cardColors(containerColor = bg),
                ) {
                    Column(Modifier.padding(12.dp)) {
                        Text(tr(f.severity.label), color = fg, fontWeight = FontWeight.Bold, fontSize = 11.sp)
                        Text(f.title, fontWeight = FontWeight.Bold)
                        Text(f.detail, fontSize = 13.sp, color = Color(0xFF424242))
                        if (open) {
                            if (f.causes.isNotEmpty()) {
                                Text(tr("Kemungkinan penyebab:"), fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 6.dp))
                                f.causes.forEachIndexed { i, c -> Text("${i + 1}. $c", fontSize = 14.sp) }
                            }
                            if (f.solutions.isNotEmpty()) {
                                Text(tr("Solusi / langkah perbaikan:"), fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 6.dp))
                                f.solutions.forEach { s -> Text("• $s", fontSize = 14.sp) }
                            }
                            if (f.urgency.isNotEmpty()) {
                                Text(f.urgency, color = Color(0xFFE65100), fontSize = 13.sp, modifier = Modifier.padding(top = 6.dp))
                            }
                        } else if (f.causes.isNotEmpty() || f.solutions.isNotEmpty()) {
                            Text(tr("▼ Ketuk untuk lihat solusi"), color = ScanRed, fontSize = 12.sp, modifier = Modifier.padding(top = 4.dp))
                        }
                    }
                }
            }
            if (r.data.errors.isNotEmpty()) {
                item { SectionTitle(tr("Catatan scan")) }
                items(r.data.errors) { e -> Text("• $e", style = MaterialTheme.typography.bodySmall, color = Color.Gray) }
            }
        }
    }
}

private fun severityColors(s: Severity): Pair<Color, Color> = when (s) {
    Severity.OK -> Color(0xFFE8F5E9) to OkGreen
    Severity.INFO -> Color(0xFFE3F2FD) to Color(0xFF1565C0)
    Severity.WARNING -> Color(0xFFFFF3E0) to Color(0xFFE65100)
    Severity.CRITICAL -> Color(0xFFFFEBEE) to ScanRedDark
}

// ============================================================== Health Report

@Composable
private fun HealthScreen(vm: ScannerViewModel) {
    val context = LocalContext.current
    val r = vm.health
    if (r == null) {
        Column(
            Modifier
                .fillMaxSize()
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Text(if (vm.busy) tr("Memindai...") else vm.status)
            Spacer(Modifier.height(12.dp))
            Button(onClick = { vm.runHealthReport() }, enabled = !vm.busy) { Text(tr("Pindai")) }
        }
        return
    }
    val make = vm.vehicle.make
    LazyColumn(Modifier.fillMaxSize()) {
        item { TableHeader(tr("Nama Sistem"), tr("Status")) }
        item {
            val faults = r.stored.size
            SystemRow(tr("ECU mesin"), if (faults == 0) tr("Tidak ada kode kerusakan") else trf("%s kode", faults), faults > 0)
        }
        r.monitor?.let { m ->
            item { SystemRow(tr("Lampu Check Engine"), if (m.milOn) tr("MENYALA") else tr("Mati"), m.milOn) }
        }
        item {
            SystemRow(tr("Kode pending"), if (r.pending.isEmpty()) tr("Tidak ada") else trf("%s kode", r.pending.size), r.pending.isNotEmpty())
        }
        item { SystemRow(tr("Tegangan aki"), r.voltage, false) }
        item { SystemRow(tr("ABS / SRS / Bodi"), tr("Tidak dibaca (di luar OBD standar)"), false, muted = true) }
        if (r.stored.isNotEmpty() || r.pending.isNotEmpty()) {
            item { Box(Modifier.padding(horizontal = 12.dp)) { SectionTitle(tr("Detail kode")) } }
            items(r.stored + r.pending) { DtcCard(it, make) }
        }
        r.monitor?.let { m ->
            item { Box(Modifier.padding(horizontal = 12.dp)) { SectionTitle(tr("Monitor kesiapan")) } }
            items(m.monitors.filter { it.available }) { mon ->
                SystemRow(tr(mon.name), if (mon.complete) tr("Selesai") else tr("Belum selesai"), false, warn = !mon.complete)
            }
        }
        items(r.notes) { n ->
            Text("• $n", style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(horizontal = 16.dp))
        }
        item {
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(12.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedButton(onClick = { vm.runHealthReport() }, modifier = Modifier.weight(1f)) { Text(tr("Pindai ulang")) }
                Button(
                    onClick = { ShareUtil.shareText(context, trf("Health Report %s", vm.vehicle.title), vm.healthText()) },
                    modifier = Modifier.weight(1f),
                    colors = ButtonDefaults.buttonColors(containerColor = ScanRed),
                ) { Text(tr("Bagikan teks")) }
            }
        }
    }
}

@Composable
private fun TableHeader(left: String, right: String) {
    Row(
        Modifier
            .fillMaxWidth()
            .background(Color(0xFFF5F5F5))
            .padding(horizontal = 16.dp, vertical = 10.dp)
    ) {
        Text(left, Modifier.weight(1.3f), fontWeight = FontWeight.Bold)
        Text(right, Modifier.weight(1f), fontWeight = FontWeight.Bold)
    }
    HorizontalDivider()
}

@Composable
private fun SystemRow(name: String, state: String, fault: Boolean, muted: Boolean = false, warn: Boolean = false) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(name, Modifier.weight(1.3f), color = if (muted) Color.Gray else Color(0xFF212121))
        Text(
            state,
            Modifier.weight(1f),
            color = when {
                fault -> ScanRed
                warn -> Color(0xFFE65100)
                muted -> Color.Gray
                else -> Color(0xFF424242)
            },
            fontWeight = if (fault) FontWeight.Bold else FontWeight.Normal,
            fontSize = if (muted) 12.sp else 14.sp,
        )
    }
    HorizontalDivider()
}

@Composable
internal fun DtcCard(d: DtcCode, make: Make) {
    val guide = remember(d.code, make) { RepairGuide.forCode(d.code, make) }
    var open by remember(d.code) { mutableStateOf(false) }
    Card(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 4.dp)
            .clickable(enabled = guide != null) { open = !open },
        colors = CardDefaults.cardColors(containerColor = Color(0xFFFFEBEE)),
    ) {
        Column(Modifier.padding(12.dp)) {
            Text(d.code, fontWeight = FontWeight.Bold, color = ScanRedDark, fontSize = 18.sp)
            Text(d.description)
            if (guide != null) {
                Text(
                    if (open) tr("▲ Tutup panduan") else tr("▼ Lihat panduan perbaikan"),
                    color = ScanRed,
                    fontSize = 13.sp,
                    modifier = Modifier.padding(top = 6.dp),
                )
                if (open) {
                    Text(tr("Kemungkinan penyebab:"), fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 8.dp))
                    guide.causes.forEachIndexed { i, c -> Text("${i + 1}. $c", fontSize = 14.sp) }
                    Text(tr("Yang perlu dicek:"), fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 8.dp))
                    guide.checks.forEach { c -> Text("• $c", fontSize = 14.sp) }
                    Text(guide.urgency, fontSize = 13.sp, color = Color(0xFFE65100), modifier = Modifier.padding(top = 8.dp))
                }
            }
        }
    }
}

// ============================================================== Kode kerusakan

@Composable
private fun DtcScreen(vm: ScannerViewModel) {
    var confirm by remember { mutableStateOf(false) }
    val stored = vm.storedDtcs
    val pending = vm.pendingDtcs
    val make = vm.vehicle.make

    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(vertical = 8.dp)) {
        item {
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Button(
                    onClick = { vm.readDtcs() },
                    modifier = Modifier.weight(1f),
                    colors = ButtonDefaults.buttonColors(containerColor = ScanRed),
                ) { Text(tr("Baca kode")) }
                OutlinedButton(onClick = { confirm = true }, modifier = Modifier.weight(1f)) { Text(tr("Hapus kode")) }
            }
        }
        if (vm.dtcMessage.isNotEmpty()) {
            item { Text(vm.dtcMessage, modifier = Modifier.padding(16.dp), color = OkGreen, fontWeight = FontWeight.Medium) }
        }
        if (stored == null) {
            item { Text(tr("Tekan \"Baca kode\"."), Modifier.padding(16.dp)) }
        } else {
            item { Box(Modifier.padding(horizontal = 12.dp)) { SectionTitle(trf("Kode tersimpan (%s)", stored.size)) } }
            items(stored) { DtcCard(it, make) }
            item { Box(Modifier.padding(horizontal = 12.dp)) { SectionTitle(trf("Kode pending (%s)", pending?.size ?: 0)) } }
            items(pending ?: emptyList()) { DtcCard(it, make) }
        }
        item {
            Text(
                tr("Kode pending = gangguan yang terdeteksi tapi belum cukup untuk menyalakan lampu Check Engine. Kode P0/P2/U0 berlaku untuk semua merk; kode P1 khusus pabrikan."),
                style = MaterialTheme.typography.bodySmall,
                color = Color.Gray,
                modifier = Modifier.padding(16.dp),
            )
        }
    }

    if (confirm) {
        AlertDialog(
            onDismissRequest = { confirm = false },
            title = { Text(tr("Hapus kode kerusakan?")) },
            text = {
                Text(
                    tr("Syarat: mesin MATI, kunci kontak ON. Aplikasi akan menolak bila mesin masih hidup.\n\nYang terhapus: kode kerusakan, data Freeze Frame, dan status monitor kesiapan (perlu beberapa kali perjalanan untuk siap lagi — penting bila akan uji emisi). Program dan setelan ECU TIDAK berubah. Kode akan muncul lagi bila kerusakan belum diperbaiki. Catat kodenya dulu atau buat laporan PDF.")
                )
            },
            confirmButton = {
                TextButton(onClick = { confirm = false; vm.clearDtcs() }) {
                    Text(tr("HAPUS"), color = ScanRed, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = { TextButton(onClick = { confirm = false }) { Text(tr("Batal")) } },
        )
    }
}

// ============================================================== Freeze Frame

@Composable
private fun FreezeScreen(vm: ScannerViewModel) {
    val ff = vm.freezeFrame
    val make = vm.vehicle.make
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(vertical = 8.dp)) {
        item {
            Text(
                tr("Freeze Frame adalah \"foto\" kondisi mesin yang disimpan ECU tepat saat kode kerusakan pertama kali tercatat. Gunakan untuk memastikan kapan masalah muncul (mis. di atas 50 km/jam)."),
                style = MaterialTheme.typography.bodySmall,
                color = Color.Gray,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
            )
        }
        if (ff == null) {
            item { Text(if (vm.busy) tr("Membaca...") else tr("Belum dibaca."), Modifier.padding(16.dp)) }
        } else {
            val code = ff.dtc
            if (code != null) {
                item { Box(Modifier.padding(horizontal = 12.dp)) { SectionTitle(tr("Kode pemicu")) } }
                item { DtcCard(DtcCode(code, Dtc.describe(code, make)), make) }
                item { TableHeader(tr("Parameter saat kode tercatat"), tr("Nilai")) }
                items(ff.items) { fi -> SystemRow(tr(fi.name), "${fi.value} ${fi.unit}".trim(), false) }
            }
            if (ff.note.isNotEmpty()) item { Text(ff.note, Modifier.padding(16.dp)) }
        }
        item {
            OutlinedButton(
                onClick = { vm.readFreezeFrame() },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(12.dp),
            ) { Text(tr("Baca ulang")) }
        }
    }
}

// ============================================================== Analisa cepat

@Composable
private fun CheckScreen(vm: ScannerViewModel) {
    val results = vm.checkResults
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(vertical = 8.dp)) {
        item {
            Text(
                tr("Membandingkan data sensor dengan batas umum mesin bensin. Paling akurat saat mesin sudah panas (≥ 80 °C), stasioner, AC mati. Ini panduan awal, bukan pengganti manual servis."),
                style = MaterialTheme.typography.bodySmall,
                color = Color.Gray,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
            )
        }
        if (results == null) {
            item { Text(if (vm.busy) tr("Membaca sensor...") else tr("Belum dianalisa."), Modifier.padding(16.dp)) }
        } else {
            items(results) { CheckCard(it) }
        }
        item {
            Button(
                onClick = { vm.runQuickCheck() },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(12.dp),
                colors = ButtonDefaults.buttonColors(containerColor = ScanRed),
            ) { Text(tr("Analisa ulang")) }
        }
    }
}

@Composable
private fun CheckCard(r: CheckResult) {
    val (bg, label) = when (r.level) {
        CheckLevel.OK -> Color(0xFFE8F5E9) to tr("BAIK")
        CheckLevel.INFO -> Color(0xFFE3F2FD) to tr("INFO")
        CheckLevel.WARN -> Color(0xFFFFF3E0) to tr("PERHATIAN")
        CheckLevel.BAD -> Color(0xFFFFEBEE) to tr("MASALAH")
    }
    val fg = when (r.level) {
        CheckLevel.OK -> OkGreen
        CheckLevel.INFO -> Color(0xFF1565C0)
        CheckLevel.WARN -> Color(0xFFE65100)
        CheckLevel.BAD -> ScanRedDark
    }
    Card(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 4.dp),
        colors = CardDefaults.cardColors(containerColor = bg),
    ) {
        Column(Modifier.padding(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(tr(r.title), Modifier.weight(1f), fontWeight = FontWeight.Bold)
                Text(label, color = fg, fontWeight = FontWeight.Bold, fontSize = 12.sp)
            }
            if (r.value.isNotEmpty()) Text(r.value, fontSize = 15.sp, modifier = Modifier.padding(top = 2.dp))
            Text(r.detail, fontSize = 13.sp, color = Color(0xFF424242), modifier = Modifier.padding(top = 4.dp))
        }
    }
}

// ============================================================== Live data

@Composable
private fun LiveScreen(vm: ScannerViewModel) {
    Column(Modifier.fillMaxSize()) {
        Row(
            Modifier
                .fillMaxWidth()
                .padding(12.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Button(
                onClick = { if (vm.liveRunning) vm.stopLive() else vm.startLive() },
                modifier = Modifier.weight(1f),
                colors = ButtonDefaults.buttonColors(containerColor = if (vm.liveRunning) Color.DarkGray else ScanRed),
            ) { Text(if (vm.liveRunning) tr("BERHENTI") else tr("MULAI")) }
            OutlinedButton(onClick = { vm.resetMinMax() }, modifier = Modifier.weight(1f)) { Text(tr("Atur ulang min/maks")) }
        }
        Row(
            Modifier
                .fillMaxWidth()
                .background(Color(0xFFF5F5F5))
                .padding(horizontal = 12.dp, vertical = 8.dp)
        ) {
            Text(tr("Parameter"), Modifier.weight(1.4f), fontWeight = FontWeight.Bold)
            Text(tr("Nilai"), Modifier.weight(0.8f), fontWeight = FontWeight.Bold)
            Text(tr("Min / Maks"), Modifier.weight(0.9f), fontWeight = FontWeight.Bold)
        }
        LazyColumn(Modifier.fillMaxSize()) {
            items(vm.liveValues, key = { it.def.pid }) { lv ->
                Row(
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(tr(lv.def.name), Modifier.weight(1.4f), fontSize = 14.sp)
                    Text("${lv.def.format(lv.value)} ${lv.def.unit}", Modifier.weight(0.8f), fontWeight = FontWeight.Bold, fontSize = 16.sp)
                    Text(
                        "${lv.def.format(lv.min)} / ${lv.def.format(lv.max)}",
                        Modifier.weight(0.9f),
                        fontSize = 12.sp,
                        color = Color.Gray,
                    )
                }
                HorizontalDivider()
            }
        }
    }
}

// ============================================================== Perekam perjalanan

@Composable
private fun TripScreen(vm: ScannerViewModel) {
    val context = LocalContext.current
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(12.dp)) {
        item {
            Text(
                tr("Rekam data selama berkendara untuk menangkap gejala yang hanya muncul di jalan (mis. Check Engine menyala di atas 50 km/jam). Setiap ±10 detik aplikasi memeriksa lampu Check Engine dan kode pending, lalu mencatat kecepatan/RPM/beban saat kejadian. HP dioperasikan penumpang, bukan pengemudi."),
                style = MaterialTheme.typography.bodySmall,
                color = Color.Gray,
            )
        }
        item {
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Button(
                    onClick = { if (vm.tripRunning) vm.stopTrip() else vm.startTrip() },
                    modifier = Modifier.weight(1f),
                    colors = ButtonDefaults.buttonColors(containerColor = if (vm.tripRunning) Color.DarkGray else ScanRed),
                ) { Text(if (vm.tripRunning) tr("HENTIKAN REKAM") else tr("MULAI REKAM")) }
                OutlinedButton(
                    onClick = {
                        vm.writeTripCsv()?.let { f ->
                            ShareUtil.shareFile(context, f, "text/csv", "", tr("Bagikan rekaman (CSV)"))
                        }
                    },
                    enabled = vm.tripRows > 0,
                    modifier = Modifier.weight(1f),
                ) { Text(tr("Bagikan CSV")) }
            }
        }
        item {
            Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = Color(0xFFF5F5F5))) {
                Column(Modifier.padding(12.dp)) {
                    val t = vm.tripSeconds.toInt()
                    InfoLine(tr("Status"), if (vm.tripRunning) tr("Merekam...") else tr("Berhenti"))
                    InfoLine(tr("Durasi"), String.format(java.util.Locale.US, "%02d:%02d", t / 60, t % 60))
                    InfoLine(tr("Baris data"), vm.tripRows.toString())
                    InfoLine(tr("Kecepatan maks"), String.format(java.util.Locale.US, tr("%.0f km/j"), vm.tripMaxSpeed))
                    if (vm.tripCondition.isNotEmpty()) InfoLine(tr("Sekarang"), vm.tripCondition)
                }
            }
        }
        item { SectionTitle(tr("Kejadian")) }
        if (vm.tripEvents.isEmpty()) {
            item { Text(tr("Belum ada kejadian."), style = MaterialTheme.typography.bodySmall) }
        }
        items(vm.tripEvents.reversed()) { e ->
            val important = e.contains("⚠")
            Text(
                e,
                modifier = Modifier.padding(vertical = 4.dp),
                color = if (important) ScanRedDark else Color(0xFF212121),
                fontWeight = if (important) FontWeight.Bold else FontWeight.Normal,
                fontSize = 14.sp,
            )
            HorizontalDivider()
        }
    }
}

// ============================================================== Terminal (mode aman)

@Composable
private fun TerminalScreen(vm: ScannerViewModel) {
    var input by remember { mutableStateOf("") }
    var blockedMessage by remember { mutableStateOf<String?>(null) }
    val listState = rememberLazyListState()

    LaunchedEffect(vm.log.size) {
        if (vm.log.isNotEmpty()) listState.scrollToItem(vm.log.size - 1)
    }

    val submit: (String) -> Unit = { cmd ->
        val c = cmd.trim()
        if (c.isNotEmpty()) {
            val v = SafetyGuard.check(c)
            when (v.kind) {
                SafetyGuard.Kind.ALLOWED -> vm.sendRaw(c)
                SafetyGuard.Kind.NEEDS_CLEAR_PERMISSION ->
                    blockedMessage = tr("Hapus kode hanya lewat menu \"Baca / Hapus Kode Kerusakan\" (dengan konfirmasi dan cek mesin mati).")
                SafetyGuard.Kind.BLOCKED -> blockedMessage = v.reason
            }
            input = ""
        }
    }

    Column(Modifier.fillMaxSize()) {
        Text(
            tr("Mode aman: hanya perintah adaptor (AT) dan layanan baca OBD standar (01, 02, 03, 05, 06, 07, 09, 0A) yang bisa dikirim."),
            style = MaterialTheme.typography.bodySmall,
            color = Color.Gray,
            modifier = Modifier.padding(8.dp),
        )
        LazyColumn(
            state = listState,
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .background(Color(0xFF212121))
                .padding(8.dp),
        ) {
            items(vm.log) { line ->
                Text(
                    line,
                    color = when {
                        line.contains("DIBLOKIR") -> Color(0xFFFF8A80)
                        line.contains("  > ") -> Color(0xFF80CBC4)
                        else -> Color(0xFFEEEEEE)
                    },
                    fontFamily = FontFamily.Monospace,
                    fontSize = 12.sp,
                )
            }
        }
        Row(
            Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 8.dp, vertical = 4.dp)
        ) {
            listOf("ATI", "ATRV", "ATDP", "0100", "0101", "03", "07", "0902", "010C", "0105").forEach { q ->
                AssistChip(onClick = { submit(q) }, label = { Text(q) }, modifier = Modifier.padding(end = 6.dp))
            }
        }
        Row(
            Modifier
                .fillMaxWidth()
                .padding(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            OutlinedTextField(
                value = input,
                onValueChange = { input = it },
                modifier = Modifier.weight(1f),
                singleLine = true,
                placeholder = { Text(tr("mis. 0105 atau ATRV")) },
                keyboardOptions = KeyboardOptions(
                    capitalization = KeyboardCapitalization.Characters,
                    imeAction = ImeAction.Send,
                ),
                keyboardActions = KeyboardActions(onSend = { submit(input) }),
            )
            Spacer(Modifier.width(8.dp))
            Button(onClick = { submit(input) }, colors = ButtonDefaults.buttonColors(containerColor = ScanRed)) { Text(tr("Kirim")) }
        }
    }

    blockedMessage?.let { msg ->
        AlertDialog(
            onDismissRequest = { blockedMessage = null },
            title = { Text(tr("Perintah diblokir")) },
            text = { Text(trf("%s\n\nPengaman ini mencegah perintah yang bisa mengubah setelan atau program ECU.", msg)) },
            confirmButton = { TextButton(onClick = { blockedMessage = null }) { Text(tr("Tutup")) } },
        )
    }
}


// ============================================================== Fitur unggulan: Optimalkan Kendaraan

private val OptGreen = Color(0xFF2E7D32)
private val OptGrey = Color(0xFFBDBDBD)

private fun stateColor(s: OptState): Color = when (s) {
    OptState.QUEUED, OptState.SCANNING -> OptGrey
    OptState.OK, OptState.OPTIMIZED -> OptGreen
    OptState.ACTION -> Color(0xFFEF6C00)
    OptState.CRITICAL -> Color(0xFFC62828)
    OptState.WAITING -> Color(0xFF1565C0)
    OptState.VERIFY_DRIVE -> Color(0xFFF9A825)
    OptState.NOT_AVAILABLE -> Color(0xFFE0E0E0)
}

@Composable
private fun FeaturedOptimizeCard(vm: ScannerViewModel) {
    val ready = vm.connState == ConnState.CONNECTED
    Card(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 6.dp)
            .clickable(enabled = ready) { vm.screen = Screen.OPTIMIZE },
        colors = CardDefaults.cardColors(containerColor = ScanRed),
        elevation = CardDefaults.cardElevation(defaultElevation = 3.dp),
    ) {
        Column(Modifier.padding(16.dp)) {
            Text(tr("FITUR UNGGULAN"), color = Color(0xFFFFCDD2), fontSize = 11.sp, fontWeight = FontWeight.Bold)
            Text(tr("⚡ Optimalkan Kendaraan"), color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold)
            Text(tr("AI Optimizer"), color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Medium)
            Spacer(Modifier.height(6.dp))
            Text(
                tr("Pindai seluruh sistem mesin, bandingkan dengan standar pabrikan (Toyota, Honda, Mitsubishi), lalu ikuti langkah optimasi dari AI sampai semua item hijau."),
                color = Color.White, fontSize = 13.sp,
            )
            Spacer(Modifier.height(10.dp))
            Button(
                onClick = { vm.screen = Screen.OPTIMIZE },
                enabled = ready,
                colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = ScanRed),
            ) { Text(if (ready) tr("BUKA OPTIMIZER") else tr("CONNECT DULU KE ECU"), fontWeight = FontWeight.Bold) }
        }
    }
}

@Composable
private fun OptimizeScreen(vm: ScannerViewModel) {
    val context = LocalContext.current
    var confirmClear by remember { mutableStateOf(false) }
    var showTest by remember { mutableStateOf(false) }
    val optList = vm.optItems
    val counted = optList.filter { it.state.counted }
    val green = counted.count { it.state.green }
    val report = vm.optReport
    val phase = when {
        optList.isEmpty() -> 0
        !vm.optScanned -> 1
        counted.isNotEmpty() && green == counted.size -> 4
        else -> 3
    }

    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(12.dp)) {
        item {
            Card(colors = CardDefaults.cardColors(containerColor = Color(0xFFFFEBEE)), modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(12.dp)) {
                    Text(tr("⚡ AI Optimizer"), fontWeight = FontWeight.Bold, color = ScanRedDark, fontSize = 18.sp)
                    Text(
                        tr("1) Semua item dipindai (abu-abu → berwarna). 2) AI offline menganalisa hubungan antar data dan membandingkan dengan standar pabrikan. 3) Ikuti langkah optimasi per item. 4) Verifikasi: item berubah hijau bila sudah sesuai standar."),
                        fontSize = 13.sp,
                    )
                    if (vm.optSpecName.isNotEmpty()) InfoLine(tr("Standar acuan"), vm.optSpecName)
                    Text(
                        tr("Aplikasi tidak mengubah setelan ECU. Optimasi dilakukan dengan perbaikan/perawatan, lalu dibuktikan lewat pembacaan ulang."),
                        fontSize = 12.sp, color = Color(0xFF616161), modifier = Modifier.padding(top = 4.dp),
                    )
                }
            }
        }
        item {
            Row(Modifier.fillMaxWidth().padding(vertical = 10.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                listOf(tr("Pindai"), tr("Analisa AI"), tr("Optimasi"), tr("Verifikasi")).forEachIndexed { i, label ->
                    val active = phase >= i + 1 || (i == 0 && phase >= 1)
                    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.weight(1f)) {
                        Box(
                            Modifier.size(26.dp).background(if (active) OptGreen else OptGrey, CircleShape),
                            contentAlignment = Alignment.Center,
                        ) { Text("${i + 1}", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold) }
                        Text(label, fontSize = 11.sp, color = if (active) OptGreen else Color.Gray)
                    }
                }
            }
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                Button(
                    onClick = { vm.startOptimize() },
                    enabled = !vm.optBusy && vm.connState == ConnState.CONNECTED,
                    modifier = Modifier.weight(1f).height(50.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = ScanRed),
                ) { Text(if (optList.isEmpty()) tr("MULAI PINDAI") else tr("PINDAI ULANG"), fontWeight = FontWeight.Bold) }
                OutlinedButton(
                    onClick = { vm.verifyAllOpt() },
                    enabled = !vm.optBusy && vm.optScanned,
                    modifier = Modifier.weight(1f).height(50.dp),
                ) { Text(tr("VERIFIKASI SEMUA")) }
            }
        }
        if (optList.isNotEmpty()) {
            item {
                Column(Modifier.padding(top = 10.dp)) {
                    val frac = if (counted.isEmpty()) 0f else green.toFloat() / counted.size
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(trf("Sesuai standar: %s / %s", green, counted.size), fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                        if (vm.optBusy) CircularProgressIndicator(Modifier.size(18.dp), color = ScanRed, strokeWidth = 2.dp)
                    }
                    LinearProgressIndicator(
                        progress = { frac },
                        modifier = Modifier.fillMaxWidth().height(10.dp).padding(top = 4.dp),
                        color = OptGreen,
                        trackColor = Color(0xFFE0E0E0),
                    )
                    Text(vm.optStatus, fontSize = 12.sp, color = Color.Gray, modifier = Modifier.padding(top = 4.dp))
                }
            }
        }
        if (report != null && vm.optScanned) {
            item { AiSummaryCard(vm, report, onTest = { showTest = true }) }
        }
        if (optList.isNotEmpty()) {
            item { SectionTitle(tr("Daftar pemindaian")) }
            items(optList, key = { it.id }) { oi ->
                OptItemRow(oi, vm, onClear = { confirmClear = true })
            }
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth().padding(vertical = 10.dp)) {
                    if (optList.any { it.dtc != null && !it.state.green }) {
                        OutlinedButton(onClick = { confirmClear = true }, enabled = !vm.optBusy, modifier = Modifier.weight(1f)) {
                            Text(tr("Hapus kode setelah perbaikan"))
                        }
                    }
                    Button(
                        onClick = { ShareUtil.shareText(context, tr("Hasil Optimalkan Kendaraan"), vm.optimizeShareText()) },
                        enabled = report != null && vm.optScanned,
                        modifier = Modifier.weight(1f),
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF25D366)),
                    ) { Text(tr("Bagikan hasil")) }
                }
            }
        }
    }

    if (confirmClear) {
        AlertDialog(
            onDismissRequest = { confirmClear = false },
            title = { Text(tr("Hapus kode setelah perbaikan?")) },
            text = {
                Text(
                    tr("Lakukan hanya bila komponen sudah diperbaiki. Syarat: mesin MATI, kunci kontak ON.\n\nSetelah dihapus, item kode berstatus \"Menunggu uji jalan\" dan baru hijau bila kode tidak muncul lagi setelah dikendarai. Freeze Frame dan monitor kesiapan ikut ter-reset. Setelan ECU tidak berubah.")
                )
            },
            confirmButton = {
                TextButton(onClick = { confirmClear = false; vm.clearCodesOpt() }) {
                    Text(tr("HAPUS KODE"), color = ScanRed, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = { TextButton(onClick = { confirmClear = false }) { Text(tr("Batal")) } },
        )
    }
    if (showTest) Test2500Dialog(vm) { showTest = false }
}

@Composable
private fun AiSummaryCard(vm: ScannerViewModel, report: com.santech.autoscanid.optimize.AiReport, onTest: () -> Unit) {
    Card(
        Modifier.fillMaxWidth().padding(top = 10.dp),
        colors = CardDefaults.cardColors(containerColor = Color(0xFFF3E5F5)),
    ) {
        Column(Modifier.padding(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier.size(64.dp).background(
                        when {
                            report.score >= 90 -> OptGreen
                            report.score >= 75 -> Color(0xFF7CB342)
                            report.score >= 50 -> Color(0xFFEF6C00)
                            else -> Color(0xFFC62828)
                        }, CircleShape,
                    ),
                    contentAlignment = Alignment.Center,
                ) { Text("${report.score}", color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Bold) }
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(trf("Skor kesehatan: %s", report.grade), fontWeight = FontWeight.Bold)
                    Text(report.headline, fontSize = 13.sp)
                }
            }
            if (report.insights.isNotEmpty()) {
                Text(tr("Analisa AI"), fontWeight = FontWeight.Bold, color = Color(0xFF6A1B9A), modifier = Modifier.padding(top = 10.dp))
            }
            report.insights.forEachIndexed { i, ins ->
                Column(Modifier.padding(top = 8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("${i + 1}. ${ins.title}", fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                        Text(
                            trf("Keyakinan %s", tr(ins.confidence.label)),
                            fontSize = 11.sp, color = Color.White,
                            modifier = Modifier
                                .background(
                                    when (ins.confidence) {
                                        Confidence.HIGH -> OptGreen
                                        Confidence.MEDIUM -> Color(0xFFEF6C00)
                                        Confidence.LOW -> Color.Gray
                                    }, RoundedCornerShape(4.dp),
                                )
                                .padding(horizontal = 6.dp, vertical = 2.dp),
                        )
                    }
                    Text(ins.reasoning, fontSize = 13.sp, color = Color(0xFF424242))
                    ins.actions.forEach { a -> Text("• $a", fontSize = 13.sp) }
                }
            }
            val trim = vm.optItems.firstOrNull { it.id == com.santech.autoscanid.optimize.Optimizer.TRIM }
            if (trim != null && (trim.state == OptState.ACTION || trim.state == OptState.CRITICAL)) {
                OutlinedButton(onClick = onTest, modifier = Modifier.padding(top = 10.dp)) { Text(tr("Tes 2500 rpm (bantu AI)")) }
            }
            Text(
                tr("AI offline: sistem pakar berbasis aturan & spesifikasi pabrikan, berjalan di HP tanpa internet."),
                fontSize = 11.sp, color = Color.Gray, modifier = Modifier.padding(top = 8.dp),
            )
        }
    }
}

@Composable
private fun OptItemRow(item: OptItem, vm: ScannerViewModel, onClear: () -> Unit) {
    var open by remember(item.id) { mutableStateOf(false) }
    val color = stateColor(item.state)
    Card(
        Modifier
            .fillMaxWidth()
            .padding(vertical = 3.dp)
            .clickable(enabled = item.state != OptState.QUEUED && item.state != OptState.SCANNING) { open = !open },
        colors = CardDefaults.cardColors(
            containerColor = if (item.state.green) Color(0xFFE8F5E9) else Color(0xFFFAFAFA),
        ),
    ) {
        Column(Modifier.padding(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(26.dp).background(color, CircleShape), contentAlignment = Alignment.Center) {
                    when {
                        item.state == OptState.SCANNING ->
                            CircularProgressIndicator(Modifier.size(16.dp), color = Color.White, strokeWidth = 2.dp)
                        item.state.green -> Text("✓", color = Color.White, fontWeight = FontWeight.Bold)
                        item.state == OptState.CRITICAL || item.state == OptState.ACTION ->
                            Text("!", color = Color.White, fontWeight = FontWeight.Bold)
                        else -> Unit
                    }
                }
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text(tr(item.title), fontWeight = FontWeight.Medium, fontSize = 14.sp,
                        color = if (item.state == OptState.QUEUED) Color.Gray else Color(0xFF212121))
                    if (item.measured.isNotEmpty()) Text(item.measured, fontSize = 12.sp, color = Color(0xFF616161))
                }
                Text(tr(item.state.label), fontSize = 11.sp, color = if (item.state == OptState.NOT_AVAILABLE) Color.Gray else color,
                    fontWeight = FontWeight.Bold, modifier = Modifier.width(92.dp))
            }
            if (open) {
                if (item.spec.isNotEmpty()) InfoLine(tr("Standar"), item.spec)
                if (item.source.isNotEmpty()) Text(trf("Sumber: %s", item.source), fontSize = 11.sp, color = Color.Gray)
                if (item.finding.isNotEmpty()) Text(item.finding, fontSize = 13.sp, modifier = Modifier.padding(top = 4.dp))
                if (item.aiNote.isNotEmpty()) {
                    Text(
                        trf("AI (keyakinan %s): %s", item.confidence, item.aiNote),
                        fontSize = 13.sp, color = Color(0xFF6A1B9A), modifier = Modifier.padding(top = 4.dp),
                    )
                }
                if (item.steps.isNotEmpty() && !item.state.green) {
                    Text(tr("Langkah optimasi:"), fontWeight = FontWeight.Bold, fontSize = 13.sp, modifier = Modifier.padding(top = 6.dp))
                    item.steps.forEachIndexed { i, s -> Text("${i + 1}. $s", fontSize = 13.sp) }
                }
                if (!item.state.green && item.state != OptState.NOT_AVAILABLE) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 6.dp)) {
                        Button(
                            onClick = { vm.verifyOptItem(item.id) },
                            enabled = !vm.optBusy,
                            colors = ButtonDefaults.buttonColors(containerColor = OptGreen),
                        ) { Text(tr("Sudah dikerjakan → Verifikasi")) }
                        if (item.dtc != null && item.state != OptState.VERIFY_DRIVE) {
                            OutlinedButton(onClick = onClear, enabled = !vm.optBusy) { Text(tr("Hapus kode")) }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun Test2500Dialog(vm: ScannerViewModel, onClose: () -> Unit) {
    AlertDialog(
        onDismissRequest = { if (!vm.testRunning) onClose() },
        title = { Text(tr("Tes 2500 rpm")) },
        text = {
            Column {
                Text(
                    tr("Tes ini membandingkan fuel trim saat idle dan saat 2.500 rpm untuk membedakan kebocoran vakum dari masalah suplai bensin/MAF.\n\nSyarat: mesin panas, transmisi P/N, rem tangan ditarik, kendaraan DIAM.\nSetelah menekan MULAI, injak gas perlahan dan tahan di sekitar 2.500 rpm (2.200–2.800) ± 30 detik."),
                    fontSize = 13.sp,
                )
                if (vm.testRunning) {
                    Spacer(Modifier.height(8.dp))
                    Text(trf("Sisa waktu: %s detik", vm.testSecondsLeft), fontWeight = FontWeight.Bold)
                    Text(trf("RPM sekarang: %s", vm.testRpm?.let { String.format(java.util.Locale.US, "%.0f", it) } ?: "-"))
                    Text(trf("Sampel valid: %s / 15", vm.testValid))
                }
                vm.testResult?.let { r ->
                    Spacer(Modifier.height(8.dp))
                    Text(
                        trf("Fuel trim total: idle %.1f %% → 2500 rpm %.1f %%", r.idleTotal, r.highTotal),
                        fontWeight = FontWeight.Bold,
                    )
                }
                if (vm.testMessage.isNotEmpty()) Text(vm.testMessage, color = ScanRedDark, modifier = Modifier.padding(top = 6.dp))
            }
        },
        confirmButton = {
            TextButton(onClick = { vm.runTest2500() }, enabled = !vm.testRunning && !vm.optBusy) {
                Text(tr("MULAI"), color = ScanRed, fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = { TextButton(onClick = onClose, enabled = !vm.testRunning) { Text(tr("Tutup")) } },
    )
}
