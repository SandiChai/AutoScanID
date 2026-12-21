package com.santech.autoscanid.transport

import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Build
import androidx.core.content.ContextCompat

/**
 * Mencari adapter Bluetooth di sekitar dan memulai pairing dari dalam aplikasi.
 * Saat pairing, Android menampilkan dialog sistem untuk PIN (umumnya 1234 atau 0000).
 * Izin: Android 12+ butuh BLUETOOTH_SCAN & BLUETOOTH_CONNECT; Android 11 ke bawah
 * butuh izin lokasi agar pencarian perangkat berjalan.
 */
@SuppressLint("MissingPermission")
class BluetoothPairing(
    private val context: Context,
    private val onFound: (name: String, address: String) -> Unit,
    private val onBondChanged: (address: String, bonded: Boolean) -> Unit,
    private val onDiscoveryFinished: () -> Unit,
) {
    private val adapter: BluetoothAdapter? =
        context.getSystemService(BluetoothManager::class.java)?.adapter
    private var registered = false

    private val receiver = object : BroadcastReceiver() {
        override fun onReceive(c: Context, intent: Intent) {
            when (intent.action) {
                BluetoothDevice.ACTION_FOUND -> deviceOf(intent)?.let { d ->
                    onFound(d.name ?: "(tanpa nama)", d.address)
                }
                BluetoothDevice.ACTION_BOND_STATE_CHANGED -> deviceOf(intent)?.let { d ->
                    val state = intent.getIntExtra(BluetoothDevice.EXTRA_BOND_STATE, BluetoothDevice.BOND_NONE)
                    if (state == BluetoothDevice.BOND_BONDED || state == BluetoothDevice.BOND_NONE) {
                        onBondChanged(d.address, state == BluetoothDevice.BOND_BONDED)
                    }
                }
                BluetoothAdapter.ACTION_DISCOVERY_FINISHED -> onDiscoveryFinished()
            }
        }
    }

    private fun deviceOf(intent: Intent): BluetoothDevice? =
        if (Build.VERSION.SDK_INT >= 33) {
            intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE, BluetoothDevice::class.java)
        } else {
            @Suppress("DEPRECATION")
            intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE)
        }

    private fun register() {
        if (registered) return
        val filter = IntentFilter().apply {
            addAction(BluetoothDevice.ACTION_FOUND)
            addAction(BluetoothDevice.ACTION_BOND_STATE_CHANGED)
            addAction(BluetoothAdapter.ACTION_DISCOVERY_FINISHED)
        }
        ContextCompat.registerReceiver(context, receiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
        registered = true
    }

    /** @return pesan error, atau null bila pencarian dimulai. */
    fun startDiscovery(): String? {
        val a = adapter ?: return "Perangkat ini tidak punya Bluetooth"
        if (!a.isEnabled) return "Bluetooth mati. Nyalakan Bluetooth dulu."
        register()
        if (a.isDiscovering) a.cancelDiscovery()
        return if (a.startDiscovery()) null
        else "Pencarian gagal dimulai. Pastikan izin diberikan" +
            if (Build.VERSION.SDK_INT < 31) " dan Lokasi (GPS) aktif." else "."
    }

    fun stopDiscovery() {
        try { adapter?.cancelDiscovery() } catch (_: SecurityException) { }
    }

    /** Mulai pairing; Android akan menampilkan dialog PIN. */
    fun pair(address: String): String? {
        val a = adapter ?: return "Bluetooth tidak tersedia"
        register()
        a.cancelDiscovery()
        val device = a.getRemoteDevice(address)
        if (device.bondState == BluetoothDevice.BOND_BONDED) return null
        return if (device.createBond()) null else "Pairing gagal dimulai"
    }

    fun release() {
        stopDiscovery()
        if (registered) {
            try { context.unregisterReceiver(receiver) } catch (_: IllegalArgumentException) { }
            registered = false
        }
    }
}
