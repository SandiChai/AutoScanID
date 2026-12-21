package com.santech.autoscanid.ui

import com.santech.autoscanid.i18n.tr
import com.santech.autoscanid.i18n.trf
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.santech.autoscanid.component.ComponentTestDef
import com.santech.autoscanid.component.ComponentTests
import com.santech.autoscanid.component.TestResult
import com.santech.autoscanid.component.TestStatus
import com.santech.autoscanid.learning.LearnKind
import com.santech.autoscanid.obd.EcuIdentityParser

// ============================================================== Komponen bersama

@Composable
private fun NoteBox(text: String, bg: Color = Color(0xFFFFF8E1), fg: Color = Color(0xFF5D4037)) {
    Text(
        text,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 6.dp)
            .background(bg, RoundedCornerShape(6.dp))
            .padding(10.dp),
        style = MaterialTheme.typography.bodySmall,
        color = fg,
    )
}

@Composable
private fun Bullets(lines: List<String>) {
    lines.forEach { Text("• $it", style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 2.dp)) }
}

@Composable
private fun Source(text: String) {
    Text(trf("Acuan: %s", text), style = MaterialTheme.typography.bodySmall, color = Color.Gray, fontSize = 11.sp,
        modifier = Modifier.padding(top = 4.dp))
}

@Composable
private fun NotConnectedHint(vm: ScannerViewModel) {
    if (vm.connState != ConnState.CONNECTED) NoteBox(tr("Belum terhubung ke ECU. Kembali ke Dashboard dan tekan CONNECT."), Color(0xFFFFEBEE), ScanRedDark)
}

private fun statusColor(s: TestStatus): Color = when (s) {
    TestStatus.PASS -> OkGreen
    TestStatus.WARN -> WarnAmber
    TestStatus.FAIL -> ScanRed
    TestStatus.NO_DATA -> Color.Gray
}

private fun statusLabel(s: TestStatus): String = when (s) {
    TestStatus.PASS -> tr("NORMAL")
    TestStatus.WARN -> tr("PERLU PERHATIAN")
    TestStatus.FAIL -> tr("BERMASALAH")
    TestStatus.NO_DATA -> tr("BELUM ADA HASIL")
}

// ============================================================== 1. Engine Learning

@Composable
fun LearnScreen(vm: ScannerViewModel) {
    val proc = vm.learnProcedure
    val idx = vm.learnIndex
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(vertical = 8.dp)) {
        NotConnectedHint(vm)
        HomeCard(tr(proc.name)) {
            Text(tr("Kapan diperlukan:"), fontWeight = FontWeight.Medium, style = MaterialTheme.typography.bodySmall)
            Bullets(proc.whenNeeded)
            Source(proc.source)
        }
        proc.dealerOnly.forEach { NoteBox(trf("Perlu alat bengkel resmi: %s", it)) }
        NoteBox(tr("Aplikasi hanya MEMANTAU data ECU (RPM, suhu, kecepatan) dan memandu Anda. Tidak ada nilai yang ditulis ke ECU. Lakukan di tempat terbuka, kendaraan diam, rem tangan ditarik."), Color(0xFFE8F5E9), OkGreen)

        proc.steps.forEachIndexed { i, step ->
            val done = i < idx
            val current = i == idx
            Card(
                Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp),
                colors = CardDefaults.cardColors(
                    containerColor = when { done -> Color(0xFFE8F5E9); current -> Color(0xFFFFFFFF); else -> Color(0xFFF5F5F5) },
                ),
                elevation = CardDefaults.cardElevation(defaultElevation = if (current) 3.dp else 0.dp),
            ) {
                Column(Modifier.padding(12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            Modifier.size(26.dp).background(if (done) OkGreen else if (current) ScanRed else Color(0xFFBDBDBD), CircleShape),
                            contentAlignment = Alignment.Center,
                        ) { Text(if (done) "✓" else "${i + 1}", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 13.sp) }
                        Spacer(Modifier.width(10.dp))
                        Text(tr(step.title), fontWeight = FontWeight.Bold, color = if (done || current) Color(0xFF212121) else Color.Gray)
                    }
                    if (current || done) Text(step.instruction, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 6.dp))
                    if (current) {
                        val p = vm.learnProgress
                        if (vm.toolBusy && p != null) {
                            LinearProgressIndicator(progress = { p.fraction }, modifier = Modifier.fillMaxWidth().padding(top = 8.dp), color = OkGreen)
                            Text(p.message, modifier = Modifier.padding(top = 4.dp), fontWeight = FontWeight.Medium)
                            p.warning?.let { Text("⚠ $it", color = ScanRed, style = MaterialTheme.typography.bodySmall) }
                            Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                step.userFinishLabel?.let { label ->
                                    OutlinedButton(onClick = { vm.learnUserFinished() }) { Text(label) }
                                }
                                TextButton(onClick = { vm.cancelTool() }) { Text(tr("BATAL"), color = ScanRed) }
                            }
                        } else {
                            Button(
                                onClick = { vm.learnRunCurrent() },
                                enabled = vm.connState == ConnState.CONNECTED,
                                modifier = Modifier.padding(top = 8.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = ScanRed),
                            ) { Text(if (step.kind == LearnKind.CONFIRM) tr("SUDAH, LANJUT") else tr("MULAI")) }
                        }
                    }
                }
            }
        }

        if (idx >= proc.steps.size) {
            val v = vm.learnVerdict
            HomeCard(tr("Hasil Engine Learning")) {
                if (v == null) Text(tr("Prosedur selesai."))
                else {
                    Text(if (v.success) tr("BERHASIL — idle normal") else tr("BELUM NORMAL"),
                        color = if (v.success) OkGreen else ScanRed, fontWeight = FontWeight.Bold, fontSize = 18.sp)
                    InfoLine(tr("Idle terukur"), v.measured)
                    Bullets(v.messages)
                }
                OutlinedButton(onClick = { vm.learnReset() }, modifier = Modifier.padding(top = 8.dp)) { Text(tr("ULANGI PROSEDUR")) }
            }
        }
    }
}

