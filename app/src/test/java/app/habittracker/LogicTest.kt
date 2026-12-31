package app.habittracker

import androidx.compose.ui.graphics.luminance
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId

/** Logica van 2.0: weekdagen, categorieën, voortgang, meldingen plannen, migratie, export/import. */
class LogicTest {
    private val Z: ZoneId = ZoneId.of("Europe/Amsterdam")
    private val MA = "2026-11-30"; private val DI = "2026-12-01"; private val WO = "2026-12-02"; private val VR = "2026-12-04"
    private fun at(d: String, hm: String) = zonedEpoch(d, hm, Z)
    private fun db() = Db.seeded()

    /* ---------- weekdagen en Vandaag ---------- */

    @Test fun habitOpMaWoVr_alleenOpDieDagen() {
        val d = db(); val h = d.createHabit("Zwemmen", "08:00", setOf(1, 3, 5), null); d.setActive(h.id, true)
        assertTrue(d.todayHabits(MA).any { it.id == h.id }); assertFalse(d.todayHabits(DI).any { it.id == h.id })
        assertTrue(d.todayHabits(WO).any { it.id == h.id }); assertTrue(d.todayHabits(VR).any { it.id == h.id })
    }
    @Test fun zelfGemaakt_eerstInactief_naPlusInVandaag() {
        val d = db(); val h = d.createHabit("Mediteren", null, ALL_DAYS, null)
        assertFalse(h.active); assertTrue(d.todayHabits(DI).none { it.id == h.id })
        d.setActive(h.id, true); assertTrue(d.todayHabits(DI).any { it.id == h.id })
        d.setActive(h.id, false); assertTrue(d.todayHabits(DI).none { it.id == h.id }); assertNotNull(d.habit(h.id))   // blijft in bibliotheek
    }
    @Test fun vandaag_tijdenChronologisch_zonderTijdHoudtEigenPlek() {
        val d = db()
        val a = d.createHabit("A zonder", null, ALL_DAYS, null); val b = d.createHabit("B 18:00", "18:00", ALL_DAYS, null)
        val c = d.createHabit("C 07:30", "07:30", ALL_DAYS, null); val e = d.createHabit("E zonder", null, ALL_DAYS, null)
        listOf(a, b, c, e).forEach { d.setActive(it.id, true) }
        // zonder tijd standaard boven het kader; tijden in het kader op volgorde (geen fictieve tijd)
        assertEquals(listOf("A zonder", "E zonder", "C 07:30", "B 18:00"), d.todayHabits(DI).map { it.name("nl") })
        d.editHabit(e.id, "E zonder", listOf("06:00"), ALL_DAYS, null, null)                         // tijd erbij: verhuist naar het kader
        assertEquals(listOf(a.id), d.todayParts(DI).untimed.map { it.habit.id }); assertEquals(listOf("06:00", "07:30", "18:00"), d.todayParts(DI).timed.map { it.time })
    }
    @Test fun afvinken_perDatum_nieuweDagBegintLeeg_habitOngewijzigd() {
        val d = db(); val h = d.createHabit("Lezen", "20:00", ALL_DAYS, null); d.setActive(h.id, true)
        val before = h.copy()
        assertTrue(d.toggleCheck(h.id, DI)); assertTrue(d.isChecked(h.id, DI)); assertFalse(d.isChecked(h.id, WO))
        assertEquals(before.time, h.time); assertEquals(before.days, h.days); assertEquals(before.active, h.active)
        assertFalse(d.toggleCheck(h.id, DI)); assertFalse(d.isChecked(h.id, DI))       // opnieuw tikken = ongedaan
    }

    /* ---------- categorieën ---------- */

    @Test fun categorieen_geenDubbeleNamen_nietHoofdlettergevoelig() {
        val d = db()
        assertNull(d.addCategory("werk")); assertNull(d.addCategory("WORK")); assertNull(d.addCategory("  "))
        val s = d.addCategory("Sport"); assertNotNull(s); assertNull(d.addCategory("sport"))
        assertFalse(d.renameCategory(s!!.id, "Vakantie")); assertTrue(d.renameCategory(s.id, "Beweging"))
    }
    @Test fun hernoemen_werktOveralDoor_enBlijftInBeideTalen() {
        val d = db(); val werk = d.categories.first { it.key == "work" }
        val h = d.createHabit("Mail", null, ALL_DAYS, werk.id)
        assertEquals("Werk", d.categoryName(h.categoryId)); d.settings.lang = "en"; assertEquals("Work", d.categoryName(h.categoryId))
        d.renameCategory(werk.id, "Kantoor"); assertEquals("Kantoor", d.categoryName(h.categoryId))
        d.settings.lang = "nl"; assertEquals("Kantoor", d.categoryName(h.categoryId))
    }
    @Test fun categorieVerwijderen_verplaatsenOfKoppelingWeg_momentopnameBlijft() {
        val d = db(); val sport = d.addCategory("Sport")!!; val vrij = d.categories.first { it.key == "leisure" }
        val h1 = d.createHabit("Rennen", null, ALL_DAYS, sport.id); val h2 = d.createHabit("Fietsen", null, ALL_DAYS, sport.id)
        d.setActive(h1.id, true); d.toggleCheck(h1.id, DI)
        assertEquals(2, d.categoryUsage(sport.id))
        d.deleteCategory(sport.id, vrij.id)
        assertEquals(vrij.id, h1.categoryId); assertEquals(vrij.id, h2.categoryId); assertNotNull(d.habit(h1.id))
        assertEquals("Sport", d.checks[checkKey(DI, h1.id, null)]!!.categoryName)               // historie onveranderd
        val c2 = d.addCategory("Tijdelijk")!!; h2.categoryId = c2.id; d.deleteCategory(c2.id, null)
        assertNull(h2.categoryId); assertNotNull(d.habit(h2.id))                       // habit nooit ongemerkt weg
    }

    /* ---------- voortgang ---------- */

    @Test fun voortgang_perCategorie_opBasisVanGeplandeHabits() {
        val d = db(); val werk = d.categories.first { it.key == "work" }.id; val vrij = d.categories.first { it.key == "leisure" }.id
        val a = d.createHabit("Mail", null, ALL_DAYS, werk); val b = d.createHabit("Plannen", null, ALL_DAYS, werk)
        val c = d.createHabit("Wandelen", null, ALL_DAYS, vrij); val notToday = d.createHabit("Zaterdag", null, setOf(6), werk)
        listOf(a, b, c, notToday).forEach { d.setActive(it.id, true) }
        d.toggleCheck(a.id, DI)
        assertEquals(1 to 3, d.progress(DI)); assertEquals(1 to 2, d.progress(DI, werk)); assertEquals(0 to 1, d.progress(DI, vrij))
    }

    /* ---------- undo en Dagritmes ---------- */

    @Test fun verwijderenMetUndo_herstelt_ookPersoonskoppeling() {
        val d = db(); val p = d.persons.first(); val hid = p.habitIds.first(); val idx = d.habits.indexOfFirst { it.id == hid }
        d.setActive(hid, true); d.toggleCheck(hid, DI); val tm = d.habit(hid)!!.time
        val r = d.deleteHabit(hid)!!
        assertNull(d.habit(hid)); assertFalse(hid in p.habitIds); assertTrue(d.isChecked(hid, DI, tm))   // historie blijft
        d.undoDelete(r); assertEquals(idx, d.habits.indexOfFirst { it.id == hid }); assertEquals(hid, p.habitIds.first()); assertTrue(d.habit(hid)!!.active)
    }
    @Test fun habitBijPersoon_alleenBijPersoon_inactiefElkeDagGeenTijd() {
        val d = db(); val p = d.persons[2]; val werk = d.categories.first { it.key == "work" }.id
        val h = d.addHabitForPerson(p.id, "Brieven schrijven", werk)!!
        assertFalse("mag niet automatisch actief worden", h.active)
        assertFalse("4.9: alleen bij de persoon, niet in Habits", h.inLibrary); assertTrue(d.section(werk).none { it.id == h.id })
        assertEquals(ALL_DAYS, h.days); assertNull(h.time); assertEquals(werk, h.categoryId)
        assertTrue(d.habits.any { it.id == h.id }); assertEquals(h.id, p.habitIds.last()); assertTrue(d.todayHabits(DI).none { it.id == h.id })
        assertTrue(d.addHabitForPerson(p.id, "Zonder categorie", null)!!.let { x -> x.id in p.habitIds && !x.inLibrary })
    }
    @Test fun dagschemaAanpassen_raaktMeldingenEnVandaagNiet() {
        val d = db(); val h = d.createHabit("Lezen", "20:00", ALL_DAYS, null); d.setActive(h.id, true)
        val before = Planner.upcoming(d, at(DI, "00:00"), Z); val todayBefore = d.todayHabits(DI).map { it.id }
        val p = d.persons.first(); d.editPerson(p.id, p.name("nl"), listOf(Line("06:00", "Opstaan"), Line("05:00", "Eerder op")))
        assertEquals(listOf("05:00", "06:00"), p.lines("nl").map { it.time })          // gesorteerd als tijdlijn
        assertEquals(before, Planner.upcoming(d, at(DI, "00:00"), Z)); assertEquals(todayBefore, d.todayHabits(DI).map { it.id })
    }
    @Test fun personenEnHunHabitsHerordenen() {
        val d = db(); val first = d.persons[0].id; d.movePerson(0, 2); assertEquals(first, d.persons[2].id)
        val p = d.persons[0]; val h0 = p.habitIds[0]; d.movePersonHabit(p.id, 0, 1); assertEquals(h0, p.habitIds[1])
    }
    @Test fun taal_standaardVertaald_eigenNamenNiet() {
        val d = db(); val std = d.habits.first { it.key == "s03" }; val own = d.createHabit("Mijn ding", null, ALL_DAYS, null)
        assertEquals("Lees een boek", std.name("nl")); assertEquals("Read a book", std.name("en")); assertEquals("Mijn ding", own.name("en"))
        assertEquals("Benjamin Franklin", d.persons.first { it.key == "franklin" }.name("en"))
        assertTrue(d.persons.first { it.key == "franklin" }.about("en").startsWith("Statesman"))
    }

    /* ---------- meldingen plannen ---------- */

    private fun planDb(): Pair<Db, Habit> { val d = db(); val h = d.createHabit("Lezen", "08:00", setOf(1, 3, 5), null); d.setActive(h.id, true); return d to h }

