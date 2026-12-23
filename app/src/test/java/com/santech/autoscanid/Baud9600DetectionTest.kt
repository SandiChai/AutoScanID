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

class Baud9600DetectionTest {

    /** Adaptor tiruan dengan fungsi balasan bebas. */
    private class FnElm(val reply: (String) -> String) : Transport {
        override val name = "Fn"
        private val rx = java.util.concurrent.LinkedBlockingQueue<Int>()
        private val line = StringBuilder()
        val received = mutableListOf<String>()
        override val input: InputStream = object : InputStream() {
            override fun read(): Int = rx.take()
            override fun available(): Int = rx.size
        }
        override val output: OutputStream = object : OutputStream() {
            override fun write(b: Int) {
                if (b.toChar() == '\r') {
                    val c = line.toString().trim().uppercase().replace(" ", ""); line.setLength(0)
                    received += c
                    "${reply(c)}\r\r>".forEach { rx.put(it.code) }
                } else line.append(b.toChar())
            }
        }
        override fun close() {}
    }

    private fun base(c: String) = when {
        c == "ATZ" -> "ELM327 v1.5"
        c.startsWith("AT") -> "OK"
        c == "0100" -> "BUS INIT: ...ERROR"
        else -> "NO DATA"
    }

    @Test
    fun cloneThatIgnoresIb96IsDetected() = runBlocking {
        val elm = FnElm { c -> if (c == "ATIB96") "KBusBaud=10400 OK" else base(c) }
        val obd = ObdService(ElmClient(elm))
        assertFalse(obd.initialize(Profiles.TOYOTA_JDM_TORQUE).ok)
        assertTrue(obd.isoBaud9600Ignored)
        assertEquals(2, elm.received.count { it == "ATIB96" }) // dicoba ulang sekali ("AT IB 96")
    }

    @Test
    fun genuineElmIsNotFlagged() = runBlocking {
        val obd = ObdService(ElmClient(FnElm { base(it) }))
        assertFalse(obd.initialize(Profiles.TOYOTA_JDM_TORQUE).ok)
        assertFalse(obd.isoBaud9600Ignored)
    }

    @Test
    fun slowModeAsksAdapterToWaitLonger() = runBlocking {
        val elm = FnElm { base(it) }
        val obd = ObdService(ElmClient(elm)).also { it.slowMode = true }
        obd.initialize(Profiles.AUTO)
        assertTrue(elm.received.containsAll(listOf("ATAT0", "ATSTFF")))
        assertTrue(elm.received.all { com.santech.autoscanid.safety.SafetyGuard.check(it).kind == com.santech.autoscanid.safety.SafetyGuard.Kind.ALLOWED })
        val normal = FnElm { base(it) }
        ObdService(ElmClient(normal)).initialize(Profiles.AUTO)
        assertFalse(normal.received.contains("ATSTFF"))
    }

    @Test
    fun customInitStringIsFilteredBySafetyGuard() {
        val (p, rejected) = Profiles.custom("ATIB 96\\nATIIA13\nATSH8113F1; ATSPA4\n0100\n3101FF00\nATPP0CSV23")
        assertEquals(listOf("ATIB96", "ATIIA13", "ATSH8113F1", "ATSPA4"), p!!.commands)
        assertTrue(rejected.containsAll(listOf("3101FF00", "ATPP0CSV23")))
        assertEquals(null, Profiles.custom("   ").first)
        assertEquals(9, Profiles.PROTOCOL_SWEEP.size)
        Profiles.PROTOCOL_SWEEP.flatMap { it.commands }.forEach {
            assertEquals(it, com.santech.autoscanid.safety.SafetyGuard.Kind.ALLOWED, com.santech.autoscanid.safety.SafetyGuard.check(it).kind)
        }
    }
}
