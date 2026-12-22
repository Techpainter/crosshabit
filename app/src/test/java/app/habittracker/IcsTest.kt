package app.habittracker

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZoneId

/** 5.13: .ics-bestanden lezen (bijvoorbeeld Fossify Agenda); dezelfde gevallen als web src/core/agenda.test.ts. */
class IcsTest {
    private fun ics(body: String) = listOf("BEGIN:VCALENDAR", "VERSION:2.0", body.trim(), "END:VCALENDAR").joinToString("\r\n")
    private fun ev(vararg lines: String) = (listOf("BEGIN:VEVENT") + lines + "END:VEVENT").joinToString("\r\n")
    private val ams = ZoneId.of("Europe/Amsterdam"); private val utc = ZoneId.of("UTC")

    @Test fun losseAfspraakMetTzid_omgezet_metPlaats() {
        val e = Ics.parse(ics(ev("UID:a", "SUMMARY:Tandarts", "LOCATION:Praktijk\\, Dorpsstraat 1", "DTSTART;TZID=Europe/Amsterdam:20261219T140000", "DTEND;TZID=Europe/Amsterdam:20261219T143000")), ams)
        assertEquals(listOf(AgItem("a|2026-12-19|14:00", "Tandarts", "Praktijk, Dorpsstraat 1", false, "14:00", "14:30", "")), Ics.itemsOn(e, "2026-12-19", ams))
        assertEquals("13:00", Ics.itemsOn(e, "2026-12-19", ZoneId.of("Europe/London"))[0].start)
        assertTrue(Ics.itemsOn(e, "2026-12-20", ams).isEmpty())
    }
    @Test fun utcEnDoorlopendeRegel() {
        val e = Ics.parse(ics(ev("UID:b", "SUMMARY:Lange", " naam", "DTSTART:20261219T230000Z", "DURATION:PT1H")), ams)
        val it2 = Ics.itemsOn(e, "2026-12-20", ams)
        assertEquals("Langenaam", it2[0].title); assertEquals("00:00", it2[0].start); assertTrue(Ics.itemsOn(e, "2026-12-19", ams).isEmpty())
    }
    @Test fun wekelijksMaEnWo_uitzondering_verzetteKeer() {
        val e = Ics.parse(ics(listOf(
            ev("UID:c", "SUMMARY:Sport", "DTSTART:20261207T190000", "DTEND:20261207T200000", "RRULE:FREQ=WEEKLY;BYDAY=MO,WE", "EXDATE:20261209T190000"),
            ev("UID:c", "SUMMARY:Sport (later)", "RECURRENCE-ID:20261214T190000", "DTSTART:20261214T203000", "DTEND:20261214T213000")).joinToString("\r\n")), utc)
        assertEquals(listOf("19:00"), Ics.itemsOn(e, "2026-12-07", utc).map { it.start })
        assertTrue(Ics.itemsOn(e, "2026-12-09", utc).isEmpty())
        assertEquals(listOf("19:00"), Ics.itemsOn(e, "2026-12-16", utc).map { it.start })
        assertEquals(listOf("Sport (later) 20:30"), Ics.itemsOn(e, "2026-12-14", utc).map { it.title + " " + it.start })
        assertTrue(Ics.itemsOn(e, "2026-12-08", utc).isEmpty())
    }
    @Test fun countUntilTweedeDinsdagJaarlijks() {
        val e = Ics.parse(ics(listOf(
            ev("UID:d", "SUMMARY:Drie keer", "DTSTART:20261201T080000", "RRULE:FREQ=DAILY;COUNT=3"),
            ev("UID:e", "SUMMARY:Tot en met", "DTSTART:20261201T090000", "RRULE:FREQ=DAILY;UNTIL=20261202T090000"),
            ev("UID:f", "SUMMARY:Overleg", "DTSTART:20261208T100000", "RRULE:FREQ=MONTHLY;BYDAY=2TU"),
            ev("UID:g", "SUMMARY:Verjaardag", "DTSTART;VALUE=DATE:20001219", "RRULE:FREQ=YEARLY")).joinToString("\r\n")), utc)
        assertEquals(listOf("Drie keer"), Ics.itemsOn(e, "2026-12-03", utc).map { it.title })
        assertTrue(Ics.itemsOn(e, "2026-12-04", utc).isEmpty())
        assertEquals(listOf("Drie keer", "Tot en met"), Ics.itemsOn(e, "2026-12-02", utc).map { it.title })
        assertEquals(listOf("Overleg"), Ics.itemsOn(e, "2027-01-12", utc).map { it.title })
        val b = Ics.itemsOn(e, "2026-12-19", utc)[0]; assertEquals("Verjaardag", b.title); assertTrue(b.allDay)
    }
    @Test fun afgezegdWeg_oudNietBewaard() {
        val e = Ics.parse(ics(listOf(ev("UID:h", "SUMMARY:Weg", "STATUS:CANCELLED", "DTSTART:20261219T100000"), ev("UID:i", "SUMMARY:Oud", "DTSTART:20250101T100000")).joinToString("\r\n")), utc)
        assertEquals(listOf("Oud"), e.map { it.title }); assertTrue(Ics.keepRelevant(e, "2026-12-19").isEmpty())
    }
    @Test fun notities_zonderVergaderlinks_tweeRegels() {
        assertEquals("Neem de offerte mee.\nParkeren achter het station.", Ics.cleanNotes("Neem de offerte mee.\nParkeren achter het station.\nDerde regel"))
        assertEquals("Agenda: begroting", Ics.cleanNotes("Join the meeting: https://teams.microsoft.com/l/abc\nMeeting ID: 123\nAgenda: begroting"))
        assertEquals("", Ics.cleanNotes(""))
    }
}