    @Test fun meldingen_alleenActiefMetTijdOpWeekdagen() {
        val (d, h) = planDb(); val none = d.createHabit("Zonder tijd", null, ALL_DAYS, null); d.setActive(none.id, true)
        val inactive = d.createHabit("Inactief", "09:00", ALL_DAYS, null)
        val up = Planner.upcoming(d, at(MA, "00:00"), Z, 7)
        assertEquals(listOf(at(MA, "08:00"), at(WO, "08:00"), at(VR, "08:00")), up.map { it.second })
        assertTrue(up.all { it.first == h.id }); assertTrue(up.none { it.first == none.id || it.first == inactive.id })
    }
    @Test fun melding_opHetJuisteMoment_eenKeer_tijdWijzigenVerschuift() {
        val (d, h) = planDb(); val rt = Runtime(cursor = at(MA, "07:00"))
        assertEquals(at(MA, "08:00"), Planner.nextAt(d, rt, at(MA, "07:00"), Z))
        val due = Planner.due(d, rt, at(MA, "08:00"), Z); assertEquals(1, due.size); assertEquals("Lezen", due[0].title)
        assertTrue(Planner.due(d, rt, at(MA, "08:01"), Z).isEmpty())                     // niet dubbel
        d.editHabit(h.id, "Lezen", "09:30", setOf(1, 3, 5), null)
        assertEquals(at(MA, "09:30"), Planner.nextAt(d, rt, at(MA, "08:01"), Z))   // zelfde dag, nieuw tijdstip
    }
    @Test fun melding_nietAlsAlAfgevinkt_nietAlsMin_wekomtTerugNaPlus() {
        val (d, h) = planDb(); val rt = Runtime(cursor = at(MA, "07:00"))
        d.toggleCheck(h.id, MA); assertTrue(Planner.due(d, rt, at(MA, "08:00"), Z).isEmpty())
        d.setActive(h.id, false); assertNull(Planner.nextAt(d, rt, at(MA, "09:00"), Z))
        d.setActive(h.id, true); assertEquals(at(WO, "08:00"), Planner.nextAt(d, rt, at(MA, "09:00"), Z))
    }
    @Test fun pauze_geenMeldingen_naPauzeGeenInhaal_standBlijft() {
        val (d, _) = planDb(); val rt = Runtime(cursor = at(MA, "07:00"))
        Planner.setPaused(d, rt, true, at(MA, "07:00"))
        assertNull(Planner.nextAt(d, rt, at(MA, "07:30"), Z)); assertTrue(Planner.due(d, rt, at(MA, "08:00"), Z).isEmpty())
        Planner.setPaused(d, rt, false, at(MA, "08:10"))
        assertTrue("geen inhaal", Planner.due(d, rt, at(MA, "08:12"), Z).isEmpty())
        assertEquals(at(WO, "08:00"), Planner.nextAt(d, rt, at(MA, "08:12"), Z))
        val reread = Json.readV2(Json.writeV2(d.also { it.settings.paused = true }))!!; assertTrue(reread.settings.paused)
    }
    @Test fun teLateWekker_wordtNietIngehaald() {
        val (d, _) = planDb(); val rt = Runtime(cursor = at(MA, "07:00"))
        assertTrue(Planner.due(d, rt, at(MA, "10:00"), Z).isEmpty())
    }
    @Test fun uitstellen_komtEenKeerTerug() {
        val (d, h) = planDb(); val rt = Runtime(cursor = at(MA, "07:00"))
        Planner.due(d, rt, at(MA, "08:00"), Z); Planner.snooze(rt, h.id, at(MA, "08:30"))
        assertEquals(at(MA, "08:30"), Planner.nextAt(d, rt, at(MA, "08:00"), Z))
        val due = Planner.due(d, rt, at(MA, "08:30"), Z); assertEquals("snooze", due.single().kind)
        assertTrue(Planner.due(d, rt, at(MA, "08:31"), Z).isEmpty())
    }
    @Test fun melding_alleenDeNaamVanDeHabit_geenExtraTekst() {
        for (lang in listOf("nl", "en")) {
            val (d, h) = planDb(); d.settings.lang = lang; val rt = Runtime(cursor = at(MA, "07:00"))
            val due = Planner.due(d, rt, at(MA, "08:00"), Z).single()
            assertEquals(h.name(lang), due.title); assertEquals("", due.body)
            Planner.snooze(rt, h.id, at(MA, "09:00"), "08:00", Z, MA)
            val again = Planner.due(d, rt, at(MA, "09:00"), Z).single(); assertEquals(h.name(lang), again.title); assertEquals("", again.body)
        }
    }
    @Test fun dagtijd_alleenVoorDieDag_InspiratieBlijft_volgendeDagStandaard() {
        val (d, h) = planDb(); val rt = Runtime(cursor = at(MA, "07:00"))
        d.setDayTime(MA, h.id, "08:00", "09:30")
        assertEquals("standaardtijd in Inspiratie blijft", listOf("08:00"), d.habit(h.id)!!.times)
        assertEquals("09:30", Planner.shownTime(rt, MA, h.id, "08:00", d))
        assertEquals("volgende dag weer de standaardtijd", "08:00", Planner.shownTime(rt, WO, h.id, "08:00", d))
        assertEquals("melding op de nieuwe tijd", at(MA, "09:30"), Planner.nextAt(d, rt, at(MA, "07:30"), Z))
        assertTrue("niet meer op de oude tijd", Planner.due(d, rt, at(MA, "08:00"), Z).isEmpty())
        assertEquals(h.id, Planner.due(d, rt, at(MA, "09:30"), Z).single().habitId)
        assertEquals("woensdag weer om 08:00", h.id, Planner.due(d, rt, at(WO, "08:00"), Z).single().habitId)
        // bewaard na opnieuw openen
        val back = Json.readV2(Json.writeV2(d))!!; assertEquals("09:30", back.dayTime(MA, h.id, "08:00")); assertEquals("08:00", back.dayTime(WO, h.id, "08:00"))
        // terug naar de standaardtijd = geen uitzondering meer; ongeldige tijd wordt genegeerd
        d.setDayTime(MA, h.id, "08:00", "08:00"); assertTrue(d.dayTimes.isEmpty())
        d.setDayTime(MA, h.id, "08:00", "25:99"); assertTrue(d.dayTimes.isEmpty())
    }
    @Test fun dagtijd_kiezenNaUitstellen_eigenTijdWint() {
        val (d, h) = planDb(); val rt = Runtime(cursor = at(MA, "07:00"))
        Planner.due(d, rt, at(MA, "08:00"), Z); Planner.snooze(rt, h.id, at(MA, "09:00"), "08:00", Z, MA)
        d.setDayTime(MA, h.id, "08:00", "11:00"); Planner.clearSlot(rt, h.id, "08:00", MA)
        assertEquals("11:00", Planner.shownTime(rt, MA, h.id, "08:00", d)); assertTrue(rt.snoozes.isEmpty())
        assertTrue(Planner.due(d, rt, at(MA, "09:00"), Z).isEmpty())
        assertEquals(h.id, Planner.due(d, rt, at(MA, "11:00"), Z).single().habitId)
    }

    /* ---------- migratie en export/import ---------- */

    private val v1Habits = """[
      {"id":"h1","name":"Lezen","emoji":"📖","done":{"2026-11-29":1,"2026-11-30":1},"notif":{"mode":"daily","dailyTime":"21:15"}},
      {"id":"h2","name":"Stuur iemand een lief bericht","icon":"heart","done":{"2026-11-30":1},"notif":{"mode":"window","winStart":"10:00","winEnd":"12:00"}},
      {"id":"h3","name":"Wandelen","done":{},"notif":{"mode":"flexible","pref":"afternoon"}},
      {"id":"h4","name":"Stretchen","done":{},"notif":{"mode":"off"}},
      {"id":"h5","name":"Oud handmatig","done":{},"notif":{"mode":"manual"}}]"""
    private val v1Notif = """{"version":1,"settings":{"enabled":true},"energy":{"2026-11-30":"high"},
      "log":{"2026-11-30":{"h1":{"status":"sent"}}},"sent":{"auto:x":1},"pause":{"active":false}}"""

    @Test fun migratie_v1_nietsGaatVerloren() {
        val (d, rep) = Json.migrateV1(v1Habits, v1Notif)
        assertEquals(5, rep.habits); assertEquals(3, rep.checks); assertTrue(rep.logDropped)
        val h1 = d.habit("h1")!!; assertTrue(h1.active); assertEquals("21:15", h1.time); assertEquals(ALL_DAYS, h1.days); assertEquals("📖", h1.legacyEmoji)
        assertEquals("10:00", d.habit("h2")!!.time); assertEquals("13:00", d.habit("h3")!!.time); assertNull(d.habit("h4")!!.time); assertNull(d.habit("h5")!!.time)
        // v3: niets samenvoegen. Zelfde naam als een standaardsuggestie = twee habits, en dat wordt gemeld
        val h2 = d.habit("h2")!!; assertNull(h2.key); assertEquals("Stuur iemand een lief bericht", h2.name("en"))
        assertTrue(d.duplicateNames().contains("Stuur iemand een lief bericht"))
        assertTrue(d.isChecked("h1", "2026-11-29")); assertTrue(d.isChecked("h2", "2026-11-30"))
        assertFalse("stemming vervallen (4.0)", Json.writeV2(d).getJSONObject("settings").has("energy"))
        assertEquals(listOf("h1", "h2", "h3", "h4", "h5"), d.todayHabits("2026-12-01").filter { it.id.startsWith("h") }.map { it.id }.sortedBy { it })
        // meldingen staan meteen goed: alle oude meldingstijden komen terug
        assertEquals(setOf("h1", "h2", "h3"), Planner.upcoming(d, at(DI, "00:00"), Z, 1).map { it.first }.toSet())   // maandag waren h1/h2 al afgevinkt
    }
    @Test fun migratie_pauzeOfAllesUit_wordtPauze() {
        assertTrue(Json.migrateV1(v1Habits, """{"version":1,"settings":{"enabled":false}}""").first.settings.paused)
        assertTrue(Json.migrateV1(v1Habits, """{"version":1,"pause":{"active":true,"resume":"ask"}}""").first.settings.paused)
        assertFalse(Json.migrateV1(v1Habits, v1Notif).first.settings.paused)
    }
    @Test fun exportImport_v2_volledig() {
        val d = db(); d.settings.lang = "en"
        val c = d.addCategory("Sport")!!; val h = d.createHabit("Rennen", "07:00", setOf(2, 4), c.id); d.setActive(h.id, true); d.toggleCheck(h.id, DI)
        val p = d.addPerson("Oma", listOf(Line("09:00", "Koffie"))); d.addHabitForPerson(p.id, "Breien", c.id)
        d.renameCategory(d.categories.first { it.key == "work" }.id, "Kantoor")
        val back = Json.parseImport(Json.exportText(d))!!
        assertEquals("en", back.settings.lang); assertEquals("Sport", back.categoryName(back.habit(h.id)!!.categoryId))
        assertEquals("07:00", back.habit(h.id)!!.time); assertEquals(setOf(2, 4), back.habit(h.id)!!.days); assertTrue(back.isChecked(h.id, DI))
        assertEquals("Oma", back.persons.first().name("nl")); assertEquals("Koffie", back.persons.first().lines("nl").single().text)
        assertEquals(1, back.persons.first().habitIds.size); assertEquals("Kantoor", back.categories.first { it.key == "work" }.name("en"))
        assertEquals(d.habits.size, back.habits.size)
    }
    @Test fun oudeExport_nogImporteerbaar_ookMetLogboek() {
        val oldExport = JSONObject().put("app", "gewoontes").put("versie", 1).put("habits", JSONArray(v1Habits)).put("log", JSONObject().put("x", 1)).toString()
        val d = Json.parseImport(oldExport)!!; assertEquals("21:15", d.habit("h1")!!.time); assertTrue(d.isChecked("h1", "2026-11-29"))
        assertNotNull(Json.parseImport(v1Habits)); assertNull(Json.parseImport("{\"iets\":1}")); assertNull(Json.parseImport("geen json"))
    }
    @Test fun maand_historieBlijftNaVerwijderen() {
        val d = db(); val h = d.createHabit("Lezen", null, ALL_DAYS, null); d.setActive(h.id, true)
        d.toggleCheck(h.id, "2026-12-01"); d.toggleCheck(h.id, "2026-12-03")
        d.deleteHabit(h.id)
        val row = d.month(LocalDate.parse("2026-12-01")).single { it.habitId == h.id }
        assertEquals("Lezen", row.name); assertEquals(setOf(1, 3), row.days)
    }

    /* ---------- 2.1: bibliotheek, sorteren vs. categoriseren, personen ---------- */

