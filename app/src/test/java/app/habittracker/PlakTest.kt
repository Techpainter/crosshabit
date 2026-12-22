package app.habittracker

import android.app.Application
import androidx.activity.ComponentActivity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import androidx.compose.ui.unit.dp

/** 22 dec (Techpainter): het vaste blok bovenaan en het springen naar een gevonden habit. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w390dp-h844dp-xhdpi")
class PlakTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    private val app: Application get() = ApplicationProvider.getApplicationContext()
    private val db get() = AppStore.dbRaw
    private val isTab = SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Tab)
    private fun tab(n: String) { rule.onAllNodes(hasContentDescription(n) and isTab).onFirst().performClick(); rule.waitForIdle(); rule.mainClock.advanceTimeBy(600) }
    private fun tabTop() = rule.onAllNodes(hasContentDescription("Day") and isTab).onFirst().fetchSemanticsNode().boundsInRoot.top

    @Before fun setUp() {
        app.getSharedPreferences("habit-tracker", 0).edit().clear().commit(); app.getSharedPreferences("device-ui", 0).edit().clear().commit()
        DataFlow.exporting = false; DataFlow.importing = null; PersonBar.active = null; PersonBar.justAdded = null
        Ui.open.clear(); Ui.openPersons.clear(); Ui.overlay = null; Ui.day = null; Ui.taskEdit = null
        AppStore.resetForTests(app); db.setLang("en"); Feedback.init(app); Ui.clearHabitFilter(); Ui.fb = ""
        Backdrop.choice = null; TestClock.minute = null; Agenda.icsSource = null; SettingsGroups.open = null; HabitCardState.open.clear(); HabitCardState.all = false
        HabitJump.id = null; Sticky.off = false
    }

    /** Na een wissel naar donker in Instellingen bleef de tabbalk bij scrollen niet meer bovenaan staan. */
    @Test fun naWisselNaarDonker_tabbalkBlijftStaan() {
        rule.setContent { AppTheme { HabitApp() } }; rule.waitForIdle()
        rule.onAllNodesWithContentDescription("Settings").onFirst().performClick(); rule.waitForIdle()
        rule.runOnIdle { db.settings.theme = "dark"; AppStore.save(); Ui.commit(app) }; rule.waitForIdle(); rule.mainClock.advanceTimeBy(800)
        tab("Inspiration"); val start = tabTop()
        for (k in 1..12) { rule.runOnIdle { Ui.scroll?.dispatchRawDelta(60f) }; rule.waitForIdle(); assertEquals("na ${k * 60} px", start, tabTop(), 1.5f) }
    }

    /** Een gevonden habit komt precies onder de zachte rand van het glas onder de zoekbalk. */
    @Test fun gevondenHabit_netOnderHetGlas() {
        for (k in 1..14) db.createHabit("Morning routine $k", null, (1..7).toSet(), null)
        db.createHabit("Zebra stretch", null, (1..7).toSet(), null)
        for (k in 1..6) db.createHabit("Evening routine $k", null, (1..7).toSet(), null)
        AppStore.save()
        rule.setContent { AppTheme { HabitApp() } }; rule.waitForIdle()
        tab("Habits")
        rule.onNodeWithTag("habits-zoekveld").performTextInput("Zebra"); rule.waitForIdle(); rule.mainClock.advanceTimeBy(800)
        rule.onAllNodesWithTag("treffer").onFirst().performClick(); rule.waitForIdle(); rule.mainClock.advanceTimeBy(2500); rule.waitForIdle()
        val card = rule.onAllNodesWithText("Zebra stretch").fetchSemanticsNodes().map { it.boundsInRoot }.maxBy { it.top }
        val gap = with(rule.density) { JUMP_GAP.toPx() }
        // de kaart wordt aan de buitenkant gemeten; de tekst staat iets lager, dus alleen: niet hoger dan het glas en niet ver eronder
        val cardTop = rule.onAllNodes(hasText("Zebra stretch"), useUnmergedTree = true).fetchSemanticsNodes().maxOf { it.boundsInRoot.top }
        assert(cardTop >= Sticky.searchBottom + gap) { "kaart onder het glas: $cardTop < ${Sticky.searchBottom + gap}" }
        assert(card.top - (Sticky.searchBottom + gap) < with(rule.density) { 40.dp.toPx() }) { "kaart net onder het glas: ${card.top} vs ${Sticky.searchBottom + gap}" }
    }
}
