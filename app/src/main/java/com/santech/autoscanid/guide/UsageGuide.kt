package com.santech.autoscanid.guide

import com.santech.autoscanid.i18n.I18n
import com.santech.autoscanid.i18n.Lang

/** Satu langkah panduan. Teks boleh berisi «Label» = nama tombol/menu (kunci Indonesia) yang diterjemahkan saat tampil. */
data class GuideStep(val title: String, val body: String)

/** Mengganti «Label» dengan label tombol dalam bahasa aktif, diberi tanda kutip. */
object GuideText {
    private val marker = Regex("«([^»]+)»")

    fun render(text: String, l: Lang = I18n.lang): String = marker.replace(text) { m ->
        val label = I18n.tr(m.groupValues[1], l)
        if (l == Lang.JA) "「$label」" else "\"$label\""
    }

    fun labels(text: String): List<String> = marker.findAll(text).map { it.groupValues[1] }.toList()

    fun render(steps: List<GuideStep>, l: Lang = I18n.lang): List<GuideStep> =
        steps.map { GuideStep(render(it.title, l), render(it.body, l)) }
}

/**
 * Pop-up "Cara Pakai" di Dashboard (3 bahasa).
 * Urutan mengikuti prosedur umum alat scan OBD: adaptor dipasang saat mesin mati,
 * baru kunci kontak/mesin dinyalakan, lalu aplikasi disambungkan.
 */
object UsageGuide {

    fun title(l: Lang = I18n.lang): String = when (l) {
        Lang.ID -> "Cara Pakai AutoScan ID"
        Lang.EN -> "How to Use AutoScan ID"
        Lang.JA -> "AutoScan ID の使い方"
    }

    val TITLE: String get() = title()

    private val ID = listOf(
        GuideStep("Parkir dengan aman",
            "Parkir di tempat datar. Tuas transmisi di P (matik) atau netral (manual) dan rem tangan ditarik. Bila mesin akan dihidupkan, pastikan di tempat terbuka/berventilasi, jangan di garasi tertutup."),
        GuideStep("Pasang adaptor ELM327 ke mobil",
            "Saat mesin masih mati, colokkan adaptor ke soket OBD2 16-pin. Letaknya umumnya di bawah dasbor sisi pengemudi. Lampu pada adaptor akan menyala."),
        GuideStep("Nyalakan kunci kontak atau mesin",
            "Putar kunci kontak ke posisi ON. Pada mobil bertombol START, tekan tombol tanpa menginjak rem sampai lampu-lampu di panel instrumen menyala. Untuk membaca kode cukup posisi ON. Untuk Monitoring Real-Time, data sensor, dan Analisa Cepat, hidupkan mesin dan tunggu sampai panas."),
        GuideStep("Pair adaptor dengan HP (cukup sekali)",
            "Aktifkan Bluetooth HP. Di kartu «Koneksi ELM327» tekan «Pilih / Pair» → «Cari adaptor baru» → «PAIR» pada nama adaptor (mis. OBDII atau V-LINK), lalu masukkan PIN 1234 atau 0000. Untuk adaptor Wi-Fi: pilih Wi-Fi, sambungkan HP ke Wi-Fi milik adaptor, lalu isi IP dan port."),
        GuideStep("Isi data kendaraan",
            "Pilih merk, pasar (Standar untuk mobil resmi Indonesia, JDM untuk mobil impor Jepang), tipe, dan tahun. Data ini menentukan protokol yang dicoba, standar pabrikan, dan arti kode khusus pabrikan."),
        GuideStep("Tekan «CONNECT»",
            "Tunggu sampai status berwarna hijau «Terhubung ke ECU». Pada mobil JDM bisa 10–30 detik. Bila gagal: pastikan kunci kontak ON, periksa merk dan pasar, lalu tekan «DISCONNECT» dan «CONNECT» lagi."),
        GuideStep("Jalankan Scan Lengkap",
            "Pilih menu «★ Scan Lengkap & Laporan PDF (Kirim WA)» → «MULAI SCAN LENGKAP». Aplikasi membaca kode kerusakan, Freeze Frame, monitor kesiapan, dan data sensor. Semua hanya membaca, tidak mengubah ECU."),
        GuideStep("Pantau dengan Monitoring Real-Time",
            "Buka «Monitoring Real-Time» → «MULAI MONITORING». 14 parameter utama (RPM, kecepatan, suhu, throttle, beban, MAP, MAF, fuel trim, sensor O2, aki, dll.) tampil langsung dengan warna: hijau normal, kuning perhatian, merah bahaya. Ketuk kartu untuk melihat nilai standar pabrikan."),
        GuideStep("Optimalkan Kendaraan (fitur unggulan)",
            "Di Dashboard tekan «BUKA OPTIMIZER» → «MULAI PINDAI». Item abu-abu dipindai satu per satu dan dibandingkan dengan standar pabrikan. Ikuti langkah optimasi pada item oranye/merah, lalu tekan «Sudah dikerjakan → Verifikasi» sampai item berubah hijau."),
        GuideStep("Lihat temuan dan solusi",
            "Ketuk setiap temuan untuk melihat kemungkinan penyebab dan langkah perbaikan. Untuk gejala yang hanya muncul saat berjalan, gunakan «Perekam Perjalanan» (dioperasikan oleh penumpang)."),
        GuideStep("Kirim laporan",
            "Tekan «KIRIM PDF KE WHATSAPP» atau «Bagikan lainnya», misalnya untuk dikirim ke bengkel langganan."),
        GuideStep("Servis & Perbaikan setelah perbaikan",
            "Di kartu «Servis & Perbaikan»: «Engine Learning (idle relearn)» memandu idle learning resmi pabrikan; «Actuator Test (Uji Komponen)» menguji aki & starter, pengisian, sensor throttle, sensor O2, dan thermostat; «ECU Info & Reprogramming» membaca Calibration ID untuk dicek update-nya di bengkel resmi."),
        GuideStep("Hapus kode (opsional)",
            "Lakukan hanya setelah kerusakan diperbaiki. Matikan mesin, biarkan kunci kontak ON, lalu buka «Clear Fault ECU (hapus kode terpandu)» → «1. CADANGKAN & CEK SYARAT» → «HAPUS KODE». Aplikasi menolak bila mesin masih hidup."),
        GuideStep("Panduan & bahasa",
            "Setiap menu punya tombol «PANDUAN» di bilah atas berisi langkah-langkah menu tersebut. Bahasa (Indonesia, English, 日本語) bisa diganti di «PENGATURAN»."),
        GuideStep("Selesai",
            "Tekan «DISCONNECT», matikan mesin, lalu cabut adaptor. Jangan biarkan adaptor tercolok lama saat mobil tidak dipakai karena dapat menguras aki."),
    )

