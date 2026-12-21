# AutoScan ID — Scanner Mobil OBD2 (Toyota, Mitsubishi, Honda, dll.)

Package: `com.santech.autoscanid` · Target API 36 (Android 16) · minSdk 26 (Android 8.0)

Semua teks aplikasi berbahasa Indonesia. Catatan publikasi Play Store ada di `PLAYSTORE.md`,
teks toko di `fastlane/metadata/android/id/`, draf kebijakan privasi di `PRIVACY_POLICY.md`.

Aplikasi Android (Kotlin + Jetpack Compose) untuk mendiagnosa ECU mesin lewat adaptor
**ELM327** (Bluetooth atau Wi-Fi). Mendukung semua mobil yang mengikuti standar OBD2/EOBD,
dengan profil khusus untuk Toyota JDM dan Mitsubishi.

## Fitur

| Fitur | Keterangan |
|---|---|
| Dashboard | Tampilan awal: status koneksi, tombol **CONNECT / DISCONNECT**, data kendaraan, menu diagnosa. |
| ⚡ Optimalkan Kendaraan (AI Optimizer) | Fitur unggulan. Memindai 14 item (abu-abu → berwarna), membandingkan dengan spesifikasi pabrikan (Toyota 2AZ-FE/umum, Honda, Mitsubishi, umum) beserta sumbernya, analisa AI offline (korelasi data + Tes 2500 rpm), langkah optimasi per item, lalu verifikasi sampai hijau. Tidak mengubah setelan ECU. |
| Cara Pakai | Pop-up 13 langkah (tombol di Dashboard & bilah atas); tampil otomatis saat pertama dibuka. |
| Pairing Bluetooth | Cari adapter di sekitar dan pair langsung dari aplikasi (dialog PIN Android, umumnya 1234/0000). |
| Pilih kendaraan | Merk (Toyota, Mitsubishi, Honda, Daihatsu, Lexus, Suzuki, Nissan, Mazda, Hyundai, Kia, Wuling, lainnya), pasar (Standar / JDM), tipe, tahun. Tersimpan di HP. |
| Deteksi kendaraan | Membaca VIN dari ECU (Mode 09) → merk, pabrikan, negara, tahun model (perkiraan); standar OBD (PID 1C) dan nama ECU. Mobil JDM/lama umumnya tidak menyediakan VIN → isi manual. |
| Scan Lengkap + PDF | Membaca semua data, menyusun **laporan PDF** (status keseluruhan, data kendaraan, temuan, solusi perbaikan, freeze frame, readiness, data sensor) lalu **Kirim ke WhatsApp**. |
| Health Report | Status lampu Check Engine, kode tersimpan & pending, monitor readiness, tegangan aki. |
| Baca & Hapus Kode | Mode 03/07/0A; deskripsi Bahasa Indonesia; panduan perbaikan per kode. Hapus kode (Mode 04) hanya setelah konfirmasi dan **hanya bila mesin mati**. |
| Freeze Frame | Kondisi mesin saat kode pertama tercatat (Mode 02). |
| Analisa Cepat | Menilai suhu mesin, pengisian aki, fuel trim, idle, MAF. |
| Data Stream | Data live hanya untuk PID yang didukung ECU, dengan min/maks. |
| Perekam Perjalanan | Rekam data saat berkendara ke CSV + catat kondisi saat lampu Check Engine menyala. |
| Terminal (mode aman) | Perintah manual, tetap melewati pengaman. |

## Servis & Perbaikan (4 fitur bengkel — versi aman)

