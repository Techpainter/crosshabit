package app.habittracker

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

/** 5.13 (gelijk aan web dfc21aa, 22 dec): Voortgang telt elk afgevinkt tijdstip; een deels afgevinkte dag telt naar verhouding. */
class MonthCountTest {
    private fun fresh(): Pair<Db, Habit> { val d = Db.seeded(); val h = d.createHabit("Yoga", "09:00", ALL_DAYS, null); return d to h }
    private val dec = LocalDate.of(2026, 12, 1)

    @Test fun eenTijdAfgevinkt_daarnaTweedeTijd_eenKeerAfgevinkt_dagDeels() {
        val (d, h) = fresh()
        d.toggleCheck(h.id, "2026-12-22", "09:00"); h.times = listOf("09:00", "12:00")
        val r = d.month(dec).first { it.habitId == h.id }
        assertEquals(1, r.checks); assertFalse(22 in r.days); assertTrue(22 in r.partial); assertEquals(.5, r.credit[22]!!, 1e-9)
    }
    @Test fun beideTijden_tweeKeer_dagAf() {
        val (d, h) = fresh(); h.times = listOf("09:00", "12:00")
        d.toggleCheck(h.id, "2026-12-22", "09:00"); d.toggleCheck(h.id, "2026-12-22", "12:00")
        val r = d.month(dec).first { it.habitId == h.id }
        assertEquals(2, r.checks); assertTrue(22 in r.days); assertEquals(1.0, r.credit[22]!!, 1e-9)
    }
    @Test fun tijdenPerDag_tweedeTijdNietOpDieDag_eenVinkjeIsDeHeleDag() {
        val (d, h) = fresh(); h.times = listOf("09:00", "12:00"); h.timeDays = mapOf("12:00" to listOf(1))      // 22 dec 2026 is een dinsdag
        d.toggleCheck(h.id, "2026-12-22", "09:00")
        val r = d.month(dec).first { it.habitId == h.id }
        assertTrue(22 in r.days); assertEquals(1, r.checks)
    }
}
