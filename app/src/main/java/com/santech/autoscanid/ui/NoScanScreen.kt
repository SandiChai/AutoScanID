package com.santech.autoscanid.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.santech.autoscanid.i18n.tr
import com.santech.autoscanid.i18n.trf
import com.santech.autoscanid.obd.BlinkCodes
import com.santech.autoscanid.obd.Dtc
import com.santech.autoscanid.obd.DtcCode

/**
 * Bisa dipakai TANPA koneksi ke ECU:
 * 1) Kamus kode — ketik kode P (mis. P0171) atau kode kedip 2 digit (mis. 25).
 * 2) Panduan membaca kode kedip lampu Check Engine Toyota (jumper TC–CG di DLC3).
 */
@Composable
fun NoScanScreen(vm: ScannerViewModel) {
    var input by remember { mutableStateOf("") }
    val make = vm.vehicle.make
    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(vertical = 8.dp)
    ) {
        HomeCard(tr("Kamus kode kerusakan")) {
            Text(
                tr("Ketik kode P dari alat scan lain (mis. P0171) atau kode kedip 2 digit (mis. 25, atau 25, 31)."),
                style = MaterialTheme.typography.bodySmall, color = Color.Gray,
            )
            OutlinedTextField(
                value = input,
                onValueChange = { input = it.take(40) },
                label = { Text(tr("Kode")) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
            )
        }

        val text = input.trim().uppercase()
        val pCodes = Regex("[PCBU][0-9A-F]{4}").findAll(text).map { it.value }.toList().distinct()
        if (pCodes.isNotEmpty()) {
            pCodes.forEach { c -> DtcCard(DtcCode(c, Dtc.describe(c, make)), make) }
        } else if (text.isNotEmpty()) {
            val codes = BlinkCodes.parse(text)
            codes.forEach { n ->
                val b = BlinkCodes.find(n)
                HomeCard(trf("Kode kedip %s", n)) {
                    when {
                        n == 1 -> Text(tr("Normal — tidak ada kode kerusakan tersimpan."), color = OkGreen, fontWeight = FontWeight.Bold)
                        b == null -> Text(tr("Tidak ada di daftar kode mesin Toyota. Bisa jadi kode sistem lain (ABS/airbag) atau salah hitung kedipan."))
                        else -> {
                            Text(b.meaning, fontWeight = FontWeight.Bold)
                            if (b.pCodes.isNotEmpty()) Text(trf("Padanan kode OBD2: %s", b.pCodes.joinToString()), style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
                b?.pCodes?.forEach { c -> DtcCard(DtcCode(c, Dtc.describe(c, make)), make) }
            }
        }

        HomeCard(tr("Baca kode lewat kedipan lampu Check Engine (Toyota)")) {
            Text(
                tr("Cara resmi Toyota bila alat scan tidak bisa terhubung. Hanya untuk Toyota/Lexus dengan soket DLC3 (16 pin)."),
                style = MaterialTheme.typography.bodySmall,
            )
            Text(
                tr("⚠ PENTING: hanya sambungkan pin 13 (TC) dan pin 4 (CG). Lihat angka kecil yang tercetak di soket. JANGAN menyentuh pin 16 (+12 V aki) — korsleting bisa memutus sekring. Bila ragu, minta bantuan bengkel."),
                color = ScanRedDark, fontWeight = FontWeight.Bold,
                modifier = Modifier
                    .padding(top = 8.dp)
                    .background(Color(0xFFFFEBEE), RoundedCornerShape(6.dp))
                    .padding(8.dp),
            )
            listOf(
                tr("1. Kunci kontak OFF. Cabut adaptor ELM327 dari soket OBD."),
                tr("2. Pasang kawat penghubung (mis. klip kertas berlapis isolasi di tengahnya) antara pin 13 (TC) dan pin 4 (CG). Toyota memakai SST 09843-18040 untuk ini."),
                tr("3. Putar kunci kontak ke ON. Mesin TIDAK perlu dihidupkan."),
                tr("4. Amati lampu Check Engine. Kedip cepat terus-menerus (± 4 kali per detik) = normal, tidak ada kode."),
                tr("5. Bila ada kode: hitung kedipan. Contoh kode 25 = 2 kedip, jeda pendek, 5 kedip. Jeda panjang memisahkan kode berikutnya; urutan diulang terus."),
                tr("6. Ketik kode yang terbaca di Kamus kode di atas untuk melihat arti dan panduan perbaikan."),
                tr("7. Selesai: kunci kontak OFF, lalu lepas kawat penghubung."),
            ).forEach { Text(it, modifier = Modifier.padding(top = 6.dp)) }
            Text(
                tr("Catatan: kode 43 (sinyal starter) normal muncul bila mesin belum distarter. Sebagian ECU Toyota versi AS tidak mengeluarkan kode mesin lewat kedipan. Arti kode bisa berbeda per mesin; konfirmasi dengan manual servis."),
                style = MaterialTheme.typography.bodySmall, color = Color.Gray, modifier = Modifier.padding(top = 8.dp),
            )
        }
    }
}
