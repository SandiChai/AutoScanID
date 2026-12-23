package com.santech.autoscanid.elm

import com.santech.autoscanid.safety.SafetyGuard
import com.santech.autoscanid.transport.Transport
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.IOException
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit

class ElmTimeoutException(message: String) : IOException(message)

/**
 * Klien teks untuk adapter ELM327: kirim satu perintah, baca sampai prompt '>'.
 * Semua akses diserialisasi dengan Mutex sehingga live data dan terminal
 * tidak saling bertabrakan.
 */
class ElmClient(
    private val transport: Transport,
    private val log: (String) -> Unit = {},
) {
    private val mutex = Mutex()

    val name: String get() = transport.name

    /** Waktu (ms) perintah terakhir selesai; dipakai untuk keep-alive K-line. */
    @Volatile
    var lastActivityMs: Long = System.currentTimeMillis()
        private set

    /**
     * Kirim satu perintah. Setiap perintah diperiksa [SafetyGuard] lebih dulu:
     * perintah di luar daftar aman tidak pernah sampai ke mobil.
     * @param allowClearDtc true hanya untuk layanan 04 setelah pengguna konfirmasi.
     */
    suspend fun send(
        command: String,
        timeoutMs: Long = 5_000,
        quiet: Boolean = false,
        allowClearDtc: Boolean = false,
    ): String {
        try {
            SafetyGuard.enforce(command, allowClearDtc)
        } catch (e: Exception) {
            log("! DIBLOKIR: $command — ${e.message}")
            throw e
        }
        return mutex.withLock {
            withContext(Dispatchers.IO) {
                try {
                    sendBlocking(command, timeoutMs, quiet)
                } finally {
                    lastActivityMs = System.currentTimeMillis()
                }
            }
        }
    }

    // ---------------------------------------------------------------- Pembaca latar belakang
    // Beberapa HP (mis. Xiaomi/HyperOS) dan adaptor clone tidak melaporkan InputStream.available()
    // dengan benar, sehingga balasan adaptor tidak pernah terbaca. Karena itu data dibaca oleh
    // thread terpisah dengan read() yang memblokir (cara yang selalu didukung socket Bluetooth),
    // lalu dimasukkan ke antrean.
    private val rx = LinkedBlockingQueue<Int>()
    @Volatile private var closed = false
    @Volatile private var readerError: IOException? = null
    private var reader: Thread? = null

    @Synchronized
    private fun ensureReader() {
        if (reader != null) return
        reader = Thread({
            val buf = ByteArray(256)
            val input = transport.input
            try {
                while (!closed) {
                    val avail = try { input.available() } catch (e: IOException) { 0 }
                    val n = input.read(buf, 0, avail.coerceIn(1, buf.size))
                    if (n < 0) { readerError = IOException("Koneksi adaptor terputus"); break }
                    for (i in 0 until n) rx.offer(buf[i].toInt() and 0xFF)
                }
            } catch (e: IOException) {
                if (!closed) readerError = IOException("Koneksi adaptor terputus: ${e.message}", e)
            } catch (e: InterruptedException) {
                // ditutup
            }
        }, "elm327-reader").apply { isDaemon = true; start() }
    }

    private fun sendBlocking(command: String, timeoutMs: Long, quiet: Boolean): String {
        val log: (String) -> Unit = if (quiet) { _ -> } else this.log
        ensureReader()
        readerError?.let { throw it }

        // Buang sisa data lama (mis. banner/echo) sebelum perintah baru
        rx.clear()

        val output = transport.output
        output.write((command + "\r").toByteArray(Charsets.US_ASCII))
        output.flush()
        log("> $command")

        val sb = StringBuilder()
        val deadline = System.currentTimeMillis() + timeoutMs
        while (true) {
            val left = deadline - System.currentTimeMillis()
            if (left <= 0) break
            val b = rx.poll(minOf(left, 50L), TimeUnit.MILLISECONDS)
            if (b == null) {
                readerError?.let { throw it }
                continue
            }
            val c = b.toChar()
            if (c == '>') {
                val response = sb.toString()
                log("< " + response.replace('\r', ' ').replace('\n', ' ').trim())
                return response
            }
            if (b != 0) sb.append(c) // beberapa clone mengirim byte 0x00
        }
        log("< (timeout) " + sb.toString().replace('\r', ' ').replace('\n', ' ').trim())
        throw ElmTimeoutException("Tidak ada balasan untuk '$command' dalam ${timeoutMs / 1000.0} detik")
    }

    /** Jumlah byte yang pernah diterima sejak perintah terakhir (untuk diagnosa). */
    val pendingBytes: Int get() = rx.size

    fun close() {
        closed = true
        try { transport.close() } catch (_: Exception) { }
        reader?.interrupt()
    }
}
