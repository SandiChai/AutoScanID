package com.santech.autoscanid.obd

import com.santech.autoscanid.vehicle.Make

/**
 * Panduan perbaikan ringkas per kode: kemungkinan penyebab (urut dari yang
 * paling sering/murah) dan langkah cek yang bisa dilakukan, termasuk data
 * live yang perlu dilihat di aplikasi ini. Panduan umum, bukan pengganti
 * manual servis Toyota.
 */
data class Guide(
    val title: String,
    val causes: List<String>,
    val checks: List<String>,
    val urgency: String,
)

object RepairGuide {

    /** Panduan untuk kode; kode khusus Toyota (P1xxx) hanya bila merk grup Toyota. */
    fun forCode(code: String, make: Make = Make.OTHER): Guide? {
        if (code in TOYOTA_ONLY && !make.toyotaGroup) return null
        GUIDES[code]?.let { return it }
        // Rentang kode
        return when {
            code in setOf("P0300", "P0301", "P0302", "P0303", "P0304") -> MISFIRE
            code.startsWith("P035") -> COIL
            code in setOf("P0136", "P0137", "P0138", "P0139", "P0141", "P0037", "P0038") -> REAR_O2
            code in setOf("P0130", "P0131", "P0132", "P0133", "P0134", "P0135", "P0031", "P0032",
                "P1135", "P2195", "P2196", "P2238", "P2239") -> AF_SENSOR
            code in setOf("P0010", "P0011", "P0012", "P0016", "P1346", "P1349") -> VVT
            code in setOf("P0750", "P0755", "P0760", "P0765", "P0770") -> SHIFT_SOLENOID
            code in setOf("P0440", "P0441", "P0442", "P0446", "P0455", "P0456") -> EVAP
            code in setOf("P0100", "P0101", "P0102", "P0103") -> MAF
            code in setOf("P0115", "P0116", "P0117", "P0118") -> ECT
            code in setOf("P0325", "P0327", "P0328") -> KNOCK
            code in setOf("P2102", "P2103", "P2111", "P2112", "P2118", "P2119", "P0505") -> THROTTLE
            code in setOf("P0120", "P0121", "P0122", "P0123", "P0220", "P0222", "P0223", "P2135", "P2138") -> TPS
            code in setOf("P0560", "P0562", "P0563") -> VOLTAGE
            else -> null
        }
    }

    private val TOYOTA_ONLY = setOf("P1135", "P1346", "P1349")

    private val MISFIRE = Guide(
        "Salah pengapian (pembakaran gagal)",
        causes = listOf(
            "Busi aus/kotor atau celah tidak sesuai",
            "Koil pengapian lemah (sering muncul saat beban/kecepatan tinggi)",
            "Injektor tersumbat atau konektornya longgar",
            "Campuran terlalu kurus (kebocoran vakum, tekanan bensin rendah)",
            "Kompresi rendah (klep/ring piston) — jarang",
        ),
        checks = listOf(
            "Lihat Freeze Frame: kecepatan, RPM, dan beban saat salah pengapian terjadi",
            "Untuk salah pengapian satu silinder (P0301–P0304): tukar koil silinder itu dengan silinder lain, hapus kode, tes jalan. Jika kode pindah silinder → koil rusak",
            "Cabut dan periksa busi: elektroda aus, basah bensin, atau berkerak oli",
            "Cek koreksi bensin di Analisa Cepat (> +10% berarti kurus)",
        ),
        urgency = "Jika lampu Check Engine BERKEDIP: kurangi gas dan hindari beban berat, karena bensin yang tidak terbakar bisa merusak katalis.",
    )

    private val COIL = Guide(
        "Rangkaian koil pengapian",
        causes = listOf("Koil pengapian rusak", "Konektor koil longgar/korosi", "Kabel sinyal IGT/IGF ke ECU putus"),
        checks = listOf(
            "Periksa konektor koil silinder terkait",
            "Tukar koil dengan silinder lain, lihat apakah kode ikut pindah",
        ),
        urgency = "Segera diperbaiki; biasanya disertai salah pengapian.",
    )

