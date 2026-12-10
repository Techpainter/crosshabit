package app.habittracker

import org.junit.Assert.*
import org.junit.Test
import app.habittracker.PersonSearch.Candidate
import app.habittracker.PersonSearch.Done

/** 5.8 (Deel A): matcher van de zoekbalk bij een persoon; dezelfde gevallen als personsearch.test.ts op web. */
class PersonSearchTest {
    private fun c(id: String, name: String, at: Boolean = false) = Candidate(id, name, at)
    private val LIB = listOf(c("a", "Wandelen"), c("b", "Café bezoeken"), c("c", "Elke dag wandelen"), c("d", "Water drinken"), c("e", "Wandel naar werk"), c("f", "Avondwandeling"))
    private fun ids(r: PersonSearch.Result) = r.hits.map { it.id }

    @Test fun normaliseren() {
        assertEquals("cafe", PersonSearch.norm("  Café ")); assertEquals("een", PersonSearch.norm("ÉÉN")); assertEquals("creme brulee", PersonSearch.norm("Crème brûlée"))
    }
    @Test fun accentOngevoelig() {
        assertEquals(listOf("b"), ids(PersonSearch.search(LIB, "cafe")))
        assertEquals(listOf("x"), ids(PersonSearch.search(listOf(c("x", "Cafe")), "café")))
    }
    @Test fun hoofdlettersEnSpaties() = assertEquals(listOf("d"), ids(PersonSearch.search(LIB, "  WATER ")))
    @Test fun legeInvoer() {
        assertEquals(PersonSearch.Result(emptyList(), null, false), PersonSearch.search(LIB, "   "))
        assertEquals(Done.None, PersonSearch.doneAction(LIB, "  "))
    }
    @Test fun eerstBegintMetDanBevat_hoogstens3() {
        val r = PersonSearch.search(LIB, "wandel")
        assertEquals(listOf("a", "e", "c"), ids(r))
        assertEquals(listOf("a", "e", "c", "f"), ids(PersonSearch.search(LIB, "wandel", 5)))
        assertTrue(r.showAdd)
    }
    @Test fun focusmodus() {
        assertEquals(1, PersonSearch.search(LIB, "wandel", 0).hits.size)
        assertEquals(listOf(3, 3, 2, 2, 1), listOf(800f, 400f, 399f, 320f, 319f).map { PersonSearch.maxResultsFor(it) })
    }
    @Test fun exactInBibliotheek() {
        val r = PersonSearch.search(LIB, "water DRINKEN"); assertEquals("d", r.exact?.id); assertFalse(r.showAdd)
        assertEquals(Done.Add("d"), PersonSearch.doneAction(LIB, "water drinken "))
    }
    @Test fun exactBijPersoon() {
        val cands = LIB + c("p1", "Wandelen", true)
        val r = PersonSearch.search(cands, "wandelen"); assertEquals("p1", r.exact?.id); assertFalse(r.showAdd)
        assertEquals(1, r.hits.count { PersonSearch.norm(it.name) == "wandelen" })
        assertEquals(Done.Pulse("p1"), PersonSearch.doneAction(cands, "Wandelen"))
    }
    @Test fun geenExacteMatch_nieuweHabit() {
        assertEquals(Done.Create("Wandel"), PersonSearch.doneAction(LIB, "  wandel"))
        assertEquals(Done.Create("Ijsbaden"), PersonSearch.doneAction(LIB, "ijsbaden"))
        assertEquals(PersonSearch.Result(emptyList(), null, true), PersonSearch.search(LIB, "ijsbaden"))
    }
    @Test fun eersteLetterHoofdletter() {
        assertEquals("Élan vital", PersonSearch.capitalizeFirst("  élan vital ")); assertEquals("5 min mediteren", PersonSearch.capitalizeFirst("5 min mediteren"))
    }
    @Test fun vetDeel() {
        assertEquals(0 until 4, PersonSearch.matchRange("Café bezoeken", "cafe"))
        assertEquals(9 until 15, PersonSearch.matchRange("Elke dag wandelen", "WANDEL"))
        assertNull(PersonSearch.matchRange("Wandelen", "x"))
    }
}
