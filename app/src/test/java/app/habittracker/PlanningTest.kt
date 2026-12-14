package app.habittracker

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZoneId

/**
 * 5.10 (gelijk aan de webversie): plus en min voor vandaag (eenmalig en overslaan), categorie pauzeren (briefing 7)
 * en de volgorde in Gedaan (briefing 11). Dezelfde gevallen als today-plusmin, b7 en b11 in de web-app.
 */
class PlanningTest {
    private val FRI = "2026-12-11"; private val SAT = "2026-12-12"; private val MON = "2026-12-07"; private val TUE = "2026-12-08"
    private fun db(days: Set<Int>, active: Boolean = days.isNotEmpty()): Pair<Db, Habit> {
        val d = Db.seeded("nl"); val h = Habit("h:test", customName = "Lezen", days = days, active = active, inLibrary = true)
        d.habits.add(h); return d to h
    }
    private fun inList(d: Db, date: String) = d.todaySlots(date).any { it.habit.id == "h:test" }

    /* ---------------- plus en min ---------------- */

    @Test fun plus_zonderDagen_alleenVandaag() {
        val (d, h) = db(emptySet()); d.setInToday(h.id, true, FRI)
        assertTrue(inList(d, FRI)); assertFalse(inList(d, SAT)); assertTrue(h.days.isEmpty()); assertEquals(listOf(FRI), h.onceDates)
    }
    @Test fun min_opEenmaligeHabit_weekdagenBlijvenLeeg() {
        val (d, h) = db(emptySet()); d.setInToday(h.id, true, FRI); d.setInToday(h.id, false, FRI)
        assertFalse(inList(d, FRI)); assertTrue(h.days.isEmpty()); assertTrue(h.skipDates.isEmpty()); assertTrue(h.onceDates.isEmpty())
    }
    @Test fun min_opVasteDagen_weekdagenGelijk_volgendeVasteDagWeer() {
        val (d, h) = db(setOf(5, 6)); d.setInToday(h.id, false, FRI)
        assertFalse(inList(d, FRI)); assertEquals(setOf(5, 6), h.days); assertTrue(inList(d, SAT))
    }
    @Test fun ongedaan_zetVorigeStandTerug() {
        val (d, h) = db(setOf(5)); val before = d.setInToday(h.id, false, FRI)!!
        d.restoreToday(h.id, before); assertTrue(inList(d, FRI)); assertTrue(h.skipDates.isEmpty())
    }
    @Test fun overslagEnEenmaligeHerinnering_blijvenBewaardNaOpslaan() {
        val (d, h) = db(setOf(5)); d.setInToday(h.id, false, FRI); d.setInToday(h.id, true, SAT)
        val back = Json.readV2(Json.writeV2(d))!!; val b = back.habit(h.id)!!
        assertEquals(listOf(FRI), b.skipDates); assertEquals(listOf(SAT), b.onceDates)
        assertFalse(back.scheduledOn(b, FRI)); assertTrue(back.scheduledOn(b, SAT))
    }
    @Test fun plusOpEenDagDieAlVasteDagIs_voegtNietsEenmaligsToe_enPlusNaMinHaaltOverslagWeg() {
        val (d, h) = db(setOf(5)); assertTrue(d.scheduledOn(h, FRI))
        d.setInToday(h.id, true, FRI); assertTrue(h.onceDates.isEmpty())
        d.setInToday(h.id, false, FRI); assertFalse(d.scheduledOn(h, FRI))
        d.setInToday(h.id, true, FRI); assertTrue(h.skipDates.isEmpty()); assertTrue(h.onceDates.isEmpty()); assertTrue(d.scheduledOn(h, FRI))
    }
    @Test fun eenmaligOpMaWoVr_opDinsdag_weekdagenBlijven() {
        val (d, h) = db(setOf(1, 3, 5)); d.setInToday(h.id, true, TUE)
        assertTrue(d.scheduledOn(h, TUE)); assertTrue(d.scheduledOn(h, MON)); assertEquals(setOf(1, 3, 5), h.days)
    }
    @Test fun oudeOverslagenWordenOpgeruimd() {
        val (d, h) = db(setOf(5)); h.skipDates = listOf("2026-01-02")
        d.setInToday(h.id, false, FRI); assertEquals(listOf(FRI), h.skipDates)
    }
    @Test fun ongeldigeDatumsInHetBestandVallenWeg() {
        val (d, h) = db(setOf(5)); h.onceDates = listOf(SAT)
        val json = Json.writeV2(d)
        val hs = json.getJSONArray("habits"); for (i in 0 until hs.length()) hs.getJSONObject(i).takeIf { it.optString("id") == h.id }?.put("skip", org.json.JSONArray(listOf("kapot", FRI, FRI, "2026-12-01")))
        val b = Json.readV2(json)!!.habit(h.id)!!
        assertEquals(listOf("2026-12-01", FRI), b.skipDates)
    }

