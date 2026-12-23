package com.santech.autoscanid.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.santech.autoscanid.guide.MenuGuides
import com.santech.autoscanid.i18n.I18n
import com.santech.autoscanid.i18n.Lang
import com.santech.autoscanid.i18n.tr
import com.santech.autoscanid.i18n.trf
import com.santech.autoscanid.monitor.Level
import com.santech.autoscanid.monitor.MonId
import com.santech.autoscanid.monitor.MonReading
import com.santech.autoscanid.monitor.MonitorRules
import com.santech.autoscanid.optimize.Specs

// ============================================================== Pemilih bahasa (pertama kali dibuka)

@Composable
fun LanguagePickerScreen(suggested: Lang, onPick: (Lang) -> Unit) {
    Column(
        Modifier
            .fillMaxSize()
            .background(Color.White)
            .padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text("AutoScan ID", color = ScanRed, fontWeight = FontWeight.Bold, fontSize = 30.sp)
        Spacer(Modifier.height(8.dp))
        Text("Pilih Bahasa\nChoose Language\n言語を選択", textAlign = TextAlign.Center, fontSize = 18.sp, color = Color(0xFF424242))
        Spacer(Modifier.height(24.dp))
        Lang.entries.forEach { l ->
            val isSuggested = l == suggested
            Button(
                onClick = { onPick(l) },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 6.dp)
                    .height(56.dp),
                colors = ButtonDefaults.buttonColors(containerColor = if (isSuggested) ScanRed else Color(0xFF616161)),
            ) {
                Text(
                    (if (l == Lang.ID) "🇮🇩  " else if (l == Lang.EN) "🇬🇧  " else "🇯🇵  ") + l.nativeName,
                    fontSize = 18.sp, fontWeight = FontWeight.Bold,
                )
            }
        }
        Spacer(Modifier.height(16.dp))
        Text(
            "Bisa diganti nanti di Pengaturan · Can be changed later in Settings · 後で設定から変更できます",
            textAlign = TextAlign.Center, fontSize = 12.sp, color = Color.Gray,
        )
    }
}

// ============================================================== Strip panduan langkah (setiap menu)

@Composable
fun GuideStrip(vm: ScannerViewModel) {
    val steps = MenuGuides.steps(vm.screen.name, I18n.lang)
    if (steps.isEmpty()) return
    Column(
        Modifier
            .fillMaxWidth()
            .background(Color(0xFFE3F2FD))
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .clickable { vm.guideExpanded = !vm.guideExpanded }
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                "📘  " + trf("Panduan langkah (%s)", steps.size),
                fontWeight = FontWeight.Bold, color = Color(0xFF0D47A1), modifier = Modifier.weight(1f),
            )
            Text(if (vm.guideExpanded) "▲" else "▼", color = Color(0xFF0D47A1))
        }
        if (vm.guideExpanded) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .heightIn(max = 280.dp)
                    .verticalScroll(rememberScrollState())
                    .padding(start = 12.dp, end = 12.dp, bottom = 8.dp)
            ) {
                steps.forEachIndexed { i, st ->
                    Row(Modifier.padding(bottom = 8.dp)) {
                        Box(
                            Modifier
                                .size(22.dp)
                                .background(Color(0xFF1565C0), CircleShape),
                            contentAlignment = Alignment.Center,
                        ) { Text("${i + 1}", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold) }
                        Spacer(Modifier.width(8.dp))
                        Column(Modifier.weight(1f)) {
                            Text(st.title, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                            Text(st.body, fontSize = 13.sp, color = Color(0xFF37474F))
                        }
                    }
                }
                TextButton(onClick = { vm.guideExpanded = false }) { Text(tr("Tutup panduan"), color = Color(0xFF0D47A1)) }
            }
        }
    }
}

// ============================================================== Pengaturan