    private val EN = listOf(
        GuideStep("Park safely",
            "Park on level ground. Shift to P (automatic) or neutral (manual) and apply the parking brake. If the engine will be started, stay in an open, ventilated area — never in a closed garage."),
        GuideStep("Plug the ELM327 adapter into the car",
            "With the engine off, plug the adapter into the 16-pin OBD2 port, usually under the dashboard on the driver's side. The adapter light will turn on."),
        GuideStep("Turn the ignition ON or start the engine",
            "Turn the key to ON. On push-start cars, press START without pressing the brake until the dashboard lights come on. Reading codes only needs ignition ON. For Real-Time Monitoring, sensor data and Quick Check, start the engine and let it warm up."),
        GuideStep("Pair the adapter with your phone (once)",
            "Turn on Bluetooth. In the «Koneksi ELM327» card tap «Pilih / Pair» → «Cari adaptor baru» → «PAIR» next to the adapter (e.g. OBDII or V-LINK), then enter PIN 1234 or 0000. For Wi-Fi adapters: choose Wi-Fi, connect the phone to the adapter's Wi-Fi, then enter its IP and port."),
        GuideStep("Enter vehicle details",
            "Choose make, market (Standard for locally sold cars, JDM for Japanese imports), model and year. This decides which protocols are tried, the manufacturer specifications and the meaning of manufacturer-specific codes."),
        GuideStep("Tap «CONNECT»",
            "Wait until the status turns green: «Terhubung ke ECU». JDM cars may take 10–30 seconds. If it fails: make sure the ignition is ON, check make and market, then tap «DISCONNECT» and «CONNECT» again."),
        GuideStep("Run a Full Scan",
            "Open «★ Scan Lengkap & Laporan PDF (Kirim WA)» → «MULAI SCAN LENGKAP». The app reads trouble codes, Freeze Frame, readiness monitors and sensor data. Everything is read-only; nothing in the ECU is changed."),
        GuideStep("Watch Real-Time Monitoring",
            "Open «Monitoring Real-Time» → «MULAI MONITORING». 14 key parameters (RPM, speed, temperatures, throttle, load, MAP, MAF, fuel trims, O2 sensor, battery, etc.) are shown live with colours: green normal, yellow caution, red danger. Tap a card to see the manufacturer's normal value."),
        GuideStep("Optimize Vehicle (featured)",
            "On the Dashboard tap «BUKA OPTIMIZER» → «MULAI PINDAI». Grey items are scanned one by one and compared with manufacturer standards. Follow the steps on orange/red items, then tap «Sudah dikerjakan → Verifikasi» until the item turns green."),
        GuideStep("Review findings and fixes",
            "Tap each finding to see possible causes and repair steps. For symptoms that only appear while driving, use «Perekam Perjalanan» (operated by a passenger)."),
        GuideStep("Send the report",
            "Tap «KIRIM PDF KE WHATSAPP» or «Bagikan lainnya», e.g. to send it to your workshop."),
        GuideStep("Service & Repair after fixing",
            "In the «Servis & Perbaikan» card: «Engine Learning (idle relearn)» guides the manufacturer's idle learning; «Actuator Test (Uji Komponen)» tests battery & starter, charging, throttle sensor, O2 sensor and thermostat; «ECU Info & Reprogramming» reads the Calibration ID so a dealer can check for software updates."),
        GuideStep("Clear codes (optional)",
            "Only after the fault has been repaired. Turn the engine off, keep the ignition ON, then open «Clear Fault ECU (hapus kode terpandu)» → «1. CADANGKAN & CEK SYARAT» → «HAPUS KODE». The app refuses while the engine is running."),
        GuideStep("Guides & language",
            "Every menu has a «PANDUAN» button in the top bar with that menu's steps. The language (Indonesia, English, 日本語) can be changed in «PENGATURAN»."),
        GuideStep("Finish",
            "Tap «DISCONNECT», switch the engine off and unplug the adapter. Do not leave the adapter plugged in for long while the car is parked; it can drain the battery."),
    )

