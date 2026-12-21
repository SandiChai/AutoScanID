package com.santech.autoscanid.guide

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class UsageGuideTest {

    /** Cari file sumber, baik dijalankan dari root proyek maupun dari modul app (Gradle). */
    private fun source(rel: String): String {
        val candidates = listOf(File("app/src/main/java/com/santech/autoscanid/$rel"), File("src/main/java/com/santech/autoscanid/$rel"))
        return candidates.first { it.exists() }.readText()
    }

    @Test
    fun stepsOrderIsSafe() {
        val titles = UsageGuide.steps.map { it.title }
        val plug = titles.indexOfFirst { it.contains("Pasang adaptor") }
        val ignition = titles.indexOfFirst { it.contains("kunci kontak") }
        val pair = titles.indexOfFirst { it.contains("Pair adaptor") }
        val connect = titles.indexOfFirst { it.contains("CONNECT") }
        val scan = titles.indexOfFirst { it.contains("Scan Lengkap") }
        val finish = titles.indexOfFirst { it == "Selesai" }
        // Adaptor dipasang saat mesin mati -> kunci kontak ON -> pairing -> sambungkan -> scan -> selesai
        assertTrue(plug in 0 until ignition)
        assertTrue(ignition < pair && pair < connect && connect < scan && scan < finish)
        assertEquals(UsageGuide.steps.size - 1, finish)
        // Hapus kode hanya disebut dengan syarat mesin mati
        val clear = UsageGuide.steps.first { it.title.startsWith("Hapus kode") }
        assertTrue(clear.body.contains("Matikan mesin"))
        assertTrue(UsageGuide.notes.any { it.contains("menyetir") })
    }

    @Test
    fun referencedLabelsExistOnScreen() {
        val ui = listOf("ui/Screens.kt", "ui/ScannerViewModel.kt", "ui/ServiceScreens.kt", "ui/MonitorScreens.kt").joinToString { source(it) }
        for (l in com.santech.autoscanid.i18n.Lang.entries) {
            val all = UsageGuide.steps(l).joinToString(" ") { it.title + " " + it.body }
            val raw = UsageGuide.rawSteps(l).joinToString(" ") { it.title + " " + it.body }
            GuideText.labels(raw).forEach { label ->
                assertTrue("Label \"$label\" tidak ada di layar", ui.contains(label))
                assertTrue("Label \"$label\" tidak tampil di panduan $l",
                    all.contains(com.santech.autoscanid.i18n.I18n.tr(label, l)))
            }
        }
        // Semua langkah Indonesia menyebut label yang sama dengan tombol
        assertTrue(UsageGuide.referencedLabels.containsAll(listOf("CONNECT", "MULAI SCAN LENGKAP", "MULAI MONITORING", "PANDUAN", "PENGATURAN")))
    }

    @Test
    fun errorExplanationsAreIndonesian() {
        val raw = listOf("UNABLE TO CONNECT", "BUS INIT: ...ERROR", "CAN ERROR", "BUS ERROR", "DATA ERROR",
            "FB ERROR", "BUFFER FULL", "LV RESET", "ACT ALERT", "STOPPED", "BUS BUSY")
        raw.forEach { r ->
            val text = com.santech.autoscanid.obd.ObdParser.translateError(r)
            assertTrue("Penjelasan untuk $r harus Bahasa Indonesia: $text",
                listOf("Tidak", "gagal", "Gangguan", "Data", "Memori", "Tegangan", "Adaptor", "Proses", "Jalur").any { text.contains(it) })
            assertTrue(!text.contains("ERROR") && !text.contains("UNABLE"))
        }
        val msg = com.santech.autoscanid.obd.ObdParser.errorOf(listOf("BUS INIT: ...ERROR"))!!
        assertTrue(msg.startsWith("Inisialisasi jalur komunikasi gagal"))
    }
}