// ============================================================== 2. Actuator Test (Uji Komponen pasif)

@Composable
fun ComponentScreen(vm: ScannerViewModel) {
    val defs = remember(vm.connState) { vm.compDefinitions() }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(vertical = 8.dp)) {
        NotConnectedHint(vm)
        NoteBox(ComponentTests.ACTIVE_TEST_NOTE)
        defs.forEach { def -> ComponentCard(vm, def) }
    }
}

@Composable
private fun ComponentCard(vm: ScannerViewModel, def: ComponentTestDef) {
    val running = vm.compRunning == def.id
    HomeCard(tr(def.title)) {
        Text(trf("Pengganti: %s", def.replaces), style = MaterialTheme.typography.bodySmall, color = Color.Gray)
        Text(def.purpose, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 4.dp))
        Text(tr("Syarat:"), fontWeight = FontWeight.Medium, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 4.dp))
        Bullets(def.conditions)
        Source(def.source)

        if (running) {
            val waiting = vm.compWaitingPhase
            Spacer(Modifier.height(8.dp))
            if (waiting >= 0) {
                Text(trf("Langkah %s/%s", waiting + 1, def.phases.size), color = ScanRedDark, fontWeight = FontWeight.Bold)
                Text(def.phases[waiting].instruction, fontWeight = FontWeight.Medium)
                Row(Modifier.padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = { vm.compContinue() }, colors = ButtonDefaults.buttonColors(containerColor = ScanRed)) { Text(tr("MULAI")) }
                    TextButton(onClick = { vm.compStop() }) { Text(tr("BATAL"), color = ScanRed) }
                }
            } else {
                vm.compProgress?.let { p ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        CircularProgressIndicator(Modifier.size(20.dp), color = ScanRed, strokeWidth = 2.dp)
                        Spacer(Modifier.width(8.dp))
                        Text(trf("%s (%s dtk)", p.instruction, p.secondsLeft), fontWeight = FontWeight.Medium)
                    }
                    Text(p.live, fontFamily = FontFamily.Monospace, fontSize = 13.sp, modifier = Modifier.padding(top = 4.dp))
                }
                TextButton(onClick = { vm.compStop() }) { Text(tr("HENTIKAN"), color = ScanRed) }
            }
        } else {
            Button(
                onClick = { vm.compStart(def) },
                enabled = vm.connState == ConnState.CONNECTED && !vm.toolBusy,
                modifier = Modifier.padding(top = 8.dp),
                colors = ButtonDefaults.buttonColors(containerColor = ScanRed),
            ) { Text(tr("MULAI UJI")) }
        }

        val result = vm.compResult
        if (!running && result != null && result.id == def.id) ResultBlock(result)
        val abort = vm.compAbort
        if (!running && abort != null && vm.compResult == null && vm.lastCompId == def.id) {
            Text(trf("Uji dihentikan: %s", abort), color = ScanRed, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 6.dp))
        }
    }
}

