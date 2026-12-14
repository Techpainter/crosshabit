package app.habittracker

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** 5.10: plakken van meerdere regels. Dezelfde gevallen als de tests van de webversie (fixes v3, punt 45). */
class HabitImportTest {
    private fun h(text: String, time: String? = null, days: List<Int>? = null) = ParsedHabit(text, time, days)
    private val wd = listOf(1, 2, 3, 4, 5)

    @Test fun gewoonten_26GevallenUitDeBriefing() {
        val cases: List<Pair<String, List<ParsedHabit>>> = listOf(
            "2. Meditate 07:15-07:30 daily" to listOf(h("Meditate", "07:15")),
            "- [ ] Drink water" to listOf(h("Drink water")),
            "**Run** 6:30pm Mon-Fri" to listOf(h("Run", "18:30", wd)),
            "🧘 Stretch 7am weekends" to listOf(h("Stretch", "07:00", listOf(6, 7))),
            "Morning routine:" to emptyList(),
            "Call mom at 18:00 to chat" to listOf(h("Call mom at 18:00 to chat")),
            "Read in the evening" to listOf(h("Read in the evening")),
            "Journal; Walk 08:00. Stretch Sat, Sun" to listOf(h("Journal"), h("Walk", "08:00"), h("Stretch", null, listOf(6, 7))),
            "Sun salutations" to listOf(h("Sun salutations")),
            "Mon, Wed, Fri: Gym 17:30" to listOf(h("Gym", "17:30", listOf(1, 3, 5))),
            "Take vitamins at 8am" to listOf(h("Take vitamins", "08:00")),
            "Bedtime 12am" to listOf(h("Bedtime", "00:00")),
            "Gym Fri-Mon" to listOf(h("Gym", null, listOf(1, 5, 6, 7))),
            "Walk in the sun" to listOf(h("Walk in the sun")),
            "Walk 7-8am" to listOf(h("Walk", "07:00")),
            "Call mom Sunday" to listOf(h("Call mom", null, listOf(7))),
            "Meditate (07:15)" to listOf(h("Meditate", "07:15")),
            "07:00 - Wake up" to listOf(h("Wake up", "07:00")),
            "Hardlopen op maandag en donderdag" to listOf(h("Hardlopen", null, listOf(1, 4))),
            "Lezen dagelijks 21:00" to listOf(h("Lezen", "21:00")),
            "Yoga werkdagen om 7:00" to listOf(h("Yoga", "07:00", wd)),
            "Wandelen elke zondag" to listOf(h("Wandelen", null, listOf(7))),
            "Sporten maandag t/m vrijdag" to listOf(h("Sporten", null, wd)),
            "Weekend: lang ontbijt" to listOf(h("lang ontbijt", null, listOf(6, 7))),
            "Do yoga" to listOf(h("Do yoga")),
            "Zo nodig rusten" to listOf(h("Zo nodig rusten")),
        )
        assertEquals(26, cases.size)
        for ((input, want) in cases) assertEquals(input, want, HabitImport.parseHabits(input))
    }

    @Test fun gewoonten_extra() {
        assertEquals(listOf(h("Lunch", "12:00")), HabitImport.parseHabits("Lunch 12pm"))
        assertEquals(listOf(h("Run 7.30 km")), HabitImport.parseHabits("Run 7.30 km"))
        assertEquals(listOf(h("Walk", null, listOf(7))), HabitImport.parseHabits("Walk on sun"))
        assertEquals(listOf(h("Werken", null, wd)), HabitImport.parseHabits("Werken maandag tot vrijdag"))
        assertEquals(listOf(h("Read 30 min", "21:00", listOf(1, 2, 3, 4))), HabitImport.parseHabits("Read 30 min 9pm Mon-Thu"))
    }

    @Test fun gewoonten_hardeSpatieEnWindowsRegeleinden() {
        assertEquals(listOf(h("Run", "07:00", wd)), HabitImport.parseHabits("Run 7am Mon-Fri"))
        assertEquals(listOf(h("A"), h("B", "08:00")), HabitImport.parseHabits("A\r\nB 08:00"))
        assertEquals(listOf(h("Wake up", "05:00")), HabitImport.parseHabits("• Wake up 05:00"))
    }

    @Test fun habitsVeld_eenRegelWordtGesplitstNooitOvergeslagen() {
        assertEquals(listOf(h("Call mom", "18:00")), HabitImport.parseLine("Call mom 18:00"))
        assertEquals(listOf(h("Run", "07:00", wd)), HabitImport.parseLine("Run 7am Mon-Fri"))
        assertEquals(listOf(h("Call mom at 18:00 to chat")), HabitImport.parseLine("Call mom at 18:00 to chat"))
        assertEquals(listOf(h("Morning routine:")), HabitImport.parseLine("Morning routine:"))
    }

