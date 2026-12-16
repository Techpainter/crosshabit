package app.habittracker

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** 5.11: in Habits onder Alles ook Actief en Gepauzeerd. */
class StatusFilterTest {
    private fun setup(): Db {
        val db = Db()
        val werk = db.addCategory("Werk")!!.id; val sport = db.addCategory("Sport")!!.id
        db.createHabit("Gepland", null, ALL_DAYS, werk).also { db.setActive(it.id, true) }
        db.createHabit("Niet gepland", null, ALL_DAYS, werk)
        db.createHabit("Gepland in pauze", null, ALL_DAYS, sport).also { db.setActive(it.id, true) }
        db.createHabit("Niet gepland in pauze", null, ALL_DAYS, sport)
        db.setCategoryPaused(sport, true)
        return db
    }
    private fun pick(db: Db, s: String) = db.habits.filter { db.statusPass(it, s) }.map { it.customName }

    @Test fun alles_laatAllesZien() { assertEquals(4, pick(setup(), "").size) }
    @Test fun actief_ingeplandEnNietGepauzeerd() { assertEquals(listOf("Gepland"), pick(setup(), "active")) }
    @Test fun gepauzeerd_allesInEenGepauzeerdeCategorie() { assertEquals(listOf("Gepland in pauze", "Niet gepland in pauze"), pick(setup(), "paused")) }
    @Test fun nogEensKiezen_zetUit_andereKiezen_wisselt() {
        Ui.habitStatus = ""
        Ui.toggleHabitStatus("active"); assertEquals("active", Ui.habitStatus)
        Ui.toggleHabitStatus("paused"); assertEquals("paused", Ui.habitStatus)
        Ui.toggleHabitStatus("paused"); assertEquals("", Ui.habitStatus)
    }
    @Test fun teksten_inVijfTalen_zonderGedachtestreepje() {
        for (l in I18n.LANGS.keys) for (k in listOf("filter_active", "filter_paused", "no_habits_with_this_filter")) {
            assertTrue("$l $k", I18n.has(l, k)); assertFalse("$l $k", Regex("[–—]").containsMatchIn(I18n.get(l, k)))
        }
        assertEquals("Actief", I18n.get("nl", "filter_active")); assertEquals("Gepauzeerd", I18n.get("nl", "filter_paused"))
    }
}
