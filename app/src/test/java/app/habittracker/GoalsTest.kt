package app.habittracker

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Doelteksten: een doel, geen moment; oude standaardteksten gaan mee naar de nieuwe, eigen doelen blijven staan (zoals goals.test.ts in de web-app). */
class GoalsTest {
    @Test fun elkeStandaardhabit_heeftEenKortDoelZonderKloktijd() {
        val clock = Regex("\\d{1,2}[:.]\\d{2}")
        for (lang in I18n.LANGS.keys) for (sh in STD_HABITS) {
            val g = sh.hint.of(lang)
            assertTrue("$lang ${sh.key}", g.length <= 80)
            assertFalse("$lang ${sh.key}: $g", clock.containsMatchIn(g))
            assertFalse("$lang ${sh.key} is nog de oude tekst", OLD_GOALS[sh.key]?.contains(g) ?: false)
        }
    }
    @Test fun oudeStandaardDoel_wordtNieuw_eigenDoelBlijft() {
        val d = Db.seeded()
        val (a, b) = d.habits.filter { it.key != null && OLD_GOALS[it.key] != null }
        a.goal = OLD_GOALS.getValue(a.key!!)[0]; b.goal = "Mijn eigen doel."
        d.addMissingDefaults()
        assertEquals(a.hint(d.lang), a.goal); assertEquals("Mijn eigen doel.", b.goal)
    }
}