@Composable
fun SettingsScreen(vm: ScannerViewModel) {
    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(vertical = 8.dp)
    ) {
        HomeCard(tr("Bahasa")) {
            Lang.entries.forEach { l ->
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clickable { vm.setLanguage(l) }
                        .padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    RadioButton(selected = vm.lang == l, onClick = { vm.setLanguage(l) })
                    Column {
                        Text(l.nativeName, fontWeight = FontWeight.Medium)
                        Text(l.englishName, style = MaterialTheme.typography.bodySmall, color = Color.Gray)
                    }
                }
            }
            if (vm.lang != Lang.ID) {
                Text(
                    tr("Catatan: penjelasan diagnosa detail (arti kode kerusakan, panduan perbaikan, saran AI, hasil uji, dan laporan PDF) saat ini masih Bahasa Indonesia."),
                    style = MaterialTheme.typography.bodySmall, color = Color.Gray, modifier = Modifier.padding(top = 6.dp),
                )
            }
        }
        HomeCard(tr("Koneksi adaptor")) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(tr("Mode adaptor lambat (waktu tunggu 3×)"))
                    Text(
                        tr("Menunggu balasan adaptor & ECU 3× lebih lama, dan meminta adaptor menunggu ECU maksimal (ATAT0, ATSTFF). Koneksi bisa memakan waktu beberapa menit."),
                        style = MaterialTheme.typography.bodySmall, color = Color.Gray,
                    )
                }
                Switch(checked = vm.slowAdapter, onCheckedChange = { vm.changeSlowAdapter(it) })
            }
        }
        HomeCard(tr("Panduan")) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(tr("Tampilkan panduan langkah otomatis"), modifier = Modifier.weight(1f))
                Switch(checked = vm.autoGuide, onCheckedChange = { vm.changeAutoGuide(it) })
            }
            OutlinedButton(onClick = { vm.resetGuides() }, modifier = Modifier.padding(top = 6.dp)) {
                Text(tr("Tampilkan lagi semua panduan"))
            }
            OutlinedButton(onClick = { vm.openGuide() }, modifier = Modifier.padding(top = 6.dp)) {
                Text(tr("📖  Cara Pakai Aplikasi"))
            }
        }
        HomeCard(tr("Tentang aplikasi")) {
            InfoLine(tr("Versi"), "1.2")
            Text(
                tr("Keamanan: aplikasi hanya mengirim perintah baca standar OBD. Perintah tulis/aktuator diblokir."),
                style = MaterialTheme.typography.bodySmall, color = Color.Gray,
            )
        }
    }
}

// ============================================================== Monitoring Real-Time

private fun levelColor(l: Level): Color = when (l) {
    Level.OK -> OkGreen
    Level.INFO -> Color(0xFF1565C0)
    Level.WARN -> WarnAmber
    Level.ALERT -> ScanRed
    Level.NA -> Color(0xFF9E9E9E)
}

private fun levelBg(l: Level): Color = when (l) {
    Level.OK -> Color(0xFFF1F8E9)
    Level.INFO -> Color(0xFFF5F9FF)
    Level.WARN -> Color(0xFFFFF8E1)
    Level.ALERT -> Color(0xFFFFEBEE)
    Level.NA -> Color(0xFFF5F5F5)
}