    @Test fun habitsVeld_kopjesWordenOvergeslagenEnGeteld() {
        for (head in listOf("Benjamin Franklin:", "# Benjamin Franklin", "Benjamin Franklin")) {
            val (habits, skipped) = HabitImport.scanHabits("$head\n- Wake up 05:00\n- Read\n- Walk 16:00")
            assertEquals(head, listOf("Wake up", "Read", "Walk"), habits.map { it.text }); assertEquals(head, 1, skipped)
        }
        val two = HabitImport.scanHabits("Benjamin Franklin:\n- A\n- B\n\nCharles Darwin:\n- C\n- D\n- E")
        assertEquals(5, two.first.size); assertEquals(2, two.second)
        assertEquals(emptyList<ParsedHabit>(), HabitImport.scanHabits("Morning routine:\n").first)
    }

    @Test fun twaalfRegelsInVolgorde() {
        val lines = (1..12).map { "Habit $it" }
        assertEquals(lines, HabitImport.parseHabits(lines.joinToString("\n")).map { it.text })
    }

    @Test fun meerdereRegelsHerkennen() {
        assertFalse(HabitImport.isMultiLine("call")); assertTrue(HabitImport.isMultiLine("a\nb")); assertTrue(HabitImport.isMultiLine("a\r\nb"))
    }

    private fun persons(text: String): List<ParsedPerson> { val r = HabitImport.parsePersons(text); assertEquals(text, null, r.error); return r.persons }

    @Test fun personen_gevallenUitDeBriefing() {
        assertEquals(listOf(ParsedPerson("Benjamin Franklin", listOf(h("Wake up", "05:00"), h("Evening review")))),
            persons("Benjamin Franklin:\n- Wake up 05:00 daily\n- Evening review"))
        assertEquals(listOf(ParsedPerson("Franklin", listOf(h("Read"))), ParsedPerson("Darwin", listOf(h("Walk", "16:00")))), persons("# Franklin\n- Read\n## Darwin\n- Walk 16:00"))
        assertEquals(listOf(ParsedPerson("Charles Darwin", listOf(h("Meditate", "07:00"), h("Walk")))), persons("**Charles Darwin**\n- **Meditate** 07:00\n- Walk"))
        assertEquals(listOf(ParsedPerson("Benjamin Franklin", listOf(h("Wake up", "05:00"), h("Sleep", "22:00"))), ParsedPerson("Charles Darwin", listOf(h("Walk", "16:00")))),
            persons("1. Benjamin Franklin:\n1. Wake up 05:00\n2. Sleep 22:00\n2. Charles Darwin:\n1. Walk 16:00"))
        assertEquals(listOf(ParsedPerson("Benjamin Franklin", listOf(h("Wake up", "05:00"))), ParsedPerson("Charles Darwin", listOf(h("Walk", "16:00")))),
            persons("Benjamin Franklin\n- Wake up 05:00\n\nCharles Darwin\n- Walk 16:00"))
        assertEquals(listOf(ParsedPerson("Benjamin Franklin", listOf(h("Wake up", "05:00"), h("Sleep", "22:00")))), persons("Benjamin Franklin\nWake up 05:00\nSleep 22:00"))
        assertEquals("name_required", HabitImport.parsePersons("- Wake up 05:00\n- Sleep 22:00").error)
        assertEquals("name_required", HabitImport.parsePersons("Wake up 05:00\nSleep 22:00").error)
        assertEquals(listOf(ParsedPerson("Benjamin Franklin", listOf(h("Wake up", "05:00"), h("Read", "21:00", listOf(1, 2, 3, 4)))), ParsedPerson("Charles Darwin", listOf(h("Walk", "16:00")))),
            persons("Benjamin Franklin:\n- Wake up 05:00\n- Read 21:00 Mon-Thu\n\nCharles Darwin:\n- Walk 16:00"))
        assertEquals(listOf(ParsedPerson("Intro", emptyList()), ParsedPerson("Kant", listOf(h("Rise", "05:00")))), persons("Intro\n# Kant:\n- Rise 05:00"))
        assertEquals(listOf(ParsedPerson("Leeg Persoon", emptyList()), ParsedPerson("Ander Persoon", listOf(h("Lezen")))), persons("Leeg Persoon:\nAnder Persoon:\n- Lezen"))
    }

    @Test fun personen_samenvoegenMetBestaandeP7() {
        val r = persons("Benjamin Franklin\n- Wake up 05:00\ncharles darwin \n- Walk 16:00")
        assertEquals(listOf(ImportOp("create", "Benjamin Franklin", listOf(h("Wake up", "05:00"))), ImportOp("append", "Charles Darwin", listOf(h("Walk", "16:00")))),
            HabitImport.plan(listOf("Charles Darwin"), r))
        assertEquals(listOf(ParsedPerson("Kant", listOf(h("Rise", "05:00"), h("Walk", "15:30")))), persons("Kant:\n- Rise 05:00\nkant:\n- Walk 15:30"))
    }