    @Test fun boekjesPlus_maaktZelfstandigeKopieInHabits_metAanbevolenTijden() {
        val d = db(); val darwin = d.persons.first { it.key == "darwin" }; val h = d.habit(darwin.habitIds.first())!!
        assertFalse("habits van bekende personen staan niet in Habits", h.inLibrary); assertTrue(d.library().none { it.id == h.id })
        assertEquals("aanbevolen", listOf("08:00"), h.times); assertEquals(ALL_DAYS, h.days)
        val c = HabitLinks.addToLibrary(d, h.id)!!
        assertNotEquals(h.id, c.id); assertTrue(c.inLibrary); assertFalse(h.inLibrary); assertFalse("niet in de planning", c.active)
        assertEquals("neemt dagen en tijden over", h.times, c.times); assertEquals(h.days, c.days); assertEquals(h.name("nl"), c.name("nl"))
        assertEquals("bovenaan Ongesorteerd", c.id, d.folderHabits(NEW_FOLDER).first().id); assertEquals(c.id, HabitLinks.libraryHabitOf(d, h.id)?.id)
        assertEquals("tweede keer: geen tweede kopie", c.id, HabitLinks.addToLibrary(d, h.id)!!.id)
        // wijzigen van de een raakt de ander niet
        d.editHabit(c.id, "Diep werk", listOf("09:30"), setOf(1), null, null)
        assertEquals(listOf("08:00"), h.times); assertEquals(h.name("nl"), STD_HABIT_BY_KEY[h.key]!!.name.nl)
        d.editHabit(h.id, "Blokken", listOf("07:00"), ALL_DAYS, null, null); assertEquals("Diep werk", c.name("nl")); assertEquals(listOf("09:30"), c.times)
        // verwijderen bij de persoon: de kopie blijft; verwijderen van de kopie: de persoon houdt zijn habit
        val r = d.deleteHabit(h.id)!!; assertNotNull(d.habit(c.id)); assertTrue(c.inLibrary); assertFalse(h.id in darwin.habitIds)
        d.undoDelete(r); assertTrue(h.id in darwin.habitIds)
        d.deleteHabit(c.id); assertNotNull(d.habit(h.id)); assertTrue(h.id in darwin.habitIds); assertNull(HabitLinks.libraryHabitOf(d, h.id))
    }
    @Test fun habitKiezenVanuitPersoon_eigenKopie_HabitsOnveranderd() {
        val d = db(); val darwin = d.persons.first { it.key == "darwin" }
        val inMap = d.library().first { it.folderId != NEW_FOLDER }; val lib = d.library().map { it.id }; val folder = inMap.folderId
        val k = HabitLinks.addToPerson(d, darwin.id, inMap.id)!!
        assertNotEquals(inMap.id, k.id); assertFalse(k.inLibrary); assertEquals(k.id, darwin.habitIds.last()); assertEquals(inMap.name("nl"), k.name("nl"))
        assertEquals("Habits verandert niet", lib, d.library().map { it.id }); assertEquals(folder, inMap.folderId)
        assertTrue(d.personHasName(darwin.id, inMap.name("nl")))
        d.deleteHabit(k.id); assertNotNull(d.habit(inMap.id))
    }
    @Test fun migratie49_gedeeldeHabitWordtTweeZelfstandigeHabits() {
        // 4.8: dezelfde habit bij een persoon én in Inspiratie (gedeeld object), in de planning en afgevinkt
        val d = db(); val darwin = d.persons.first { it.key == "darwin" }; val h = d.habit(darwin.habitIds.first())!!
        h.inLibrary = true; h.active = true; h.source = "person:${darwin.id}"; d.toggleCheck(h.id, DI)
        val eigen = HabitLinks.addToPerson(d, darwin.id, d.library().first().id)!!.also { it.inLibrary = true }      // ook een eigen habit gedeeld
        d.settings.personCopies = false; d.addMissingDefaults()
        assertTrue(d.settings.personCopies)
        assertTrue("Habits houdt de habit met planning en historie", h.inLibrary && h.active && d.isChecked(h.id, DI)); assertEquals("own", h.source)
        val pc = d.habit(darwin.habitIds.first())!!
        assertNotEquals(h.id, pc.id); assertFalse(pc.inLibrary); assertFalse(pc.active); assertEquals(pc.id, h.origin); assertEquals(h.name("nl"), pc.name("nl"))
        assertFalse(eigen.id in darwin.habitIds); assertEquals(2, darwin.habitIds.count { d.habit(it)?.inLibrary == false && d.habit(it)?.name("nl") in listOf(h.name("nl"), eigen.name("nl")) })
        // na opslaan en laden geen nieuwe koppeling met de persoon
        val back = Json.parseImport(Json.exportText(d))!!; val bd = back.persons.first { it.key == "darwin" }
        assertFalse(h.id in bd.habitIds); assertTrue(pc.id in bd.habitIds); assertTrue(back.settings.personCopies)
        // eenmalig: nog een keer laden splitst niets meer
        val n = back.habits.size; back.addMissingDefaults(); assertEquals(n, back.habits.size)
    }
    @Test fun aanbevolenTijden_bijBekendePersonen() {
        val d = db()
        fun of(person: String, key: String) = d.persons.first { it.key == person }.habitIds.map { d.habit(it)!! }.first { it.key == key }
        // 5.10: tijden uit 12-2026, dagen uit famous-days.json; p.dali.1 blijft zonder dagen (zoals in de webversie)
        assertTrue(of("beethoven", "p.beethoven.1").times.isEmpty()); assertEquals(ALL_DAYS, of("beethoven", "p.beethoven.1").days)
        assertEquals(listOf("05:00"), of("beethoven", "p.beethoven.4").times); assertEquals(ALL_DAYS, of("beethoven", "p.beethoven.4").days)
        assertEquals(setOf(7), of("vangogh", "p.vangogh.2").days); assertTrue(of("monet", "p.monet.3").times.isEmpty())
        assertEquals(ALL_DAYS, of("monet", "p.monet.1").days); assertTrue(of("monet", "p.monet.1").times.isEmpty())
        assertEquals(setOf(1), of("gandhi", "p.gandhi.3").days); assertEquals(setOf(6), of("babbage", "p.babbage.3").days)
        assertEquals(listOf("22:30"), of("kafka", "p.kafka.3").times); assertEquals(ALL_DAYS, of("kafka", "p.kafka.3").days)
        assertEquals(emptySet<Int>(), of("dali", "p.dali.1").days)
        assertEquals("middagrust bij Darwin", listOf("15:00"), of("darwin", "p.darwin.3").times); assertEquals(ALL_DAYS, of("darwin", "p.darwin.3").days)
        assertTrue("de powernap in Habits blijft zonder tijd", d.library().first { it.key == "s06" }.times.isEmpty())
        assertTrue(d.persons.filter { it.key != null }.all { p -> p.habitIds.all { d.habit(it)?.inLibrary == false } })
        // een al aangepaste habit krijgt bij de eenmalige stap geen aanbevolen tijden
        val oud = db(); val h = oud.habit(oud.persons.first { it.key == "kant" }.habitIds.first())!!; h.times = listOf("06:30"); oud.settings.personCopies = false; oud.addMissingDefaults()
        assertEquals(listOf("06:30"), h.times)
    }
    @Test fun opnieuwInspreken_vorigResultaatVerdwijnt() {
        assertEquals("", Speech.beforeRedictate("Wandelen", "", "Wandelen"))
        assertEquals("Elke dag", Speech.beforeRedictate("Elke dag wandelen", "Elke dag", "Elke dag wandelen"))
        assertEquals("zelf aangepast: blijft", "Wandelen in het bos", Speech.beforeRedictate("Wandelen in het bos", "", "Wandelen"))
        assertEquals("nog niets ingesproken", "Lezen", Speech.beforeRedictate("Lezen", null, null))
    }
    @Test fun daliEnKafka_metDagschemaEnHabits_powernap() {
        val d = db()
        for ((k, n) in listOf("dali" to 13, "kafka" to 3)) {
            val pr = d.persons.first { it.key == k }; assertEquals(n, pr.habitIds.size)
            assertTrue(pr.habitIds.all { d.habit(it)?.inLibrary == false })
        }
        // 12-2026: Dalí heeft geen betrouwbaar vast schema meer (geen dagschema met tijden); Kafka wel
        assertTrue(d.persons.first { it.key == "dali" }.lines("nl").isEmpty()); assertTrue(d.persons.first { it.key == "kafka" }.lines("nl").size >= 5)
        assertEquals("Salvador Dalí", d.persons.first { it.key == "dali" }.name("nl"))
        assertEquals("Doe een powernap", d.habits.first { it.key == "s06" }.name("nl"))
        // bestaande gebruikers krijgen ze er ook bij
        val oud = db(); oud.persons.removeAll { it.key in setOf("dali", "kafka") }; oud.addMissingDefaults()
        assertEquals(2, oud.persons.count { it.key in setOf("dali", "kafka") })
    }
    @Test fun bestaandeHabitKoppelen_wordtEigenKopie() {
        val d = db(); val h = d.createHabit("Wandelen", null, ALL_DAYS, null); val n = d.habits.size
        val a = d.persons[0]; val b = d.persons[1]
        assertTrue(d.linkHabit(a.id, h.id)); assertTrue(d.linkHabit(b.id, h.id))
        assertEquals("twee kopieën", n + 2, d.habits.size); assertFalse(h.id in a.habitIds)
        d.editHabit(h.id, "Wandelen", "07:00", ALL_DAYS, null); assertNull("niet gedeeld", d.habit(b.habitIds.last())!!.time)
    }
    @Test fun sorteren_binnenCategorie_raaktRestNiet() {
        val d = db(); val werk = d.categories.first { it.key == "work" }.id
        val before = d.section(werk).map { it.id }; val other = d.section(d.categories.first { it.key == "holiday" }.id).map { it.id }
        d.moveWithin(before, 0, 2)
        assertEquals(listOf(before[1], before[2], before[0]) + before.drop(3), d.section(werk).map { it.id })
        assertEquals(other, d.section(d.categories.first { it.key == "holiday" }.id).map { it.id })
        assertTrue(d.section(werk).all { it.categoryId == werk })                    // sorteren verandert de categorie niet
    }
    @Test fun categoriseren_naarAndereCategorie_komtOnderaan() {
        val d = db(); val werk = d.categories.first { it.key == "work" }.id
        val h = d.createHabit("Mediteren", null, ALL_DAYS, null); assertTrue(d.section(null).any { it.id == h.id })
        d.setHabitCategory(h.id, werk)
        assertEquals(werk, h.categoryId); assertEquals(h.id, d.section(werk).last().id); assertTrue(d.section(null).none { it.id == h.id })
    }
    @Test fun categorieenOrdenen_enVandaagPrioriteit() {
        val d = db(); val first = d.categories[0].id; d.moveCategory(0, 2); assertEquals(first, d.categories[2].id)
        val a = d.createHabit("A", null, ALL_DAYS, null); val b = d.createHabit("B", null, ALL_DAYS, null); val c = d.createHabit("C", "07:00", ALL_DAYS, null)
        listOf(a, b, c).forEach { d.setActive(it.id, true) }
        val untimed = d.todayHabits(DI).filter { it.time == null }.map { it.id }
        d.moveWithin(untimed, untimed.indexOf(a.id), untimed.indexOf(b.id))
        val after = d.todayHabits(DI); assertEquals(listOf(b.id, a.id, c.id), after.map { it.id }.filter { it in setOf(a.id, b.id, c.id) })
    }
    @Test fun persoonOpslaan_icoonDagschemaNieuweEnBestaandeHabits() {
        val d = db(); val bestaand = d.createHabit("Water drinken", null, ALL_DAYS, null); val n = d.habits.size
        val p = d.savePerson(null, "Oma", "🌻", listOf(Line("10:00", "Koffie"), Line("08:00", "Opstaan")), listOf(bestaand.id), listOf("Breien"))
        assertEquals("🌻", p.emoji()); assertEquals(listOf("08:00", "10:00"), p.lines("nl").map { it.time })
        assertEquals("kopie + nieuwe habit", n + 2, d.habits.size); assertEquals("Water drinken", d.habit(p.habitIds[0])!!.name("nl")); assertNotEquals(bestaand.id, p.habitIds[0])
        val breien = d.habit(p.habitIds[1])!!; assertFalse(breien.inLibrary); assertFalse(breien.active); assertNull(breien.categoryId)
        d.savePerson(p.id, "Oma Jo", "🌻", listOf(Line("09:00", "Thee")), listOf(breien.id), emptyList())
        assertEquals("Oma Jo", p.name("nl")); assertEquals(listOf(breien.id), p.habitIds); assertNotNull(d.habit(bestaand.id))   // ontkoppelen verwijdert niets
    }
    @Test fun data20_zonderInLibrary_wordtGoedIngelezen() {
        val d = db(); val json = Json.writeV2(d)
        val arr = json.getJSONArray("habits"); for (i in 0 until arr.length()) arr.getJSONObject(i).remove("inLibrary")
        // in 2.0 was een persoonshabit gepland: die moet in Inspiratie blijven
        (0 until arr.length()).map { arr.getJSONObject(it) }.first { it.optString("key") == "p.darwin.1" }.put("active", true)
        val back = Json.readV2(json)!!
        assertTrue(back.habits.first { it.key == "p.darwin.1" }.inLibrary); assertFalse(back.habits.first { it.key == "p.darwin.2" }.inLibrary)
        assertTrue(back.habits.first { it.key == "s03" }.inLibrary)
    }

