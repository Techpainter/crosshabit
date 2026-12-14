package app.habittracker

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** 5.9: opruimen per leeftijd, eigen personen delen (7b) en eenmalige taken met een tijd (6). Zelfde gevallen als share59.test.ts op web. */
class ShareTest {
    private val today = "2026-12-11"
    private fun check(db: Db, h: Habit, date: String) { db.checks[checkKey(date, h.id, null)] = Check(h.id, date, "x", null, null) }

    @Test fun cleanupCounts() {
        val db = Db.seeded(); val h = db.habits.first()
        listOf("2026-12-10", "2026-10-01", "2026-03-02").forEach { check(db, h, it) }
        val s = Cleanup.stats(db, Cleanup.Kind.CHECKS, today)
        assertEquals(3, s.total); assertEquals("2026-03-02", s.oldest)
        assertEquals(2, s.counts[Cleanup.Choice.D30]); assertEquals(1, s.counts[Cleanup.Choice.D90]); assertEquals(3, s.counts[Cleanup.Choice.ALL])
        assertEquals(1, Cleanup.run(db, Cleanup.Kind.CHECKS, Cleanup.Choice.D90, today)); assertEquals(2, db.checks.size)
        // taken: open blijft altijd staan
        db.addTask("open", today); val t = db.addTask("klaar", today)!!; db.toggleTask(t.id, "2026-01-05")
        assertEquals(1, Cleanup.stats(db, Cleanup.Kind.TASKS, today).total)
        assertEquals(1, Cleanup.run(db, Cleanup.Kind.TASKS, Cleanup.Choice.ALL, today)); assertEquals(1, db.tasks.size)
    }

    private fun withOwn(): Db {
        val db = Db.seeded()
        val p = db.addPerson("Mijn coach", listOf(Line("07:00", "Ochtendrun"))); p.customAbout = "Trainer"; p.customEmoji = "🏃"
        val h = Habit(newId(), customName = "Hardlopen", times = listOf("07:00"), days = setOf(5, 1, 3), source = "person:${p.id}", inLibrary = false, goal = "Fit")
        db.habits.add(h); p.habitIds.add(h.id)
        check(db, h, "2026-12-01")
        return db
    }

    @Test fun exportOnlyOwnFields() {
        val o = PersonsShare.export(withOwn(), "2026-12-10T21:45:00Z")
        assertEquals("habit-tracker", o.getString("app")); assertEquals("personen", o.getString("soort")); assertEquals(1, o.getInt("versie"))
        val ps = o.getJSONArray("persons"); assertEquals(1, ps.length())
        val p = ps.getJSONObject(0)
        assertEquals(setOf("name", "emoji", "about", "lines", "habits"), p.keys().asSequence().toSet())
        val h = p.getJSONArray("habits").getJSONObject(0)
        assertEquals(setOf("name", "time", "days", "goal"), h.keys().asSequence().toSet())
        assertEquals("[1,3,5]", h.getJSONArray("days").toString()); assertEquals("07:00", h.getString("time"))
        assertEquals(setOf("app", "soort", "versie", "geexporteerd", "persons"), o.keys().asSequence().toSet())
    }

    @Test fun parseErrors() {
        assertEquals("persons_not_file", (PersonsShare.parse(Json.exportText(Db.seeded())) as PersonsShare.Parsed.Err).code)
        assertEquals("persons_bad_file", (PersonsShare.parse("{nope") as PersonsShare.Parsed.Err).code)
        assertEquals("persons_bad_file", (PersonsShare.parse("""{"app":"habit-tracker","soort":"personen","versie":2,"persons":[]}""") as PersonsShare.Parsed.Err).code)
        assertEquals("persons_bad_file", (PersonsShare.parse("""{"app":"habit-tracker","soort":"personen","versie":1,"persons":[{"name":"A","habits":[{"name":"x","days":[8]}]}]}""") as PersonsShare.Parsed.Err).code)
        assertTrue(PersonsShare.parse(PersonsShare.exportText(withOwn())) is PersonsShare.Parsed.Ok)
    }