@Composable
fun MonitorScreen(vm: ScannerViewModel) {
    val readings = vm.monReadings
    val engine = vm.monEngine()
    val spec = remember(vm.vehicle) { Specs.forVehicle(vm.vehicle) }
    var detail by remember { mutableStateOf<MonId?>(null) }

    LazyVerticalGrid(
        columns = GridCells.Adaptive(minSize = 160.dp),
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        item(span = { GridItemSpan(maxLineSpan) }) {
            Column {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Button(
                        onClick = { if (vm.monRunning) vm.stopMonitor() else vm.startMonitor() },
                        enabled = vm.connState == ConnState.CONNECTED,
                        colors = ButtonDefaults.buttonColors(containerColor = if (vm.monRunning) Color(0xFF616161) else ScanRed),
                    ) { Text(if (vm.monRunning) tr("JEDA") else tr("MULAI MONITORING"), fontWeight = FontWeight.Bold) }
                    OutlinedButton(onClick = { vm.resetMonitorMinMax() }) { Text(tr("Reset min/maks")) }
                }
                Text(
                    (if (vm.monRunning) "● " + trf("LIVE · %s data/detik", MonitorRules.fmt(vm.monRate, 1)) else tr("Dijeda")) +
                        "  ·  " + trf("Standar: %s", spec.name),
                    style = MaterialTheme.typography.bodySmall,
                    color = if (vm.monRunning) OkGreen else Color.Gray,
                    modifier = Modifier.padding(top = 4.dp),
                )
                if (vm.connState != ConnState.CONNECTED) {
                    Text(tr("Belum terhubung ke ECU. Kembali ke Dashboard dan tekan CONNECT."), color = ScanRed, modifier = Modifier.padding(top = 4.dp))
                }
            }
        }

        val alerts = readings.filter { it.status.level == Level.ALERT }
        if (alerts.isNotEmpty()) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                Column(
                    Modifier
                        .fillMaxWidth()
                        .background(ScanRed, RoundedCornerShape(8.dp))
                        .padding(10.dp)
                ) {
                    alerts.forEach { a ->
                        Text("⚠ ${tr(a.id.nameKey)}: ${a.status.note.text()}", color = Color.White, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }

        if (readings.isNotEmpty() && engine != null) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                    readings.firstOrNull { it.id == MonId.RPM }?.let { Gauge(it, 0.0, 8000.0, engine.display(it)) }
                    readings.firstOrNull { it.id == MonId.SPEED }?.let { Gauge(it, 0.0, 200.0, engine.display(it)) }
                    readings.firstOrNull { it.id == MonId.COOLANT }?.let { Gauge(it, 40.0, 120.0, engine.display(it)) }
                }
            }
            items(readings, key = { it.id.name }) { r ->
                ParamCard(r, engine.display(r)) { detail = r.id }
            }
        } else {
            item(span = { GridItemSpan(maxLineSpan) }) {
                Text(
                    tr("Tekan MULAI MONITORING untuk membaca data mesin secara langsung. Hidupkan mesin agar semua parameter terbaca."),
                    modifier = Modifier.padding(8.dp),
                )
            }
        }
        item(span = { GridItemSpan(maxLineSpan) }) {
            Text(
                tr("Nilai standar mengikuti Data List manual servis pabrikan (Toyota, Honda, Mitsubishi) dan berlaku saat mesin panas, idle, kendaraan diam. Semua data hanya dibaca (SAE J1979 Mode 01)."),
                style = MaterialTheme.typography.bodySmall, color = Color.Gray, modifier = Modifier.padding(4.dp),
            )
        }
    }

    val id = detail
    if (id != null && engine != null) {
        val r = readings.firstOrNull { it.id == id }
        AlertDialog(
            onDismissRequest = { detail = null },
            title = { Text("${id.no}. ${tr(id.nameKey)}", fontWeight = FontWeight.Bold) },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    InfoLine(tr("Fungsi"), tr(id.functionKey))
                    if (r != null) {
                        InfoLine(tr("Nilai sekarang"), "${engine.display(r)} ${if (id == MonId.FUEL_SYS || id == MonId.MIL) "" else r.unit}".trim())
                        InfoLine(tr("Min / Maks"), "${r.min?.let { MonitorRules.fmt(it, 2) } ?: "--"} / ${r.max?.let { MonitorRules.fmt(it, 2) } ?: "--"}")
                        Text(r.status.note.text(), color = levelColor(r.status.level), fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 4.dp))
                        if (r.history.size >= 2) Sparkline(r.history, levelColor(r.status.level), 60)
                    }
                    Text(tr("Nilai normal"), fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 8.dp))
                    Text(MonitorRules.reference(id, spec).text(), style = MaterialTheme.typography.bodySmall)
                    Text(trf("Sumber: %s", MonitorRules.source(id, spec)), fontSize = 11.sp, color = Color.Gray, modifier = Modifier.padding(top = 6.dp))
                }
            },
            confirmButton = { TextButton(onClick = { detail = null }) { Text(tr("Tutup")) } },
        )
    }
}