| Permintaan | Yang dibuat di aplikasi | Yang sengaja TIDAK dilakukan |
|---|---|---|
| **Clear Fault on ECU** | *Clear Fault ECU* terpandu: (1) cadangkan kode stored/pending/permanen + Freeze Frame + status MIL, bisa dibagikan; (2) cek syarat: mesin mati (RPM 0), komunikasi ECU, tegangan aki; (3) Mode 04 setelah konfirmasi; (4) baca ulang → kode terhapus? MIL mati? kode muncul lagi? monitor readiness yang direset. Tombol hapus nonaktif bila tidak ada kode & MIL mati (menghindari reset readiness tanpa manfaat). | Kode permanen (Mode 0A) memang tidak bisa dihapus alat scan — dijelaskan ke pengguna. |
| **Engine Learning** | Prosedur idle learning resmi per merk dengan pemantauan live & timer yang hanya berjalan saat syarat terpenuhi (RPM idle, suhu, kendaraan diam): **Toyota** (mesin panas, idle ≥ 3 menit – Tech Tip T-TT-0362-15), **Honda** (ECM/PCM Idle Learn: kunci ON 2 dtk, 3.000 rpm sampai kipas menyala/90 °C, idle 5 menit), **Mitsubishi** (≥ 80 °C, kunci OFF ≥ 10 dtk, idle 10 menit), umum. Diakhiri verifikasi idle vs spesifikasi Optimizer, kestabilan, dan fuel trim. | "Learning Value Reset" Techstream / "Reset ECM" HDS / inisialisasi MUT-III (perintah tulis) — disebutkan sebagai langkah bengkel resmi. |
| **Actuator Test** | *Uji Komponen pasif*: aki & starter (tegangan cranking ≥ 9,6 V), pengisian dengan beban, sweep sensor throttle/pedal (deteksi sinyal putus), respons sensor O2 (Toyota: ≥ 8 siklus/10 dtk di 2.500 rpm) atau sensor A/F, thermostat (Toyota 2AZ-FE buka 80–84 °C) + penghentian otomatis bila overheat. Pengguna menggerakkan komponen, aplikasi hanya membaca. | Active Test (ECU menyalakan injektor, pompa, kipas, VSV) — butuh layanan kontrol pabrikan (08 / 0x2F / 0x30 / 0x31), tetap diblokir SafetyGuard. |
| **Reprogramming** | *ECU Info & Reprogramming*: membaca VIN, nama ECU, **Calibration ID** (09 04) dan **CVN** (09 06) — keduanya layanan baca — lalu menampilkan jalur update resmi per merk dan teks untuk dikirim ke bengkel. | Flash ECU. Toyota memakai Techstream/J2534 + Calibration Update Wizard (ECU dilindungi security signature); Honda i-HDS/J2534 Rewrite dengan aki penuh — kegagalan dapat merusak ECU dan tidak ditanggung garansi. |

Diuji oleh `FourFeaturesTest` (16 tes): semua perintah yang terkirim selama keempat alur lolos
SafetyGuard dan tidak ada layanan kontrol/tulis/flash yang terkirim.

## Monitoring Real-Time (v1.2)

14 parameter sesuai daftar (SAE J1979 Mode 01, baca saja) + indikator tambahan bila ECU mendukung:

| No | Parameter | Sumber data | Acuan normal (mesin panas, idle, diam) |
|---|---|---|---|
| 1 | Engine RPM | PID 0C | Idle sesuai Specs (2AZ-FE 650–750 rpm; Honda 670–810; Mitsubishi 550–850) |
| 2 | Vehicle Speed | PID 0D | Info |
| 3 | Engine Coolant Temperature | PID 05 | 80–100 °C (Toyota/Honda Data List); > 105 °C = OVERHEAT; −40/140 °C = sensor putus/korslet |
| 4 | Intake Air Temperature | PID 0F | ≈ suhu udara luar (Toyota Data List) |
| 5 | Throttle Position | PID 11 | Idle ± 8–25 % (Honda DBW 4–20 %, Toyota TP 0,5–1,1 V) |
| 6 | Engine Load | PID 43 (absolute) | Info; tampil "tidak didukung" bila ECU tidak punya PID 43 |
| 7 | Calculated Engine Load | PID 04 | Toyota 10–30 %, Honda CLV 12–34 % |
| 8 | MAP | PID 0B | Toyota 20–48 kPa, Honda 20–34 kPa; mesin mati ≈ barometrik |
| 9 | MAF | PID 10 | 2AZ-FE 1–3 g/s; ≈ 0 saat mesin hidup = alarm |
| 10 | Fuel System Status | PID 03 | CLOSED LOOP saat panas (Toyota Data List) |
| 11 | STFT | PID 06 | −20…+20 % (closed loop) |
| 12 | LTFT | PID 07 | batas perhatian/standar per merk (Specs) |
| 13 | O2 Sensor Voltage | PID 14 (atau λ PID 34/24) | Naik-turun 0,1–0,9 V; Mitsubishi 0,6–1,0 V saat digas |
| 14 | Battery Voltage | PID 42 (atau ATRV) | Mesin hidup 13,2–14,8 V; mati ≥ 12,5 V |
| + | Torsi, level bensin, timing, suhu oli, MIL | PID 62/63, 2F, 0E, 5C, 01 | bila didukung |

