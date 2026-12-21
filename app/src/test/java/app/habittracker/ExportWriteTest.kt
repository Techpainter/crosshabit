package app.habittracker

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.OutputStream

/** 5.11 (audit A-04): exporteren kapt het bestand af en leest het terug. */
class ExportWriteTest {
    /** Een nep-bestand: "w" laat oude bytes achter (zoals sommige opslagdiensten), "wt" kapt af. */
    private class FakeFile(var bytes: ByteArray) {
        var lastMode = ""
        fun open(mode: String): OutputStream { lastMode = mode; val old = bytes
            return object : ByteArrayOutputStream() { override fun close() { super.close(); val n = toByteArray()
                bytes = if (mode.contains('t') || n.size >= old.size) n else n + old.copyOfRange(n.size, old.size) } } }
        fun read() = ByteArrayInputStream(bytes)
    }

    @Test fun overschrijftEenGroterBestand_zonderOudeResten() {
        val f = FakeFile("een veel langere oude back-up met veel tekst".toByteArray())
        assertTrue(DataFlow.writeVerified(f::open, f::read, "{\"kort\":1}"))
        assertEquals("wt", f.lastMode); assertEquals("{\"kort\":1}", String(f.bytes))
    }

    @Test fun meldtMisluktAlsHetBestandNietKlopt() {
        val f = FakeFile(ByteArray(0))
        assertFalse(DataFlow.writeVerified({ f.open(it) }, { ByteArrayInputStream("iets anders".toByteArray()) }, "inhoud"))
        assertFalse(DataFlow.writeVerified({ null }, f::read, "inhoud"))
        assertFalse(DataFlow.writeVerified(f::open, { null }, "inhoud"))
    }
}