    private val JA = listOf(
        GuideStep("安全な場所に駐車",
            "平らな場所に駐車し、シフトをP(AT)またはニュートラル(MT)にしてパーキングブレーキをかけます。エンジンをかける場合は屋外など換気の良い場所で行い、閉め切ったガレージでは絶対に行わないでください。"),
        GuideStep("ELM327アダプターを車に接続",
            "エンジン停止中に、16ピンのOBD2コネクター(通常は運転席側ダッシュボード下)へアダプターを差し込みます。アダプターのランプが点灯します。"),
        GuideStep("イグニッションON またはエンジン始動",
            "キーをONにします。プッシュスタート車はブレーキを踏まずにSTARTボタンを押し、メーターのランプが点灯すればONです。故障コードの読み取りはONで十分です。リアルタイムモニタリング、センサーデータ、クイック診断はエンジンを始動して暖機してください。"),
        GuideStep("アダプターとスマホをペアリング(初回のみ)",
            "Bluetoothをオンにします。«Koneksi ELM327»カードで«Pilih / Pair» → «Cari adaptor baru» → アダプター名(例:OBDII、V-LINK)の«PAIR»をタップし、PIN 1234 または 0000 を入力します。Wi-Fiアダプターの場合はWi-Fiを選び、スマホをアダプターのWi-Fiに接続してIPとポートを入力します。"),
        GuideStep("車両情報を入力",
            "メーカー、市場(国内正規車は「標準」、日本からの輸入車は「JDM」)、車種、年式を選びます。試す通信プロトコル、メーカー基準値、メーカー独自コードの意味がこれで決まります。"),
        GuideStep("«CONNECT»をタップ",
            "ステータスが緑の«Terhubung ke ECU»になるまで待ちます。JDM車は10〜30秒かかることがあります。失敗した場合は、イグニッションONを確認し、メーカーと市場を見直してから«DISCONNECT»→«CONNECT»をやり直してください。"),
        GuideStep("フルスキャンを実行",
            "«★ Scan Lengkap & Laporan PDF (Kirim WA)» → «MULAI SCAN LENGKAP»を選びます。故障コード、フリーズフレーム、レディネスモニター、センサーデータを読み取ります。すべて読み取りのみで、ECUは一切変更しません。"),
        GuideStep("リアルタイムモニタリングで監視",
            "«Monitoring Real-Time» → «MULAI MONITORING»を開きます。主要14項目(回転数、車速、温度、スロットル、負荷、MAP、MAF、燃料補正、O2センサー、バッテリーなど)が色付きでリアルタイム表示されます:緑=正常、黄=注意、赤=危険。カードをタップするとメーカー基準値を確認できます。"),
        GuideStep("車両最適化(注目機能)",
            "ダッシュボードで«BUKA OPTIMIZER» → «MULAI PINDAI»をタップします。灰色の項目を順にスキャンし、メーカー基準と比較します。オレンジ/赤の項目は手順に従って整備し、«Sudah dikerjakan → Verifikasi»で緑になるまで確認します。"),
        GuideStep("診断結果と対処法を確認",
            "各項目をタップすると、考えられる原因と修理手順が表示されます。走行中にだけ出る症状は«Perekam Perjalanan»を使ってください(操作は同乗者が行います)。"),
        GuideStep("レポートを送信",
            "«KIRIM PDF KE WHATSAPP»または«Bagikan lainnya»をタップし、整備工場などへ送信します。"),
        GuideStep("修理後のサービス&整備",
            "«Servis & Perbaikan»カード:«Engine Learning (idle relearn)»はメーカー公式のアイドル学習を案内します。«Actuator Test (Uji Komponen)»はバッテリーとスターター、充電、スロットルセンサー、O2センサー、サーモスタットを点検します。«ECU Info & Reprogramming»はキャリブレーションIDを読み取り、ディーラーでの更新確認に使えます。"),
        GuideStep("コード消去(任意)",
            "故障を修理した後にのみ行ってください。エンジンを止めてイグニッションONのまま、«Clear Fault ECU (hapus kode terpandu)» → «1. CADANGKAN & CEK SYARAT» → «HAPUS KODE»の順に進みます。エンジンがかかっている間は消去を拒否します。"),
        GuideStep("ガイドと言語",
            "各メニューの上部バーにある«PANDUAN»ボタンで、そのメニューの手順を確認できます。言語(Indonesia、English、日本語)は«PENGATURAN»で変更できます。"),
        GuideStep("終了",
            "«DISCONNECT»をタップし、エンジンを止めてアダプターを抜きます。駐車中にアダプターを長時間差したままにするとバッテリーが上がる恐れがあります。"),
    )