    @Test fun nameKeyNfc() {
        assertEquals(PersonsShare.personNameKey("René Smit"), PersonsShare.personNameKey("renésmit"))
    }

    private fun fileOf(json: String) = (PersonsShare.parse(json) as PersonsShare.Parsed.Ok).file

    @Test fun importOnlyAdds() {
        val db = Db.seeded()
        val lib = db.library().first(); val libName = lib.name(db.lang)
        val before = Json.writeV2(db).toString()
        val file = fileOf("""{"app":"habit-tracker","soort":"personen","versie":1,"geexporteerd":"x","persons":[
            {"name":"Ludwig van Beethoven","habits":[]},
            {"name":"Nieuw Iemand","emoji":"🙂","about":"Rol","lines":[{"time":"08:00","text":"Ontbijt"}],
             "habits":[{"name":"${libName.uppercase()}","time":"23:00","days":[1]},{"name":"Eigen ding","time":"06:30","days":[2,4],"goal":"Doel"}]},
            {"name":"nieuw  iemand","habits":[]}]}""")
        val plan = PersonsShare.plan(db, file)
        assertEquals(listOf("Nieuw Iemand"), plan.fresh.map { it.name }); assertEquals(2, plan.skipped.size)
        assertEquals("plan verandert niets", before, Json.writeV2(db).toString())
        assertEquals(1, PersonsShare.apply(db, file))
        val after = Json.writeV2(db)
        val b = JSONObject(before)
        // bestaande items ongewijzigd, nieuwe alleen achteraan
        for (k in listOf("habits", "persons")) {
            val x = b.getJSONArray(k); val y = after.getJSONArray(k)
            for (i in 0 until x.length()) assertEquals(k, x.get(i).toString(), y.get(i).toString())
        }
        for (k in b.keys()) if (k != "habits" && k != "persons") assertEquals(k, b.get(k).toString(), after.get(k).toString())
        val p = db.persons.last(); assertEquals("Nieuw Iemand", p.customName); assertEquals("Rol", p.customAbout); assertEquals("🙂", p.customEmoji)
        val hs = p.habitIds.map { db.habit(it)!! }
        assertEquals(lib.id, hs[0].libraryHabitId); assertEquals(lib.times, hs[0].times)   // gekoppeld, niet aangepast
        val own = hs[1]; assertEquals("Eigen ding", own.customName); assertEquals(setOf(2, 4), own.days); assertEquals(listOf("06:30"), own.times)
        assertFalse(own.active); assertFalse(own.inLibrary); assertEquals("Doel", own.goal)
        // nog eens: niets nieuws, niets verandert
        val again = Json.writeV2(db).toString()
        assertEquals(0, PersonsShare.apply(db, file)); assertEquals(again, Json.writeV2(db).toString())
    }

    @Test fun roundTrip() {
        val src = withOwn(); val dst = Db.seeded()
        assertEquals(1, PersonsShare.apply(dst, fileOf(PersonsShare.exportText(src))))
        val p = dst.persons.last(); assertEquals("Mijn coach", p.name("nl")); assertEquals(1, p.habitIds.size)
        assertTrue(dst.checks.isEmpty())
        assertEquals(1 to 1, PersonsShare.ownCounts(dst))
    }

    @Test fun timedTaskIsOneOff() {
        val db = Db.seeded(); val t = db.addTask("Tandarts", today, "14:00")!!
        assertEquals(listOf(t.id), db.tasksOn(today).map { it.id })
        assertTrue(db.tasksOn(addDaysKey(today, 1)).isEmpty()); assertTrue(db.tasksOn(addDaysKey(today, 7)).isEmpty())
        assertEquals(1, db.rollTasks(addDaysKey(today, 1))); assertEquals(listOf(t.id), db.tasksOn(addDaysKey(today, 1)).map { it.id }); assertTrue(db.tasksOn(today).isEmpty())
    }

    @Test fun fitDotsShortensWithTwoDots() {
        val m = { t: String -> t.length * 10f }
        assertEquals("Werk", fitDots("Werk", 100f, m))
        assertEquals("Lange cate..", fitDots("Lange categorienaam", 120f, m))
    }
}
