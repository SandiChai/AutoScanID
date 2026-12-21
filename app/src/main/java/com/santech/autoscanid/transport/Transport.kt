package com.santech.autoscanid.transport

import java.io.InputStream
import java.io.OutputStream

/** Saluran byte ke adapter ELM327 (Bluetooth SPP atau Wi-Fi TCP). */
interface Transport {
    val name: String
    val input: InputStream
    val output: OutputStream
    fun close()
}