    private val AF_SENSOR = Guide(
        "Sensor A/F (O2 depan, sebelum katalis)",
        causes = listOf(
            "Sensor A/F menua/lambat (umum setelah > 100.000 km)",
            "Pemanas sensor putus atau sekringnya putus",
            "Kebocoran knalpot sebelum sensor (udara luar masuk)",
            "Konektor/kabel sensor rusak",
            "Campuran bensin memang tidak normal (cek koreksi bensin)",
        ),
        checks = listOf(
            "Di Data Stream lihat 'Sensor A/F B1S1 (lambda)': saat mesin panas nilai harus sekitar 1,00 dan bergerak saat gas diinjak/dilepas",
            "Saat gas dilepas tiba-tiba (deselerasi) lambda harus naik di atas 1 (kurus)",
            "Periksa sambungan knalpot dan gasket exhaust manifold",
        ),
        urgency = "Tidak darurat, tetapi konsumsi bensin bisa naik dan katalis bisa ikut rusak bila dibiarkan.",
    )

    private val REAR_O2 = Guide(
        "Sensor O2 belakang (setelah katalis)",
        causes = listOf("Sensor O2 belakang rusak", "Pemanas sensor putus", "Kabel/konektor rusak", "Kebocoran knalpot dekat sensor"),
        checks = listOf(
            "Di Data Stream lihat 'Sensor O2 B1S2 (tegangan)': saat jalan stabil dan mesin panas biasanya cenderung stabil di sekitar 0,5–0,8 V",
            "Nilai diam di 0 V atau tidak berubah sama sekali → sensor/pemanas bermasalah",
        ),
        urgency = "Tidak darurat.",
    )

    private val VVT = Guide(
        "Sistem VVT-i (pengatur waktu noken as)",
        causes = listOf(
            "Oli mesin kurang, terlalu kental/encer, atau sudah kotor (VVT bekerja dengan tekanan oli)",
            "Oil Control Valve (OCV) macet/kotor",
            "Saringan kecil OCV tersumbat kotoran oli",
            "Rantai keteng molor atau penegang rantai lemah",
        ),
        checks = listOf(
            "Cek level dan kondisi oli; ganti oli & filter dengan viskositas sesuai buku manual",
            "Hapus kode, tes jalan; jika muncul lagi cek/bersihkan OCV",
            "Dengarkan suara rantai keteng kasar saat mesin baru hidup",
        ),
        urgency = "Perbaiki segera: oli yang buruk bisa merusak mesin.",
    )

    private val SHIFT_SOLENOID = Guide(
        "Solenoid transmisi otomatis",
        causes = listOf("Oli transmisi (ATF) tua/kotor atau kurang", "Solenoid macet/rusak", "Kabel/konektor transmisi"),
        checks = listOf(
            "Cek level dan warna oli transmisi (ATF) (merah jernih = baik; coklat gelap/bau gosong = perlu servis)",
            "Perhatikan gejala: perpindahan gigi kasar, telat, atau mobil tertahan di satu gigi",
        ),
        urgency = "Jangan dipakai berat sampai dicek bengkel transmisi.",
    )

    private val EVAP = Guide(
        "Sistem EVAP (uap bensin)",
        causes = listOf(
            "Tutup tangki bensin tidak rapat/karet seal getas (paling sering)",
            "Selang EVAP retak/lepas",
            "VSV purge atau vent valve rusak",
            "Tabung arang aktif (canister) rusak",
        ),
        checks = listOf(
            "Kencangkan atau ganti tutup tangki, hapus kode, lalu pakai beberapa hari",
            "Periksa selang EVAP di ruang mesin",
        ),
        urgency = "Tidak berbahaya untuk mesin; bau bensin bisa muncul.",
    )

    private val MAF = Guide(
        "Sensor aliran udara (MAF)",
        causes = listOf("Elemen MAF kotor", "Konektor MAF longgar", "Filter udara sangat kotor/basah", "Kebocoran udara setelah MAF"),
        checks = listOf(
            "Bersihkan MAF dengan cairan cairan pembersih MAF khusus (jangan disentuh/disikat)",
            "Bandingkan nilai MAF saat idle panas dengan spesifikasi mesin (contoh manual Toyota 2AZ-FE 2.4 L: 1–3 g/s) di menu Optimalkan Kendaraan",
        ),
        urgency = "Perbaiki segera; tarikan bisa lemah.",
    )

