package app.habittracker

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** 5.10: Leef vandaag als en de wisselknop; gelijk aan d11over.test.ts op web. */
class PersonaTest {
    private val T = "2026-12-12"
    private fun setup(): Db {
        val db = Db()
        db.habits += Habit("own", customName = "Eigen", inLibrary = true, active = true, days = setOf(1, 2, 3, 4, 5, 6, 7))
        db.habits += Habit("p1", customName = "Opstaan", inLibrary = false, times = listOf("06:00"))
        db.habits += Habit("p2", customName = "Lezen", inLibrary = false)
        db.persons += Person("ben", customName = "Ben", habitIds = mutableListOf("p1", "p2"))
        db.persons += Person("ann", customName = "Ann", habitIds = mutableListOf("p1"))
        return db
    }
    private fun roundTrip(db: Db): Db = Json.readV2(JSONObject(Json.writeV2(db).toString()))!!

    @Test fun toontDeHabitsVanDePersoon_ongeachtWeekdag_zonderTijdIsOngepland() {
        val db = setup()
        assertEquals(listOf("own"), db.todaySlots(T).map { it.habit.id })
        db.startOverride("ben", T)
        val parts = db.todayParts(T)
        assertEquals(listOf("p2"), parts.untimed.map { it.habit.id }); assertEquals(listOf("p1"), parts.timed.map { it.habit.id })
        assertEquals(listOf("own"), db.todaySlots("2026-12-13").map { it.habit.id })                 // andere dag: eigen schema
    }

    @Test fun tijdelijkeVinkjes_schrijvenGeenChecks_enBlijvenPerPersoonBewaard() {
        val db = setup()
        db.toggleCheck("own", T)
        db.startOverride("ben", T)
        assertTrue(db.toggleCheck("p1", T, "06:00")); assertTrue(db.isChecked("p1", T, "06:00"))
        assertEquals(1, db.checks.size); assertFalse(db.hasCheck("p1", T, "06:00"))
        assertEquals(1 to 2, db.progress(T))
        db.startOverride("ann", T)                                                                    // wisselen: het vinkje van Ben blijft in done
        assertEquals(listOf("p1"), db.dayOverride!!.done["ben"])
        db.endOverride(); assertNull(db.dayOverride!!.personId); assertTrue(db.isChecked("own", T))
        db.startOverride("ben", T); assertTrue(db.isChecked("p1", T, "06:00"))
        assertEquals(listOf("own"), db.month(java.time.LocalDate.parse("2026-12-01")).map { it.habitId })       // Maand blijft ongemoeid
        assertFalse(db.toggleCheck("p1", T, "06:00")); assertNull(db.dayOverride!!.done["ben"])           // uitvinken
    }

    @Test fun echteAfvinkingTijdensLeefAls_blijftEchtMetRealTrue() {
        val db = setup(); db.startOverride("ben", T)
        assertTrue(db.toggleCheck("p2", T, real = true)); assertTrue(db.hasCheck("p2", T))
        assertTrue(db.dayOverride!!.done.isEmpty())
    }

    @Test fun nieuweDag_naMezelf_weerAlsDiePersoon_uitzettenHaaltWeg() {
        val db = setup(); db.startOverride("ben", T); db.endOverride()
        assertNull(db.overridePerson(T)); assertEquals("ben", db.lastPerson()?.id)
        db.expireOverride("2026-12-13"); assertEquals("ben", db.overridePerson("2026-12-13")?.id)
        db.endOverride(true); assertNull(db.lastPerson())
    }

    @Test fun ongedaanMaken_herstelt_verlooptNaMiddernacht_enBijVerwijderen() {
        val db = setup()
        db.startOverride("ben", T); val prev = db.startOverride("ann", T)
        db.restoreOverride(prev); assertEquals("ben", db.dayOverride!!.personId)
        assertFalse(db.expireOverride(T))
        // 22 dec (gelijk aan web): de schakelaar staat nog aan, dus de nieuwe dag begint weer als die persoon (met lege vinkjes)
        assertTrue(db.expireOverride("2026-12-13")); assertEquals("2026-12-13", db.dayOverride!!.date)
        assertEquals(db.lastPerson()?.id, db.dayOverride!!.personId); assertTrue(db.dayOverride!!.done.isEmpty())
        db.startOverride("ben", T); db.deletePerson("ben"); assertNull(db.dayOverride?.personId); assertNull(db.lastPerson())
    }

