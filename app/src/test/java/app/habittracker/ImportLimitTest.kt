package app.habittracker

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** 5.11 (audit A-07): importbestanden groter dan 20 MB worden niet gelezen. */
class ImportLimitTest {
    @Test fun leestTotEnMetDeGrens_weigertDaarboven() {
        assertEquals(20 * 1024 * 1024, DataFlow.MAX_IMPORT_BYTES)
        assertEquals("abc", DataFlow.readLimited("abc".byteInputStream(), 3))
        assertNull(DataFlow.readLimited("abcd".byteInputStream(), 3))
        assertEquals("", DataFlow.readLimited(ByteArray(0).inputStream(), 3))
        val big = ByteArray(DataFlow.MAX_IMPORT_BYTES + 1) { 'x'.code.toByte() }
        assertNull(DataFlow.readLimited(big.inputStream()))
        assertEquals(DataFlow.MAX_IMPORT_BYTES, DataFlow.readLimited(big.copyOf(DataFlow.MAX_IMPORT_BYTES).inputStream())!!.length)
    }
    @Test fun utf8BlijftHeel() {
        assertEquals("Geïmporteerd ✓", DataFlow.readLimited("Geïmporteerd ✓".toByteArray().inputStream(), 100))
    }
}