    @Test fun rolVanPersoon_eigenRolBlijftInBeideTalen_standaardVertaaltMee() {
        val d = db(); val b = d.persons.first { it.key == "beethoven" }
        assertEquals("Composer, 1770–1827", b.about("en"))
        d.savePerson(b.id, b.name("nl"), null, b.lines("nl"), b.habitIds.toList(), emptyList(), "Componist en pianist")
        assertEquals("Componist en pianist", b.about("en"))
        d.savePerson(b.id, b.name("nl"), null, b.lines("nl"), b.habitIds.toList(), emptyList(), "Componist, 1770–1827")
        assertEquals("Composer, 1770–1827", b.about("en"))                     // terug naar standaard: vertaalt weer mee
        val oma = d.savePerson(null, "Oma", "🌻", emptyList(), emptyList(), emptyList(), "Breister"); assertEquals("Breister", oma.about("nl"))
    }

    /* ---------- v3: mappen, prioriteit, koppelingen ---------- */

    @Test fun mappen_losVanCategorieen() {
        val d = db(); val werk = d.categories.first { it.key == "work" }.id
        val h = d.createHabit("Mail", "08:00", ALL_DAYS, werk); val order = d.habits.map { it.id }
        assertNull(d.addFolder("nieuw toegevoegd")); assertNull(d.addFolder("Newly Added")); assertNull(d.addFolder("  "))
        val f = d.addFolder("Ochtend")!!; assertNull(d.addFolder("ochtend")); assertNotNull(d.addFolder("Werk"))   // mag als categorienaam: los systeem
        d.setHabitFolder(h.id, f.id)
        assertEquals(werk, h.categoryId); assertEquals(order, d.habits.map { it.id })                 // indelen: categorie en volgorde blijven
        d.editHabit(h.id, "Mail", "08:00", ALL_DAYS, d.categories.first { it.key == "leisure" }.id)
        assertEquals(f.id, h.folderId); assertEquals(order, d.habits.map { it.id })                   // categorie wijzigen: map en volgorde blijven
        assertTrue(d.renameFolder(f.id, "Ochtendroutine")); assertFalse(d.renameFolder(NEW_FOLDER, "x"))
        d.deleteFolder(f.id); assertNotNull(d.habit(h.id)); assertEquals(NEW_FOLDER, h.folderId)                     // map weg, habit blijft
        assertTrue(d.folders.any { it.system }); d.deleteFolder(NEW_FOLDER); assertTrue(d.folders.any { it.system })
    }
    @Test fun mappen_veelEnHerordenen_filterWerktMee() {
        val d = db(); val start = d.userFolders().size; repeat(40) { d.addFolder("Map $it") }
        assertEquals(start + 40, d.userFolders().size); assertEquals(NEW_FOLDER, d.folders.first().id)
        val first = d.userFolders()[0].id; d.moveFolder(0, 5); assertEquals(first, d.userFolders()[5].id); assertEquals(NEW_FOLDER, d.folders.first().id)
        val f = d.addFolder("Leeg")!!; val werk = d.categories.first { it.key == "work" }.id
        val a = d.createHabit("A", null, ALL_DAYS, werk); val b = d.createHabit("B", null, ALL_DAYS, null)
        d.setHabitFolder(a.id, f.id); d.setHabitFolder(b.id, f.id)
        assertEquals(2, d.folderHabits(f.id).size); assertEquals(listOf(a.id), d.folderHabits(f.id, werk).map { it.id })
        assertTrue(d.folderHabits(f.id, d.categories.first { it.key == "holiday" }.id).isEmpty())      // map blijft (met 0)
    }
    @Test fun vandaag_zonderTijdEenBlok_volgordeBewaard_gedeeldMetInspiratie() {
        val d = db(); val a = d.createHabit("A", null, ALL_DAYS, null); val b = d.createHabit("B", "18:00", ALL_DAYS, null)
        val c = d.createHabit("C", "07:00", ALL_DAYS, null); val e = d.createHabit("E", null, ALL_DAYS, null)
        listOf(a, b, c, e).forEach { d.setActive(it.id, true) }
        var parts = d.todayParts(DI)
        assertEquals(listOf(a.id, e.id), parts.untimed.map { it.habit.id }); assertEquals(listOf(c.id, b.id), parts.timed.map { it.habit.id })
        d.placeToday(a.id, beforeId = null, afterId = e.id)                                           // A na E
        parts = d.todayParts(DI); assertEquals(listOf(e.id, a.id), parts.untimed.map { it.habit.id })
        assertEquals("geldt voor alle dagen", listOf(e.id, a.id), d.todayParts(VR).untimed.map { it.habit.id })
        val back = Json.readV2(Json.writeV2(d))!!; assertEquals(listOf(e.id, a.id), back.todayParts(DI).untimed.map { it.habit.id })   // blijft na heropenen
        val before = d.habit(a.id)!!.let { listOf(it.times, it.days, it.categoryId, it.goal, it.active) }
        d.placeToday(a.id, beforeId = e.id, afterId = null)
        assertEquals("slepen verandert de habit zelf niet", before, d.habit(a.id)!!.let { listOf(it.times, it.days, it.categoryId, it.goal, it.active) })
        d.addTime(a.id, "12:00"); assertEquals(listOf("07:00", "12:00", "18:00"), d.todayParts(DI).timed.map { it.time })   // klokje met plus
    }
    @Test fun migratie_zonderTijdOnderAlsEenTijdErVoorStond() {
        val d = db(); val a = d.createHabit("A", null, ALL_DAYS, null); val c = d.createHabit("C", "07:00", ALL_DAYS, null); val e = d.createHabit("E", null, ALL_DAYS, null)
        listOf(a, c, e).forEach { d.setActive(it.id, true) }
        val json = Json.writeV2(d); json.getJSONObject("settings").remove("todayZones")
        val back = Json.readV2(json)!!.also { it.addMissingDefaults() }
        assertFalse(back.habit(a.id)!!.below); assertTrue(back.habit(e.id)!!.below)
    }
    @Test fun vandaag_drieTijden_drieRegels_zonderTijdErtussen() {
        val d = db(); val h = d.createHabit("Pil", null, ALL_DAYS, null); val u = d.createHabit("Zonder", null, ALL_DAYS, null); val k = d.createHabit("Koffie", "09:00", ALL_DAYS, null)
        d.editHabit(h.id, "Pil", listOf("20:00", "08:00", "13:00"), ALL_DAYS, null, "met water"); listOf(h, u, k).forEach { d.setActive(it.id, true) }
        assertEquals("met water", h.goal)
        var slots = d.todaySlots(DI); assertEquals(3, slots.count { it.habit.id == h.id })
        assertEquals(listOf(null, "08:00", "09:00", "13:00", "20:00"), slots.map { it.time })
        assertEquals(listOf("08:00", "09:00", "13:00", "20:00"), d.todayParts(DI).timed.map { it.time })
    }
    @Test fun dagritmes_nieuweHabitBijPersoon_koppelenMaaktKopie() {
        val d = db(); val p = d.persons[0]; val bestaand = d.createHabit("Lezen", null, ALL_DAYS, null)
        val nieuw = d.addHabitForPerson(p.id, "Brief schrijven", null)!!
        assertEquals(NEW_FOLDER, nieuw.folderId); assertFalse(nieuw.active)                          // bovenaan Ongesorteerd
        val voor = bestaand.folderId; d.linkHabit(p.id, bestaand.id); assertEquals("koppelen verplaatst hem niet", voor, bestaand.folderId); assertFalse(bestaand.active)
        assertFalse("4.9: de persoon krijgt een eigen kopie", bestaand.id in p.habitIds)
        // een getypte naam die al bij de persoon staat maakt geen dubbele habit
        val n = d.habits.size; d.savePerson(p.id, p.name("nl"), null, p.lines("nl"), p.habitIds.toList(), listOf("lezen")); assertEquals(n, d.habits.size)
        assertEquals(1, p.habitIds.count { d.habit(it)?.name("nl") == "Lezen" })
        assertNotNull(d.findByName("LEZEN"))
    }
    @Test fun habitVerwijderen_inHabitsOfBijPersoon_raaktDeAnderNiet_undoHerstelt() {
        val d = db(); val h = d.createHabit("Wandelen", null, ALL_DAYS, null); val a = d.persons[0]; val b = d.persons[1]
        d.linkHabit(a.id, h.id); d.linkHabit(b.id, h.id); val ka = a.habitIds.last(); val kb = b.habitIds.last()
        d.deleteHabit(h.id)!!; assertNotNull(d.habit(ka)); assertNotNull(d.habit(kb))                // 4.9: kopieën blijven
        val r = d.deleteHabit(ka)!!; assertFalse(ka in a.habitIds); assertTrue(kb in b.habitIds)
        d.undoDelete(r); assertTrue(ka in a.habitIds)
        d.deletePerson(a.id); assertNotNull(d.habit(kb))                                                  // persoon weg: rest blijft
    }
    @Test fun data22_zonderMappen_persoonsHabitsNaarNieuwToegevoegd_bronWordtKoppeling() {
        val d = db(); val p = d.persons[0]
        val h = d.addHabitForPerson(p.id, "Brief schrijven", null)!!; val own = d.createHabit("Eigen", null, ALL_DAYS, null)
        val json = Json.writeV2(d); json.remove("folders")
        val arr = json.getJSONArray("habits"); for (i in 0 until arr.length()) arr.getJSONObject(i).remove("folder")
        // oude export waarin de koppeling ontbreekt maar de bron wel een persoon is
        val pa = json.getJSONArray("persons"); for (i in 0 until pa.length()) pa.getJSONObject(i).put("habits", org.json.JSONArray())
        val back = Json.readV2(json)!!.also { it.addMissingDefaults() }                                // zoals bij laden
        assertEquals(NEW_FOLDER, back.habit(h.id)!!.folderId); assertEquals(NEW_FOLDER, back.habit(own.id)!!.folderId)
        assertTrue(h.id in back.person(p.id)!!.habitIds)
        assertEquals("", back.addPerson("Nieuw", emptyList()).emoji())                              // 4.4: geen icoon = smiley met plus
    }

    @Test fun startmappen_eenmalig_eigenHabitsErbuiten_vertalen() {
        val d = db(); val rust = d.folders.first { it.key == "rest" }
        assertTrue(d.folderHabits(rust.id).any { it.key == "s03" }); assertFalse(rust.expanded)
        assertEquals("Rest", rust.name("en")); assertNull(d.addFolder("rust")); assertNull(d.addFolder("Rest"))
        val own = d.createHabit("Eigen", null, ALL_DAYS, null); assertEquals(NEW_FOLDER, own.folderId)
        d.deleteFolder(rust.id); d.addMissingDefaults(); assertTrue("komt niet terug", d.folders.none { it.key == "rest" })
        assertEquals(NEW_FOLDER, d.habits.first { it.key == "s03" }.folderId)
    }

    /* ---------- 3.1 fase 1: doel, meerdere tijden, categorie-undo, oude data ---------- */