    @Test fun wisselknop_laatstePersoonBlijftNaUitzetten_enNaOpslaan() {
        val db = setup(); assertNull(db.lastPerson())                                                 // nog nooit een persoon actief: niets
        db.startOverride("ben", T)
        assertEquals("ben", db.lastPerson()?.id)
        db.endOverride()                                                                              // uitgezet bij de persoon in Inspiratie (of via Mezelf)
        assertNull(db.overridePerson(T)); assertEquals("ben", db.lastPerson()?.id)                    // de wisselknop in Dag kan hem terugzetten
        assertEquals("ben", roundTrip(db).lastPerson()?.id)                                             // ook na herstart
        db.startOverride(db.lastPerson()!!.id, T); assertEquals("ben", db.overridePerson(T)?.id)
        db.persons.first { it.id == "ben" }.habitIds.clear(); assertNull(db.lastPerson())              // zonder habits geen knop
    }

    @Test fun uitzettenBijDePersoon_haaltDeWisselknopWeg_mezelfNiet() {
        val db = setup(); db.startOverride("ben", T)
        db.endOverride(); assertEquals("ben", db.lastPerson()?.id)                                   // "Mezelf" in Dag
        db.startOverride("ben", T); db.endOverride(clearLast = true)                                 // schakelaar op de persoonskaart
        assertNull(db.overridePerson(T)); assertNull(db.lastPerson())
    }

    @Test fun verwijderenEnOngedaanMaken_zetLeefVandaagAlsTerug() {
        val db = setup(); db.startOverride("ben", T)
        val r = db.deletePerson("ben")!!
        assertNull(db.overridePerson(T)); assertNull(db.lastPerson())
        db.undoDeletePerson(r)
        assertEquals("ben", db.overridePerson(T)?.id); assertEquals("ben", db.lastPerson()?.id)
        val r2 = db.deletePerson("ann")!!; db.undoDeletePerson(r2)                                  // een andere persoon: niets verandert
        assertEquals("ben", db.overridePerson(T)?.id)
    }

    @Test fun opslaanEnLaden_metValidatie() {
        val db = setup(); db.startOverride("ben", T); db.toggleCheck("p2", T)
        val back = roundTrip(db)
        assertEquals(T, back.dayOverride!!.date); assertEquals("ben", back.dayOverride!!.personId); assertEquals(mapOf("ben" to listOf("p2")), back.dayOverride!!.done)
        fun raw() = JSONObject(Json.writeV2(db).toString())
        assertNull(Json.readV2(raw().put("dayOverride", JSONObject().put("date", "kapot").put("personId", "ben").put("done", JSONObject())))!!.dayOverride)
        assertNull(Json.readV2(raw().put("dayOverride", JSONObject().put("date", T).put("personId", "weg").put("done", JSONObject())))!!.dayOverride)
        val ok = Json.readV2(raw().put("dayOverride", JSONObject().put("date", T).put("personId", JSONObject.NULL)
            .put("done", JSONObject().put("ben", JSONArray().put(1).put("p1")).put("x", "nee"))))!!.dayOverride!!
        assertNull(ok.personId); assertEquals(mapOf("ben" to listOf("p1")), ok.done)
    }

    @Test fun korteNaam_enInitialen_enAvatarOpNaam() {
        val db = Db.seeded("nl")
        assertEquals("Kant", db.persons.first { it.key == "kant" }.shortName("nl")); assertEquals("Van Gogh", db.persons.first { it.key == "vangogh" }.shortName("nl"))
        assertEquals("Anna", Person("x", customName = "Anna de Vries").shortName("nl"))
        assertEquals("AV", initialsOf("Anna de Vries")); assertEquals("KA", initialsOf("Kant")); assertEquals("?", initialsOf("  "))
        assertNotNull(Avatars.fileFor(db.persons.first { it.key == "kant" }.name("nl")))
    }
}