    /* ---------------- categorie pauzeren ---------------- */

    private class Setup(val d: Db, val work: Category, val hol: Category, val a: Habit, val b: Habit, val c: Habit, val free: Habit)
    private fun setup(): Setup {
        val d = Db.seeded("nl")
        val work = d.addCategory("Kantoor")!!; val hol = d.addCategory("Reizen")!!
        fun mk(n: String, cat: String?, time: String? = null) = d.createHabit(n, time, ALL_DAYS, cat).also { it.active = true }
        return Setup(d, work, hol, mk("Mail", work.id, "08:00"), mk("Rapport", work.id), mk("Strand", hol.id), mk("Lezen", null))
    }

    @Test fun pauze_geenRegelAlsErVandaagNietsVerborgenIs() {
        val s = setup(); s.a.days = setOf(1); s.b.days = setOf(1)                     // 11 dec 2026 is een vrijdag
        s.d.setCategoryPaused(s.work.id, true); assertNull(s.d.pausedToday(FRI))
    }
    @Test fun pauze_verborgenHabitsTellenOokAfgevinkt_enStaanNietInDag() {
        val s = setup(); s.d.toggleCheck(s.b.id, FRI)
        s.d.setCategoryPaused(s.work.id, true)
        val p = s.d.pausedToday(FRI)!!; assertEquals(listOf("Kantoor"), p.names); assertEquals(2, p.hidden)
        val ids = s.d.todayParts(FRI).all.map { it.habit.id }
        assertFalse(s.a.id in ids); assertFalse(s.b.id in ids); assertTrue(s.free.id in ids)
    }
    @Test fun pauze_tweeCategorieenInEenRegelMetDeSom() {
        val s = setup(); s.d.setCategoryPaused(s.work.id, true); s.d.setCategoryPaused(s.hol.id, true)
        val p = s.d.pausedToday(FRI)!!; assertEquals(listOf("Kantoor", "Reizen"), p.names); assertEquals(3, p.hidden)
    }
    @Test fun pauze_voortgangTeltAlleenNietGepauzeerdeHabits() {
        val s = setup(); val before = s.d.progress(FRI).second
        s.d.setCategoryPaused(s.work.id, true); assertEquals(before - 2, s.d.progress(FRI).second)
    }
    @Test fun pauze_geenMeldingen_uitIsWeerIngepland() {
        val s = setup(); val from = java.time.Instant.parse(FRI + "T06:00:00Z").toEpochMilli()
        fun has() = Planner.upcoming(s.d, from, ZoneId.of("UTC"), 2).any { it.first == s.a.id }
        assertTrue(has())
        s.d.setCategoryPaused(s.work.id, true); assertFalse(has())
        s.d.setCategoryPaused(s.work.id, false); assertTrue(has())
    }
    @Test fun pauze_naarMeldingenKijktOokNaarEenmaligEnOverslaan() {
        val s = setup(); val from = java.time.Instant.parse(FRI + "T06:00:00Z").toEpochMilli()
        fun at8(date: String) = Planner.upcoming(s.d, from, ZoneId.of("UTC"), 3).any { it.first == s.a.id && java.time.Instant.ofEpochMilli(it.second).toString().startsWith(date) }
        assertTrue(at8(FRI)); s.d.setInToday(s.a.id, false, FRI); assertFalse(at8(FRI)); assertTrue(at8(SAT))
    }
    @Test fun pauze_bewaardBijOpslaan_wegBijVerwijderen_nieuweCategorieNietGepauzeerd() {
        val s = setup(); s.d.setCategoryPaused(s.work.id, true)
        val back = Json.readV2(Json.writeV2(s.d))!!
        assertTrue(back.isCategoryPaused(s.work.id))
        back.deleteCategory(s.work.id, null); assertFalse(s.work.id in back.settings.pausedCategories)
        val n = back.addCategory("Nieuw")!!; assertFalse(back.isCategoryPaused(n.id))
    }
    @Test fun pauze_bestaandeGegevensZonderVeld_nietsGepauzeerd() {
        val o = Json.writeV2(Db.seeded("nl")); o.getJSONObject("settings").remove("pausedCategories")
        assertTrue(Json.readV2(o)!!.settings.pausedCategories.isEmpty())
    }
    @Test fun pauze_habitZonderCategorieValtNooitOnderEenPauze() {
        val s = setup(); assertFalse(s.d.isPausedHabit(s.free)); s.d.setCategoryPaused("bestaat-niet", true); assertTrue(s.d.settings.pausedCategories.isEmpty())
    }

