package com.santech.autoscanid.ui

import android.content.Context
import com.santech.autoscanid.vehicle.Make
import com.santech.autoscanid.vehicle.Market
import com.santech.autoscanid.vehicle.VehicleSelection

/** Penyimpanan pilihan pengguna (kendaraan, adapter) di perangkat. */
class Prefs(context: Context) {
    private val sp = context.getSharedPreferences("autoscanid", Context.MODE_PRIVATE)

    fun loadVehicle(): VehicleSelection {
        val d = VehicleSelection()
        return VehicleSelection(
            make = Make.byName(sp.getString("make", d.make.name)),
            market = Market.byName(sp.getString("market", d.market.name)),
            model = sp.getString("model", d.model) ?: d.model,
            year = sp.getString("year", d.year) ?: d.year,
        )
    }

    fun saveVehicle(v: VehicleSelection) {
        sp.edit()
            .putString("make", v.make.name)
            .putString("market", v.market.name)
            .putString("model", v.model)
            .putString("year", v.year)
            .apply()
    }

    var adapterAddress: String?
        get() = sp.getString("adapter", null)
        set(v) = sp.edit().putString("adapter", v).apply()

    var linkType: String
        get() = sp.getString("link", "BLUETOOTH") ?: "BLUETOOTH"
        set(v) = sp.edit().putString("link", v).apply()

    var wifiHost: String
        get() = sp.getString("wifiHost", "192.168.0.10") ?: "192.168.0.10"
        set(v) = sp.edit().putString("wifiHost", v).apply()

    var wifiPort: String
        get() = sp.getString("wifiPort", "35000") ?: "35000"
        set(v) = sp.edit().putString("wifiPort", v).apply()

    /** Sudah pernah melihat pop-up Cara Pakai (agar tidak muncul otomatis lagi). */
    var guideSeen: Boolean
        get() = sp.getBoolean("guideSeen", false)
        set(v) = sp.edit().putBoolean("guideSeen", v).apply()

    /** Profil protokol yang dipaksa (pengaturan lanjutan); null = otomatis. */
    var forcedProfile: String?
        get() = sp.getString("forcedProfile", null)
        set(v) = sp.edit().putString("forcedProfile", v).apply()

    /** Bahasa aplikasi ("id", "en", "ja"); null = belum dipilih (tampilkan pemilih bahasa saat pertama dibuka). */
    var language: String?
        get() = sp.getString("language", null)
        set(v) = sp.edit().putString("language", v).apply()

    /** Buka panduan langkah otomatis saat menu pertama kali dibuka. */
    var autoGuide: Boolean
        get() = sp.getBoolean("autoGuide", true)
        set(v) = sp.edit().putBoolean("autoGuide", v).apply()

    /** Menu yang panduannya sudah pernah ditampilkan. */
    var seenGuides: Set<String>
        get() = sp.getStringSet("seenGuides", emptySet())?.toSet() ?: emptySet()
        set(v) = sp.edit().putStringSet("seenGuides", v).apply()

    /** Waktu tunggu 3× untuk adaptor/ECU yang lambat (bawaan: aktif). */
    var slowAdapter: Boolean
        get() = sp.getBoolean("slowAdapter", true)
        set(v) = sp.edit().putBoolean("slowAdapter", v).apply()

    /** String init ELM327 kustom (dicoba paling awal). */
    var customInit: String
        get() = sp.getString("customInit", "") ?: ""
        set(v) = sp.edit().putString("customInit", v).apply()

    /** Coba juga setiap protokol ATSP1..9 satu per satu. */
    var tryAllProtocols: Boolean
        get() = sp.getBoolean("tryAllProtocols", false)
        set(v) = sp.edit().putBoolean("tryAllProtocols", v).apply()
}
