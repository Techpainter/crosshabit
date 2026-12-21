package app.habittracker

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.ZoneId

/**
 * A-15 (fase 4): zomertijd en wintertijd, dezelfde gevallen als op web (src/core/dst.test.ts).
 * In 2026 springt de klok in Europa op 29 maart van 02:00 naar 03:00 en op 25 oktober van 03:00 terug naar 02:00.
 */
class DstTest {
    private val AMS: ZoneId = ZoneId.of("Europe/Amsterdam")
    private fun iso(ts: Long) = Instant.ofEpochMilli(ts).toString()
    private val HOUR_MS = 3_600_000L

    @Test fun zomertijd_tijdInHetGatSchuiftEenUurOp() {
        assertEquals("2026-03-29T01:30:00Z", iso(zonedEpoch("2026-03-29", "02:30", AMS)))       // wordt 03:30 zomertijd
        assertEquals("03:30", hmOf(zonedEpoch("2026-03-29", "02:30", AMS), AMS))
        assertEquals("2026-03-29T01:00:00Z", iso(zonedEpoch("2026-03-29", "02:00", AMS)))
    }
    @Test fun zomertijd_tijdenRondHetGat() {
        assertEquals("2026-03-29T00:59:00Z", iso(zonedEpoch("2026-03-29", "01:59", AMS)))
        assertEquals("2026-03-29T01:00:00Z", iso(zonedEpoch("2026-03-29", "03:00", AMS)))
        assertEquals("2026-03-29T06:00:00Z", iso(zonedEpoch("2026-03-29", "08:00", AMS)))
    }
    @Test fun daglengte_23en25uur() {
        assertEquals(23 * HOUR_MS, zonedEpoch("2026-03-30", "00:00", AMS) - zonedEpoch("2026-03-29", "00:00", AMS))
        assertEquals(25 * HOUR_MS, zonedEpoch("2026-10-26", "00:00", AMS) - zonedEpoch("2026-10-25", "00:00", AMS))
    }
    @Test fun gewoneTijdenKomenHeelTerug() {
        for (hm in listOf("00:00", "00:30", "01:59", "03:00", "07:15", "12:00", "23:59")) {
            val t = zonedEpoch("2026-03-29", hm, AMS); assertEquals(hm, hmOf(t, AMS)); assertEquals("2026-03-29", dayKey(t, AMS))
        }
    }
    @Test fun wintertijd_dubbeleTijdNeemtHetEersteMoment() {
        assertEquals("2026-10-25T00:30:00Z", iso(zonedEpoch("2026-10-25", "02:30", AMS)))
        assertEquals("2026-10-24T23:30:00Z", iso(zonedEpoch("2026-10-25", "01:30", AMS)))
        assertEquals("2026-10-25T02:00:00Z", iso(zonedEpoch("2026-10-25", "03:00", AMS)))
        val second = Instant.parse("2026-10-25T01:30:00Z").toEpochMilli()                          // het tweede 02:30
        assertEquals("2026-10-25", dayKey(second, AMS)); assertEquals("02:30", hmOf(second, AMS))
    }
    @Test fun datumsVerschuivenNiet() {
        assertEquals("2026-03-29", addDaysKey("2026-03-28", 1)); assertEquals("2026-03-30", addDaysKey("2026-03-29", 1))
        assertEquals("2026-10-26", addDaysKey("2026-10-24", 2)); assertEquals("2026-03-28", addDaysKey("2026-03-30", -2))
        val d = Db.seeded()
        assertEquals(7, d.weekday("2026-03-29")); assertEquals(7, d.weekday("2026-10-25")); assertEquals(1, d.weekday("2026-03-30"))
        assertEquals("2026-03-29", dayKey(zonedEpoch("2026-03-30", "00:00", AMS) - 1, AMS))
        assertEquals("2026-10-25", dayKey(zonedEpoch("2026-10-26", "00:00", AMS) - 1, AMS))
    }
    @Test fun habitOpZondagStaatOpBeideWisseldagen() {
        val d = Db.seeded(); val h = d.createHabit("Lezen", "02:30", setOf(7), null); d.setActive(h.id, true, "2026-01-01")
        assertTrue(d.todayHabits("2026-03-29").any { it.id == h.id }); assertTrue(d.todayHabits("2026-10-25").any { it.id == h.id })
        assertFalse(d.todayHabits("2026-03-30").any { it.id == h.id })
    }
    @Test fun naarNaMiddernachtGeschovenTijd() {
        assertEquals("2026-03-28T23:30:00Z", iso(slotEpoch("2026-03-28", "23:30", "00:30", AMS)))
        assertEquals("2026-10-24T22:30:00Z", iso(slotEpoch("2026-10-24", "23:30", "00:30", AMS)))
        assertEquals("2026-03-29", dayKey(slotEpoch("2026-03-28", "23:30", "01:30", AMS), AMS))
    }
    @Test fun meldingOpDeWisseldagen() {
        val d = Db.seeded(); val h = d.createHabit("Lezen", "08:00", ALL_DAYS, null); d.setActive(h.id, true, "2026-01-01")
        for (day in listOf("2026-03-29", "2026-10-25")) {
            val from = zonedEpoch(day, "00:00", AMS)
            val up = Planner.upcoming(d, from, AMS, 1).map { it.second }
            assertEquals(listOf(zonedEpoch(day, "08:00", AMS)), up.filter { dayKey(it, AMS) == day })
            assertEquals("08:00", hmOf(up.first(), AMS))
        }
    }
}