Parameter cepat dibaca tiap siklus, parameter lambat tiap 5 siklus (tetap responsif di K-line).
Diuji di `I18nMonitorTest` dengan simulasi Harrier 2AZ-FE (idle panas normal, overheat, LTFT +25 %, alternator lemah, mobil sensor A/F).

## Bahasa (v1.2)

Pemilih bahasa muncul saat aplikasi pertama dibuka; bisa diganti di **Pengaturan** (ikon ⚙ di Dashboard).
Mekanisme `i18n/`: teks Indonesia di kode menjadi kunci (`tr("...")`, `trf("... %s", x)`, `Msg(...)`),
terjemahan Inggris & Jepang ada di `i18n/Translations.kt`. Unit test memastikan setiap teks UI
punya terjemahan dan format `%s` sama di tiga bahasa. Penjelasan diagnosa detail (arti DTC, panduan
perbaikan, saran AI, hasil uji, PDF) masih Bahasa Indonesia — tinggal menambah entri di tabel.

Setiap menu punya **panduan langkah** (`guide/MenuGuides.kt`, 3 bahasa): strip biru di atas layar,
terbuka otomatis saat menu pertama kali dibuka, dan tombol **PANDUAN** di bilah atas.

## Keamanan (tidak merusak sistem mobil)

Semua perintah ke adapter melewati satu pintu: `ElmClient.send()` → `SafetyGuard`.
Hanya yang ada di daftar-izin yang bisa terkirim:

- **Perintah AT** yang mengatur adapter (protokol, header, baud, timeout). Perintah yang
  bisa membuat adapter mengirim data bebas ke mobil (mis. `ATWM`, `ATPP`, `ATBRD`) diblokir.
- **Layanan baca standar SAE J1979**: 01 (data live), 02 (freeze frame), 03 (kode), 05, 06,
  07 (pending), 09 (VIN/info), 0A (permanen).
- **Layanan 04 (hapus kode)**: hanya dengan izin eksplisit dari tombol Hapus Kode setelah
  konfirmasi, dan ditolak bila RPM > 0. Layanan ini tidak mengubah program/setelan ECU,
  tetapi mereset kode, freeze frame, dan monitor readiness.
- **Diblokir total**: layanan 08 (kontrol komponen) dan semua layanan pabrikan ≥ 0x10
  (sesi diagnosa, reset ECU, security access, tulis data, kontrol aktuator, rutin,
  download/upload program).

Pengaman ini diuji unit (`MultiBrandSafetyTest`): perintah terblokir terbukti tidak pernah
sampai ke "mobil" simulasi, dan scan lengkap hanya mengirim layanan baca.

## Kompatibilitas per merk

| Merk / jenis | Catatan |
|---|---|
| Mobil resmi Indonesia (Toyota, Mitsubishi, Honda, Daihatsu, Suzuki, Wuling, Hyundai, dll.) | Profil OBD2 standar otomatis. |
| Toyota/Lexus/Daihatsu JDM | Profil K-line 9600 baud ke ECU 0x13 dicoba lebih dulu (mis. Harrier/Nadia). |
| Honda | 2008 ke atas umumnya CAN standar. Honda JDM lama bisa memakai protokol khusus yang tidak didukung ELM327. |
| Mitsubishi | Modern: OBD2 standar. Protokol MUT lama (± 1995–2003, 15625 baud) **tidak didukung chip ELM327**. |
| Kode P1xxx | Arti berbeda tiap merk; deskripsi khusus hanya ditampilkan untuk merk yang sesuai. |

Cakupan: ECU mesin/powertrain lewat OBD. ABS, airbag, bodi, dan customize (mis. Power
Back Door) memakai protokol pabrikan dan tidak dibaca/diubah.

## Cara build (Android Studio)

1. Instal Android Studio versi terbaru (mendukung AGP 8.11 / API 36) → `File > Open` → folder `AutoScanID`.
2. Tunggu Gradle sync (butuh internet). Terima tawaran upgrade Android Gradle Plugin bila muncul.
3. Run ▶ ke HP (USB debugging) atau `Build > Build APK(s)`.
4. Unit test: `./gradlew test` (parser, DTC, VIN, pengaman, simulasi ECU Toyota JDM & Honda CAN, laporan PDF).

