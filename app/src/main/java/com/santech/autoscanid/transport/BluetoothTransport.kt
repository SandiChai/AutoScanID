package com.santech.autoscanid.transport

import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothSocket
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.util.UUID

/**
 * Koneksi Bluetooth Classic (Serial Port Profile) ke adapter ELM327.
 * Adapter harus sudah di-pair lewat Pengaturan Android (PIN biasanya 1234 atau 0000).
 */
@SuppressLint("MissingPermission")
class BluetoothTransport private constructor(
    private val socket: BluetoothSocket,
    override val name: String,
) : Transport {

    override val input: InputStream = socket.inputStream
    override val output: OutputStream = socket.outputStream

    override fun close() {
        try { socket.close() } catch (_: IOException) { }
    }

    companion object {
        val SPP_UUID: UUID = UUID.fromString("00001101-0000-1000-8000-00805F9B34FB")

        /** Coba beberapa cara membuka socket; adapter clone murah kadang hanya mau salah satunya. */
        fun connect(adapter: BluetoothAdapter, address: String): BluetoothTransport {
            val device: BluetoothDevice = adapter.getRemoteDevice(address)
            try { adapter.cancelDiscovery() } catch (_: Exception) { }

            val attempts: List<() -> BluetoothSocket> = listOf(
                { device.createRfcommSocketToServiceRecord(SPP_UUID) },
                { device.createInsecureRfcommSocketToServiceRecord(SPP_UUID) },
                {
                    // Cara lama (reflection) untuk clone yang tidak mengiklankan SDP record
                    device.javaClass
                        .getMethod("createRfcommSocket", Int::class.javaPrimitiveType)
                        .invoke(device, 1) as BluetoothSocket
                },
            )

            var lastError: Exception? = null
            for (make in attempts) {
                var socket: BluetoothSocket? = null
                try {
                    socket = make()
                    socket.connect()
                    return BluetoothTransport(socket, device.name ?: address)
                } catch (e: Exception) {
                    lastError = e
                    try { socket?.close() } catch (_: IOException) { }
                }
            }
            throw IOException("Gagal konek Bluetooth ke $address: ${lastError?.message}", lastError)
        }
    }
}