    @Test fun meerdereTijden_perTijdAfvinken_maandDeels() {
        val d = db(); val h = d.createHabit("Water", "08:00", ALL_DAYS, null); h.times = normTimes(listOf("20:00", "08:00", "12:00", "08:00")); d.setActive(h.id, true)
        assertEquals(listOf("08:00", "12:00", "20:00"), h.times)
        assertEquals(3, d.todaySlots(DI, ALL).count { it.habit.id == h.id })
        d.toggleCheck(h.id, DI, "12:00")
        assertTrue(d.isChecked(h.id, DI, "12:00")); assertFalse(d.isChecked(h.id, DI, "08:00"))
        var row = d.month(LocalDate.parse(DI)).single { it.habitId == h.id }
        assertTrue(1 in row.partial); assertFalse(1 in row.days)
        d.toggleCheck(h.id, DI, "08:00"); d.toggleCheck(h.id, DI, "20:00")
        row = d.month(LocalDate.parse(DI)).single { it.habitId == h.id }
        assertTrue(1 in row.days); assertFalse(1 in row.partial)
    }
    @Test fun doelEnTijden_blijvenBewaard_oudeTijdEnAfvinkingWordenEersteTijd() {
        val d = db(); val h = d.createHabit("Lezen", "21:00", ALL_DAYS, null); h.goal = "10 bladzijden"; h.times = listOf("07:00", "21:00")
        d.toggleCheck(h.id, DI, "21:00")
        val back = Json.parseImport(Json.exportText(d))!!
        assertEquals("10 bladzijden", back.habit(h.id)!!.goal); assertEquals(listOf("07:00", "21:00"), back.habit(h.id)!!.times)
        assertTrue(back.isChecked(h.id, DI, "21:00")); assertFalse(back.isChecked(h.id, DI, "07:00"))
        // oude data (3.0): één "time", afvinking zonder tijd → hoort bij die tijd
        val o = JSONObject(Json.exportText(d)); val hj = (0 until o.getJSONArray("habits").length()).map { o.getJSONArray("habits").getJSONObject(it) }.first { it.getString("id") == h.id }
        hj.remove("times"); hj.remove("goal"); hj.put("time", "21:00")
        val cs = o.getJSONArray("checks"); for (i in 0 until cs.length()) cs.getJSONObject(i).remove("time")
        val old = Json.parseImport(o.toString())!!
        assertEquals(listOf("21:00"), old.habit(h.id)!!.times); assertNull(old.habit(h.id)!!.goal); assertTrue(old.isChecked(h.id, DI))
    }
    @Test fun meldingen_perTijdstip() {
        val d = db(); val h = d.createHabit("Pil", "08:00", ALL_DAYS, null); h.times = listOf("08:00", "20:00"); d.setActive(h.id, true)
        val ups = Planner.upcoming(d, at(DI, "00:00"), Z, 1).map { it.second }
        assertTrue(at(DI, "08:00") in ups); assertTrue(at(DI, "20:00") in ups)
        d.toggleCheck(h.id, DI, "08:00")
        val ups2 = Planner.upcoming(d, at(DI, "00:00"), Z, 1).map { it.second }
        assertFalse(at(DI, "08:00") in ups2); assertTrue(at(DI, "20:00") in ups2)
    }
    @Test fun categorieVerwijderen_habitsNaarGeenCategorie_undoHerstelt() {
        val d = db(); val c = d.addCategory("Tuin")!!; val h = d.createHabit("Wieden", null, ALL_DAYS, c.id)
        val idx = d.categories.indexOf(c)
        val r = d.deleteCategory(c.id, null)!!
        assertNull(d.category(c.id)); assertNull(d.habit(h.id)!!.categoryId); assertNotNull(d.habit(h.id))
        d.undoDeleteCategory(r)
        assertEquals(idx, d.categories.indexOfFirst { it.id == c.id }); assertEquals(c.id, d.habit(h.id)!!.categoryId)
    }
    @Test fun weergave_standaardAutomatisch_wordtBewaard() {
        val d = db(); assertEquals("auto", d.settings.theme)
        d.settings.theme = "dark"; assertEquals("dark", Json.parseImport(Json.exportText(d))!!.settings.theme)
    }

    /* ---------- 3.2 fase 2: Spotlight-zoeker ---------- */

    @Test fun spotlight_score_beginNaam_dan_woordbegin_dan_ergens() {
        val items = listOf("1" to "Opruimen keuken", "2" to "Keuken opruimen", "3" to "Ontkeukenen", "4" to "Wandelen")
        assertEquals(listOf("2", "1", "3"), SpotSearch.rank(items, "keuken").map { it.id })
        assertEquals(setOf("1", "2"), SpotSearch.rank(items, "OPR keu").map { it.id }.toSet())          // woord voor woord, hoofdletterongevoelig
        assertTrue(SpotSearch.rank(items, "keuken opr").first().let { it.id == "2" && it.clear })
        assertTrue(SpotSearch.rank(items, "fiets").isEmpty())
        assertEquals("1", SpotSearch.rank(listOf("1" to "Crème brûlée maken"), "creme").single().id)       // accentongevoelig
        val hit = SpotSearch.match("x", "Water drinken", "drink")!!; assertEquals(listOf(6 until 11), hit.ranges)
        assertFalse(SpotSearch.match("x", "Ontkeukenen", "keuken")!!.clear)
        assertEquals(30, SpotSearch.rank((1..50).map { "$it" to "Habit $it" }, "habit").size)
    }
    @Test fun dagritmes_nieuweHabit_alleenBijPersoon_kopieBovenaanOngesorteerd() {
        val d = db(); val p = d.addPerson("Oma", emptyList())
        val eigen = d.createHabit("Eigen", null, ALL_DAYS, null); assertEquals(NEW_FOLDER, eigen.folderId)
        val h = d.addHabitForPerson(p.id, "Breien", null)!!
        assertTrue(h.id in p.habitIds); assertFalse(h.active); assertTrue("4.9: niet in Habits", d.folderHabits(NEW_FOLDER).none { it.id == h.id })
        val c = HabitLinks.addToLibrary(d, h.id)!!; assertEquals("kopie bovenaan Ongesorteerd", c.id, d.folderHabits(NEW_FOLDER).first().id)
    }

    /* ---------- 3.3 fase 3: mappen en habitlijst ---------- */

    @Test fun mappen_ongesorteerdAltijdBovenaan_nieuweHabitBovenaan_eruitHalenTerug() {
        val d = db(); val h = d.createInInspiration("Yoga", null, ALL_DAYS, null)
        assertEquals(NEW_FOLDER, h.folderId); assertEquals(h.id, d.folderHabits(NEW_FOLDER).first().id)
        val f = d.addFolder("Ochtend")!!; d.setHabitFolder(h.id, f.id); assertEquals(f.id, h.folderId)
        d.setHabitFolder(h.id, null); assertEquals("eruit halen = terug naar Ongesorteerd", NEW_FOLDER, h.folderId)
        d.moveFolder(0, d.userFolders().size - 1)
        val back = Json.readV2(Json.writeV2(d))!!
        assertEquals(NEW_FOLDER, back.folders.first().id); assertEquals(NEW_FOLDER, back.habit(h.id)!!.folderId)
        back.deleteFolder(NEW_FOLDER); assertEquals("niet te verwijderen", NEW_FOLDER, back.folders.first().id)
    }

    @Test fun migratie_overigeHabitsNaarOngesorteerd() {
        val d = db(); val own = d.createHabit("Eigen", null, ALL_DAYS, null)
        val json = Json.writeV2(d)
        val arr = json.getJSONArray("habits"); for (i in 0 until arr.length()) { val o = arr.getJSONObject(i); if (o.optString("id") == own.id) o.remove("folder") }
        val back = Json.readV2(json)!!.also { it.addMissingDefaults() }                                // zoals bij laden
        assertEquals(NEW_FOLDER, back.habit(own.id)!!.folderId); assertEquals(NEW_FOLDER, back.folders.first().id)
        assertTrue(back.habits.filter { it.inLibrary }.all { it.folderId != null })
    }

    /* ---------- 3.6 fase 5: afwerking ---------- */

    @Test fun geluid_uitTeZetten_blijftBewaard() {
        val d = db(); assertTrue("standaard aan", d.settings.sound)
        d.settings.sound = false; assertFalse(Json.readV2(Json.writeV2(d))!!.settings.sound)
    }

    @Test fun opslaanKnop_contrastMinstens45_inBeideThemas() {
        fun lum(c: androidx.compose.ui.graphics.Color) = c.luminance().toDouble()
        fun ratio(a: androidx.compose.ui.graphics.Color, b: androidx.compose.ui.graphics.Color): Double { val x = lum(a); val y = lum(b); return (maxOf(x, y) + .05) / (minOf(x, y) + .05) }
        for (p in listOf(LightPal, DarkPal)) {
            // 5.5: knoppen met witte tekst gebruiken het donkerdere blauw #55738A (wit op #7895AC haalt geen 4,5:1)
            assertTrue(ratio(p.onBtn, p.accBtn) >= 4.5); assertTrue(ratio(p.disabledFg, p.disabledBg) >= 4.5)
        }
    }

    /* ---------- 3.7: dagkeuze, startdatum, doel uit de standaardtekst ---------- */

    @Test fun dagkeuze_startdatum_afvinkenPerDag_afgevinktBlijftZichtbaar() {
        val d = db(); val h = d.createHabit("Lezen", "08:00", ALL_DAYS, null)
        d.setActive(h.id, true, DI); assertEquals(DI, h.startDate)
        assertTrue(d.todaySlots(MA).none { it.habit.id == h.id }); assertTrue(d.todaySlots(DI).any { it.habit.id == h.id })
        d.toggleCheck(h.id, WO); assertTrue(d.isChecked(h.id, WO)); assertFalse(d.isChecked(h.id, DI))
        d.setActive(h.id, false)
        assertEquals("afgevinkt blijft op die dag staan", listOf(h.id), d.todaySlots(WO).filter { it.habit.id == h.id }.map { it.habit.id })
        assertTrue(d.todaySlots(VR).none { it.habit.id == h.id })
        val back = Json.readV2(Json.writeV2(d))!!; assertEquals(DI, back.habit(h.id)!!.startDate)
    }

    @Test fun migratie_startdatumEersteAfvinking_standaardtekstWordtDoel_taalWisseltMee() {
        val d = db(); val h = d.createHabit("Lezen", null, ALL_DAYS, null); h.active = true; d.toggleCheck(h.id, DI)
        val s03 = d.habits.first { it.key == "s03" }; assertEquals(STD_HABIT_BY_KEY["s03"]!!.hint.nl, s03.goal)
        val json = Json.writeV2(d); json.getJSONObject("settings").remove("startDates"); json.getJSONObject("settings").remove("goalsFromHints")
        val arr = json.getJSONArray("habits"); for (i in 0 until arr.length()) arr.getJSONObject(i).remove("goal")
        val back = Json.readV2(json)!!.also { it.addMissingDefaults() }
        assertEquals(DI, back.habit(h.id)!!.startDate); assertEquals(STD_HABIT_BY_KEY["s03"]!!.hint.nl, back.habit(s03.id)!!.goal)
        val w01 = back.habits.first { it.key == "w01" }; w01.goal = "Eigen doel"
        back.setLang("en"); assertEquals(I18n.table("en")["c_a_few_pages_on_the_sofa"], back.habit(s03.id)!!.goal); assertEquals("Eigen doel", w01.goal)
    }

    @Test fun dagLabel_vandaagGisterenMorgen_kortMetJaar() {
        assertEquals("Vandaag", Days.label(WO, WO, "nl")); assertEquals("Gisteren", Days.label(DI, WO, "nl")); assertEquals("Morgen", Days.label("2026-12-03", WO, "nl"))
        assertEquals("ma 30 nov", Days.label(MA, WO, "nl")); assertEquals("di 2 dec 2025", Days.label("2025-12-02", WO, "nl"))
        assertEquals("Mon 30 Nov", Days.label(MA, WO, "en")); assertEquals("30 november", Days.long(MA, WO, "nl"))
    }

    /* ---------- 3.9: uitstellen verschuift de tijd in Te doen ---------- */

    @Test fun uitstellen_tijdTijdelijkVerschoven_meldingKomt_volgendeDagWeerNormaal() {
        val (d, h) = planDb(); val rt = Runtime(cursor = at(MA, "07:00"))
        Planner.due(d, rt, at(MA, "08:00"), Z)
        Planner.snooze(rt, h.id, at(MA, "08:30"), "08:00", Z, MA)
        assertEquals("08:30", Planner.shownTime(rt, MA, h.id, "08:00")); assertEquals("08:00", Planner.shownTime(rt, WO, h.id, "08:00"))
        val back = Json.readRuntime(Json.writeRuntime(rt).toString()); assertEquals("08:30", Planner.shownTime(back, MA, h.id, "08:00"))
        assertEquals(at(MA, "08:30"), Planner.nextAt(d, rt, at(MA, "08:01"), Z))
        val due = Planner.due(d, rt, at(MA, "08:32"), Z); assertEquals("snooze", due.single().kind); assertEquals("08:00", due.single().time)
        assertEquals("blijft verschoven die dag", "08:30", Planner.shownTime(rt, MA, h.id, "08:00"))
        Planner.due(d, rt, at(WO, "07:00"), Z); assertEquals("08:00", Planner.shownTime(rt, MA, h.id, "08:00"))
    }

    @Test fun persoon_geenIcoon_bewaard() {
        val d = db(); val p = d.persons.first { it.key == "darwin" }
        d.setPersonEmoji(p.id, null); assertEquals("", p.emoji())
        assertEquals("", Json.readV2(Json.writeV2(d))!!.person(p.id)!!.emoji())
        d.setPersonEmoji(p.id, "🐢"); assertNull(p.customEmoji); assertEquals("🐢", p.emoji())
    }

    /* ---------- 4.0: Taken / To-do's ---------- */