    private val ECT = Guide(
        "Sensor suhu air radiator",
        causes = listOf("Sensor ECT rusak", "Konektor/kabel", "Air radiator kurang (sensor membaca udara)"),
        checks = listOf("Bandingkan suhu air radiator dan suhu udara masuk saat mesin dingin (harus hampir sama)"),
        urgency = "Cek level air radiator dulu.",
    )

    private val KNOCK = Guide(
        "Sensor knock (ketukan)",
        causes = listOf("Sensor knock rusak", "Kabel sensor (di bawah saluran udara masuk) putus/korosi"),
        checks = listOf("Gunakan bensin dengan oktan sesuai rekomendasi", "Periksa konektor sensor knock"),
        urgency = "ECU akan memundurkan sudut pengapian; tenaga dan efisiensi turun.",
    )

    private val THROTTLE = Guide(
        "Katup gas elektronik (ETCS) / kontrol stasioner",
        causes = listOf("Katup gas (throttle body) berkerak/kotor", "Motor katup gas lemah", "Konektor katup gas (throttle body)", "Kebocoran vakum"),
        checks = listOf(
            "Bersihkan katup gas (throttle body) dengan cairan pembersih katup gas (kunci kontak OFF)",
            "Setelah dibersihkan, biarkan mesin stasioner tanpa beban (AC & lampu mati) beberapa menit agar ECU belajar ulang stasioner",
        ),
        urgency = "Jika mobil masuk mode darurat (gas tertahan), segera ke bengkel.",
    )

    private val TPS = Guide(
        "Sensor posisi katup gas / pedal gas",
        causes = listOf("Sensor posisi katup gas atau pedal rusak", "Konektor/kabel"),
        checks = listOf("Di Data Stream bandingkan 'Posisi throttle' dan 'Posisi pedal gas' saat gas diinjak pelan: harus naik mulus tanpa loncatan"),
        urgency = "Perbaiki segera; bisa memicu mode darurat (limp mode).",
    )

    private val VOLTAGE = Guide(
        "Tegangan sistem",
        causes = listOf("Aki lemah", "Alternator/regulator", "Terminal aki kendor/korosi", "Kabel massa (ground)"),
        checks = listOf("Gunakan Analisa Cepat: mesin hidup harus 13,2–14,8 V"),
        urgency = "Perbaiki sebelum mobil mogok.",
    )

