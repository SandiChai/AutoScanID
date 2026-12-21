package com.santech.autoscanid.transport

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.net.InetSocketAddress
import java.net.Socket

/**
 * Koneksi TCP ke adapter ELM327 Wi-Fi (umumnya 192.168.0.10:35000).
 * Socket diikat ke jaringan Wi-Fi supaya Android tidak lewat data seluler
 * (Wi-Fi adapter tidak punya internet).
 */
class WifiTransport private constructor(
    private val socket: Socket,
    override val name: String,
) : Transport {

    override val input: InputStream = socket.getInputStream()
    override val output: OutputStream = socket.getOutputStream()

    override fun close() {
        try { socket.close() } catch (_: IOException) { }
    }

    companion object {
        @Suppress("DEPRECATION")
        fun connect(context: Context, host: String, port: Int): WifiTransport {
            val cm = context.getSystemService(ConnectivityManager::class.java)
            val wifiNetwork = cm?.allNetworks?.firstOrNull { net ->
                cm?.getNetworkCapabilities(net)?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true
            }
            val socket = wifiNetwork?.socketFactory?.createSocket() ?: Socket()
            socket.connect(InetSocketAddress(host, port), 5_000)
            socket.tcpNoDelay = true
            return WifiTransport(socket, "Wi-Fi $host:$port")
        }
    }
}
