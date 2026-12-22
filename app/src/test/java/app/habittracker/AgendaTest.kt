package app.habittracker

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZoneOffset

/** 5.12: afspraken uit de agenda van het toestel naar de regels in Dag (tijdzone, hele dagen, over middernacht, notities). */
class AgendaTest {
    private val ams = ZoneId.of("Europe/Amsterdam")
    private fun ms(s: String, z: ZoneId = ams) = LocalDateTime.parse(s).atZone(z).toInstant().toEpochMilli()

    @Test fun metTijd_inEigenTijdzone_gesorteerd() {
        val rows = listOf(
            AgRow(2, "Tandarts", "Centrum", false, ms("2026-12-21T16:00"), ms("2026-12-21T16:30"), null),
            AgRow(1, "Overleg", "", false, ms("2026-12-21T09:15"), ms("2026-12-21T10:00"), "Agenda doornemen\\nhttps://meet.google.com/abc"),
            AgRow(3, "Morgen", "", false, ms("2026-12-22T09:00"), ms("2026-12-22T10:00"), null))
        val it = Agenda.toItems(rows, "2026-12-21", ams)
        assertEquals(listOf("Overleg", "Tandarts"), it.map { a -> a.title })
        assertEquals("09:15", it[0].start); assertEquals("10:00", it[0].end); assertEquals("Centrum", it[1].loc)
    }
    @Test fun heleDag_inUtc_ookMeerdereDagen() {
        val utc = ZoneOffset.UTC
        val rows = listOf(AgRow(5, "Vakantie", "", true, ms("2026-12-20T00:00", utc), ms("2026-12-23T00:00", utc), null))
        assertEquals(1, Agenda.toItems(rows, "2026-12-21", ams).size)
        assertEquals(1, Agenda.toItems(rows, "2026-12-22", ams).size)
        assertTrue(Agenda.toItems(rows, "2026-12-23", ams).isEmpty())
        assertTrue(Agenda.toItems(rows, "2026-12-21", ams)[0].allDay)
    }
    @Test fun overMiddernacht_beginOpDeVolgendeDagOm0000() {
        val rows = listOf(AgRow(7, "Nachtdienst", "", false, ms("2026-12-21T22:00"), ms("2026-12-22T06:00"), null))
        assertEquals("22:00", Agenda.toItems(rows, "2026-12-21", ams)[0].start); assertEquals("24:00", Agenda.toItems(rows, "2026-12-21", ams)[0].end)
        assertEquals("00:00", Agenda.toItems(rows, "2026-12-22", ams)[0].start); assertEquals("06:00", Agenda.toItems(rows, "2026-12-22", ams)[0].end)
    }
    @Test fun zonderTitel_overgeslagen_notitiesZonderVergaderlink() {
        val rows = listOf(AgRow(8, "  ", "", false, ms("2026-12-21T10:00"), ms("2026-12-21T11:00"), null))
        assertTrue(Agenda.toItems(rows, "2026-12-21", ams).isEmpty())
        assertEquals("Agenda doornemen", Agenda.cleanNotes("Agenda doornemen\nhttps://meet.google.com/abc-defg\n-----"))
        assertEquals("Eerste\nTweede", Agenda.cleanNotes("<p>Eerste</p>\nTweede\nDerde"))       // 5.13: gelijk aan web, regels blijven regels
    }
}