@Composable
private fun ResultBlock(r: TestResult) {
    Column(Modifier.padding(top = 8.dp)) {
        Text(statusLabel(r.status), color = Color.White, fontWeight = FontWeight.Bold, fontSize = 12.sp,
            modifier = Modifier.background(statusColor(r.status), RoundedCornerShape(4.dp)).padding(horizontal = 8.dp, vertical = 3.dp))
        Text(r.summary, fontWeight = FontWeight.Medium, modifier = Modifier.padding(top = 4.dp))
        r.details.forEach { Text(it, style = MaterialTheme.typography.bodySmall, fontFamily = FontFamily.Monospace) }
        if (r.advice.isNotEmpty()) {
            Text(tr("Saran:"), fontWeight = FontWeight.Medium, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 4.dp))
            Bullets(r.advice)
        }
    }
}

// ============================================================== 3. ECU Info & Reprogramming

@Composable
fun EcuInfoScreen(vm: ScannerViewModel) {
    val context = LocalContext.current
    val path = EcuIdentityParser.updatePath(vm.vehicle.make)
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(vertical = 8.dp)) {
        NotConnectedHint(vm)
        NoteBox(
            tr("Reprogramming (flash software ECU) TIDAK dilakukan aplikasi ini. Pabrikan mewajibkan software resmi, file kalibrasi yang cocok dengan ECU (dilindungi tanda tangan keamanan), dan catu daya stabil. Bila proses terputus atau tegangan turun, ECU bisa rusak permanen (\"brick\") dan mobil tidak bisa hidup. Yang dilakukan aplikasi: membaca Calibration ID (versi software ECU) agar bengkel resmi bisa mengecek apakah ada update."),
        )
        HomeCard(tr("Identitas Software ECU")) {
            val id = vm.ecuIdentity
            if (id == null) Text(tr("Tekan BACA DATA ECU (kunci kontak ON)."), style = MaterialTheme.typography.bodySmall)
            else {
                InfoLine("VIN", id.vin ?: tr("tidak tersedia dari ECU"))
                id.ecuName?.let { InfoLine(tr("Nama ECU"), it) }
                InfoLine(tr("Protokol"), id.protocol)
                if (id.calibrationIds.isEmpty()) InfoLine("Calibration ID", tr("tidak tersedia (umum pada mobil JDM/lama)"))
                id.calibrationIds.forEachIndexed { i, c -> InfoLine(trf("Calibration ID %s", i + 1), c) }
                id.cvns.forEachIndexed { i, c -> InfoLine("CVN ${i + 1}", c) }
            }
            Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = { vm.readEcuIdentity() }, enabled = vm.connState == ConnState.CONNECTED,
                    colors = ButtonDefaults.buttonColors(containerColor = ScanRed)) { Text(tr("BACA DATA ECU")) }
                if (id != null) OutlinedButton(onClick = {
                    ShareUtil.shareText(context, trf("Data ECU %s", vm.vehicle.title), vm.ecuShareText())
                }) { Text(tr("KIRIM KE BENGKEL")) }
            }
        }
        HomeCard(trf("Cara update resmi (%s)", vm.vehicle.make.display)) {
            InfoLine(tr("Alat"), path.tool)
            Bullets(path.steps)
            path.warnings.forEach { Text("⚠ $it", style = MaterialTheme.typography.bodySmall, color = ScanRedDark, modifier = Modifier.padding(top = 4.dp)) }
            Source(tr("Toyota TSB/Calibration Update Wizard (Techstream mencari update berdasarkan Calibration ID); Honda i-HDS / J2534 Rewrite; Mitsubishi MUT-III. SAE J1979 Mode 09 (CALID/CVN)."))
        }
    }
}

// ============================================================== 4. Clear Fault ECU