    @Test fun taken_validatie_geenLeeg_geenDubbel_maxLengte_netjes() {
        val d = db()
        assertNull(d.addTask("   ", DI)); assertEquals("empty", d.taskProblem(" \n "))
        val t1 = d.addTask("  Boodschappen\n doen  ", DI)!!; assertEquals("Boodschappen doen", t1.text)       // getrimd, geen regeleinde
        assertEquals("dup", d.taskProblem("boodschappen DOEN")); assertNull(d.addTask("Boodschappen doen", DI))
        assertEquals("long", d.taskProblem("x".repeat(TASK_MAX + 1))); assertNotNull(d.addTask("x".repeat(TASK_MAX), DI))
        assertNull("zelfde tekst bij bewerken van dezelfde taak mag", d.taskProblem("Boodschappen doen", t1.id))
        assertTrue(d.editTask(t1.id, "Brood halen")); assertEquals("Brood halen", d.task(t1.id)!!.text)
        assertFalse(d.editTask(t1.id, "  ")); assertEquals("Brood halen", d.task(t1.id)!!.text)
    }
    @Test fun taken_afvinken_verwijderen_ongedaan_slepen() {
        val d = db(); val a = d.addTask("A", DI)!!; val b = d.addTask("B", DI)!!; val c = d.addTask("C", DI)!!
        assertTrue(d.toggleTask(b.id)); assertTrue(d.task(b.id)!!.done); assertFalse(d.toggleTask(b.id))
        d.moveTask(a.id, 2); assertEquals(listOf("B", "C", "A"), d.activeTasks().map { it.text })
        d.moveTask(a.id, 0); assertEquals(listOf("A", "B", "C"), d.activeTasks().map { it.text })
        d.moveTask(c.id, 1); assertEquals(listOf("A", "C", "B"), d.activeTasks().map { it.text })
        val r = d.deleteTask(c.id)!!; assertEquals(listOf("A", "B"), d.activeTasks().map { it.text })
        d.undoDeleteTask(r); assertEquals(listOf("A", "C", "B"), d.activeTasks().map { it.text })
        assertTrue("habits ongemoeid", d.habits.none { it.active })
    }
    @Test fun taken_nieuweDag_openRolltDoor_afgevinktBlijftOpZijnDag_idempotent_geenKopieen() {
        val d = db(); val a = d.addTask("Gedaan op maandag", MA)!!; d.toggleTask(a.id, MA); val b = d.addTask("Open op maandag", MA, "09:30")!!
        val c = d.addTask("Dinsdag", DI)!!
        assertEquals(0, d.rollTasks(MA))                                        // zelfde dag: niets
        assertEquals(1, d.rollTasks(DI)); assertEquals(DI, d.task(b.id)!!.day); assertEquals("09:30", d.task(b.id)!!.dueTime)   // tijd blijft
        assertEquals(MA, d.task(a.id)!!.day); assertTrue(d.task(a.id)!!.done)  // afgevinkt blijft op zijn dag (Gedaan van maandag)
        assertEquals(0, d.rollTasks(DI))                                        // nog een keer: niets (idempotent)
        assertEquals(2, d.rollTasks(VR))                                        // app drie dagen dicht: alles van eerder in één keer
        assertEquals(VR, d.task(b.id)!!.day); assertEquals(VR, d.task(c.id)!!.day); assertEquals(3, d.tasks.size)
        assertTrue("geen archief meer", d.tasks.all { it.active })
    }
    @Test fun taken_afronden_telt_afrondingen_enVolgordeInGedaan() {
        val d = db(); val a = d.addTask("Bellen", MA)!!; val b = d.addTask("Mailen", MA)!!
        d.toggleTask(a.id, MA); assertEquals(listOf(MA), d.task(a.id)!!.completions); assertEquals(listOf(a.id), d.completedOn(MA).map { it.id })
        d.toggleTask(b.id, MA); assertEquals(listOf(doneKeyTask(a.id), doneKeyTask(b.id)), d.doneOrder[MA])     // to-do's sluiten onderaan Gedaan aan
        d.toggleTask(a.id, MA); assertTrue(d.task(a.id)!!.completions.isEmpty()); assertEquals(listOf(doneKeyTask(b.id)), d.doneOrder[MA])
    }
    @Test fun taken_terugzetten_wordtVandaag_zonderTijd_eerdereAfrondingenBlijven() {
        val d = db(); val a = d.addTask("Oud", MA, "18:45")!!; d.toggleTask(a.id, MA); val n = d.addTask("Nieuw", DI)!!
        d.rollTasks(DI); assertEquals(MA, a.day)
        assertTrue(d.reopenTask(a.id, DI))
        assertEquals(listOf(n.id, a.id), d.activeTasks().map { it.id })
        assertSame(a, d.task(a.id)); assertFalse(a.done); assertEquals(DI, a.day); assertNull(a.dueTime); assertEquals(listOf(MA), a.completions)
        d.toggleTask(a.id, DI); assertEquals(listOf(MA, DI), a.completions)           // een tweede afronding op een andere dag
        d.reopenTask(a.id, DI); assertEquals(listOf(MA), a.completions)               // terugzetten haalt alleen die van vandaag weg
        assertEquals(2, d.tasks.size)
    }
    @Test fun taken_opslaan_enInklapstanden_blokvolgorde_blijvenBewaard() {
        val d = db(); val a = d.addTask("Bellen", MA)!!; d.toggleTask(a.id, MA); d.rollTasks(DI); d.addTask("Mail", DI)
        d.settings.tasksOpen = false; d.setBlocks(listOf("tasks", "untimed", "timed"))
        val json = Json.writeV2(d)
        json.getJSONArray("tasks").put(org.json.JSONObject().put("id", "kapot").put("text", "").put("day", DI))      // ongeldig: wordt overgeslagen
        val back = Json.readV2(json)!!.also { it.addMissingDefaults() }
        assertEquals(listOf("Bellen", "Mail"), back.activeTasks().map { it.text })
        assertTrue(back.task(a.id)!!.done); assertEquals(listOf(MA), back.task(a.id)!!.completions); assertFalse(back.settings.tasksOpen)
        assertEquals(listOf("tasks", "untimed", "timed", "done"), back.settings.blocks)
        val fresh = db(); assertTrue(fresh.settings.tasksOpen); assertEquals(BLOCKS, fresh.settings.blocks)
    }
    @Test fun taken_gearchiveerdeUitOudereExport_verdwijnenBijHetLaden() {
        val d = db(); d.addTask("Blijft", DI)
        val json = Json.writeV2(d)
        json.getJSONArray("tasks").put(org.json.JSONObject().put("id", "t_oud").put("text", "Oud archief").put("done", true).put("status", "archived").put("day", MA).put("seq", 3))
        val back = Json.readV2(json)!!
        assertEquals(listOf("Blijft"), back.tasks.map { it.text })
    }
    @Test fun blokken_slepen_onzichtbareBlokkenHoudenPlek_migratieUitBovenOnder() {
        val d = db()
        d.moveBlocks(listOf("tasks", "timed", "untimed")); assertEquals(listOf("tasks", "timed", "untimed", "done"), d.settings.blocks)
        d.moveBlocks(listOf("untimed", "timed"))                                // Taken niet zichtbaar (andere dag): blijft vooraan
        assertEquals(listOf("tasks", "untimed", "timed", "done"), d.settings.blocks)
        // oude data: habits zonder tijd stonden vooral boven het kader -> blok zonder tijd bovenaan
        val o = db(); val a = o.createHabit("A", null, ALL_DAYS, null); val c = o.createHabit("C", "07:00", ALL_DAYS, null); listOf(a, c).forEach { o.setActive(it.id, true) }
        val json = Json.writeV2(o); json.getJSONObject("settings").remove("blocksSeeded"); json.getJSONObject("settings").remove("blocks")
        assertEquals(listOf("untimed", "timed", "tasks", "done"), Json.readV2(json)!!.also { it.addMissingDefaults() }.settings.blocks)
        a.below = true; val json2 = Json.writeV2(o); json2.getJSONObject("settings").remove("blocksSeeded"); json2.getJSONObject("settings").remove("blocks")
        assertEquals(listOf("timed", "untimed", "tasks", "done"), Json.readV2(json2)!!.also { it.addMissingDefaults() }.settings.blocks)
    }

    /* ---------- 4.0: meldingen ---------- */

    @Test fun annuleer_restVanVandaagVoorDezeHabit_morgenNormaal_standaardtijdOngewijzigd() {
        val d = db(); val h = d.createHabit("Water", "08:00", ALL_DAYS, null); d.editHabit(h.id, "Water", listOf("08:00", "12:00", "16:00"), ALL_DAYS, null, null); d.setActive(h.id, true)
        val o = d.createHabit("Ander", "13:00", ALL_DAYS, null); d.setActive(o.id, true)
        val rt = Runtime(cursor = at(DI, "07:00"))
        assertEquals(1, Planner.due(d, rt, at(DI, "08:01"), Z).size)
        Planner.snooze(rt, h.id, at(DI, "09:01"), "08:00", Z, DI)
        Planner.cancelDay(rt, h.id, DI)
        assertTrue("geen uitgestelde meer", rt.snoozes.isEmpty())
        assertEquals("de andere habit gaat gewoon door", at(DI, "13:00"), Planner.nextAt(d, rt, at(DI, "08:02"), Z))
        assertTrue(Planner.due(d, rt, at(DI, "12:01"), Z).isEmpty())
        assertEquals(listOf(o.id), Planner.due(d, rt, at(DI, "13:01"), Z).map { it.habitId })
        assertTrue(Planner.due(d, rt, at(DI, "16:01"), Z).isEmpty())
        assertEquals("morgen weer volgens de planning", h.id, Planner.due(d, rt, at(WO, "08:01"), Z).single().habitId)
        assertEquals(listOf("08:00", "12:00", "16:00"), d.habit(h.id)!!.times)
        val back = Json.readRuntime(Json.writeRuntime(Runtime().apply { cancelled += cancelKey(DI, h.id) }).toString()); assertTrue(cancelKey(DI, h.id) in back.cancelled)
    }
    @Test fun overEenUur_eenmaligZestigMinuten_tijdInInspiratieBlijft() {
        assertEquals(60 * MIN, SNOOZE)
        val (d, h) = planDb(); val rt = Runtime(cursor = at(MA, "07:00"))
        Planner.due(d, rt, at(MA, "08:00"), Z); Planner.snooze(rt, h.id, at(MA, "08:00") + SNOOZE, "08:00", Z, MA)
        assertEquals("09:00", Planner.shownTime(rt, MA, h.id, "08:00")); assertEquals(listOf("08:00"), h.times)
        assertEquals("snooze", Planner.due(d, rt, at(MA, "09:01"), Z).single().kind)
    }

    /* ---------- 4.3 ---------- */

