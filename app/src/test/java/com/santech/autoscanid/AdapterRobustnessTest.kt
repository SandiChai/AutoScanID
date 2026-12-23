package com.santech.autoscanid

import com.santech.autoscanid.component.ComponentTester
import com.santech.autoscanid.component.ComponentTests
import com.santech.autoscanid.component.Sample
import com.santech.autoscanid.component.Signal
import com.santech.autoscanid.component.TestId
import com.santech.autoscanid.component.TestStatus
import com.santech.autoscanid.elm.ElmClient
import com.santech.autoscanid.elm.Profiles
import com.santech.autoscanid.learning.LearnKind
import com.santech.autoscanid.learning.LearnLogic
import com.santech.autoscanid.learning.LearnStep
import com.santech.autoscanid.learning.LearningProcedures
import com.santech.autoscanid.learning.LearningSession
import com.santech.autoscanid.obd.ClearFaultFlow
import com.santech.autoscanid.obd.EcuIdentityParser
import com.santech.autoscanid.obd.EngineRunningException
import com.santech.autoscanid.obd.ObdService
import com.santech.autoscanid.optimize.Specs
import com.santech.autoscanid.safety.SafetyGuard
import com.santech.autoscanid.transport.Transport
import com.santech.autoscanid.vehicle.Make
import com.santech.autoscanid.vehicle.Market
import com.santech.autoscanid.vehicle.VehicleSelection
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.io.InputStream
import java.io.OutputStream
import java.util.concurrent.ConcurrentLinkedQueue

/** Adaptor yang menolak melaporkan available() (seperti sebagian HP Xiaomi) atau diam sama sekali. */
class AdapterRobustnessTest {

    private class QuirkyElm(private val silent: Boolean) : Transport {
        override val name = "Quirky"
        private val rx = java.util.concurrent.LinkedBlockingQueue<Int>()
        private val line = StringBuilder()
        val received = mutableListOf<String>()
        override val input: InputStream = object : InputStream() {
            override fun read(): Int = rx.take()
            override fun available(): Int = 0 // tidak pernah melaporkan data siap
        }
        override val output: OutputStream = object : OutputStream() {
            override fun write(b: Int) {
                if (b.toChar() == '\r') {
                    val c = line.toString().trim().uppercase(); line.setLength(0)
                    received += c
                    if (silent) return
                    val r = when {
                        c == "ATZ" -> "\r\rELM327 v1.5"
                        c == "ATI" -> "ELM327 v1.5"
                        c == "ATDPN" -> "A6"
                        c == "ATRV" -> "12.4V"
                        c.startsWith("AT") -> "OK"
                        c == "0100" -> "41 00 BE 1F 88 13"
                        else -> "NO DATA"
                    }
                    "$r\r\r>".forEach { rx.put(it.code) }
                } else line.append(b.toChar())
            }
        }
        override fun close() {}
    }

    @Test
    fun worksWhenAvailableIsAlwaysZero() = runBlocking {
        val obd = ObdService(ElmClient(QuirkyElm(silent = false)))
        assertEquals("ELM327 v1.5", obd.probeAdapter())
        assertTrue(obd.initialize(Profiles.AUTO).ok)
    }

    @Test
    fun silentAdapterFailsFastWithoutHanging() = runBlocking {
        val t0 = System.currentTimeMillis()
        val obd = ObdService(ElmClient(QuirkyElm(silent = true)))
        assertNull(obd.probeAdapter())
        assertTrue("terlalu lama", System.currentTimeMillis() - t0 < 25_000)
        assertFalse(obd.initialize(Profiles.AUTO).ok) // tidak melempar exception
    }
}