    private val NOTES = mapOf(
        Lang.ID to listOf(
            "Jangan mengoperasikan HP sambil menyetir.",
            "Aplikasi hanya membaca data standar OBD dan tidak mengubah program maupun setelan ECU.",
            "Flash/reprogramming ECU dan actuator test langsung (Active Test) hanya dengan alat resmi pabrikan di bengkel.",
            "Mitsubishi lama (protokol MUT, ± 1995–2003) dan sebagian mobil JDM lama mungkin tidak dapat dibaca adaptor ELM327.",
        ),
        Lang.EN to listOf(
            "Never operate the phone while driving.",
            "The app only reads standard OBD data and never changes ECU programs or settings.",
            "ECU flashing/reprogramming and direct actuator tests (Active Test) require the manufacturer's official tools at a workshop.",
            "Older Mitsubishi (MUT protocol, approx. 1995–2003) and some older JDM cars may not be readable by ELM327 adapters.",
        ),
        Lang.JA to listOf(
            "運転中はスマホを操作しないでください。",
            "本アプリは標準OBDデータを読み取るだけで、ECUのプログラムや設定を変更しません。",
            "ECUの書き換え(リプログラミング)やアクティブテストは、整備工場でメーカー純正ツールを使って行ってください。",
            "古い三菱車(MUTプロトコル、1995〜2003年頃)や一部の古いJDM車はELM327で読み取れない場合があります。",
        ),
    )

    /** Langkah mentah (dengan penanda «Label»). */
    fun rawSteps(l: Lang): List<GuideStep> = when (l) {
        Lang.ID -> ID
        Lang.EN -> EN
        Lang.JA -> JA
    }

    fun steps(l: Lang = I18n.lang): List<GuideStep> = GuideText.render(rawSteps(l), l)

    /** Langkah Bahasa Indonesia (sudah dirender) — kompatibel dengan kode lama. */
    val steps: List<GuideStep> get() = steps(Lang.ID)

    fun notes(l: Lang = I18n.lang): List<String> = NOTES.getValue(l)

    val notes: List<String> get() = notes(I18n.lang)

    /** Semua label tombol/menu yang disebut panduan (harus ada di layar & di tabel terjemahan). */
    val referencedLabels: List<String>
        get() = Lang.entries.flatMap { l -> rawSteps(l).flatMap { GuideText.labels(it.title) + GuideText.labels(it.body) } }.distinct()
}
