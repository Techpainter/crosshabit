package app.habittracker

import android.app.Application
import androidx.activity.ComponentActivity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.assertFalse
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import androidx.compose.ui.unit.dp
import androidx.compose.ui.semantics.getOrNull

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
        HabitJump.id = null; Sticky.off = false; TopPin.reset()
    }

    /** Na een wissel naar donker in Instellingen bleef de tabbalk bij scrollen niet meer bovenaan staan. */
    @Test fun naWisselNaarDonker_tabbalkBlijftStaan() {
        rule.setContent { AppTheme { HabitApp() } }; rule.waitForIdle()
        rule.onAllNodesWithContentDescription("Settings").onFirst().performClick(); rule.waitForIdle()
        rule.runOnIdle { db.settings.theme = "dark"; AppStore.save(); Ui.commit(app) }; rule.waitForIdle(); rule.mainClock.advanceTimeBy(800)
        tab("Inspiration"); val start = tabTop()
        for (k in 1..12) { rule.runOnIdle { Ui.scroll?.dispatchRawDelta(60f) }; rule.waitForIdle(); assertEquals("na ${k * 60} px", start, tabTop(), 1.5f) }
    }

    /** Een gevonden habit komt precies onder de zachte rand van het glas onder de tabbalk. */
    @Test fun gevondenHabit_netOnderHetGlas() {
        for (k in 1..14) db.createHabit("Morning routine $k", null, (1..7).toSet(), null)
        db.createHabit("Zebra stretch", null, (1..7).toSet(), null)
        for (k in 1..6) db.createHabit("Evening routine $k", null, (1..7).toSet(), null)
        AppStore.save()
        rule.setContent { AppTheme { HabitApp() } }; rule.waitForIdle()
        tab("Habits")
        rule.onNodeWithTag("habits-zoekveld").performTextInput("Zebra"); rule.waitForIdle(); rule.mainClock.advanceTimeBy(800)
        rule.onAllNodesWithTag("treffer").onFirst().performClick(); rule.waitForIdle(); rule.mainClock.advanceTimeBy(2500); rule.waitForIdle()
        // de kaart zelf (niet de tekst erin, die staat iets lager)
        val card = rule.onAllNodes(hasTestTag("habitkaart") and hasAnyDescendant(hasText("Zebra stretch")), useUnmergedTree = true).fetchSemanticsNodes().single().boundsInRoot
        // 30 dec: de zoekrij blijft niet meer staan, dus de kaart komt net onder het glas van de tabbalk
        val target = jumpTarget(rule.density.density)
        assert(kotlin.math.abs(card.top - target) < with(rule.density) { 4.dp.toPx() }) { "kaart net onder het glas: ${card.top} vs $target" }
    }

    private fun manyHabits() {
        for (k in 1..14) db.createHabit("Morning routine $k", null, (1..7).toSet(), null)
        db.createHabit("Zebra stretch", null, (1..7).toSet(), null)
        for (k in 1..6) db.createHabit("Evening routine $k", null, (1..7).toSet(), null)
        AppStore.save()
    }
    private fun fieldTop() = rule.onNodeWithTag("habits-zoekveld").fetchSemanticsNode().boundsInRoot.top

    /** 30 dec: met Tabs en bovenkant vastzetten uit scrollen datumregel en tabs gewoon mee. */
    @Test fun vastzettenUit_tabsScrollenMee() {
        TopPin.set(app, false)
        rule.setContent { AppTheme { HabitApp() } }; rule.waitForIdle()
        tab("Inspiration"); val start = tabTop()
        rule.runOnIdle { Ui.scroll?.dispatchRawDelta(40f) }; rule.waitForIdle()
        assertEquals("tabs schuiven mee", start - 40f, tabTop(), 1.5f)
        // en weer aan: meteen vast
        rule.runOnIdle { TopPin.set(app, true) }; rule.waitForIdle()
        rule.runOnIdle { Ui.scroll?.dispatchRawDelta(-9999f) }; rule.waitForIdle(); val top = tabTop()
        for (k in 1..6) { rule.runOnIdle { Ui.scroll?.dispatchRawDelta(60f) }; rule.waitForIdle(); assertEquals(top, tabTop(), 1.5f) }
    }

    /** 30 dec (Techpainter): de zoekrij blijft nooit staan, ook niet tijdens het zoeken. */
    @Test fun zoekrij_scroltAltijdMee() {
        manyHabits()
        rule.setContent { AppTheme { HabitApp() } }; rule.waitForIdle()
        tab("Habits"); val start = fieldTop()
        rule.runOnIdle { Ui.scroll?.dispatchRawDelta(30f) }; rule.waitForIdle()
        assertEquals("zonder tekst scrolt de zoekbalk mee", start - 30f, fieldTop(), 1.5f)
        rule.onNodeWithTag("habits-zoekveld").performTextInput("routine"); rule.waitForIdle(); rule.mainClock.advanceTimeBy(800)
        val t0 = fieldTop()
        rule.runOnIdle { Ui.scroll?.dispatchRawDelta(40f) }; rule.waitForIdle()
        assertEquals("met tekst scrolt hij ook mee", t0 - 40f, fieldTop(), 1.5f)
    }

    /** 30 dec: het springen stopt precies op de plek en schuift daarna niet meer door. */
    @Test fun sprong_stoptPrecies_zonderNaschuiven() {
        manyHabits()
        rule.setContent { AppTheme { HabitApp() } }; rule.waitForIdle()
        tab("Habits")
        rule.onNodeWithTag("habits-zoekveld").performTextInput("Zebra"); rule.waitForIdle(); rule.mainClock.advanceTimeBy(800)
        rule.mainClock.autoAdvance = false
        rule.onAllNodesWithTag("treffer").onFirst().performClick()
        repeat(90) { rule.mainClock.advanceTimeByFrame() }        // 1,5 s: wachten, schuiven en opveren
        fun top() = rule.onAllNodesWithTag("habitkaart").fetchSemanticsNodes().map { it.boundsInRoot.top }.filter { it > 0f }.minOrNull() ?: Float.NaN
        val scroll0 = Ui.scroll!!.value; val t0 = top()
        repeat(30) { rule.mainClock.advanceTimeByFrame() }
        rule.mainClock.autoAdvance = true
        assertEquals("niet meer geschoven", scroll0, Ui.scroll!!.value)
        assertEquals("kaart staat stil", t0, top(), .5f)
    }

    /** 30 dec (Techpainter): het schuiven naar een gevonden habit is één vloeiende beweging: één richting, zonder stilstand halverwege. */
    @Test fun sprong_eenVloeiendeBeweging() {
        manyHabits()
        rule.setContent { AppTheme { HabitApp() } }; rule.waitForIdle()
        tab("Habits")
        rule.onNodeWithTag("habits-zoekveld").performTextInput("Zebra"); rule.waitForIdle(); rule.mainClock.advanceTimeBy(800)
        rule.mainClock.autoAdvance = false
        rule.onAllNodesWithTag("treffer").onFirst().performClick()
        val s = ArrayList<Int>()
        repeat(80) { rule.mainClock.advanceTimeByFrame(); s += Ui.scroll!!.value }
        rule.mainClock.autoAdvance = true
        val steps = s.zipWithNext { a, b -> b - a }
        val moving = steps.withIndex().filter { it.value != 0 }
        assert(moving.size >= 5) { "het schuift: $s" }
        val sign = Integer.signum(moving.first().value)
        assert(moving.all { Integer.signum(it.value) == sign }) { "één richting: $s" }
        var run = 0; var worst = 0
        for (i in moving.first().index..moving.last().index) { if (steps[i] == 0) { run++; worst = maxOf(worst, run) } else run = 0 }
        assert(worst <= 2) { "geen stilstand halverwege: $s" }
    }

    /** 30 dec (Techpainter): de zichtbaarheid van de foto aanpassen verandert het wazige glas achter de tabs meteen (niet een seconde later). */
    @Test fun zichtbaarheidFoto_glasVolgtMeteen() {
        val darwin = db.persons.first { it.key == "darwin" }
        db.settings.bgImage = 100; db.startOverride(darwin.id, today()); AppStore.save()
        rule.setContent { AppTheme { HabitApp() } }
        rule.waitUntil(5000) { Frost.img != null }
        rule.waitUntil(8000) { Frost.pct > .99f }
        rule.runOnIdle { AppStore.db.settings.bgImage = 40; Ui.commit(app) }
        rule.mainClock.advanceTimeBy(100); rule.waitForIdle()      // de oude overgang duurde 2,5 s
        assertEquals("meteen mee", .4f, Frost.pct, .01f)
    }

    /** 31 dec (Techpainter): een groep in Dag verslepen begint al na kort vasthouden (niet pas na de lange systeemwachttijd). */
    @Test fun groepVerslepen_kortVasthoudenIsGenoeg() {
        rule.setContent { AppTheme { HabitApp() } }; rule.waitForIdle()
        rule.mainClock.autoAdvance = false
        val kop = rule.onAllNodesWithText("To-do's").onFirst()
        kop.performTouchInput { down(center) }
        rule.mainClock.advanceTimeBy(BLOCK_HOLD_MS + 50)
        val started = Ui.dragTarget != null
        kop.performTouchInput { up() }
        rule.mainClock.autoAdvance = true; rule.waitForIdle()
        assertTrue("slepen begonnen na ${BLOCK_HOLD_MS + 50} ms", started)
        assertEquals("na loslaten niet meer aan het slepen", null, Ui.dragTarget)
    }

    /** 31 dec (Techpainter): bij het schuiven met de zichtbaarheid slaan de teksten meteen om, zonder tussenkleur (anders verdwenen ze even). */
    @Test fun zichtbaarheidSchuiven_tekstSlaatMeteenOm() {
        val darwin = db.persons.first { it.key == "darwin" }
        db.settings.bgImage = 100; db.startOverride(darwin.id, today()); AppStore.save()
        rule.setContent { AppTheme { HabitApp() } }
        rule.waitUntil(8000) { Frost.img != null }
        repeat(5) { Thread.sleep(300); rule.mainClock.advanceTimeBy(700); rule.waitForIdle() }
        assertEquals(1f, Frost.darkAnim, .001f)
        Thread.sleep(1600)      // de foto staat er al even: alleen de schuifregelaar verandert
        rule.runOnIdle { AppStore.dbRaw.settings.bgImage = 10; Ui.commit(app) }
        rule.mainClock.advanceTimeBy(64); rule.waitForIdle()
        assertEquals("meteen terug naar de gewone kleur", 0f, Frost.darkAnim, .001f)
    }

    /** 31 dec (Techpainter): Leef als aan of uit: de teksten worden meteen (met een korte fade) wit of weer gewoon, niet pas als de foto halverwege is. */
    @Test fun leefAls_tekstWordtMeteenWitEnTerug() {
        val darwin = db.persons.first { it.key == "darwin" }
        db.settings.bgImage = 80; db.startOverride(darwin.id, today()); AppStore.save()
        rule.setContent { AppTheme { HabitApp() } }
        rule.waitUntil(8000) { Frost.img != null }
        repeat(5) { Thread.sleep(300); rule.mainClock.advanceTimeBy(700); rule.waitForIdle() }
        assertEquals(1f, Frost.darkAnim, .001f)
        rule.runOnIdle { AppStore.dbRaw.endOverride(); Ui.commit(app) }
        rule.mainClock.advanceTimeBy(600); rule.waitForIdle()
        assertEquals("tekst al terug", 0f, Frost.darkAnim, .001f)
        rule.runOnIdle { AppStore.dbRaw.startOverride(darwin.id, today()); Ui.commit(app) }
        // 31 dec: de foto telt pas als ook de wazige kopieën klaar zijn (dat kost echte tijd); vanaf dat moment is de tekst binnen 0,6 s wit
        rule.waitUntil(8000) { rule.mainClock.advanceTimeBy(16); Frost.tpct > 0f }
        rule.mainClock.advanceTimeBy(600); rule.waitForIdle()
        assertEquals("tekst al wit", 1f, Frost.darkAnim, .001f)
    }

    /** 30 dec (Techpainter): grijze tekst op de foto wordt al bij een middeldonkere foto wit. */
    @Test fun middeldonkereFoto_tekstWordtWit() {
        val img0 = Frost.img; val lum0 = Frost.lum; val pct0 = Frost.pct
        try {
            Frost.img = androidx.compose.ui.graphics.ImageBitmap(1, 1); Frost.pct = 1f; Frost.lum = .58f
            assertTrue("middeldonker: wit", Frost.darkPage(LightPal))
            Frost.lum = .75f
            assertFalse("licht: gewoon donker", Frost.darkPage(LightPal))
        } finally { Frost.img = img0; Frost.lum = lum0; Frost.pct = pct0 }
    }

    /** 30 dec (Techpainter): een nieuwe gebruiker en Alles wissen geven het handschrift; een bewaarde keuze blijft. */
    @Test fun lettertype_handschriftBijNieuwEnNaWissen() {
        assertEquals(DayFonts.HAND, db.settings.dayFont)
        db.settings.dayFont = DayFonts.STANDARD; AppStore.save(); AppStore.resetForTests(app)
        assertEquals("bewaarde keuze Standaard blijft", DayFonts.STANDARD, db.settings.dayFont)
        AppStore.resetAll()
        assertEquals("na Alles wissen", DayFonts.HAND, AppStore.dbRaw.settings.dayFont)
    }

    /** 30 dec: Alles wissen past met de knop Wissen boven een geopend toetsenbord (hier: een scherm van 420 hoog). */
    @Test @Config(qualifiers = "w390dp-h420dp-xhdpi")
    fun allesWissen_pastBovenToetsenbord() {
        SettingsGroups.allOpen = true
        rule.setContent { AppTheme { HabitApp() } }; rule.waitForIdle()
        rule.onAllNodesWithContentDescription("Settings").onFirst().performClick(); rule.waitForIdle()
        rule.onNodeWithTag("reset-knop").performScrollTo().performClick(); rule.waitForIdle(); rule.mainClock.advanceTimeBy(400)
        val h = rule.activity.window.decorView.height.toFloat()
        // niet afgeknipt gemeten: de echte plek, ook als iets buiten het scherm valt
        val sheetTop = rule.onNodeWithTag("reset-vraag").fetchSemanticsNode().positionInRoot.y
        val ja = rule.onNodeWithTag("reset-ja").fetchSemanticsNode().let { it.positionInRoot.y + it.size.height }
        assert(sheetTop > 0f) { "het blad past, met ruimte erboven: $sheetTop" }
        val jaH = rule.onNodeWithTag("reset-ja").fetchSemanticsNode().size.height
        assert(jaH >= with(rule.density) { 40.dp.toPx() }) { "knop Wissen op volle hoogte (niet platgedrukt): $jaH" }
        assert(ja <= h + .5f) { "knop Wissen in beeld: $ja > $h" }
        val sheetBottom = rule.onNodeWithTag("reset-vraag").fetchSemanticsNode().let { it.positionInRoot.y + it.size.height }
        assert(ja <= sheetBottom + .5f) { "knop Wissen valt niet buiten het blad: $ja > $sheetBottom" }
        val v = rule.activity.window.decorView; val bmp = android.graphics.Bitmap.createBitmap(v.width, v.height, android.graphics.Bitmap.Config.ARGB_8888); v.draw(android.graphics.Canvas(bmp))
        java.io.File(System.getProperty("user.dir"), "build/parity/reset-420.png").outputStream().use { bmp.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }
    }

    /** 30 dec (Techpainter): het kruisje wist de tekst en sluit het zoeken meteen, in Habits, Inspiratie en Voortgang. */
    @Test fun kruisje_wistEnSluitZoeken() {
        rule.setContent { AppTheme { HabitApp() } }; rule.waitForIdle()
        for ((t, field) in listOf("Habits" to "habits-zoekveld", "Inspiration" to "personen-zoekveld")) {
            tab(t)
            rule.onNodeWithTag(field).performClick(); rule.onNodeWithTag(field).performTextInput("wa"); rule.waitForIdle(); rule.mainClock.advanceTimeBy(500)
            rule.onNodeWithContentDescription("Clear search").performClick(); rule.waitForIdle(); rule.mainClock.advanceTimeBy(500)
            val n = rule.onNodeWithTag(field).fetchSemanticsNode()
            assertEquals("$t: leeg", "", n.config.getOrNull(androidx.compose.ui.semantics.SemanticsProperties.EditableText)?.text ?: "")
            assert(n.config.getOrNull(androidx.compose.ui.semantics.SemanticsProperties.Focused) != true) { "$t: niet meer actief" }
            assert(!Sticky.searchHolds()) { "$t: de zoekrij scrolt weer mee" }
        }
    }
}