@Composable
private fun ParamCard(r: MonReading, value: String, onClick: () -> Unit) {
    val lvl = r.status.level
    Card(
        Modifier
            .fillMaxWidth()
            .border(1.5.dp, levelColor(lvl).copy(alpha = 0.6f), RoundedCornerShape(10.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(10.dp),
        colors = CardDefaults.cardColors(containerColor = levelBg(lvl)),
    ) {
        Column(Modifier.padding(10.dp)) {
            Text(
                "${r.id.no}. ${tr(r.id.nameKey)}",
                fontSize = 12.sp, color = Color(0xFF424242), maxLines = 2, overflow = TextOverflow.Ellipsis,
            )
            Row(verticalAlignment = Alignment.Bottom) {
                Text(
                    value, fontWeight = FontWeight.Bold, color = levelColor(lvl),
                    fontSize = if (r.id == MonId.FUEL_SYS || r.id == MonId.MIL) 14.sp else 26.sp,
                    maxLines = 2, overflow = TextOverflow.Ellipsis,
                )
                if (r.id != MonId.FUEL_SYS && r.id != MonId.MIL) {
                    Spacer(Modifier.width(4.dp))
                    Text(r.unit, fontSize = 12.sp, color = Color.Gray, modifier = Modifier.padding(bottom = 4.dp))
                }
            }
            Text(r.status.note.text(), fontSize = 11.sp, color = levelColor(lvl), maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (r.history.size >= 2) Sparkline(r.history, levelColor(lvl), 26)
            if (r.min != null && r.max != null && r.id != MonId.FUEL_SYS && r.id != MonId.MIL) {
                Text(
                    "min ${MonitorRules.fmt(r.min, 1)} · max ${MonitorRules.fmt(r.max, 1)}",
                    fontSize = 10.sp, color = Color.Gray,
                )
            }
        }
    }
}

@Composable
private fun Sparkline(values: List<Double>, color: Color, heightDp: Int) {
    Canvas(
        Modifier
            .fillMaxWidth()
            .height(heightDp.dp)
            .padding(vertical = 2.dp)
    ) {
        val mn = values.min()
        val mx = values.max()
        val span = if (mx - mn < 1e-9) 1.0 else mx - mn
        val stepX = size.width / (values.size - 1).coerceAtLeast(1)
        val path = Path()
        values.forEachIndexed { i, v ->
            val x = i * stepX
            val y = (size.height - ((v - mn) / span * size.height)).toFloat()
            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        drawPath(path, color, style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round))
        drawCircle(color, radius = 3.dp.toPx(), center = Offset((values.size - 1) * stepX,
            (size.height - ((values.last() - mn) / span * size.height)).toFloat()))
    }
}

@Composable
private fun Gauge(r: MonReading, min: Double, max: Double, value: String) {
    val frac = ((r.value ?: min) - min) / (max - min)
    val color = levelColor(r.status.level)
    Box(Modifier.size(104.dp), contentAlignment = Alignment.Center) {
        Canvas(Modifier.size(96.dp)) {
            val stroke = Stroke(width = 9.dp.toPx(), cap = StrokeCap.Round)
            drawArc(Color(0xFFE0E0E0), startAngle = 135f, sweepAngle = 270f, useCenter = false, style = stroke)
            drawArc(color, startAngle = 135f, sweepAngle = (270f * frac.coerceIn(0.0, 1.0)).toFloat(), useCenter = false, style = stroke)
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(value, fontWeight = FontWeight.Bold, fontSize = 20.sp, color = color)
            Text(r.unit, fontSize = 11.sp, color = Color.Gray)
        }
    }
}
