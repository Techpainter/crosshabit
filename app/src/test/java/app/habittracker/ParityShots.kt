package app.habittracker

import android.app.Application
import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeRight
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.time.LocalDate

/** Schermen met dezelfde gegevens als de webschermafbeeldingen (390 × 844, Engels, 13:00), om naast elkaar te leggen. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w390dp-h844dp-xhdpi")
class ParityShots {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    private val app: Application get() = ApplicationProvider.getApplicationContext()
    private val out = File(System.getProperty("user.dir"), "build/parity").apply { mkdirs() }
    private val db get() = AppStore.dbRaw

    @Before fun setUp() {
        PersonBar.active = null; Ui.open.clear(); Ui.openPersons.clear(); Ui.overlay = null; Ui.day = null; Ui.taskEdit = null; Ui.fb = ""
        app.getSharedPreferences("habit-tracker", 0).edit().clear().commit(); app.getSharedPreferences("device-ui", 0).edit().clear().commit()
        AppStore.resetForTests(app); db.setLang("en"); Feedback.init(app)
        Backdrop.choice = null; Agenda.icsSource = null; TestClock.minute = 13 * 60
        val folder = { k: String -> db.folders.firstOrNull { it.key == k }?.id }
        val all = (1..7).toSet()
        val own = listOf(Triple("Take a warm bath", "🛁", "09:00"), Triple("Write in your journal", "📓", "11:30"), Triple("Go for a walk", "🚶", "15:00"),
            Triple("Do a calm yoga session", "🧘", null), Triple("Lie under your infrared blanket", "♨️", null), Triple("Read a book", "📚", null))
        val ids = own.map { (n, ic, t) -> db.createHabit(n, t, all, null).also { it.icon = ic; it.folderId = folder("rest") ?: it.folderId; db.setActive(it.id, true) }.id }
        val start = LocalDate.now(Reminders.zone).minusDays(18)
        for (d in 0 until 18) ids.forEachIndexed { i, id -> if (((d + 1) * 7 + i * 5) % 10 < 6) db.toggleCheck(id, start.plusDays(d.toLong()).toString()) }
        db.addTask("Call the dentist", today()); db.addTask("Buy a birthday card", today())
        AppStore.save()
    }
    private fun shot(name: String) {
        rule.waitForIdle()
        val v = rule.activity.window.decorView
        val bmp = Bitmap.createBitmap(v.width, v.height, Bitmap.Config.ARGB_8888); v.draw(android.graphics.Canvas(bmp))
        File(out, "$name.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }
    private fun show() = rule.setContent { AppTheme { HabitApp() } }
    private fun tab(name: String) { rule.onAllNodes(androidx.compose.ui.test.hasContentDescription(name) and androidx.compose.ui.test.SemanticsMatcher.expectValue(androidx.compose.ui.semantics.SemanticsProperties.Role, androidx.compose.ui.semantics.Role.Tab)).onFirst().performClick(); rule.waitForIdle() }

    @Test fun schermen() {
        show(); shot("day-light")
        tab("Habits"); shot("habits-light")
        // een map open met de habitkaarten, en de eerste kaart open
        rule.onAllNodes(androidx.compose.ui.test.hasTestTag("map-kop") and androidx.compose.ui.test.hasText("Kindness", substring = true)).onFirst().performClick(); rule.waitForIdle()
        shot("habits2-light")
        rule.onAllNodesWithTag("hc-name").onFirst().performClick(); rule.waitForIdle(); shot("habits3-light")
        rule.onAllNodesWithTag("habit-bewerk").onFirst().performClick(); rule.waitForIdle(); shot("edit-light")
        rule.runOnIdle { Ui.overlay = null }; rule.waitForIdle()
        rule.onAllNodesWithTag("hc-name").onFirst().performClick()
        rule.onAllNodes(androidx.compose.ui.test.hasTestTag("map-kop") and androidx.compose.ui.test.hasText("Kindness", substring = true)).onFirst().performClick(); rule.waitForIdle()
        tab("Inspiration"); shot("insp-light")
        darwin(true); shot("insp2-light")
        // Leef als Darwin: kaart in Inspiratie en daarna Dag
        rule.onAllNodesWithTag("leef-als").onFirst().performScrollTo().performClick(); rule.waitForIdle(); rule.mainClock.advanceTimeBy(1500); shot("liveas-insp")
        tab("Day"); rule.mainClock.advanceTimeBy(1500); shot("liveas-day")
        tab("Inspiration"); rule.onAllNodesWithTag("leef-als").onFirst().performScrollTo().performClick(); rule.waitForIdle(); rule.mainClock.advanceTimeBy(1500)
        darwin(false)
        tab("Progress"); shot("prog-light")
        rule.runOnIdle { db.settings.theme = "dark"; Ui.commit(app) }
        tab("Day"); shot("day-dark")
        tab("Inspiration"); shot("insp-dark"); tab("Progress"); shot("prog-dark"); tab("Habits"); shot("habits-dark")
        rule.onAllNodesWithContentDescription("Settings").onFirst().performClick(); rule.waitForIdle(); shot("set-dark")
        rule.runOnIdle { db.settings.theme = "light"; Ui.commit(app) }; rule.waitForIdle(); shot("set-light")
        for (g in listOf("taal", "weergave", "dag", "meldingen", "agenda", "achtergrond", "gegevens", "herstellen")) {
            rule.runOnIdle { SettingsGroups.open = "groep-$g" }; rule.waitForIdle(); rule.mainClock.advanceTimeBy(800)
            rule.runOnIdle { Ui.scroll?.let { kotlinx.coroutines.runBlocking { it.scrollTo(0) } } }
            rule.onNodeWithTag("groep-$g").performScrollTo(); rule.waitForIdle(); shot("grp-$g")
            rule.runOnIdle { Ui.scroll?.let { kotlinx.coroutines.runBlocking { it.scrollTo(0) } } }
        }
        rule.runOnIdle { SettingsGroups.open = null }
        rule.runOnIdle { db.settings.theme = "dark"; Ui.commit(app) }; tab("Day")
        // een to-do met een tijd en Ongepland ingeklapt
        rule.runOnIdle { db.settings.theme = "light"; db.setTaskTime(db.activeTasks().first().id, "14:00"); db.settings.untimedOpen = false; Ui.commit(app) }
        rule.waitForIdle(); shot("day2-light")
        // afspraken: tijd en chip op dezelfde plek als bij de habits
        val d = today().replace("-", "")
        Agenda.icsSource = { listOf("BEGIN:VCALENDAR", "BEGIN:VEVENT", "UID:a1", "SUMMARY:Overleg met Sanne", "DTSTART:${d}T140000", "DTEND:${d}T143000", "END:VEVENT",
            "BEGIN:VEVENT", "UID:a2", "SUMMARY:Verjaardag oma", "DTSTART;VALUE=DATE:$d", "END:VEVENT", "END:VCALENDAR").joinToString("\r\n") }
        rule.runOnIdle { Agenda.version++; db.settings.dayFont = "hand"; Ui.commit(app) }; rule.waitForIdle(); shot("agenda-light")
        // filter: menu en een gekozen map als chip
        rule.runOnIdle { db.settings.dayFont = "standard"; Agenda.icsSource = null; Agenda.version++; Ui.commit(app) }
        rule.onAllNodesWithContentDescription("Filter").onFirst().performClick(); rule.waitForIdle(); shot("filter-menu")
        rule.runOnIdle { Ui.hf = HabitFilter(folders = listOf(db.folders.first { it.key == "rest" }.id)); MenuDebug.dismiss?.invoke() }; rule.waitForIdle(); shot("filter-chip")
        for (t in listOf("09:00", "14:00", "14:00", "15:00", "Cal")) rule.onAllNodesWithText(t, useUnmergedTree = true).fetchSemanticsNodes().forEach {
            println("POS $t ${it.boundsInRoot.left / rule.density.density} ${it.boundsInRoot.right / rule.density.density}") }
    }

    /** 31 dec: Darwin open- of dichtklappen (hij staat niet meer bovenaan sinds de lijst op achternaam staat). */
    private fun darwin(open: Boolean) { rule.runOnIdle { Ui.setPersonOpen(db.persons.first { it.key == "darwin" }.id, open) }; rule.waitForIdle() }

    /** Instellingen: elke groep open op een heel hoog scherm, zodat de hele groep in één beeld staat. */
    @Test @Config(qualifiers = "w390dp-h2000dp-xhdpi") fun instellingenGroepen() {
        show(); rule.onAllNodesWithContentDescription("Settings").onFirst().performClick(); rule.waitForIdle()
        for (g in listOf("meldingen", "agenda", "dag", "achtergrond")) {
            rule.runOnIdle { SettingsGroups.open = "groep-$g" }; rule.waitForIdle(); rule.mainClock.advanceTimeBy(800); shot("grpx-$g")
        }
        // met een foto: Leef als Darwin, kaarten 30 % doorzichtig
        rule.runOnIdle { SettingsGroups.open = null; db.settings.bgCards = 30; Ui.commit(app) }
        tab("Inspiration"); darwin(true)
        rule.onAllNodesWithTag("leef-als").onFirst().performScrollTo().performClick(); rule.waitForIdle(); rule.mainClock.advanceTimeBy(3000)
        rule.onAllNodesWithContentDescription("Settings").onFirst().performClick(); rule.waitForIdle()
        rule.runOnIdle { SettingsGroups.open = "groep-achtergrond" }; rule.waitForIdle(); rule.mainClock.advanceTimeBy(3000); shot("grpx-achtergrond-foto")
    }

    /** Lijst van Techpainter (22 dec): citaat, zoeken in Habits en Inspiratie, Dag met een afspraak voor de hele dag. */
    @Test fun lijst22() {
        show(); rule.onAllNodesWithContentDescription("Quotes").onFirst().performClick(); rule.waitForIdle(); rule.mainClock.advanceTimeBy(1000); shot("l-quote")
        rule.onAllNodesWithContentDescription("Quotes").onFirst().performClick(); rule.waitForIdle()
        tab("Habits"); rule.onAllNodes(androidx.compose.ui.test.hasSetTextAction(), useUnmergedTree = false).onFirst().performTextInput("walk"); rule.waitForIdle(); rule.mainClock.advanceTimeBy(800); shot("l-habzoek")
        rule.onAllNodes(androidx.compose.ui.test.hasSetTextAction(), useUnmergedTree = false).onFirst().performTextClearance()
        tab("Inspiration"); rule.onNodeWithTag("personen-zoekveld").performTextInput("ein"); rule.waitForIdle(); rule.mainClock.advanceTimeBy(800); shot("l-perszoek")
    }



    @Test fun gescrold() {
        show(); tab("Inspiration"); rule.runOnIdle { Ui.scroll?.dispatchRawDelta(900f) }; rule.waitForIdle(); rule.mainClock.advanceTimeBy(500); shot("stk")
    }

    /** Tabnamen leesbaar met een foto op 100 % (licht en donker), bovenaan en gescrold. */
    @Test fun fotoTabs() {
        val darwin = db.persons.first { it.key == "darwin" }
        db.settings.bgImage = 100; db.startOverride(darwin.id, today()); AppStore.save()
        for (t in listOf("light", "dark")) {
            db.settings.theme = t; AppStore.save()
            if (t == "light") show() else rule.runOnIdle { Ui.commit(app) }
            rule.waitUntil(5000) { rule.onAllNodesWithTag("achtergrond", useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty() }
            rule.mainClock.advanceTimeBy(3000); shot("foto-$t")
            tab("Habits"); rule.runOnIdle { Ui.scroll?.dispatchRawDelta(700f) }; rule.waitForIdle(); rule.mainClock.advanceTimeBy(500); shot("foto-$t-scroll")
            rule.runOnIdle { Ui.scroll?.dispatchRawDelta(-5000f) }; tab("Day")
        }
    }

    /** 22 dec: glas bovenin en doorzichtige kaarten met de foto wazig erachter (licht en donker). */
    @Test fun glas() {
        val darwin = db.persons.first { it.key == "darwin" }
        db.settings.bgImage = 100; db.settings.bgCards = 40; db.startOverride(darwin.id, today()); AppStore.save()
        for (t in listOf("light", "dark")) {
            db.settings.theme = t; AppStore.save()
            if (t == "light") show() else rule.runOnIdle { Ui.commit(app) }
            rule.waitUntil(5000) { rule.onAllNodesWithTag("achtergrond", useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty() }
            rule.waitUntil(5000) { Frost.img != null }
            rule.mainClock.advanceTimeBy(3000); shot("glas-$t")
            rule.runOnIdle { Ui.scroll?.dispatchRawDelta(500f) }; rule.waitForIdle(); rule.mainClock.advanceTimeBy(500); shot("glas-$t-dag-scroll")
            rule.runOnIdle { Ui.scroll?.dispatchRawDelta(-5000f) }
            tab("Habits"); rule.mainClock.advanceTimeBy(500); shot("glas-$t-hab"); rule.runOnIdle { Ui.scroll?.dispatchRawDelta(700f) }; rule.waitForIdle(); rule.mainClock.advanceTimeBy(500); shot("glas-$t-scroll")
            rule.runOnIdle { Ui.scroll?.dispatchRawDelta(-5000f) }; tab("Day")
        }
    }

    /** Diagnose: posities van alle regels per frame tijdens afvinken. */
    @Test fun afvinkSprong() {
        show(); rule.waitForIdle(); rule.mainClock.advanceTimeBy(2000)
        val names = listOf("Take a warm bath", "Write in your journal", "Go for a walk", "Do a calm yoga session", "Lie under your infrared blanket", "Read a book", "Call the dentist", "Buy a birthday card", "Work in undisturbed blocks with full attention", "Take a walk along a familiar route", "Rest in the afternoon", "Play a game with someone in the evening")
        fun tops(): Map<String, Float> = names.mapNotNull { n -> rule.onAllNodesWithText(n, substring = true).fetchSemanticsNodes().firstOrNull()?.let { n to it.boundsInRoot.top } }.toMap()
        val out = StringBuilder()
        for (target in listOf(0, 1, 0, 0)) {
            val boxes = rule.onAllNodes(androidx.compose.ui.test.SemanticsMatcher.expectValue(androidx.compose.ui.semantics.SemanticsProperties.Role, androidx.compose.ui.semantics.Role.Checkbox))
            val nodes = boxes.fetchSemanticsNodes(); if (nodes.size <= target) break
            out.append("--- tik op checkbox $target (van ${nodes.size})\n")
            rule.mainClock.autoAdvance = false
            boxes[target].performClick()
            var prev = tops()
            for (f in 0 until 120) {
                rule.mainClock.advanceTimeBy(16); val now = tops()
                for ((k, v) in now) { val o = prev[k] ?: continue; if (kotlin.math.abs(v - o) > 12f) out.append("f$f ${k.take(22)}: $o -> $v\n") }
                prev = now
            }
            rule.mainClock.autoAdvance = true; rule.waitForIdle()
        }
        File(out.toString().let { File(System.getProperty("user.dir"), "build/parity/sprong.txt").also { f -> f.writeText(it) } }.path)
    }

    /** 22 dec: mockup van de wijzigingen (licht met foto): quote open terwijl gescrold, personen gescrold, zoektreffers. */
    @Test fun mockup() {
        val darwin = db.persons.first { it.key == "darwin" }
        db.settings.bgImage = 100; db.settings.bgCards = 40; db.startOverride(darwin.id, today()); db.settings.theme = "light"; AppStore.save()
        show()
        rule.waitUntil(5000) { Frost.img != null }
        rule.mainClock.advanceTimeBy(3000)
        tab("Habits"); rule.runOnIdle { Ui.scroll?.dispatchRawDelta(700f) }; rule.waitForIdle()
        rule.runOnIdle { db.settings.quotes = true; Ui.commit(app) }; rule.waitForIdle(); rule.mainClock.advanceTimeBy(800); shot("m-quote")
        rule.runOnIdle { db.settings.quotes = false; Ui.commit(app) }; rule.waitForIdle(); rule.mainClock.advanceTimeBy(800)
        rule.runOnIdle { Ui.scroll?.dispatchRawDelta(-5000f) }; rule.waitForIdle()
        rule.onAllNodes(androidx.compose.ui.test.hasSetTextAction(), useUnmergedTree = false).onFirst().performTextInput("walk"); rule.waitForIdle(); rule.mainClock.advanceTimeBy(800); shot("m-zoek")
        rule.onAllNodes(androidx.compose.ui.test.hasSetTextAction(), useUnmergedTree = false).onFirst().performTextClearance(); rule.waitForIdle()
        tab("Inspiration"); rule.waitForIdle()
        rule.onAllNodesWithTag("persoon-kop")[1].performClick(); rule.waitForIdle(); rule.mainClock.advanceTimeBy(1000)
        rule.runOnIdle { Ui.scroll?.dispatchRawDelta(250f) }; rule.waitForIdle(); rule.mainClock.advanceTimeBy(500); shot("m-pers")
    }

    /** 22 dec: bovenkant direct na (her)starten, gescrold op Inspiratie. */
    @Test fun opstart() {
        val t = androidx.compose.ui.test.junit4.StateRestorationTester(rule)
        t.setContent { AppTheme { HabitApp() } }
        rule.waitForIdle(); shot("start-0")
        tab("Inspiration"); rule.runOnIdle { Ui.scroll?.dispatchRawDelta(600f) }; rule.waitForIdle(); rule.mainClock.advanceTimeBy(500); shot("start-1")
        t.emulateSavedInstanceStateRestore(); rule.waitForIdle(); shot("start-2")
        val n = rule.onAllNodesWithText("Today").fetchSemanticsNodes().map { it.boundsInRoot }
        File(System.getProperty("user.dir"), "build/parity/dbg.txt").writeText("today=$n scroll=${Ui.scroll?.value} headH=${Sticky.headH} tabH=${Sticky.tabH} tabTop=${Sticky.tabTop} vp=${Ui.viewport} content=${Ui.content?.isAttached}")
        rule.mainClock.advanceTimeBy(500); rule.waitForIdle(); shot("start-3")
    }

    /** 22 dec: zoeken terwijl je gescrold bent: de treffers liggen niet over de personen. */
    @Test fun zoekInFlow() {
        val darwin = db.persons.first { it.key == "darwin" }
        db.settings.bgImage = 100; db.settings.bgCards = 40; db.startOverride(darwin.id, today()); AppStore.save()
        show(); rule.waitUntil(5000) { Frost.img != null }
        tab("Inspiration"); rule.runOnIdle { Ui.scroll?.dispatchRawDelta(900f) }; rule.waitForIdle(); rule.mainClock.advanceTimeBy(500); shot("z-0")
        rule.onNodeWithTag("personen-zoekveld").performTextInput("ein"); rule.waitForIdle(); rule.mainClock.advanceTimeBy(1500); rule.waitForIdle(); shot("z-1")
        rule.onAllNodesWithTag("persoon-kop")[0].performClick(); rule.waitForIdle(); rule.mainClock.advanceTimeBy(1500); shot("z-2")
    }

    /** 22 dec: Dag stap voor stap omhoog vegen (licht, foto). */
    @Test fun dagVegen() {
        val darwin = db.persons.first { it.key == "darwin" }
        db.settings.bgImage = 100; db.settings.bgCards = 40; db.startOverride(darwin.id, today()); db.settings.theme = "light"; AppStore.save()
        show(); rule.waitUntil(5000) { Frost.img != null }; rule.mainClock.advanceTimeBy(3000)
        for (k in 0 until 8) { shot("veeg-$k"); rule.runOnIdle { Ui.scroll?.dispatchRawDelta(140f) }; rule.waitForIdle(); rule.mainClock.advanceTimeBy(300) }
    }

    /** 22 dec: afvinken halverwege het wegzakken (foto). */
    @Test fun wegzakken() {
        val darwin = db.persons.first { it.key == "darwin" }
        db.settings.bgImage = 100; db.settings.bgCards = 40; AppStore.save()
        show(); rule.waitUntil(5000) { Frost.img != null || true }; rule.mainClock.advanceTimeBy(3000)
        val boxes = rule.onAllNodes(androidx.compose.ui.test.SemanticsMatcher.expectValue(androidx.compose.ui.semantics.SemanticsProperties.Role, androidx.compose.ui.semantics.Role.Checkbox))
        rule.mainClock.autoAdvance = false
        boxes[3].performClick()
        for ((k, t) in listOf(700L, 120L, 120L, 100L).withIndex()) { rule.mainClock.advanceTimeBy(t); shot("zak-$k") }
        rule.mainClock.autoAdvance = true
    }

    /** 22 dec: kaarten bij 100 % transparantie. */
    @Test fun transparant100() {
        val darwin = db.persons.first { it.key == "darwin" }
        db.settings.bgImage = 100; db.settings.bgCards = 100; db.startOverride(darwin.id, today()); db.settings.theme = "light"; AppStore.save()
        show(); rule.waitUntil(5000) { Frost.img != null }; rule.mainClock.advanceTimeBy(3000); shot("t100-dag")
        rule.runOnIdle { Ui.scroll?.dispatchRawDelta(400f) }; rule.waitForIdle(); rule.mainClock.advanceTimeBy(500); shot("t100-dag2")
        tab("Habits"); rule.mainClock.advanceTimeBy(800); shot("t100-hab")
        tab("Inspiration"); rule.onAllNodesWithTag("persoon-kop")[0].performClick(); rule.waitForIdle(); rule.mainClock.advanceTimeBy(1000); shot("t100-pers")
        tab("Progress"); rule.mainClock.advanceTimeBy(800); shot("t100-mon")
    }

    /** 30 dec: teksten op een donkere foto (licht thema, kaarten helemaal doorzichtig of half). */
    @Test fun donkerFoto() = fotoTekst("franklin", 3, "light", 100)
    @Test fun donkerFotoHalf() = fotoTekst("franklin", 3, "light", 40)
    @Test fun lichteFotoDonker() = fotoTekst("dali", 2, "dark", 100)
    @Test fun lichteFotoDonkerHalf() = fotoTekst("dali", 2, "dark", 40)
    private fun fotoTekst(who: String, idx: Int, theme: String, cards: Int) {
        val fr = db.persons.first { it.key == who }
        db.settings.bgImage = 100; db.settings.bgCards = cards; db.startOverride(fr.id, today()); db.settings.theme = theme
        db.addTask("Bellen", today(), null)
        val first = db.habits.first { db.inAgenda(it, today()) }; db.toggleCheck(first.id, today()); db.toggleCheck(first.id, LocalDate.now().minusDays(1).toString())
        AppStore.save()
        Backdrop.choice = Backdrop.makeChoice(who, idx, System.currentTimeMillis(), true)
        show(); rule.waitUntil(5000) { Frost.img != null }; rule.mainClock.advanceTimeBy(3000); shot("donker$theme$cards-dag")
        rule.runOnIdle { Ui.scroll?.dispatchRawDelta(500f) }; rule.waitForIdle(); rule.mainClock.advanceTimeBy(500); shot("donker$theme$cards-dag2")
        tab("Habits"); rule.mainClock.advanceTimeBy(800); shot("donker$theme$cards-hab")
        tab("Progress"); rule.mainClock.advanceTimeBy(800); shot("donker$theme$cards-mon")
        rule.runOnIdle { Ui.scroll?.dispatchRawDelta(3000f) }; rule.waitForIdle(); rule.mainClock.advanceTimeBy(500); shot("donker$theme$cards-mon2")
    }

    /** 30 dec: ronde met kaarten op 55 %, het glas onder de tabs, een opengeklapte persoon, Persoon bewerken en Instellingen. */
    @Test fun ronde30() {
        db.setLang("nl"); TopPin.reset()
        val fr = db.persons.first { it.key == "franklin" }
        db.settings.bgImage = 100; db.settings.bgCards = 55; db.startOverride(fr.id, today()); db.settings.theme = "light"; AppStore.save()
        Backdrop.choice = Backdrop.makeChoice("franklin", 3, System.currentTimeMillis(), true)
        show(); rule.waitUntil(5000) { Frost.img != null }; rule.mainClock.advanceTimeBy(3000); shot("r30-dag55")
        rule.runOnIdle { Ui.scroll?.dispatchRawDelta(500f) }; rule.waitForIdle(); rule.mainClock.advanceTimeBy(500); shot("r30-dag55-gescrold")
        rule.runOnIdle { db.endOverride(true); db.settings.bgImage = 0; Backdrop.choice = null; AppStore.save(); Ui.commit(app) }; rule.waitForIdle()
        rule.runOnIdle { Ui.scroll?.dispatchRawDelta(-9999f) }
        tab("Inspiratie"); rule.waitForIdle()
        rule.onAllNodesWithTag("persoon-kop")[0].performClick(); rule.waitForIdle(); rule.mainClock.advanceTimeBy(800); shot("r30-persoon-open")
        rule.onAllNodesWithTag("persoon-kop")[0].performTouchInput { swipeRight(startX = centerX, endX = centerX + 500f) }; rule.waitForIdle()
        rule.onNodeWithTag("avatar-achtergrond-uitklap").performScrollTo().performClick(); rule.waitForIdle(); rule.mainClock.advanceTimeBy(1500)
        rule.onNodeWithTag("achtergrond-rij").performScrollTo(); rule.waitForIdle(); rule.mainClock.advanceTimeBy(800); shot("r30-persoon-bewerken")
        rule.onNodeWithTag("avatar-achtergrond-uitklap").performScrollTo(); rule.mainClock.advanceTimeBy(300); shot("r30-persoon-bewerken-boven")
    }
    @Test fun ronde30instellingen() {
        db.setLang("nl"); SettingsGroups.allOpen = true
        show(); rule.onAllNodesWithContentDescription("Instellingen").onFirst().performClick(); rule.waitForIdle(); rule.mainClock.advanceTimeBy(500); shot("r30-instellingen")
        rule.onNodeWithTag("melding-toestemming").performScrollTo(); rule.waitForIdle(); rule.mainClock.advanceTimeBy(300); shot("r30-meldingen")
        SettingsGroups.allOpen = false
    }

    /** 22 dec: bestaande persoon zoeken en Enter. */
    @Test fun persoonEnter() {
        show(); tab("Inspiration"); rule.runOnIdle { Ui.scroll?.dispatchRawDelta(600f) }; rule.waitForIdle()
        val veld = rule.onNodeWithTag("personen-zoekveld"); veld.performTextInput("Claude Monet"); rule.waitForIdle(); shot("enter-0")
        veld.performImeAction(); rule.waitForIdle(); rule.mainClock.advanceTimeBy(1500); rule.waitForIdle(); shot("enter-1")
        File(System.getProperty("user.dir"), "build/parity/dbg3.txt").writeText("scroll=${Ui.scroll?.value} max=${Ui.scroll?.maxValue} sb=${Sticky.searchBottom}")
    }

    /** Meting: tijd voor tabwissels (met foto en doorzichtige kaarten). */
    @Test fun meting() {
        val darwin = db.persons.first { it.key == "darwin" }
        db.settings.bgImage = 100; db.settings.bgCards = 40; db.startOverride(darwin.id, today()); AppStore.save()
        if (System.getProperty("zonder") == null) { show(); rule.waitUntil(5000) { Frost.img != null } } else { db.endOverride(true); db.settings.bgImage = 0; db.settings.bgCards = 0; AppStore.save(); show() }; rule.mainClock.advanceTimeBy(3000)
        val names = listOf("Habits", "Inspiration", "Progress", "Day")
        repeat(2) { names.forEach { tab(it) } }      // opwarmen
        val out = StringBuilder()
        for (n in names) { val t = System.nanoTime(); repeat(5) { tab(n); tab("Day") }; out.append("$n ${(System.nanoTime() - t) / 10_000_000} ms per wissel\n") }
        val t2 = System.nanoTime(); tab("Habits"); repeat(5) { rule.runOnIdle { Ui.scroll?.dispatchRawDelta(40f) }; rule.waitForIdle() }; out.append("scroll ${(System.nanoTime() - t2) / 5_000_000} ms\n")
        File(System.getProperty("user.dir"), "build/parity/meting.txt").writeText(out.toString())
    }

    /** 22 dec: quote in- en uitklappen terwijl gescrold (beeld voor beeld). */
    @Test fun quoteFrames() {
        val darwin = db.persons.first { it.key == "darwin" }
        db.settings.bgImage = 100; db.settings.bgCards = 40; db.startOverride(darwin.id, today()); AppStore.save()
        show(); rule.waitUntil(5000) { Frost.img != null }; rule.mainClock.advanceTimeBy(3000)
        tab("Habits"); rule.runOnIdle { Ui.scroll?.dispatchRawDelta(700f) }; rule.waitForIdle()
        rule.mainClock.autoAdvance = false
        rule.runOnIdle { db.settings.quotes = true; Ui.commit(app) }
        for (k in 0 until 6) { rule.mainClock.advanceTimeBy(50); shot("qf-open-$k") }
        rule.mainClock.advanceTimeBy(500)
        rule.runOnIdle { db.settings.quotes = false; Ui.commit(app) }
        for (k in 0 until 6) { rule.mainClock.advanceTimeBy(45); shot("qf-close-$k") }
        rule.mainClock.autoAdvance = true
    }

    /** 22 dec: Instellingen gescrold (blok niet vast). */
    @Test fun instellingenScroll() {
        val darwin = db.persons.first { it.key == "darwin" }
        db.settings.bgImage = 100; db.settings.bgCards = 40; db.startOverride(darwin.id, today()); AppStore.save()
        show(); rule.waitUntil(5000) { Frost.img != null }; rule.mainClock.advanceTimeBy(3000)
        rule.onAllNodesWithContentDescription("Settings").onFirst().performClick(); rule.waitForIdle()
        rule.runOnIdle { Ui.scroll?.dispatchRawDelta(300f) }; rule.waitForIdle(); rule.mainClock.advanceTimeBy(500); shot("set-scroll")
    }
}
