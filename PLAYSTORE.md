# Catatan Publikasi Google Play — AutoScan ID

## Identitas
- Nama aplikasi (di HP): **AutoScan ID**
- Package name: **com.santech.autoscanid** (tidak bisa diubah setelah dipublikasikan)
- Target API: **36 (Android 16)** — wajib untuk aplikasi baru sejak 31 Agustus 2026.

## Teks toko (folder `fastlane/metadata/android/id/`)
| Kolom | Isi | Panjang / batas |
|---|---|---|
| Judul | AutoScan ID – Scan Mobil OBD2 | 29 / 30 |
| Deskripsi singkat | Scan, diagnosa, dan pantau kondisi kendaraan Anda dengan mudah menggunakan OBD2. | 80 / 80 |
| Deskripsi lengkap | `full_description.txt` | ± 2.000 / 4.000 |

Judul yang diminta, "AutoScan ID – Scanner Mobil OBD2", panjangnya 32 karakter dan melebihi
batas 30 karakter Play Store. Alternatif yang muat:
- AutoScan ID – Scan Mobil OBD2 (29) ← dipakai
- AutoScan ID – Scanner OBD2 (26)
- AutoScan ID: Scanner OBD2 (25)

## Keamanan Data (formulir Data safety) — sesuai kode saat ini
- Aplikasi **tidak mengumpulkan** dan **tidak membagikan** data pengguna ke server mana pun.
- Data diagnosa (laporan PDF, CSV) disimpan di penyimpanan internal aplikasi dan hanya dikirim
  bila pengguna sendiri menekan tombol Bagikan/WhatsApp.
- Izin yang dipakai:
  - `BLUETOOTH_CONNECT`, `BLUETOOTH_SCAN` (neverForLocation): menyambung/mencari adaptor ELM327.
  - `ACCESS_FINE_LOCATION` (hanya Android 11 ke bawah): syarat sistem untuk mencari perangkat
    Bluetooth; aplikasi tidak membaca lokasi.
  - `INTERNET`, `ACCESS_NETWORK_STATE`: koneksi TCP ke adaptor Wi-Fi di jaringan lokal (192.168.x.x).
- Karena meminta izin lokasi (Android ≤ 11), siapkan **Kebijakan Privasi** (draf: `PRIVACY_POLICY.md`)
  di URL publik dan cantumkan di Play Console.

## Sebelum unggah
1. Buat keystore unggahan (Android Studio → Build → Generate Signed App Bundle).
2. Unggah file **.aab** (bukan APK) ke Play Console.
3. Siapkan ikon 512×512, feature graphic 1024×500, dan minimal 2 tangkapan layar ponsel.
4. Uji di HP Android 12+ dan Android 8–11 (izin Bluetooth berbeda).