    /* ---------------- Gedaan: volgorde ---------------- */

    private fun dbDone(): Db { val d = Db.seeded("nl"); d.library().take(3).forEach { it.active = true; it.days = ALL_DAYS; it.times = emptyList() }; return d }

    @Test fun gedaan_laatstAfgevinktBovenaan_blijftBewaard() {
        val d = dbDone(); val (a, b, c) = d.library().take(3)
        d.toggleCheck(a.id, FRI, null); d.toggleCheck(b.id, FRI, null); d.toggleCheck(c.id, FRI, null)
        assertEquals(listOf(c, b, a).map { doneKeyHabit(it.id, null) }, d.doneOrder[FRI])
        d.toggleCheck(b.id, FRI, null)
        assertEquals(listOf(c, a).map { doneKeyHabit(it.id, null) }, d.doneOrder[FRI])
        assertEquals(listOf(c, a).map { doneKeyHabit(it.id, null) }, Json.readV2(Json.writeV2(d))!!.doneOrder[FRI])
    }
    @Test fun gedaan_slepenBinnenEenSoortLaatDeAndereSoortStaan() {
        val d = dbDone(); val (a, b) = d.library().take(2); val t = d.addTask("Bellen", FRI)!!
        d.toggleCheck(a.id, FRI, null); d.toggleTask(t.id, FRI); d.toggleCheck(b.id, FRI, null)
        d.setDoneOrder(FRI, listOf(doneKeyHabit(a.id, null), doneKeyHabit(b.id, null)))
        val list = d.doneOrder[FRI]!!
        assertEquals(listOf(doneKeyHabit(a.id, null), doneKeyHabit(b.id, null)), list.filter { it.startsWith("h:") })
        assertTrue(doneKeyTask(t.id) in list); assertTrue(t.done)
        assertEquals(0, d.doneRank(FRI, doneKeyHabit(a.id, null))); assertEquals(Int.MAX_VALUE, d.doneRank(FRI, "h:onbekend|"))
    }
    @Test fun gedaan_tellerTeltTodosNietMee() {
        val d = dbDone(); val t = d.addTask("Bellen", FRI)!!; d.toggleTask(t.id, FRI)
        assertEquals(0 to d.progress(FRI).second, d.progress(FRI))
    }
    @Test fun gedaan_oudeDagenInDeVolgordeWordenOpgeruimd() {
        val d = dbDone(); val h = d.library()[0]
        for (i in 1..70) d.noteDone("2026-%02d-%02d".format((i - 1) / 28 + 1, (i - 1) % 28 + 1), doneKeyHabit(h.id, null), true)
        assertEquals(DONE_ORDER_DAYS, d.doneOrder.size)
        assertNotNull(d.doneOrder["2026-03-14"])
    }
    @Test fun gedaan_ongeldigeSleutelsInHetBestandVallenWeg() {
        val d = dbDone(); val h = d.library()[0]; d.toggleCheck(h.id, FRI, null)
        val json = Json.writeV2(d)
        json.getJSONObject("doneOrder").put(FRI, org.json.JSONArray(listOf("rommel", doneKeyHabit(h.id, null), doneKeyHabit(h.id, null))))
        json.getJSONObject("doneOrder").put("kapot", org.json.JSONArray(listOf(doneKeyHabit(h.id, null))))
        val back = Json.readV2(json)!!
        assertEquals(listOf(doneKeyHabit(h.id, null)), back.doneOrder[FRI]); assertFalse(back.doneOrder.containsKey("kapot"))
    }
}
