package app.habittracker


import android.Manifest
import android.app.AlarmManager
import android.app.Application
import android.app.NotificationManager
import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.semantics.SemanticsActions
import kotlinx.coroutines.launch
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.*
import androidx.compose.ui.unit.dp
import androidx.compose.ui.graphics.luminance
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import androidx.compose.ui.graphics.toArgb
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.time.LocalDate

/** Echte schermen in Robolectric: testchecklist van Techpainter zoveel mogelijk automatisch, plus schermafbeeldingen. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w400dp-h2600dp-xhdpi")
class AppUiTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    private val app: Application get() = ApplicationProvider.getApplicationContext()
    private val out = File(System.getProperty("user.dir"), "build/screenshots").apply { mkdirs() }
    private val db get() = AppStore.dbRaw
    private val today get() = today()
    private val wd get() = LocalDate.now(Reminders.zone).dayOfWeek.value

    @Before fun setUp() {
        DataFlow.exporting = false; DataFlow.importing = null; PersonBar.active = null; PersonBar.justAdded = null
        Ui.open.clear(); Ui.openPersons.clear(); Ui.overlay = null; Ui.day = null; Ui.taskEdit = null
        app.getSharedPreferences("habit-tracker", 0).edit().clear().commit(); app.getSharedPreferences("device-ui", 0).edit().clear().commit(); TopPin.reset()
        AppStore.resetForTests(app); db.setLang("nl"); Feedback.init(app)      // 5.5: een nieuwe installatie volgt de taal van het toestel; de tests zijn in het Nederlands
        Ui.clearHabitFilter(); Ui.fb = ""
        DoneMove.open = true      // 22 dec: in de app staat Gedaan standaard dicht; de tests werken met de open groep
        Backdrop.choice = null; TestClock.minute = null; Agenda.icsSource = null; SettingsGroups.allOpen = true; SettingsGroups.open = null; HabitCardState.open.clear(); HabitCardState.all = false      // 5.12: groepen in Instellingen open
        shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        val werk = db.categories.first { it.key == "work" }.id
        db.createHabit("Mail opruimen", "08:00", ALL_DAYS, werk).also { db.setActive(it.id, true) }
        db.createHabit("Wandelen", "12:30", ALL_DAYS, db.categories.first { it.key == "leisure" }.id).also { db.setActive(it.id, true) }
        db.createHabit("Water drinken", null, ALL_DAYS, null).also { db.setActive(it.id, true) }
        db.createHabit("Niet vandaag", "09:00", ALL_DAYS - wd, werk).also { db.setActive(it.id, true) }
        db.habits.first { it.key == "s11" }.active = true        // "Stuur iemand een lief bericht"
        AppStore.save()
    }
    private fun shot(name: String) {
        if (rule.mainClock.autoAdvance) rule.waitForIdle()
        val v = rule.activity.window.decorView
        val bmp = Bitmap.createBitmap(v.width, v.height, Bitmap.Config.ARGB_8888); v.draw(android.graphics.Canvas(bmp))
        File(out, "$name.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }
    private fun show() = rule.setContent { AppTheme { HabitApp() } }
    private fun tab(nl: String) {      // 22 dec: bij voorkeur het tabblad zelf (de tabbalk staat vast bovenaan); Instellingen is het tandwiel
        if (rule.onAllNodes(hasContentDescription(nl) and isTabRole()).fetchSemanticsNodes().isNotEmpty()) rule.onAllNodes(hasContentDescription(nl) and isTabRole()).onFirst().performClick()
        else rule.onAllNodesWithContentDescription(nl).onFirst().performClick()
    }
    private fun isTabRole() = androidx.compose.ui.test.SemanticsMatcher.expectValue(androidx.compose.ui.semantics.SemanticsProperties.Role, androidx.compose.ui.semantics.Role.Tab)      // 5.12: "Voortgang" is ook de naam van de voortgangsbalk

    @Test fun vandaag_alleenVandaagGepland_tijdEerst_afvinkenMetDoorstreep() {
        show()
        rule.onNodeWithText("Niet vandaag").assertDoesNotExist()
        rule.onNodeWithText("Mail opruimen").assertExists(); rule.onNodeWithText("Water drinken").assertExists()
        rule.onNodeWithText("Herinner mij vandaag").assertDoesNotExist(); rule.onNodeWithContentDescription("Herinneringen voor Wandelen").assertDoesNotExist()
        // volgorde op het scherm (standaard blokvolgorde): het kader met tijden op volgorde, daarna zonder tijdstip (eigen volgorde)
        val tops = listOf("Mail opruimen", "Wandelen", "Stuur iemand een lief bericht", "Water drinken").map { rule.onNodeWithText(it).fetchSemanticsNode().boundsInRoot.top }
        assertTrue("volgorde op scherm: $tops", tops == tops.sorted())
        shot("1-vandaag")
        rule.onNode(hasContentDescription("Wandelen") and hasClickAction()).performClick()
        rule.mainClock.advanceTimeBy(600)
        rule.onNode(hasContentDescription("Wandelen") and hasClickAction()).assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, "gedaan"))
        assertTrue(db.isChecked(db.habits.first { it.customName == "Wandelen" }.id, today))
        shot("1b-vandaag-afgevinkt")
        rule.onNode(hasContentDescription("Wandelen") and hasClickAction()).performClick()           // opnieuw tikken = ongedaan
        assertFalse(db.isChecked(db.habits.first { it.customName == "Wandelen" }.id, today))
        // 5.13: mappenfilter: voortgang rekent met de gekozen map
        rule.runOnIdle { db.setHabitFolder(db.habits.first { it.customName == "Mail opruimen" }.id, db.addFolder("Kantoor")!!.id); Ui.commit(app) }
        rule.onNodeWithContentDescription("Filter").performClick(); rule.onNode(hasTestTag("filter-map") and hasText("Kantoor")).performScrollTo().performClick(); rule.waitForIdle()
        assertEquals(1, Ui.hf.folders.size); back(); rule.onNodeWithTag("filtermenu").assertDoesNotExist()
        rule.onNodeWithText("Wandelen").assertDoesNotExist(); rule.onNodeWithText("0/1").assertExists(); rule.onNodeWithContentDescription("0 van 1 vandaag gedaan").assertExists()
    }

    @Test fun inspiratie_aanmaken_inactief_plusInVandaag_minWeer() {
        show(); tab("Habits")
        // 5.7: invoerbalk "Nieuwe habit"; de groene plus (of Enter) voegt toe, het veld blijft open en leeg; lege invoer doet niets
        val invoer = rule.onNodeWithTag("habits-zoekveld")
        val before = db.habits.size; invoer.performClick(); invoer.performImeAction(); rule.waitForIdle(); assertEquals("leeg: niets", before, db.habits.size)
        invoer.performTextInput("Mediteren"); invoer.performImeAction(); rule.waitForIdle()
        val h = db.habits.first { it.customName == "Mediteren" }; assertFalse("eerst inactief", h.active); assertEquals(NEW_FOLDER, h.folderId)
        assertEquals("leeg", "", invoer.fetchSemanticsNode().config[SemanticsProperties.EditableText].text)
        invoer.performTextInput("Lezen in bed"); invoer.performImeAction(); rule.waitForIdle()
        assertNotNull("Enter voegt ook toe", db.habits.firstOrNull { it.customName == "Lezen in bed" })
        invoer.performTextInput("mediteren"); invoer.performImeAction(); rule.waitForIdle()
        assertEquals("geen dubbele", 1, db.habits.count { it.name("nl").equals("mediteren", true) })
        rule.onAllNodesWithTag("treffer").onFirst().assert(hasText("Toegevoegd", substring = true))          // 5.12: de treffer staat al in je lijst
        shot("2a-nieuwe-habit")
        invoer.performTextClearance()
        rule.onNodeWithContentDescription("Op daglijst zetten: Mediteren").performScrollTo().performClick()
        assertTrue(db.habit(h.id)!!.active)
        rule.onNodeWithContentDescription("Van daglijst halen: Mediteren").assertExists()
        shot("2-inspiratie")
        tab("Dag"); rule.onNodeWithText("Mediteren").assertExists()
        tab("Habits"); rule.onNodeWithContentDescription("Van daglijst halen: Mediteren").performScrollTo().performClick()
        assertFalse(db.habit(h.id)!!.active); assertNotNull(db.habit(h.id))
        tab("Dag"); rule.onNodeWithText("Mediteren").assertDoesNotExist()
    }

    /** 5.7: daglijstknop omlijnd (36 dp); zonder dagen eerst het bewerkscherm, na opslaan met dagen staat de habit op de daglijst. */
    /** 5.12 (gelijk aan web): opengeklapte kaart met doel, dagknoppen, Once en potlood; licht en donker. */
    @Test fun p512_habitkaart_open_dagknoppenEnOnce() {
        val w = db.habits.first { it.customName == "Wandelen" }; w.goal = "30 minuten buiten"; w.icon = "🚶"
        val m = db.habits.first { it.customName == "Water drinken" }; db.setActive(m.id, false); m.days = setOf(1, 3); AppStore.save()
        show(); tab("Habits")
        rule.onNode(hasTestTag("hc-name") and hasText("Wandelen")).performScrollTo().performClick()
        rule.onNode(hasTestTag("hc-name") and hasText("Water drinken")).performScrollTo().performClick(); rule.waitForIdle()
        rule.onNodeWithText("30 minuten buiten").assertExists()
        rule.onAllNodesWithTag("dagknoppen").assertCountEquals(2)
        shot("p512-habitkaart-licht")
        // een dag uitzetten bij een geplande habit; Once staat er alleen als vandaag geen gekozen dag is
        val wd = db.weekday(today)
        rule.onAllNodesWithTag("dagknop-$wd").onFirst().performClick(); rule.waitForIdle()
        assertFalse(wd in db.habit(w.id)!!.days)
        rule.onAllNodesWithTag("once-knop").onFirst().assertExists().performClick(); rule.waitForIdle()
        assertTrue("Once zet hem vandaag in Dag", db.onceAdded(db.habit(w.id)!!, today))
        rule.runOnIdle { db.settings.theme = "dark"; Ui.commit(app) }; rule.waitForIdle()
        shot("p512-habitkaart-donker")
    }

    /** 5.12 (gelijk aan web): één zoekveld met uitleg en treffers, "al in je lijst" springt, map pauzeren, bewerken met Gepland. */
    @Test fun p512_habits_zoekveld_pauze_bewerken() {
        db.habits.removeAll { it.key == "w01" }; AppStore.save()
        show(); tab("Habits")
        val veld = rule.onNodeWithTag("habits-zoekveld")
        veld.performClick(); rule.waitForIdle()
        rule.onNodeWithTag("zoek-uitleg", useUnmergedTree = true).assertExists()                     // de eerste keer de uitleg over plakken
        shot("p512-habits-uitleg")
        veld.performTextInput("wa"); rule.waitForIdle()
        assertTrue("hoogstens 3 treffers", rule.onAllNodesWithTag("treffer").fetchSemanticsNodes().size in 1..3)
        rule.onNodeWithTag("toevoegen-rij").assertExists()
        shot("p512-habits-treffers")
        // een standaardhabit toevoegen met de plus
        val sh = STD_HABIT_BY_KEY.getValue("w01")
        veld.performTextClearance(); veld.performTextInput(sh.name.of("nl")); rule.waitForIdle()
        val voor = db.library().size
        rule.onAllNodesWithTag("treffer-plus").onFirst().performClick(); rule.waitForIdle()
        assertEquals(voor + 1, db.library().size); assertTrue(db.library().any { it.key == sh.key && !it.active })
        // "al in je lijst": springt naar de habit
        veld.performTextClearance(); veld.performClick(); veld.performTextInput("Wandelen"); rule.waitForIdle()      // 22 dec: na toevoegen blijft de zoektekst staan
        rule.onAllNodesWithTag("treffer").onFirst().assert(hasText("Toegevoegd", substring = true)).performClick(); rule.waitForIdle()
        assertNull(HabitJump.id)
        veld.performTextClearance(); rule.waitForIdle()
        // map pauzeren: Gepauzeerd en grijs; uit Dag
        val un = db.folders.first { it.system }
        rule.onAllNodesWithTag("map-pauze").onFirst().performSemanticsAction(SemanticsActions.OnClick); rule.waitForIdle()
        assertTrue(un.paused); rule.onAllNodesWithTag("map-gepauzeerd", useUnmergedTree = true).onFirst().assertExists()
        assertTrue("niet in Dag", db.todayHabits(today).none { db.isPausedHabit(it) })
        rule.runOnIdle { Ui.scroll?.let { kotlinx.coroutines.runBlocking { it.scrollTo(0) } } }
        shot("p512-habits-gepauzeerd")
        rule.onAllNodesWithTag("map-pauze").onFirst().performSemanticsAction(SemanticsActions.OnClick); rule.waitForIdle(); assertFalse(un.paused)
        // bewerken: Gepland-schakelaar en samenvatting, geen categorie
        card("Wandelen").performTouchInput { swipeRight(startX = centerX, endX = centerX + 500f) }; rule.waitForIdle()
        rule.onNodeWithTag("gepland-schakelaar").assertExists(); rule.onNodeWithTag("plan-samenvatting", useUnmergedTree = true).assertExists()
        rule.onNode(hasContentDescription("Categorie", substring = true) and hasClickAction()).assertDoesNotExist()
        shot("p512-habit-bewerken")
        rule.onNodeWithTag("gepland-schakelaar").performClick(); rule.waitForIdle()
        rule.onAllNodesWithText("✓  Opslaan").onLast().performClick(); rule.waitForIdle()
        assertFalse("Gepland uit", db.habits.first { it.customName == "Wandelen" }.active)
    }

    /** 5.12: afspraken uit de agenda van het toestel staan in Dag op hun tijd tussen de habits; hele dagen erboven; uit = weg. */
    @Test fun p512_agenda_inDag_opTijd_heleDag_uitZetten() {
        val z = java.time.ZoneId.systemDefault(); val d = java.time.LocalDate.parse(today)
        fun at(h: Int, m: Int) = d.atTime(h, m).atZone(z).toInstant().toEpochMilli()
        val utc0 = d.atStartOfDay(java.time.ZoneOffset.UTC).toInstant().toEpochMilli()
        Agenda.source = { _, _ -> listOf(AgRow(1, "Tandarts", "Centrum", false, at(10, 0), at(10, 30), null), AgRow(2, "Verjaardag Oma", "", true, utc0, utc0 + 86_400_000L, null)) }
        Agenda.set(app, true)
        try {
            show(); rule.waitForIdle()
            rule.onNodeWithTag("agenda-afspraak").performScrollTo().assertExists()
            rule.onNodeWithTag("agenda-hele-dag").assertExists()
            // tussen de habits: na Mail opruimen (08:00), voor Wandelen (12:30)
            fun top(t: String) = rule.onAllNodesWithText(t, substring = true).onFirst().fetchSemanticsNode().boundsInRoot.top
            val ag = rule.onNodeWithTag("agenda-afspraak").fetchSemanticsNode().boundsInRoot.top
            assertTrue(top("Mail opruimen") < ag && ag < top("Wandelen"))
            rule.onNodeWithTag("agenda-afspraak").performClick(); rule.waitForIdle()
            rule.onNodeWithText("Afspraak uit je agenda, 10:00 tot 10:30").assertExists()
            shot("p512-agenda-dag")
            // uit in Instellingen: weg uit Dag
            rule.onNodeWithContentDescription("Instellingen").performClick(); rule.waitForIdle()
            rule.onNodeWithTag("agenda-schakelaar").performScrollTo().assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, "aan"))
            rule.onNodeWithTag("agenda-stand", useUnmergedTree = true).assertExists()
            shot("p512-agenda-instellingen")
            rule.onNodeWithTag("agenda-schakelaar").performClick(); rule.waitForIdle()
            assertFalse(Agenda.on); tab("Dag"); rule.onNodeWithTag("agenda-afspraak").assertDoesNotExist()
        } finally { Agenda.source = null; Agenda.set(app, false) }
    }

    /** 5.12 (gelijk aan web): nu-lijn in Gepland, deadline bij een to-do (rood als hij voorbij is), balk Leef vandaag als. */
    @Test fun p512_dag_nuLijn_deadline_leefAls() {
        val t = db.addTask("Belastingaangifte", today)!!; t.deadline = java.time.LocalDate.parse(today).minusDays(1).toString()
        val u = db.addTask("Cadeau kopen", today)!!; u.deadline = java.time.LocalDate.parse(today).plusDays(3).toString(); AppStore.save()
        show(); rule.waitForIdle()
        rule.onNodeWithTag("nu-lijn").assertExists()
        val labels = rule.onAllNodesWithTag("taak-deadline-label").fetchSemanticsNodes().map { it.config[SemanticsProperties.ContentDescription].first() }
        assertTrue(labels.any { it.startsWith("Deadline voorbij") || it.contains("voorbij") }); assertEquals(2, labels.size)
        shot("p512-dag-nu-deadline")
        val darwin = db.persons.first { it.key == "darwin" }
        rule.runOnIdle { db.startOverride(darwin.id, today); Ui.commit(app) }; rule.waitForIdle()
        rule.onNodeWithTag("leef-als-balk").assertExists(); rule.onNodeWithTag("maskers").assertExists()
        rule.onNodeWithTag("agenda-afspraak").assertDoesNotExist()
        shot("p512-dag-leef-als")
    }

    /** 5.12 (gelijk aan web): Instellingen als groepen die je openklapt; er staat er één tegelijk open. */
    @Test fun p512_instellingen_groepenKlappen_eenTegelijk() {
        SettingsGroups.allOpen = false
        show(); tab("Instellingen"); rule.waitForIdle()
        rule.onNodeWithTag("lettertype").assertDoesNotExist()
        shot("p512-instellingen-dicht")
        rule.onNodeWithTag("groep-dag-kop").performClick(); rule.waitForIdle()
        rule.onNodeWithTag("lettertype").assertExists(); rule.onNodeWithTag("agenda-kaart").assertDoesNotExist()
        shot("p512-instellingen-dag")
        rule.onNodeWithTag("groep-gegevens-kop").performScrollTo().performClick(); rule.waitForIdle()
        rule.onNodeWithTag("lettertype").assertDoesNotExist(); rule.onNodeWithTag("exporteren").assertExists()
        rule.onNodeWithTag("groep-gegevens-kop").performScrollTo().performClick(); rule.waitForIdle()
        rule.onNodeWithTag("exporteren").assertDoesNotExist()
    }

    /** 5.12 (gelijk aan web): personen als glaskaarten met theatericoon en v-tje; habits zonder dagen of bewerken, tijd klein achter de naam. */
    @Test fun p512_inspiratie_kaarten_leefAlsStatus() {
        val darwin = db.persons.first { it.key == "darwin" }
        show(); tab("Inspiratie"); rule.waitForIdle()
        rule.onNodeWithContentDescription("Nieuwe persoon toevoegen").assertDoesNotExist()
        rule.onNodeWithText("Charles Darwin").performClick(); rule.waitForIdle()
        rule.onAllNodesWithTag("habit-titeltijd", useUnmergedTree = true).onFirst().assertExists()
        shot("p512-inspiratie")
        rule.runOnIdle { db.startOverride(darwin.id, today); Ui.commit(app) }; rule.waitForIdle()
        rule.onAllNodesWithContentDescription("Je leeft vandaag als Charles Darwin").onFirst().assertExists()
        rule.mainClock.autoAdvance = false; rule.mainClock.advanceTimeBy(500)
        shot("p512-inspiratie-leef-als")
        rule.mainClock.autoAdvance = true
    }

    /** 5.13 (gelijk aan web): achtergrond van een bekend persoon bij Leef als, beelden in de persoonskaart (kiezen, vastzetten), schuifjes in Instellingen. */
    @Test fun p513_achtergronden_leefAls_kiezenVastzetten_transparantie() {
        val darwin = db.persons.first { it.key == "darwin" }
        db.settings.bgCards = 40; db.startOverride(darwin.id, today); AppStore.save()
        show(); rule.waitForIdle()
        rule.waitUntil(5000) { rule.onAllNodesWithTag("achtergrond", useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty() }      // het beeld laadt op de achtergrond
        rule.onNodeWithTag("achtergrond", useUnmergedTree = true).assertExists()
        shot("p513-dag-achtergrond")
        tab("Inspiratie"); rule.onNodeWithText("Charles Darwin").performClick(); rule.waitForIdle()
        rule.onNodeWithTag("dagdeel-achtergronden").performScrollTo().assertExists()
        val n = (1..9).first { rule.onAllNodesWithTag("achtergrond-$it").fetchSemanticsNodes().isNotEmpty() }
        rule.onNodeWithTag("achtergrond-$n").performClick(); rule.waitForIdle()
        assertEquals(n - 1, Backdrop.choice!!.i); assertFalse(Backdrop.choice!!.pinned)
        rule.onNodeWithTag("achtergrond-nu").performClick(); rule.waitForIdle()
        assertTrue("tweede tik zet vast", Backdrop.choice!!.pinned)
        rule.onNodeWithText("vast", substring = true, useUnmergedTree = true).assertExists()
        shot("p513-persoon-achtergronden")
        rule.onNodeWithTag("achtergrond-nu").performClick(); rule.waitForIdle(); assertNull("nog een tik maakt los", Backdrop.choice)
        rule.onNodeWithContentDescription("Instellingen").performClick(); rule.waitForIdle()
        rule.onNodeWithTag("bg-cards").performScrollTo().assertExists(); rule.onNodeWithTag("app-achtergrond").assertExists()
        shot("p513-instellingen-achtergrond")
        rule.onNodeWithTag("transparantie-herstel").performScrollTo().performClick(); rule.waitForIdle()
        assertEquals(0, db.settings.bgCards); assertEquals(20, db.settings.bgImage)
    }

    /** 5.13 (gelijk aan web): tik op de avatar = icoonkiezer met bovenin Avatar of Icoon; een gekozen icoon gaat voor de avatar. */
    @Test fun p513_avatarOfIcoon() {
        val darwin = db.persons.first { it.key == "darwin" }
        show(); tab("Inspiratie")
        rule.onAllNodesWithTag("persoon-avatar").filter(hasAnyAncestor(hasTestTag("persoon-kaart") and hasAnyDescendant(hasText("Charles Darwin")))).onFirst().performClick(); rule.waitForIdle()
        // 22 dec: venster met de tabs Avatar en Emoji; een emoji kiezen zet het icoon voorop
        rule.onNodeWithTag("tab-avatar").assertExists(); rule.onNodeWithTag("tab-emoji").performClick(); rule.waitForIdle()
        rule.runOnIdle { db.setPersonEmoji(darwin.id, "🐢") }
        assertTrue(db.person(darwin.id)!!.iconFirst)
        db.setPersonEmoji(darwin.id, null); assertFalse("geen icoon = de avatar weer", db.person(darwin.id)!!.iconFirst)
    }

    /** 5.13 (gelijk aan web, 20 dec): nu-lijn boven het kader, op de grens tussen twee habits of onder het kader; ingedrukte lijn tussen regels. */
    @Test fun p513_nuLijn_bovenTussenOnder_ingedrukteLijn() {
        TestClock.minute = 5 * 60
        show(); rule.waitForIdle()
        val card = rule.onNode(hasContentDescription("Habits met een tijd", substring = true)).fetchSemanticsNode().boundsInRoot
        var nu = rule.onNodeWithTag("nu-lijn").fetchSemanticsNode().boundsInRoot
        assertTrue("voor de eerste: boven het kader", nu.bottom <= card.top + 1f)
        assertTrue("ingedrukte lijn tussen de regels", rule.onAllNodesWithTag("tijd-scheiding", useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty())
        shot("p513-dag-nu-boven")
        rule.runOnIdle { TestClock.minute = 10 * 60 }; rule.waitForIdle()
        nu = rule.onNodeWithTag("nu-lijn").fetchSemanticsNode().boundsInRoot
        val card2 = rule.onNode(hasContentDescription("Habits met een tijd", substring = true)).fetchSemanticsNode().boundsInRoot
        assertTrue("ertussen: binnen het kader, neemt geen ruimte in", nu.top > card2.top && nu.bottom < card2.bottom)
        assertEquals("kader even hoog als zonder nu-lijn", card.height, card2.height, 2f)
        shot("p513-dag-nu-tussen")
        rule.runOnIdle { TestClock.minute = 23 * 60 }; rule.waitForIdle()
        nu = rule.onNodeWithTag("nu-lijn").fetchSemanticsNode().boundsInRoot
        val card3 = rule.onNode(hasContentDescription("Habits met een tijd", substring = true)).fetchSemanticsNode().boundsInRoot
        assertTrue("na de laatste: onder het kader", nu.top >= card3.bottom - 1f)
        rule.runOnIdle { TestClock.minute = 10 * 60; db.settings.theme = "dark"; Ui.commit(app) }; rule.waitForIdle()
        shot("p513-dag-nu-tussen-donker")
    }

    /** 22 dec (Techpainter): in Compact valt de nu-lijn nooit over de tekst van een regel, ook niet bij een lange naam, een to-do of een afspraak. */
    @Test fun p513_nuLijn_compact_nooitOverDeTekst() {
        val d = today.replace("-", "")
        db.createHabit("Een heel lange naam die zeker over twee regels doorloopt in Dag", "10:30", ALL_DAYS, null).also { db.setActive(it.id, true) }
        db.addTask("Bellen", today, "11:00")
        Agenda.icsSource = { listOf("BEGIN:VCALENDAR", "BEGIN:VEVENT", "UID:n1", "SUMMARY:Overleg", "LOCATION:Kantoor", "DTSTART:${d}T113000", "DTEND:${d}T120000", "END:VEVENT", "END:VCALENDAR").joinToString("\r\n") }
        Agenda.version++
        db.settings.dayView = "compact"; AppStore.save()
        show()
        for (font in listOf("hand", "standard")) for (min in listOf(9 * 60, 10 * 60 + 45, 11 * 60 + 15, 11 * 60 + 45)) {
            rule.runOnIdle { db.settings.dayFont = font; TestClock.minute = min; Ui.commit(app) }; rule.waitForIdle()
            val pill = rule.onNodeWithTag("nu-lijn").fetchSemanticsNode().boundsInRoot
            // de namen van habits en to-do's hebben in Compact 10 dp ruimte boven en onder binnen hun vak: die hoort niet bij de tekst zelf
            val pad = 10f * rule.density.density
            val texts = rule.onAllNodes(hasText("Wandelen") or hasText("lange naam", substring = true) or hasText("Bellen") or hasText("Overleg") or hasText("Mail opruimen"), useUnmergedTree = true)
                .fetchSemanticsNodes().map { n -> val r = n.boundsInRoot; val inset = if (n.config.getOrNull(SemanticsProperties.Text)?.any { it.text == "Overleg" } == true) 0f else pad
                    androidx.compose.ui.geometry.Rect(r.left, r.top + inset, r.right, r.bottom - inset) }
            val band = 9f * rule.density.density            // de pil zelf is 18 dp hoog, midden op de lijn
            for (t in texts) assertTrue("$font ${min / 60}:${min % 60}: nu-lijn ($pill) niet over tekst ($t)",
                t.bottom <= pill.center.y - band + 1f || t.top >= pill.center.y + band - 1f)
            if (min == 10 * 60 + 45) shot("p513-nu-lijn-compact-$font")
        }
    }

    /** 22 dec (Techpainter): de tekst van to-do's begint op dezelfde plek als die van de habits; met iconen achter het icoonvak, zonder iconen aan de rand. */
    @Test fun p513_todos_opEenLijnMetHabits() {
        db.addTask("Brood halen", today); AppStore.save()
        show()
        fun left(t: String) = rule.onAllNodesWithText(t, useUnmergedTree = true).fetchSemanticsNodes().first().boundsInRoot.left
        val icoon = left("Stuur iemand een lief bericht")
        assertEquals("met iconen", icoon, left("Brood halen"), 1f); assertEquals(icoon, left("Water drinken"), 1f)
        rule.runOnIdle { db.habits.first { it.key == "s11" }.icon = null; Ui.commit(app) }; rule.waitForIdle()
        assertEquals("zonder iconen", left("Water drinken"), left("Brood halen"), 1f)
        assertTrue("zonder iconen aan de rand", left("Brood halen") < icoon - 10f)
    }

    /** 5.13 (gelijk aan web): naar links vegen in Dag toont een rode knop; die haalt de habit alleen uit vandaag, met Ongedaan maken. */
    @Test fun p513_dag_vegenHaaltUitVandaag_ongedaan() {
        val w = db.habits.first { it.customName == "Wandelen" }
        show()
        rule.onNodeWithText("Wandelen").performTouchInput { swipeLeft(startX = centerX, endX = centerX - 500f) }; rule.waitForIdle()
        shot("p513-dag-vegen")
        rule.onNodeWithContentDescription("${trl("nl", "swipe_remove")}: Wandelen").performClick(); rule.waitForIdle()
        rule.onNodeWithText("Wandelen").assertDoesNotExist(); assertNotNull("blijft in Habits", db.habit(w.id)); assertTrue(today in db.habit(w.id)!!.skipDates)
        assertEquals(trl("nl", "habit_removed_today"), Ui.snack.currentSnackbarData?.visuals?.message)
        rule.runOnIdle { Ui.snack.currentSnackbarData?.performAction() }; rule.waitForIdle()
        rule.onNodeWithText("Wandelen").assertExists(); assertFalse(today in db.habit(w.id)!!.skipDates)
    }

    /** 30 dec (Techpainter): een to-do met een tijd in Dag verwijder je ook met naar links vegen, met Ongedaan maken. */
    @Test fun p514_dag_geplandeTodo_vegenVerwijdert_ongedaan() {
        db.addTask("Fietsenmaker bellen", today, "11:00"); AppStore.save()
        show()
        rule.onNodeWithText("Fietsenmaker bellen").performScrollTo().performTouchInput { swipeLeft(startX = centerX, endX = centerX - 500f) }; rule.waitForIdle()
        rule.onNodeWithContentDescription(trl("nl", "delete_0").replace("{0}", "Fietsenmaker bellen")).performClick(); rule.waitForIdle()
        rule.onNodeWithText("Fietsenmaker bellen").assertDoesNotExist(); assertTrue(db.tasks.none { it.text == "Fietsenmaker bellen" })
        rule.runOnIdle { Ui.snack.currentSnackbarData?.performAction() }; rule.waitForIdle()
        assertTrue("terug na Ongedaan maken", db.tasks.any { it.text == "Fietsenmaker bellen" })
    }

    /** 30 dec (Techpainter): een to-do met een tijd bewerk je in Dag op zijn eigen plek. */
    @Test fun p514_dag_geplandeTodo_bewerkenOpDePlek() {
        db.addTask("Fietsenmaker bellen", today, "11:00"); AppStore.save()
        show()
        rule.onNodeWithText("Fietsenmaker bellen").performScrollTo().performClick(); rule.waitForIdle()
        val field = rule.onNode(hasSetTextAction() and hasText("Fietsenmaker bellen")); field.assertExists(); shot("p514-todo-bewerken")
        field.performTextReplacement("Fietsenmaker mailen"); rule.onNodeWithText("✓  " + trl("nl", "save")).performClick(); rule.waitForIdle()
        assertTrue(db.tasks.any { it.text == "Fietsenmaker mailen" && it.dueTime == "11:00" })
        rule.onNodeWithText("Fietsenmaker mailen").assertExists()
    }

    /** 31 dec (Techpainter): met de maskers in de bovenbalk past "terug naar vandaag" nog op dezelfde regel als de datum en de pijltjes. */
    @Test fun terugNaarVandaag_opDezelfdeRegel_metMaskers() {
        val kant = db.persons.first { it.key == "kant" }; db.startOverride(kant.id, today); db.endOverride(); AppStore.save()
        show(); rule.onNodeWithTag("maskers").assertExists()
        for (d in 1..9) {
            rule.runOnIdle { Ui.day = java.time.LocalDate.parse(today).plusDays(d.toLong()).toString() }; rule.waitForIdle()
            val terug = rule.onNodeWithContentDescription(trl("nl", "back_to_today")).fetchSemanticsNode().boundsInRoot
            val volgende = rule.onNodeWithContentDescription(trl("nl", "next_day")).fetchSemanticsNode().boundsInRoot
            assertEquals("dag +$d op één regel", volgende.center.y, terug.center.y, 4f)
        }
        shot("p531-datum-terug-naar-vandaag")
    }

    /** 31 dec (Techpainter): het theatericoon bij een persoon zet Leef als aan en uit (met Ongedaan maken) en klapt de kaart niet open. */
    @Test fun theatericoon_zetLeefAlsAanEnUit_kaartBlijftDicht() {
        val darwin = db.persons.first { it.key == "darwin" }; db.persons.remove(darwin); db.persons.add(0, darwin); db.settings.personSort = "manual"; AppStore.save()
        show(); tab("Inspiratie")
        val icoon = rule.onAllNodesWithTag("leef-als-status").onFirst()
        icoon.performScrollTo().performClick(); rule.waitForIdle()
        assertEquals("aan", darwin.id, db.lastPerson()?.id)
        assertFalse("kaart blijft dicht", darwin.id in Ui.openPersons)
        icoon.assertContentDescriptionEquals("Je leeft vandaag als Charles Darwin")
        icoon.performClick(); rule.waitForIdle()
        assertNull("weer uit", db.lastPerson())
        rule.onNodeWithText(trl("nl", "undo")).performClick(); rule.waitForIdle()
        assertEquals("ongedaan: weer aan", darwin.id, db.lastPerson()?.id)
    }

    /** 31 dec (Techpainter): Ongesorteerd veeg je naar rechts om alleen de kleur te kiezen; de naam ligt vast, verwijderen kan niet. */
    @Test fun ongesorteerd_veegRechts_alleenKleur() {
        show(); tab("Habits")
        val kop = rule.onAllNodes(hasText("Ongesorteerd") and hasAnyAncestor(hasTestTag("map-kop")), useUnmergedTree = true).onFirst()
        kop.performScrollTo().performTouchInput { down(androidx.compose.ui.geometry.Offset(20f, centerY)); repeat(10) { moveBy(androidx.compose.ui.geometry.Offset(50f, 0f), 16) }; up() }; rule.waitForIdle()
        rule.onAllNodesWithText("✓").onFirst().assertExists()
        rule.onAllNodes(hasSetTextAction() and hasText("Ongesorteerd")).assertCountEquals(0)      // geen naamveld
        rule.onAllNodesWithContentDescription(trl("nl", "folder_colour"), substring = true).onFirst().performClick(); rule.waitForIdle()
        rule.onAllNodesWithContentDescription(pastelName(PASTELS[1])).onFirst().performClick(); rule.waitForIdle()
        rule.onAllNodesWithText("✓").onFirst().performClick(); rule.waitForIdle()
        val h = db.habits.first { it.customName == "Wandelen" }
        assertEquals("habits in Ongesorteerd krijgen de kleur", PASTELS[1], db.habitColor(h))
        kop.performTouchInput { swipeLeft(startX = centerX, endX = centerX - 500f) }; rule.waitForIdle()
        assertTrue("Ongesorteerd blijft", db.folders.any { it.system })
    }

    /** 30 dec (Techpainter): Tijd, Dag en Deadline staan op één regel, ook op een smal scherm en met beide kruisjes erbij. */
    @Test @Config(qualifiers = "w360dp-h2600dp-xhdpi")
    fun p514_todoBewerken_tijdDagDeadline_eenRegel() {
        db.addTask("Fietsenmaker bellen", today, "11:00")!!.deadline = java.time.LocalDate.parse(today).plusDays(3).toString(); AppStore.save()
        show()
        rule.onNodeWithText("Fietsenmaker bellen").performScrollTo().performClick(); rule.waitForIdle()
        val tijd = rule.onNodeWithContentDescription("Tijd 11:00").fetchSemanticsNode().boundsInRoot
        val dl = rule.onNodeWithTag("taak-deadline").fetchSemanticsNode().boundsInRoot
        val wis = rule.onNodeWithContentDescription(trl("nl", "remove_deadline")).fetchSemanticsNode().boundsInRoot
        assertEquals("op één regel", tijd.center.y, dl.center.y, 3f)
        assertTrue("kruisje van de deadline in beeld: ${wis.right}", wis.right <= rule.activity.window.decorView.width + .5f)
        shot("p514-todo-regel-smal")
    }

    /** 5.13 (gelijk aan web): onder Leef als een regel met je eigen afspraken; tikken gaat (met de Apple TV-overgang) naar Jezelf. */
    @Test fun p513_leefAls_regelJezelf_tvOvergang() {
        val d = today.replace("-", "")
        Agenda.icsSource = { listOf("BEGIN:VCALENDAR", "BEGIN:VEVENT", "UID:j1", "SUMMARY:Tandarts", "DTSTART:${d}T150000", "END:VEVENT", "END:VCALENDAR").joinToString("\r\n") }
        Agenda.version++
        val darwin = db.persons.first { it.key == "darwin" }; db.startOverride(darwin.id, today); AppStore.save()
        show(); rule.waitForIdle()
        rule.onNodeWithText("Tandarts").assertDoesNotExist()                 // bij Leef als geen eigen afspraken in de lijst
        rule.onNodeWithTag("mezelf-regel").performScrollTo().assert(hasText("1 afspraak vandaag bij Jezelf ›"))
        shot("p513-regel-jezelf")
        rule.mainClock.autoAdvance = false
        rule.onNodeWithTag("mezelf-regel").performClick()
        // 31 dec (Techpainter): alles begint tegelijk bij de tik: meteen Jezelf, en de groepen komen binnen terwijl foto en teksten vagen
        rule.mainClock.advanceTimeBy(200); assertNull("meteen Jezelf", db.overridePerson(today))
        rule.mainClock.advanceTimeBy(1500); rule.mainClock.autoAdvance = true; rule.waitForIdle()
        rule.onNodeWithText("Tandarts").assertExists()
    }

    /** 5.13 (gelijk aan web): de agendaschakelaar en een getypte habit geven een melding met Ongedaan. */
    @Test fun p513_habits_meldingenMetOngedaan() {
        val m = db.habits.first { it.customName == "Water drinken" }; db.setActive(m.id, false); AppStore.save()
        show(); tab("Habits")
        rule.onNodeWithContentDescription("Op daglijst zetten: Water drinken", substring = true).performScrollTo().performClick(); rule.waitForIdle()
        assertTrue(db.habit(m.id)!!.active); assertEquals(trl("nl", "schedule_activated"), Ui.snack.currentSnackbarData?.visuals?.message)
        rule.runOnIdle { Ui.snack.currentSnackbarData?.performAction() }; rule.waitForIdle()
        assertFalse("ongedaan", db.habit(m.id)!!.active)
        val invoer = rule.onNodeWithTag("habits-zoekveld")
        invoer.performTextInput("Schaken 20:00"); invoer.performImeAction(); rule.waitForIdle()
        assertTrue(db.habits.first { it.customName == "Schaken" }.active)
        assertEquals(trl("nl", "0_added").replace("{0}", "Schaken"), Ui.snack.currentSnackbarData?.visuals?.message)
        rule.runOnIdle { Ui.snack.currentSnackbarData?.performAction() }; rule.waitForIdle()
        assertNull("ongedaan", db.habits.firstOrNull { it.customName == "Schaken" })
    }

    /** 5.13 (gelijk aan web): zoeken in Inspiratie: tik op iemand die je al hebt = naar die persoon; tik op de naam van een rolmodel = toevoegen en erheen. */
    @Test fun p513_inspiratie_zoeken_springen_toevoegenOpNaam() {
        show(); tab("Inspiratie")
        val veld = rule.onNodeWithTag("personen-zoekveld")
        veld.performClick(); veld.performTextInput("Kant"); rule.mainClock.advanceTimeBy(800); rule.waitForIdle()
        val kant = db.persons.first { it.key == "kant" }
        rule.onNodeWithTag("rolmodel-${kant.id}").performClick(); rule.mainClock.advanceTimeBy(1200); rule.waitForIdle()
        assertEquals(listOf(kant.id), Ui.openPersons.toList())
        veld.performClick(); veld.performTextInput("Pieter Zeeman"); rule.mainClock.advanceTimeBy(800); rule.waitForIdle()
        rule.onAllNodes(hasTestTag("rolmodel-treffers")).onFirst().assertExists()
        rule.onNode(hasText("Pieter Zeeman", substring = true) and hasAnyAncestor(hasTestTag("rolmodel-treffers"))).performClick(); rule.mainClock.advanceTimeBy(1200); rule.waitForIdle()
        val zeeman = db.persons.first { it.name("nl") == "Pieter Zeeman" }
        assertEquals("toegevoegd en open", listOf(zeeman.id), Ui.openPersons.toList())
        assertEquals(trl("nl", "0_added").replace("{0}", "Pieter Zeeman"), Ui.snack.currentSnackbarData?.visuals?.message)
    }

    /** 22 dec (wens van Techpainter): tik op de avatar = venster met de tabs Avatar en Emoji; Persoon bewerken met een inklapbaar vak Avatar en achtergrond. */
    @Test @Config(qualifiers = "w400dp-h860dp-xhdpi")
    fun p513_avatarVenster_tabs_enPersoonBewerken() {
        val darwin = db.persons.first { it.key == "darwin" }
        show(); tab("Inspiratie")
        rule.onAllNodesWithTag("persoon-avatar").onFirst().performClick(); rule.waitForIdle()
        rule.onNodeWithTag("avatar-venster").assertExists(); rule.onNodeWithTag("tab-avatar").assertIsSelected()
        rule.onNodeWithTag("avatar-foto").assertExists(); rule.onNodeWithTag("avatar-gebruik").assertExists()
        shotAll("p513-avatar-venster-avatar")
        rule.onNodeWithTag("tab-emoji").performClick(); rule.waitForIdle(); shotAll("p513-avatar-venster-emoji")
        rule.onNodeWithTag("tab-avatar").performClick(); rule.onNodeWithTag("avatar-gebruik").performClick(); rule.waitForIdle()
        rule.onNodeWithTag("avatar-venster").assertDoesNotExist(); assertFalse(db.person(darwin.id)!!.iconFirst)
        // Persoon bewerken: naar rechts vegen op de kop; onder naam en omschrijving het vak Avatar en achtergrond (dicht), open met de achtergrond meteen zichtbaar
        rule.onAllNodesWithTag("persoon-kop").onFirst().performTouchInput { swipeRight(startX = centerX, endX = centerX + 500f) }; rule.waitForIdle()
        rule.onNodeWithTag("avatar-achtergrond-uitklap").performScrollTo().assertExists(); rule.onNodeWithTag("avatar-rij").assertDoesNotExist()
        shot("p513-persoon-bewerken-dicht")
        rule.onNodeWithTag("avatar-achtergrond-uitklap").performClick(); rule.waitForIdle()
        rule.onNodeWithTag("avatar-rij").assertExists(); rule.onNodeWithTag("achtergrond-rij").assertExists()
        rule.onNodeWithTag("avatar-achtergrond-uitklap").performScrollTo(); shot("p513-persoon-bewerken-open")
        // de avatar naast het naamveld opent hetzelfde venster
        rule.onNodeWithTag("bewerk-avatar").performScrollTo().performClick(); rule.waitForIdle()
        rule.onNodeWithTag("avatar-venster").assertExists(); rule.onNodeWithTag("tab-emoji").assertExists()
    }

    /** 30 dec (Techpainter): bij een bekend persoon staan de meegeleverde achtergronden in de vakjes; weghalen ontkoppelt echt, terugzetten kan. */
    @Test @Config(qualifiers = "w400dp-h860dp-xhdpi")
    fun p514_achtergrondkiezer_bekendPersoon() {
        // 31 dec: Darwin bovenaan (eigen volgorde), zodat de bovenste kaart een bekend persoon met meegeleverde foto's is
        val darwin = db.persons.first { it.key == "darwin" }; db.persons.remove(darwin); db.persons.add(0, darwin); db.settings.personSort = "manual"; AppStore.save()
        val n = FAMOUS_BG.getValue(darwin.key!!).size
        assertEquals(n, Backdrop.rowFor(app, darwin).size)
        show(); tab("Inspiratie")
        fun edit() {
            rule.onAllNodesWithTag("persoon-kop").onFirst().performTouchInput { swipeRight(startX = centerX, endX = centerX + 500f) }; rule.waitForIdle()
            rule.onNodeWithTag("avatar-achtergrond-uitklap").performScrollTo().performClick(); rule.waitForIdle()
        }
        edit()
        for (k in 0 until n) rule.onNodeWithTag("achtergrond-weg-$k", useUnmergedTree = true).assertExists()       // elk vakje met een foto heeft Weg
        rule.onNodeWithTag("achtergrond-rij").performScrollTo(); shot("p514-achtergrondkiezer-bekend")
        rule.onNodeWithTag("achtergrond-weg-0", useUnmergedTree = true).performClick(); rule.waitForIdle()
        rule.onNodeWithTag("achtergrond-weg-0", useUnmergedTree = true).assertDoesNotExist()
        rule.onNodeWithTag("persoon-bevestigen").performScrollTo().performClick(); rule.waitForIdle()
        val row = Backdrop.rowFor(app, darwin)
        assertEquals("een foto minder", n - 1, row.size); assertFalse("de eerste is echt weg", Backdrop.famousAt(darwin, 0) in row)
        // terugzetten
        edit(); rule.onNodeWithTag("achtergrond-terug").performScrollTo().performClick(); rule.waitForIdle()
        rule.onNodeWithTag("persoon-bevestigen").performScrollTo().performClick(); rule.waitForIdle()
        assertEquals(n, Backdrop.rowFor(app, darwin).size)
    }

    /** 5.13 (wens van Techpainter): een lokale agenda als .ics-bestand (bijvoorbeeld Fossify) staat in Dag, ook zonder toegang tot de agenda van Android. */
    @Test fun p513_agenda_icsBestand_inDag() {
        val d = today.replace("-", "")
        Agenda.icsSource = { listOf("BEGIN:VCALENDAR", "BEGIN:VEVENT", "UID:f1", "SUMMARY:Fietsenmaker", "DTSTART:${d}T100000", "DTEND:${d}T103000", "END:VEVENT",
            "BEGIN:VEVENT", "UID:f2", "SUMMARY:Verjaardag", "DTSTART;VALUE=DATE:$d", "END:VEVENT", "END:VCALENDAR").joinToString("\r\n") }
        Agenda.version++; db.addTask("Bellen", today, "11:00")
        show(); rule.waitForIdle()
        rule.onNodeWithText("Fietsenmaker").performScrollTo().assertExists()
        rule.onNodeWithTag("agenda-afspraak").assertExists()
        // 22 dec (Techpainter): afspraken in het lettertype van Dag, ook voor de hele dag
        fun family(text: String): androidx.compose.ui.text.font.FontFamily? { val l = mutableListOf<androidx.compose.ui.text.TextLayoutResult>()
            rule.onNodeWithText(text).fetchSemanticsNode().config[androidx.compose.ui.semantics.SemanticsActions.GetTextLayoutResult].action!!.invoke(l); return l.first().layoutInput.style.fontFamily }
        rule.runOnIdle { db.settings.dayFont = "hand"; Ui.commit(app) }; rule.waitForIdle()
        assertEquals(DayFonts.family("hand"), family("Fietsenmaker")); assertEquals(DayFonts.family("hand"), family("Verjaardag"))
        // 22 dec (Techpainter): de tijd van een afspraak op één lijn met de tijden van de habits; Cal op dezelfde plek, ook voor de hele dag (zonder "Hele dag")
        rule.onNodeWithText("Hele dag").assertDoesNotExist()
        for (v in listOf("compact", "large")) {
            rule.runOnIdle { db.settings.dayView = v; Ui.commit(app) }; rule.waitForIdle()
            fun r(t: String) = rule.onAllNodesWithText(t, useUnmergedTree = true).fetchSemanticsNodes().map { it.boundsInRoot }
            assertEquals("$v: tijd afspraak gelijk met habit", r("08:00").first().right, r("10:00").first().right, 1f)
            // geen chip Cal meer; de namen van afspraken beginnen op dezelfde plek als die van de habits (ook voor de hele dag)
            rule.onNodeWithText("Cal").assertDoesNotExist()
            // de habits hier hebben geen icoon: alleen de afspraak heeft er een, de habits en de to-do schuiven niet op
            val x = r("Mail opruimen").first().left
            assertTrue("$v: alleen de afspraak met icoon", r("Fietsenmaker").first().left > x + 10f); assertEquals("$v: to-do aan de rand", x, r("Bellen").first().left, 1f)
            // met een icoon bij een habit: alles in hetzelfde icoonvak, de namen op één lijn
            rule.runOnIdle { db.habits.first { it.customName == "Mail opruimen" }.icon = "📬"; Ui.commit(app) }; rule.waitForIdle()
            val y = r("Mail opruimen").first().left
            assertEquals("$v: afspraak op één lijn", y, r("Fietsenmaker").first().left, 1f); assertEquals("$v: hele dag op één lijn", y, r("Verjaardag").first().left, 1f)
            assertEquals("$v: to-do met tijd op één lijn", y, r("Bellen").first().left, 1f)
            rule.runOnIdle { db.habits.first { it.customName == "Mail opruimen" }.icon = null; Ui.commit(app) }; rule.waitForIdle()
        }
        rule.onNodeWithContentDescription("Instellingen").performClick(); rule.waitForIdle()
        rule.onNodeWithTag("agenda-ics-bestand").performScrollTo().assertExists(); rule.onNodeWithTag("agenda-ics-map").assertExists()
        shot("p513-agenda-ics-instellingen")
    }

    /** 5.12 (gelijk aan web): de schakelaar zonder dagen zet de habit op alle dagen aan; uit onthoudt de dagen. */
    @Test fun p512_schakelaar_zonderDagenAlleDagen_uitOnthoudtDagen() {
        val h = db.habits.first { it.customName == "Wandelen" }; db.setActive(h.id, false)
        h.days = emptySet(); AppStore.save()
        show(); tab("Habits")
        val knop = rule.onNodeWithContentDescription("Op daglijst zetten: Wandelen").performScrollTo()
        val r = knop.fetchSemanticsNode().boundsInRoot; assertEquals("tikvlak 52 (gelijk aan web)", px(52f), r.width, 1.5f)
        knop.performClick(); rule.waitForIdle()
        assertTrue("aan", db.habit(h.id)!!.active); assertEquals(ALL_DAYS, db.habit(h.id)!!.days)
        rule.onNodeWithContentDescription("Van daglijst halen: Wandelen").performScrollTo().performClick(); rule.waitForIdle()
        assertFalse(db.habit(h.id)!!.active); assertEquals("dagen onthouden", ALL_DAYS, db.formDays(db.habit(h.id)!!))
    }

    @Test fun inspiratie_vegenLinksToontVerwijderknop_undo_rechtsBewerkt_omlaagNiets() {
        show(); tab("Habits")
        val id = db.habits.first { it.customName == "Wandelen" }.id
        rule.onNodeWithText("Wandelen").performScrollTo()
        rule.onNodeWithText("Wandelen").performTouchInput { swipeDown() }; rule.waitForIdle(); assertNotNull("omlaag vegen verwijdert niets", db.habit(id))
        rule.onNodeWithText("Wandelen").performScrollTo()
        rule.onNodeWithText("Wandelen").performTouchInput { swipe(center, center + androidx.compose.ui.geometry.Offset(-300f, 260f), 250) }
        rule.waitForIdle(); assertNotNull("schuin vegen verwijdert niets", db.habit(id))
        rule.onNodeWithText("Wandelen").performTouchInput { swipeLeft(startX = centerX, endX = centerX - 700f) }
        rule.waitForIdle(); assertNotNull("een veeg alleen verwijdert nooit", db.habit(id))
        rule.onNodeWithContentDescription("Verwijder Wandelen").performClick(); rule.waitForIdle()
        assertNull(db.habit(id))
        rule.onNodeWithText("Ongedaan maken").performClick(); rule.waitForIdle()
        assertNotNull(db.habit(id)); assertTrue(db.habit(id)!!.active)
        rule.onNodeWithText("Wandelen").performScrollTo().performTouchInput { swipeRight(startX = centerX, endX = centerX + 500f) }
        rule.waitForIdle(); rule.onNode(editPane).assertExists(); rule.onNodeWithText("Habit bewerken").assertDoesNotExist()      // 5.5: geen titel
        shot("3-bewerken")
    }

    /** Sleep een habit (lang indrukken) naar het midden van een doel. */
    private fun drag(text: String, toDesc: String) {
        val from = rule.onNodeWithText(text).fetchSemanticsNode().boundsInRoot
        val to = rule.onNodeWithContentDescription(toDesc).fetchSemanticsNode().boundsInRoot
        rule.onNodeWithText(text).performTouchInput {
            down(center); advanceEventTime(1000)
            val dy = to.center.y - from.center.y
            for (k in 1..12) moveBy(androidx.compose.ui.geometry.Offset(0f, dy / 12))
            up()
        }
        rule.waitForIdle()
    }

    @Test fun inspiratie_nieuweMap_slepenNaarMap_eruitHalen_categorieBlijft() {
        db.userFolders().forEach { db.deleteFolder(it.id) }
        val h = db.createInInspiration("Mediteren", null, ALL_DAYS, db.categories.first { it.key == "work" }.id)
        db.habits.filter { it.id != h.id }.forEach { it.inLibrary = false }; AppStore.save()      // korte lijst: de map past op het scherm
        show(); tab("Habits")
        assertEquals("nieuw in Inspiratie = Ongesorteerd", NEW_FOLDER, h.folderId)
        rule.onNodeWithContentDescription("Nieuwe map").performClick()                              // icoon naast de zoekbalk
        rule.onNode(hasSetTextAction() and hasText("Map naam")).performTextInput("Ochtend"); rule.onAllNodesWithText("✓").onLast().performClick()
        val f = db.userFolders().single(); rule.onNodeWithContentDescription("Map Ochtend").assertExists()
        rule.onNodeWithText("+ Nieuwe map").assertDoesNotExist()                                       // knop onderaan is vervangen
        val cat = h.categoryId
        drag("Mediteren", "Map Ochtend")
        assertEquals(f.id, db.habit(h.id)!!.folderId); assertEquals("slepen verandert de categorie niet", cat, db.habit(h.id)!!.categoryId)
        shot("2b-mappen")
        // eruit halen door te slepen naar "Ongesorteerd"
        drag("Mediteren", "Map Ongesorteerd")
        assertEquals(NEW_FOLDER, db.habit(h.id)!!.folderId)
        // map verwijderen: habits blijven
        rule.onNodeWithContentDescription("Map Ochtend").performTouchInput { swipeLeft(startX = centerX, endX = centerX - 700f) }
        rule.onNodeWithContentDescription("Verwijder map Ochtend").performClick(); rule.waitForIdle()
        assertTrue(db.userFolders().isEmpty()); assertNotNull(db.habit(h.id))
    }

    @Test fun inspiratie_zoeken_mapMetTrefferBovenaan_restIngeklapt_bewerkenMetMapkeuze() {
        val rust = db.folders.first { it.key == "rest" }; val s03 = db.habits.first { it.key == "s03" }
        val rustOpen = rust.expanded; val order = db.folders.map { it.id }
        show(); tab("Habits")
        val naam = s03.name("nl")
        rule.onNode(hasTestTag("habits-zoekveld")).performTextInput(naam.split(" ").first { it.length > 3 })
        rule.waitForIdle()
        card(naam).assertExists()
        // map met treffer staat bovenaan en is open; een map zonder treffer is ingeklapt
        val tops = rule.onAllNodes(hasContentDescription("Map ", substring = true)).fetchSemanticsNodes().sortedBy { it.boundsInRoot.top }
        assertEquals("Map ${rust.name("nl")}", tops.first().config[SemanticsProperties.ContentDescription].first())
        shot("2c-zoeken")
        // bewerken: mapkeuze onderaan, "Ongesorteerd" haalt hem uit de map
        card(naam).performTouchInput { swipeRight(startX = centerX, endX = centerX + 500f) }
        rule.onNodeWithContentDescription("Map: ${rust.name("nl")}").performClick()
        rule.onAllNodesWithText("Ongesorteerd").onLast().performClick()
        rule.onAllNodesWithText("✓  Opslaan").onLast().performClick(); rule.waitForIdle()
        assertEquals(NEW_FOLDER, db.habit(s03.id)!!.folderId)
        // zoekterm wissen: eigen volgorde en inklapstand terug
        rule.onNodeWithContentDescription("Zoekterm wissen").performClick(); rule.waitForIdle()
        assertEquals(rustOpen, rust.expanded); assertEquals(order, db.folders.map { it.id })
        // 5.13 (gelijk aan web): filter op map; het menu blijft open, de chip met ✕ wist alleen die map
        rule.onNodeWithContentDescription("Filter").performClick(); rule.onAllNodesWithText(rust.name("nl")).onLast().performClick(); rule.waitForIdle()
        assertEquals(listOf(rust.id), Ui.hf.folders); rule.onNodeWithTag("filtermenu").assertExists(); back()
        rule.onNodeWithContentDescription("Filter wissen: ${rust.name("nl")}").performClick(); assertTrue(Ui.hf.folders.isEmpty())
    }

    @Test fun ongesorteerd_bovenaan_geenOverigeHabits() {
        show(); tab("Habits")
        rule.onNodeWithText("Overige habits").assertDoesNotExist()
        val tops = rule.onAllNodes(hasContentDescription("Map ", substring = true)).fetchSemanticsNodes().sortedBy { it.boundsInRoot.top }
        assertEquals("Map Ongesorteerd", tops.first().config[SemanticsProperties.ContentDescription].first())
        rule.onNodeWithText("Wandelen").assertExists()                                                // eigen habit staat in Ongesorteerd
        shot("2a-ongesorteerd")
    }

    @Test fun dagritmes_habitBijPersoon_vegenBewerkenEnVerwijderen_kopieBlijft() {
        val darwin = db.persons.first { it.key == "darwin" }; val water = db.habits.first { it.customName == "Water drinken" }
        db.linkHabit(darwin.id, water.id); AppStore.save(); val kopie = darwin.habitIds.last()
        show(); tab("Inspiratie"); rule.onNodeWithText("Charles Darwin").performClick()
        rule.onNodeWithText("Water drinken").performScrollTo().performTouchInput { swipeRight(startX = centerX, endX = centerX + 500f) }
        rule.waitForIdle(); rule.onNode(editPane).assertExists(); back(); rule.onNode(editPane).assertDoesNotExist()     // 22 dec (Techpainter): bewerken kan weer bij personen
        rule.onNodeWithText("Water drinken").performTouchInput { swipeLeft(startX = centerX, endX = centerX - 700f) }
        rule.onNodeWithContentDescription("Verwijder Water drinken").performClick(); rule.waitForIdle()
        assertFalse(kopie in darwin.habitIds); assertNull(db.habit(kopie)); assertNotNull("de habit in Habits blijft", db.habit(water.id))
        rule.onNodeWithText("Ongedaan maken").performClick(); rule.waitForIdle()
        assertTrue(kopie in darwin.habitIds)
    }

    @Test fun dagritmes_persoonBlijftOpenNaWisselenVanTabblad() {
        show(); tab("Inspiratie"); rule.onNodeWithText("Franz Kafka").performScrollTo().performClick(); rule.waitForIdle()
        rule.onNodeWithText("Doe lichte oefeningen bij een open raam", substring = true).assertExists()
        tab("Dag"); rule.waitForIdle(); tab("Habits"); rule.waitForIdle(); tab("Inspiratie"); rule.waitForIdle()
        rule.onNodeWithText("Doe lichte oefeningen bij een open raam", substring = true).assertExists()
    }

    /** 4.9: verwijderen van een kopie in Habits: de persoon houdt zijn eigen habit, weer met boekjes +. */
    @Test fun habits_verwijderenVanKopie_persoonHoudtZijnHabitMetBoekjesPlus() {
        val darwin = db.persons.first { it.key == "darwin" }; val blok = db.habit(darwin.habitIds.first())!!
        val kopie = HabitLinks.addToLibrary(db, blok.id)!!; AppStore.save()
        show(); tab("Habits")
        rule.onNodeWithText("Werk in ongestoorde blokken met volledige aandacht").performScrollTo().performTouchInput { swipeLeft(startX = centerX, endX = centerX - 700f) }; rule.waitForIdle()
        rule.onNodeWithContentDescription("Verwijder Werk in ongestoorde blokken met volledige aandacht").performClick(); rule.waitForIdle()
        assertNull(db.habit(kopie.id)); assertNotNull(db.habit(blok.id)); assertTrue(blok.id in darwin.habitIds)
        tab("Inspiratie"); rule.onNodeWithText("Charles Darwin").performClick(); rule.waitForIdle()
        rule.onNodeWithContentDescription("Zet Werk in ongestoorde blokken met volledige aandacht in Habits").performScrollTo().assertExists()
    }

    /** Habit toevoegen vanuit een persoon: kiezen in de lijst zet hem bovenaan Ongesorteerd. */
    @Test fun dagritmes_habitKiezenInLijst_eigenKopie_HabitsOnveranderd() {
        val mediteren = db.library().first { it.folderId != NEW_FOLDER }; val map = mediteren.folderId; val n = db.library().size
        show(); tab("Inspiratie"); rule.onNodeWithText("Charles Darwin").performClick(); rule.waitForIdle()
        personType(mediteren.name("nl"))                                                          // 5.8: zoekbalk bij de persoon
        rule.onNodeWithTag("suggestie-plus-" + mediteren.id).performClick(); rule.mainClock.advanceTimeBy(500); rule.waitForIdle()
        val darwin = db.persons.first { it.key == "darwin" }; val k = db.habit(darwin.habitIds.last())!!
        assertEquals(mediteren.name("nl"), k.name("nl")); assertNotEquals(mediteren.id, k.id); assertFalse(k.inLibrary)
        assertEquals(map, mediteren.folderId); assertEquals(n, db.library().size)
    }

    @Test fun engels_groenePlus_zetInSchema() {
        db.setLang("en"); AppStore.save()
        show(); tab("Inspiration"); rule.onNodeWithText("Charles Darwin").performClick(); rule.waitForIdle()
        rule.onNodeWithContentDescription("Add Work in undisturbed blocks with full attention to Habits").performScrollTo().performClick(); rule.waitForIdle()
        rule.onNodeWithText("Habit added to your Habits library.").assertExists()          // 5.4: korte melding onderin
        rule.onNodeWithContentDescription("Work in undisturbed blocks with full attention is in your Habits library", substring = true).assertExists()
        rule.onAllNodesWithText("on Today", substring = true).assertCountEquals(0)
    }

    @Test fun dagritmes_boekjesPlusMaaktKopie_nieuweEnBestaandeHabit_bewerken() {
        show(); tab("Inspiratie")
        rule.onNodeWithText("Charles Darwin").performClick()
        val darwin = db.persons.first { it.key == "darwin" }
        val blok = db.habits.first { it.key == "p.darwin.1" }; assertFalse(blok.inLibrary)
        rule.onNodeWithText("08:00", substring = true).assertExists()                              // aanbevolen tijd staat bij de habit
        rule.onNodeWithText("Brieven lezen").assertDoesNotExist()                                   // 4.9: geen dagschema meer
        rule.onNodeWithContentDescription("Zet Werk in ongestoorde blokken met volledige aandacht in Habits").performScrollTo(); shot("28-dagritmes-boekjes")
        rule.onNodeWithContentDescription("Zet Werk in ongestoorde blokken met volledige aandacht in Habits").performClick()
        rule.onNodeWithContentDescription("Werk in ongestoorde blokken met volledige aandacht staat in je Habits-bibliotheek").assertExists()      // 5.4: zelfde boekjes, nu met vinkje
        val kopie = HabitLinks.libraryHabitOf(db, blok.id)!!; assertFalse(blok.inLibrary); assertFalse("niet in de planning", kopie.active); assertEquals(listOf("08:00"), kopie.times)
        // 5.8 (Deel A): zoekbalk onder de habits; resultaten in de layout, de kop van de persoon blijft staan
        personType("Kevers verzamelen")
        rule.onNodeWithText("Charles Darwin").assertExists()
        rule.onNodeWithTag("habit-toevoegen-rij").assertExists(); rule.onNodeWithText("Habit toevoegen: \"Kevers verzamelen\"", substring = true).assertExists()
        shot("4b-zoekbalk-persoon")
        personDone()                                                                             // Klaar: nieuwe habit met de getypte tekst
        val h = db.habits.first { it.customName == "Kevers verzamelen" }
        assertFalse(h.active); assertFalse("4.9: alleen bij de persoon", h.inLibrary); assertNull(h.time); assertEquals(ALL_DAYS, h.days)
        assertTrue(h.id in darwin.habitIds)
        assertEquals("veld leeg, focus blijft", "", rule.onNodeWithTag("persoon-zoekveld").fetchSemanticsNode().config[androidx.compose.ui.semantics.SemanticsProperties.EditableText].text)
        rule.onNodeWithTag("persoon-zoekveld").assertIsFocused()
        // bestaande habit kiezen (plus in de rij): de persoon krijgt een eigen kopie, de habit in Habits blijft zoals hij is
        val water = db.habits.first { it.customName == "Water drinken" }; val n = db.habits.size
        personType("drink")
        rule.onNodeWithTag("suggestie-plus-" + water.id).performClick(); rule.mainClock.advanceTimeBy(500); rule.waitForIdle()
        assertEquals(n + 1, db.habits.size); assertFalse(water.id in darwin.habitIds); assertTrue(water.active); assertTrue(water.inLibrary)
        val waterK = darwin.habitIds.last(); assertEquals("Water drinken", db.habit(waterK)!!.name("nl"))
        // exacte naam nog een keer: "al bij Charles Darwin", geen toevoegrij; Klaar voegt niets toe
        personType("water drinken")
        rule.onAllNodesWithText("Toegevoegd").onFirst().assertExists()
        rule.onNodeWithTag("habit-toevoegen-rij").assertDoesNotExist()
        personDone(); assertEquals(n + 1, db.habits.size)
        // terug: eerst klapt het paneel in (tekst blijft), het scherm blijft
        personClear(); rule.onNodeWithText("Charles Darwin").assertExists()
        shot("4-dagritmes")
        // 22 dec (wens van Techpainter): bij de persoon kan bewerken weer; veeg rechts opent Habit bewerken
        rule.onAllNodesWithText("Water drinken", substring = true).onFirst().performScrollTo().performTouchInput { swipeRight(startX = centerX, endX = centerX + 500f) }
        rule.waitForIdle(); rule.onNode(editPane).assertExists(); back(); rule.onNode(editPane).assertDoesNotExist(); assertEquals("Water drinken", db.habit(waterK)!!.name("nl"))
        // persoon: veeg rechts op naam + rol = alleen naam en rol inline bewerken
        rule.onNodeWithText("Charles Darwin").performScrollTo().performTouchInput { swipeRight(startX = centerX, endX = centerX + 500f) }
        rule.onNode(hasSetTextAction() and hasText("Rol")).performTextReplacement("Bioloog")
        rule.onNodeWithText("✓  Bevestigen").performClick(); rule.waitForIdle()
        assertEquals("Bioloog", darwin.about("nl")); assertEquals("Charles Darwin", darwin.name("nl"))
        db.setPersonEmoji(darwin.id, "🦉"); assertEquals("🦉", darwin.emoji())
        tab("Habits"); rule.onNodeWithText("Werk in ongestoorde blokken met volledige aandacht").assertExists(); rule.onNodeWithText("Kevers verzamelen").assertDoesNotExist()
        tab("Dag"); rule.onNodeWithText("Werk in ongestoorde blokken met volledige aandacht").assertDoesNotExist()
    }

    @Test fun meldingen_uitPlanning_pauzeStilt_testGeluidWerktTochl() {
        val h = db.habits.first { it.customName == "Mail opruimen" }
        AppStore.rt.cursor = System.currentTimeMillis() - 60 * MIN
        h.time = hmOf(System.currentTimeMillis() - 2 * MIN, Reminders.zone).let { if (dayKey(System.currentTimeMillis() - 2 * MIN, Reminders.zone) == today) it else "00:00" }
        Reminders.deliver(app)
        val nm = shadowOf(app.getSystemService(NotificationManager::class.java))
        val n = nm.allNotifications.firstOrNull { it.extras.getString("android.title") == "Mail opruimen" }
        assertNotNull("melding verwacht", n)
        assertEquals(listOf("Gedaan", "Over 1 uur", "Annuleer"), n!!.actions.map { it.title.toString() })
        assertTrue(shadowOf(app.getSystemService(AlarmManager::class.java)).scheduledAlarms.isNotEmpty())
        // "Gedaan" vanuit de melding vinkt af voor vandaag
        n.actions[0].actionIntent.send(); shadowOf(android.os.Looper.getMainLooper()).idle()
        assertTrue(db.isChecked(h.id, today))
        // pauze: geen geplande wekker, wel test geluid
        Planner.setPaused(db, AppStore.rt, true, System.currentTimeMillis()); Reminders.herplanMeldingen(app)
        assertNull(Planner.nextAt(db, AppStore.rt, System.currentTimeMillis(), Reminders.zone))
        val before = nm.allNotifications.size; Reminders.testNotice(app); assertEquals(before + 1, nm.allNotifications.size)
    }

    @Test fun migratie_vanVersie1_bijEersteStart() {
        val prefs = app.getSharedPreferences("habit-tracker", 0); AppStore.flushForTests()      // 5.8: opslaan gebeurt op de achtergrond
        prefs.edit().clear().putString(AppStore.KEY_V1_HABITS, """[{"id":"h1","name":"Lezen","emoji":"📖","done":{"2026-11-30":1},"notif":{"mode":"daily","dailyTime":"21:15"}},
            {"id":"h2","name":"Bel iemand die je mist","done":{},"notif":{"mode":"off"}}]""")
            .putString(AppStore.KEY_V1_NOTIF, """{"version":1,"log":{"2026-11-30":{}},"settings":{"enabled":true}}""").commit()
        AppStore.resetForTests(app)
        assertEquals("21:15", db.habit("h1")!!.time); assertTrue(db.habit("h1")!!.active); assertTrue(db.isChecked("h1", "2026-11-30"))
        assertEquals("Bel iemand die je mist", db.habit("h2")!!.name("en")); assertTrue(db.duplicateNames().contains("Bel iemand die je mist"))   // niet samengevoegd, wel gemeld
        AppStore.flushForTests(); assertFalse("logboek weg", prefs.contains(AppStore.KEY_V1_NOTIF)); assertNotNull(prefs.getString(AppStore.KEY_V2, null))
        assertNotNull(AppStore.migrationReport)
    }

    @Test @Config(qualifiers = "w400dp-h2000dp-night-xhdpi") fun donkereModus() { show(); shot("7-donker") }
    @Test fun maand() { db.toggleCheck(db.habits.first { it.customName == "Wandelen" }.id, today); show(); tab("Voortgang"); rule.onNodeWithText("Wandelen").assertExists(); shot("8-maand") }

    @Test fun persoonToevoegen_compact_daarnaHabitsInDeKaart_geenDagschema() {
        show(); tab("Inspiratie")
        addPerson("Oma", "Tuinier")
        val oma = db.persons.first { it.name("nl") == "Oma" }; assertEquals("Tuinier", oma.about("nl"))
        rule.onNodeWithContentDescription("Activiteit toevoegen").assertDoesNotExist()                 // 4.9: alleen habits
        rule.onNodeWithTag("persoon-zoekbalk").assertExists()                                           // 5.8: zoekbalk bij de persoon
        shot("9-persoon-toegevoegd")
    }
    @Test fun habitBewerken_compact_drieTijden() {
        rule.setContent { AppTheme { androidx.compose.foundation.layout.Column(androidx.compose.ui.Modifier.padding(16.dp)) {
            HabitForm("Pil innemen", listOf("08:00", "13:00", "20:00"), ALL_DAYS, null, null, onCancel = {}, extra = { FolderDropdown(null) {} }) { _, _, _, _, _, _, _, _ -> }
        } } }
        rule.onNodeWithContentDescription("Tijd toevoegen").assertExists(); rule.onNodeWithContentDescription("Doel toevoegen").assertDoesNotExist()
        rule.onNode(hasSetTextAction() and hasText("Doel (optioneel)")).assertExists()                 // 4.4: Doel is altijd meteen een veld
        rule.onNodeWithContentDescription("Tijdstip 13:00 weghalen").performClick(); rule.onNodeWithText("13:00").assertDoesNotExist()
        shot("3b-bewerken-compact")
    }
    @Test fun emojiControle_precisEen() {
        assertEquals("🦉", Emoji.single("🦉")); assertEquals("👍🏽", Emoji.single("👍🏽")); assertEquals("🇳🇱", Emoji.single("🇳🇱"))
        assertEquals("👨‍👩‍👧", Emoji.single("👨‍👩‍👧")); assertNull(Emoji.single("🦉🦉")); assertNull(Emoji.single("a")); assertNull(Emoji.single("ab"))
    }
    @Test fun ongesorteerd_isUitklapbaar() {
        db.createInInspiration("Mediteren", null, ALL_DAYS, null); AppStore.save()
        show(); tab("Habits")
        rule.onNodeWithText("Mediteren").assertExists()
        rule.onNodeWithContentDescription("Map Ongesorteerd").performClick(); rule.onNodeWithText("Mediteren").assertDoesNotExist()
        rule.onNodeWithContentDescription("Map Ongesorteerd").performClick(); rule.onNodeWithText("Mediteren").assertExists()
    }

    /* ---------- fase 5 ---------- */

    @Test fun quotes_365_inVierCategorieen_metAuteur_uniek_volgendeNooitDezelfde() {
        val ctx = app
        val q = Quotes.all(ctx); assertEquals(365, q.size)
        assertEquals(mapOf("M" to 105, "H" to 90, "D" to 75, "P" to 95), q.groupingBy { it.cat }.eachCount())
        assertEquals(q.size, q.map { it.en.lowercase() }.toSet().size)
        assertTrue(q.all { it.by("en").isNotBlank() && it.nl.isNotBlank() && it.en.isNotBlank() })
        assertEquals(q.size, q.map { it.nl }.toSet().size)
        val rnd = kotlin.random.Random(3); var i = Quotes.ofDay(q.size, 20_000)
        repeat(500) { val n = Quotes.next(q.size, i, rnd); assertNotEquals(i, n); assertTrue(n in q.indices); i = n }
    }


    @Test fun bovenbalk_geenSmileys_tandwielRechtsbovenOpentInstellingen_quoteTikNieuw() {
        show()
        rule.onNodeWithText("Habit tracker").assertDoesNotExist()
        listOf("Veel energie", "Weinig energie", "Gemiddelde energie").forEach { rule.onNodeWithContentDescription(it).assertDoesNotExist() }
        val gear = rule.onNodeWithContentDescription("Instellingen").fetchSemanticsNode().boundsInRoot
        val date = rule.onNode(hasContentDescription(", datum kiezen", substring = true)).fetchSemanticsNode().boundsInRoot
        val d = rule.density.density
        assertTrue("minimaal 48dp (${gear.width / d})", gear.width / d >= 47.9f && gear.height / d >= 47.9f)
        assertTrue("rechts van de datum", gear.left > date.right); assertTrue("bovenaan", gear.top < date.bottom)
        rule.onNode(hasText("Instellingen") and hasClickAction()).assertDoesNotExist()                   // geen tab meer
        shot("10-bovenbalk")
        rule.onNodeWithContentDescription("Instellingen").performClick(); rule.waitForIdle()
        rule.onNodeWithText("Geluid bij doorstrepen.").assertExists()
        rule.onNodeWithContentDescription("Dag").performClick(); rule.waitForIdle()
        // quote: standaard verborgen; de quoteknop links naast het tandwiel klapt hem open, nog eens = dicht
        val q = Quotes.all(app)
        fun visible() = q.filter { rule.onAllNodesWithText("\u201C" + it.nl + "\u201D").fetchSemanticsNodes().isNotEmpty() }
        assertTrue("standaard geen quote", visible().isEmpty())
        val btn = rule.onNodeWithContentDescription("Quotes").fetchSemanticsNode().boundsInRoot
        assertTrue("naast het tandwiel", btn.right <= gear.left + 1f && kotlin.math.abs(btn.center.y - gear.center.y) < 2f)
        assertTrue("48dp", btn.width / d >= 47.9f)
        rule.onNodeWithContentDescription("Quotes").performClick(); rule.waitForIdle()
        assertTrue(db.settings.quotes); assertEquals(1, visible().size); shot("27-quote-open")
        // tik = andere quote. 5.8: eerst de oude helemaal uitfaden, dan pas de nieuwe infaden; nooit twee tegelijk
        var cur = visible().single(); rule.onNodeWithText(cur.by("nl"), substring = true).assertExists()
        repeat(5) {
            rule.mainClock.autoAdvance = false
            rule.onNodeWithText("\u201C" + cur.nl + "\u201D").performClick(); rule.mainClock.advanceTimeBy(160)
            assertEquals("halverwege uitfaden: nog de oude", listOf(cur.nl), visible().map { it.nl })
            rule.mainClock.advanceTimeBy(700); rule.mainClock.autoAdvance = true; rule.waitForIdle()
            val n = visible().single(); assertNotEquals(cur.nl, n.nl); cur = n
        }
        rule.onNodeWithContentDescription("Quotes").performClick(); rule.waitForIdle()
        assertFalse(db.settings.quotes); assertTrue(visible().isEmpty())
        assertFalse(Json.readV2(org.json.JSONObject(saved()))!!.settings.quotes)
    }

    @Test fun instellingen_geluidUitzetten() {
        show(); tab("Instellingen")
        rule.onNodeWithText("Geluid bij doorstrepen.").performScrollTo().performTouchInput { click() }; rule.waitForIdle()
        assertFalse(db.settings.sound)
        assertFalse(Json.readV2(org.json.JSONObject(saved()))!!.settings.sound)
    }

    /* ---------- 3.7: datum en dagkeuze ---------- */

    private fun swipeDate(left: Boolean) {
        rule.onNode(hasContentDescription(", datum kiezen", substring = true)).performTouchInput {
            if (left) swipeLeft(startX = centerX, endX = centerX - 400f) else swipeRight(startX = centerX, endX = centerX + 400f) }
        rule.waitForIdle()
    }

    @Test fun datum_vegenWisseltDag_verledenAfvinken_toekomstAlleenKijken_terugNaarVandaag() {
        val w = db.habits.first { it.customName == "Wandelen" }; w.startDate = null; AppStore.save()
        show()
        rule.onNode(hasContentDescription(", datum kiezen", substring = true) and hasText("Vandaag")).assertExists()
        rule.onNodeWithContentDescription("Terug naar vandaag").assertDoesNotExist()
        swipeDate(left = false)                                                                       // vorige dag
        assertEquals(addDaysKey(today(), -1), Ui.selDate()); rule.onNodeWithText("Gisteren").assertExists()
        rule.onNodeWithContentDescription("Terug naar vandaag").assertExists()
        rule.onNodeWithText("Je bewerkt", substring = true).assertExists()
        rule.onNode(hasContentDescription("Wandelen") and hasClickAction()).performClick(); rule.mainClock.advanceTimeBy(600)
        assertTrue("afgevinkt op gisteren", db.isChecked(w.id, addDaysKey(today(), -1))); assertFalse(db.isChecked(w.id, today()))
        rule.onNodeWithText("To-do's").assertDoesNotExist()                                          // Taken alleen vandaag
        shot("11-gisteren")
        swipeDate(left = true); swipeDate(left = true)                                                // morgen
        rule.onNodeWithText("Morgen").assertExists(); rule.onNodeWithText("Afvinken kan op de dag zelf", substring = true).assertExists()
        rule.onNode(hasContentDescription("Wandelen") and hasClickAction()).assertIsNotEnabled()
        rule.onNodeWithContentDescription("Terug naar vandaag").performClick(); rule.waitForIdle()
        assertNull(Ui.day); rule.onNode(hasContentDescription(", datum kiezen", substring = true) and hasText("Vandaag")).assertExists()
    }

    @Test fun datum_andereTab_wisseltNaarVandaag_geenDoelInVandaag() {
        val w = db.habits.first { it.customName == "Wandelen" }; w.goal = "30 minuten"; AppStore.save()
        show()
        rule.onNodeWithText("Wandelen").assertExists(); rule.onNodeWithText("30 minuten").assertDoesNotExist()   // Vandaag: alleen handgeschreven namen
        tab("Habits"); rule.onNode(hasTestTag("hc-name") and hasText("Wandelen")).performScrollTo().performClick(); rule.waitForIdle()
        rule.onNodeWithText("30 minuten").assertExists()                                           // 5.12: het doel staat in de opengeklapte kaart
        swipeDate(left = false); rule.onNodeWithText("Je bewerkt", substring = true).assertExists()     // terug op Vandaag
    }

    @Test fun standaardhabit_hintIsDoelInBewerkscherm() {
        val s03 = db.habits.first { it.key == "s03" }
        assertEquals("Even helemaal opgaan in een ander verhaal.", s03.goal)
        show(); tab("Habits")
        rule.onNode(hasTestTag("habits-zoekveld")).performTextInput("Lees een boek"); rule.waitForIdle()
        // 5.9: de vaste zoekbalk ligt bovenop (zIndex) en staat daardoor als laatste in de boom; kies de habit zelf, niet het zoekveld
        card("Lees een boek").performTouchInput { swipeRight(startX = centerX, endX = centerX + 500f) }
        rule.onNode(hasSetTextAction() and hasText("Even helemaal opgaan in een ander verhaal.")).assertExists()
    }

    @Config(qualifiers = "w300dp-h800dp", fontScale = 1.6f)      // smal toestel met grote letters: geen plek naast de datum
    @Test fun datum_smalScherm_chipOpEigenRij() {
        Ui.day = addDaysKey(today(), -40); show()
        val date = rule.onNode(hasContentDescription(", datum kiezen", substring = true)).fetchSemanticsNode().boundsInRoot
        val chip = rule.onNodeWithContentDescription("Terug naar vandaag").fetchSemanticsNode().boundsInRoot
        val gear = rule.onNodeWithContentDescription("Instellingen").fetchSemanticsNode().boundsInRoot
        assertTrue("chip onder de datum (${chip.top} >= ${date.bottom})", chip.top >= date.bottom - 1f)
        assertTrue("datum en tandwiel overlappen niet", date.right <= gear.left + 1f)
        shot("11b-smal")
    }

    /* ---------- 3.8: kader met tijden, slepen boven of onder ---------- */

    private fun longDrag(node: SemanticsNodeInteraction, dy: Float) = node.performTouchInput {
        down(center); advanceEventTime(1000)
        for (k in 1..12) moveBy(androidx.compose.ui.geometry.Offset(0f, dy / 12))
        up()
    }.also { rule.waitForIdle() }
    private fun top(text: String) = rule.onAllNodesWithText(text).onFirst().fetchSemanticsNode().boundsInRoot.top
    /** 5.13 (gelijk aan web): het greepje van Gepland of Ongepland (de naam staat alleen nog in de beschrijving). */
    private fun grip(name: String) = rule.onNode(hasTestTag("groep-greep") and SemanticsMatcher("kop $name") {
        it.config.getOrNull(SemanticsProperties.ContentDescription)?.any { d -> d.startsWith("$name,") } == true })
    private fun gripTop(name: String) = grip(name).fetchSemanticsNode().boundsInRoot.top

    @Test fun vandaag_blokken_zonderTijdSlepenBinnenBlok_kaderVerplaatstHeleBlok_klokjeMetPlus() {
        show()
        val box = rule.onNodeWithContentDescription("Habits met een tijdstip").fetchSemanticsNode().boundsInRoot
        assertTrue("standaard eerst het kader", box.bottom <= top("Stuur iemand een lief bericht"))
        // zonder tijd binnen het eigen blok slepen: Water drinken boven het lieve bericht
        val water = db.habits.first { it.customName == "Water drinken" }; val habitBefore = water.copy()
        longDrag(rule.onNodeWithText("Water drinken"), top("Stuur iemand een lief bericht") - top("Water drinken") - 10f)
        assertTrue("water nu boven", top("Water drinken") < top("Stuur iemand een lief bericht"))
        assertEquals("habit zelf ongewijzigd", habitBefore.times + habitBefore.days.toList() + listOf(habitBefore.active), water.times + water.days.toList() + listOf(water.active))
        // kader lang indrukken en onder het blok zonder tijd slepen: hele blok verhuist, de tijden blijven op volgorde
        val mailBefore = db.habits.first { it.customName == "Mail opruimen" }.times
        // onderrand van het kader net voorbij het midden van het blok zonder tijd (niet voorbij het midden van Taken)
        val u = listOf("Stuur iemand een lief bericht", "Water drinken").map { rule.onNodeWithText(it).fetchSemanticsNode().boundsInRoot }
        val untimedMid = (u.minOf { it.top } + u.maxOf { it.bottom }) / 2f
        longDrag(rule.onNodeWithText("Mail opruimen"), untimedMid + 20f - box.bottom)
        assertEquals(listOf("untimed", "timed", "tasks", "done"), db.settings.blocks)
        val box2 = rule.onNodeWithContentDescription("Habits met een tijdstip").fetchSemanticsNode().boundsInRoot
        assertTrue("kader nu onder zonder tijd", box2.top >= rule.onNodeWithText("Stuur iemand een lief bericht").fetchSemanticsNode().boundsInRoot.bottom)
        assertTrue(top("Mail opruimen") < top("Wandelen")); assertEquals(mailBefore, db.habits.first { it.customName == "Mail opruimen" }.times)
        assertFalse("lang indrukken vinkt niets af", db.isChecked(db.habits.first { it.customName == "Mail opruimen" }.id, today))
        // bewaard
        assertEquals(listOf("untimed", "timed", "tasks", "done"), Json.readV2(org.json.JSONObject(saved()))!!.settings.blocks)
        rule.onAllNodesWithContentDescription("Tijd toevoegen").onFirst().assertExists()
        shot("12-blokken")
    }

    /* ---------- 4.0: Taken ---------- */

    /** 22 dec: na performScrollTo kan iets onder de vaste tabbalk vallen; dan een stukje terug schuiven. */
    private fun clearOfTabs(n: androidx.compose.ui.test.SemanticsNodeInteraction): androidx.compose.ui.test.SemanticsNodeInteraction {
        val top = n.fetchSemanticsNode().boundsInRoot.top; val limit = (Ui.viewport?.top ?: 0f) + Sticky.headH + Sticky.tabH + 140f
        if (top < limit) { rule.runOnIdle { Ui.scroll?.dispatchRawDelta(top - limit) }; rule.waitForIdle() }
        return n
    }
    private fun addTask(text: String) {
        clearOfTabs(rule.onNodeWithContentDescription("To-do toevoegen").performScrollTo()).performClick(); rule.waitForIdle()
        rule.onNode(hasSetTextAction() and hasText("Nieuwe to-do")).performTextInput(text)
        rule.onNodeWithText("✓  Opslaan").performClick(); rule.waitForIdle()
    }

    @Test fun taken_toevoegenOpDePlek_focus_validatie_afvinkenMetStreep() {
        show()
        rule.onNodeWithText("To-do's").assertExists()
        rule.onNodeWithContentDescription("To-do toevoegen").performScrollTo().performClick(); rule.waitForIdle()
        val field = rule.onNode(hasSetTextAction() and hasText("Nieuwe to-do"))
        field.assertIsFocused()
        rule.onNodeWithText("✓  Opslaan").assertIsNotEnabled()
        shot("14-taak-invoer")
        field.performTextInput("Boodschappen doen"); rule.onNodeWithText("✓  Opslaan").performClick(); rule.waitForIdle()
        assertEquals(listOf("Boodschappen doen"), db.activeTasks().map { it.text }); assertEquals(today, db.activeTasks()[0].day)
        // het plusje staat rechts naast de kop Taken (zelfde regel, boven de taken)
        val plus = rule.onNodeWithContentDescription("To-do toevoegen").fetchSemanticsNode().boundsInRoot
        val kop = rule.onNodeWithText("To-do's").fetchSemanticsNode().boundsInRoot
        assertTrue("zelfde regel als Taken", plus.top < kop.bottom && plus.bottom > kop.top)
        assertTrue("rechts", plus.left >= kop.right - 1f && plus.right > rule.onRoot().fetchSemanticsNode().boundsInRoot.width * 0.8f)
        assertTrue("boven de taken", plus.bottom <= top("Boodschappen doen"))
        // dubbel: melding, niets opgeslagen
        rule.onNodeWithContentDescription("To-do toevoegen").performScrollTo().performClick(); rule.waitForIdle()
        rule.onNode(hasSetTextAction() and hasText("Nieuwe to-do")).performTextInput("boodschappen DOEN")
        rule.onNodeWithText("✓  Opslaan").performClick(); rule.waitForIdle()
        rule.onNodeWithText("Deze to-do staat al in je lijst.").assertExists(); assertEquals(1, db.activeTasks().size)
        rule.onNodeWithText("Annuleren").performClick(); rule.waitForIdle()
        // afvinken via het rondje: zelfde vink als habits
        rule.onNode(hasContentDescription("Boodschappen doen") and hasClickAction() and SemanticsMatcher.keyIsDefined(SemanticsProperties.Role)).performClick()
        rule.mainClock.advanceTimeBy(600)
        assertTrue(db.activeTasks()[0].done)
        rule.onNode(hasContentDescription("Boodschappen doen") and SemanticsMatcher.keyIsDefined(SemanticsProperties.StateDescription))
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, "gedaan"))
        assertEquals("habits ongemoeid", 0, db.progress(today).first)
        shot("15-taak-gedaan")
    }

    @Test fun taken_tikOpTekstBewerkt_prullenbakVerwijdert_langIndrukkenSleeptZonderBewerken() {
        show(); addTask("Eerste"); addTask("Tweede"); addTask("Derde")
        // tik op de tekst: bewerkveld met de huidige tekst en een prullenbak in het veld
        rule.onNode(hasText("Tweede") and hasClickAction()).performScrollTo().performClick(); rule.waitForIdle()
        rule.onNode(hasSetTextAction() and hasText("Tweede")).assertExists(); rule.onNodeWithContentDescription("To-do verwijderen").assertExists()
        rule.onNodeWithContentDescription("Inspreken: To-do bewerken").assertExists()
        shot("16-taak-bewerken")
        rule.onNode(hasSetTextAction() and hasText("Tweede")).performTextClearance()
        rule.onNode(hasSetTextAction()).performTextInput("Tweede taak"); rule.onNodeWithText("✓  Opslaan").performClick(); rule.waitForIdle()
        assertEquals(listOf("Eerste", "Tweede taak", "Derde"), db.activeTasks().map { it.text })
        // lang indrukken en slepen: Eerste onderaan, zonder dat het bewerkveld opengaat
        longDrag(rule.onNode(hasText("Eerste") and hasClickAction()), top("Derde") - top("Eerste") + 40f)
        assertEquals(listOf("Tweede taak", "Derde", "Eerste"), db.activeTasks().map { it.text })
        assertNull("geen bewerkveld na slepen", Ui.taskEdit); rule.onNodeWithContentDescription("To-do verwijderen").assertDoesNotExist()
        // lang indrukken en loslaten zonder te bewegen: ook geen bewerkveld en niet afgevinkt
        rule.onNode(hasText("Derde") and hasClickAction()).performTouchInput { down(center); advanceEventTime(1000); up() }; rule.waitForIdle()
        assertNull(Ui.taskEdit); assertFalse(db.activeTasks().first { it.text == "Derde" }.done)
        // verwijderen via de prullenbak: direct weg, zonder melding of Ongedaan maken (4.9)
        rule.onNode(hasText("Derde") and hasClickAction()).performClick(); rule.waitForIdle()
        rule.onNodeWithContentDescription("To-do verwijderen").performClick(); rule.waitForIdle()
        assertEquals(listOf("Tweede taak", "Eerste"), db.activeTasks().map { it.text })
        rule.onNodeWithText("Ongedaan maken").assertDoesNotExist()
    }

    @Test fun taken_inklappen_plusKlaptUit_openRolltDoor_gedaneBlijftOpZijnDag_engelseTitel() {
        val gisteren = addDaysKey(today, -1)
        db.addTask("Gisteren gedaan", gisteren)!!.also { db.toggleTask(it.id, gisteren) }; db.addTask("Gisteren open", gisteren); AppStore.save()
        dayCheck(app)                                                                                    // nieuwe dag: open taak schuift door, gedane blijft op zijn dag
        show()
        assertEquals(listOf("Gisteren open"), db.tasksOn(today).map { it.text }); assertEquals(gisteren, db.tasks.first { it.text == "Gisteren gedaan" }.day)
        rule.onNodeWithText("Gisteren open").assertExists(); rule.onNodeWithText("Gisteren gedaan").assertDoesNotExist()
        rule.onNode(hasContentDescription("Archief", substring = true) and hasClickAction()).assertDoesNotExist()      // geen archief meer
        // Taken inklappen
        rule.onNodeWithText("To-do's").performScrollTo().performClick(); rule.waitForIdle()
        assertFalse(db.settings.tasksOpen); rule.onNodeWithText("Gisteren open").assertDoesNotExist()
        // 5.6: ook ingeklapt staat het plusje er; tikken klapt Taken open en begint een nieuwe taak
        rule.onNodeWithContentDescription("To-do toevoegen").performScrollTo().performClick(); rule.waitForIdle()
        assertTrue(db.settings.tasksOpen); rule.onNode(hasSetTextAction() and hasText("Nieuwe to-do")).assertIsFocused()
        rule.onNodeWithText("Annuleren").performClick(); rule.waitForIdle()
        db.setLang("en"); AppStore.bump(); rule.waitForIdle()
        rule.onNodeWithText("To-do's").assertExists()
    }

    @Test fun taken_kopLangIndrukkenVerplaatstHeleBlok() {
        show(); addTask("Bellen")
        longDrag(rule.onNodeWithText("To-do's"), rule.onNodeWithContentDescription("Habits met een tijdstip").fetchSemanticsNode().boundsInRoot.top - top("To-do's") - 40f)
        assertEquals(listOf("tasks", "timed", "untimed", "done"), db.settings.blocks)
        assertTrue(top("Bellen") < top("Mail opruimen")); assertTrue(db.settings.tasksOpen)
    }

    /* ---------- 4.1 ---------- */

    @Test fun tijdInVandaag_tikken_alleenDezeDag_InspiratieBlijft() {
        val mail = db.habits.first { it.customName == "Mail opruimen" }
        show()
        rule.onNodeWithContentDescription("Tijdstip 08:00 wijzigen").assertHasClickAction().performClick(); rule.waitForIdle()
        val dlg = org.robolectric.shadows.ShadowDialog.getLatestDialog() as android.app.TimePickerDialog
        dlg.updateTime(9, 30); dlg.getButton(android.content.DialogInterface.BUTTON_POSITIVE).performClick(); rule.waitForIdle()
        rule.onNodeWithContentDescription("Tijdstip 09:30 wijzigen (standaard 08:00)").assertExists()
        rule.onNodeWithText("09:30").assertExists()
        assertEquals("standaardtijd in Inspiratie blijft", listOf("08:00"), db.habit(mail.id)!!.times)
        assertEquals("09:30", db.dayTime(today, mail.id, "08:00"))
        assertEquals("morgen weer de standaardtijd", "08:00", db.dayTime(addDaysKey(today, 1), mail.id, "08:00"))
        assertEquals("direct bewaard", "09:30", Json.readV2(org.json.JSONObject(saved()))!!.dayTime(today, mail.id, "08:00"))
        // de lijst staat op de nieuwe tijd: Mail opruimen (09:30) nu na… niets eerder; Wandelen (12:30) blijft erna
        assertTrue(top("Mail opruimen") < top("Wandelen"))
        shot("19-tijd-vandaag")
    }

    @Test fun taken_plusAlleenIcoon_ingeklaptWeg_zelfdeAchtergrondAlsHabits() {
        show(); addTask("Bellen")
        val plus = rule.onNodeWithContentDescription("To-do toevoegen").fetchSemanticsNode().boundsInRoot
        assertTrue("alleen een icoon (48dp)", plus.width <= 48 * 2f + 1)
        rule.onNodeWithText("To-do toevoegen").assertDoesNotExist()
        // zelfde vlak als de habitkaarten
        rule.waitForIdle()
        val v = rule.activity.window.decorView
        val bmp = Bitmap.createBitmap(v.width, v.height, Bitmap.Config.ARGB_8888); v.draw(android.graphics.Canvas(bmp))
        // 5.11: kaarten hebben een verloop; daarom gemeten midden in de hoogte
        fun bg(text: String): Int { val n = rule.onNodeWithText(text).fetchSemanticsNode().boundsInRoot; return bmp.getPixel((n.left - 4f).toInt(), n.center.y.toInt()) }
        val hb = bg("Water drinken"); val tb = bg("Bellen")      // 5.11: verloop; kaarten even hoog maar niet op de pixel gelijk
        fun near(x: Int, y: Int) = listOf(16, 8, 0).all { kotlin.math.abs(((x shr it) and 255) - ((y shr it) and 255)) <= 4 }
        assertTrue("achtergrond taak = achtergrond habit", near(hb, tb))
        val untimedBottom = rule.onNodeWithText("Stuur iemand een lief bericht").fetchSemanticsNode().boundsInRoot.bottom
        rule.onNodeWithText("To-do's").performClick(); rule.waitForIdle()
        rule.onNodeWithContentDescription("To-do toevoegen").assertExists()                                 // 5.6: ook ingeklapt
        assertTrue(top("To-do's") > untimedBottom)
        shot("20-taken-plus")
    }

    /** Lang indrukken, naar [rootY] slepen en blijven staan (de vinger blijft op het scherm). */
    private fun holdAt(node: SemanticsNodeInteraction, rootY: Float) {
        val b = node.fetchSemanticsNode().boundsInRoot
        node.performTouchInput { down(center); advanceEventTime(1000); for (k in 1..10) moveBy(androidx.compose.ui.geometry.Offset(0f, (rootY - b.center.y) / 10)) }
        // met een stilstaande testklok doet de test zelf wat Android elk frame doet: gewijzigde toestand doorgeven
        androidx.compose.runtime.snapshots.Snapshot.sendApplyNotifications()
    }
    private fun release(node: SemanticsNodeInteraction) { node.performTouchInput { up() }; rule.waitForIdle() }

    @Test fun slepen_lijnEnNeerzetplekZijnGelijk_omhoogOmlaagBinnenBlok() {
        show(); listOf("Een", "Twee", "Drie", "Vier", "Vijf").forEach { addTask(it) }
        fun tasks() = db.activeTasks().map { it.text }
        // omlaag: Een tussen Drie en Vier
        holdAt(rule.onNodeWithText("Een"), rule.onNodeWithText("Drie").fetchSemanticsNode().boundsInRoot.bottom - 2f)      // vinger op de onderkant van Drie
        val t1 = Ui.dragTarget; rule.mainClock.advanceTimeBy(500); assertEquals("lijntje blijft staan zonder bewegen", t1, Ui.dragTarget)
        release(rule.onNodeWithText("Een")); assertEquals(listOf("Twee", "Drie", "Een", "Vier", "Vijf"), tasks()); assertEquals(2, t1)
        // omhoog: Vijf helemaal naar boven
        holdAt(rule.onNodeWithText("Vijf"), top("Twee") - 4f); val t2 = Ui.dragTarget
        release(rule.onNodeWithText("Vijf")); assertEquals(0, t2); assertEquals(listOf("Vijf", "Twee", "Drie", "Een", "Vier"), tasks())
        // helemaal omlaag
        holdAt(rule.onNodeWithText("Vijf"), rule.onNodeWithText("Vier").fetchSemanticsNode().boundsInRoot.bottom + 4f); val t3 = Ui.dragTarget
        release(rule.onNodeWithText("Vijf")); assertEquals(4, t3); assertEquals(listOf("Twee", "Drie", "Een", "Vier", "Vijf"), tasks())
        // nauwelijks bewegen: blijft staan
        holdAt(rule.onNodeWithText("Drie"), rule.onNodeWithText("Drie").fetchSemanticsNode().boundsInRoot.center.y + 5f); val t4 = Ui.dragTarget
        release(rule.onNodeWithText("Drie")); assertEquals(1, t4); assertEquals(listOf("Twee", "Drie", "Een", "Vier", "Vijf"), tasks())
        assertNull("na loslaten geen lijntje meer", Ui.dragTarget)
        // habits zonder tijd: zelfde berekening
        val waterFirst = top("Water drinken") < top("Stuur iemand een lief bericht")
        val (moved, other) = if (waterFirst) "Stuur iemand een lief bericht" to "Water drinken" else "Water drinken" to "Stuur iemand een lief bericht"
        holdAt(rule.onNodeWithText(moved), top(other) - 4f); val t5 = Ui.dragTarget
        release(rule.onNodeWithText(moved)); assertEquals("onderste habit zonder tijd naar boven", 0, t5)
        assertTrue(top(moved) < top(other))
    }

    /** 4.5: ook als de onderste regels half buiten beeld vallen, staat het lijntje bij de vinger (eerder: afgeknipte vakken, lijntje op de verkeerde plek). */
    @Test @Config(qualifiers = "w400dp-h640dp-mdpi")
    fun ongepland_slepen_halfBuitenBeeld_lijntjeBijDeVinger() {
        db.moveBlocks(listOf("timed", "tasks", "untimed"))
        db.settings.dayView = "large"; db.settings.dayFont = "hand"          // de 5.4-maten: zo valt de groep onderaan zeker half uit beeld
        for (i in 1..6) db.createHabit("Los $i", null, ALL_DAYS, null).also { db.setActive(it.id, true) }
        show(); rule.waitForIdle()
        val names = db.todayParts(today(), ALL).untimed.map { it.habit.name("nl") }
        // zo ver scrollen dat de groep onderaan half uit beeld valt
        val vp = Ui.viewport!!; val sc = Ui.scroll!!
        val firstTop = top(names.first())
        kotlinx.coroutines.runBlocking { sc.scrollTo((sc.value + (firstTop - (vp.bottom - 220f))).toInt().coerceAtLeast(0)) }; rule.waitForIdle()
        // de regel die door de onderrand van het beeld wordt afgesneden (alleen zijn bovenste strookje is zichtbaar)
        val clipped = names.first { rule.onNodeWithText(it).fetchSemanticsNode().boundsInRoot.bottom >= vp.bottom - 1f }
        val ci = names.indexOf(clipped); assertTrue("er is een half zichtbare regel ($names)", ci >= 2)
        // vinger op dat zichtbare strookje: het lijntje hoort direct BOVEN die regel (vlak bij de vinger), niet eronder buiten beeld
        rule.mainClock.autoAdvance = false                 // geen meescrollen tijdens het meten
        holdAt(rule.onNodeWithText(names[0]), vp.bottom - 4f)
        val tgt = Ui.dragTarget
        rule.mainClock.autoAdvance = true; release(rule.onNodeWithText(names[0]))
        assertEquals("lijntje direct boven \"$clipped\"", ci - 1, tgt)
    }

    @Test @Config(qualifiers = "w400dp-h700dp-xhdpi")
    fun slepen_bijDeBovenrand_scroltMee_neerzettenOpDePlekVanHetLijntje() {
        show(); for (i in 1..12) addTask("Taak $i")
        rule.onNodeWithText("Taak 12").performScrollTo(); rule.waitForIdle()
        val sc = Ui.scroll!!; val start = sc.value; assertTrue("lijst is gescrold", start > 0)
        val vp = Ui.viewport!!
        rule.mainClock.autoAdvance = false                 // de klok zelf laten lopen: zo is meescrollen per tijdstap te meten
        holdAt(rule.onNodeWithText("Taak 12"), vp.top + 10f)
        val s0 = sc.value; rule.mainClock.advanceTimeBy(200); val mid = sc.value
        assertTrue("scrolt mee ($s0 -> $mid)", mid < s0)
        assertTrue("rustig, geen sprong (${s0 - mid}px in 200ms)", s0 - mid <= 900 * 2 * 0.2f + 40)
        rule.mainClock.advanceTimeBy(6000); assertEquals("bovenaan gestopt", 0, sc.value)
        val target = Ui.dragTarget
        rule.mainClock.autoAdvance = true; release(rule.onNodeWithText("Taak 12"))
        assertEquals(0, target); assertEquals("Taak 12", db.activeTasks().first().text)
        // vinger weg van de rand: scrollen stopt
        rule.onNodeWithText("Taak 1").performScrollTo(); rule.waitForIdle()
        rule.mainClock.autoAdvance = false
        holdAt(rule.onNodeWithText("Taak 1"), vp.center.y); rule.mainClock.advanceTimeBy(100); val s2 = sc.value; rule.mainClock.advanceTimeBy(1000)
        assertEquals("midden in beeld: niet scrollen", s2, sc.value)
        rule.mainClock.autoAdvance = true; release(rule.onNodeWithText("Taak 1"))
    }

    @Test @Config(qualifiers = "w400dp-h700dp-xhdpi")
    fun blokSlepen_bijDeBovenrand_scroltMee() {
        show(); for (i in 1..10) addTask("Taak $i")
        rule.onNodeWithText("Taak 10").performScrollTo(); rule.onNodeWithText("To-do's").performScrollTo(); rule.waitForIdle()
        // 22 dec: de tabbalk staat vast bovenaan; de kop To-do's iets lager zetten zodat hij er niet onder valt
        rule.runOnIdle { Ui.scroll!!.dispatchRawDelta(-250f) }; rule.waitForIdle()
        val sc = Ui.scroll!!; val start = sc.value; assertTrue(start > 0)
        rule.mainClock.autoAdvance = false
        holdAt(rule.onNodeWithText("To-do's"), Ui.viewport!!.top + 10f)
        val s0 = sc.value; rule.mainClock.advanceTimeBy(200); assertTrue("scrolt mee", sc.value < s0)
        rule.mainClock.advanceTimeBy(6000); assertEquals(0, sc.value)
        val target = Ui.dragTarget; rule.mainClock.autoAdvance = true; release(rule.onNodeWithText("To-do's"))
        assertEquals(0, target); assertEquals(listOf("tasks", "timed", "untimed", "done"), db.settings.blocks)
    }

    /* ---------- 4.4 ---------- */

    @Test fun taken_plusjeRechtsOnderDeVinkjes() {
        show(); addTask("Bellen")
        fun cx(desc: String) = rule.onNodeWithContentDescription(desc).fetchSemanticsNode().boundsInRoot.center.x
        val plus = cx("To-do toevoegen")
        assertEquals("zelfde lijn als het vinkje van een taak", cx("Bellen"), plus, 1f)
        assertEquals("zelfde lijn als het vinkje van een habit", cx("Water drinken"), plus, 1f)
    }

    @Test fun nieuwePersoon_smileyMetPlus() {
        db.addPerson("Oma Truus", emptyList()); AppStore.save()
        show(); tab("Inspiratie")
        rule.onAllNodesWithTag("persoon-avatar").filter(hasAnyAncestor(hasTestTag("persoon-kaart") and hasAnyDescendant(hasText("Oma Truus")))).onFirst().performScrollTo().assertExists()
    }

    /* ---------- 4.3 ---------- */

    private fun pixel(x: Float, y: Float): Int {
        rule.waitForIdle(); val v = rule.activity.window.decorView
        val bmp = Bitmap.createBitmap(v.width, v.height, Bitmap.Config.ARGB_8888); v.draw(android.graphics.Canvas(bmp)); return bmp.getPixel(x.toInt(), y.toInt())
    }

    @Test fun groepen_inklapbaar_metVoortgang_verslepen_cijfersBovenDeBalk() {
        show()
        rule.onNodeWithContentDescription("Gepland, 0 van 2 gedaan", substring = true).assertExists()
        rule.onNodeWithContentDescription("Ongepland, 0 van 2 gedaan", substring = true).assertExists()
        // 4.5: de balk staat tussen de filtertrechter en de cijfers, op één regel (geen zin eronder)
        rule.onNodeWithText("van 4 vandaag gedaan", substring = true).assertDoesNotExist()
        val nums = rule.onNodeWithText("0/4").fetchSemanticsNode().boundsInRoot; val bar = rule.onAllNodes(hasContentDescription("Voortgang") and !isTabRole()).onLast().fetchSemanticsNode().boundsInRoot
        val funnel = rule.onNodeWithContentDescription("Filter").fetchSemanticsNode().boundsInRoot
        assertTrue("balk rechts van de trechter", bar.left >= funnel.right - 1f); assertTrue("cijfers rechts van de balk", nums.left >= bar.right - 1f)
        assertTrue("op één regel", kotlin.math.abs(nums.center.y - bar.center.y) < 3f && kotlin.math.abs(funnel.center.y - bar.center.y) < 3f)
        assertTrue("breed genoeg (${bar.width / rule.density.density}dp)", bar.width / rule.density.density > 200f)
        rule.onNodeWithContentDescription("Mail opruimen").performClick(); rule.waitForIdle()
        rule.onNodeWithContentDescription("Gepland, 1 van 2 gedaan", substring = true).assertExists(); rule.onNodeWithText("1/4").assertExists()
        // inklappen: regels weg, stand bewaard
        grip("Gepland").performClick(); rule.waitForIdle()
        assertFalse(db.settings.timedOpen); rule.onNodeWithText("Wandelen").assertDoesNotExist()
        grip("Ongepland").performClick(); rule.waitForIdle()
        assertFalse(db.settings.untimedOpen); rule.onNodeWithText("Water drinken").assertDoesNotExist()
        assertFalse(Json.readV2(org.json.JSONObject(saved()))!!.settings.timedOpen)
        shot("22-groepen-ingeklapt")
        // de kop van Ongepland versleept de hele groep boven Gepland
        longDrag(grip("Ongepland"), gripTop("Gepland") - gripTop("Ongepland") - 20f)
        assertTrue(db.settings.blocks.indexOf("untimed") < db.settings.blocks.indexOf("timed"))
        assertTrue(gripTop("Ongepland") < gripTop("Gepland"))
        // 5.13 (gelijk aan web): ingeklapt een regel met de iconen; tikken daarop klapt ook open
        rule.onAllNodesWithTag("groep-ingeklapt").assertCountEquals(2)
        grip("Gepland").performClick(); rule.onAllNodesWithTag("groep-ingeklapt").onFirst().performClick(); rule.waitForIdle()
        rule.onNodeWithText("Wandelen").assertExists(); rule.onNodeWithText("Water drinken").assertExists()
    }

    @Test fun regenboog_drieSecondenIndrukken_aanBlijftAan_nogmaalsUit() {
        show()
        rule.onNodeWithContentDescription("Mail opruimen").performClick(); rule.waitForIdle()
        val bar = rule.onAllNodes(hasContentDescription("Voortgang") and !isTabRole()).onLast()      // 22 dec: niet het tabblad
        fun barPixel(): Int { rule.waitForIdle(); val b = bar.fetchSemanticsNode().boundsInRoot; return pixel(b.left + 3f, b.center.y) }   // melding erboven verschuift de balk
        val normal = barPixel()
        // 5.13 (gelijk aan web): een glazen buisje; in het midden ligt de kleur dicht bij de accentkleur
        val acc = LightPal.sage.toArgb()          // 22 dec (wens van Techpainter): salie, als de tabnamen
        assertTrue("standaardkleur (${Integer.toHexString(normal)})", listOf(16, 8, 0).all { sh -> kotlin.math.abs(((normal shr sh) and 255) - ((acc shr sh) and 255)) <= 28 })
        bar.performTouchInput { down(center); advanceEventTime(1000); up() }; rule.waitForIdle()
        assertFalse("kort indrukken doet niets", db.settings.rainbow)
        bar.performTouchInput { down(center) }; rule.mainClock.advanceTimeBy(3200); rule.waitForIdle()
        assertTrue("na 3 seconden aan", db.settings.rainbow)
        bar.performTouchInput { up() }; rule.waitForIdle()
        assertTrue("blijft aan na loslaten", db.settings.rainbow)
        assertNotEquals("regenboogkleur", normal, barPixel())
        shot("23-regenboog")
        bar.performTouchInput { down(center) }; rule.mainClock.advanceTimeBy(3200); bar.performTouchInput { up() }; rule.waitForIdle()
        assertFalse("nog eens 3 seconden: uit", db.settings.rainbow)
        assertEquals(normal, barPixel())
    }

    @Test fun tabbladen_gekozenTabZonderVlak_ookDonker() {
        db.settings.theme = "dark"; AppStore.save()
        show()
        val sel = rule.onNodeWithContentDescription("Dag").fetchSemanticsNode().boundsInRoot
        val d = rule.density.density
        // 22 dec (wens van Techpainter): een ronde balk met een groene knop onder het gekozen tabblad
        assertTrue("groene knop onder het gekozen tabblad", groen(pixel(sel.center.x, sel.top + 9f * d)))
        shot("29b-tabbladen-donker")
    }

    /** Toetsenbord nabootsen: Android meldt een toetsenbord van [px] pixels hoog aan het scherm. */
    private fun fakeKeyboard(px: Int) {
        val insets = androidx.core.view.WindowInsetsCompat.Builder()
            .setInsets(androidx.core.view.WindowInsetsCompat.Type.ime(), androidx.core.graphics.Insets.of(0, 0, 0, px))
            .setVisible(androidx.core.view.WindowInsetsCompat.Type.ime(), px > 0).build()
        rule.runOnUiThread { androidx.core.view.ViewCompat.dispatchApplyWindowInsets(rule.activity.window.decorView, insets) }
        rule.waitForIdle()
    }

    @Test fun habitBewerken_doelMeteenVeld_toetsenbordOpen_veldNaarBoven_opslaanZichtbaar() {
        val nieuw = db.createInInspiration("Kort wandelen", null, ALL_DAYS, null); AppStore.save()      // net toegevoegd: nog geen doel
        show(); tab("Habits")
        rule.onNodeWithText("Kort wandelen").performScrollTo().performTouchInput { swipeRight(startX = centerX, endX = centerX + 500f) }
        rule.waitForIdle(); rule.onNode(editPane).assertExists()
        assertNull("geen apart Android-venster meer", org.robolectric.shadows.ShadowDialog.getLatestDialog())
        rule.onNodeWithContentDescription("Doel toevoegen").assertDoesNotExist()
        val doel = rule.onNode(hasSetTextAction() and hasText("Doel (optioneel)"))
        val screenH = rule.activity.window.decorView.height.toFloat()
        val before = doel.fetchSemanticsNode().boundsInRoot.top
        doel.performClick(); doel.assertIsFocused()
        val kb = (screenH * 0.45f).toInt(); fakeKeyboard(kb)
        val after = doel.fetchSemanticsNode().boundsInRoot
        val save = rule.onNodeWithText("✓  Opslaan").fetchSemanticsNode().boundsInRoot
        assertTrue("veld naar boven ($before -> ${after.top})", after.top < before)
        assertTrue("veld boven het toetsenbord", after.bottom <= screenH - kb)
        assertTrue("Opslaan boven het toetsenbord (${save.bottom} <= ${screenH - kb})", save.bottom <= screenH - kb)
        shot("26-bewerken-toetsenbord")
        doel.performTextInput("10 minuten"); rule.onNodeWithText("✓  Opslaan").performClick(); rule.waitForIdle()
        assertEquals("10 minuten", db.habit(nieuw.id)!!.goal); rule.onNode(editPane).assertDoesNotExist()
        fakeKeyboard(0)
    }

    @Test @Config(qualifiers = "w400dp-h700dp-xhdpi")
    fun zoekveld_aantikken_schuiftNaarBoven() {
        show(); tab("Habits"); rule.waitForIdle()
        val field = rule.onNode(hasTestTag("habits-zoekveld"))
        val before = field.fetchSemanticsNode().boundsInRoot.top
        field.performClick(); rule.waitForIdle()
        val after = field.fetchSemanticsNode().boundsInRoot.top; val vp = Ui.viewport!!
        assertTrue("niet omlaag gesprongen ($before -> $after)", after <= before + 0.5f)
        // 22 dec: de tabbalk staat vast bovenaan; het zoekveld staat er net onder
        assertTrue("bovenaan in beeld, net onder de tabbalk ($after, viewport ${vp.top})", after >= vp.top - 1f && after <= vp.top + Sticky.headH + Sticky.tabH + 8 * 2f + 4f)
    }

    @Test fun personen_zoekbalk_filtertOpNaam() {
        show(); tab("Inspiratie")
        val field = rule.onNode(hasSetTextAction() and hasText("Zoek of voeg personen toe…"))
        val other = db.persons.first { it.key != "darwin" }.name("nl")
        rule.onNodeWithText(other).assertExists()
        field.performTextInput("darwin"); rule.waitForIdle()
        rule.onAllNodesWithText("Charles Darwin").onFirst().assertExists(); rule.onNodeWithText(other).assertDoesNotExist()   // 5.10: ook in de rolmodel-treffers
        rule.onNode(hasSetTextAction() and hasText("darwin")).performTextReplacement("xyzzy"); rule.waitForIdle()
        rule.onNodeWithText("Geen personen gevonden", substring = true).assertExists()
        rule.onNodeWithContentDescription("Zoekterm wissen").performClick(); rule.waitForIdle()
        rule.onNodeWithText(other).assertExists(); rule.onNodeWithText("Charles Darwin").assertExists()
    }

    @Test fun mapkleur_kiezenBijBewerken_kleurtMapEnHabits_ookInTeDoen() {
        val f = db.folders.first { !it.system }; val mail = db.habits.first { it.customName == "Mail opruimen" }
        db.setHabitFolder(mail.id, f.id); AppStore.save()
        show(); tab("Habits")
        val name = f.name("nl")
        rule.onAllNodesWithText(name).onFirst().performScrollTo().performTouchInput { swipeRight(startX = centerX, endX = centerX + 500f) }; rule.waitForIdle()
        rule.onNode(hasSetTextAction() and hasText(name)).assertExists()
        rule.onNodeWithContentDescription("Kleur van de map: geen").performClick(); rule.waitForIdle()
        rule.onNodeWithContentDescription("mint").performClick(); rule.waitForIdle()
        assertNull("pas bewaard met ✓", f.color)
        rule.onNodeWithContentDescription("Kleur van de map: mint").assertExists()
        rule.onAllNodesWithText("✓").onFirst().performClick(); rule.waitForIdle()
        assertEquals("C6F2D5", f.color)                                                     // 5.11: frissere mint (gelijk aan web)
        assertEquals("C6F2D5", Json.readV2(org.json.JSONObject(saved()))!!.folder(f.id)!!.color)
        shot("24-mapkleur")
        // Te doen: Mail opruimen (in die map) krijgt dezelfde kleur, Wandelen niet
        tab("Dag"); rule.waitForIdle()
        val m = rule.onNodeWithText("Mail opruimen").fetchSemanticsNode().boundsInRoot; val w = rule.onNodeWithText("Wandelen").fetchSemanticsNode().boundsInRoot
        // 5.11: met het verloop is de kleur niet meer precies de mapkleur; wel groen getint, en Wandelen niet
        val mc = pixel(m.left - 6f, m.center.y); val wc = pixel(w.left - 6f, w.center.y)
        assertTrue("Mail opruimen groen getint", android.graphics.Color.green(mc) > android.graphics.Color.red(mc) + 15)
        assertTrue("Wandelen niet groen", kotlin.math.abs(android.graphics.Color.green(wc) - android.graphics.Color.red(wc)) < 15)
        shot("25-mapkleur-vandaag")
    }

    /* ---------- 4.2 ---------- */

    @Test @Config(qualifiers = "w320dp-h800dp-xhdpi", fontScale = 1.3f)
    fun tabbladen_staanVast_passenNaastElkaar() {
        show()
        val w = rule.onRoot().fetchSemanticsNode().boundsInRoot.width
        for (lang in listOf("nl", "en")) {
            db.setLang(lang); AppStore.bump(); rule.waitForIdle()
            val names = if (lang == "nl") listOf("Dag", "Habits", "Inspiratie", "Voortgang") else listOf("Day", "Habits", "Inspiration", "Progress")
            val b = names.map { rule.onAllNodes(hasContentDescription(it) and isTabRole()).onFirst().fetchSemanticsNode().boundsInRoot }
            assertTrue("alle vier in beeld ($lang): ${b.last().right} <= $w", b.all { it.left >= 0f && it.right <= w })
            assertTrue("naast elkaar", b.zipWithNext().all { (a, c) -> a.right <= c.left + 0.5f })
            names.forEach { n ->                                   // tekst volledig zichtbaar, niet afgekapt
                val res = mutableListOf<androidx.compose.ui.text.TextLayoutResult>()
                rule.onNodeWithText(n).performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.GetTextLayoutResult) { it(res) }
                assertFalse("$n afgekapt ($lang)", res.single().hasVisualOverflow)
            }
        }
        // geen horizontaal scrollbare tabrij meer
        rule.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.HorizontalScrollAxisRange)).assertCountEquals(0)
        db.setLang("nl"); AppStore.bump(); rule.waitForIdle(); shot("21-tabbladen-smal")
    }

    /* ---------- 4.0: overige punten ---------- */

    /** 5.9 (1.1): afvinken = schaalpuls en fade (260 ms) op de oude plek; rijen die niet bewegen, houden hun y; daarna veren de rijen eronder omhoog. */
    /** 30 dec (Techpainter): afvinken en meteen naar Habits; terug in Dag staat de habit gewoon in Gedaan, zonder opnieuw te verdwijnen of een leeg blokje. */
    @Test fun p514_afvinken_tabWisselTijdensWegzakken_geenLeegBlokje() {
        TestClock.minute = 7 * 60
        show()
        val wandel0 = rule.onNode(hasContentDescription("Wandelen") and hasClickAction()).fetchSemanticsNode().positionInRoot.y
        rule.mainClock.autoAdvance = false
        rule.onNode(hasContentDescription("Mail opruimen") and hasClickAction()).performClick()
        rule.mainClock.advanceTimeBy(300)                                  // nog in de 700 ms dat de regel blijft staan
        rule.onAllNodes(hasContentDescription("Habits") and isTabRole()).onFirst().performClick(); rule.mainClock.advanceTimeBy(500)
        rule.mainClock.autoAdvance = true; rule.waitForIdle()
        assertTrue("geen wegzakkende regel meer", DoneMove.pending.isEmpty())
        tab("Dag"); rule.waitForIdle()
        assertTrue("Wandelen is opgeschoven naar de plek van Mail opruimen", rule.onNode(hasContentDescription("Wandelen") and hasClickAction()).fetchSemanticsNode().positionInRoot.y < wandel0 - 10f)
    }

    @Test fun v59_afvinken_nietBewegendeRijenBlijvenStaan_rijenEronderVerenOmhoog() {
        TestClock.minute = 7 * 60         // vaste tijd: de nu-lijn staat niet tussen de rijen (de test hing af van de klok)
        show()
        fun node(t: String) = rule.onNode(hasContentDescription(t) and hasClickAction()).fetchSemanticsNode()
        fun top(t: String) = node(t).positionInRoot.y
        val mail0 = top("Mail opruimen"); val wandel0 = top("Wandelen")
        rule.mainClock.autoAdvance = false
        rule.onNode(hasContentDescription("Mail opruimen") and hasClickAction()).performClick()
        var lastWandel = wandel0
        // 5.13 (gelijk aan web): eerst blijft de regel 700 ms staan, dan zakt hij 360 ms weg; niemand anders beweegt in die tijd
        for (t in 0 until (DoneMove.HOLD + DoneMove.LEAVE) / 16 - 1) {
            rule.mainClock.advanceTimeBy(16)
            assertEquals("Wandelen blijft staan tijdens de fade ($t)", wandel0, top("Wandelen"), 0.5f)
        }
        val moving = mutableListOf<Float>()
        for (t in 0 until 40) {
            rule.mainClock.advanceTimeBy(16); moving += top("Wandelen")
            assertTrue("Wandelen blijft zichtbaar tijdens het schuiven ($t)", node("Wandelen").boundsInRoot.height > 40f)
        }
        rule.mainClock.autoAdvance = true; rule.waitForIdle()
        val end = top("Wandelen")
        assertTrue("Wandelen staat nu hoger", end < wandel0 - 10f)
        assertTrue("met een veer: tussenstanden, niet in één sprong", moving.any { it < wandel0 - 1f && it > end + 1f })
        assertTrue("lichte overshoot, niet ver voorbij het doel", moving.min() >= end - 12f)
        assertEquals("Mail opruimen staat nu in Gedaan, eronder", true, top("Mail opruimen") > end)
        assertTrue(mail0 < wandel0)
    }

    @Test fun vetgedrukt_habitInHetHuidigeUur_alleenVandaag_nietAlsGedaan() {
        val h = db.habits.first { it.customName == "Wandelen" }
        val hour = java.time.LocalTime.now(Reminders.zone).hour
        h.times = listOf("%02d:00".format(hour)); h.startDate = null; AppStore.save()
        show()
        fun state() = rule.onNode(hasContentDescription("Wandelen") and hasClickAction()).fetchSemanticsNode().config[SemanticsProperties.StateDescription]
        assertEquals("niet gedaan, nu aan de beurt", state())
        rule.onNode(hasContentDescription("Mail opruimen") and hasClickAction()).let { n ->
            if (hour != 8) n.assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, "niet gedaan")) }
        rule.onNode(hasContentDescription("Water drinken") and hasClickAction()).assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, "niet gedaan"))
        rule.onNode(hasContentDescription("Wandelen") and hasClickAction()).performClick(); rule.mainClock.advanceTimeBy(600)
        assertEquals("gedaan", state())
        selectDay(addDaysKey(today, -1)); rule.waitForIdle()
        assertFalse(state().contains("nu aan de beurt"))
    }

    @Test fun emojikiezer_volgtAppThema_witInDonker_zwartInBeige() {
        fun colors(dark: Boolean) = emojiContext(app, dark).obtainStyledAttributes(intArrayOf(android.R.attr.textColorPrimary, android.R.attr.colorControlNormal)).let {
            val c = listOf(it.getColor(0, 0), it.getColor(1, 0)); it.recycle(); c }
        assertEquals(listOf(android.graphics.Color.WHITE, android.graphics.Color.WHITE), colors(true))
        assertEquals(listOf(android.graphics.Color.BLACK, android.graphics.Color.BLACK), colors(false))
        val night = emojiContext(app, true).resources.configuration.uiMode and android.content.res.Configuration.UI_MODE_NIGHT_MASK
        assertEquals(android.content.res.Configuration.UI_MODE_NIGHT_YES, night)
    }

    @Test fun appnaam_CrossHabit_inLauncherEnMeldingen() {
        // de testversie (debug) heet "CrossHabit test" en staat naast de echte app; de echte app heet CrossHabit
        val name = if (app.packageName.endsWith(".test")) "CrossHabit test" else "CrossHabit"
        assertEquals(name, app.packageManager.getApplicationLabel(app.applicationInfo).toString())
        assertEquals(name, app.getString(R.string.app_name))
        assertTrue(File(System.getProperty("user.dir"), "src/main/res/values/strings.xml").readText().contains(">CrossHabit</string>"))
        assertEquals("To-do's", trl("nl", "tasks_title")); assertEquals("To-do's", trl("en", "tasks_title"))
        Reminders.testNotice(app)
        val nm = shadowOf(app.getSystemService(NotificationManager::class.java))
        assertTrue(nm.allNotifications.any { it.extras.getString("android.title") == "CrossHabit" })
    }

    @Test fun melding_annuleer_haaltRestVanVandaagWeg_gedaanVinktJuisteDag() {
        val h = db.habits.first { it.customName == "Mail opruimen" }; h.times = listOf("08:00", "23:59"); AppStore.save()
        show()
        ActionReceiver().onReceive(app, android.content.Intent(app, ActionReceiver::class.java).setAction(Reminders.ACTION_CANCEL)
            .putExtra(Reminders.EXTRA_HABIT, Reminders.slotKey(h.id, "08:00")).putExtra(Reminders.EXTRA_DATE, today))
        assertTrue(cancelKey(today, h.id) in AppStore.rt.cancelled)
        assertTrue(Planner.upcoming(db, System.currentTimeMillis(), Reminders.zone, 1, AppStore.rt).none { it.first == h.id })
        assertEquals(listOf("08:00", "23:59"), db.habit(h.id)!!.times)
        // "Gedaan" van een melding van gisteren vinkt gisteren af, niet vandaag
        val yesterday = addDaysKey(today, -1)
        ActionReceiver().onReceive(app, android.content.Intent(app, ActionReceiver::class.java).setAction(Reminders.ACTION_DONE)
            .putExtra(Reminders.EXTRA_HABIT, Reminders.slotKey(h.id, "23:59")).putExtra(Reminders.EXTRA_DATE, yesterday))
        assertTrue(db.isChecked(h.id, yesterday, "23:59")); assertFalse(db.isChecked(h.id, today, "23:59"))
    }

    @Test fun spraak_microfoonStartAndroidHerkenning_tekstInVeld_nietOpgeslagen() {
        val act = rule.activity
        show()
        rule.onNodeWithContentDescription("To-do toevoegen").performScrollTo().performClick(); rule.waitForIdle()
        rule.onNode(hasSetTextAction() and hasText("Nieuwe to-do")).performTextInput("Brood")
        rule.onNodeWithContentDescription("Inspreken: Nieuwe to-do").assertExists().performClick(); rule.waitForIdle()
        val started = shadowOf(act).nextStartedActivityForResult
        assertEquals(android.speech.RecognizerIntent.ACTION_RECOGNIZE_SPEECH, started.intent.action)
        assertEquals("nl-NL", started.intent.getStringExtra(android.speech.RecognizerIntent.EXTRA_LANGUAGE))
        shadowOf(act).receiveResult(started.intent, android.app.Activity.RESULT_OK,
            android.content.Intent().putStringArrayListExtra(android.speech.RecognizerIntent.EXTRA_RESULTS, arrayListOf("en melk")))
        rule.waitForIdle()
        rule.onNode(hasSetTextAction() and hasText("Brood en melk")).assertExists()
        assertTrue("niet automatisch opgeslagen", db.activeTasks().isEmpty())
        // 4.8: opnieuw op de microfoon = het vorige ingesproken resultaat verdwijnt; zelf getypt ("Brood") blijft
        rule.onNodeWithContentDescription("Inspreken: Nieuwe to-do").performClick(); rule.waitForIdle()
        rule.onNode(hasSetTextAction() and hasText("Brood")).assertExists(); rule.onNode(hasSetTextAction() and hasText("Brood en melk")).assertDoesNotExist()
        val again = shadowOf(act).nextStartedActivityForResult
        shadowOf(act).receiveResult(again.intent, android.app.Activity.RESULT_OK,
            android.content.Intent().putStringArrayListExtra(android.speech.RecognizerIntent.EXTRA_RESULTS, arrayListOf("en kaas")))
        rule.waitForIdle(); rule.onNode(hasSetTextAction() and hasText("Brood en kaas")).assertExists()
        // niets verstaan: melding
        rule.onNodeWithContentDescription("Inspreken: Nieuwe to-do").performClick(); rule.waitForIdle()
        val third = shadowOf(act).nextStartedActivityForResult
        shadowOf(act).receiveResult(third.intent, android.speech.RecognizerIntent.RESULT_NO_MATCH, null); rule.waitForIdle()
        assertEquals("Geen tekst herkend. Probeer het nog eens of typ de tekst.", org.robolectric.shadows.ShadowToast.getTextOfLatestToast())
        // geen spraakapp op het toestel
        shadowOf(app).checkActivities(true)
        rule.onNodeWithContentDescription("Inspreken: Nieuwe to-do").performClick(); rule.waitForIdle()
        assertTrue(org.robolectric.shadows.ShadowToast.getTextOfLatestToast().startsWith("Spraakherkenning is niet beschikbaar"))
    }

    @Test fun spraak_microfoonInAlleTekstvelden_filterLinksMicRechts() {
        show(); tab("Habits")
        rule.onNode(hasTestTag("habits-zoekveld")).performClick(); rule.waitForIdle()            // 5.12: op een smal scherm de microfoon alleen met focus
        val search = rule.onNode(hasTestTag("habits-zoekveld")).fetchSemanticsNode().boundsInRoot
        val filter = rule.onAllNodesWithContentDescription("Filter").fetchSemanticsNodes().first { it.boundsInRoot.top >= search.top - 1 && it.boundsInRoot.bottom <= search.bottom + 1 }.boundsInRoot
        val mic = rule.onNodeWithContentDescription("Inspreken: Zoek of voeg habits toe…").fetchSemanticsNode().boundsInRoot
        assertTrue("filter links", filter.left < search.left + search.width / 3); assertTrue("microfoon rechts", mic.right > search.right - search.width / 3)
        assertTrue("geen overlap", filter.right <= mic.left)
        shot("18-zoekveld-microfoon")
        tab("Instellingen")
        rule.onNodeWithContentDescription("Inspreken: Nieuwe categorie").assertDoesNotExist()          // 5.9: geen microfoon bij categorieën
    }

    /* ---------- 3.9 ---------- */

    @Test fun teDoen_uitstellenViaMelding_tijdVerschuift_wekkerGezet() {
        // 31 dec (Techpainter): de test speelt altijd rond het middaguur. Tussen 23 en 24 uur viel "over een uur" op de volgende dag
        // (dat doet de app terecht) en stond de nieuwe tijd dus niet in de lijst van vandaag, zodat de test alleen toen faalde.
        val tz0 = java.util.TimeZone.getDefault()
        java.util.TimeZone.setDefault(java.util.TimeZone.getTimeZone(java.time.ZoneOffset.ofHours(12 - java.time.ZonedDateTime.now(java.time.ZoneOffset.UTC).hour)))
        try { uitstellenViaMelding() } finally { java.util.TimeZone.setDefault(tz0) }
    }
    private fun uitstellenViaMelding() {
        val mail = db.habits.first { it.customName == "Mail opruimen" }
        show()
        rule.onNodeWithContentDescription("Dag").assertExists()
        val before = System.currentTimeMillis()
        ActionReceiver().onReceive(app, android.content.Intent(app, ActionReceiver::class.java).setAction(Reminders.ACTION_SNOOZE).putExtra(Reminders.EXTRA_HABIT, Reminders.slotKey(mail.id, "08:00")))
        rule.waitForIdle()
        val newTime = hmOf(before + 60 * MIN, Reminders.zone)
        rule.onNodeWithContentDescription("Tijdstip $newTime wijzigen (standaard 08:00)").assertExists()
        val am = shadowOf(app.getSystemService(AlarmManager::class.java))
        val alarm = am.scheduledAlarms.minByOrNull { it.triggerAtTime }!!
        assertTrue("wekker binnen 1 uur (${alarm.triggerAtTime - before})", alarm.triggerAtTime <= before + 60 * MIN + 2000)
        assertEquals("standaardtijd blijft", listOf("08:00"), db.habit(mail.id)!!.times)
        assertTrue(AppStore.rt.snoozes.any { it.first == "${mail.id}|08:00" })
    }

    @Test fun dagritmes_geenIcoon_smileyMetPlus_datumAchtergrond() {
        // 5.10: Darwin heeft nu een aangeleverde avatar (die gaat voor het icoon); daarom een persoon zonder avatar
        db.addRoleModel("Oma Truus", ""); AppStore.save()
        show()
        val p = LightPal; assertTrue(p.dateBg != p.bg)
        tab("Inspiratie")
        rule.onAllNodesWithTag("persoon-avatar").filter(hasAnyAncestor(hasTestTag("persoon-kaart") and hasAnyDescendant(hasText("Oma Truus")))).onFirst().performScrollTo().assertExists().performClick(); rule.waitForIdle()
        // 22 dec: het venster Avatar of emoji; zonder avatar geen "Gebruik deze avatar", zonder emoji geen "Geen icoon"
        rule.onNodeWithTag("avatar-venster").assertExists(); rule.onNodeWithTag("avatar-gebruik").assertDoesNotExist(); rule.onNodeWithTag("avatar-foto").assertExists()
        rule.onNodeWithTag("tab-emoji").performClick(); rule.waitForIdle(); rule.onNodeWithText("Geen icoon").assertDoesNotExist()
        shot("13-geen-icoon")
    }

    /* ---------- 3.10 ---------- */

    /** Habit bewerken met weinig ruimte (zoals met het toetsenbord open): Opslaan zichtbaar, leesbaar en bruikbaar; microfoon in naam en doel. */
    private fun opslaanZichtbaar(name: String) {
        val h = db.habits.first { it.key == "s03" }; var closed = false
        rule.setContent { AppTheme { EditHabitLayer(h) { closed = true } } }
        rule.onNode(hasSetTextAction() and hasText("Even helemaal opgaan in een ander verhaal.")).performClick()
        rule.onNodeWithContentDescription("Inspreken: Naam").assertExists(); rule.onNodeWithContentDescription("Inspreken: Doel").assertExists()
        rule.onNodeWithText("✓  Opslaan").assertIsDisplayed(); rule.onNodeWithText("Annuleren").assertIsDisplayed()
        val b = rule.onNodeWithText("✓  Opslaan").fetchSemanticsNode().boundsInRoot
        val dv = rule.activity.window.decorView; val win = androidx.compose.ui.geometry.Rect(0f, 0f, dv.width.toFloat(), dv.height.toFloat())   // het scherm
        assertTrue("Opslaan helemaal in beeld ($b in $win)", b.top >= win.top && b.bottom <= win.bottom)
        val v = rule.activity.window.decorView
        val img = Bitmap.createBitmap(v.width, v.height, Bitmap.Config.ARGB_8888).also { v.draw(android.graphics.Canvas(it)) }
        File(out, "$name.png").outputStream().use { img.compress(Bitmap.CompressFormat.PNG, 100, it) }
        rule.onNodeWithText("✓  Opslaan").performClick(); rule.waitForIdle()
        assertTrue(closed)
    }
    @Config(qualifiers = "w360dp-h330dp")            // klein toestel, zo weinig ruimte als met het toetsenbord open
    @Test fun habitBewerken_kleinToestel_opslaanZichtbaar() = opslaanZichtbaar("19a-opslaan-klein")
    @Config(qualifiers = "w320dp-h300dp", fontScale = 2.0f)   // klein toestel met grote systeemletters
    @Test fun habitBewerken_groteLetters_opslaanZichtbaar() = opslaanZichtbaar("19b-opslaan-grote-letters")
    @Config(qualifiers = "w800dp-h500dp-xhdpi")      // groot toestel/tablet met toetsenbord
    @Test fun habitBewerken_grootToestel_opslaanZichtbaar() = opslaanZichtbaar("19c-opslaan-groot")
    @Config(qualifiers = "w673dp-h420dp")            // opengevouwen foldable met toetsenbord
    @Test fun habitBewerken_foldable_opslaanZichtbaar() = opslaanZichtbaar("19d-opslaan-foldable")
    @Test fun opslaanKnop_contrastMinstens45() {
        for (pal in listOf(LightPal, DarkPal)) {
            fun ratio(a: androidx.compose.ui.graphics.Color, b: androidx.compose.ui.graphics.Color): Double {
                val l1 = a.luminance() + 0.05; val l2 = b.luminance() + 0.05; return maxOf(l1, l2) / minOf(l1, l2) }
            assertTrue("Opslaan ${pal.dark}", ratio(pal.onBtn, pal.accBtn) >= 4.5); assertTrue("uitgeschakeld ${pal.dark}", ratio(pal.disabledFg, pal.disabledBg) >= 4.5)
        }
    }

    @Test fun icoonkiezer_schermvullend_sluiten() {
        show(); tab("Habits")                                                                          // 5.12: geen categorieën meer; het icoonvak van een habit
        rule.onAllNodesWithTag("ri-emoji").onFirst().performClick(); rule.waitForIdle()
        rule.onNodeWithText("Kies een icoon").assertIsDisplayed()
        rule.onNodeWithContentDescription("Sluiten").performClick(); rule.waitForIdle()
        rule.onNodeWithText("Kies een icoon").assertDoesNotExist()
    }

    /* ---------- 4.6 ---------- */

    /** 5.0: onderstreepstijl: geen vlak, een kort balkje onder het actieve label op de dunne lijn, een streepje tussen elk paar tabbladen. */
    /** Duidelijk groen (de knop heeft een verloop, dus geen vaste kleur). */
    private fun groen(c: Int): Boolean { val r = (c shr 16) and 255; val g = (c shr 8) and 255; val b = c and 255; return g > r + 15 && g > b + 8 }

    @Test fun tabbladen_rondeBalk_groeneKnopSchuiftMee() {
        show(); rule.waitForIdle()
        val d = rule.density.density
        fun b(n: String) = rule.onAllNodes(hasContentDescription(n) and isTabRole()).onFirst().fetchSemanticsNode().boundsInRoot
        val t = listOf("Dag", "Habits", "Inspiratie", "Voortgang").map { b(it) }
        // 22 dec (Techpainter): vier even brede tabbladen
        assertTrue("even breed", t.map { it.width }.let { it.max() - it.min() < 3f })
        // 22 dec (wens van Techpainter): een ronde balk met een groene knop onder het gekozen tabblad
        val y = t[0].top + 9f * d
        assertTrue("groene knop onder Dag", groen(pixel(t[0].center.x, y)))
        assertTrue("geen knop onder Habits", !groen(pixel(t[1].center.x, y)))
        shot("29-tabbladen")
        rule.onNodeWithContentDescription("Inspiratie").performClick(); rule.mainClock.advanceTimeBy(400); rule.waitForIdle()
        assertEquals(t[2], b("Inspiratie")); assertEquals(t[0], b("Dag"))
        assertTrue("knop is meegeschoven", groen(pixel(t[2].center.x, y)))
        assertTrue(!groen(pixel(t[0].center.x, y)))
    }

    /** Het quotevak heeft een vaste maat (de langste quote past erin): wisselen laat de tabbladen eronder niet verspringen. */
    @Test fun quotevak_vasteMaat_langsteQuotePast() = quotevakVast()
    @Test @Config(qualifiers = "w320dp-h640dp", fontScale = 1.3f)
    fun quotevak_vasteMaat_smalScherm_groteLetters() = quotevakVast()
    private fun quotevakVast() {
        show(); rule.onNodeWithContentDescription("Quotes").performClick(); rule.waitForIdle()
        val q = Quotes.all(app)
        fun tabTop() = rule.onNodeWithContentDescription("Dag").fetchSemanticsNode().boundsInRoot.top
        val top0 = tabTop(); val tops = mutableSetOf(top0)
        repeat(25) {
            val cur = q.first { rule.onAllNodesWithText("\u201C" + it.nl + "\u201D").fetchSemanticsNodes().isNotEmpty() }
            val by = rule.onNodeWithText("\u2014 " + cur.by("nl")).fetchSemanticsNode().boundsInRoot
            assertTrue("auteur past binnen het vak (${by.bottom} < ${tabTop()})", by.bottom < tabTop())
            rule.onNodeWithText("\u201C" + cur.nl + "\u201D").performClick(); rule.waitForIdle(); tops += tabTop()
        }
        // 22 dec (wens van Techpainter): het vak volgt de quote zoals op web; de tabbladen mogen dus meebewegen
        assertTrue(tops.isNotEmpty())
    }

    /** Auto volgt de donkere modus van Android, ook zonder zuinige stand. */
    @Test @Config(qualifiers = "night")
    fun weergaveAuto_volgtDonkereModusVanAndroid() {
        Ui.powerSave = false; assertEquals("auto", db.settings.theme)
        show(); rule.waitForIdle()
        assertTrue(Ui.systemDark); assertTrue(Ui.isDark())
        val h = rule.activity.window.decorView.height
        assertEquals("donkere achtergrond", DarkPal.bg.toArgb(), pixel(4f, h - 120f))
        // Licht blijft licht, ook met donkere modus aan
        db.settings.theme = "light"; AppStore.bump(); rule.waitForIdle(); assertFalse(Ui.isDark())
    }
    @Test fun weergaveAuto_zonderDonkereModus_licht() {
        Ui.powerSave = false; show(); rule.waitForIdle(); assertFalse(Ui.systemDark); assertFalse(Ui.isDark())
        Ui.powerSave = true; rule.waitForIdle(); assertTrue("zuinige stand blijft donker maken", Ui.isDark()); Ui.powerSave = false
    }

    /* ---------- 4.9 ---------- */

    @Test fun habits_sorterenOp_dropdown_directToegepast() {
        show(); tab("Habits")
        rule.onNodeWithText("Sorteren op").assertDoesNotExist(); rule.onNodeWithText("Nieuwste").assertDoesNotExist()   // 5.1: alleen een icoon
        rule.onNodeWithContentDescription("Sorteren: Nieuwste").performClick(); rule.waitForIdle()
        rule.onNodeWithText("Handmatig").assertExists(); rule.onNodeWithText("Oudste").assertExists()                   // 5.2: Handmatig is terug
        rule.onNodeWithText("Naam (A–Z)").performClick(); rule.waitForIdle()
        assertEquals("az", db.settings.sort); rule.onNodeWithText("Oudste").assertDoesNotExist()            // menu dicht
        rule.onNodeWithContentDescription("Sorteren: Naam (A–Z)").assertExists()
        fun top(n: String) = rule.onNodeWithText(n).fetchSemanticsNode().boundsInRoot.top
        val names = listOf("Mail opruimen", "Niet vandaag", "Wandelen", "Water drinken")
        assertEquals(names, names.sortedBy { top(it) })
        rule.onNodeWithContentDescription("Sorteren: Naam (A–Z)").performClick(); rule.onNodeWithText("Naam (Z–A)").performClick(); rule.waitForIdle()
        assertEquals(names.reversed(), names.sortedBy { top(it) })
        assertEquals("za", Json.parseImport(Json.exportText(db))!!.settings.sort)
    }
    @Test fun dag_pijltjesEnTerugNaarVandaag() {
        show()
        rule.onNodeWithContentDescription("Terug naar vandaag").assertDoesNotExist()
        rule.onNodeWithText("\u2039").assertExists(); rule.onNodeWithText("\u203A").assertExists(); rule.onNodeWithText("<").assertDoesNotExist()
        rule.onNodeWithContentDescription("Volgende dag").performClick(); rule.waitForIdle()
        assertEquals(Days.shift(today, 1), Ui.selDate()); rule.onNodeWithText("Morgen").assertExists()
        rule.onNodeWithText("Vandaag").assertDoesNotExist()                                         // compacte knop: alleen ↻
        rule.onNodeWithContentDescription("Terug naar vandaag").performClick(); rule.waitForIdle()
        assertEquals(today, Ui.selDate())
        rule.onNodeWithContentDescription("Vorige dag").performClick(); rule.waitForIdle(); rule.onNodeWithText("Gisteren").assertExists()
    }
    @Test fun taak_vegenRechtsBewerken_linksVerwijderen() {
        db.addTask("Boodschappen doen", today); AppStore.save()
        show()
        rule.onNodeWithText("Boodschappen doen").performScrollTo().performTouchInput { swipeRight(startX = centerX, endX = centerX + 500f) }; rule.waitForIdle()
        rule.onNode(hasSetTextAction() and hasText("Boodschappen doen")).assertExists(); rule.onNodeWithText("Annuleren").performClick(); rule.waitForIdle()
        rule.onNodeWithText("Boodschappen doen").performTouchInput { swipeLeft(startX = centerX, endX = centerX - 700f) }; rule.waitForIdle()
        rule.onNodeWithContentDescription("Verwijder to-do Boodschappen doen").performClick(); rule.waitForIdle()
        assertTrue(db.tasks.none { it.text == "Boodschappen doen" })
        rule.onNodeWithText("Ongedaan maken").assertDoesNotExist(); rule.onNodeWithText("verwijderd", substring = true).assertDoesNotExist()   // direct weg, geen melding
    }
    @Test fun personen_zoekbalkBlijftBovenaanTijdensZoeken() {
        show(); tab("Inspiratie")
        rule.onNode(hasSetTextAction() and hasText("Zoek of voeg personen toe…")).performClick(); rule.waitForIdle()
        rule.onNode(hasSetTextAction() and hasText("Zoek of voeg personen toe…")).performTextInput("kafka"); rule.mainClock.advanceTimeBy(1000); rule.waitForIdle()
        val field = rule.onNode(hasSetTextAction() and hasText("kafka")).fetchSemanticsNode().boundsInRoot.top; val vp = Ui.viewport!!.top
        assertTrue("zoekveld bovenaan, net onder de tabbalk (${field - vp})", field - vp < 60f + Sticky.headH + Sticky.tabH)
        rule.onAllNodesWithText("Franz Kafka").onFirst().assertExists(); rule.onNodeWithText("Charles Darwin").assertDoesNotExist()   // 5.10: ook in de rolmodel-treffers
    }
    @Test fun maand_vakjesInDeKleurVanDeMap() {
        val h = db.habits.first { it.customName == "Wandelen" }; val f = db.addFolder("Buiten")!!; db.setFolderColor(f.id, PASTELS.first()); db.setHabitFolder(h.id, f.id)
        db.toggleCheck(h.id, today); AppStore.save()
        show(); tab("Voortgang"); rule.waitForIdle()
        rule.onNode(hasContentDescription("Wandelen:", substring = true) and hasClickAction()).performClick(); rule.mainClock.advanceTimeBy(1000); rule.waitForIdle()   // 5.3: balk uitklappen
        val day = LocalDate.now(Reminders.zone).dayOfMonth.toString()
        val cell = rule.onAllNodesWithText(day, useUnmergedTree = true).fetchSemanticsNodes().map { it.boundsInRoot }
        val want = pastel(db.habitColor(h)!!, LightPal)!!.let { c -> android.graphics.Color.argb((c.alpha * 255).toInt(), (c.red * 255 + .5f).toInt(), (c.green * 255 + .5f).toInt(), (c.blue * 255 + .5f).toInt()) }
        val got = cell.map { pixel(it.left - 8f, it.center.y) }
        assertTrue("een vakje in de mapkleur: ${Integer.toHexString(want)} in ${got.map { Integer.toHexString(it) }}", got.any { it == want })
    }

    @Test fun inspiratie_sorterenOp_personen() {
        val oma = db.addPerson("Aaltje", emptyList()); AppStore.save()
        show(); tab("Inspiratie")
        fun top(n: String) = rule.onNodeWithText(n).fetchSemanticsNode().positionInRoot.y      // 31 dec: niet afgeknipt (de lijst is langer dan het scherm)
        assertTrue("Nieuwste: eigen persoon bovenaan", top("Aaltje") < top("Benjamin Franklin"))
        rule.onNodeWithContentDescription("Sorteren: Nieuwste").performClick(); rule.waitForIdle()
        rule.onNodeWithText("Naam (Z–A)").performClick(); rule.waitForIdle()
        assertEquals("za", db.settings.personSort); assertEquals("new", db.settings.sort)
        assertTrue(top("Vincent van Gogh") < top("Aaltje")); assertTrue(top("Benjamin Franklin") < top("Aaltje"))
        rule.onNodeWithContentDescription("Sorteren: Naam (Z–A)").performClick(); rule.onNodeWithText("Naam (A–Z)").performClick(); rule.waitForIdle()
        assertTrue(top("Aaltje") < top("Albert Einstein")); assertTrue(top("Albert Einstein") < top("Benjamin Franklin"))
        rule.onNodeWithContentDescription("Sorteren: Naam (A–Z)").performClick(); rule.onNodeWithText("Oudste").performClick(); rule.waitForIdle()
        assertTrue(top("Benjamin Franklin") < top("Aaltje"))
        assertEquals("old", Json.parseImport(Json.exportText(db))!!.settings.personSort); assertNotNull(oma)
    }
    @Test fun tabbladen_vullenSamenDeBreedte() {
        show()
        val b = listOf("Dag", "Habits", "Inspiratie", "Voortgang").map { rule.onAllNodes(hasContentDescription(it) and isTabRole()).onFirst().fetchSemanticsNode().boundsInRoot }
        assertTrue("vier even brede tabbladen", b.map { it.width }.let { it.max() - it.min() < 3f })
        val full = Ui.viewport!!.width - with(rule.density) { 28.dp.toPx() + 2 * TABS_SIDE.toPx() }          // binnen de zijmarges van 14dp en de balkrand
        assertEquals("samen de hele breedte", full, b.last().right - b.first().left, 4f)
        assertTrue("raakvlak minstens 44dp", b.all { it.height >= with(rule.density) { 44.dp.toPx() } - 1f })
    }
    @Test fun instellingen_geenMeldingDubbeleNamen() {
        db.createHabit("Wandelen", null, ALL_DAYS, null); AppStore.save()
        show(); rule.onNodeWithContentDescription("Instellingen").performClick(); rule.waitForIdle()
        rule.onNodeWithText("dezelfde naam", substring = true).assertDoesNotExist()
    }
    /** 5.6.1: ook gepland in Dag: tijd en dagen blijven staan, met "•  In Habits" erachter (vertaald). */
    @Test fun inspiratie_charlesBabbage_metHabits_tijdEnDagenBlijven() {
        // 12-2026: 14 habits; de zaterdagavond (p.babbage.3) heeft alleen een dag, geen tijd
        val b = db.persons.first { it.key == "babbage" }; assertEquals(14, b.habitIds.size)
        val h = db.habit(b.habitIds.first { db.habit(it)?.key == "p.babbage.3" })!!; assertEquals(setOf(6), h.days); assertEquals(emptyList<String>(), h.times)
        HabitLinks.addToLibrary(db, h.id)!!.let { db.setActive(it.id, true) }; AppStore.save()
        show(); tab("Inspiratie"); rule.onNodeWithText("Charles Babbage").performScrollTo().performClick(); rule.waitForIdle()
        // 5.12 (gelijk aan web): geen dagen bij een persoon; de habit zonder tijd staat er met alleen zijn naam
        rule.onNodeWithText(h.name("nl")).performScrollTo().assertExists(); rule.onNodeWithText(planLabel(h, "nl"), substring = true).assertDoesNotExist()
    }

    /* ---------- 5.0 ---------- */

    @Test fun habitUitPersonen_opslaanZonderWijzigingEnMetAndereTijden() {
        val darwin = db.persons.first { it.key == "darwin" }; val k = HabitLinks.addToLibrary(db, darwin.habitIds.first())!!; AppStore.save()
        show(); tab("Habits")
        fun edit() { rule.onNodeWithText("Werk in ongestoorde blokken met volledige aandacht").performScrollTo().performTouchInput { swipeRight(startX = centerX, endX = centerX + 500f) }; rule.waitForIdle() }
        edit(); rule.onNode(editPane).assertExists()
        rule.onAllNodesWithText("✓  Opslaan").onLast().performClick(); rule.waitForIdle()
        rule.onNode(editPane).assertDoesNotExist(); rule.onNodeWithText("bestaat al", substring = true).assertDoesNotExist()
        assertEquals(1, db.library().count { it.name("nl") == "Werk in ongestoorde blokken met volledige aandacht" })          // geen tweede kopie
        // andere dagen: werkt ook, alleen de kopie verandert
        edit(); firstDayOff()      // maandag uit
        rule.onAllNodesWithText("✓  Opslaan").onLast().performClick(); rule.waitForIdle()
        rule.onNode(editPane).assertDoesNotExist(); assertFalse(1 in db.habit(k.id)!!.days)
        assertTrue(1 in db.habit(darwin.habitIds.first())!!.days)
        // een echte dubbele naam in Habits wordt nog wel gemeld
        assertTrue(db.nameTakenFor(k, "Water drinken")); assertFalse(db.nameTakenFor(k, k.name("nl")))
    }
    @Test fun habitBewerken_mapKiezen_compact_geenRondjes_vinkje() {
        val h = db.habits.first { it.customName == "Wandelen" }; val f = db.addFolder("Buiten")!!; AppStore.save()
        show(); tab("Habits")
        rule.onNodeWithText("Wandelen").performScrollTo().performTouchInput { swipeRight(startX = centerX, endX = centerX + 500f) }; rule.waitForIdle()
        rule.onNodeWithContentDescription("Map: Ongesorteerd").performScrollTo().performClick(); rule.waitForIdle()
        rule.onNodeWithTag("menu-vinkje", useUnmergedTree = true).assertExists()                           // vinkje bij de gekozen map
        val row = rule.onNode(hasText("Buiten") and hasClickAction()).performScrollTo().fetchSemanticsNode().boundsInRoot
        assertEquals("compacte rij van 38dp", with(rule.density) { 38.dp.toPx() }, row.height, 2f)
        rule.onNode(hasText("Buiten") and hasClickAction()).performClick(); rule.waitForIdle()
        rule.onNodeWithContentDescription("Map: Buiten").assertExists()
        rule.onAllNodesWithText("✓  Opslaan").onLast().performClick(); rule.waitForIdle()
        assertEquals(f.id, db.habit(h.id)!!.folderId)
    }

    /* ---------- 5.1 ---------- */

    /** Schermafbeelding inclusief uitklapmenu's (die staan in een eigen venster). */
    private fun shotAll(name: String) {
        rule.waitForIdle()
        val g = Class.forName("android.view.WindowManagerGlobal"); val inst = g.getMethod("getInstance").invoke(null)
        val views = (g.getDeclaredField("mViews").apply { isAccessible = true }.get(inst) as List<*>).map { it as android.view.View }
        val params = (g.getDeclaredField("mParams").apply { isAccessible = true }.get(inst) as List<*>).map { it as android.view.WindowManager.LayoutParams }
        val base = rule.activity.window.decorView
        val bmp = Bitmap.createBitmap(base.width, base.height, Bitmap.Config.ARGB_8888); val c = android.graphics.Canvas(bmp)
        base.draw(c)
        views.zip(params).filter { (v, _) -> v !== base && v.isAttachedToWindow }.forEach { (v, p) -> c.save(); c.translate(p.x.toFloat(), p.y.toFloat()); v.draw(c); c.restore() }
        File(out, "$name.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }
    /** Tik buiten het menu: een aanraking buiten het menuvenster. */
    private fun tapOutsideMenu() {
        val g = Class.forName("android.view.WindowManagerGlobal"); val inst = g.getMethod("getInstance").invoke(null)
        val views = (g.getDeclaredField("mViews").apply { isAccessible = true }.get(inst) as List<*>).map { it as android.view.View }
        val popup = views.last { it !== rule.activity.window.decorView && it.isAttachedToWindow }
        rule.runOnUiThread {
            val t = android.os.SystemClock.uptimeMillis()
            for (a in listOf(android.view.MotionEvent.ACTION_DOWN, android.view.MotionEvent.ACTION_UP)) {
                val e = android.view.MotionEvent.obtain(t, t, a, popup.width + 50f, popup.height + 50f, 0); popup.dispatchTouchEvent(e); e.recycle()
            }
        }
        rule.waitForIdle()
    }
    private fun px(d: Float) = with(rule.density) { d.dp.toPx() }
    /** Mapknop los op het scherm, [top] dp van boven, met [n] mappen. */
    private fun mapHost(n: Int, top: Int, long: Boolean = false): () -> String? {
        db.userFolders().forEach { db.deleteFolder(it.id) }                                            // alleen de mappen van deze test
        repeat(n) { db.addFolder(if (long && it == 0) "Een hele lange mapnaam die nooit op één regel past zonder af te kappen" else "Map ${it + 1}") }; AppStore.save()
        var chosen: String? = null
        rule.setContent { AppTheme {
            val v = androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf<String?>(null) }
            androidx.compose.foundation.layout.Column(androidx.compose.ui.Modifier.padding(16.dp)) {
                androidx.compose.foundation.layout.Spacer(androidx.compose.ui.Modifier.padding(top = top.dp))
                FolderDropdown(v.value) { v.value = it; chosen = it }
            }
        } }
        MenuDebug.last = null
        return { chosen }
    }
    private fun openMap() { rule.onNode(hasContentDescription("Map: ", substring = true) and hasClickAction()).performClick(); rule.waitForIdle() }
    private fun menu() = rule.onNodeWithTag("mapmenu").fetchSemanticsNode().boundsInRoot

    @Test @Config(qualifiers = "w400dp-h800dp-xhdpi") fun mapmenu_drieMappen_bovenaan_opentOmlaag_ongesorteerdEerst() {
        val chosen = mapHost(3, 40)
        openMap()
        assertFalse("omlaag", MenuDebug.last!!.up)
        rule.onNodeWithText("▴", substring = true).assertExists()                                    // pijltje omhoog zolang het menu open is
        rule.onNodeWithContentDescription("Zoek map").assertDoesNotExist()
        val m = menu(); assertEquals("alleen zo hoog als de rijen", px(38f) * 4 + px(.5f), m.height, 3f)
        assertTrue("niet breder dan 240dp", m.width <= px(240f) + 1f)
        val tops = listOf("Ongesorteerd", "Map 1", "Map 2", "Map 3").map { rule.onNodeWithText(it).fetchSemanticsNode().boundsInRoot.top }
        assertEquals("Ongesorteerd eerst", tops.sorted(), tops)
        rule.onAllNodes(SemanticsMatcher.expectValue(SemanticsProperties.Role, androidx.compose.ui.semantics.Role.RadioButton)).assertCountEquals(0)
        rule.onNode(hasText("Ongesorteerd") and hasClickAction()).assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, "gekozen"))
        shotAll("40-mapmenu-3")
        rule.onNode(hasText("Map 2") and hasClickAction()).performClick(); rule.waitForIdle()
        rule.onNodeWithTag("mapmenu").assertDoesNotExist(); rule.onNodeWithContentDescription("Map: Map 2").assertExists()
        assertEquals(db.folders.first { it.name("nl") == "Map 2" }.id, chosen())
        openMap()
        rule.onNode(hasText("Map 2") and hasClickAction()).assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, "gekozen"))
        rule.onAllNodesWithTag("menu-vinkje", useUnmergedTree = true).assertCountEquals(1)
        tapOutsideMenu()                                                                               // buiten het menu: dicht, niets veranderd
        rule.onNodeWithTag("mapmenu").assertDoesNotExist(); rule.onNodeWithContentDescription("Map: Map 2").assertExists()
    }
    @Test @Config(qualifiers = "w400dp-h800dp-xhdpi") fun mapmenu_tienMappen_geenZoekveld_hoogstensZesEnHalveRij() {
        mapHost(10, 40); openMap()
        rule.onNodeWithContentDescription("Zoek map").assertDoesNotExist()
        assertEquals("6,5 rij", px(247f), menu().height, 3f)
    }
    @Test @Config(qualifiers = "w400dp-h800dp-xhdpi") fun mapmenu_elfMappen_zoekveld_filtert_geenTreffers() {
        mapHost(11, 40); openMap()
        rule.onNodeWithContentDescription("Zoek map").assertExists().assertIsNotFocused()
        assertEquals(px(247f), menu().height, 3f)
        shotAll("41-mapmenu-11")
        rule.onNodeWithContentDescription("Zoek map").performTextInput("ap 1"); rule.waitForIdle()
        rule.onNodeWithText("Map 10").assertExists(); rule.onNodeWithText("Map 11").assertExists(); rule.onNodeWithText("Map 2").assertDoesNotExist()
        rule.onNodeWithText("Ongesorteerd").assertExists()                                            // blijft vast bovenaan
        rule.onNodeWithContentDescription("Zoek map").performTextReplacement("MAP 7"); rule.waitForIdle()
        rule.onNodeWithText("Map 7").assertExists(); rule.onNodeWithText("Map 1").assertDoesNotExist()
        rule.onNodeWithContentDescription("Zoek map").performTextReplacement("xyz"); rule.waitForIdle()
        rule.onNodeWithText("Geen mappen gevonden").assertExists().assertHasNoClickAction()
    }
    @Test @Config(qualifiers = "w400dp-h800dp-xhdpi") fun mapmenu_dertigMappen_scrollt_ongesorteerdBlijftStaan() {
        mapHost(30, 40); openMap()
        assertEquals(px(247f), menu().height, 3f)
        val before = rule.onNodeWithText("Ongesorteerd").fetchSemanticsNode().boundsInRoot.top
        rule.onNodeWithText("Map 30").performScrollTo(); rule.waitForIdle()
        assertEquals("Ongesorteerd vast", before, rule.onNodeWithText("Ongesorteerd").fetchSemanticsNode().boundsInRoot.top, 1f)
        assertTrue("Map 30 in beeld", rule.onNodeWithText("Map 30").fetchSemanticsNode().boundsInRoot.bottom <= menu().bottom + 1f)
        shotAll("42-mapmenu-30-gescrold")
    }
    @Test @Config(qualifiers = "w400dp-h800dp-xhdpi") fun mapmenu_langeNaam_afgekapt_menuNietBreder() {
        mapHost(3, 40, long = true); openMap()
        assertTrue(menu().width <= px(240f) + 1f)
        val row = rule.onNode(hasText("Een hele lange", substring = true) and hasClickAction()).fetchSemanticsNode().boundsInRoot
        assertEquals("één regel", px(38f), row.height, 2f)
        shotAll("43-mapmenu-lange-naam")
    }
    @Test @Config(qualifiers = "w400dp-h800dp-xhdpi") fun mapmenu_onderaan_opentOmhoog() {
        mapHost(10, 700); openMap()
        val fit = MenuDebug.last!!; assertTrue("omhoog", fit.up); assertEquals(247f, fit.height.value, 1f)
        shotAll("44-mapmenu-omhoog")
    }
    @Test @Config(qualifiers = "w400dp-h420dp-xhdpi") fun mapmenu_weinigRuimte_kiestGrootsteKant_verkleind() {
        mapHost(30, 150); openMap()
        val fit = MenuDebug.last!!
        assertTrue("verkleind (${fit.height})", fit.height.value < 247f && fit.height.value >= 114f)
        assertEquals(fit.height.value, menu().height / rule.density.density, 2f)
        shotAll("45-mapmenu-verkleind")
    }
    @Test @Config(qualifiers = "w400dp-h800dp-night-xhdpi") fun mapmenu_donker() {
        db.settings.theme = "dark"; mapHost(4, 40); openMap(); shotAll("46-mapmenu-donker")
    }

    private fun bounds(desc: String) = rule.onNodeWithContentDescription(desc).fetchSemanticsNode().boundsInRoot
    @Test fun habits_kopregel_zoekenSorterenNieuweMap_stipBijAndereSortering() {
        show(); tab("Habits")
        val field = rule.onNode(hasTestTag("habits-zoekveld")).fetchSemanticsNode().boundsInRoot
        val sort = bounds("Sorteren: Nieuwste"); val nieuw = bounds("Nieuwe map")
        assertTrue("volgorde zonder overlap", field.right <= sort.left + .5f && sort.right <= nieuw.left + .5f)
        assertEquals("één rij", sort.center.y, nieuw.center.y, 2f); assertEquals(field.center.y, sort.center.y, 4f)
        assertTrue("aanraakvlakken 38 bij 44 (web K7)", sort.width >= px(38f) - 1 && sort.height >= px(44f) - 1 && nieuw.width >= px(38f) - 1)
        rule.onNodeWithTag("sorteer-stip", useUnmergedTree = true).assertDoesNotExist()
        rule.onNodeWithContentDescription("Filter").assertExists()                                    // filter links blijft: het opent echt een filter
        rule.onNodeWithContentDescription("Sorteren: Nieuwste").performClick(); rule.waitForIdle()
        rule.onNode(hasText("Nieuwste") and hasClickAction()).assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, "gekozen"))
        assertEquals(px(38f), rule.onNode(hasText("Oudste") and hasClickAction()).fetchSemanticsNode().boundsInRoot.height, 2f)
        assertTrue(rule.onNodeWithTag("sorteermenu").fetchSemanticsNode().boundsInRoot.width <= px(200f) + 1f)
        shotAll("47-habits-sorteermenu")
        rule.onNodeWithText("Oudste").performClick(); rule.waitForIdle()
        rule.onNodeWithTag("sorteermenu").assertDoesNotExist()
        rule.onNodeWithContentDescription("Sorteren: Oudste").assertExists()
        rule.onNodeWithTag("sorteer-stip", useUnmergedTree = true).assertExists()
        shot("48-habits-kopregel-stip")
    }
    @Test @Config(qualifiers = "w320dp-h700dp-xhdpi") fun kopregels_smalScherm_geenOverlap() {
        show(); tab("Habits")
        val f = rule.onNode(hasTestTag("habits-zoekveld")).fetchSemanticsNode().boundsInRoot
        assertTrue(f.right <= bounds("Sorteren: Nieuwste").left + .5f); assertTrue(bounds("Nieuwe map").right <= Ui.viewport!!.right + .5f)
        shot("49-habits-kopregel-smal")
        tab("Inspiratie")
        val g = rule.onNode(hasSetTextAction() and hasText("Zoek of voeg personen toe…")).fetchSemanticsNode().boundsInRoot
        val s = bounds("Sorteren: Nieuwste")
        assertTrue(g.right <= s.left + .5f && s.right <= Ui.viewport!!.right + .5f)             // 5.12: geen plusknop meer
        shot("50-personen-kopregel-smal")
    }
    @Test fun personen_kopregel_plusknop_uitlegVijfKeer_eigenTeller() {
        val hint = "Tik op een persoon voor de habits. Veeg op de naam: → naam en rol bewerken, ← verwijderen."
        show(); tab("Habits"); tab("Inspiratie")
        rule.onNodeWithText("Persoon toevoegen").assertDoesNotExist()                                 // geen grote kaart meer
        val field = rule.onNode(hasSetTextAction() and hasText("Zoek of voeg personen toe…")).fetchSemanticsNode().boundsInRoot
        val s = bounds("Sorteren: Nieuwste")
        assertTrue(field.right <= s.left + .5f)                                                         // 5.12: geen plusknop meer (web D4)
        // 5.13 (gelijk aan web, 19 dec): geen vaste uitleg meer onder de kopregel; de eerste keer staat de uitleg over plakken in de zoeklijst
        rule.onNodeWithText(hint).assertDoesNotExist()
        shot("51-personen-kopregel")
        rule.onNode(hasSetTextAction() and hasText("Zoek of voeg personen toe…")).performClick(); rule.waitForIdle()
        rule.onNodeWithTag("zoek-uitleg").assertExists()
        // sorteren: stip bij een andere keuze
        rule.onNodeWithContentDescription("Sorteren: Nieuwste").performClick(); rule.onNodeWithText("Naam (A–Z)").performClick(); rule.waitForIdle()
        rule.onNodeWithTag("sorteer-stip", useUnmergedTree = true).assertExists(); assertEquals("new", db.settings.sort)
        rule.onNodeWithContentDescription("Nieuwe persoon toevoegen").assertDoesNotExist()           // 5.12: toevoegen via het zoekveld
    }
    @Test fun personen_legeLijst_eenRegel_geenKaart() {
        db.persons.toList().forEach { db.deletePerson(it.id) }; AppStore.save()
        show(); tab("Inspiratie")
        rule.onNodeWithText("Nog geen personen. Tik op de plus om er een toe te voegen.").assertExists()
        rule.onNodeWithText("Tik op een persoon", substring = true).assertDoesNotExist()
        rule.onNodeWithText("Persoon toevoegen").assertDoesNotExist()
        shot("52-personen-leeg")
        addPerson("Oma")
        rule.onNodeWithText("Nog geen personen", substring = true).assertDoesNotExist(); rule.onNodeWithText("Oma").assertExists()   // één persoon
    }
    @Test @Config(qualifiers = "w400dp-h2000dp-night-xhdpi") fun kopregels_donker() {
        db.settings.theme = "dark"; db.settings.sort = "az"; AppStore.save()
        show(); tab("Habits"); shot("53-habits-kopregel-donker"); tab("Inspiratie"); shot("54-personen-kopregel-donker")
    }

    /* ---------- 5.2: habits van personen en hun kopie in Habits ---------- */

    private fun libCount(name: String) = db.library().count { it.name("nl").equals(name, true) }
    private fun editVia(text: String, onTab: String) {
        tab(onTab); rule.waitForIdle()
        rule.onAllNodesWithText(text).onFirst().performScrollTo().performTouchInput { swipeRight(startX = centerX, endX = centerX + 500f) }; rule.waitForIdle()
        rule.onNode(editPane).assertExists()
    }
    /** 5.12 (gelijk aan web, D4): een persoon toevoegen gaat via het zoekveld en de stippelrij "Rolmodel toevoegen". */
    private fun addPerson(name: String, role: String? = null) {
        rule.onNode(hasSetTextAction() and hasText("Zoek of voeg personen toe…")).performTextInput(name); rule.waitForIdle()
        rule.onNodeWithTag("rolmodel-toevoegen-rij").performClick(); rule.waitForIdle()
        if (role != null) { val pr = db.persons.first { it.name("nl") == name }; rule.runOnIdle { db.setPersonNameAndRole(pr.id, name, role); Ui.commit(app) }; rule.waitForIdle() }
    }

    /** 5.12: tijdchips in het bewerkvenster. Eerste tik kiest de tijd (dagen per tijd), de tweede opent de klok. */
    private val anyTimeChip = SemanticsMatcher("tijdchip") { it.config.getOrNull(SemanticsProperties.TestTag)?.startsWith("tijdchip-") == true }
    private fun changeTime(t: String) {
        val n = rule.onNodeWithTag("tijdchip-$t").performScrollTo()
        if (n.fetchSemanticsNode().config.getOrNull(SemanticsProperties.ContentDescription)?.firstOrNull()?.contains("wijzigen") != true) { n.performClick(); rule.waitForIdle() }
        rule.onNodeWithTag("tijdchip-$t").performClick(); rule.waitForIdle()
    }
    /** 5.12: een habit in de lijst (niet de treffer in de zoeklijst). */
    private fun card(name: String) = rule.onNode(hasText(name) and hasAnyAncestor(hasTestTag("habitkaart")))

    private fun toggleFirstDayAndSave() { firstDayOff()
        rule.onAllNodesWithText("✓  Opslaan").onLast().performClick(); rule.waitForIdle()
    }
    /** Maandag uit in het bewerkvenster. 5.12: staat het schema uit (niet gepland, geen onthouden dagen), dan eerst Gepland aan (alle dagen). */
    private fun firstDayOff() {
        val day = SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, "aan") and hasClickAction() and !hasTestTag("gepland-schakelaar")
        if (rule.onAllNodes(day).fetchSemanticsNodes().isEmpty()) { rule.onNodeWithTag("gepland-schakelaar").performScrollTo().performClick(); rule.waitForIdle() }
        rule.onAllNodes(day).onFirst().performClick()
    }
    /** 5.5: het bewerkvenster heeft geen zichtbare titel meer; de schermlezer kent het als "Habit bewerken" (paneTitle). */
    private val editPane = SemanticsMatcher.expectValue(androidx.compose.ui.semantics.SemanticsProperties.PaneTitle, "Habit bewerken")
    /** 5.8: opslaan gebeurt op een achtergrondthread; eerst laten afronden, dan de opgeslagen tekst. */
    private fun saved(): String { AppStore.flushForTests(); return app.getSharedPreferences("habit-tracker", 0).getString(AppStore.KEY_V2, null)!! }
    /** 5.8 (Deel A): tekst typen in de zoekbalk van de (enige) open persoon. */
    private fun personType(text: String) {
        rule.onNodeWithTag("persoon-zoekveld").performScrollTo().performClick(); rule.onNodeWithTag("persoon-zoekveld").performTextInput(text)
        rule.mainClock.advanceTimeBy(500); rule.waitForIdle()
    }
    private fun back() {
        // een open menu (eigen venster) sluit met de terugknop van dat venster; anders de terugknop van het scherm
        if (rule.onAllNodesWithTag("filtermenu").fetchSemanticsNodes().isNotEmpty()) rule.runOnIdle { MenuDebug.dismiss?.invoke() }
        else rule.runOnUiThread { rule.activity.onBackPressedDispatcher.onBackPressed() }
        rule.waitForIdle()
    }
    private fun personClear() { rule.onNodeWithTag("persoon-zoekveld").performTextClearance(); rule.waitForIdle() }
    private fun personDone() { rule.onNodeWithTag("persoon-zoekveld").performImeAction(); rule.mainClock.advanceTimeBy(500); rule.waitForIdle() }
    private fun reload() { AppStore.save(); AppStore.resetForTests(app); rule.waitForIdle() }

    @Test fun bug1_nieuwePersoon_nieuweHabit_inHabits_dagenAanpassen_opslaanWerkt() {
        show(); tab("Inspiratie")
        addPerson("Oma")
        personType("Kevers tellen"); personDone(); back()
        rule.onNodeWithContentDescription("Zet Kevers tellen in Habits").performScrollTo().performClick(); rule.waitForIdle()
        rule.onNodeWithContentDescription("Zet Kevers tellen in Habits").assertDoesNotExist()               // nog een keer tikken kan niet
        val oma = db.persons.first { it.name("nl") == "Oma" }; val ph = db.habit(oma.habitIds.single())!!; val kopie = HabitLinks.libraryHabitOf(db, ph.id)!!
        assertNotEquals("eigen id", ph.id, kopie.id); assertEquals(ph.id, kopie.origin)
        // kopie in Habits: dagen aanpassen en opslaan werkt, geen tweede exemplaar
        editVia("Kevers tellen", "Habits"); toggleFirstDayAndSave()
        rule.onNode(editPane).assertDoesNotExist()
        assertFalse(1 in db.habit(kopie.id)!!.days); assertTrue("persoon onveranderd", 1 in db.habit(ph.id)!!.days)
        assertEquals(1, libCount("Kevers tellen")); assertEquals(listOf(ph.id), oma.habitIds)
        // 22 dec (wens van Techpainter): bij de persoon kan bewerken weer; annuleren laat de habit van de persoon zoals hij was
        tab("Inspiratie"); rule.onAllNodesWithText("Kevers tellen", substring = true).onFirst().performScrollTo().performTouchInput { swipeRight(startX = centerX, endX = centerX + 500f) }; rule.waitForIdle()
        rule.onNode(editPane).assertExists(); back(); rule.onNode(editPane).assertDoesNotExist(); assertTrue(1 in db.habit(ph.id)!!.days)
        assertEquals(1, libCount("Kevers tellen")); assertEquals(2, db.habits.count { it.name("nl") == "Kevers tellen" })
        // na opnieuw laden: alles nog hetzelfde, nog steeds gekoppeld
        reload(); assertEquals(1, libCount("Kevers tellen")); assertEquals(ph.id, HabitLinks.libraryHabitOf(db, ph.id)!!.id.let { db.habit(it)!!.origin })
    }

    @Test fun bug1_dubbeleNaamUitEerdereVersie_dagenAanpassen_opslaanWerkt_hernoemenGeeftMeldingInVenster() {
        val a = db.createInInspiration("Lezen in bed", null, ALL_DAYS, null); val b = db.createInInspiration("Lezen in bed", null, ALL_DAYS, null); AppStore.save()
        show(); editVia("Lezen in bed", "Habits"); toggleFirstDayAndSave()
        rule.onNode(editPane).assertDoesNotExist()
        assertEquals("precies één aangepast", 1, listOf(a, b).count { 1 !in db.habit(it.id)!!.days }); assertEquals(2, libCount("Lezen in bed"))
        // een nieuwe naam die al bestaat: de melding staat in het venster zelf
        editVia("Wandelen", "Habits")
        rule.onNode(hasSetTextAction() and hasText("Wandelen")).performTextReplacement("Water drinken")
        rule.onAllNodesWithText("✓  Opslaan").onLast().performClick(); rule.waitForIdle()
        rule.onNode(editPane).assertExists(); rule.onNodeWithText("Er bestaat al een habit met die naam.").assertIsDisplayed()
    }

    @Test fun bug2_bestaandePersoon_nieuweHabit_kopie_bewerken_geenTweedeExemplaar() {
        show(); tab("Inspiratie"); rule.onNodeWithText("Charles Darwin").performClick(); rule.waitForIdle()
        personType("Vlinders tellen"); personDone(); back()
        val darwin = db.persons.first { it.key == "darwin" }; val ph = db.habits.first { it.name("nl") == "Vlinders tellen" }
        val voor = db.habits.filter { it.name("nl") != "Vlinders tellen" }.map { it.id to it.days }
        rule.onNodeWithContentDescription("Zet Vlinders tellen in Habits").performScrollTo().performClick(); rule.waitForIdle()
        assertEquals(1, libCount("Vlinders tellen"))
        repeat(2) { editVia("Vlinders tellen", "Habits"); toggleFirstDayAndSave(); rule.onNode(editPane).assertDoesNotExist() }
        assertEquals(1, libCount("Vlinders tellen"))
        tab("Inspiratie")
        assertEquals(1, libCount("Vlinders tellen")); assertEquals(1, darwin.habitIds.count { db.habit(it)?.name("nl") == "Vlinders tellen" })
        assertTrue(ph.id in darwin.habitIds)
        rule.onNodeWithContentDescription("Vlinders tellen staat in je Habits-bibliotheek").assertExists()
        // de rest is ongewijzigd (eerdere habits en kopieën)
        assertEquals(voor, db.habits.filter { it.name("nl") != "Vlinders tellen" }.map { it.id to it.days })
        reload(); assertEquals(1, db.library().count { it.name("nl") == "Vlinders tellen" })
    }

    @Test fun bug2_opnieuwToevoegenNaVerwijderen_enOngedaanMaken_geenTweedeExemplaar() {
        val oma = db.addPerson("Oma", emptyList()); val p1 = db.addHabitForPerson(oma.id, "Kevers tellen", null)!!; val a = HabitLinks.addToLibrary(db, p1.id)!!
        // habit bij de persoon weg en opnieuw toevoegen (vindt de habit in Habits): de kopie in Habits hoort weer bij de nieuwe habit
        db.deleteHabit(p1.id); val p2 = HabitLinks.addToPerson(db, oma.id, a.id)!!
        assertEquals("5.5: meteen gekoppeld (vinkje)", a.id, HabitLinks.libraryHabitOf(db, p2.id)!!.id); assertEquals(a.id, HabitLinks.addToLibrary(db, p2.id)!!.id); assertEquals(a.id, HabitLinks.libraryHabitOf(db, p2.id)!!.id)
        assertEquals(1, libCount("Kevers tellen"))
        // boekjes −, boekjes + en dan alsnog "Ongedaan maken": geen tweede exemplaar
        val removed = db.deleteHabit(a.id)!!; val b = HabitLinks.addToLibrary(db, p2.id)!!
        assertNotEquals(a.id, b.id); assertFalse(db.canUndoDelete(removed)); assertEquals(1, libCount("Kevers tellen"))
        // gewoon verwijderen en ongedaan maken werkt nog
        val r2 = db.deleteHabit(b.id)!!; assertTrue(db.canUndoDelete(r2)); db.undoDelete(r2); assertEquals(b.id, HabitLinks.libraryHabitOf(db, p2.id)!!.id)
        // ids zijn uniek
        assertEquals(db.habits.size, db.habits.map { it.id }.toSet().size)
    }

    @Test fun bestaandeKopieenBlijvenIntact_naHerladen() {
        val darwin = db.persons.first { it.key == "darwin" }; val blok = db.habits.first { it.key == "p.darwin.1" }
        val k = HabitLinks.addToLibrary(db, blok.id)!!; db.editHabit(k.id, k.name("nl"), listOf("07:00"), setOf(1, 2), null, null); AppStore.save()
        fun json() = Json.writeV2(AppStore.dbRaw).toString().replace(Regex("\"created\":\\d+,"), "")      // aanmaaktijd wordt bij laden uit het id afgeleid
        val voor = json()
        reload()
        // de teller van app-openingen (uitleg in Dag) loopt bij het laden bewust op; verder verandert er niets
        assertEquals("niets veranderd door het laden", voor.replace(Regex("\"introOpens\":\\d+"), ""), json().replace(Regex("\"introOpens\":\\d+"), ""))
        assertEquals(k.id, HabitLinks.libraryHabitOf(AppStore.dbRaw, blok.id)!!.id); assertEquals(listOf("08:00"), AppStore.dbRaw.habit(blok.id)!!.times); assertTrue(blok.id in AppStore.dbRaw.person(darwin.id)!!.habitIds)
    }

    /* ---------- 5.2: handmatig sorteren ---------- */

    /* ---------- 5.2: Maand ---------- */

    @Test fun maand_mapkleur_strookLinks_afgevinkteDagGevuld_nietAfgevinkteDagGeenVulling() {
        val h = db.habits.first { it.customName == "Wandelen" }; val f = db.addFolder("Buiten")!!; db.setFolderColor(f.id, PASTELS.first()); db.setHabitFolder(h.id, f.id)
        db.toggleCheck(h.id, today); AppStore.save()
        show(); tab("Voortgang"); rule.waitForIdle()
        rule.onNode(hasContentDescription("Wandelen:", substring = true) and hasClickAction()).performClick(); rule.mainClock.advanceTimeBy(1000); rule.waitForIdle()   // balk uitklappen
        val want = argb(folderFill(db.habitColor(h))!!)                                                        // de mapkleur zelf, niet aangepast
        val head = rule.onNode(hasContentDescription("Wandelen:", substring = true) and hasClickAction()).fetchSemanticsNode().boundsInRoot
        // 5.12 (gelijk aan web): de hele kopbalk in de (lichte) mapkleur, geen streep meer links
        val c = pixel(head.left + px(40f), head.center.y)
        assertNotEquals("kop niet in de gewone kaartkleur", argb((if (Ui.isDark()) DarkPal else LightPal).surface), c)
        val day = LocalDate.now(Reminders.zone).dayOfMonth
        val b = rule.onNodeWithTag("maand-dag-$day", useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
        assertEquals("afgevinkte dag gevuld in de mapkleur", want, pixel(b.left + px(3f), b.center.y))
        assertTrue(rule.onAllNodesWithText("Buiten", useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty())   // mappil onder de naam
        shot("55-maand-kleurbalk")
    }

    /* ---------- 5.3 ---------- */

    @Test fun bestaandeHabitViaHabitToevoegen_meteenVinkje_geenTweede() {
        val water = db.habits.first { it.customName == "Water drinken" }
        show(); tab("Inspiratie"); rule.onNodeWithText("Charles Darwin").performClick(); rule.waitForIdle()
        personType("Water drinken"); personDone(); back()      // 5.8: exact in de bibliotheek → Klaar voegt toe
        val darwin = db.persons.first { it.key == "darwin" }; val k = db.habit(darwin.habitIds.last())!!
        assertEquals("Water drinken", k.name("nl")); assertNotEquals(water.id, k.id); assertFalse(k.inLibrary)
        // 5.5 (keuze 7): meteen het vinkje, want de habit komt uit Habits (koppeling op id); geen plusje, geen melding
        rule.onNodeWithContentDescription("Water drinken staat in je Habits-bibliotheek").performScrollTo().assertExists()
        rule.onNodeWithContentDescription("Zet Water drinken in Habits").assertDoesNotExist()
        rule.onNodeWithText("stond al in Habits", substring = true).assertDoesNotExist()
        assertEquals(1, libCount("Water drinken")); assertEquals(water.id, HabitLinks.libraryHabitOf(db, k.id)!!.id)
        // bewerken in Habits verandert de habit van de persoon niet (5.12: bij de persoon geen bewerken meer)
        editVia("Water drinken", "Habits"); toggleFirstDayAndSave()
        assertFalse(1 in water.days); assertTrue("persoon onveranderd", 1 in db.habit(k.id)!!.days); assertEquals(1, libCount("Water drinken")); assertEquals(1, darwin.habitIds.count { db.habit(it)?.name("nl") == "Water drinken" })
        assertNull(HabitLinks.addToPerson(db, darwin.id, water.id)); assertFalse(db.linkHabit(darwin.id, water.id))
    }

    private fun drag1(text: String, above: String) {
        val from = rule.onNodeWithText(text).fetchSemanticsNode().boundsInRoot; val to = rule.onNodeWithText(above).fetchSemanticsNode().boundsInRoot
        rule.onNodeWithText(text).performTouchInput {
            down(center); advanceEventTime(1000)
            val dy = to.top - from.top - 20f; for (k in 1..16) { moveBy(androidx.compose.ui.geometry.Offset(0f, dy / 16)); advanceEventTime(30) }
            up()
        }
        rule.waitForIdle()
    }
    private fun pickSort(current: String, choice: String) {
        rule.onNodeWithContentDescription("Sorteren: $current").performClick(); rule.waitForIdle()
        rule.onNode(hasText(choice) and hasClickAction()).performClick(); rule.waitForIdle()
    }
    @Test fun habits_handmatig_volgordeBlijftBewaardBijAndereSortering() {
        show(); tab("Habits")
        fun top(n: String) = rule.onNodeWithText(n).fetchSemanticsNode().boundsInRoot.top
        fun order(l: List<String>) = l.sortedBy { top(it) }
        val names = listOf("Mail opruimen", "Niet vandaag", "Wandelen", "Water drinken")
        pickSort("Nieuwste", "Handmatig")
        val rows = listOf("Naam (A–Z)", "Naam (Z–A)", "Nieuwste", "Oudste", "Handmatig")
        assertEquals("manual", db.settings.sort); rule.onNodeWithTag("sorteer-stip", useUnmergedTree = true).assertExists()
        val start = order(names)
        drag1(start[3], start[2])                                                                     // laatste één plek omhoog
        val manual = order(names); assertEquals(listOf(start[0], start[1], start[3], start[2]), manual)
        // andere sortering en terug: de eigen volgorde komt terug
        pickSort("Handmatig", "Naam (Z–A)"); assertEquals(names.reversed(), order(names))
        pickSort("Naam (Z–A)", "Nieuwste")
        pickSort("Nieuwste", "Handmatig"); assertEquals("hersteld", manual, order(names))
        // ook na opnieuw laden
        AppStore.save(); val saved = db.sortHabits(db.folderHabits(NEW_FOLDER)).map { it.id }
        reload(); assertEquals(saved, AppStore.dbRaw.sortHabits(AppStore.dbRaw.folderHabits(NEW_FOLDER)).map { it.id })
        assertTrue(rows.isNotEmpty())
    }
    @Test fun personen_handmatig_volgordeBlijftBewaardBijAndereSortering() {
        show(); tab("Inspiratie")
        fun top(n: String) = rule.onNodeWithText(n).fetchSemanticsNode().boundsInRoot.top
        pickSort("Nieuwste", "Handmatig")
        assertEquals("manual", db.settings.personSort); assertEquals("new", db.settings.sort)
        val a = db.persons[0].name("nl"); val b = db.persons[1].name("nl")
        assertTrue(top(a) < top(b))
        drag1(b, a); assertTrue("$b boven $a", top(b) < top(a))
        pickSort("Handmatig", "Naam (Z–A)"); pickSort("Naam (Z–A)", "Handmatig")
        assertTrue("hersteld", top(b) < top(a))
        assertEquals("manual", Json.parseImport(Json.exportText(db))!!.settings.personSort)
    }

    /** Pixel in het bovenste menuvenster (popup); [x],[y] in de coördinaten van dat venster. */
    private fun popupPixel(x: Float, y: Float): Int {
        rule.waitForIdle()
        val g = Class.forName("android.view.WindowManagerGlobal"); val inst = g.getMethod("getInstance").invoke(null)
        val views = (g.getDeclaredField("mViews").apply { isAccessible = true }.get(inst) as List<*>).map { it as android.view.View }
        val v = views.last { it !== rule.activity.window.decorView && it.isAttachedToWindow }
        val bmp = Bitmap.createBitmap(v.width, v.height, Bitmap.Config.ARGB_8888); v.draw(android.graphics.Canvas(bmp)); return bmp.getPixel(x.toInt(), y.toInt())
    }
    private fun argb(c: androidx.compose.ui.graphics.Color) = android.graphics.Color.argb((c.alpha * 255).toInt(), (c.red * 255 + .5f).toInt(), (c.green * 255 + .5f).toInt(), (c.blue * 255 + .5f).toInt())

    @Test fun habitInPlanning_dikkereRand() {
        val on = db.habits.first { it.customName == "Wandelen" }; val off = db.habits.first { it.customName == "Water drinken" }
        db.setActive(on.id, true); db.setActive(off.id, false); db.setHabitFolder(off.id, on.folderId); AppStore.save()
        show(); tab("Habits")
        fun edge(h: Habit): Int {
            rule.onNodeWithText(h.name("nl")).performScrollTo()
            val n = rule.onAllNodesWithTag("habitkaart").fetchSemanticsNodes().first { c -> c.boundsInRoot.contains(rule.onNodeWithText(h.name("nl")).fetchSemanticsNode().boundsInRoot.center) }.boundsInRoot
            return pixel(n.left + px(1f), n.center.y)            // 5.12: de rand van de kaart zelf
        }
        val a = edge(on); val b = edge(off)
        assertTrue("5.11: groene rand zolang de habit in de planning staat", android.graphics.Color.green(a) > android.graphics.Color.red(a) + 25)
        assertTrue("5.11: zonder planning geen rand", android.graphics.Color.green(b) < android.graphics.Color.red(b) + 25)
        shot("60-rand-planning")
    }

    @Test fun filter_zelfdeMenu_allesVastBovenaan() {
        show()
        rule.onNodeWithContentDescription("Filter").performClick(); rule.waitForIdle()
        rule.onNodeWithTag("filtermenu").assertExists()
        rule.onNodeWithTag("filter-alles").assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, "gekozen"))
        // 5.13 (gelijk aan web): alleen mappen (geen categorieën, in Dag geen Actief en Gepauzeerd), regels van 44
        rule.onNodeWithText("Werk").assertDoesNotExist(); rule.onNodeWithTag("filter-actief").assertDoesNotExist()
        assertEquals(px(44f), rule.onAllNodesWithTag("filter-map").onFirst().fetchSemanticsNode().boundsInRoot.height, 2f)
        shotAll("57-filtermenu")
        val kind = db.folders.first { it.key == "kind" }
        rule.onAllNodesWithText(kind.name("nl")).onLast().performClick(); rule.waitForIdle()
        assertEquals(listOf(kind.id), Ui.hf.folders); back()
        // alleen de habits uit die map in Dag, met de map als chip onder de voortgangsbalk
        rule.onNodeWithText("Stuur iemand een lief bericht").assertExists(); rule.onNodeWithText("Wandelen").assertDoesNotExist()
        val chip = rule.onNodeWithTag("filter-chip").fetchSemanticsNode().boundsInRoot; val bar = rule.onAllNodesWithContentDescription("Voortgang").onLast().fetchSemanticsNode().boundsInRoot
        assertTrue("chip onder de balk", chip.top >= bar.bottom - 1f)
        shot("57b-dag-mapchip")
    }

    @Test fun maand_ookZonderAfvinking_gegroepeerdOpKleur_uitklappen_zoeken() {
        val names = listOf("Mail opruimen", "Wandelen", "Water drinken", "Stuur iemand een lief bericht")
        val f = db.addFolder("Buiten")!!; db.setFolderColor(f.id, PASTELS.first())
        val hs = names.map { n -> db.habits.first { it.name("nl") == n } }
        db.setHabitFolder(hs[0].id, f.id); db.setHabitFolder(hs[2].id, f.id)                           // Mail en Water: zelfde kleur
        hs.take(3).forEach { db.toggleCheck(it.id, today) }; AppStore.save()                              // "Stuur iemand…" niet afgevinkt
        show(); tab("Voortgang"); rule.waitForIdle()
        // 31 dec (wens van Techpainter): nog nooit afgevinkt staat er pas na "Tonen", ingeklapt
        rule.onNode(hasContentDescription("Stuur iemand een lief bericht:", substring = true) and hasClickAction()).assertDoesNotExist()
        rule.onNodeWithTag("maand-tonen").performScrollTo().performClick(); rule.waitForIdle()
        rule.onNode(hasContentDescription("Stuur iemand een lief bericht:", substring = true) and hasClickAction()).assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, "ingeklapt"))
        fun top(n: String) = rule.onNodeWithText(n).fetchSemanticsNode().boundsInRoot.top
        val order = names.take(3).sortedBy { top(it) }
        assertEquals("zelfde kleur bij elkaar", 1, kotlin.math.abs(order.indexOf("Mail opruimen") - order.indexOf("Water drinken")))
        // standaard ingeklapt; tikken klapt uit
        rule.onNodeWithContentDescription("Kalender Wandelen").assertDoesNotExist()
        rule.onNode(hasContentDescription("Wandelen:", substring = true) and hasClickAction()).assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, "ingeklapt")).performClick()
        rule.mainClock.advanceTimeBy(1000); rule.waitForIdle()
        rule.onNodeWithContentDescription("Kalender Wandelen").assertExists()
        shot("58-maand-uitgeklapt")
        // zoeken: alleen de treffers; 5.6: de gevonden kalenders klappen tijdelijk uit; maand en jaar staan bovenaan
        val field = rule.onNode(hasSetTextAction() and hasText("Zoek habits"))
        field.performClick(); field.performTextInput("wat"); rule.mainClock.advanceTimeBy(1000); rule.waitForIdle()
        rule.onNodeWithText("Water drinken").assertExists(); rule.onNodeWithContentDescription("Kalender Water drinken").assertExists()
        rule.onNodeWithText("Mail opruimen").assertDoesNotExist(); rule.onNodeWithContentDescription("Kalender Wandelen").assertDoesNotExist()
        val vp = Ui.viewport!!
        val title = rule.onNodeWithContentDescription("Vorige maand").fetchSemanticsNode().boundsInRoot
        assertTrue("maand en jaar in beeld (${title.top} vs ${vp.top})", title.top >= vp.top - 1f && title.bottom <= vp.bottom)
        val f2 = rule.onNode(hasSetTextAction()).fetchSemanticsNode().boundsInRoot
        // 30 dec: de tabbalk staat vast; maandnaam en zoekveld komen er net onder
        assertTrue("zoekveld omhoog, net onder de maandnaam (${f2.top - title.top})", f2.top - title.top < px(80f) && title.top >= (searchRowTarget(rule.density.density) ?: vp.top) - px(12f))
        shot("59-maand-zoeken")
        rule.onNode(hasSetTextAction()).performTextReplacement("xyz"); rule.waitForIdle()
        rule.onNodeWithText("Geen habit gevonden voor \"xyz\".").assertExists()
    }

    /* ---------- 5.4: acceptatiescenario's A–H uit de briefing van Techpainter ---------- */

    @Test fun a_herstelStandaardinhoud_bekendeTerug_eigenInhoudEnVoortgangBlijven() {
        val darwin = db.persons.first { it.key == "darwin" }; val kant = db.persons.first { it.key == "kant" }
        val blok = db.habits.first { it.key == "p.darwin.1" }
        db.editHabit(blok.id, "Mijn blokken", listOf("10:00"), setOf(1), null, "eigen doel"); db.setHabitIcon(blok.id, null)
        val loop = db.habits.first { it.key == "p.darwin.2" }; db.deleteHabit(loop.id)
        darwin.customName = "Charlie"
        db.deletePerson(kant.id)
        val oma = db.addPerson("Oma", emptyList()); val omaH = db.addHabitForPerson(oma.id, "Breien", null)!!
        val eigenBijDarwin = db.addHabitForPerson(darwin.id, "Kevers tellen", null)!!
        val wandelen = db.habits.first { it.customName == "Wandelen" }; db.toggleCheck(wandelen.id, today)
        val kopie = HabitLinks.addToLibrary(db, blok.id)!!                                                     // kopie in Habits met de eigen gegevens
        db.settings.dayView = "large"; db.settings.dayFont = "standard"; db.settings.theme = "dark"
        val f = db.addFolder("Buiten")!!; val aantalHabits = db.library().size
        AppStore.save(); AppStore.resetForTests(app)
        // verwijderde bekende persoon blijft weg na herladen (pas terug na Herstel)
        assertNull(db.persons.firstOrNull { it.key == "kant" }); assertTrue("kant" in db.settings.removedPeople)
        show(); tab("Instellingen")
        rule.onNodeWithText("Herstel standaardinhoud").performScrollTo().performClick(); rule.waitForIdle()
        rule.onNodeWithText("Standaardinhoud herstellen?").assertExists(); shot("60-herstel-bevestigen")
        rule.onNodeWithText("Annuleer").performClick(); rule.waitForIdle()
        assertNull("Annuleren doet niets", db.persons.firstOrNull { it.key == "kant" })
        rule.onNodeWithText("Herstel standaardinhoud").performScrollTo().performClick(); rule.waitForIdle()
        rule.onNodeWithTag("herstel-ja").performClick(); rule.waitForIdle()
        rule.onNodeWithText("Standaardinhoud hersteld", substring = true).assertExists()
        fun check() {
            val d = db.persons.first { it.key == "darwin" }; val k = db.persons.firstOrNull { it.key == "kant" }
            assertNotNull("Kant terug", k); assertEquals("Charles Darwin", d.name("nl"))
            assertEquals(STD_PERSON_BY_KEY["kant"]!!.habitKeys, k!!.habitIds.mapNotNull { db.habit(it)?.key })
            val b = db.habit(d.habitIds.first { db.habit(it)?.key == "p.darwin.1" })!!
            assertEquals("Werk in ongestoorde blokken met volledige aandacht", b.name("nl")); assertEquals(STD_HABIT_BY_KEY["p.darwin.1"]!!.emoji, b.icon); assertEquals(listOf("08:00"), b.times)
            assertTrue("verwijderde standaardhabit terug", d.habitIds.any { db.habit(it)?.key == "p.darwin.2" })
            assertFalse("5.13 (gelijk aan web): eigen habit bij een bekend persoon gaat weg", eigenBijDarwin.id in d.habitIds); assertNull(db.habit(eigenBijDarwin.id))
            assertNotNull(db.persons.firstOrNull { it.id == oma.id }); assertNotNull(db.habit(omaH.id))
            assertTrue("voortgang blijft", db.isChecked(wandelen.id, today))
            assertEquals("kopie in Habits blijft zoals hij was", "Mijn blokken", db.habit(kopie.id)!!.name("nl")); assertEquals(listOf("10:00"), db.habit(kopie.id)!!.times)
            assertEquals(aantalHabits, db.library().size); assertNotNull(db.userFolders().firstOrNull { it.id == f.id })
            assertEquals("large", db.settings.dayView); assertEquals("standard", db.settings.dayFont); assertEquals("dark", db.settings.theme)
            assertTrue(db.settings.removedPeople.isEmpty())
            assertEquals("ids uniek", db.habits.size, db.habits.map { it.id }.toSet().size)
        }
        check(); reload(); check()
        // nogmaals herstellen maakt niets dubbel
        val n = db.habits.size; db.restoreDefaults(); assertEquals(n, db.habits.size); assertEquals(STD_PEOPLE.size, db.persons.count { it.key != null })
    }

    @Test fun b_iconen_standaardAanwezigEnGevarieerd_wijzigen_geenIcoon_herstel() {
        val std = db.habits.filter { it.key?.startsWith("p.") == true && !it.inLibrary }
        assertTrue(std.size > 10); assertTrue("elke standaardhabit van een persoon heeft een icoon", std.all { !it.icon.isNullOrBlank() })
        assertTrue("gevarieerd", std.mapNotNull { it.icon }.toSet().size >= std.size / 3)
        val water = db.habits.first { it.customName == "Water drinken" }
        show()
        rule.onAllNodesWithTag("dag-icoon").fetchSemanticsNodes().let { assertTrue(it.isNotEmpty()) }        // "Stuur iemand een lief bericht" heeft een standaardicoon
        // icoon kiezen links van de naam in Habit bewerken
        editVia("Water drinken", "Habits")
        val naam = rule.onNode(hasSetTextAction() and hasText("Water drinken")).fetchSemanticsNode().boundsInRoot
        val knop = rule.onNodeWithContentDescription("Icoon kiezen").fetchSemanticsNode().boundsInRoot
        assertTrue("icoonkiezer links van de naam", knop.right <= naam.left + 1f && knop.center.y in naam.top..naam.bottom)
        shot("61-icoonkiezer-naam")
        rule.onNodeWithContentDescription("Icoon kiezen").performClick(); rule.waitForIdle()
        rule.onNodeWithText("Kies een icoon").assertExists()
        rule.onNodeWithText("Geen icoon").assertDoesNotExist()                                       // nog geen icoon: niets om weg te halen
        rule.onNodeWithContentDescription("Sluiten").performClick(); rule.waitForIdle()
        // de emoji-kiezer is een Android-weergave die de testomgeving niet kan aantikken: de keuze zelf gaat via het model, net als in de kiezer
        rule.onAllNodesWithText("✓  Opslaan").onLast().performClick(); rule.waitForIdle(); assertNull(db.habit(water.id)!!.icon)
        db.setHabitIcon(water.id, "💧"); rule.runOnUiThread { Ui.commit(app) }; rule.waitForIdle()
        tab("Dag"); rule.waitForIdle()
        assertEquals(2, rule.onAllNodesWithTag("dag-icoon").fetchSemanticsNodes().size); shot("61b-dag-icoon-water")
        // weghalen: "Geen icoon"
        editVia("Water drinken", "Habits")
        rule.onNodeWithContentDescription("Icoon: 💧").performClick(); rule.waitForIdle()
        rule.onNodeWithText("Geen icoon").performClick(); rule.waitForIdle()
        rule.onAllNodesWithText("✓  Opslaan").onLast().performClick(); rule.waitForIdle()
        assertNull(db.habit(water.id)!!.icon)
        tab("Dag"); assertEquals(1, rule.onAllNodesWithTag("dag-icoon").fetchSemanticsNodes().size)
        reload(); assertNull(db.habit(water.id)!!.icon)
        // herstel zet de iconen van de standaardhabits terug
        val blok = db.habits.first { it.key == "p.darwin.1" }; db.setHabitIcon(blok.id, null); db.restoreDefaults()
        assertEquals("⏱️", db.habits.first { it.key == "p.darwin.1" }.icon); assertNull("eigen habit blijft zonder icoon", db.habit(water.id)!!.icon)
    }

    @Test fun b_dag_icoonLinksVanNaam_geenRuimteZonderIcoon() {
        val lief = db.habits.first { it.key == "s11" }; assertNotNull(lief.icon)
        show()
        val icon = rule.onNodeWithTag("dag-icoon").fetchSemanticsNode().boundsInRoot             // alleen "Stuur iemand…" heeft een icoon
        val naam = rule.onNodeWithText("Stuur iemand een lief bericht").fetchSemanticsNode().boundsInRoot
        assertTrue("icoon links van de naam", icon.right <= naam.left + 1f && naam.left - icon.right < px(12f))
        assertTrue("5.5: verticaal gecentreerd met de naam ($icon / $naam)", kotlin.math.abs(icon.center.y - naam.center.y) < px(2f) && icon.height <= naam.height + 1f)
        // 5.6.2: in een groep zonder enig icoon (Gepland) begint de naam op de plek van het icoon (geen lege ruimte);
        // in de groep met een icoon (Ongepland) begint "Water drinken" (zonder icoon) op dezelfde x als de naam met icoon (zie p562_icoonvak…)
        val mail = rule.onNodeWithText("Mail opruimen").fetchSemanticsNode().boundsInRoot
        assertTrue("geen gereserveerde ruimte (${mail.left} vs ${icon.left})", kotlin.math.abs(mail.left - icon.left) < px(2f))
        shot("62-dag-iconen")
    }

    @Test fun c_boekjes_bestaandeHabit_plusWordtVinkje_bibliotheekOngewijzigd_verwijderenGeeftPlusTerug() {
        val water = db.habits.first { it.customName == "Water drinken" }; db.setHabitIcon(water.id, "💧"); val darwin = db.persons.first { it.key == "darwin" }
        val k = HabitLinks.addToPerson(db, darwin.id, water.id)!!
        assertEquals("5.5: koppeling op id, meteen het vinkje", water.id, k.libraryHabitId); assertEquals(water.id, HabitLinks.libraryHabitOf(db, k.id)!!.id)
        // andere dagen en tijden bij de persoon (de bekende bug uit 5.4): het vinkje blijft
        db.editHabit(k.id, "Water drinken", listOf("07:00"), setOf(1, 2), null, "Bij de persoon"); AppStore.save()
        val voor = water.days to water.times
        show(); tab("Inspiratie"); rule.onNodeWithText("Charles Darwin").performClick(); rule.waitForIdle()
        rule.onNodeWithContentDescription("Zet Water drinken in Habits").assertDoesNotExist()
        rule.onNodeWithText("stond al", substring = true).assertDoesNotExist()                     // geen foutmelding
        val vink = rule.onNodeWithContentDescription("Water drinken staat in je Habits-bibliotheek")
        vink.assertExists().assert(SemanticsMatcher.keyNotDefined(androidx.compose.ui.semantics.SemanticsActions.OnClick))        // vinkje: niet klikbaar
        vink.performScrollTo(); rule.waitForIdle()
        val vinkPos = rule.onNodeWithTag("boek-vinkje", useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
        shot("63-boekje-vinkje")
        assertEquals(1, libCount("Water drinken")); assertEquals(voor, water.days to water.times); assertEquals("💧", water.icon)
        assertEquals(water.id, HabitLinks.libraryHabitOf(db, k.id)!!.id)
        // habit in Habits bewerken: vinkje blijft
        db.editHabit(water.id, "Water drinken (2 l)", listOf("09:00"), ALL_DAYS, null, null); rule.waitForIdle()
        tab("Habits"); tab("Inspiratie"); rule.waitForIdle()
        rule.onNodeWithContentDescription("Water drinken staat in je Habits-bibliotheek").performScrollTo().assertExists()
        // verwijderen in Habits: plus terug; opnieuw toevoegen = nieuwe habit met de gegevens van de persoon
        db.deleteHabit(water.id); tab("Habits"); tab("Inspiratie"); rule.waitForIdle()
        val plus = rule.onNodeWithContentDescription("Zet Water drinken in Habits").performScrollTo()
        val plusPos = plus.fetchSemanticsNode().boundsInRoot
        assertTrue("plus en vinkje op dezelfde plek ($plusPos / $vinkPos)", kotlin.math.abs(vinkPos.center.x - plusPos.center.x) < px(3f) && kotlin.math.abs(vinkPos.center.y - plusPos.center.y) < px(3f))
        plus.performClick(); rule.waitForIdle()
        rule.onNodeWithText("Habit toegevoegd aan je Habits-bibliotheek.").assertExists()
        val nieuw = HabitLinks.libraryHabitOf(db, k.id)!!
        assertNotEquals(water.id, nieuw.id); assertEquals(listOf("07:00"), nieuw.times); assertEquals(setOf(1, 2), nieuw.days); assertEquals("Bij de persoon", nieuw.goal)
        assertEquals(k.id, nieuw.origin); assertEquals(1, libCount("Water drinken"))
        // daarna zelfstandig: wijzigen bij de persoon raakt Habits niet
        db.editHabit(k.id, "Water drinken", listOf("06:00"), setOf(3), null, null); assertEquals(listOf("07:00"), db.habit(nieuw.id)!!.times)
        reload(); assertEquals(nieuw.id, HabitLinks.libraryHabitOf(db, k.id)!!.id)
    }

    @Test fun c_tweeVerschillendeHabitsMetDezelfdeNaam_koppelingOpIdNietOpNaam() {
        val darwin = db.persons.first { it.key == "darwin" }; val kant = db.persons.first { it.key == "kant" }
        val a = db.createHabit("Lezen", "07:00", ALL_DAYS, null); val b = db.createHabit("Lezen", "21:00", setOf(6, 7), null)
        val pa = HabitLinks.addToPerson(db, darwin.id, a.id)!!; val pb = HabitLinks.addToPerson(db, kant.id, b.id)!!
        assertEquals(a.id, HabitLinks.addToLibrary(db, pa.id)!!.id); assertEquals(b.id, HabitLinks.addToLibrary(db, pb.id)!!.id)
        assertEquals(a.id, HabitLinks.libraryHabitOf(db, pa.id)!!.id); assertEquals(b.id, HabitLinks.libraryHabitOf(db, pb.id)!!.id)
        assertEquals(listOf("07:00"), a.times); assertEquals(listOf("21:00"), b.times)                // niets overschreven
        // een eigen nieuwe habit met dezelfde naam bij een persoon wordt een nieuwe habit, niet gekoppeld op naam
        val oma = db.addPerson("Oma", emptyList()); val pc = db.addHabitForPerson(oma.id, "Lezen", null)!!
        val c = HabitLinks.addToLibrary(db, pc.id)!!; assertNotEquals(a.id, c.id); assertNotEquals(b.id, c.id)
        assertEquals(3, libCount("Lezen"))
        // nogmaals tikken maakt niets bij
        assertEquals(c.id, HabitLinks.addToLibrary(db, pc.id)!!.id); assertEquals(3, libCount("Lezen"))
        reload()
        assertEquals(a.id, HabitLinks.libraryHabitOf(db, pa.id)!!.id); assertEquals(b.id, HabitLinks.libraryHabitOf(db, pb.id)!!.id); assertEquals(c.id, HabitLinks.libraryHabitOf(db, pc.id)!!.id)
    }

    private fun sizes(view: String, font: String): Triple<Float, Float, Float> {
        db.settings.dayView = view; db.settings.dayFont = font; rule.runOnUiThread { Ui.commit(app) }; rule.waitForIdle()
        val i = rule.onNodeWithTag("dag-icoon", useUnmergedTree = true).onChildren().onFirst().fetchSemanticsNode().boundsInRoot     // het icoon zelf
        val row = rule.onNode(hasContentDescription("Water drinken") and hasClickAction()).fetchSemanticsNode().boundsInRoot
        val task = rule.onNodeWithText("Water drinken").fetchSemanticsNode().boundsInRoot
        return Triple(i.height, row.height, task.height)
    }
    /** 5.5: Weergave dagplanning (Compact/Groot) × lettertype (Handgeschreven/Standaard): vier combinaties, alleen Dag verandert. */
    @Test fun d_weergaveEnLettertype_vierCombinaties_proportioneel_alleenDag() {
        show()
        rule.onNodeWithTag("dag-icoon").assertExists()
        assertEquals("nieuwe installatie: Compact", "compact", db.settings.dayView); assertEquals("30 dec (Techpainter): nieuwe installatie: handschrift", "hand", db.settings.dayFont)
        val gh = sizes("large", "hand"); shot("64a-dag-groot-handgeschreven")
        val gs = sizes("large", "standard"); shot("64b-dag-groot-standaard")
        val ch = sizes("compact", "hand"); shot("64c-dag-compact-handgeschreven")
        val cs = sizes("compact", "standard"); shot("64d-dag-compact-standaard")
        println("SIZES gh=$gh gs=$gs ch=$ch cs=$cs")
        assertTrue("Compact: kleiner icoon en lagere regel ($gh / $ch)", ch.first < gh.first && ch.second < gh.second && cs.second < gs.second)
        assertTrue("Groot blijft bescheiden: icoon niet groter dan de tekstregel", gh.first <= gh.third * 1.05f)
        assertTrue("icoon en vinkrondje passen in het blokje", ch.first <= ch.second && gh.first <= gh.second)
        // naam en vinkrondje verticaal gecentreerd ten opzichte van elkaar
        val naam = rule.onNodeWithText("Water drinken").fetchSemanticsNode().boundsInRoot
        val vink = rule.onNode(hasContentDescription("Water drinken") and hasClickAction()).fetchSemanticsNode().boundsInRoot
        assertEquals("naam en vinkje op één lijn", (naam.top + naam.bottom) / 2, (vink.top + vink.bottom) / 2, 3f)
        // andere tabbladen veranderen niet
        db.settings.dayView = "large"; db.settings.dayFont = "hand"; rule.runOnUiThread { Ui.commit(app) }; rule.waitForIdle()
        tab("Habits"); val h1 = rule.onAllNodesWithText("Water drinken").onFirst().fetchSemanticsNode().boundsInRoot.height
        db.settings.dayView = "compact"; db.settings.dayFont = "standard"; rule.runOnUiThread { Ui.commit(app) }; rule.waitForIdle()
        val h2 = rule.onAllNodesWithText("Water drinken").onFirst().fetchSemanticsNode().boundsInRoot.height
        assertEquals("Habits ongewijzigd", h1, h2, 0.5f)
        // keuzes in Instellingen, onder Licht/Donker/Auto; de oude losse groottes zijn weg
        tab("Instellingen")
        val thema = rule.onNode(hasText("Auto") and hasAnyAncestor(hasTestTag("weergave"))).fetchSemanticsNode().boundsInRoot
        val wg = rule.onNodeWithTag("dagweergave").fetchSemanticsNode().boundsInRoot; val lt = rule.onNodeWithTag("lettertype").fetchSemanticsNode().boundsInRoot
        assertTrue(thema.bottom <= wg.top && wg.bottom <= lt.top)
        rule.onNodeWithText("Icoongrootte").assertDoesNotExist(); rule.onNodeWithText("Tekstgrootte dagplanning").assertDoesNotExist()
        rule.onNodeWithText("Dagplanning").assertExists(); rule.onNodeWithText("Lettertype Dagoverzicht").assertExists()
        rule.onNodeWithTag("lettertype-voorbeeld").assertExists()          // 5.9: één voorbeeld onder de keuzes
        rule.onNode(hasText("Groot") and hasAnyAncestor(hasTestTag("dagweergave"))).performClick(); rule.waitForIdle()
        rule.onNodeWithTag("lettertype-hand").performClick(); rule.waitForIdle()
        assertEquals("large", db.settings.dayView); assertEquals("hand", db.settings.dayFont)
        rule.onNodeWithTag("lettertype").performScrollTo(); shot("65-instellingen-weergave-lettertype")
        reload(); assertEquals("large", db.settings.dayView); assertEquals("hand", db.settings.dayFont)
    }

    @Test fun de56_lettertypeKnoppenGelijk_geenBoekstijl_takenZoalsHabits_plusjeOokIngeklapt() {
        show()
        // E1/E2: taaktekst = habittekst, in beide richtingen meteen mee
        rule.runOnIdle { db.addTask("Brood halen", today); Ui.commit(app) }; rule.waitForIdle()
        fun h(n: String): Float { val l = mutableListOf<androidx.compose.ui.text.TextLayoutResult>()
            rule.onNodeWithText(n).fetchSemanticsNode().config[androidx.compose.ui.semantics.SemanticsActions.GetTextLayoutResult].action!!.invoke(l); return l.first().layoutInput.style.fontSize.value }
        for (v in listOf("large", "compact", "large")) {
            rule.runOnIdle { db.settings.dayView = v; Ui.commit(app) }; rule.waitForIdle()
            // 22 dec (gelijk aan web): in Compact zijn to-do's iets kleiner dan habits (16 en 18), in Groot even groot
            val dt = DayTokens.of(v); assertEquals("taak ($v)", h("Water drinken") * dt.taskSp / dt.nameSp, h("Brood halen"), 0.01f)
        }
        // E3: plusje zonder cirkel; ook zichtbaar als Taken is ingeklapt; tikken klapt open met een nieuwe taak
        rule.onNode(hasContentDescription("To-do's", substring = true) and hasClickAction() and hasStateDescription("uitgeklapt")).performClick(); rule.waitForIdle()
        assertFalse(db.settings.tasksOpen); rule.onNodeWithText("Brood halen").assertDoesNotExist()
        rule.onNodeWithContentDescription("To-do toevoegen").assertExists().performClick(); rule.waitForIdle()
        assertTrue(db.settings.tasksOpen); rule.onNode(hasSetTextAction() and hasText("Nieuwe to-do", substring = true)).assertExists()
        // D3: twee even grote knoppen, zonder "Boekstijl"
        tab("Instellingen"); rule.onNodeWithTag("lettertype").performScrollTo()
        val a = rule.onNodeWithTag("lettertype-hand").fetchSemanticsNode().boundsInRoot; val b = rule.onNodeWithTag("lettertype-standard").fetchSemanticsNode().boundsInRoot
        assertEquals(a.width, b.width, 1f); assertEquals(a.height, b.height, 1f)
        rule.onNodeWithText("Standaard").assertExists(); rule.onAllNodesWithText("Boekstijl", substring = true).assertCountEquals(0)
        val oldFont = Regex("\\b(noto|boekstijl|serif)\\b", RegexOption.IGNORE_CASE)      // als los woord: het Spaanse "anoto" telt niet
        for (l in I18n.LANGS.keys) assertFalse(l, I18n.table(l).values.any { oldFont.containsMatchIn(it) })
        rule.onNodeWithTag("lettertype-standard").performClick(); rule.waitForIdle(); assertEquals("standard", db.settings.dayFont)
        shot("d56-lettertype")
    }
    @Test fun d56_oudeBoekstijlKeuze_wordtStandaard() {
        db.settings.dayFont = "standard"; AppStore.save()
        val o = Json.writeV2(db); o.getJSONObject("settings").put("dayFont", "serif")                // zoals 5.5 het bewaarde
        assertEquals("standard", Json.readV2(o)!!.settings.dayFont)
        assertEquals("standard", DayFonts.migrate("iets")); assertEquals("standard", DayFonts.migrate("serif")); assertEquals("hand", DayFonts.migrate("hand"))
    }

    @Test fun e_inspiratie_zoeken_persoonOpenen_toevoegen_geenSprong_zoektermBlijft() {
        show(); tab("Inspiratie")
        val veld = rule.onNode(hasSetTextAction() and hasText("Zoek", substring = true))
        veld.performClick(); veld.performTextInput("darwin"); rule.mainClock.advanceTimeBy(500); rule.waitForIdle()
        // 5.7: bij zoeken staan gevonden personen meteen open (tikken klapt dicht)
        val knop = rule.onNodeWithContentDescription("Zet Speel 's avonds een spelletje met iemand in Habits").performScrollTo()
        val voor = knop.fetchSemanticsNode().boundsInRoot.top
        knop.performClick(); rule.mainClock.advanceTimeBy(1000); rule.waitForIdle()
        val na = rule.onNodeWithContentDescription("Speel 's avonds een spelletje met iemand staat in je Habits-bibliotheek").fetchSemanticsNode().boundsInRoot.top
        assertEquals("geen sprong", voor, na, px(1f))
        rule.onNode(hasSetTextAction() and hasText("darwin")).assertExists()                       // zoekterm blijft
        shot("66-inspiratie-zoeken-toevoegen")
    }

    /** 5.7: een tijd die er al staat wordt niet dubbel toegevoegd; dan staat er een melding in het formulier zelf. */
    @Test fun p57_dubbeleTijd_meldingInFormulier() {
        show(); editVia("Water drinken", "Habits")
        fun kies(h: Int) {
            rule.onNodeWithContentDescription("Tijd toevoegen").performScrollTo().performClick(); rule.waitForIdle()
            val d = org.robolectric.shadows.ShadowDialog.getLatestDialog() as android.app.TimePickerDialog
            d.updateTime(h, 0); d.getButton(android.content.DialogInterface.BUTTON_POSITIVE).performClick(); rule.waitForIdle()
        }
        kies(7); rule.mainClock.autoAdvance = false; kies(7); rule.mainClock.advanceTimeBy(100)
        rule.onAllNodesWithContentDescription("Tijdstip 07:00 wijzigen").assertCountEquals(1)
        rule.onNodeWithTag("tijd-melding", useUnmergedTree = true).assertTextEquals("07:00 staat er al.")
        rule.mainClock.advanceTimeBy(3500); rule.onNodeWithTag("tijd-melding", useUnmergedTree = true).assertDoesNotExist(); rule.mainClock.autoAdvance = true
    }

    @Test fun f_onbeperktAantalTijden_achtOpslaan_bewerken_weghalen_keuzesZichtbaar() {
        val water = db.habits.first { it.customName == "Water drinken" }
        val acht = (7..14).map { "%02d:00".format(it) }
        show(); editVia("Water drinken", "Habits")
        // tijden toevoegen via de klok
        repeat(8) { i ->
            rule.onNodeWithContentDescription("Tijd toevoegen").performScrollTo().performClick(); rule.waitForIdle()
            val d = org.robolectric.shadows.ShadowDialog.getLatestDialog() as android.app.TimePickerDialog
            d.updateTime(7 + i, 0); d.getButton(android.content.DialogInterface.BUTTON_POSITIVE).performClick(); rule.waitForIdle()
        }
        acht.forEach { rule.onNodeWithTag("tijdchip-$it").assertExists() }
        rule.onNodeWithContentDescription("Tijd toevoegen").assertExists()                           // nog steeds meer mogelijk
        rule.onNodeWithText("Zonder tijdstip", substring = true).assertDoesNotExist()
        rule.onAllNodesWithText("✓  Opslaan").onLast().assertIsDisplayed()
        rule.onNode(hasContentDescription("Map: ", substring = true) and hasClickAction()).assertIsDisplayed()
        shot("67-acht-tijden")
        rule.onAllNodesWithText("✓  Opslaan").onLast().performClick(); rule.waitForIdle()
        assertEquals(acht, db.habit(water.id)!!.times)
        reload(); assertEquals(acht, db.habit(water.id)!!.times)
        // bewerken en weghalen
        show2Edit()
        rule.onNodeWithContentDescription("Tijdstip 10:00 weghalen").performScrollTo().performClick(); rule.waitForIdle()
        changeTime("14:00")
        (org.robolectric.shadows.ShadowDialog.getLatestDialog() as android.app.TimePickerDialog).apply { updateTime(22, 30); getButton(android.content.DialogInterface.BUTTON_POSITIVE).performClick() }
        rule.waitForIdle(); rule.onAllNodesWithText("✓  Opslaan").onLast().performClick(); rule.waitForIdle()
        assertEquals(listOf("07:00", "08:00", "09:00", "11:00", "12:00", "13:00", "22:30"), db.habit(water.id)!!.times)
        // in Dag een regel per tijdstip
        tab("Dag"); assertEquals(7, rule.onAllNodes(hasContentDescription("Water drinken") and hasClickAction()).fetchSemanticsNodes().size)
    }
    private fun show2Edit() { tab("Habits"); editVia("Water drinken", "Habits") }

    @Test fun a56_twintigPlusTijden_voorstelOvernemen_scrollen_bewerkenOpElkePlek() {
        val water = db.habits.first { it.customName == "Water drinken" }
        db.editHabit(water.id, "Water drinken", listOf("15:00"), water.days, water.categoryId, water.goal); AppStore.save()
        show(); editVia("Water drinken", "Habits")
        // steeds het voorstel van de klok overnemen (vroeger: na 23:59 kwam er niets meer bij)
        repeat(21) {
            rule.onNodeWithContentDescription("Tijd toevoegen").performScrollTo().performClick(); rule.waitForIdle()
            (org.robolectric.shadows.ShadowDialog.getLatestDialog() as android.app.TimePickerDialog).getButton(android.content.DialogInterface.BUTTON_POSITIVE).performClick(); rule.waitForIdle()
        }
        val alle = rule.onAllNodes(anyTimeChip).fetchSemanticsNodes()
        assertEquals("22 tijden", 22, alle.size)
        rule.onNodeWithTag("tijdchip-23:00").performScrollTo().assertIsDisplayed()    // onderaan de lijst
        changeTime("00:00")
        (org.robolectric.shadows.ShadowDialog.getLatestDialog() as android.app.TimePickerDialog).apply { updateTime(6, 45); getButton(android.content.DialogInterface.BUTTON_POSITIVE).performClick() }
        rule.waitForIdle()
        rule.onNodeWithContentDescription("Tijdstip 23:00 weghalen").performScrollTo().performClick(); rule.waitForIdle()
        rule.onNodeWithContentDescription("Tijdstip 12:00 weghalen").performScrollTo().performClick(); rule.waitForIdle()
        shot("a56-tijden")
        rule.onAllNodesWithText("✓  Opslaan").onLast().performScrollTo().performClick(); rule.waitForIdle()
        val t = db.habit(water.id)!!.times
        assertEquals(20, t.size); assertTrue("06:45" in t); assertFalse("00:00" in t); assertFalse("23:00" in t); assertFalse("12:00" in t)
        reload(); assertEquals(t, db.habit(water.id)!!.times)
    }

    @Test fun g_vandaag_ringInTekstkleur_enMetVinkjeGevuldInMapkleur() {
        val water = db.habits.first { it.customName == "Water drinken" }; val wandelen = db.habits.first { it.customName == "Wandelen" }
        val gisteren = LocalDate.parse(today).minusDays(1).toString()
        db.toggleCheck(water.id, gisteren); db.toggleCheck(wandelen.id, today); AppStore.save()
        show(); tab("Voortgang"); rule.waitForIdle()
        rule.onNode(hasContentDescription("Water drinken:", substring = true) and hasClickAction()).performClick(); rule.mainClock.advanceTimeBy(1000); rule.waitForIdle()
        // 5.10: vandaag zonder vinkje is een gewone cel met een ring; het label noemt datum, stand en "vandaag"
        rule.onNodeWithTag("maand-vandaag", useUnmergedTree = true).assert(hasContentDescription("niet afgevinkt, vandaag", substring = true) or hasContentDescription("vandaag", substring = true))
        // Wandelen is vandaag afgevinkt: die cel is gevuld en heet "afgevinkt"
        rule.onNode(hasContentDescription("Wandelen:", substring = true) and hasClickAction()).performClick(); rule.mainClock.advanceTimeBy(1000); rule.waitForIdle()
        assertEquals(1, rule.onAllNodesWithTag("maand-vandaag", useUnmergedTree = true).fetchSemanticsNodes().size)
        shot("68-maand-vandaag")
    }

    @Test fun h_maand_filterInZoekveld_sorteren_geenKlikanimatieKalender() {
        val names = listOf("Mail opruimen", "Wandelen", "Water drinken")
        names.forEach { n -> db.toggleCheck(db.habits.first { it.customName == n }.id, today) }; AppStore.save()
        show(); tab("Voortgang"); rule.waitForIdle()
        val veld = rule.onNode(hasSetTextAction() and hasText("Zoek habits")).fetchSemanticsNode().boundsInRoot
        val filter = rule.onNodeWithContentDescription("Filter").fetchSemanticsNode().boundsInRoot
        assertTrue("filter links binnen het zoekveld", filter.left >= veld.left - 1f && filter.right <= veld.center.x && filter.center.y in veld.top..veld.bottom)
        rule.onNodeWithContentDescription("Sorteren: Op kleur").assertExists()
        fun top(n: String) = rule.onNodeWithText(n).fetchSemanticsNode().boundsInRoot.top
        pickSort("Op kleur", "Naam (Z–A)"); assertEquals("za", db.settings.monthSort)
        assertTrue(top("Water drinken") < top("Wandelen") && top("Wandelen") < top("Mail opruimen"))
        pickSort("Naam (Z–A)", "Naam (A–Z)"); assertTrue(top("Mail opruimen") < top("Wandelen") && top("Wandelen") < top("Water drinken"))
        assertEquals("az", Json.parseImport(Json.exportText(db))!!.settings.monthSort)
        assertEquals("andere tabbladen houden hun eigen sortering", "new", db.settings.sort)
        shot("69-maand-filter-sorteren")
        reload(); assertEquals("az", db.settings.monthSort)
    }

    @Test fun h_achternaamSortering_kleurkiezerLinksVanMapnaam_plusRechts_dagHintEnTabPuls() {
        // personen A–Z op achternaam
        db.addPerson("Vincent Aaldering", emptyList()); db.addPerson("Zeger", emptyList()); db.settings.personSort = "az"; AppStore.save()
        val namen = db.sortedPersons().map { it.name("nl") }
        // 31 dec: bekende personen met hun vaste sleutel (Cleopatra VII bij de C), eigen personen op achternaam
        assertEquals(db.persons.sortedWith(compareBy(java.text.Collator.getInstance(java.util.Locale("nl")).apply { strength = java.text.Collator.PRIMARY }) { it.sortKey("nl") }).map { it.name("nl") }, namen)
        assertTrue(namen.indexOf("Vincent Aaldering") < namen.indexOf("Charles Darwin"))
        assertTrue("van Gogh op G", namen.indexOf("Vincent van Gogh") > namen.indexOf("Benjamin Franklin") && namen.indexOf("Vincent van Gogh") < namen.indexOf("Immanuel Kant"))
        show()
        // dag-hint alleen de eerste dagen
        rule.onNodeWithText("Tik op een kop", substring = true).assertExists()
        tab("Habits")
        // 5.5: in de planning zetten tekent de cirkel om Dag (vervangt het kort groter worden)
        val start = Ui.circleSeq
        rule.onNodeWithContentDescription("Op daglijst zetten: Mail opruimen").assertDoesNotExist()
        db.setActive(db.habits.first { it.customName == "Wandelen" }.id, false); rule.runOnUiThread { Ui.commit(app) }; rule.waitForIdle()
        rule.onNodeWithContentDescription("Op daglijst zetten: Wandelen").performScrollTo().performClick(); rule.waitForIdle()
        assertEquals(start + 1, Ui.circleSeq); assertEquals(0, Ui.circleTab)
        // mapkleur links van de mapnaam bij een nieuwe map
        rule.onNodeWithContentDescription("Nieuwe map").performClick(); rule.waitForIdle()
        val kleur = rule.onNodeWithContentDescription("Kleur van de map: geen").fetchSemanticsNode().boundsInRoot
        val naam = rule.onNode(hasSetTextAction() and hasText("Map naam")).fetchSemanticsNode().boundsInRoot
        assertTrue("kleur links van de naam", kleur.right <= naam.left + 1f)
        rule.onNodeWithContentDescription("Kleur van de map: geen").performClick(); rule.waitForIdle()
        rule.onNodeWithContentDescription(pastelName(PASTELS[2])).performClick(); rule.waitForIdle()
        rule.onNode(hasSetTextAction() and hasText("Map naam")).performTextInput("Avond"); rule.onAllNodesWithText("✓").onLast().performClick(); rule.waitForIdle()
        assertEquals(PASTELS[2], db.userFolders().single { it.name == "Avond" }.color)
        shot("70-habits-plus-rechts")
    }

    /** 5.5: de uitleg in Dag staat er alleen tijdens de eerste 5 app-openingen; bestaande gebruikers (5.4) zien hem niet. */
    @Test fun h_dagHint_alleenEersteVijfOpeningen_bestaandeGebruikerNiet() {
        assertEquals("nieuwe installatie: eerste opening", 1, db.settings.introOpens); assertTrue(AppStore.introThisOpening)
        show(); rule.onNodeWithText("Tik op een kop", substring = true).assertExists()
        // 5.13 (gelijk aan web, 14 dec): alleen de eerste opening; de teller loopt nog door tot 5 (voor oudere versies)
        for (i in 2..5) { reload(); assertFalse("opening $i", AppStore.introThisOpening) }
        reload(); assertFalse("zesde opening: weg", AppStore.introThisOpening); assertEquals(5, db.settings.introOpens)
        reload(); assertFalse("blijvend weg", AppStore.introThisOpening)
        // een 5.4-gebruiker (geen teller in de gegevens) ziet hem niet
        val o = Json.writeV2(AppStore.dbRaw); o.getJSONObject("settings").remove("introOpens")
        AppStore.replaceDb(Json.readV2(o)!!); assertEquals(Db.INTRO_OPENS, AppStore.dbRaw.settings.introOpens)
    }

    /* ---------- 5.5: Habit bewerken, cirkel, kleuren ---------- */

    @Test fun inspiratie56_meerderePersonenOpen_vinkjeZonderCirkel_mapnaamVolgtTaal() {
        show(); tab("Inspiratie")
        rule.onNodeWithText("Charles Darwin").performClick(); rule.waitForIdle()
        rule.onNodeWithText("Immanuel Kant").performScrollTo().performClick(); rule.waitForIdle()
        // 5.13 (gelijk aan web, 19 dec): één persoon tegelijk open; een andere openen sluit de vorige
        assertEquals(listOf(db.persons.first { it.key == "kant" }.id), Ui.openPersons.toList())
        rule.onNodeWithText("Charles Darwin").performClick(); rule.waitForIdle()
        rule.onNodeWithContentDescription("Zet Speel 's avonds een spelletje met iemand in Habits").performScrollTo().performClick(); rule.mainClock.advanceTimeBy(2000); rule.waitForIdle()
        val v = rule.onAllNodesWithTag("boek-vinkje", useUnmergedTree = true).fetchSemanticsNodes().first().boundsInRoot
        assertTrue("aanraakvlak 48dp", v.width >= px(47.5f) && v.height >= px(47.5f))
        shot("c56-boek-vinkje")
        // C4: mapkleur wijzigen in het Nederlands, dan naar het Engels: de startmap heet Engels
        val f = db.folders.first { it.key == "rest" }
        rule.runOnIdle { db.renameFolder(f.id, f.name("nl")); db.setFolderColor(f.id, PASTELS[3]); db.settings.lang = "en"; Ui.commit(app) }
        tab("Habits"); rule.waitForIdle()
        rule.onAllNodesWithText(STD_FOLDERS.first { it.key == "rest" }.name.of("en"), substring = true).onFirst().assertExists()
        rule.onAllNodesWithText(STD_FOLDERS.first { it.key == "rest" }.name.of("nl")).assertCountEquals(0)
    }

    @Test fun cirkel55_omHabitsBijToevoegenVanuitPersoon_nietBijNavigatie() {
        show(); val start = Ui.circleSeq
        tab("Habits"); tab("Inspiratie"); tab("Dag"); assertEquals("niet bij gewone navigatie", start, Ui.circleSeq)
        tab("Inspiratie"); rule.onNodeWithText("Charles Darwin").performClick(); rule.waitForIdle()
        rule.onNodeWithContentDescription("Zet Speel 's avonds een spelletje met iemand in Habits").performScrollTo().performClick()
        rule.mainClock.autoAdvance = false; repeat(20) { rule.mainClock.advanceTimeByFrame() }
        assertEquals(start + 1, Ui.circleSeq); assertEquals("cirkel om Habits", 1, Ui.circleTab)
        shot("81-cirkel-om-habits"); val r = TabCircleDebug.last; assertNotNull("de cirkel wordt getekend", r)
        val tabH = rule.onNodeWithTag("tab-habits", useUnmergedTree = true).fetchSemanticsNode().size
        assertTrue("cirkel blijft binnen het tabvak, boven het streepje (${r} / $tabH)", r!!.bottom < tabH.height + px(6f) && r.width < tabH.width + px(4f))
        rule.mainClock.advanceTimeBy(1500); rule.mainClock.autoAdvance = true; rule.waitForIdle()
        assertTrue("geen dubbel exemplaar", db.library().count { it.name("nl") == "Speel 's avonds een spelletje met iemand" } == 1)
        assertTrue("niet in de planning", db.library().first { it.name("nl") == "Speel 's avonds een spelletje met iemand" }.active.not())
    }

    @Test fun kleuren55_hindeloopenBlauwGroenBeige_inBeideThemas() {
        for (pal in listOf(LightPal, DarkPal)) {
            assertEquals(androidx.compose.ui.graphics.Color(0xFF7895AC), pal.acc); assertEquals(androidx.compose.ui.graphics.Color(0xFF55738A), pal.accBtn)
            assertEquals(androidx.compose.ui.graphics.Color(0xFF2E7B46), pal.green)
        }
        assertEquals(androidx.compose.ui.graphics.Color(0xFF6A6052), LightPal.addPlus); assertEquals(androidx.compose.ui.graphics.Color.White, DarkPal.addPlus)
        val icon = java.io.File("src/main/res/drawable/ic_launcher_foreground.xml").readText()
        // 22 dec (Techpainter): nieuw logo: "habit" in salie met een bruine penseelstreek erdoorheen
        assertTrue("nieuw logo in het app-icoon: #86A48E en #442C22", "#86A48E" in icon && "#442C22" in icon && "#7895AC" !in icon)
    }

    @Test fun maand55_afvinkenInKalender_zoalsInDag_rijBlijftStaan() {
        val water = db.habits.first { it.customName == "Water drinken" }; val gisteren = LocalDate.parse(today).minusDays(1)
        db.toggleCheck(water.id, gisteren.toString()); AppStore.save()
        show(); tab("Voortgang"); rule.waitForIdle()
        rule.onNode(hasContentDescription("Water drinken:", substring = true) and hasClickAction()).performClick(); rule.mainClock.advanceTimeBy(1000); rule.waitForIdle()
        val d = LocalDate.parse(today).dayOfMonth
        // vandaag aanvinken: meteen hetzelfde als afvinken in Dag
        rule.onNodeWithTag("maand-vandaag", useUnmergedTree = true).performClick(); rule.waitForIdle()
        assertTrue(db.isChecked(water.id, today))
        rule.onNodeWithTag("maand-dag-$d", useUnmergedTree = true).assert(hasContentDescription("afgevinkt", substring = true))
        // een dag in de toekomst is niet aan te tikken
        if (d < LocalDate.parse(today).lengthOfMonth()) rule.onNodeWithTag("maand-dag-${d + 1}", useUnmergedTree = true).assertDoesNotExist()
        tab("Dag"); rule.onNode(hasContentDescription("Water drinken") and hasClickAction()).assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, "gedaan"))
        tab("Voortgang"); rule.waitForIdle()
        // alles uitvinken
        if (gisteren.monthValue == LocalDate.parse(today).monthValue) {
            rule.onNodeWithTag("maand-dag-${gisteren.dayOfMonth}", useUnmergedTree = true).performClick(); rule.waitForIdle(); assertFalse(db.isChecked(water.id, gisteren.toString()))
        }
        rule.onNodeWithTag("maand-dag-$d", useUnmergedTree = true).performClick(); rule.waitForIdle()
        assertFalse(db.isChecked(water.id, today))
        // 31 dec (Techpainter): geen enkele afvinking meer = de rij gaat naar de verborgen habits; was gisteren vorige maand, dan blijft hij staan
        if (gisteren.monthValue == LocalDate.parse(today).monthValue) rule.onNodeWithText("Water drinken").assertDoesNotExist()
        else rule.onNodeWithText("Water drinken").assertExists()
        shot("83-maand-afvinken")
    }

    @Test fun maand55_meerTijden_menuMetTijden() {
        val h = db.createHabit("Medicijn", "08:00", ALL_DAYS, null); db.addTime(h.id, "20:00"); db.setActive(h.id, true)
        db.toggleCheck(h.id, today, "08:00"); AppStore.save()
        show(); tab("Voortgang"); rule.waitForIdle()
        rule.onNode(hasContentDescription("Medicijn:", substring = true) and hasClickAction()).performClick(); rule.mainClock.advanceTimeBy(1000); rule.waitForIdle()
        val d = LocalDate.parse(today).dayOfMonth
        rule.onNodeWithTag("maand-dag-$d", useUnmergedTree = true).performClick(); rule.waitForIdle()
        rule.onNodeWithTag("maand-tijden").assertExists(); shot("84-maand-tijden")
        rule.onNode(hasText("20:00") and hasClickAction()).performClick(); rule.waitForIdle()
        assertTrue(db.isChecked(h.id, today, "20:00")); assertTrue(db.isChecked(h.id, today, "08:00"))
        rule.onNode(hasText("08:00") and hasClickAction()).performClick(); rule.waitForIdle()
        assertFalse(db.isChecked(h.id, today, "08:00"))
    }

    @Test fun maand56_ingeklapt_allesKnop_zoekenTijdelijk_eigenStandBewaard_bovenaan_icoon() {
        val water = db.habits.first { it.customName == "Water drinken" }; db.setHabitIcon(water.id, "💧"); AppStore.save()
        show(); tab("Voortgang"); rule.waitForIdle()
        rule.onNodeWithTag("maand-tonen").performScrollTo().performClick(); rule.waitForIdle()      // 31 dec: nog nooit afgevinkt = verborgen tot "Tonen"
        fun row(n: String) = rule.onNode(hasContentDescription("$n:", substring = true) and hasClickAction())
        fun st(n: String) = row(n).fetchSemanticsNode().config[SemanticsProperties.StateDescription]
        // eerste gebruik, niets afgevinkt: de habits uit je planning staan er, ingeklapt
        listOf("Water drinken", "Wandelen", "Mail opruimen").forEach { assertEquals(it, "ingeklapt", st(it)) }
        assertTrue(rule.onAllNodesWithTag("maand-icoon", useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty())       // B5: icoon naast de naam
        val alles = rule.onNodeWithTag("maand-alles")
        alles.assertContentDescriptionEquals("Alles uitklappen").performClick(); rule.mainClock.advanceTimeBy(1000); rule.waitForIdle()
        listOf("Water drinken", "Wandelen", "Mail opruimen").forEach { assertEquals(it, "uitgeklapt", st(it)) }
        alles.assertContentDescriptionEquals("Alles inklappen"); shot("b56-alles-uit")
        alles.performClick(); rule.mainClock.advanceTimeBy(1000); rule.waitForIdle()
        assertEquals("ingeklapt", st("Wandelen")); alles.assertContentDescriptionEquals("Alles uitklappen")
        // zelf één openklappen; dat blijft bewaard
        row("Wandelen").performClick(); rule.mainClock.advanceTimeBy(1000); rule.waitForIdle()
        assertEquals("uitgeklapt", st("Wandelen")); alles.assertContentDescriptionEquals("Alles uitklappen")   // 5.10: pas als alles open staat, gelijk aan web
        assertTrue(db.settings.monthOpen.contains(db.habits.first { it.customName == "Wandelen" }.id))
        // zoeken: alleen de gevonden habits klappen tijdelijk uit; de knop is gedempt
        val field = rule.onNode(hasSetTextAction() and hasText("Zoek habits"))
        field.performClick(); field.performTextInput("wa"); rule.mainClock.advanceTimeBy(1000); rule.waitForIdle()
        assertEquals("uitgeklapt", st("Water drinken")); assertEquals("uitgeklapt", st("Wandelen"))
        rule.onNodeWithText("Mail opruimen").assertDoesNotExist()
        alles.assertIsNotEnabled()
        row("Water drinken").performClick(); rule.mainClock.advanceTimeBy(1000); rule.waitForIdle(); assertEquals("ingeklapt", st("Water drinken"))
        rule.onNodeWithContentDescription("Zoekterm wissen").performClick(); rule.mainClock.advanceTimeBy(1000); rule.waitForIdle()
        // na wissen: de eigen stand terug
        assertEquals("ingeklapt", st("Water drinken")); assertEquals("uitgeklapt", st("Wandelen")); assertEquals("ingeklapt", st("Mail opruimen"))
        // naar beneden scrollen, dan weer op het zoekveld tikken: maandnaam en zoekbalk bovenaan
        val vp = Ui.viewport!!
        rule.runOnIdle { kotlinx.coroutines.runBlocking { Ui.scroll!!.scrollTo(Ui.scroll!!.maxValue) } }; rule.waitForIdle()
        rule.onNode(hasSetTextAction()).performClick(); rule.mainClock.advanceTimeBy(1500); rule.waitForIdle()
        // 30 dec: de tabbalk staat vast; maandnaam en zoekbalk komen er net onder
        fun titleTop() = rule.onNodeWithContentDescription("Vorige maand").fetchSemanticsNode().boundsInRoot.top - (searchRowTarget(rule.density.density) ?: vp.top)
        assertTrue("maandnaam bovenaan (${titleTop()})", kotlin.math.abs(titleTop()) < px(12f))
        // categorie kiezen: maandnaam en zoekbalk blijven bovenaan
        rule.runOnIdle { kotlinx.coroutines.runBlocking { Ui.scroll!!.scrollTo(Ui.scroll!!.maxValue) } }; rule.waitForIdle()
        val metCat = db.habits.first { it.active && it.folderId != null && it.folderId != NEW_FOLDER && it.customName != "Wandelen" }
        rule.runOnIdle { Ui.hf = HabitFilter(folders = listOf(metCat.folderId!!)) }; rule.mainClock.advanceTimeBy(1500); rule.waitForIdle()
        assertTrue("na categorie bovenaan (${titleTop()})", kotlin.math.abs(titleTop()) < px(12f))
        assertEquals("categorie klapt niets uit", "ingeklapt", st(metCat.name("nl")))
        shot("b56-maand")
        // eigen stand blijft na sluiten van de app
        reload(); assertEquals(setOf(db.habits.first { it.customName == "Wandelen" }.id), db.settings.monthOpen.toSet())
    }

    @Test fun maand55_handmatigSlepen_volgordeBlijftBewaard() {
        val names = listOf("Mail opruimen", "Wandelen", "Water drinken")
        names.forEach { n -> db.toggleCheck(db.habits.first { it.name("nl") == n }.id, today) }; db.setMonthSort("manual"); AppStore.save()
        show(); tab("Voortgang"); rule.waitForIdle()
        fun order() = names.sortedBy { rule.onNodeWithText(it).fetchSemanticsNode().boundsInRoot.top }
        val voor = order(); drag1(voor[2], voor[1])
        val na = order(); assertEquals("onderste één plek omhoog gesleept", listOf(voor[0], voor[2], voor[1]), na)
        reload(); tab("Habits"); tab("Voortgang"); rule.waitForIdle()
        assertEquals("volgorde blijft na herstart", na, order())
        assertEquals(na, db.sortMonth(db.month(LocalDate.parse(today).withDayOfMonth(1)).filter { it.days.isNotEmpty() }).map { it.name })
    }

    /* ---------- 5.5: eindtest in alle vijf talen ---------- */

    /** Alle zichtbare teksten (ook de schermlezerteksten) van het hele scherm. */
    private fun allTexts(): List<String> = rule.onAllNodes(SemanticsMatcher("alles") { true }, useUnmergedTree = true).fetchSemanticsNodes().flatMap { n ->
        (n.config.getOrElseNullable(SemanticsProperties.Text) { null }?.map { it.text } ?: emptyList()) +
            (n.config.getOrElseNullable(SemanticsProperties.ContentDescription) { null } ?: emptyList())
    }

    /** Welke Nederlandse teksten (die in de andere taal anders zijn) nog in beeld staan. */
    private fun dutchLeftovers(lang: String): List<String> {
        val nl = I18n.table("nl"); val other = I18n.table(lang)
        val dutchOnly = nl.filter { (k, v) -> v.length >= 4 && other[k] != null && other[k] != v && other.values.none { it == v } }.values.toSet()
        val own = db.habits.mapNotNull { it.customName }.toSet() + db.tasks.map { it.text } + db.persons.mapNotNull { it.customName }      // eigen inhoud wordt niet vertaald
        return allTexts().filter { t -> t in dutchOnly && t !in own }.distinct()
    }

    private fun walkAllScreens(lang: String, tag: String) {
        for (t in listOf(trl(lang, "day"), trl(lang, "habits"), trl(lang, "inspiration"), trl(lang, "month"))) {
            tab(t); rule.mainClock.advanceTimeBy(500); rule.waitForIdle()
            assertTrue("$lang/$t: geen Nederlandse resten ${dutchLeftovers(lang)}", lang == "nl" || dutchLeftovers(lang).isEmpty())
            shot("90-$tag-$lang-$t")
        }
        rule.onNodeWithContentDescription(trl(lang, "settings")).performClick(); rule.waitForIdle()
        assertTrue("$lang/instellingen: geen Nederlandse resten ${dutchLeftovers(lang)}", lang == "nl" || dutchLeftovers(lang).isEmpty())
        rule.onNodeWithText(trl(lang, "day_planner")).assertExists(); rule.onNodeWithTag("lettertype-voorbeeld").assertExists()
        shot("90-$tag-$lang-instellingen")
        rule.onNodeWithContentDescription(trl(lang, "settings")).performClick(); rule.waitForIdle()
    }

    @Test @Config(qualifiers = "w320dp-h2600dp-xhdpi")
    fun eindtest55_vijfTalen_smalScherm_geenNederlandseResten() {
        db.addTask("Bellen", today); db.toggleCheck(db.habits.first { it.customName == "Wandelen" }.id, today); AppStore.save()
        show()
        for (lang in I18n.LANGS.keys) {
            db.setLang(lang); rule.runOnUiThread { Ui.commit(app) }; rule.waitForIdle()
            walkAllScreens(lang, "smal")
            // tabnamen volledig in beeld (niet afgekapt)
            for (t in listOf("day", "habits", "inspiration", "month")) {
                val n = rule.onNodeWithContentDescription(trl(lang, t)).fetchSemanticsNode()
                assertTrue("$lang: tabnaam $t past", n.boundsInRoot.right <= Ui.viewport!!.right + 1f)
            }
        }
        db.setLang("nl"); rule.runOnUiThread { Ui.commit(app) }; rule.waitForIdle()
    }

    @Test fun eindtest55_donkereModus_vijfTalen() {
        db.settings.theme = "dark"; AppStore.save(); show()
        for (lang in listOf("de", "fr", "es")) {
            db.setLang(lang); rule.runOnUiThread { Ui.commit(app) }; rule.waitForIdle()
            walkAllScreens(lang, "donker")
        }
        assertTrue(Ui.isDark())
    }

    /* ---------- 5.6 F/G/H: kleuren, herstel en reset, meldingen, uitleg ---------- */

    /** 5.6 F2/F3: kop "Herstel en reset"; reset met geel waarschuwingsbord, Annuleren / Eerst exporteren / Resetten; daarna alles als bij het eerste gebruik. */
    @Test fun f56_resetNaarStandaard_waarschuwing_allesTerug_ookUitlegEnTaal() {
        val wandelen = db.habits.first { it.customName == "Wandelen" }; db.toggleCheck(wandelen.id, today)
        db.settings.dayView = "large"; db.settings.dayFont = "standard"; db.settings.theme = "dark"; db.settings.rainbow = true
        db.settings.introOpens = Db.INTRO_OPENS; db.settings.introActs = 2; db.settings.monthOpen += wandelen.id
        db.addFolder("Buiten"); db.addPerson("Oma", emptyList()); AppStore.save(); AppStore.resetForTests(app)
        assertFalse(AppStore.introThisOpening)
        show(); tab("Instellingen")
        rule.onNodeWithText("Opnieuw beginnen").performScrollTo().assertExists()
        rule.onNodeWithTag("reset-knop").performScrollTo().performClick(); rule.waitForIdle()
        rule.onNodeWithText("Alles wissen en opnieuw beginnen?").assertExists()
        rule.onNodeWithText("Dit kan niet ongedaan worden gemaakt.").assertExists()
        rule.onNodeWithText("Eerst back-up maken").assertExists(); rule.onNodeWithTag("reset-ja").assertIsNotEnabled()
        shot("80-reset-waarschuwing")
        rule.onNodeWithTag("reset-invoer").performTextInput("reset"); rule.waitForIdle(); rule.onNodeWithTag("reset-ja").assertIsNotEnabled()   // hoofdlettergevoelig
        rule.onNodeWithText("Annuleer").performClick(); rule.waitForIdle()
        assertNotNull("Annuleren doet niets", db.habits.firstOrNull { it.customName == "Wandelen" }); assertEquals("dark", db.settings.theme)
        rule.onNodeWithTag("reset-knop").performScrollTo().performClick(); rule.waitForIdle()
        rule.onNodeWithTag("reset-invoer").performTextInput("RESET"); rule.waitForIdle()
        rule.onNodeWithTag("reset-ja").assertIsEnabled().performClick(); rule.waitForIdle()
        fun check(opening: Int) {
            val d = AppStore.dbRaw
            assertNull("eigen habits weg", d.habits.firstOrNull { it.customName == "Wandelen" || it.customName == "Mail opruimen" })
            assertTrue("geen afvinkingen", d.habits.none { d.isChecked(it.id, today) })
            assertNull("eigen map weg", d.userFolders().firstOrNull { it.name == "Buiten" }); assertEquals(Db.seeded("en").userFolders().size, d.userFolders().size); assertNull(d.persons.firstOrNull { it.name("nl") == "Oma" })
            val fresh = Db.seeded("en")
            assertEquals(fresh.settings.dayView, d.settings.dayView); assertEquals(fresh.settings.dayFont, d.settings.dayFont)
            assertEquals(fresh.settings.theme, d.settings.theme); assertFalse(d.settings.rainbow); assertTrue(d.settings.monthOpen.isEmpty())
            assertEquals("taal volgt de telefoon (Robolectric: Engels)", I18n.deviceLang(android.content.res.Resources.getSystem().configuration.locales[0]), d.lang)
            assertEquals("uitleg weer vanaf het begin", opening, d.settings.introOpens); assertEquals(0, d.settings.introActs); assertEquals("5.13: uitleg alleen bij de eerste opening", opening == 1, AppStore.introThisOpening)
            assertEquals("evenveel standaardpersonen als bij een nieuwe installatie", fresh.persons.size, d.persons.size)
        }
        check(1)
        rule.onNodeWithText("Restore and reset").assertDoesNotExist()          // niet meer in Instellingen, maar in Dag (zie de uitleg hieronder)
        rule.onNodeWithText("Everything has been reset to default.").assertExists()
        rule.onNodeWithText("Tap a header", substring = true).assertExists()
        shot("81-na-reset")
        reload(); check(2)
    }

    /** 5.6 F1/F4: 19 tinten met een naam in elke taal; "je Habits" is weg uit de hersteltekst; kop "Herstel en reset". */
    @Test fun f56_pastelnamen_herstelTekst_kop() {
        for (l in I18n.LANGS.keys) {
            db.setLang(l)
            PASTELS.forEach { assertNotEquals("naam voor $it ($l)", it, pastelName(it)) }
            assertEquals(PASTELS.size, PASTELS.map { pastelName(it) }.toSet().size)
        }
        val heads = I18n.LANGS.keys.associateWith { trl(it, "default_content") }.also { assertEquals("Standaardinhoud", it["nl"]) }      // 5.9: heet Standaardinhoud
        for (l in I18n.LANGS.keys) {
            assertEquals(heads[l], trl(l, "default_content"))
            val t = trl(l, "the_original_people_in_inspiration_and")
            assertFalse("$l: geen dubbele komma", ", ," in t || ",," in t)
        }
        db.setLang("nl")
    }

    /** Toestand wijzigen met stilstaande klok: daarna meteen doorgeven aan Compose (zoals een tik dat doet). */
    private fun now(block: () -> Unit) { rule.runOnIdle(block); androidx.compose.runtime.snapshots.Snapshot.sendApplyNotifications(); rule.waitForIdle() }

    /** 5.6 G: één melding onder de tabbladen: 3 s (regenboog 2 s), een nieuwe melding start de tijd opnieuw; onderin ook 3 s. */
    @Test fun g56_meldingen_duurEnNieuweMeldingStartOpnieuw() {
        show(); rule.waitForIdle(); rule.mainClock.autoAdvance = false
        now { Ui.fb = "Eerste" }; rule.mainClock.advanceTimeBy(2000)
        rule.onNodeWithText("Eerste").assertExists()
        now { Ui.fb = "Tweede" }; rule.mainClock.advanceTimeBy(2000)
        rule.onNodeWithText("Eerste").assertDoesNotExist(); rule.onNodeWithText("Tweede").assertExists()       // vervangen, niet over elkaar
        rule.mainClock.advanceTimeBy(800); rule.onNodeWithText("Tweede").assertExists()                       // 2,8 s na de tweede: nog zichtbaar (de tijd begon opnieuw)
        rule.mainClock.advanceTimeBy(2200); assertEquals("", Ui.fb)
        rule.mainClock.advanceTimeBy(1000); rule.onNodeWithTag("melding").assertDoesNotExist()
        now { Ui.say("Regenboog aan", 2000) }; rule.mainClock.advanceTimeBy(1500)
        rule.onNodeWithText("Regenboog aan").assertExists()
        rule.mainClock.advanceTimeBy(1500); assertEquals("regenboogmelding na 2 s weg", "", Ui.fb)
        // melding onderin (bijv. "toegevoegd aan je Habits"): 3 seconden
        now { Ui.scope!!.launch { Ui.toast("Toegevoegd") } }; rule.mainClock.advanceTimeBy(1000)
        assertEquals("Toegevoegd", Ui.snack.currentSnackbarData?.visuals?.message)
        rule.mainClock.advanceTimeBy(1500); assertNotNull(Ui.snack.currentSnackbarData)
        rule.mainClock.advanceTimeBy(1000); assertNull("na 3 s weg", Ui.snack.currentSnackbarData)
        rule.mainClock.autoAdvance = true
    }

    /** 5.6 H1: de uitleg in Dag verdwijnt definitief bij de tweede keer slepen of in-/uitklappen van een groep. */
    @Test fun h56_uitleg_wegNaTweedeInklappen_blijftWeg() {
        show()
        val hint = "Tik op een kop"
        rule.onNodeWithText(hint, substring = true).assertExists()
        grip("Gepland").performClick(); rule.waitForIdle()
        assertEquals(1, db.settings.introActs); rule.onNodeWithText(hint, substring = true).assertExists()
        grip("Gepland").performClick(); rule.waitForIdle()
        rule.onNodeWithText(hint, substring = true).assertDoesNotExist()
        assertEquals(Db.INTRO_ACTS, db.settings.introActs); assertEquals(Db.INTRO_OPENS, db.settings.introOpens)
        reload(); assertFalse("ook na opnieuw openen weg", AppStore.introThisOpening)
        rule.onNodeWithText(hint, substring = true).assertDoesNotExist()
    }

    /** 5.6 H1: slepen telt ook mee (hier via de toegankelijkheidsactie "groep omhoog/omlaag", dezelfde verplaatsing als slepen). */
    @Test fun h56_uitleg_slepenTeltMee_tellerBewaard() {
        show()
        val hint = "Tik op een kop"
        val header = grip("Gepland")
        val action = header.fetchSemanticsNode().config[SemanticsActions.CustomActions].first { "omlaag" in it.label }
        rule.runOnIdle { action.action() }; rule.waitForIdle()
        assertEquals(1, db.settings.introActs)
        // 5.13 (gelijk aan web): de uitleg staat er alleen bij de eerste opening; de teller blijft bewaard
        reload(); assertEquals("teller bewaard", 1, db.settings.introActs); assertFalse(AppStore.introThisOpening)
        rule.onNodeWithText(hint, substring = true).assertDoesNotExist()
    }

    /* ---------- 5.6.1: verwijderde habits, Archief in Maand, vegen ---------- */

    private fun deleteInHabits(name: String) {
        tab("Habits"); rule.onNodeWithText(name).performScrollTo().performTouchInput { swipeLeft(startX = centerX, endX = centerX - 700f) }; rule.waitForIdle()
        rule.onNodeWithContentDescription("Verwijder $name").performClick(); rule.waitForIdle()
    }
    private fun expireToast() { rule.mainClock.advanceTimeBy(3600); rule.waitForIdle() }

    @Test fun archief561_verwijderen_ongedaan_archiefInMaand_herstellen_definitief() {
        val w = db.habits.first { it.customName == "Wandelen" }; db.toggleCheck(w.id, today, w.time); AppStore.save()
        show()
        deleteInHabits("Wandelen")
        assertNull(db.habit(w.id))
        rule.onNodeWithText("Ongedaan maken").performClick(); rule.waitForIdle()
        assertNotNull("ongedaan: terug", db.habit(w.id)); assertTrue(db.isChecked(w.id, today, w.time)); assertTrue(db.habit(w.id)!!.active)
        deleteInHabits("Wandelen"); expireToast()
        reload()
        assertNull("niet meer in Habits/Dag", db.habit(w.id)); rule.onNodeWithText("Wandelen").assertDoesNotExist()
        tab("Dag"); rule.onNodeWithText("Wandelen").assertDoesNotExist()
        tab("Voortgang")
        rule.onNodeWithTag("maand-archief").performScrollTo().assertExists()
        rule.onNodeWithText("Archief (1)").assertExists()
        rule.onNodeWithText("Wandelen").assertDoesNotExist()                     // standaard dicht
        rule.onNodeWithTag("maand-archief").performClick(); rule.waitForIdle()
        rule.onNodeWithText("Wandelen").performScrollTo().assertExists(); shot("90-maand-archief")
        // vegen naar rechts: eerst de knop, niets hersteld
        rule.onNodeWithText("Wandelen").performTouchInput { swipeRight(startX = centerX - 200f, endX = centerX + 200f) }; rule.waitForIdle()
        assertNull("een veeg alleen herstelt niets", db.habit(w.id)); shot("91-maand-herstellen")
        rule.onNodeWithContentDescription("Wandelen herstellen").performClick(); rule.waitForIdle()
        assertNotNull(db.habit(w.id)); assertTrue(db.habit(w.id)!!.inLibrary); assertTrue("geschiedenis terug", db.isChecked(w.id, today, w.time))
        rule.onNodeWithText("Archief", substring = true).assertDoesNotExist()   // geen lege groep
        reload(); assertNotNull(db.habit(w.id))
        // opnieuw verwijderen, dan definitief verwijderen in Maand
        deleteInHabits("Wandelen"); expireToast(); tab("Voortgang")
        rule.onNodeWithText("Wandelen").performScrollTo().performTouchInput { swipeLeft(startX = centerX + 200f, endX = centerX - 300f) }; rule.waitForIdle()
        assertTrue("een veeg alleen wist niets", w.id in db.archivedIds()); shot("92-maand-verwijderen")
        rule.onNodeWithContentDescription("Verwijder Wandelen").performClick(); rule.waitForIdle()
        rule.onNodeWithText("Wandelen").assertDoesNotExist()
        assertTrue("geschiedenis nog niet gewist", db.checks.values.any { it.habitId == w.id })
        rule.onNodeWithText("Ongedaan maken").performClick(); rule.waitForIdle()
        rule.onNodeWithText("Wandelen").performScrollTo().assertExists()
        rule.onNodeWithText("Wandelen").performTouchInput { swipeLeft(startX = centerX + 200f, endX = centerX - 300f) }; rule.waitForIdle()
        rule.onNodeWithContentDescription("Verwijder Wandelen").performClick(); expireToast()
        assertTrue("definitief weg", db.checks.values.none { it.habitId == w.id }); assertTrue(db.archivedIds().isEmpty())
        rule.onNodeWithText("Archief", substring = true).assertDoesNotExist()
        reload(); assertTrue(db.archivedIds().isEmpty())
        assertNotNull("andere habits ongewijzigd", db.habits.firstOrNull { it.customName == "Mail opruimen" && it.active })
    }

    @Test fun archief561_actieveHabitInMaand_rechtsAlleenNaam_linksNiets() {
        val m = db.habits.first { it.customName == "Mail opruimen" }; val times = m.times; val days = m.days
        show(); tab("Voortgang"); rule.waitForIdle(); rule.onNodeWithTag("maand-tonen").performScrollTo().performClick(); rule.waitForIdle()
        rule.onNodeWithText("Mail opruimen").performScrollTo().performTouchInput { swipeLeft(startX = centerX + 200f, endX = centerX - 300f) }; rule.waitForIdle()
        rule.onNodeWithContentDescription("Verwijder Mail opruimen").assertDoesNotExist(); assertNotNull(db.habit(m.id))
        rule.onNodeWithText("Mail opruimen").performTouchInput { swipeRight(startX = centerX - 200f, endX = centerX + 300f) }; rule.waitForIdle()
        rule.onNodeWithTag("maand-naam").assertExists(); shot("93-maand-naam")
        rule.onNodeWithTag("maand-naam").performTextReplacement("Inbox leeg")
        rule.onNodeWithText("Annuleren").performClick(); rule.waitForIdle()
        assertEquals("annuleren verandert niets", "Mail opruimen", db.habit(m.id)!!.name("nl"))
        rule.onNodeWithText("Mail opruimen").performTouchInput { swipeRight(startX = centerX - 200f, endX = centerX + 300f) }; rule.waitForIdle()
        rule.onNodeWithTag("maand-naam").performTextReplacement("Inbox leeg")
        rule.onNodeWithText("Opslaan").performClick(); rule.waitForIdle()
        assertEquals("Inbox leeg", db.habit(m.id)!!.name("nl")); assertEquals(times, db.habit(m.id)!!.times); assertEquals(days, db.habit(m.id)!!.days)
        rule.onNodeWithText("Inbox leeg").assertExists()
    }

    /** 5.6.1 punt 2: twee gelijke fontkaarten met vaste hoogte; voorbeeldwoorden en namen exact op één lijn; Groot = groter woord, zelfde kaart. Alle talen. */
    /** 5.9 (7a): lettertype als twee even grote pillen naast elkaar in elke taal, met één voorbeeld eronder dat groter wordt bij Groot. */
    @Test fun font59_pillenGelijk_voorbeeldEronder_alleTalen() {
        db.settings.dayFont = "hand"; AppStore.save()
        show(); tab("Instellingen")
        fun b(tag: String) = rule.onNodeWithTag(tag, useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
        var compact = 0f
        for (view in listOf("compact", "large")) for (l in I18n.LANGS.keys) {
            rule.runOnIdle { db.settings.dayView = view; db.setLang(l); Ui.commit(app) }; rule.waitForIdle()
            rule.onNodeWithTag("lettertype").performScrollTo()
            val h = b("lettertype-hand"); val st = b("lettertype-standard"); val v = b("lettertype-voorbeeld")
            assertEquals("$l $view: even breed", h.width, st.width, 1f); assertEquals("$l $view: even hoog", h.height, st.height, 1f)
            assertEquals("$l $view: naast elkaar", h.top, st.top, 1f); assertTrue("Standaard staat links (gelijk aan web)", st.right <= h.left)
            assertTrue("$l $view: voorbeeld eronder", v.top >= h.bottom)
            if (l == "nl") { if (view == "compact") compact = v.height else assertTrue("Groot: groter woord", v.height > compact) }
            if (l == "nl") shot("95-lettertype-$view")
        }
        rule.runOnIdle { db.setLang("nl"); Ui.commit(app) }
    }

    /** 5.6.1 punt 3 en animatie: tijd en dagen blijven; "•  In Habits" alleen als hij in Habits staat en is geen knop; plusje → vinkje met animatie. */
    @Test fun inspiratie561_tijdDagenBlijven_labelInHabits_animatiePlusNaarVinkje() {
        val darwin = db.persons.first { it.key == "darwin" }; val h = db.habit(darwin.habitIds.first())!!
        val plan = planLabel(h, "nl"); assertTrue("heeft tijd", h.times.isNotEmpty())
        show(); tab("Inspiratie"); rule.onNodeWithText("Charles Darwin").performScrollTo().performClick(); rule.waitForIdle()
        rule.waitForIdle(); assertTrue("de tijd loopt achter de naam mee (5.13)", rule.onAllNodesWithText(h.times.joinToString(",\u00A0"), substring = true).fetchSemanticsNodes().isNotEmpty())
        rule.onNodeWithText(plan).assertDoesNotExist()                                                       // geen dagen in Inspiratie
        val plus = rule.onAllNodesWithTag("boek-plus").onFirst()
        rule.mainClock.autoAdvance = false
        plus.performClick(); rule.mainClock.advanceTimeBy(32)
        fun crop(name: String) {
            val bmp = Bitmap.createBitmap(rule.activity.window.decorView.width, rule.activity.window.decorView.height, Bitmap.Config.ARGB_8888)
            rule.activity.window.decorView.draw(android.graphics.Canvas(bmp))
            val r = rule.onAllNodesWithTag("boek-anim", useUnmergedTree = true).onFirst().fetchSemanticsNode().boundsInRoot
            val pad = 20; val x = (r.left.toInt() - pad).coerceAtLeast(0); val y = (r.top.toInt() - pad).coerceAtLeast(0)
            val c = Bitmap.createBitmap(bmp, x, y, (r.width.toInt() + 2 * pad).coerceAtMost(bmp.width - x), (r.height.toInt() + 2 * pad).coerceAtMost(bmp.height - y))
            File(out, "$name.png").outputStream().use { c.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
        crop("96-boek-0")
        rule.mainClock.advanceTimeBy(LIB_ANIM_MS * 4L / 10); crop("96-boek-1")
        rule.mainClock.advanceTimeBy(LIB_ANIM_MS * 3L / 10); crop("96-boek-2")
        rule.mainClock.advanceTimeBy(LIB_ANIM_MS.toLong()); crop("96-boek-3")
        rule.mainClock.autoAdvance = true; rule.waitForIdle()
        val copy = HabitLinks.libraryHabitOf(db, h.id); assertNotNull("in Habits", copy)
        // uit Habits halen: de tijd blijft, het boekje krijgt weer een plus
        rule.runOnIdle { db.deleteHabit(copy!!.id); Ui.commit(app) }; rule.waitForIdle()
        assertTrue("de tijd blijft", rule.onAllNodesWithText(h.times.joinToString(",\u00A0"), substring = true).fetchSemanticsNodes().isNotEmpty())
    }

    /* ---------- 5.6.2: UI-aanpassingen en bugfixes ---------- */

    private fun dagKaart(text: String) = rule.onAllNodes(hasTestTag("dag-kaart") and hasAnyDescendant(hasText(text)), useUnmergedTree = true).onFirst().fetchSemanticsNode().boundsInRoot

    /** 5.6.2 punt 2 en 4: taakblokje precies even breed en hoog als een habitblokje (Compact en Groot); Verwijderen precies even hoog als het blokje. */
    @Test fun p562_taakEvenGrootAlsHabit_veegknopVolleHoogte() {
        db.addTask("Bellen", today); db.settings.tasksOpen = true; AppStore.save()
        show()
        for (view in listOf("compact", "large")) {
            rule.runOnIdle { db.settings.dayView = view; Ui.commit(app) }; rule.waitForIdle()
            rule.onNodeWithText("Bellen").performScrollTo()
            val h = dagKaart("Water drinken"); val t = dagKaart("Bellen")
            assertEquals("$view: even hoog", h.height, t.height, 0.5f)
            assertEquals("$view: even breed", h.width, t.width, 0.5f); assertEquals("$view: zelfde links", h.left, t.left, 0.5f)
            rule.onNodeWithText("Bellen").performTouchInput { swipeLeft(startX = centerX, endX = centerX - 400f) }; rule.waitForIdle()
            val del = rule.onNodeWithContentDescription(tr("delete_to_do_0", "Bellen")).fetchSemanticsNode().boundsInRoot
            val bar = dagKaart("Bellen")
            assertEquals("$view: knop zo hoog als het blokje", bar.height, del.height, 0.5f); assertEquals("$view: zelfde bovenkant", bar.top, del.top, 0.5f)
            shot("97-taak-veeg-$view")
            rule.runOnIdle { Ui.openSwipe = "dicht" }; rule.waitForIdle()
        }
    }

    private fun leftOf(text: String) = rule.onAllNodes(hasText(text), useUnmergedTree = true).onFirst().fetchSemanticsNode().boundsInRoot.left

    /** 5.6.2 punt 3 (Dag): per groep één besluit. Met een icoon in de groep beginnen alle namen op dezelfde x; zonder icoon helemaal links. Direct bijgewerkt, Compact en Groot. */
    @Test fun p562_icoonvak_dag_perGroep_dynamisch_compactEnGroot() {
        val mail = db.habits.first { it.customName == "Mail opruimen" }; val lief = db.habits.first { it.key == "s11" }
        show()
        for (view in listOf("compact", "large")) {
            rule.runOnIdle { db.settings.dayView = view; db.setHabitIcon(mail.id, null); Ui.commit(app) }; rule.waitForIdle()
            // Ongepland: "Stuur iemand…" heeft een icoon, "Water drinken" niet → zelfde x, één leeg vak
            assertEquals("$view: namen op één lijn", leftOf("Stuur iemand een lief bericht"), leftOf("Water drinken"), 1f)
            assertEquals("$view: één leeg icoonvak", 1, rule.onAllNodesWithTag("dag-icoonvak", useUnmergedTree = true).fetchSemanticsNodes().size)
            val icon = rule.onNodeWithTag("dag-icoon").fetchSemanticsNode().boundsInRoot
            // Gepland: geen enkel icoon → geen ruimte, de naam begint waar een icoon zou beginnen
            assertEquals("$view: Gepland zonder ruimte", icon.left, leftOf("Mail opruimen"), px(2f)); assertEquals(leftOf("Mail opruimen"), leftOf("Wandelen"), 1f)
            shot("98-icoonvak-dag-$view")
            // icoon erbij in Gepland: direct een vak voor beide regels
            rule.runOnIdle { db.setHabitIcon(mail.id, "📧"); Ui.commit(app) }; rule.waitForIdle()
            assertEquals("$view: Wandelen schuift mee", leftOf("Mail opruimen"), leftOf("Wandelen"), 1f)
            assertTrue("$view: nu met vak", leftOf("Wandelen") > icon.left + px(8f))
            // icoon weg in Ongepland: geen vak meer, namen helemaal links
            rule.runOnIdle { db.setHabitIcon(lief.id, null); Ui.commit(app) }; rule.waitForIdle()
            assertEquals("$view: Ongepland zonder ruimte", icon.left, leftOf("Water drinken"), px(2f))
            assertEquals(leftOf("Water drinken"), leftOf("Stuur iemand een lief bericht"), 1f)
            rule.runOnIdle { db.setHabitIcon(lief.id, "💌"); Ui.commit(app) }; rule.waitForIdle()
        }
    }

    /** 5.6.2 punt 3 (Maand): één besluit voor de hele lijst; dynamisch. */
    @Test fun p562_icoonvak_maand_heleLijst_dynamisch() {
        val lief = db.habits.first { it.key == "s11" }; assertNotNull(lief.icon)
        show(); tab("Voortgang"); rule.waitForIdle(); rule.onNodeWithTag("maand-tonen").performScrollTo().performClick(); rule.waitForIdle()
        val names = listOf("Mail opruimen", "Wandelen", "Water drinken", "Stuur iemand een lief bericht")
        val withIcon = names.map { leftOf(it) }
        withIcon.forEach { assertEquals("alle namen op één x: $withIcon", withIcon[0], it, 1f) }
        val icon = rule.onNodeWithTag("maand-icoon", useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
        assertTrue("namen rechts van het icoonvak", withIcon[0] >= icon.right)
        shot("98-icoonvak-maand")
        rule.runOnIdle { db.setHabitIcon(lief.id, null); Ui.commit(app) }; rule.waitForIdle()
        val without = names.map { leftOf(it) }
        without.forEach { assertEquals(without[0], it, 1f) }
        assertEquals("geen icoon in de lijst: helemaal links", icon.left, without[0], px(2f))
        assertEquals(0, rule.onAllNodesWithTag("maand-icoonvak", useUnmergedTree = true).fetchSemanticsNodes().size)
    }

    /** 5.6.2 punt 1: tijdens zoeken een andere categorie kiezen: zoekbalk en maand blijven bovenaan, ook bij "Nog niets om te tellen"; de zoekopdracht blijft staan. */
    @Test @Config(qualifiers = "w400dp-h700dp-xhdpi") fun p562_maand_zoekbalkBlijftBovenaan_bijCategoriewissel_ookLeeg() {
        val first = LocalDate.now(Reminders.zone).withDayOfMonth(1)
        // 5.13 (gelijk aan web): filter op map
        val werk = db.folders.first { it.key == "kind" }; val empty = db.addFolder("Leeg")!!; AppStore.save()
        show(); tab("Voortgang"); rule.waitForIdle()
        val field = rule.onNode(hasSetTextAction() and hasText("Zoek habits"))
        field.performClick(); field.performTextInput("a"); rule.mainClock.advanceTimeBy(1000); rule.waitForIdle()
        fun check(what: String) {
            rule.mainClock.advanceTimeBy(1000); rule.waitForIdle()
            val vp = Ui.viewport!!; val title = rule.onNodeWithContentDescription("Vorige maand").fetchSemanticsNode().boundsInRoot
            assertEquals("$what: maand bovenaan (onder de vaste tabbalk)", searchRowTarget(rule.density.density) ?: vp.top, title.top, px(12f))
            val f = rule.onNode(hasSetTextAction()).fetchSemanticsNode().boundsInRoot
            assertTrue("$what: zoekbalk direct onder de maand", f.top - title.top < px(80f))
            rule.onNode(hasSetTextAction() and hasText("a")).assertExists()                         // zoekopdracht niet gewist
        }
        check("zoeken")
        for ((c, what) in listOf(werk to "map", empty to "lege map", werk to "terug naar de map")) {
            rule.onNodeWithContentDescription("Filter").performClick(); rule.waitForIdle()
            rule.onNodeWithTag("filter-alles").performClick()
            rule.onNode(hasTestTag("filter-map") and hasText(c.name("nl"))).performScrollTo().performClick(); rule.waitForIdle(); back()
            assertEquals(listOf(c.id), Ui.hf.folders)
            check(what)
            if (c == empty) { rule.onNodeWithText("Nog niets om te tellen", substring = true).assertExists(); shot("99-maand-zoeken-leeg") }
        }
    }

    private fun infolines() = rule.onAllNodesWithTag("habit-infoline", useUnmergedTree = true).fetchSemanticsNodes().map { n ->
        val l = mutableListOf<androidx.compose.ui.text.TextLayoutResult>(); n.config[SemanticsActions.GetTextLayoutResult].action!!.invoke(l); l.first() }

    /** 5.6.2 punt 5: in de tab Habits "· In dag" achter tijd en dagen, alleen bij habits in je planning; zelfde letter en kleur; direct bijgewerkt. */

    /* ---------- 5.8 ---------- */

    private fun settings() { show(); rule.onNodeWithContentDescription("Instellingen").performClick(); rule.waitForIdle() }

    /** 5.9 (7.1, 7.2): Opruimen met per rij het aantal en de oudste maand; onderblad met drie keuzes (90 dagen standaard), live waarschuwing. */
    @Test fun v59_opruimen_keuzesMetAantallen_liveWaarschuwing_annulerenIsVeilig() {
        val w = db.habits.first { it.customName == "Wandelen" }
        listOf(today, addDaysKey(today, -40), addDaysKey(today, -120)).forEach { d -> db.checks[checkKey(d, w.id, null)] = Check(w.id, d, "Wandelen", null, null) }
        AppStore.save(); val n = db.checks.size
        settings()
        rule.onNodeWithTag("opruimen-rij-tasks").performScrollTo(); rule.onNodeWithTag("opruimen-tasks").assertIsNotEnabled().assertTextEquals("Niets om op te ruimen")
        rule.onNode(hasText("$n registraties", substring = true) and hasAnyAncestor(hasTestTag("opruimen-rij-checks"))).assertExists()
        rule.onNodeWithTag("opruimen-checks").performClick(); rule.waitForIdle()
        rule.onNodeWithText("Gedane habits opruimen").assertExists()
        rule.onNodeWithTag("opruimen-d90").assertIsSelected()
        rule.onNodeWithTag("opruimen-waarschuwing").assertTextEquals("1 registratie wordt verwijderd. Dit kan niet ongedaan worden gemaakt.")
        rule.onNodeWithTag("opruimen-d30").performClick(); rule.waitForIdle()
        rule.onNodeWithTag("opruimen-waarschuwing").assertTextEquals("2 registraties worden verwijderd. Dit kan niet ongedaan worden gemaakt.")
        rule.onNodeWithTag("opruimen-ja").assertTextEquals("Verwijder 2"); shot("90-opruimen")
        rule.onNodeWithText("Annuleer").performClick(); rule.waitForIdle()
        assertEquals("niets weg", n, db.checks.size)
        rule.onNodeWithTag("opruimen-checks").performClick(); rule.waitForIdle()
        rule.onNodeWithTag("opruimen-ja").performClick(); rule.waitForIdle()
        assertEquals(n - 1, db.checks.size); rule.onNodeWithText("1 verwijderd").assertExists()
    }

    @Test fun v58_exporteren_standaardMetWachtwoord_teKortEnOngelijk_onversleuteldAlleenNaWaarschuwing() {
        settings()
        rule.onNodeWithText("Er is geen automatische back-up. Exporteer je gegevens om ze te bewaren.").performScrollTo().assertExists()
        rule.onNodeWithTag("laatste-export").assertTextEquals("Nog nooit geëxporteerd.")
        rule.onNodeWithTag("exporteren").performScrollTo().performClick(); rule.waitForIdle()
        rule.onNodeWithTag("export-wachtwoord").assertExists()
        rule.onNodeWithTag("export-pw").performTextInput("kort"); rule.waitForIdle()
        rule.onNodeWithText("Minimaal 8 tekens.").assertExists()
        rule.onNodeWithTag("export-pw").performTextReplacement("lang genoeg wachtwoord"); rule.onNodeWithTag("export-pw2").performTextInput("anders"); rule.waitForIdle()
        rule.onNodeWithText("De wachtwoorden zijn niet gelijk.").assertExists()
        rule.onNodeWithTag("export-ja").performClick(); rule.waitForIdle()
        rule.onNodeWithTag("export-wachtwoord").assertExists()                                  // niets versleuteld of opgeslagen
        rule.onNodeWithTag("export-zonder").performClick(); rule.waitForIdle()
        rule.onNodeWithText("Onversleuteld exporteren?").assertExists()
        rule.onNodeWithText("Annuleren").performClick(); rule.waitForIdle()
        rule.onNodeWithTag("export-wachtwoord").assertExists()                                  // terug naar het wachtwoordvenster
        assertEquals(0L, db.settings.lastExport)
    }

    @Test fun v58_importeren_versleuteld_foutWachtwoordZelfdeMelding_juistWachtwoordDanVraag() {
        val env = ExportCrypto.encrypt(Json.exportText(db), "geheim wachtwoord", iterations = 100_000)
        show(); DataFlow.importing = env to true; rule.waitForIdle()
        rule.onNodeWithTag("import-wachtwoord").assertExists()
        rule.onNodeWithTag("import-pw").performTextInput("verkeerd!!"); rule.onNodeWithTag("import-openen").performClick()
        rule.waitUntil(20_000) { runCatching { rule.onNodeWithTag("import-fout").assertTextEquals("Wachtwoord onjuist of bestand beschadigd.") }.isSuccess }
        rule.onNodeWithTag("import-pw").performTextReplacement("geheim wachtwoord"); rule.onNodeWithTag("import-openen").performClick()
        rule.waitUntil(20_000) { rule.onAllNodesWithTag("import-vraag").fetchSemanticsNodes().isNotEmpty() }
        rule.onNodeWithTag("import-ja").performClick(); rule.waitForIdle()
        rule.onNodeWithText("Geïmporteerd.").assertExists()
        assertNull(DataFlow.importing)
    }

    @Test fun p511_importeren_ongedaanMaken_zetDeVorigeGegevensTerug() {
        val eigen = db.habits.first { it.customName == "Wandelen" }; db.toggleCheck(eigen.id, today); AppStore.save()
        val ander = Db.seeded("nl"); val file = Json.exportText(ander)
        show(); DataFlow.importing = file to false; rule.waitForIdle()
        rule.onNodeWithTag("import-ja").performClick(); rule.waitForIdle()
        assertTrue("na import is de eigen habit weg", AppStore.dbRaw.habits.none { it.id == eigen.id })
        rule.onNodeWithText("Ongedaan maken").performClick(); rule.waitForIdle()
        assertTrue("na ongedaan maken terug", AppStore.dbRaw.habits.any { it.id == eigen.id })
        assertTrue(AppStore.dbRaw.isChecked(eigen.id, today))
        assertFalse("maar één keer", AppStore.undoImport())
    }

    @Test fun p511_habitsFilter_actiefEnGepauzeerd_samenMetCategorie() {
        val eigen = setOf("Mail opruimen", "Wandelen", "Water drinken", "Niet vandaag")
        db.habits.forEach { it.inLibrary = it.customName in eigen }
        val werk = db.categories.first { it.key == "work" }.id; db.pauseCat(werk, true); AppStore.save()
        show(); tab("Habits")
        fun seen(n: String) = rule.onAllNodesWithText(n).fetchSemanticsNodes().isNotEmpty()
        fun pick(t: String) { rule.onNodeWithContentDescription("Filter").performClick(); rule.onAllNodesWithText(t).onLast().performClick(); rule.waitForIdle(); back() }
        // onder Alles: Actief en Gepauzeerd
        rule.onNodeWithContentDescription("Filter").performClick()
        val tops = listOf("Alles", "Actief", "Gepauzeerd", "Ongesorteerd").map { rule.onAllNodesWithText(it).onLast().fetchSemanticsNode().boundsInRoot.top }
        assertEquals(tops.sorted(), tops); rule.onAllNodesWithText("Actief").onLast().performClick(); rule.waitForIdle(); back()
        // Actief: ingepland en niet in een gepauzeerde categorie
        assertEquals("active", Ui.habitStatus)
        assertTrue(seen("Wandelen")); assertTrue(seen("Water drinken")); assertFalse(seen("Mail opruimen")); assertFalse(seen("Niet vandaag"))
        rule.onNodeWithContentDescription("Filter wissen: Actief").assertExists()
        // Gepauzeerd: alles in een gepauzeerde categorie
        pick("Gepauzeerd"); assertEquals("paused", Ui.habitStatus)
        assertTrue(seen("Mail opruimen")); assertTrue(seen("Niet vandaag")); assertFalse(seen("Wandelen")); assertFalse(seen("Water drinken"))
        // 5.13: samen met een map: Actief en Buiten
        rule.runOnIdle { db.setHabitFolder(db.habits.first { it.customName == "Wandelen" }.id, db.addFolder("Buiten")!!.id); Ui.commit(app) }
        pick("Actief")
        rule.onNodeWithContentDescription("Filter").performClick(); rule.onNode(hasTestTag("filter-map") and hasText("Buiten")).performScrollTo().performClick(); back()
        assertTrue(seen("Wandelen")); assertFalse(seen("Water drinken")); assertEquals("active", Ui.habitStatus)
        // Alles wist allebei
        pick("Alles"); assertEquals("", Ui.habitStatus); assertTrue(Ui.hf.folders.isEmpty())
        eigen.forEach { assertTrue(it, seen(it)) }
    }

    @Test fun v58_exportherinnering_na30Dagen_laterSchuiftOp() {
        db.toggleCheck(db.habits.first { it.customName == "Wandelen" }.id, today)      // zonder gegevens geen herinnering
        val now = System.currentTimeMillis(); db.settings.exportNag = now - 31L * 86_400_000; AppStore.save()
        show(); rule.onNodeWithTag("export-herinnering").assertExists()
        rule.onNodeWithText("Al meer dan 30 dagen geen export gemaakt. Er is geen automatische back-up.").assertExists()
        rule.onNodeWithTag("export-later").performClick(); rule.waitForIdle()
        rule.onNodeWithTag("export-herinnering").assertDoesNotExist(); assertTrue(db.settings.exportNag >= now)
    }

    @Test fun v58_onleesbareOpslag_reservekopieBewaard_meldingMetKopieBewaren() {
        val prefs = app.getSharedPreferences("habit-tracker", 0); AppStore.flushForTests()
        prefs.edit().clear().putString(AppStore.KEY_V2, "{kapot").commit()
        AppStore.resetForTests(app); db.setLang("nl")
        val r = AppStore.rescue!!; assertEquals("corrupt", r.problem); assertTrue(r.kept); assertEquals("{kapot", prefs.getString(r.key, null))
        show(); rule.onNodeWithTag("opslag-onleesbaar").assertExists(); rule.onNodeWithText("Gegevens onleesbaar").assertExists()
        rule.onNodeWithTag("reservekopie-bewaren").assertExists()
        rule.onNodeWithText("Sluiten").performClick(); rule.waitForIdle()
        rule.onNodeWithTag("opslag-onleesbaar").assertDoesNotExist(); assertNull(AppStore.rescue)
        assertEquals("reservekopie blijft staan", "{kapot", prefs.getString(r.key, null))
    }

    @Test fun v58_allesInUitklappen_inHabitsEnInspiratie() {
        show(); tab("Habits"); rule.waitForIdle()
        val btn = rule.onNodeWithTag("habits-alles")
        val allOpen = db.folders.all { it.expanded }                                                   // 5.12 (web B5): één map dicht = alles uitklappen
        btn.performClick(); rule.waitForIdle(); assertTrue(db.folders.all { it.expanded == !allOpen })
        tab("Inspiratie"); rule.waitForIdle()
        rule.onNodeWithTag("personen-alles").assertContentDescriptionEquals("Alles uitklappen").performClick(); rule.waitForIdle()
        assertEquals(db.persons.size, Ui.openPersons.size)
        rule.onNodeWithTag("personen-alles").assertContentDescriptionEquals("Alles inklappen").performClick(); rule.waitForIdle()
        assertTrue(Ui.openPersons.isEmpty())
    }

    @Test fun v58_persoonZoekbalk_terugEerstPaneelDanScherm_tekstBlijft() {
        show(); tab("Inspiratie"); rule.onNodeWithText("Charles Darwin").performClick(); rule.waitForIdle()
        personType("wand")
        rule.onNodeWithTag("persoon-resultaten").assertExists()
        back()
        rule.onNodeWithTag("persoon-resultaten").assertDoesNotExist()                           // paneel dicht
        rule.onNodeWithText("Charles Darwin").assertExists()                                    // scherm blijft
        assertEquals("wand", rule.onNodeWithTag("persoon-zoekveld").fetchSemanticsNode().config[androidx.compose.ui.semantics.SemanticsProperties.EditableText].text)
        shot("v58-persoon-zoekbalk")
    }


    /** 5.10: meerdere regels plakken in Habits: alles in één keer, met tijd en dagen, en Ongedaan maken draait alles terug. */
    @Test fun p510_plakken_habits_meerdereRegels_enOngedaan() {
        show(); tab("Habits")
        val invoer = rule.onNodeWithTag("habits-zoekveld")
        val before = db.habits.size
        invoer.performTextInput("Schaken 20:00\nTuinieren maandag t/m vrijdag\nPuzzelen"); invoer.performImeAction(); rule.waitForIdle()
        assertEquals(before + 3, db.habits.size)
        assertEquals(listOf("20:00"), db.habits.first { it.customName == "Schaken" }.times)
        assertEquals(setOf(1, 2, 3, 4, 5), db.habits.first { it.customName == "Tuinieren" }.days)
        // 5.13 (gelijk aan web, 19 dec): met een tijd of dagen meteen in Dag; zonder beide alleen in de bibliotheek
        assertTrue("Schaken in Dag", db.habits.first { it.customName == "Schaken" }.active); assertTrue("Tuinieren in Dag", db.habits.first { it.customName == "Tuinieren" }.active)
        assertFalse("Puzzelen niet", db.habits.first { it.customName == "Puzzelen" }.active)
        assertEquals("veld is leeg", "", invoer.fetchSemanticsNode().config[SemanticsProperties.EditableText].text)
        rule.onNodeWithText("3 gewoonten toegevoegd").assertExists()
        rule.onNodeWithText("Ongedaan maken").performClick(); rule.waitForIdle()
        assertEquals(before, db.habits.size)
    }

    /** 5.10: meerdere regels plakken in Personen: nieuwe personen bovenaan met hun gewoonten, het veld filtert dan niet. */
    @Test fun p510_plakken_personen_nieuwePersonenBovenaan() {
        show(); tab("Inspiratie")
        val n = db.persons.size
        rule.onNode(hasSetTextAction() and hasText("Zoek of voeg personen toe…")).performTextInput("Anna Test:\n- Rennen 07:00 daily\n\nBert Test\n- Schaken")
        rule.waitForIdle(); rule.onNodeWithText("Charles Darwin").assertExists()    // geen filter bij meer regels
        rule.onNodeWithTag("personen-zoekveld").performImeAction(); rule.waitForIdle()
        assertEquals(n + 2, db.persons.size)
        val top = db.sortedPersons().take(2).map { it.name("nl") }; assertEquals(listOf("Anna Test", "Bert Test"), top)
        assertEquals(listOf("07:00"), db.habit(db.persons.first { it.name("nl") == "Anna Test" }.habitIds[0])!!.times)
        rule.onNodeWithText("Toegevoegd: personen 2, gewoonten 2").assertExists()
    }

    /** 5.10: een getypte regel in Habits herkent tijd en dagen; een regel met een puntkomma wordt gesplitst. */
    @Test fun p510_habitsInvoer_eenRegelHerkentTijdEnDagen() {
        show(); tab("Habits")
        val invoer = rule.onNodeWithTag("habits-zoekveld")
        invoer.performTextInput("Schaken 20:00 Mon-Fri"); invoer.performImeAction(); rule.waitForIdle()
        val h = db.habits.first { it.customName == "Schaken" }; assertEquals(listOf("20:00"), h.times); assertEquals(setOf(1, 2, 3, 4, 5), h.days)
        invoer.performTextInput("Puzzelen; Tuinieren"); invoer.performImeAction(); rule.waitForIdle()
        assertNotNull(db.habits.firstOrNull { it.customName == "Puzzelen" }); assertNotNull(db.habits.firstOrNull { it.customName == "Tuinieren" })
        rule.onNodeWithText("2 gewoonten toegevoegd").assertExists()
    }

    /** 5.10 (briefing 7): categorie op pauze: de habits staan niet in Dag, bovenaan staat één regel, tikken opent Instellingen. */
    @Test fun p510_categoriePauze_regelInDag_tikOpentInstellingen() {
        val h = db.todayHabits(today).first { it.categoryId != null }; val cat = h.categoryId!!
        show(); rule.onNodeWithTag("pauze-regel").assertDoesNotExist()
        rule.runOnUiThread { db.pauseCat(cat, true); Ui.commit(app) }; rule.waitForIdle()
        rule.onNodeWithTag("pauze-regel").assertExists(); rule.onNodeWithText(h.name("nl")).assertDoesNotExist()
        rule.onNodeWithTag("pauze-regel").performClick(); rule.waitForIdle()
        rule.onAllNodesWithTag("map-gepauzeerd", useUnmergedTree = true).onFirst().assertExists()                 // 5.12: naar Habits, de gepauzeerde map
        rule.onAllNodesWithTag("map-pauze").filter(hasContentDescription("weer aanzetten", substring = true)).onFirst().performSemanticsAction(SemanticsActions.OnClick); rule.waitForIdle()
        assertTrue(db.folders.none { it.paused })
    }
    @Test fun p510_gedaan_todoStaatInGedaan_naamTikkenGeeftTerugNaarTaken() {
        val t = db.addTask("Bellen met oma", today)!!; AppStore.save()
        show(); rule.onNodeWithText("Bellen met oma").assertExists()
        rule.runOnUiThread { db.toggleTask(t.id, today); Ui.commit(app) }; rule.waitForIdle()
        assertTrue(today in db.tasks.first { it.id == t.id }.completions)
        // staat nu in Gedaan, onder de habits, niet meer bij Taken
        rule.onNodeWithText("Bellen met oma").assertExists()
        assertTrue(db.doneRank(today, doneKeyTask(t.id)) < Int.MAX_VALUE)
        rule.onNodeWithText("Bellen met oma").performClick(); rule.waitForIdle()
        rule.onNodeWithTag("todo-terug").assertExists().performClick(); rule.waitForIdle()
        val after = db.tasks.first { it.id == t.id }
        assertFalse(today in after.completions); assertEquals(today, after.day)
        assertTrue(db.tasksOn(today).any { it.id == t.id })
    }

    @Test fun p510_gedaan_laatstAfgevinktStaatBovenaan() {
        val hs = db.todayHabits(today).take(2); assertEquals(2, hs.size)
        rule.runOnUiThread { hs.forEach { db.toggleCheck(it.id, today) }; Ui.commit(app) }; rule.waitForIdle()
        val r0 = db.doneRank(today, doneKeyHabit(hs[0].id, hs[0].time)); val r1 = db.doneRank(today, doneKeyHabit(hs[1].id, hs[1].time))
        assertTrue(r1 < r0)       // de laatst afgevinkte heeft de laagste rang (bovenaan)
    }
    @Test fun p510_personenZoeken_treffersUitLijst_plusVoegtToeBovenaan_metAvatar() {
        show(); tab("Inspiratie")
        rule.onAllNodesWithTag("persoon-avatar", useUnmergedTree = true).assertCountEquals(db.persons.count { Avatars.fileFor(it.name(db.lang)) != null })
        rule.onNode(hasSetTextAction() and hasText("Zoek of voeg personen toe…")).performClick()
        rule.onNode(hasSetTextAction() and hasText("Zoek of voeg personen toe…")).performTextInput("newton"); rule.waitForIdle()
        rule.waitUntil(5_000) { rule.onAllNodesWithTag("rolmodel-plus-rm:Isaac Newton").fetchSemanticsNodes().isNotEmpty() }   // trage CI: wachten op de treffers
        rule.onNodeWithTag("rolmodel-treffers").assertExists()
        shot("p511-rolmodel-treffers")
        rule.onNodeWithTag("rolmodel-plus-rm:Isaac Newton").performClick(); rule.waitForIdle()
        assertEquals("Isaac Newton", db.persons.first().name("nl")); assertEquals("Natuurkundige, 1643–1727", db.persons.first().about("nl"))
        // 5.11: iedereen uit de lijst heeft een avatar, Newton ook
        assertEquals("isaac-newton.webp", Avatars.fileFor("Isaac Newton"))
        // een naam die al in je lijst staat: "al in je lijst", geen tweede (eerst terug naar boven: het zoekveld staat na de sprong onder de tabbalk)
        rule.runOnIdle { Ui.scroll?.dispatchRawDelta(-10000f) }; rule.waitForIdle()
        rule.onNode(hasSetTextAction() and hasText("Zoek of voeg personen toe…")).performClick()
        rule.onNode(hasSetTextAction() and hasText("Zoek of voeg personen toe…")).performTextInput("isaac newton"); rule.waitForIdle()
        rule.onAllNodesWithText("Toegevoegd").onFirst().assertExists(); rule.onNodeWithTag("rolmodel-toevoegen-rij").assertDoesNotExist()
        assertEquals(1, db.persons.count { it.name("nl") == "Isaac Newton" })
    }
    @Test fun p510_maand_percentageOverGeplandeDagen_enCellabels() {
        val h = db.habits.first { it.customName == "Wandelen" }
        db.toggleCheck(h.id, today); AppStore.save()
        show(); tab("Voortgang"); rule.waitForIdle()
        val first = LocalDate.now(Reminders.zone).withDayOfMonth(1); val upto = LocalDate.now(Reminders.zone).dayOfMonth
        val plan = (1..upto).count { db.scheduledOn(h, first.withDayOfMonth(it).toString()) }
        val want = formatPercent(1.0 / plan, I18n.locale(db.lang), "-")
        rule.onNode(hasContentDescription("Wandelen:", substring = true) and hasClickAction()).assert(hasContentDescription("1× afgevinkt · $want", substring = true))
        rule.onNode(hasContentDescription("Wandelen:", substring = true) and hasClickAction()).performClick(); rule.mainClock.advanceTimeBy(1000); rule.waitForIdle()
        rule.onNodeWithTag("maand-dag-$upto", useUnmergedTree = true).assert(hasContentDescription("afgevinkt", substring = true))
    }

    /** 31 dec (wens van Techpainter): ook een geplande habit staat pas in Voortgang als hij ooit is afgevinkt; "Tonen" laat hem alsnog zien. */
    @Test fun p510_maand_lege_habitsVerborgen_enTonen() {
        val h = db.habits.first { it.customName == "Wandelen" }; assertTrue(h.days.isNotEmpty())      // gepland, nog nooit afgevinkt: verborgen
        val mail = db.habits.first { it.customName == "Mail opruimen" }
        db.toggleCheck(mail.id, java.time.LocalDate.parse(today).minusMonths(1).toString()); AppStore.save()   // vorige maand afgevinkt: staat er wel
        show(); tab("Voortgang"); rule.waitForIdle()
        rule.onNode(hasContentDescription("Wandelen:", substring = true)).assertDoesNotExist()
        rule.onNode(hasContentDescription("Mail opruimen:", substring = true) and hasClickAction()).assertExists()
        rule.onNodeWithTag("maand-verborgen").assertExists(); rule.onNodeWithText("nog nooit afgevinkt", substring = true).assertExists()
        rule.onNodeWithTag("maand-tonen").performScrollTo().performClick(); rule.waitForIdle()
        rule.onNode(hasContentDescription("Wandelen:", substring = true) and hasClickAction()).assertExists()
    }

    @Test fun p510_maand_mapknoppen_filterenOpMap_enLegendaKlaptOpen() {
        val h = db.habits.first { it.customName == "Wandelen" }; val f = db.addFolder("Buiten")!!; db.setFolderColor(f.id, PASTELS.first()); db.setHabitFolder(h.id, f.id)
        db.toggleCheck(h.id, today); AppStore.save()
        show(); tab("Voortgang"); rule.waitForIdle()
        rule.onNodeWithTag("maand-legenda-paneel").assertDoesNotExist()
        rule.onNodeWithTag("maand-info").performClick(); rule.mainClock.advanceTimeBy(1000); rule.waitForIdle()
        rule.onNodeWithTag("maand-legenda-paneel").assertExists(); rule.onNodeWithText("Afgevinkt").assertExists()
        rule.onNodeWithTag("maand-map-${f.id}").assertDoesNotExist()                                          // 5.12 (gelijk aan web): geen mapknoppen meer
    }
    @Test fun p510_instellingen_kaartenInGroepenMetKopjes() {
        show(); tab("Instellingen"); rule.waitForIdle()
        for ((tag, title) in listOf("groep-taal" to "Taal", "groep-weergave" to "Weergave", "groep-dag" to "Dag", "groep-meldingen" to "Meldingen", "groep-agenda" to "Agenda", "groep-gegevens" to "Gegevensbeheer", "groep-herstellen" to "Herstellen")) {
            rule.onNodeWithTag(tag).performScrollTo().assertExists()
            rule.onNode(hasText(title) and hasAnyAncestor(hasTestTag(tag))).assertExists()
        }
        // 5.12: geen categorieën meer; de gegevenskaarten onder Gegevensbeheer, de agenda onder Dag
        rule.onNode(hasTestTag("categorieen"), useUnmergedTree = true).assertDoesNotExist()
        rule.onNode(hasTestTag("agenda-kaart") and hasAnyAncestor(hasTestTag("groep-agenda")), useUnmergedTree = true).assertExists()     // 22 dec: eigen groep Agenda
        rule.onNode(hasTestTag("exporteren") and hasAnyAncestor(hasTestTag("groep-gegevens")), useUnmergedTree = true).assertExists()
    }
    /**
     * 31 dec (Techpainter): de theatermaskers in de bovenbalk wisselen tussen Mezelf en de persoon. Nog nooit iemand gekozen: geen maskers.
     * Uitzetten bij de persoon in Inspiratie haalt de maskers weg. De balk met avatar en Leef als staat er alleen als het aan staat.
     */
    @Test fun p510_leefVandaagAls_maskersWisselen_balkAlleenAlsAan() {
        val kant = db.persons.first { it.key == "kant" }
        show(); rule.onNodeWithTag("leef-als-zone").assertExists(); rule.onNodeWithTag("maskers").assertDoesNotExist()   // nog nooit een persoon actief
        tab("Inspiratie"); rule.onNodeWithText("Immanuel Kant").performClick(); rule.waitForIdle()
        rule.onNodeWithTag("leef-als").performScrollTo().performClick(); rule.waitForIdle()
        assertEquals(kant.id, db.overridePerson(today)?.id)
        rule.onNodeWithTag("maskers").assertExists()                                                            // ook in andere tabbladen
        tab("Dag"); rule.mainClock.advanceTimeBy(1500); rule.waitForIdle()
        rule.onNodeWithTag("leef-als-balk").assertExists(); rule.onNodeWithText("Leef als").assertExists()
        rule.onNodeWithTag("maskers").assertContentDescriptionEquals("Je leeft vandaag als Immanuel Kant")
        rule.onNodeWithTag("mezelf").assertDoesNotExist(); rule.onNodeWithTag("leef-als-terug").assertDoesNotExist()   // de oude knoppen zijn weg
        shot("p511-dag-leef-als-avatar")
        rule.onNodeWithTag("maskers").performClick(); repeat(15) { rule.mainClock.advanceTimeBy(100) }; rule.waitForIdle()
        assertNull(db.overridePerson(today)); rule.onNodeWithTag("leef-als-balk").assertDoesNotExist()
        rule.onNodeWithTag("maskers").assertExists().assertContentDescriptionEquals("Leef vandaag als Immanuel Kant staat uit")
        shot("p531-dag-maskers-uit")
        rule.onNodeWithTag("maskers").performClick(); rule.mainClock.advanceTimeBy(1500); rule.waitForIdle()
        assertEquals(kant.id, db.overridePerson(today)?.id); rule.onNodeWithTag("leef-als-balk").assertExists()
        // in een ander tabblad: wisselen met een korte melding
        tab("Habits"); rule.onNodeWithTag("maskers").performClick(); rule.waitForIdle()
        assertNull(db.overridePerson(today)); assertEquals(trl("nl", "ov_toast_off"), Ui.fb)
        rule.onNodeWithTag("maskers").performClick(); rule.waitForIdle(); assertEquals(kant.id, db.overridePerson(today)?.id)
        // morgen bekijken: Leef als geldt alleen voor vandaag
        tab("Dag"); rule.runOnIdle { Ui.day = java.time.LocalDate.parse(today).plusDays(1).toString() }; rule.waitForIdle()
        rule.onNodeWithTag("maskers").performClick(); rule.waitForIdle()
        assertEquals(trl("nl", "ov_today_only"), Ui.fb); assertEquals(kant.id, db.overridePerson(today)?.id)
        rule.runOnIdle { Ui.day = null }; rule.waitForIdle()
        // uitzetten bij de persoon haalt de maskers weg
        tab("Inspiratie"); rule.onNodeWithTag("leef-als").performScrollTo().performClick(); rule.waitForIdle()
        assertNull(db.overridePerson(today)); assertNull(db.lastPerson())
        rule.onNodeWithTag("maskers").assertDoesNotExist()
        tab("Dag"); rule.mainClock.advanceTimeBy(1500); rule.waitForIdle(); rule.onNodeWithTag("maskers").assertDoesNotExist()
    }

    /** 22 dec (wens van Techpainter): een persoon openen (de vorige gaat dicht) houdt "Leef als" van die persoon in beeld. */
    @Test fun persoonOpenen_leefAlsBlijftInBeeld() {
        show(); tab("Inspiratie")
        rule.onAllNodesWithTag("persoon-kop")[0].performClick(); rule.waitForIdle()
        rule.runOnIdle { Ui.scroll?.dispatchRawDelta(500f) }; rule.waitForIdle()
        val heads = rule.onAllNodesWithTag("persoon-kop")
        val i = (1 until heads.fetchSemanticsNodes().size).first { heads[it].fetchSemanticsNode().boundsInRoot.top > Sticky.searchBottom + 40f }
        heads[i].performClick(); rule.waitForIdle(); rule.mainClock.advanceTimeBy(1000); rule.waitForIdle()
        val top = heads[i].fetchSemanticsNode().boundsInRoot.top
        assertTrue("kop onder de zoekrij ($top, zoekrij ${Sticky.searchBottom})", top >= Sticky.searchBottom - 1f)
    }

    /** 31 dec (Techpainter): het zoekveld in Habits blijft op zijn plek als je het aantikt om te typen. */
    @Test fun habitsZoekveld_schuiftNietOmhoogBijAantikken() {
        show(); tab("Habits")
        val voor = rule.onNodeWithTag("habits-zoekveld").fetchSemanticsNode().boundsInRoot.top
        rule.onNodeWithTag("habits-zoekveld").performClick(); rule.mainClock.advanceTimeBy(1000); rule.waitForIdle()
        assertEquals(voor, rule.onNodeWithTag("habits-zoekveld").fetchSemanticsNode().boundsInRoot.top, 1f)
    }

    /** 31 dec (Techpainter): uitvinken tot er geen enkele afvinking meer is = meteen bij de verborgen habits; na een reset staat er niets meer. */
    @Test fun maand_uitvinkenTotNul_gaatNaarVerborgen_enResetLeeg() {
        val h = db.habits.first { it.customName == "Wandelen" }; db.toggleCheck(h.id, today); AppStore.save()
        show(); tab("Voortgang"); rule.waitForIdle()
        val row = rule.onNode(hasContentDescription("Wandelen:", substring = true) and hasClickAction())
        row.assertExists().performClick(); rule.mainClock.advanceTimeBy(1000); rule.waitForIdle()
        rule.onNodeWithTag("maand-dag-${LocalDate.now(Reminders.zone).dayOfMonth}", useUnmergedTree = true).performClick(); rule.waitForIdle()
        assertTrue(db.everTicked().isEmpty())
        rule.onNode(hasContentDescription("Wandelen:", substring = true) and hasClickAction()).assertDoesNotExist()
        rule.onNodeWithTag("maand-verborgen").assertExists()
        rule.runOnIdle { AppStore.resetAll(); Ui.commit(app) }; rule.waitForIdle()
        assertTrue(rule.onAllNodes(hasContentDescription(":", substring = true) and hasClickAction() and hasStateDescriptionAny()).fetchSemanticsNodes().isEmpty())
    }
    private fun hasStateDescriptionAny() = SemanticsMatcher("ingeklapt of uitgeklapt") { it.config.getOrNull(SemanticsProperties.StateDescription) in setOf("ingeklapt", "uitgeklapt") }

    /** 31 dec (wens van Techpainter, variant B): niets in het overzicht = één kaart; "habits tonen" zet ze onder "Nog nooit afgevinkt". */
    @Test fun maandB_legeKaart_tonen_enVerbergen() {
        db.settings.theme = "dark"; AppStore.save()
        show(); tab("Voortgang"); rule.waitForIdle()
        rule.onNodeWithText("Nog niets afgevinkt").assertExists(); rule.onNodeWithText("Vink een habit af in Dag, dan staat hij hier.").assertExists()
        rule.onNodeWithText("Geen habit gevonden", substring = true).assertDoesNotExist()
        rule.onNodeWithText("keer afgevinkt tot nu toe", substring = true).assertDoesNotExist(); rule.onNodeWithTag("maand-info").assertDoesNotExist()
        shot("b1-maand-leeg")
        rule.onNodeWithTag("maand-tonen").performClick(); rule.mainClock.advanceTimeBy(1000); rule.waitForIdle()
        rule.onNodeWithText("Nog niets afgevinkt").assertDoesNotExist(); rule.onNodeWithTag("maand-nooit").assertExists()
        rule.onNodeWithTag("maand-info").assertExists()
        shot("b3-maand-leeg-getoond")
        rule.onNodeWithText("Verbergen").performScrollTo().performClick(); rule.mainClock.advanceTimeBy(1000); rule.waitForIdle()
        rule.onNodeWithText("Nog niets afgevinkt").assertExists(); rule.onNodeWithTag("maand-nooit").assertDoesNotExist()
    }

    @Test fun maandB_metHabits_regelOnderaan_enKopjeNaTonen() {
        db.settings.theme = "dark"
        listOf("Wandelen", "Water drinken").forEach { n -> db.toggleCheck(db.habits.first { it.customName == n }.id, today) }; AppStore.save()
        show(); tab("Voortgang"); rule.waitForIdle()
        rule.onNodeWithText("Nog niets afgevinkt").assertDoesNotExist()
        rule.onNodeWithText("habits nog nooit afgevinkt", substring = true).assertExists(); shot("b4-maand-met-habits")
        rule.onNodeWithTag("maand-tonen").performScrollTo().performClick(); rule.mainClock.advanceTimeBy(1000); rule.waitForIdle()
        rule.onNodeWithText("Nog nooit afgevinkt").assertExists(); rule.onNodeWithText("habits nog nooit afgevinkt", substring = true).assertDoesNotExist()
        shot("b5-maand-na-tonen")
        // afvinken onder het kopje: hij gaat naar je andere habits
        val mail = db.habits.first { it.customName == "Mail opruimen" }
        rule.runOnIdle { db.toggleCheck(mail.id, today); Ui.commit(app) }; rule.mainClock.advanceTimeBy(1000); rule.waitForIdle()
        assertTrue(mail.id in db.everTicked()); rule.onNodeWithText("Nog nooit afgevinkt").assertExists()
    }

    /** 31 dec (Techpainter): uitvinken in Voortgang en daarna de app resetten: geen habit meer onder "Nog nooit afgevinkt". */
    @Test fun maand_uitvinkenDanReset_geenHabitOnderNooitAfgevinkt() {
        val lief = db.habits.first { it.key == "s11" }; db.toggleCheck(lief.id, today); AppStore.save()
        show(); tab("Voortgang"); rule.waitForIdle()
        rule.onNode(hasContentDescription("Stuur iemand een lief bericht:", substring = true) and hasClickAction()).performClick(); rule.mainClock.advanceTimeBy(1000); rule.waitForIdle()
        rule.onNodeWithTag("maand-dag-${LocalDate.now(Reminders.zone).dayOfMonth}", useUnmergedTree = true).performClick(); rule.waitForIdle()
        assertFalse(lief.id in db.everTicked())
        rule.onNodeWithTag("maand-tonen").performScrollTo().performClick(); rule.mainClock.advanceTimeBy(1000); rule.waitForIdle()
        rule.onNodeWithTag("maand-nooit").assertExists()
        rule.runOnIdle { AppStore.resetAll(); Ui.commit(app) }; rule.mainClock.advanceTimeBy(1000); rule.waitForIdle()
        assertNotNull(AppStore.db.habit(lief.id))                                                       // dezelfde standaardhabit bestaat weer
        rule.onNode(hasContentDescription("Stuur iemand een lief bericht:", substring = true) and hasClickAction()).assertDoesNotExist()
        rule.onNodeWithTag("maand-nooit").assertDoesNotExist()
    }
}