## Cara pakai

1. Colok ELM327 ke soket OBD 16-pin, kunci kontak ON.
2. Dashboard → pilih **merk, pasar, tipe, tahun**.
3. **Pilih / Pair** adaptor (Bluetooth) atau isi IP (Wi-Fi) → **CONNECT**.
4. Menu **Scan Lengkap & Laporan PDF** → **MULAI SCAN LENGKAP** → **KIRIM PDF KE WHATSAPP**.
5. Selesai → **DISCONNECT**, matikan mesin, cabut adaptor.

Langkah lengkap ada di pop-up **Cara Pakai** (`guide/UsageGuide.kt`).

## Struktur kode

```
app/src/main/java/com/santech/autoscanid/
  safety/     SafetyGuard (daftar-izin perintah)
  transport/  BluetoothTransport, BluetoothPairing, WifiTransport
  elm/        ElmClient (satu-satunya jalur kirim), Profiles (per merk & pasar)
  obd/        ObdParser, Pids, Dtc, ObdService, FreezeFrame, QuickCheck, RepairGuide,
              TripLog, VehicleInfoParser
  vehicle/    Make, Market, VehicleSelection, VinDecoder
  report/     FullScanner, ScanReport(Builder), PdfReportRenderer, SimplePdf, ReportText
  guide/      UsageGuide (isi pop-up Cara Pakai)
  optimize/   Specs (spesifikasi pabrikan + sumber), Optimizer (evaluasi item), AiAdvisor (AI offline),
              OptimizeSession (pindai → analisa → optimasi → verifikasi)
  learning/   Learning (prosedur idle learning Toyota/Honda/Mitsubishi/umum + sesi pemantauan)
  component/  ComponentTests (uji komponen pasif pengganti Actuator Test)
  obd/        … + ClearFault (Clear Fault terpandu), EcuIdentity (Calibration ID/CVN)
  i18n/       I18n (Lang, tr/trf), Msg, Translations (ID → EN/JA)
  monitor/    Monitoring (MonId, MonitorRules dengan acuan pabrikan, MonitorEngine)
  guide/      UsageGuide + MenuGuides (3 bahasa)
  ui/         ScannerViewModel, Screens + ServiceScreens + MonitorScreens (Compose), Prefs, ShareUtil, Theme
app/src/test/ unit test + simulasi ECU
```

## Batasan jujur

- Kode UI Android belum pernah di-compile di lingkungan pembuat; logika inti (pengaman,
  parser, VIN, laporan, PDF) sudah teruji. Bila ada error build kecil di Android Studio,
  perbaiki sesuai pesan error atau kirim ke pengembang.
- Profil Toyota JDM berasal dari string komunitas dan perlu dicoba di mobil.
- Tahun dari VIN adalah perkiraan; cocokkan dengan STNK/BPKB.
- Panduan perbaikan adalah arahan umum; konfirmasi dengan pengecekan mekanik.

## Spesifikasi pabrikan yang dipakai Optimizer

| Acuan | Idle | Fuel trim | Pengisian | Sumber |
|---|---|---|---|---|
| Toyota 2AZ-FE (Harrier/RAV4/Camry/Alphard 2.4) | 650–750 rpm; beban 10–30 %; MAF 1–3 g/s; timing BTDC 0–14° | ±20 % (Short, Long, total) | 13,2–14,8 V | Toyota Repair Manual 2AZ-FE – SFI Data List; Charging System |
| Toyota umum | 580–800 rpm | ±20 % (perhatian > 15 %) | 13,2–14,8 V | Gabungan Data List Toyota |
| Honda | 670–810 rpm (mis. 720±50, 760±50) | pedoman umum ±10/±20 % | 13,0–15,1 V | Honda Idle Speed Inspection; Service Bulletin Charging |
| Mitsubishi | 550–850 rpm (4B11 600–800, 4B12 550–750) | kriteria DTC ±12,5 % | 13,4–14,9 V | Mitsubishi Data List Reference; kriteria P0171/P0172 |
| Merk lain | 550–900 rpm | ±10/±20 % | 13,2–14,8 V | Pedoman umum (bukan pabrikan) |

Manual pabrikan menyebut nilai ini sebagai referensi — bukan satu-satunya dasar mengganti komponen.