    @Test fun mapkleur_alleenPastel_bewaard_habitVolgtMap_ookOngesorteerd() {
        val d = db(); val f = d.addFolder("Ochtend")!!; val h = d.createHabit("Lezen", null, ALL_DAYS, null); d.setHabitFolder(h.id, f.id)
        d.setFolderColor(f.id, "d3ecd9"); assertEquals("D3ECD9", f.color); assertEquals("D3ECD9", d.habitColor(h))
        d.setFolderColor(f.id, "FF0000"); assertNull("geen felle kleur", f.color)
        // 31 dec (Techpainter): ook Ongesorteerd heeft een kleur (bewaard, en de habits erin volgen hem); daarna weer zonder
        d.setFolderColor(NEW_FOLDER, PASTELS[0]); assertEquals(PASTELS[0], d.folder(NEW_FOLDER)!!.color)
        assertEquals(PASTELS[0], Json.readV2(Json.writeV2(d))!!.folder(NEW_FOLDER)!!.color)
        d.setFolderColor(NEW_FOLDER, null); assertNull(d.folder(NEW_FOLDER)!!.color)
        d.setFolderColor(f.id, PASTELS[2]); val back = Json.readV2(Json.writeV2(d))!!
        assertEquals(PASTELS[2], back.folder(f.id)!!.color); assertEquals(PASTELS[2], back.habitColor(back.habit(h.id)!!))
        d.setHabitFolder(h.id, null); assertNull("uit de map = geen kleur", d.habitColor(h))
    }
    @Test fun pastels_negentien_duidelijkVerschillend_ookInDonker_leesbaar() {
        assertEquals(19, PASTELS.size); assertEquals(19, PASTELS.toSet().size)
        // 5.11 (gelijk aan web): frissere tinten; de oude blijven geldig en worden frisser getoond
        assertEquals("regenboogvolgorde", listOf("FFCBC0", "FFD9B8", "ECDDCF", "F8E6BC", "FFF0A8", "DCEBC4", "E4F7A8", "D6F2BC", "C6F2D5", "B9EDDC",
            "BDF2EA", "C4E4FF", "C9D4FF", "D9CEFF", "DAD6EE", "E6D3FF", "FAD2F0", "FFD3DF", "E6E3DE"), PASTELS)
        assertEquals(19, OLD_PASTELS.size); assertTrue(OLD_PASTELS.all { validPastel(it) && freshHex(it) in PASTELS })
        fun rl(c: androidx.compose.ui.graphics.Color): Double {
            fun ch(v: Float) = if (v <= 0.03928f) v / 12.92 else Math.pow((v + 0.055) / 1.055, 2.4)
            return 0.2126 * ch(c.red) + 0.7152 * ch(c.green) + 0.0722 * ch(c.blue)
        }
        fun contrast(a: androidx.compose.ui.graphics.Color, b: androidx.compose.ui.graphics.Color) = (maxOf(rl(a), rl(b)) + 0.05) / (minOf(rl(a), rl(b)) + 0.05)
        fun dist(a: androidx.compose.ui.graphics.Color, b: androidx.compose.ui.graphics.Color) = Math.sqrt(Math.pow((a.red - b.red).toDouble(), 2.0) + Math.pow((a.green - b.green).toDouble(), 2.0) + Math.pow((a.blue - b.blue).toDouble(), 2.0))
        for (pal in listOf(LightPal, DarkPal)) {
            val cs = PASTELS.map { pastel(it, pal)!! }
            cs.forEach { assertTrue("tekst leesbaar (${pal.dark})", contrast(it, pal.ink) >= 4.5) }
            cs.forEach { assertTrue("anders dan het gewone kaartvlak (${pal.dark})", dist(it, pal.surface) >= 0.08) }
            val minPair = cs.indices.flatMap { i -> (i + 1 until cs.size).map { j -> dist(cs[i], cs[j]) } }.min()
            println("pal dark=${pal.dark} kleinste verschil=$minPair")
            assertTrue("tinten onderling te onderscheiden (${pal.dark}: $minPair)", minPair >= 0.03)
        }
        // donker: niet bijna gelijk aan de achtergrond (oude versie: 30% mengsel)
        assertTrue(PASTELS.all { dist(pastel(it, DarkPal)!!, DarkPal.surface) >= 0.15 })
    }
    @Test fun nieuwePersoon_geenIcoon_smileyMetPlus() { assertEquals("", db().addPerson("Oma", emptyList()).emoji()) }
    @Test fun instellingen_groepenEnRegenboog_bewaard_standaardOpen() {
        val d = db(); assertTrue(d.settings.timedOpen && d.settings.untimedOpen); assertFalse(d.settings.rainbow)
        d.settings.timedOpen = false; d.settings.rainbow = true
        val back = Json.readV2(Json.writeV2(d))!!; assertFalse(back.settings.timedOpen); assertTrue(back.settings.untimedOpen); assertTrue(back.settings.rainbow)
    }
    @Test fun personenZoeken_naamEnOmschrijving_zonderAccenten() {
        val d = db(); val darwin = d.persons.first { it.key == "darwin" }
        assertTrue(personMatches(darwin, "DARW", "nl")); assertTrue(personMatches(darwin, "", "nl")); assertFalse(personMatches(darwin, "xyzzy", "nl"))
        val pr = d.addPerson("Renée Été", emptyList()); assertTrue(personMatches(pr, "renee", "nl"))
    }

    /* ---------- 4.0: spraakherkenning ---------- */

    @Test fun spraak_tekstWordtToegevoegd_nooitVervangen_maxLengte() {
        assertEquals("Boodschappen doen", Speech.append("", "boodschappen doen", 60))
        assertEquals("Brood en melk halen", Speech.append("Brood en ", " melk   halen ", 60))
        assertEquals("Brood", Speech.append("Brood", "   ", 60))
        assertEquals("punt na inspreken weg", "Boodschappen doen", Speech.append("", "boodschappen doen.", 60))
        assertEquals("Brood en melk", Speech.append("Brood en", "melk. ", 60))
        assertEquals("Brood", Speech.append("Brood", ".", 60))
        assertEquals(10, Speech.append("Een lange", "tekst die te lang is", 10).length)
        assertEquals("nl-NL", Speech.tag("nl")); assertEquals("en-GB", Speech.tag("en"))
        assertNull(Speech.message(Speech.Outcome.Cancelled, "nl")); assertNotNull(Speech.message(Speech.Outcome.NoMatch, "nl"))
        assertTrue(Speech.unavailable("nl").contains("niet beschikbaar"))
    }

    @Test fun achternaam_sorteersleutel() {
        assertEquals("Einstein Albert", surnameKey("Albert Einstein"))
        assertEquals("Gogh Vincent", surnameKey("Vincent van Gogh"))
        assertEquals("Vinci Leonardo", surnameKey("Leonardo da Vinci"))
        assertEquals("King Martin Luther", surnameKey("Martin Luther King Jr."))
        assertEquals("Oma", surnameKey("Oma")); assertEquals("Socrates", surnameKey("  Socrates "))
    }

    /* ---------- 5.5: migratie van een gevulde 5.4-dataset ---------- */

    /** Maakt de gegevens zoals 5.4 ze opsloeg: "picked" en "libraryId", Icoongrootte/Tekstgrootte, zonder 5.5-velden. */
    private fun as54(d: Db, picked: Map<String, String>, dayText: String): JSONObject {
        val o = Json.writeV2(d)
        val hs = o.getJSONArray("habits")
        for (k in 0 until hs.length()) hs.getJSONObject(k).let { h -> picked[h.getString("id")]?.let { h.put("picked", it); h.remove("libraryId") } }
        o.getJSONObject("settings").apply {
            listOf("dayView", "dayFont", "introOpens", "monthOrder", "migrated55").forEach { remove(it) }
            put("iconSize", "small"); put("dayText", dayText)
        }
        return o
    }

    @Test fun migratie54_koppelingenOpId_nietsVerloren_idempotent() {
        val d = db()
        val oma = d.addPerson("Oma", emptyList())
        // 1) gekozen uit Habits in 5.4 (bron "picked") → in 5.5 meteen het vinkje
        val lezen = d.createHabit("Lezen", null, ALL_DAYS, null)
        val pLezen = HabitLinks.addToPerson(d, oma.id, lezen.id)!!
        // 2) met de boekjesknop naar Habits gezet (kopie met origin) → gekoppeld
        val blok = d.habits.first { it.key == "p.darwin.1" }; val kopie = HabitLinks.addToLibrary(d, blok.id)!!
        // 3) twee gelijknamige habits in Habits; een eigen habit bij Oma met dezelfde naam maar zonder koppeling → niet koppelen
        d.createHabit("Breien", null, ALL_DAYS, null); d.createHabit("Breien", null, setOf(1), null)
        val pBreien = d.addHabitForPerson(oma.id, "Breien", null)!!
        // 4) een habit in een map, voortgang, verwijderde standaardpersoon, gewijzigde standaardhabit
        val f = d.addFolder("Buiten")!!; d.setHabitFolder(lezen.id, f.id); d.toggleCheck(lezen.id, "2026-11-30")
        d.deletePerson(d.persons.first { it.key == "kant" }.id)
        blok.customName = "Mijn blokken"
        // 5) iconen: een oud 5.4-icoon (dubbel) en een zelf gekozen icoon
        val oudKey = OLD_ICONS_54.keys.first { k -> d.habits.any { it.key == k } }
        val oud = d.habits.first { it.key == oudKey }; oud.icon = OLD_ICONS_54[oudKey]
        val eigenKey = OLD_ICONS_54.keys.last { k -> k != oudKey && d.habits.any { it.key == k } }
        val eigen = d.habits.first { it.key == eigenKey }; eigen.icon = "🦄"
        val nHabits = d.habits.size; val nPersons = d.persons.size
        val json54 = as54(d, mapOf(pLezen.id to lezen.id), "small")

        val m = Json.readV2(json54)!!; m.addMissingDefaults()
        assertEquals("niets verloren", nHabits, m.habits.size); assertEquals(nPersons, m.persons.size)
        assertEquals(lezen.id, HabitLinks.libraryHabitOf(m, pLezen.id)!!.id)
        assertEquals(kopie.id, HabitLinks.libraryHabitOf(m, blok.id)!!.id)
        assertNull("gelijke naam is geen koppeling", HabitLinks.libraryHabitOf(m, pBreien.id))
        assertEquals(HabitLinks.LibraryStatus.NOT_IN_LIBRARY, HabitLinks.getLibraryStatus(m, pBreien.id))
        assertEquals(f.id, m.habit(lezen.id)!!.folderId); assertTrue(m.isChecked(lezen.id, "2026-11-30"))
        assertNull(m.persons.firstOrNull { it.key == "kant" }); assertEquals("Mijn blokken", m.habit(blok.id)!!.name("nl"))
        assertEquals("oud 5.4-icoon wordt het nieuwe", STD_HABIT_BY_KEY[oudKey]!!.emoji, m.habit(oud.id)!!.icon)
        assertEquals("zelf gekozen icoon blijft", "🦄", m.habit(eigen.id)!!.icon)
        assertEquals("Tekstgrootte Klein → Compact", "compact", m.settings.dayView); assertEquals("30 dec (Techpainter): zonder keuze het handschrift", "hand", m.settings.dayFont)
        assertEquals("bestaande gebruiker: geen uitleg", Db.INTRO_OPENS, m.settings.introOpens)
        assertTrue(m.habits.all { it.pickedFrom == null })
        // idempotent: nogmaals laden en migreren verandert niets
        val once = Json.writeV2(m).toString()
        m.settings.migrated55 = false; m.addMissingDefaults(); assertEquals(once, Json.writeV2(m).toString())
        val again = Json.readV2(JSONObject(once))!!; again.addMissingDefaults(); assertEquals(once, Json.writeV2(again).toString())
        // Tekstgrootte Groot in 5.4 → Groot
        assertEquals("large", Json.readV2(as54(d, emptyMap(), "large"))!!.settings.dayView)
    }

    @Test fun standaardhabits_hebbenElkEenEigenIcoon() {
        val icons = STD_HABITS.map { it.emoji }
        assertTrue(icons.all { it.isNotBlank() })
        assertEquals("geen dubbele iconen: ${icons.groupBy { it }.filter { it.value.size > 1 }.keys}", icons.size, icons.toSet().size)
        assertTrue(OLD_ICONS_54.keys.all { it in STD_HABIT_BY_KEY }); assertTrue(OLD_ICONS_54.all { (k, v) -> STD_HABIT_BY_KEY[k]!!.emoji != v })
        val d = db(); assertTrue(d.habits.filter { it.key in STD_HABIT_BY_KEY }.all { it.icon == STD_HABIT_BY_KEY[it.key]!!.emoji })
    }

    @Test fun personen55_achternaamSortKey_vastVoorBekendePersonen_heuristiekVoorEigen() {
        assertEquals(STD_PEOPLE.map { it.key }.toSet(), STD_SORT_KEYS.keys)
        val d = db(); d.settings.personSort = "az"
        d.addPerson("Jan de Vries", emptyList()); d.addPerson("Plato", emptyList()); d.addPerson("Martin Luther King Jr.", emptyList()); d.addPerson("oma", emptyList())
        val names = d.sortedPersons().map { it.name("nl") }
        fun at(n: String) = names.indexOf(n)
        assertTrue("van Gogh bij de G", at("Mahatma Gandhi") < at("Vincent van Gogh") && at("Vincent van Gogh") < at("Franz Kafka"))
        assertTrue("da Vinci bij de V, vóór de Vries", at("Leonardo da Vinci") < at("Jan de Vries") && at("Nikola Tesla") < at("Leonardo da Vinci"))
        assertTrue("King bij de K, na Kant en Kafka", at("Franz Kafka") < at("Martin Luther King Jr.") && at("Immanuel Kant") < at("Martin Luther King Jr."))
        assertTrue("één naam blijft zichzelf; hoofdletters tellen niet", at("oma") < at("Plato") && at("Claude Monet") < at("oma"))
        assertEquals("Dalí: accenten tellen niet mee", at("Roald Dahl") + 1, at("Salvador Dalí"))
        // een eigen naam bij een bekend persoon: de heuristiek, niet de vaste sleutel
        d.persons.first { it.key == "einstein" }.customName = "Albert Zweistein"
        assertEquals("Albert Zweistein", d.sortedPersons().last { it.name("nl").startsWith("Albert") }.name("nl")); assertEquals("Zweistein Albert", d.persons.first { it.key == "einstein" }.sortKey("nl"))
    }