    private val GUIDES: Map<String, Guide> = mapOf(
        "P0171" to Guide(
            "Campuran terlalu kurus",
            causes = listOf(
                "Kebocoran vakum: selang PCV, selang udara masuk, paking saluran udara masuk (intake manifold)",
                "Sensor MAF kotor (membaca udara lebih sedikit)",
                "Tekanan bensin rendah: pompa bensin lemah atau filter bensin tersumbat",
                "Injektor tersumbat",
                "Kebocoran knalpot sebelum sensor A/F",
            ),
            checks = listOf(
                "Analisa Cepat saat stasioner panas: catat total koreksi bensin",
                "Ulangi di 2500 rpm: jika koreksi bensin turun → kebocoran vakum; jika naik/tetap tinggi (terutama saat beban/kecepatan tinggi) → pompa/filter bensin atau MAF",
                "Gunakan Perekam Perjalanan untuk melihat koreksi bensin jangka pendek & panjang saat di atas 50 km/jam",
            ),
            urgency = "Perbaiki segera; campuran kurus lama-lama bisa menyebabkan salah pengapian.",
        ),
        "P0172" to Guide(
            "Campuran terlalu kaya",
            causes = listOf(
                "Filter udara sangat kotor",
                "Injektor bocor/menetes",
                "Tekanan bensin terlalu tinggi (regulator)",
                "VSV purge EVAP macet terbuka",
                "Sensor A/F atau MAF memberi data salah",
            ),
            checks = listOf("Cek filter udara", "Lihat koreksi bensin di Analisa Cepat (di bawah -10% = kaya)"),
            urgency = "Konsumsi bensin boros; katalis bisa rusak bila dibiarkan.",
        ),
        "P0420" to Guide(
            "Efisiensi katalis rendah",
            causes = listOf(
                "Katalis (konverter katalitik) sudah menurun",
                "Sensor O2 belakang lemah (katalis sebenarnya masih baik)",
                "Kebocoran knalpot di sekitar sensor",
                "Riwayat salah pengapian atau oli terbakar yang merusak katalis",
            ),
            checks = listOf(
                "ECU menguji katalis saat mobil melaju stabil — cocok dengan gejala lampu menyala di atas 50 km/jam",
                "Perekam Perjalanan: saat jalan stabil, sensor O2 belakang (B1S2) seharusnya relatif stabil. Jika ikut naik-turun cepat seperti sensor depan → katalis lemah",
                "Pastikan tidak ada kode salah pengapian atau campuran (P0171/P0172) — perbaiki itu dulu",
            ),
            urgency = "Tidak darurat untuk mesin, tetapi emisi meningkat.",
        ),
        "P0500" to Guide(
            "Sensor kecepatan kendaraan",
            causes = listOf("Sensor kecepatan rusak", "Konektor/kabel", "Speedometer/meter kombinasi"),
            checks = listOf("Bandingkan 'Kecepatan kendaraan' di Data Stream dengan spidometer"),
            urgency = "Perpindahan gigi transmisi bisa terganggu.",
        ),
        "P0720" to Guide(
            "Sensor kecepatan keluaran transmisi",
            causes = listOf("Sensor kecepatan keluaran rusak", "Konektor/kabel", "Kotoran logam di ujung sensor"),
            checks = listOf("Bandingkan kecepatan di Data Stream dengan spidometer"),
            urgency = "Perpindahan gigi bisa kasar.",
        ),
        "P0741" to Guide(
            "Penguncian (lock-up) konverter torsi",
            causes = listOf(
                "Oli transmisi (ATF) tua/kotor atau kurang",
                "Solenoid penguncian macet",
                "Kopling penguncian di konverter torsi aus",
            ),
            checks = listOf(
                "Penguncian aktif sekitar kecepatan menengah stabil — gejala muncul di atas ± 50 km/jam cocok dengan kode ini",
                "Perhatikan getaran atau RPM naik-turun saat jalan stabil dengan gas ringan",
                "Cek level dan kondisi oli transmisi",
            ),
            urgency = "Bawa ke bengkel transmisi; jangan tunggu sampai transmisi selip.",
        ),
        "P0700" to Guide(
            "Ada kode di ECU transmisi",
            causes = listOf("ECU transmisi menyimpan kode sendiri"),
            checks = listOf("Baca ECU transmisi (perlu alat yang bisa mengakses modul transmisi) atau lihat kode P07xx lain di daftar"),
            urgency = "Cek bengkel transmisi.",
        ),
        "P0125" to Guide(
            "Mesin lambat mencapai suhu kerja",
            causes = listOf("Termostat macet terbuka", "Sensor ECT"),
            checks = listOf("Di Data Stream, suhu air radiator harus naik ke ± 80–95 °C dalam belasan menit berjalan"),
            urgency = "Bensin lebih boros; pemanas kabin kurang panas.",
        ),
        "P0128" to Guide(
            "Termostat (suhu di bawah suhu kerja)",
            causes = listOf("Termostat macet terbuka (paling sering)", "Sensor ECT"),
            checks = listOf("Di Data Stream, perhatikan suhu air radiator saat jalan jauh: jika turun saat kecepatan tinggi → termostat"),
            urgency = "Tidak darurat; ganti termostat.",
        ),
        "P0335" to Guide(
            "Sensor posisi kruk as",
            causes = listOf("Sensor kruk as rusak", "Konektor/kabel", "Kotoran pada sensor"),
            checks = listOf("Periksa konektor sensor; bila mesin mati mendadak/susah hidup, segera ganti sensor"),
            urgency = "Bisa membuat mesin mati di jalan.",
        ),
        "P0340" to Guide(
            "Sensor posisi noken as",
            causes = listOf("Sensor noken as rusak", "Konektor/kabel", "Rantai keteng bergeser"),
            checks = listOf("Periksa konektor sensor; cek juga kode VVT"),
            urgency = "Mesin bisa susah hidup.",
        ),
    )
}
