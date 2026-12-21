package app.habittracker

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** 5.12: dagknoppen en Once op de habitkaart, dezelfde regels als web (src/core/schedbuttons.test.ts). */
class DayButtonsTest {
    private val MON = "2026-12-21"
    private fun fresh(): Pair<Db, Habit> { val d = Db.seeded(); val h = d.createHabit("Lezen", null, emptySet(), null); d.setActive(h.id, false); h.startDate = null; return d to h }

    @Test fun eersteDagMaaktActief_laatsteDagWegZetUit() {
        val (d, h) = fresh()
        d.toggleDay(h.id, 1, MON); assertTrue(h.active); assertEquals(setOf(1), h.days)
        d.toggleDay(h.id, 3, MON); assertEquals(setOf(1, 3), h.days)
        d.toggleDay(h.id, 1, MON); d.toggleDay(h.id, 3, MON); assertFalse(h.active); assertTrue(d.formDays(h).isEmpty())
    }
    @Test fun uitMetOnthoudenDagen_tikVeranderAlleenDeDagen() {
        val (d, h) = fresh()
        d.toggleDay(h.id, 1, MON); d.toggleDay(h.id, 2, MON); d.setSchedule(h.id, false, emptySet(), MON)
        assertFalse(h.active); assertEquals(setOf(1, 2), d.formDays(h))
        d.toggleDay(h.id, 5, MON); assertFalse("blijft uit", h.active); assertEquals(setOf(1, 2, 5), d.formDays(h))
    }
    @Test fun onceZetHabitVandaagInDag() {
        val (d, h) = fresh()
        d.setOnce(h.id, true, MON); assertTrue(d.onceAdded(h, MON)); assertTrue(d.inAgenda(h, MON)); assertTrue(d.scheduledOn(h, MON))
        d.setOnce(h.id, false, MON); assertFalse(d.inAgenda(h, MON))
    }
    @Test fun tijdenPerDag() {
        val (d, h) = fresh(); h.times = listOf("07:00", "21:00"); h.timeDays = mapOf("21:00" to listOf(6, 7))
        assertEquals(listOf("07:00"), d.timesOn(h, MON)); assertEquals(listOf("07:00", "21:00"), d.timesOn(h, "2026-12-26"))
    }
}
