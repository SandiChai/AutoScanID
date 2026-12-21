package com.santech.autoscanid.elm

import com.santech.autoscanid.safety.SafetyGuard
import com.santech.autoscanid.transport.Transport
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.IOException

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

    private fun sendBlocking(command: String, timeoutMs: Long, quiet: Boolean): String {
        val log: (String) -> Unit = if (quiet) { _ -> } else this.log
        val input = transport.input
        val output = transport.output

        // Buang sisa data lama di buffer
        while (input.available() > 0) {
            if (input.read() < 0) throw IOException("Koneksi adaptor terputus")
        }

        output.write((command + "\r").toByteArray(Charsets.US_ASCII))
        output.flush()
        log("> $command")

        val sb = StringBuilder()
        val deadline = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < deadline) {
            if (input.available() > 0) {
                val b = input.read()
                if (b < 0) throw IOException("Koneksi adaptor terputus")
                val c = b.toChar()
                if (c == '>') {
                    val response = sb.toString()
                    log("< " + response.replace('\r', ' ').replace('\n', ' ').trim())
                    return response
                }
                if (b != 0) sb.append(c) // beberapa clone mengirim byte 0x00
            } else {
                Thread.sleep(5)
            }
        }
        log("< (timeout) " + sb.toString().trim())
        throw ElmTimeoutException("Tidak ada balasan untuk '$command' dalam ${timeoutMs / 1000.0} detik")
    }

    fun close() {
        try { transport.close() } catch (_: Exception) { }
    }
}