@Composable
fun ClearFaultScreen(vm: ScannerViewModel) {
    val context = LocalContext.current
    var confirm by remember { mutableStateOf(false) }
    val backup = vm.cfBackup
    val checks = vm.cfChecks
    val result = vm.cfResult
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(vertical = 8.dp)) {
        NotConnectedHint(vm)
        HomeCard(tr("Langkah aman menghapus kode")) {
            Bullets(listOf(
                tr("1. Cadangkan: kode, Freeze Frame, dan status lampu Check Engine disimpan dulu."),
                tr("2. Cek syarat: mesin MATI, kunci kontak ON, komunikasi & aki baik."),
                tr("3. Hapus (SAE J1979 Mode 04) setelah Anda konfirmasi."),
                tr("4. Verifikasi: kode dibaca ulang untuk memastikan terhapus."),
            ))
            Text(tr("Hapus kode HANYA setelah kerusakan diperbaiki. Menghapus tidak memperbaiki apa pun dan program ECU tidak berubah."),
                style = MaterialTheme.typography.bodySmall, color = ScanRedDark, modifier = Modifier.padding(top = 6.dp))
            Button(onClick = { vm.cfPrepare() }, enabled = vm.connState == ConnState.CONNECTED, modifier = Modifier.padding(top = 8.dp),
                colors = ButtonDefaults.buttonColors(containerColor = ScanRed)) { Text(if (backup == null) tr("1. CADANGKAN & CEK SYARAT") else tr("ULANGI DARI AWAL")) }
        }

        if (backup != null) {
            val hasCodes = backup.stored.isNotEmpty() || backup.pending.isNotEmpty() || backup.monitor?.milOn == true
            HomeCard(tr("Cadangan sebelum dihapus")) {
                InfoLine(tr("Lampu Check Engine"), backup.monitor?.let { if (it.milOn) tr("MENYALA") else tr("mati") } ?: tr("tidak terbaca"))
                InfoLine(tr("Kode stored"), backup.stored.joinToString { it.code }.ifEmpty { "-" })
                InfoLine(tr("Kode pending"), backup.pending.joinToString { it.code }.ifEmpty { "-" })
                if (backup.permanent.isNotEmpty()) InfoLine(tr("Kode permanen"), backup.permanent.joinToString { it.code })
                backup.freeze?.dtc?.let { InfoLine(tr("Freeze Frame"), trf("tersimpan (kode %s)", it)) }
                OutlinedButton(onClick = { ShareUtil.shareText(context, trf("Cadangan kode %s", vm.vehicle.title), vm.cfBackupText()) },
                    modifier = Modifier.padding(top = 6.dp)) { Text(tr("SIMPAN / BAGIKAN CADANGAN")) }
            }
            (backup.stored + backup.pending).distinctBy { it.code }.forEach { DtcCard(it, vm.vehicle.make) }

            if (checks != null) HomeCard(tr("Syarat")) {
                checks.forEach { c ->
                    Row(Modifier.padding(top = 4.dp)) {
                        Text(if (c.ok) "✓" else if (c.blocking) "✗" else "!", color = if (c.ok) OkGreen else if (c.blocking) ScanRed else WarnAmber,
                            fontWeight = FontWeight.Bold, modifier = Modifier.width(22.dp))
                        Column { Text(tr(c.title), fontWeight = FontWeight.Medium); Text(c.detail, style = MaterialTheme.typography.bodySmall) }
                    }
                }
                val ready = checks.none { it.blocking && !it.ok }
                Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { vm.cfRecheck() }) { Text(tr("CEK ULANG")) }
                    Button(onClick = { confirm = true }, enabled = ready && hasCodes && result == null,
                        colors = ButtonDefaults.buttonColors(containerColor = ScanRed)) { Text(tr("HAPUS KODE")) }
                }
                if (!hasCodes) Text(tr("Tidak ada kode & lampu Check Engine mati — tidak perlu dihapus (menghapus akan mereset monitor kesiapan tanpa manfaat)."),
                    style = MaterialTheme.typography.bodySmall, color = OkGreen, modifier = Modifier.padding(top = 6.dp))
            }
        }

        if (result != null) HomeCard(tr("Hasil verifikasi")) {
            val clean = result.success && result.afterStored.isEmpty() && result.afterPending.isEmpty()
            Text(if (clean) tr("KODE TERHAPUS") else tr("PERLU PERHATIAN"), color = if (clean) OkGreen else ScanRed,
                fontWeight = FontWeight.Bold, fontSize = 18.sp)
            Bullets(result.messages)
        }
    }

    if (confirm) {
        AlertDialog(
            onDismissRequest = { confirm = false },
            title = { Text(tr("Hapus kode kerusakan sekarang?")) },
            text = {
                Text(tr("Cadangan sudah disimpan. Yang terhapus: kode, Freeze Frame, dan status monitor kesiapan (siap lagi setelah beberapa kali berkendara). Program dan setelan ECU TIDAK berubah. Aplikasi menolak bila mesin masih hidup."))
            },
            confirmButton = { TextButton(onClick = { confirm = false; vm.cfClear() }) { Text(tr("HAPUS"), color = ScanRed, fontWeight = FontWeight.Bold) } },
            dismissButton = { TextButton(onClick = { confirm = false }) { Text(tr("Batal")) } },
        )
    }
}
