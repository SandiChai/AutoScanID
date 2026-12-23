package com.santech.autoscanid.guide

import com.santech.autoscanid.i18n.I18n
import com.santech.autoscanid.i18n.Lang

/**
 * Panduan langkah untuk setiap menu (tampil di strip "Panduan" di atas layar dan tombol PANDUAN).
 * Kunci = nama Screen. «Label» = nama tombol (kunci Indonesia) → diterjemahkan otomatis.
 */
object MenuGuides {

    private fun s(t: String, b: String) = GuideStep(t, b)

    private class G(val id: List<GuideStep>, val en: List<GuideStep>, val ja: List<GuideStep>)

    private val guides: Map<String, G> = mapOf(
        "REPORT" to G(
            listOf(
                s("Siapkan kendaraan", "Kunci kontak ON (atau mesin hidup untuk data sensor) dan status «Terhubung ke ECU»."),
                s("Mulai scan", "Tekan «MULAI SCAN LENGKAP». Tunggu 30–90 detik; jangan matikan kunci kontak."),
                s("Baca hasil", "Lihat STATUS keseluruhan, lalu ketuk setiap temuan untuk melihat penyebab dan solusi."),
                s("Kirim laporan", "Tekan «KIRIM PDF KE WHATSAPP», «Buka PDF», atau «Bagikan lainnya»."),
            ),
            listOf(
                s("Prepare the car", "Ignition ON (or engine running for sensor data) and status «Terhubung ke ECU»."),
                s("Start the scan", "Tap «MULAI SCAN LENGKAP». Wait 30–90 seconds; do not switch the ignition off."),
                s("Read the result", "Check the overall STATUS, then tap each finding to see causes and fixes."),
                s("Send the report", "Tap «KIRIM PDF KE WHATSAPP», «Buka PDF» or «Bagikan lainnya»."),
            ),
            listOf(
                s("車両の準備", "イグニッションON(センサーデータはエンジン始動)で、«Terhubung ke ECU»と表示されていること。"),
                s("スキャン開始", "«MULAI SCAN LENGKAP»をタップ。30〜90秒待ち、その間イグニッションを切らないでください。"),
                s("結果を確認", "総合ステータスを確認し、各項目をタップして原因と対処法を見ます。"),
                s("レポート送信", "«KIRIM PDF KE WHATSAPP»、«Buka PDF»、«Bagikan lainnya»から送信します。"),
            ),
        ),
        "HEALTH" to G(
            listOf(
                s("Pindai", "Menu ini otomatis memindai. Tekan «Pindai ulang» untuk membaca lagi."),
                s("Periksa tabel", "Merah = ada masalah (kode atau lampu Check Engine menyala). Monitor kesiapan \"Belum selesai\" normal setelah kode dihapus atau aki dilepas."),
                s("Lanjutkan", "Bila ada kode, buka «Baca / Hapus Kode Kerusakan» untuk panduan perbaikan. Tekan «Bagikan teks» untuk mengirim hasil."),
            ),
            listOf(
                s("Scan", "This menu scans automatically. Tap «Pindai ulang» to read again."),
                s("Check the table", "Red = problem (codes or Check Engine light on). Readiness monitors \"not complete\" are normal after codes were cleared or the battery was disconnected."),
                s("Next", "If there are codes, open «Baca / Hapus Kode Kerusakan» for repair guides. Tap «Bagikan teks» to send the result."),
            ),
            listOf(
                s("スキャン", "このメニューは自動でスキャンします。再読み込みは«Pindai ulang»。"),
                s("表を確認", "赤=異常(故障コードやチェックランプ点灯)。コード消去やバッテリー脱着後はレディネスモニターが「未完了」でも正常です。"),
                s("次へ", "コードがあれば«Baca / Hapus Kode Kerusakan»で修理ガイドを確認。«Bagikan teks»で結果を送信できます。"),
            ),
        ),
        "DTC" to G(
            listOf(
                s("Baca kode", "Kunci kontak ON. Tekan «Baca kode». Kode tersimpan menyalakan lampu Check Engine; kode pending = gangguan yang baru terdeteksi."),
                s("Pelajari panduan", "Ketuk «▼ Lihat panduan perbaikan» pada setiap kode untuk penyebab dan hal yang perlu dicek."),
                s("Perbaiki dulu", "Perbaiki penyebabnya sebelum menghapus kode. Kode akan muncul lagi bila kerusakan masih ada."),
                s("Hapus kode", "Matikan mesin (kunci tetap ON), tekan «Hapus kode» lalu konfirmasi. Untuk versi terpandu dengan cadangan gunakan «Clear Fault ECU (hapus kode terpandu)»."),
            ),
            listOf(
                s("Read codes", "Ignition ON. Tap «Baca kode». Stored codes turn the Check Engine light on; pending codes are newly detected faults."),
                s("Study the guide", "Tap «▼ Lihat panduan perbaikan» on each code for causes and checks."),
                s("Repair first", "Fix the cause before clearing. The code returns if the fault is still present."),
                s("Clear codes", "Engine off (ignition ON), tap «Hapus kode» and confirm. For a guided version with backup use «Clear Fault ECU (hapus kode terpandu)»."),
            ),
            listOf(
                s("コード読み取り", "イグニッションON。«Baca kode»をタップ。確定コードはチェックランプを点灯させ、ペンディングコードは検出されたばかりの異常です。"),
                s("ガイドを確認", "各コードの«▼ Lihat panduan perbaikan»をタップすると原因と点検項目が表示されます。"),
                s("先に修理", "コードを消す前に原因を修理してください。故障が残っていればコードは再表示されます。"),
                s("コード消去", "エンジン停止(イグニッションON)で«Hapus kode»をタップして確認。バックアップ付きの手順は«Clear Fault ECU (hapus kode terpandu)»を使います。"),
            ),
        ),
        "FREEZE" to G(
            listOf(
                s("Baca Freeze Frame", "Kunci kontak ON. Data dibaca otomatis; tekan «Baca ulang» bila perlu."),
                s("Pahami kondisinya", "Lihat kecepatan, RPM, beban, suhu, dan fuel trim saat kode pertama tercatat untuk tahu kapan masalah terjadi."),
                s("Gunakan untuk uji jalan", "Ulangi kondisi yang sama saat uji jalan setelah perbaikan untuk memastikan masalah hilang."),
            ),
            listOf(
                s("Read Freeze Frame", "Ignition ON. Data is read automatically; tap «Baca ulang» if needed."),
                s("Understand the conditions", "Check speed, RPM, load, temperature and fuel trim at the moment the code was stored to know when the problem happens."),
                s("Use it for road tests", "Repeat the same conditions on a test drive after repair to confirm the fault is gone."),
            ),
            listOf(
                s("フリーズフレームを読む", "イグニッションON。自動で読み取ります。必要なら«Baca ulang»。"),
                s("発生条件を把握", "コード記録時の車速、回転数、負荷、温度、燃料補正を見て、いつ不具合が起きたかを確認します。"),
                s("試運転に活用", "修理後、同じ条件で試運転して不具合が解消したか確認します。"),
            ),
        ),
        "CHECK" to G(
            listOf(
                s("Panaskan mesin", "Hidupkan mesin sampai suhu ≥ 80 °C, idle, AC dan lampu mati."),
                s("Analisa", "Hasil muncul otomatis. Tekan «Analisa ulang» untuk membaca lagi."),
                s("Tindak lanjut", "Item PERHATIAN/MASALAH: lihat penjelasannya, lalu periksa detail di «Optimalkan Kendaraan» atau «Monitoring Real-Time»."),
            ),
            listOf(
                s("Warm up", "Run the engine until ≥ 80 °C, idling, A/C and lights off."),
                s("Analyse", "Results appear automatically. Tap «Analisa ulang» to read again."),
                s("Follow up", "For CAUTION/PROBLEM items read the explanation, then check details in «Optimalkan Kendaraan» or «Monitoring Real-Time»."),
            ),
            listOf(
                s("暖機", "水温80 °C以上まで暖機し、アイドリング、エアコンとライトはOFF。"),
                s("分析", "結果は自動で表示されます。«Analisa ulang»で再読み込み。"),
                s("対処", "注意/異常の項目は説明を読み、«Optimalkan Kendaraan»や«Monitoring Real-Time»で詳しく確認します。"),
            ),
        ),
        "LIVE" to G(
            listOf(
                s("Mulai", "Data Stream berjalan otomatis. Tekan «BERHENTI» / «MULAI» untuk jeda."),
                s("Amati min/maks", "Kolom Min / Maks membantu menangkap nilai yang melonjak. Tekan «Atur ulang min/maks» sebelum pengujian baru."),
                s("Tampilan bernilai standar", "Untuk tampilan dengan warna normal/bahaya dan nilai standar pabrikan, gunakan «Monitoring Real-Time»."),
            ),
            listOf(
                s("Start", "Data Stream runs automatically. Tap «BERHENTI» / «MULAI» to pause."),
                s("Watch min/max", "The Min / Max column catches spikes. Tap «Atur ulang min/maks» before a new test."),
                s("Standard values", "For a colour-coded view with manufacturer normal values, use «Monitoring Real-Time»."),
            ),
            listOf(
                s("開始", "データストリームは自動で開始します。一時停止は«BERHENTI» / «MULAI»。"),
                s("最小/最大を確認", "最小/最大の列で瞬間的な変化を捉えます。新しいテストの前に«Atur ulang min/maks»。"),
                s("基準値付き表示", "色分けとメーカー基準値付きで見るには«Monitoring Real-Time»を使います。"),
            ),
        ),
        "MONITOR" to G(
            listOf(
                s("Hidupkan mesin", "Mesin hidup, status «Terhubung ke ECU». Nilai standar idle berlaku saat mesin panas (≥ 75 °C), kendaraan diam, AC mati."),
                s("Mulai monitoring", "Tekan «MULAI MONITORING». Parameter cepat (RPM, kecepatan, throttle, beban, MAF, O2) diperbarui tiap siklus; suhu, aki, dan status bahan bakar lebih jarang."),
                s("Baca warnanya", "Hijau = normal, kuning = perlu perhatian, merah = bahaya (muncul juga di banner atas), abu-abu = info/tidak didukung ECU."),
                s("Lihat detail", "Ketuk kartu untuk fungsi parameter, nilai standar untuk mobil Anda, dan sumbernya. «Reset min/maks» untuk mengulang pencatatan."),
                s("Saat berkendara", "HP dioperasikan penumpang. Untuk merekam ke file gunakan «Perekam Perjalanan»."),
            ),
            listOf(
                s("Start the engine", "Engine running, status «Terhubung ke ECU». Idle standards apply when warm (≥ 75 °C), car stopped, A/C off."),
                s("Start monitoring", "Tap «MULAI MONITORING». Fast parameters (RPM, speed, throttle, load, MAF, O2) update every cycle; temperatures, battery and fuel status less often."),
                s("Read the colours", "Green = normal, yellow = caution, red = danger (also shown in the top banner), grey = info / not supported by the ECU."),
                s("See details", "Tap a card for the parameter's function, the normal value for your car and its source. «Reset min/maks» restarts recording."),
                s("While driving", "A passenger operates the phone. To record to a file use «Perekam Perjalanan»."),
            ),
            listOf(
                s("エンジン始動", "エンジンをかけ、«Terhubung ke ECU»と表示されていること。アイドル基準値は暖機後(75 °C以上)、停車、エアコンOFFで適用されます。"),
                s("モニタリング開始", "«MULAI MONITORING»をタップ。回転数、車速、スロットル、負荷、MAF、O2は毎サイクル、温度・バッテリー・燃料系ステータスは低頻度で更新します。"),
                s("色の見方", "緑=正常、黄=注意、赤=危険(上部バナーにも表示)、灰色=情報/ECU非対応。"),
                s("詳細を見る", "カードをタップすると機能、お使いの車の基準値、出典が表示されます。«Reset min/maks»で記録をリセット。"),
                s("走行中", "スマホは同乗者が操作してください。ファイルに記録するには«Perekam Perjalanan»を使います。"),
            ),
        ),
        "TRIP" to G(
            listOf(
                s("Siapkan", "Mesin hidup, HP dipegang penumpang (bukan pengemudi)."),
                s("Rekam", "Tekan «MULAI REKAM», lalu kendarai seperti biasa sampai gejala muncul (mis. Check Engine menyala di atas 50 km/jam)."),
                s("Lihat kejadian", "Daftar Kejadian mencatat kapan lampu menyala dan kondisi saat itu (kecepatan/RPM/beban)."),
                s("Simpan", "Tekan «HENTIKAN REKAM», lalu «Bagikan CSV» untuk dikirim ke bengkel."),
            ),
            listOf(
                s("Prepare", "Engine running, phone held by a passenger (not the driver)."),
                s("Record", "Tap «MULAI REKAM» and drive normally until the symptom appears (e.g. Check Engine above 50 km/h)."),
                s("Check events", "The event list records when the light came on and the conditions at that moment (speed/RPM/load)."),
                s("Save", "Tap «HENTIKAN REKAM», then «Bagikan CSV» to send it to a workshop."),
            ),
            listOf(
                s("準備", "エンジン始動、スマホは同乗者が持ちます(運転者は操作しない)。"),
                s("記録", "«MULAI REKAM»をタップし、症状が出るまで普段通り走行します(例:時速50 km以上でチェックランプ点灯)。"),
                s("イベント確認", "イベント一覧に、ランプ点灯の時刻とその時の状態(車速/回転数/負荷)が記録されます。"),
                s("保存", "«HENTIKAN REKAM»をタップし、«Bagikan CSV»で整備工場へ送ります。"),
            ),
        ),
        "TERMINAL" to G(
            listOf(
                s("Untuk pengguna lanjut", "Ketik perintah AT atau OBD baca (mis. 0105 = suhu coolant), lalu «Kirim»."),
                s("Mode aman", "Perintah yang bisa menulis/mengubah ECU otomatis diblokir dan ditandai DIBLOKIR."),
            ),
            listOf(
                s("For advanced users", "Type an AT command or OBD read request (e.g. 0105 = coolant temperature), then «Kirim»."),
                s("Safe mode", "Commands that could write to or change the ECU are blocked automatically and marked DIBLOKIR."),
            ),
            listOf(
                s("上級者向け", "ATコマンドまたはOBD読み取り要求(例:0105=水温)を入力し、«Kirim»。"),
                s("セーフモード", "ECUへの書き込みや変更ができるコマンドは自動でブロックされ、DIBLOKIRと表示されます。"),
            ),
        ),
        "OPTIMIZE" to G(
            listOf(
                s("Panaskan mesin", "Mesin hidup dan panas (≥ 80 °C), idle, AC mati, kendaraan diam."),
                s("Pindai", "Tekan «MULAI PINDAI». Item abu-abu dipindai satu per satu dan dibandingkan dengan standar pabrikan."),
                s("Analisa AI", "Baca skor dan Analisa AI. Bila diminta, jalankan «Tes 2500 rpm (bantu AI)»."),
                s("Optimasi", "Ketuk item oranye/merah, kerjakan langkah optimasi, lalu tekan «Sudah dikerjakan → Verifikasi»."),
                s("Verifikasi", "Tekan «VERIFIKASI SEMUA» sampai semua item hijau. «Bagikan hasil» untuk mengirim ringkasan."),
            ),
            listOf(
                s("Warm up", "Engine running and warm (≥ 80 °C), idling, A/C off, car stopped."),
                s("Scan", "Tap «MULAI PINDAI». Grey items are scanned one by one and compared with manufacturer standards."),
                s("AI analysis", "Read the score and AI analysis. If asked, run «Tes 2500 rpm (bantu AI)»."),
                s("Optimize", "Tap orange/red items, do the steps, then tap «Sudah dikerjakan → Verifikasi»."),
                s("Verify", "Tap «VERIFIKASI SEMUA» until every item is green. «Bagikan hasil» sends a summary."),
            ),
            listOf(
                s("暖機", "エンジン始動・暖機済み(80 °C以上)、アイドリング、エアコンOFF、停車。"),
                s("スキャン", "«MULAI PINDAI»をタップ。灰色の項目を順にスキャンし、メーカー基準と比較します。"),
                s("AI分析", "スコアとAI分析を確認。求められたら«Tes 2500 rpm (bantu AI)»を実行します。"),
                s("最適化", "オレンジ/赤の項目をタップして手順を実施し、«Sudah dikerjakan → Verifikasi»をタップ。"),
                s("検証", "すべて緑になるまで«VERIFIKASI SEMUA»。«Bagikan hasil»で結果を送信。"),
            ),
        ),
        "LEARN" to G(
            listOf(
                s("Kapan dipakai", "Setelah throttle body dibersihkan, aki dilepas, atau ECU di-reset — saat idle tidak stabil."),
                s("Ikuti langkah", "Kerjakan setiap langkah sesuai merk mobil. Langkah konfirmasi: tekan «SUDAH, LANJUT». Langkah berwaktu: tekan «MULAI»."),
                s("Jaga syarat", "Timer hanya berjalan bila syarat terpenuhi (mesin idle, suhu cukup, kendaraan diam). Jangan injak pedal gas."),
                s("Cek hasil", "Di akhir, aplikasi mengukur idle. Bila belum normal, periksa kebocoran udara/throttle body lalu «ULANGI PROSEDUR»."),
            ),
            listOf(
                s("When to use", "After cleaning the throttle body, disconnecting the battery or resetting the ECU — when idle is unstable."),
                s("Follow the steps", "Do each step for your car's make. Confirmation steps: tap «SUDAH, LANJUT». Timed steps: tap «MULAI»."),
                s("Keep conditions", "The timer only runs while conditions are met (idling, warm enough, car stopped). Do not press the accelerator."),
                s("Check the result", "At the end the app measures idle. If not normal, check for air leaks/throttle body, then «ULANGI PROSEDUR»."),
            ),
            listOf(
                s("使う場面", "スロットルボディ清掃、バッテリー脱着、ECUリセットの後など、アイドルが不安定なとき。"),
                s("手順に従う", "メーカーごとの手順を順に実施。確認ステップは«SUDAH, LANJUT»、時間計測ステップは«MULAI»。"),
                s("条件を保つ", "条件(アイドリング、十分な水温、停車)を満たす間だけタイマーが進みます。アクセルは踏まないでください。"),
                s("結果確認", "最後にアイドル回転を測定します。正常でなければ吸気漏れ/スロットルボディを点検し«ULANGI PROSEDUR»。"),
            ),
        ),
        "COMPONENT" to G(
            listOf(
                s("Pilih uji", "Baca syarat setiap uji (mesin mati/hidup/panas). Tekan «MULAI UJI»."),
                s("Ikuti instruksi", "Setiap fase menampilkan instruksi (mis. starter mesin, nyalakan lampu, injak pedal). Tekan «MULAI» saat siap."),
                s("Baca hasil", "NORMAL / PERLU PERHATIAN / BERMASALAH beserta nilai terukur dan saran perbaikan."),
                s("Keamanan", "Aplikasi hanya membaca sensor; uji berhenti otomatis bila kondisi tidak aman (mis. overheat). Tekan «HENTIKAN» kapan saja."),
            ),
            listOf(
                s("Choose a test", "Read each test's conditions (engine off/running/warm). Tap «MULAI UJI»."),
                s("Follow the instructions", "Each phase shows an instruction (e.g. crank the engine, turn on lights, press the pedal). Tap «MULAI» when ready."),
                s("Read the result", "NORMAL / CAUTION / PROBLEM with measured values and repair advice."),
                s("Safety", "The app only reads sensors; the test stops automatically if conditions become unsafe (e.g. overheating). Tap «HENTIKAN» at any time."),
            ),
            listOf(
                s("テストを選ぶ", "各テストの条件(エンジン停止/始動/暖機)を確認し«MULAI UJI»。"),
                s("指示に従う", "各段階で指示が表示されます(例:クランキング、ライト点灯、ペダル操作)。準備ができたら«MULAI»。"),
                s("結果を見る", "正常/要注意/異常と、測定値・修理アドバイスが表示されます。"),
                s("安全", "アプリはセンサーを読むだけです。オーバーヒートなど危険な状態では自動停止します。いつでも«HENTIKAN»で中止できます。"),
            ),
        ),
        "ECU_INFO" to G(
            listOf(
                s("Baca data", "Kunci kontak ON, tekan «BACA DATA ECU». VIN, nama ECU, Calibration ID, dan CVN dibaca (jika disediakan ECU)."),
                s("Kirim ke bengkel", "Tekan «KIRIM KE BENGKEL» agar bengkel resmi mengecek apakah ada update software ECU."),
                s("Reprogramming", "Update/flash ECU dilakukan di bengkel resmi dengan alat pabrikan dan catu daya stabil. Aplikasi ini tidak mem-flash ECU."),
            ),
            listOf(
                s("Read data", "Ignition ON, tap «BACA DATA ECU». VIN, ECU name, Calibration ID and CVN are read (if the ECU provides them)."),
                s("Send to the dealer", "Tap «KIRIM KE BENGKEL» so an authorised workshop can check for ECU software updates."),
                s("Reprogramming", "ECU updates/flashing are done at an authorised workshop with the manufacturer's tools and a stable power supply. This app never flashes the ECU."),
            ),
            listOf(
                s("データ読み取り", "イグニッションONで«BACA DATA ECU»。VIN、ECU名、キャリブレーションID、CVNを読み取ります(ECUが対応している場合)。"),
                s("ディーラーへ送信", "«KIRIM KE BENGKEL»でディーラーにECUソフト更新の有無を確認してもらえます。"),
                s("リプログラミング", "ECUの更新・書き換えは、ディーラーでメーカー純正ツールと安定した電源を使って行います。本アプリはECUを書き換えません。"),
            ),
        ),
        "CLEAR_FAULT" to G(
            listOf(
                s("Perbaiki dulu", "Hapus kode hanya setelah penyebabnya diperbaiki."),
                s("Cadangkan & cek", "Mesin mati, kunci kontak ON. Tekan «1. CADANGKAN & CEK SYARAT»; simpan cadangan dengan «SIMPAN / BAGIKAN CADANGAN»."),
                s("Hapus", "Bila semua syarat ✓, tekan «HAPUS KODE» lalu konfirmasi. Bila ada ✗, perbaiki lalu «CEK ULANG»."),
                s("Verifikasi", "Aplikasi membaca ulang kode. Bila kode muncul lagi, kerusakan masih aktif. Monitor kesiapan perlu beberapa kali berkendara untuk siap lagi."),
            ),
            listOf(
                s("Repair first", "Clear codes only after the cause has been repaired."),
                s("Back up & check", "Engine off, ignition ON. Tap «1. CADANGKAN & CEK SYARAT»; save the backup with «SIMPAN / BAGIKAN CADANGAN»."),
                s("Clear", "When every condition shows ✓, tap «HAPUS KODE» and confirm. If one shows ✗, fix it, then «CEK ULANG»."),
                s("Verify", "The app reads the codes again. If a code returns, the fault is still active. Readiness monitors need a few drives to become ready again."),
            ),
            listOf(
                s("先に修理", "原因を修理してからコードを消去してください。"),
                s("バックアップと確認", "エンジン停止、イグニッションON。«1. CADANGKAN & CEK SYARAT»をタップし、«SIMPAN / BAGIKAN CADANGAN»でバックアップを保存します。"),
                s("消去", "すべての条件が✓なら«HAPUS KODE»をタップして確認。✗がある場合は対処して«CEK ULANG»。"),
                s("検証", "アプリがコードを再読み込みします。再表示されたら故障は継続中です。レディネスモニターは数回の走行で再び完了します。"),
            ),
        ),
        "NO_SCAN" to G(
            listOf(
                s("Tanpa koneksi ECU", "Menu ini bisa dipakai walaupun adaptor tidak bisa terhubung ke ECU."),
                s("Kamus kode", "Ketik kode P (mis. P0171) dari alat scan lain atau bengkel untuk melihat arti dan panduan perbaikan."),
                s("Kode kedip Toyota", "Ikuti langkah jumper pin 13 (TC) – pin 4 (CG) dengan hati-hati, hitung kedipan lampu Check Engine, lalu ketik kodenya (mis. 25)."),
            ),
            listOf(
                s("No ECU connection needed", "This menu works even when the adapter cannot connect to the ECU."),
                s("Code dictionary", "Type a P-code (e.g. P0171) from another scan tool or a workshop to see its meaning and repair guide."),
                s("Toyota blink codes", "Carefully follow the pin 13 (TC) – pin 4 (CG) jumper steps, count the Check Engine light blinks, then type the code (e.g. 25)."),
            ),
            listOf(
                s("ECU接続不要", "アダプターがECUに接続できなくても、このメニューは使えます。"),
                s("コード辞典", "他のスキャンツールや整備工場から得たPコード(例:P0171)を入力すると、意味と修理ガイドが表示されます。"),
                s("トヨタの点滅コード", "13番ピン(TC)–4番ピン(CG)のジャンパー手順に注意して従い、チェックエンジン警告灯の点滅を数え、コード(例:25)を入力します。"),
            ),
        ),
        "SETTINGS" to G(
            listOf(
                s("Pilih bahasa", "Pilih Bahasa Indonesia, English, atau 日本語. Tampilan langsung berganti."),
                s("Panduan otomatis", "Aktifkan «Tampilkan panduan langkah otomatis» agar panduan terbuka saat pertama kali membuka setiap menu. «Tampilkan lagi semua panduan» untuk mengulang."),
            ),
            listOf(
                s("Choose a language", "Select Bahasa Indonesia, English or 日本語. The display changes immediately."),
                s("Automatic guides", "Enable «Tampilkan panduan langkah otomatis» so each menu's guide opens the first time you visit it. «Tampilkan lagi semua panduan» shows them again."),
            ),
            listOf(
                s("言語を選ぶ", "Bahasa Indonesia、English、日本語から選択します。表示はすぐに切り替わります。"),
                s("ガイドの自動表示", "«Tampilkan panduan langkah otomatis»をオンにすると、各メニューを初めて開いたときにガイドが開きます。«Tampilkan lagi semua panduan»で再表示します。"),
            ),
        ),
    )

    val screens: Set<String> get() = guides.keys

    fun rawSteps(screen: String, l: Lang): List<GuideStep> = guides[screen]?.let {
        when (l) { Lang.ID -> it.id; Lang.EN -> it.en; Lang.JA -> it.ja }
    } ?: emptyList()

    fun steps(screen: String, l: Lang = I18n.lang): List<GuideStep> =
        if (screen == "HOME") UsageGuide.steps(l) else GuideText.render(rawSteps(screen, l), l)

    val referencedLabels: List<String>
        get() = guides.keys.flatMap { k -> Lang.entries.flatMap { l -> rawSteps(k, l).flatMap { GuideText.labels(it.title) + GuideText.labels(it.body) } } }.distinct()
}