    @Test fun personen_meerregeligVoorbeeldVolgordeBlijft() {
        val t = "Benjamin Franklin:\n1. **Wake up** 05:00\n2. Plan the day 05:30 daily\n- [x] Cold wash\n\n**Charles Darwin**\n• Walk 16:00 daily\n• Read 30 min 9pm Mon-Thu\n• Plan tomorrow; Tidy desk. Sun salutations"
        assertEquals(listOf(
            ParsedPerson("Benjamin Franklin", listOf(h("Wake up", "05:00"), h("Plan the day", "05:30"), h("Cold wash"))),
            ParsedPerson("Charles Darwin", listOf(h("Walk", "16:00"), h("Read 30 min", "21:00", listOf(1, 2, 3, 4)), h("Plan tomorrow"), h("Tidy desk"), h("Sun salutations")))),
            persons(t))
    }

    @Test fun personen_legeTekstGeeftNiets() { assertEquals(emptyList<ParsedPerson>(), persons("  \n ")) }

    /* ---------------- toevoegen en ongedaan maken in het model ---------------- */

    @Test fun model_habits_bovenaanOngesorteerdInTekstvolgordeDubbeleNamenOvergeslagenOngedaanInEenKeer() {
        val d = Db.seeded(); val before = d.habits.size
        val rec = d.importHabits(HabitImport.parseHabits("- Lezen 21:00\n- Wandelen maandag t/m vrijdag\n- lezen"))
        assertEquals(2, rec.habits.size)
        val lib = d.library(); val a = d.habit(rec.habits[0])!!; val b = d.habit(rec.habits[1])!!
        assertEquals("Lezen", a.name(d.lang)); assertEquals(listOf("21:00"), a.times); assertTrue(a.inLibrary)
        assertEquals(5, b.days.size)
        assertTrue(lib.indexOf(a) < lib.indexOf(b))
        assertTrue(a.created > b.created)
        d.undoImport(rec); assertEquals(before, d.habits.size)
    }

    @Test fun model_habits_zonderTijdEnDagen_elkeDagGeenVasteTijd() {
        val d = Db.seeded()
        val rec = d.importHabits(HabitImport.parseHabits("Iets nieuws"))
        val h = d.habit(rec.habits[0])!!
        assertEquals(ALL_DAYS, h.days); assertTrue(h.times.isEmpty()); assertFalse(h.active)
    }

    @Test fun model_personen_nieuweBovenaanInTekstvolgordeBestaandeKrijgenGewoontenAchteraanAlleenBijDePersoon() {
        val d = Db.seeded(); val ex = d.persons.last(); val exName = ex.name(d.lang); val exCount = ex.habitIds.size
        val lib = d.library().size; val n = d.persons.size; val habitsBefore = d.habits.size
        val text = "Anna\n- Rennen 07:00\n\nBert\n- Schaken\n\n$exName\n- Iets nieuws"
        val parsed = HabitImport.parsePersons(text); assertEquals(null, parsed.error)
        val rec = d.importPersons(HabitImport.plan(d.persons.map { it.name(d.lang) }, parsed.persons))
        assertEquals("Anna", d.persons[0].name(d.lang)); assertEquals("Bert", d.persons[1].name(d.lang))
        assertEquals(2, rec.persons.size); assertEquals(1, rec.touched); assertEquals(3, rec.habits.size)
        assertEquals(exCount + 1, ex.habitIds.size)
        assertEquals(lib, d.library().size)
        assertEquals(listOf("07:00"), d.habit(d.persons[0].habitIds[0])!!.times)
        // op Nieuwste staat de eerste persoon uit de tekst bovenaan
        assertEquals("Anna", d.sortedPersons().first().name(d.lang))
        d.undoImport(rec); assertEquals(n, d.persons.size); assertEquals(exCount, ex.habitIds.size); assertEquals(habitsBefore, d.habits.size)
    }

    @Test fun model_personen_dezelfdeHabitBijDezelfdePersoonWordtNietTweeKeerGemaakt() {
        val d = Db.seeded()
        val rec1 = d.importPersons(HabitImport.plan(emptyList(), HabitImport.parsePersons("Anna:\n- Rennen").persons))
        val rec2 = d.importPersons(HabitImport.plan(d.persons.map { it.name(d.lang) }, HabitImport.parsePersons("anna:\n- rennen\n- Zwemmen").persons))
        assertEquals(1, rec1.habits.size); assertEquals(1, rec2.habits.size); assertEquals(1, rec2.touched); assertEquals(0, rec2.persons.size)
        assertEquals(2, d.persons.first { it.name(d.lang) == "Anna" }.habitIds.size)
    }

    @Test fun model_importSurftMeeInDeExportEnTerug() {
        val d = Db.seeded()
        d.importPersons(HabitImport.plan(emptyList(), HabitImport.parsePersons("Anna:\n- Rennen 07:00 Mon-Fri").persons))
        d.importHabits(HabitImport.parseHabits("Lezen 21:00"))
        val back = Json.readV2(Json.writeV2(d))!!
        val anna = back.persons.first { it.name(back.lang) == "Anna" }
        assertEquals(1, anna.habitIds.size)
        val run = back.habit(anna.habitIds[0])!!
        assertEquals(listOf("07:00"), run.times); assertEquals(setOf(1, 2, 3, 4, 5), run.days); assertFalse(run.inLibrary)
        assertTrue(back.library().any { it.name(back.lang) == "Lezen" })
    }
}