    /* ---------- 5.6: tijden en middernacht ---------- */

    @Test fun tijden56_voorstelNooitDubbel_twintigTijdenKunnen() {
        val l = mutableListOf("15:00")
        repeat(24) { l += suggestNextTime(l)!!; assertEquals(l.distinct(), l) }
        assertEquals(25, normTimes(l).size)
        assertNull(suggestNextTime(emptyList()))
        assertEquals("21:30", suggestNextTime(listOf("20:30")))
        assertEquals("00:00", suggestNextTime(listOf("23:30")))       // voorbij middernacht: het eerstvolgende vrije hele uur
    }
    @Test fun middernacht56_eenRegel() {
        assertTrue(nightCarry("23:00", "00:30")); assertTrue(nightCarry("09:00", "03:59"))
        assertFalse(nightCarry("09:00", "04:00")); assertFalse(nightCarry("02:00", "03:00")); assertFalse(nightCarry("23:00", "23:30"))
        assertEquals(at(DI, "00:30"), slotEpoch(MA, "23:00", "00:30", Z)); assertEquals(at(MA, "22:00"), slotEpoch(MA, "23:00", "22:00", Z))
    }
    private fun nightDb(): Pair<Db, Habit> { val d = db(); val h = d.createHabit("Avond", "23:00", ALL_DAYS, null); d.setActive(h.id, true); return d to h }
    @Test fun middernacht56_tijdInDag_naarDeVolgendeDag() {
        val (d, h) = nightDb()
        d.setDayTime(MA, h.id, "23:00", "00:30")
        assertFalse(d.todaySlots(MA).any { it.habit.id == h.id })                   // niet meer op maandag
        val di = d.todaySlots(DI).filter { it.habit.id == h.id }
        assertEquals(2, di.size)                                                     // die van maandagnacht én de eigen van dinsdag
        val carried = di.single { it.owner == MA }; assertEquals(di.first(), carried) // bovenaan (00:30)
        d.toggleCheck(h.id, carried.dateOn(DI), carried.time)
        assertTrue(d.isChecked(h.id, MA, "23:00")); assertFalse(d.isChecked(h.id, DI, "23:00"))
        assertEquals(1, d.progress(DI).first)
        d.setDayTime(MA, h.id, "23:00", "02:00"); assertTrue(d.todaySlots(DI).any { it.owner == MA })
        d.setDayTime(MA, h.id, "23:00", "22:15"); assertTrue(d.todaySlots(MA).any { it.habit.id == h.id }); assertFalse(d.todaySlots(DI).any { it.owner == MA })
        d.setDayTime(MA, h.id, "23:00", "04:00"); assertTrue(d.todaySlots(MA).any { it.habit.id == h.id })
    }
    @Test fun middernacht56_meldingVoorVerschovenTijd_dieNacht() {
        val (d, h) = nightDb(); d.setDayTime(MA, h.id, "23:00", "00:30")
        assertTrue(Planner.upcoming(d, at(MA, "22:00"), Z).any { it.first == h.id && it.second == at(DI, "00:30") })
        assertFalse(Planner.upcoming(d, at(MA, "22:00"), Z).any { it.first == h.id && it.second == at(MA, "00:30") })
        val rt = Runtime(cursor = at(DI, "00:00"))
        assertEquals(MA, Planner.due(d, rt, at(DI, "00:31"), Z).single { it.habitId == h.id }.date)
    }
    @Test fun uitstellen56_rondMiddernacht_deJuisteDag() {
        for ((pressed, owner) in listOf(at(MA, "23:30") to MA, at(MA, "23:59") to MA, at(DI, "00:10") to MA)) {
            val (d, h) = nightDb(); val rt = Runtime(cursor = at(MA, "22:00"))
            Planner.snoozeFrom(d, rt, h.id, pressed + SNOOZE, "23:00", Z, owner, dayKey(pressed, Z))
            assertFalse("$pressed", d.todaySlots(MA).any { it.habit.id == h.id })
            assertTrue("$pressed", d.todaySlots(DI).any { it.habit.id == h.id && it.owner == MA })
            assertEquals(hmOf(pressed + SNOOZE, Z), d.dayTime(MA, h.id, "23:00"))
        }
        val (d, h) = nightDb(); val rt = Runtime(cursor = at(MA, "07:00"))             // overdag: gewoon uitstellen, zelfde dag
        Planner.snoozeFrom(d, rt, h.id, at(MA, "23:00") + SNOOZE - 3_600_000L * 2, "23:00", Z, MA, MA)
        assertTrue(d.dayTimes.isEmpty()); assertTrue(d.todaySlots(MA).any { it.habit.id == h.id })
    }
    @Test fun uitstellen56_schrikkeldagEnZomertijd() {
        val (d, h) = nightDb()
        Planner.snoozeFrom(d, Runtime(), h.id, zonedEpoch("2028-02-28", "23:40", Z) + SNOOZE, "23:00", Z, "2028-02-28", "2028-02-28")
        assertTrue(d.todaySlots("2028-02-29").any { it.habit.id == h.id && it.owner == "2028-02-28" })
        val (d2, h2) = nightDb()                                                          // nacht van de wintertijd (25 okt 2026)
        Planner.snoozeFrom(d2, Runtime(), h2.id, zonedEpoch("2026-10-24", "23:40", Z) + SNOOZE, "23:00", Z, "2026-10-24", "2026-10-24")
        assertEquals("00:40", d2.dayTime("2026-10-24", h2.id, "23:00"))
        assertTrue(d2.todaySlots("2026-10-25").any { it.habit.id == h2.id && it.owner == "2026-10-24" })
    }

    @Test fun mappen56_startmapVolgtTaal_ookNaKleurWijzigen_eigenNaamBlijft() {
        val d = db(); val f = d.folders.first { it.key == "rest" }
        d.settings.lang = "nl"; val nl = f.name("nl")
        assertTrue(d.renameFolder(f.id, nl)); d.setFolderColor(f.id, PASTELS[2])           // alleen kleur gewijzigd (naam ongemoeid)
        assertNull(f.name); assertEquals(f.name("en"), STD_FOLDERS.first { it.key == "rest" }.name.of("en")); assertNotEquals(nl, f.name("en"))
        f.name = nl; d.addMissingDefaults(); assertNull("oude data hersteld", f.name)          // zo bewaard door 5.4/5.5: hersteld
        assertTrue(d.renameFolder(f.id, "Mijn rust")); d.addMissingDefaults()
        assertEquals("Mijn rust", f.name("en"))                                                // zelf hernoemd: blijft
    }

    /* ---------- 5.6.1: verwijderde habits en het Archief in Maand ---------- */

    private fun reread(d: Db) = Json.readV2(Json.writeV2(d))!!.also { it.addMissingDefaults() }

    @Test fun archief561_verwijderdeStandaardhabit_komtNietTerugNaHerstart_geschiedenisInArchief() {
        val d = db(); val h = d.library().first { it.key != null }; val other = d.library().first { it.id != h.id }
        d.setActive(h.id, true); d.toggleCheck(h.id, "2026-12-01"); d.toggleCheck(other.id, "2026-12-02")
        d.deleteHabit(h.id)
        val d2 = reread(d)
        assertNull("komt niet terug in de bibliotheek (oorzaak van het oude probleem)", d2.habit(h.id))
        assertTrue(d2.library().none { it.key == h.key })
        assertEquals(listOf(h.id), d2.archivedIds())
        val rows = d2.month(java.time.LocalDate.of(2026, 12, 1))
        assertTrue(rows.single { it.habitId == h.id }.archived); assertFalse(rows.single { it.habitId == other.id }.archived)
        assertEquals("andere habit ongewijzigd", setOf(2), rows.single { it.habitId == other.id }.days)
    }

    @Test fun archief561_ongedaanMaken_herstelAlles_metAfvinkingen() {
        val d = db(); val h = d.createHabit("Lezen", "08:00", setOf(1, 3), null).also { d.setActive(it.id, true) }
        d.toggleCheck(h.id, "2026-12-01", "08:00")
        val r = d.deleteHabit(h.id)!!; assertTrue(h.id in d.archivedIds())
        d.undoDelete(r)
        assertNotNull(d.habit(h.id)); assertTrue(d.habit(h.id)!!.active); assertTrue(d.isChecked(h.id, "2026-12-01", "08:00"))
        assertTrue("niet meer in het archief", d.archivedIds().isEmpty()); assertTrue(d.archive.isEmpty())
    }

    @Test fun archief561_herstellen_naHerstart_laatsteInstellingenEnPersoon() {
        val d = db(); val darwin = d.persons.first { it.key == "darwin" }
        val h = d.createHabit("Kevers tellen", "07:30", setOf(2, 4), d.categories.first().id); h.goal = "elke week"; h.icon = "🐞"
        d.linkHabit(darwin.id, h.id); d.toggleCheck(h.id, "2026-11-05", "07:30")
        val linked = d.person(darwin.id)!!.habitIds.contains(h.id)
        d.deleteHabit(h.id)
        val d2 = reread(d)
        assertNotNull(d2.archived(h.id)); assertEquals("Kevers tellen", d2.archivedName(h.id))
        val back = d2.restoreArchived(h.id)!!
        assertEquals(listOf("07:30"), back.times); assertEquals(setOf(2, 4), back.days); assertEquals("elke week", back.goal); assertEquals("🐞", back.icon)
        assertTrue(back.inLibrary); assertTrue(d2.isChecked(h.id, "2026-11-05", "07:30"))
        assertEquals(linked, d2.person(darwin.id)!!.habitIds.contains(h.id))
        assertTrue(d2.archivedIds().isEmpty())
        assertNotNull("blijft na herstart", reread(d2).habit(h.id))
    }

    @Test fun archief561_definitiefVerwijderen_geschiedenisWeg_statistiekKlopt_anderenOngewijzigd() {
        val d = db(); val a = d.createHabit("A", null, ALL_DAYS, null); val b = d.createHabit("B", null, ALL_DAYS, null)
        d.toggleCheck(a.id, "2026-12-01"); d.toggleCheck(a.id, "2026-12-03"); d.toggleCheck(b.id, "2026-12-01")
        d.deleteHabit(a.id)
        val first = java.time.LocalDate.of(2026, 12, 1)
        assertEquals("archief telt mee", 3, d.month(first).sumOf { it.days.size })
        d.purgeArchived(a.id)
        assertTrue(d.archivedIds().isEmpty()); assertTrue(d.checks.values.none { it.habitId == a.id })
        assertEquals(1, d.month(first).sumOf { it.days.size }); assertTrue(d.isChecked(b.id, "2026-12-01"))
        assertTrue(reread(d).archivedIds().isEmpty())
    }

    @Test fun archief561_zonderGeschiedenis_geenArchief_oudeVerwijderingTochHerstelbaar() {
        val d = db(); val h = d.createHabit("Nooit gedaan", null, ALL_DAYS, null)
        d.deleteHabit(h.id); assertTrue(d.archivedIds().isEmpty()); assertTrue(d.archive.isEmpty())
        // vóór 5.6.1 verwijderd: alleen de afvinkingen bestaan nog
        d.checks["2026-10-01|oud1|"] = Check("oud1", "2026-10-01", "Oude habit", null, null)
        assertEquals(listOf("oud1"), d.archivedIds())
        val back = d.restoreArchived("oud1")!!; assertEquals("Oude habit", back.name("nl")); assertTrue(back.inLibrary)
        assertTrue(d.isChecked("oud1", "2026-10-01"))
    }

    @Test fun archief561_alleenNaamWijzigen() {
        val d = db(); val h = d.createHabit("Wandelen", "12:00", setOf(1), null)
        assertTrue(d.renameHabit(h.id, "  Buiten lopen ")); assertEquals("Buiten lopen", h.name("nl"))
        assertEquals(listOf("12:00"), h.times); assertEquals(setOf(1), h.days); assertFalse(d.renameHabit(h.id, "  "))
    }
}
