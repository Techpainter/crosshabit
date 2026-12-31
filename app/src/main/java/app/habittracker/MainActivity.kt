package app.habittracker

import androidx.compose.ui.layout.onSizeChanged
import kotlinx.coroutines.launch

import android.Manifest
import android.os.Build
import android.os.Bundle
import android.provider.Settings as AndroidSettings
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.layout.positionInParent
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalAccessibilityManager
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.random.Random

class MainActivity : ComponentActivity() {
    // Zuinige stand: live volgen, zodat "Automatisch" meteen wisselt tussen beige en donker
    private val powerReceiver = object : android.content.BroadcastReceiver() {
        override fun onReceive(c: android.content.Context, i: android.content.Intent) { updatePowerSave() }
    }
    private fun updatePowerSave() { Ui.powerSave = getSystemService(android.os.PowerManager::class.java).isPowerSaveMode }
    // Datum- en klokwissels terwijl de app open is (middernacht, tijdzone, zomer/wintertijd): nieuwe dag controleren
    private val clockReceiver = object : android.content.BroadcastReceiver() {
        override fun onReceive(c: android.content.Context, i: android.content.Intent) { dayCheck(c); scheduleTick() }
    }
    private val handler = android.os.Handler(android.os.Looper.getMainLooper())
    private val tick = Runnable { dayCheck(this); scheduleTick() }
    /** Volgende tik op het eerstvolgende hele uur (lokale tijd); zo worden ook middernacht en het vetgedrukte uur bijgewerkt. */
    private fun scheduleTick() {
        handler.removeCallbacks(tick)
        val now = java.time.ZonedDateTime.now(Reminders.zone)
        val next = now.truncatedTo(java.time.temporal.ChronoUnit.HOURS).plusHours(1)
        handler.postDelayed(tick, java.time.Duration.between(now, next).toMillis() + 500)
    }
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        AppStore.init(this); Feedback.init(this)
        updatePowerSave()
        androidx.core.content.ContextCompat.registerReceiver(this, powerReceiver, android.content.IntentFilter(android.os.PowerManager.ACTION_POWER_SAVE_MODE_CHANGED),
            androidx.core.content.ContextCompat.RECEIVER_NOT_EXPORTED)
        androidx.core.content.ContextCompat.registerReceiver(this, clockReceiver, android.content.IntentFilter().apply {
            addAction(android.content.Intent.ACTION_DATE_CHANGED); addAction(android.content.Intent.ACTION_TIME_CHANGED); addAction(android.content.Intent.ACTION_TIMEZONE_CHANGED)
        }, androidx.core.content.ContextCompat.RECEIVER_NOT_EXPORTED)
        enableEdgeToEdge()
        dayCheck(this)
        Ui.overlay = null; Ui.day = null; Ui.taskEdit = null                       // nooit een oude laag (zoeker) meenemen naar een nieuw venster
        setContent { AppTheme { SystemBars(); HabitApp() } }
    }
    override fun onDestroy() { try { unregisterReceiver(powerReceiver); unregisterReceiver(clockReceiver) } catch (e: Exception) { }; super.onDestroy() }
    // openen: nieuwe dag controleren (taken archiveren), tonen wat nu aan de beurt is (niets inhalen) en de uurtik starten
    override fun onResume() { super.onResume(); updatePowerSave(); dayCheck(this); Reminders.deliver(this); scheduleTick(); Agenda.watch(this); Agenda.version++ }      // 5.12: toestemming of agenda kan intussen veranderd zijn
    override fun onPause() { handler.removeCallbacks(tick); AppStore.flush(); super.onPause() }      // A-06: wat nog klaarstaat meteen opslaan

    /** Statusbalk- en navigatiebalkiconen en vensterachtergrond volgen het gekozen thema (live). */
    @Composable private fun SystemBars() {
        val p = LocalPal.current
        LaunchedEffect(p.dark) {
            val transparent = android.graphics.Color.TRANSPARENT
            val style = if (p.dark) androidx.activity.SystemBarStyle.dark(transparent) else androidx.activity.SystemBarStyle.light(transparent, transparent)
            enableEdgeToEdge(statusBarStyle = style, navigationBarStyle = style)
            window.setBackgroundDrawable(android.graphics.drawable.ColorDrawable(p.bg.toArgb()))
        }
    }
}

fun today(): String = dayKey(System.currentTimeMillis(), Reminders.zone)

/**
 * Nieuwe dag? Open taken van eerdere dagen schuiven door naar vandaag (idempotent, in één keer opgeslagen).
 * Aangeroepen bij openen, bij terugkeren in de app, elk heel uur en bij een datum-, klok- of tijdzonewissel.
 */
fun dayCheck(ctx: android.content.Context) {
    AppStore.init(ctx)
    if (AppStore.dbRaw.rollTasks(today()) > 0) { AppStore.save(); AppStore.bump() }
    if (AppStore.dbRaw.expireOverride(today())) { AppStore.save(); AppStore.bump() }          // 5.10: Leef vandaag als verloopt na middernacht (of als de persoon weg is)
    Ui.clock++
}

@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable fun HabitApp() {
    val p = LocalPal.current; val ctx = LocalContext.current
    Ui.scope = rememberCoroutineScope()
    var tab by rememberSaveable { mutableIntStateOf(0) }
    Ui.a11y = LocalAccessibilityManager.current
    // 5.6: na "Reset naar standaard" opnieuw beginnen zoals bij het eerste gebruik: Dag, bovenaan, niets open
    LaunchedEffect(Ui.resetSeq) { if (Ui.resetSeq > 0) { tab = 0; Ui.scroll?.scrollTo(0) } }
    var confetti by remember { mutableIntStateOf(0) }
    val permLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { Ui.commit(ctx) }
    LaunchedEffect(Unit) { Ui.openSettings = { tab = 4; Ui.fb = ""; Ui.openSwipe = null } }
    LaunchedEffect(Unit) { Ui.openTab = { tab = it; Ui.fb = ""; Ui.openSwipe = null } }
    LaunchedEffect(Unit) { Ui.askNotifPermission = { if (Build.VERSION.SDK_INT >= 33 && !Reminders.canPost(ctx)) permLauncher.launch(Manifest.permission.POST_NOTIFICATIONS) } }
    // Instellingen (tab 4) zit niet meer in de tabrij maar achter het tandwiel rechtsboven
    val tabs = listOf(tr("day"), tr("habits"), tr("inspiration"), tr("month"))      // 4.9: nieuwe namen
    // 5.13 (gelijk aan web): achtergrondfoto achter alles; zolang er een is, worden kaarten en balkjes doorzichtig volgens de schuif
    val minute = rememberMinute()
    val bgPath = androidx.compose.runtime.remember(minute, Backdrop.version, AppStore.version, Ui.clock) { Backdrop.current(ctx, minute) }
    // 31 dec (Techpainter: terug naar jezelf moest de fade achter de kaarten even snel gaan als naar een persoon): de kaarten blijven
    // doorzichtig zolang de foto nog (deels) te zien is, zodat de wazige foto erachter even rustig uitvaagt als hij bij aanzetten invaagt
    val glassOn by androidx.compose.runtime.remember { androidx.compose.runtime.derivedStateOf { Frost.pct > .002f } }
    val cardTarget = if (bgPath != null || glassOn) 1f - AppStore.db.settings.bgCards / 100f else 1f
    // 31 dec (Techpainter: het laatste stukje van de fade bij terug naar jezelf was te abrupt): de kaarten worden niet aan het eind in één
    // keer dicht, maar gaan gelijk op met de foto (hoe ver de foto in- of uitgevaagd is); in stapjes van 5 %, zodat niet elk beeld alles
    // opnieuw opbouwt. Bij de schuifregelaar blijft de verhouding gelijk, dus daar verandert niets.
    val shownR by androidx.compose.runtime.remember { androidx.compose.runtime.derivedStateOf {
        val full = AppStore.db.settings.bgImage / 100f
        if (full <= 0f) 0f else Math.round((Frost.pct / full).coerceIn(0f, 1f) * 20f) / 20f } }
    val cardA = 1f - (1f - cardTarget) * shownR
    // 30 dec (wens van Techpainter): zijn de kaarten grotendeels doorzichtig en botst de foto met de tekstkleur (een donkere foto in licht,
    // een lichte foto in donker), dan passen alleen de teksten zich aan de foto aan; kaarten, glas en knoppen houden de kleuren van het thema
    // 30 dec (Techpainter: op 55 % werd een groot deel donker): alleen als de kaart zelf, met de foto erdoor, echt donker (of in donker licht) oogt
    val flip = bgPath != null && Frost.cardsClash(p, cardTarget)
    val other = if (p.dark) LightPal else DarkPal
    // 31 dec (Techpainter: teksten en knopjes werden in één klap wit bij Leef als): de omslag van de tekstkleuren vaagt kort over,
    // net als de teksten die direct op de foto staan (Frost.darkAnim en Frost.lightAnim, gelezen door photoText)
    // 31 dec (Techpainter): de kleur volgt de foto zoals hij straks staat, dus meteen bij het begin van Leef als aan of uit, met een korte fade
    // (0,45 s). Bij de schuifregelaar meteen omslaan: anders staat de kleur halverwege even gelijk aan de foto en lijken knoppen te verdwijnen.
    val fadeReduced = rememberReducedMotion() || System.currentTimeMillis() - Frost.shownAt > 1500
    val flipT by androidx.compose.animation.core.animateFloatAsState(if (flip) 1f else 0f, androidx.compose.animation.core.tween(if (fadeReduced) 0 else 450), label = "tekst-omslag")
    fun mix(a: Color, b: Color) = androidx.compose.ui.graphics.lerp(a, b, flipT)
    val base = if (flipT > 0f) p.copy(ink = mix(p.ink, other.ink), muted = mix(p.muted, other.muted), softText = mix(p.softText, other.softText), tabText = mix(p.tabText, other.tabText), addPlus = mix(p.addPlus, other.addPlus)) else p
    val pal = if (bgPath != null || glassOn) base.copy(surface = base.surface.copy(alpha = cardA), dateBg = base.dateBg.copy(alpha = cardA), menuBg = p.menuBg) else base
    val darkNow by androidx.compose.runtime.remember(p.dark) { androidx.compose.runtime.derivedStateOf { Frost.darkTarget(p) } }
    val lightNow by androidx.compose.runtime.remember(p.dark) { androidx.compose.runtime.derivedStateOf { Frost.lightTarget(p) } }
    val darkT by androidx.compose.animation.core.animateFloatAsState(if (darkNow) 1f else 0f, androidx.compose.animation.core.tween(if (fadeReduced) 0 else 450), label = "foto-donker")
    val lightT by androidx.compose.animation.core.animateFloatAsState(if (lightNow) 1f else 0f, androidx.compose.animation.core.tween(if (fadeReduced) 0 else 450), label = "foto-licht")
    // elke stap van de fade doorgeven (zonder het hele scherm elk beeld opnieuw op te bouwen)
    androidx.compose.runtime.LaunchedEffect(Unit) { androidx.compose.runtime.snapshotFlow { darkT to lightT }.collect { (d, l) -> Frost.darkAnim = d; Frost.lightAnim = l } }
    Box(Modifier.fillMaxSize().background(p.bg).onSizeChanged { Frost.screenW = it.width.toFloat(); Frost.screenH = it.height.toFloat() }) { BgLayer(bgPath, AppStore.db.settings.bgImage) }
    androidx.compose.runtime.CompositionLocalProvider(LocalPal provides pal, LocalCardA provides cardA, LocalThemePal provides p) {
    // 22 dec (Techpainter: alles voelde traag): het glas in een eigen laag naast de inhoud, zodat scrollen alleen het glas opnieuw tekent
    // 31 dec (Techpainter: de blur onder de tabs verdween meteen terwijl de foto nog uitvaagde): het glas blijft staan zolang de foto nog
    // (deels) te zien is en vaagt in hetzelfde tempo mee (Frost.pct loopt gelijk op met de foto)
    if (bgPath != null || glassOn) Box(Modifier.fillMaxSize().graphicsLayer().drawBehind {
            // 22 dec (wens van Techpainter): bovenaan wazig glas (geblurde foto met een lichte tint) achter datum en tabs, tot het lijntje
            // onder de tabs, met daar een korte, zachte overgang naar de scherpe foto; de tabbalk blijft bij scrollen staan, het glas dus ook
            val y = Sticky.tabTop - (Ui.scroll?.value ?: 0); val vt = Ui.viewport?.top ?: 0f
            val tb = if (y.isNaN() || Sticky.tabH <= 0f) 110.dp.toPx() else vt + (if (Sticky.off) y else maxOf(Sticky.tabLimit, y)) + Sticky.tabH
            val line = TAB_PAD.toPx()
            // 22 dec (Techpainter): bovenaan even lang als bij scrollen: met een zoekrij (Habits, Inspiratie, Voortgang) tot onder die rij
            // en net als bij scrollen een zachte overgang die precies bij de onderkant van de zoekbalk of bij het lijntje ophoudt
            val soft = FROST_SOFT.toPx()
            if (Sticky.searchOn > 0 && Sticky.searchHolds() && Sticky.searchBottom > tb) drawFrost(p, androidx.compose.ui.geometry.Offset.Zero, 0f, Sticky.searchBottom + FROST_BELOW.toPx(), FROST_WIDE.toPx())
            else drawFrost(p, androidx.compose.ui.geometry.Offset.Zero, 0f, tb - line + TABS_END.toPx() - FROST_TABS.toPx(), FROST_TABS.toPx())      // 22 dec (Techpainter): een zachte rand iets onder de tabbalk
        })
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        val scroll = rememberScrollState(); Ui.scroll = scroll
        // Eerst de randen (statusbalk, navigatiebalk én toetsenbord), dan pas scrollen: zo eindigt het zichtbare scrollgebied boven het
        // toetsenbord en schuift een veld met focus echt boven het toetsenbord in beeld (niet erachter).
        // 4.9: onderaan geen vaste beige strook meer: de inhoud loopt door achter de navigatiebalk (de ruimte daarvoor zit onderaan ín de lijst)
        // 5.8 (11.1): geen vaste beige strook meer bovenaan. De statusbalkruimte zit nu ín de scrollende inhoud (edge-to-edge): bovenaan
        // begint de inhoud direct onder de statusbalk, en bij scrollen loopt hij eronder door. Een smalle sluier precies ter hoogte van de
        // statusbalk houdt de klok en icoontjes leesbaar.
        // 22 dec (Techpainter): geen uitrek-effect aan de randen van de hoofdlijst; anders liep het glas bovenin niet mee met het lijntje
        androidx.compose.runtime.CompositionLocalProvider(androidx.compose.foundation.LocalOverscrollConfiguration provides null) {
        Column(Modifier.widthIn(max = 560.dp).fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal))
            .windowInsetsPadding(WindowInsets.ime)
            .onGloballyPositioned { Ui.viewport = it.boundsInRoot() }
            .then(if (Ui.overlay != null) Modifier.clearAndSetSemantics { } else Modifier).verticalScroll(scroll).onGloballyPositioned { Ui.content = it }
            .padding(top = with(LocalDensity.current) { (WindowInsets.statusBars.getTop(this).toDp() - TOP_LIFT).coerceAtLeast(0.dp) }).padding(start = 14.dp, end = 14.dp, top = 0.dp, bottom = 14.dp)) {      // 22 dec (Techpainter): het bovenste blok iets hoger, net onder de systeemiconen
            // 22 dec (Techpainter: na een wissel naar donker bleef het bovenste blok niet meer staan): hier, waar het tabblad gelezen
            // wordt, zodat dit bij elke tabwissel opnieuw gezet wordt
            val inSettings = tab == 4; TopPin.load(LocalContext.current); val pinned = TopPin.on      // 30 dec: of de gebruiker het blok wil vastzetten
            androidx.compose.runtime.SideEffect { Sticky.off = !pinned }      // 30 dec (Techpainter): ook in Instellingen volgens de keuze
            Box(Modifier.stickyTop(header = true).onSizeChanged { Sticky.headH = it.height.toFloat() }) {
                Header(onDay = tab == 0, settingsOpen = tab == 4, onSettings = { if (tab == 4) SettingsGroups.pulse++; tab = 4; Ui.fb = ""; Ui.openSwipe = null }) { if (tab != 0) { tab = 0; Ui.openSwipe = null } } }
            Box(Modifier.stickyTop(quote = true).onSizeChanged { Sticky.quoteH = it.height.toFloat() }) { Quote() }
            TabRow(tabs, tab, strong = bgPath != null && AppStore.db.settings.bgImage >= 80, photo = bgPath != null) { tab = it; Ui.fb = ""; Ui.openSwipe = null }
            when (tab) { 0 -> TodayScreen { confetti++ }; 1 -> NoTapAnimation { InspoScreen() }; 2 -> NoTapAnimation { PeopleScreen() }; 3 -> MonthScreen(); else -> androidx.compose.runtime.CompositionLocalProvider(LocalInSettings provides true) { SettingsScreen() } }
            Spacer(Modifier.height(if (Ui.bottomBar != null) 150.dp else 80.dp)); Spacer(Modifier.windowInsetsBottomHeight(WindowInsets.navigationBars))
        }
        }
        // 5.9 (2.1): geen vaste beige strook meer bovenaan, ook geen sluier: het scherm begint direct onder de statusbalk (cameragat)
        // Vaste balk onderaan (bijv. "+ Nieuwe map", of Annuleer + vinkje bij Persoon bewerken); blijft boven het toetsenbord
        Ui.bottomBar?.let { bar ->
            Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().background(p.bg).windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal))
                .drawBehind { drawRect(p.line, size = Size(size.width, 1.dp.toPx())) }.padding(horizontal = 14.dp, vertical = 10.dp), contentAlignment = Alignment.Center) {
                Box(Modifier.widthIn(max = 560.dp).fillMaxWidth()) { bar() }
            }
        }
        // 22 dec (wens van Techpainter): vensters en lagen boven de app zijn altijd ondoorzichtig, ook als kaarten doorzichtig staan
        Ui.overlay?.let { layer -> androidx.compose.runtime.CompositionLocalProvider(LocalPal provides p, LocalCardA provides 1f) { Box(Modifier.fillMaxSize()) { layer() } } }
        // 5.4: een melding onderin mag een venster dat opengaat (toevoegen, bewerken) niet bedekken
        LaunchedEffect(Ui.overlay != null) { if (Ui.overlay != null) Ui.snack.currentSnackbarData?.dismiss() }
        Melding(Modifier.align(Alignment.BottomCenter).windowInsetsPadding(WindowInsets.safeDrawing).padding(bottom = if (Ui.bottomBar != null) 70.dp else 0.dp).padding(12.dp))
        SnackbarHost(Ui.snack, Modifier.align(Alignment.BottomCenter).windowInsetsPadding(WindowInsets.safeDrawing).padding(bottom = if (Ui.bottomBar != null) 70.dp else 0.dp).padding(12.dp)) {
            Snackbar(it, shape = RoundedCornerShape(16.dp), containerColor = p.ink, contentColor = p.bg, actionColor = p.acc)      // 5.6: rondere hoekjes
        }
        if (confetti > 0) Confetti(confetti)
        // 5.8: exporteren/importeren met wachtwoord, opslagproblemen; 22 dec: altijd ondoorzichtig, ook als kaarten doorzichtig staan
        androidx.compose.runtime.CompositionLocalProvider(LocalPal provides p, LocalCardA provides 1f) { DataHost() }
    }
    }
}

/**
 * 5.6: de centrale melding onder de tabbladen (toegevoegd, verwijderd, hersteld, regenboogstand …). Fadet in terwijl de inhoud eronder
 * met hetzelfde veereffect als de quote ruimte maakt, en fadet na de ingestelde duur weer weg terwijl alles soepel terugschuift.
 * Een nieuwe melding start de timer opnieuw. Met "animaties uit" (Android) verschijnt en verdwijnt hij zonder animatie.
 */
@Composable private fun Melding(modifier: Modifier) {
    // 22 dec (wens van Techpainter): korte meldingen (zoals "Regenboogmodus aan") staan onderin, in dezelfde vorm als de andere meldingen.
    // Een nieuwe vervangt de vorige meteen en start de tijd opnieuw.
    val p = LocalPal.current; val reduced = rememberReducedMotion()
    var last by remember { mutableStateOf("") }
    if (Ui.fb.isNotEmpty()) last = Ui.fb
    LaunchedEffect(Ui.fbSeq) { if (Ui.fb.isNotEmpty()) { Ui.snack.currentSnackbarData?.dismiss(); kotlinx.coroutines.delay(Ui.showMs(Ui.fbMs)); Ui.fb = "" } }
    androidx.compose.animation.AnimatedVisibility(Ui.fb.isNotEmpty(), modifier,
        enter = if (reduced) androidx.compose.animation.EnterTransition.None else androidx.compose.animation.fadeIn(androidx.compose.animation.core.tween(180)) +
            androidx.compose.animation.slideInVertically(androidx.compose.animation.core.tween(220)) { it / 2 },
        exit = if (reduced) androidx.compose.animation.ExitTransition.None else androidx.compose.animation.fadeOut(androidx.compose.animation.core.tween(180))) {
        Box(Modifier.fillMaxWidth().heightIn(min = 48.dp).clip(RoundedCornerShape(16.dp)).background(p.ink).padding(horizontal = 16.dp, vertical = 14.dp)
            .testTag("melding").semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite }, contentAlignment = Alignment.CenterStart) { Text(last, color = p.bg, fontSize = 14.sp) }
    }
}

/** Bovenbalk: links de gekozen dag, rechts de theatermaskers (als er een laatste persoon is), de quoteknop en het tandwiel naar Instellingen (alle 48dp). */
@Composable private fun Header(onDay: Boolean, settingsOpen: Boolean, onSettings: () -> Unit, onDateChange: () -> Unit) {
    val p = LocalPal.current; val ctx = LocalContext.current; val db = AppStore.db
    DateBar(onChange = { Ui.fb = ""; onDateChange() }) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            // 31 dec (wens van Techpainter): de theatermaskers wisselen tussen Mezelf en de laatste persoon (in elk tabblad)
            MasksButton(onDay)
            val open = db.settings.quotes
            Box(Modifier.size(48.dp).clip(CircleShape).clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, role = Role.Button) { db.settings.quotes = !open; Ui.commit(ctx) }
                .semantics { contentDescription = tr("quotes"); stateDescription = if (open) tr("shown") else tr("hidden") },
                contentAlignment = Alignment.Center) { QuoteIcon(if (open) p.sage else photoText(p.ink, strong = true)) }
            Box(Modifier.size(48.dp).clip(CircleShape).clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, role = Role.Button, onClick = onSettings)
                .semantics { contentDescription = tr("settings"); stateDescription = if (settingsOpen) tr("open") else "" },
                contentAlignment = Alignment.Center) { SvgPaths(GEAR, 26.dp, if (settingsOpen) p.sage else photoText(p.ink, strong = true), if (settingsOpen) 2.2f else 1.8f) }
        }
    }
}

/** Dikke dubbele aanhalingstekens (“), getekend: twee gevulde bolletjes met een staartje omhoog. */
@Composable private fun QuoteIcon(color: Color) {
    Canvas(Modifier.size(24.dp)) {
        val u = size.minDimension / 24f
        for (x in listOf(7.2f, 16.8f)) {
            drawCircle(color, 3.6f * u, Offset(x * u, 14.6f * u))
            val tail = androidx.compose.ui.graphics.Path().apply {
                moveTo((x - 3.6f) * u, 14.6f * u)
                quadraticTo((x - 3.4f) * u, 8.2f * u, (x + 1.8f) * u, 6.2f * u)
            }
            drawPath(tail, color, style = androidx.compose.ui.graphics.drawscope.Stroke(width = 2.6f * u, cap = androidx.compose.ui.graphics.StrokeCap.Round))
        }
    }
}

/**
 * Quote van de dag, alleen als hij via de quoteknop bovenaan is aangezet (klapt open met een veereffect).
 * Een tik toont een andere quote (nooit dezelfde twee keer achter elkaar). 5.8: de oude fadet eerst helemaal uit, daarna fadet de nieuwe in.
 */
@Composable private fun Quote() {
    val p = LocalPal.current; val lang = AppStore.db.lang; val ctx = LocalContext.current
    val all = remember { Quotes.all(ctx) }; if (all.isEmpty()) return
    var idx by rememberSaveable { mutableIntStateOf(Quotes.ofDay(all.size, LocalDate.now(Reminders.zone).toEpochDay())) }
    var shown by remember { mutableIntStateOf(idx) }; var busy by remember { mutableStateOf(false) }
    val fade = remember { androidx.compose.animation.core.Animatable(1f) }; val scope = rememberCoroutineScope(); val reduced = rememberReducedMotion()
    // 5.13 (gelijk aan web, 21 dec): elke keer dat je de quote openklapt, staat er een nieuwe (bij het starten blijft de quote van de dag)
    val on = AppStore.db.settings.quotes
    var wasOn by remember { mutableStateOf(on) }
    LaunchedEffect(on) { if (on && !wasOn) { idx = Quotes.next(all.size, idx); shown = idx }; wasOn = on }
    // 22 dec (wens van Techpainter): rustig open en dicht, zonder na te veren (zoals web: 280 ms)
    androidx.compose.animation.AnimatedVisibility(AppStore.db.settings.quotes,
        enter = androidx.compose.animation.expandVertically(androidx.compose.animation.core.tween(if (reduced) 0 else 280, easing = androidx.compose.animation.core.CubicBezierEasing(.45f, 0f, .55f, 1f)), expandFrom = Alignment.Top) +
            androidx.compose.animation.fadeIn(androidx.compose.animation.core.tween(if (reduced) 0 else 220)),
        exit = androidx.compose.animation.shrinkVertically(androidx.compose.animation.core.tween(if (reduced) 0 else 240, easing = androidx.compose.animation.core.CubicBezierEasing(.45f, 0f, .55f, 1f)), shrinkTowards = Alignment.Top) +
            androidx.compose.animation.fadeOut(androidx.compose.animation.core.tween(if (reduced) 0 else 150))) {
        // 22 dec (wens van Techpainter, gelijk aan web .quote): kaart met salie verloop, ronde hoeken, licht randje bovenin en schaduwrandje;
        // tekst 17 cursief, auteur 12 rechts. 
        // 22 dec (wens van Techpainter): het vak is zo hoog als de quote (zoals op web), met een zachte overgang als hij wisselt
        Box(Modifier.fillMaxWidth().padding(bottom = 10.dp)) {
            val quoteStyle = androidx.compose.material3.LocalTextStyle.current.merge(TextStyle(fontSize = 17.sp, fontStyle = FontStyle.Italic, lineHeight = 23.sp))
            val byStyle = androidx.compose.material3.LocalTextStyle.current.merge(TextStyle(fontSize = 12.sp, lineHeight = 20.sp, textAlign = TextAlign.End))

            val shape = RoundedCornerShape(12.dp)
            val top = if (p.dark) androidx.compose.ui.graphics.lerp(p.surface, p.sage, .30f) else androidx.compose.ui.graphics.lerp(p.surface, p.sage, .12f)
            val bottom = if (p.dark) androidx.compose.ui.graphics.lerp(p.surface, p.sage, .16f) else androidx.compose.ui.graphics.lerp(p.surface, p.sage, .28f)
            Box(Modifier.fillMaxWidth().cardShadow(p, shape).clip(shape).background(androidx.compose.ui.graphics.Brush.verticalGradient(listOf(top, bottom)))
                .drawBehind { drawRect(androidx.compose.ui.graphics.Color.White.copy(alpha = if (p.dark) .13f else .6f), size = Size(size.width, 1.5f.dp.toPx())) }
                // 22 dec (wens van Techpainter): een vaste, niet te grote hoogte, zodat de tabs en alles eronder niet op en neer gaan bij een
                // andere quote; een lange quote krijgt een iets kleinere letter zodat hij past
                .height(QUOTE_H)
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClickLabel = tr("another_quote")) {
                    if (busy) return@clickable
                    if (reduced) { idx = Quotes.next(all.size, idx); shown = idx; return@clickable }
                    busy = true
                    scope.launch {
                        fade.animateTo(0f, androidx.compose.animation.core.tween(320, easing = androidx.compose.animation.core.FastOutSlowInEasing))
                        idx = Quotes.next(all.size, idx); shown = idx
                        fade.animateTo(1f, androidx.compose.animation.core.tween(320, easing = androidx.compose.animation.core.FastOutSlowInEasing))
                        busy = false
                    }
                }
                .semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite }) {
                // 5.8 (punt 16): eerst de huidige quote helemaal uitfaden, pas daarna de volgende infaden (nooit twee tegelijk zichtbaar)
                val q = all[shown.coerceIn(0, all.lastIndex)]
                val measurer = rememberTextMeasurer(); val dens = LocalDensity.current
                BoxWithConstraints(Modifier.fillMaxSize()) {
                    val text = "\u201C" + q.text(lang) + "\u201D"
                    val wPx = constraints.maxWidth - with(dens) { 32.dp.roundToPx() }
                    // past hij bij de kleinste letter nog niet in drie regels (enkele lange quotes), dan vier regels in een nog iets kleinere letter
                    // 22 dec (Techpainter: een lange quote paste niet en de auteur viel weg): gemeten op de hoogte, met de auteur erbij en met de
                    // lettergrootte van het toestel; de letter wordt kleiner tot alles in het vak past
                    val author = "\u2014 " + q.by(lang)
                    val hPx = constraints.maxHeight - with(dens) { 20.dp.roundToPx() }
                    val (sp, lines) = remember(text, author, wPx, hPx) {
                        val wc = androidx.compose.ui.unit.Constraints(maxWidth = maxOf(1, wPx))
                        val byH = measurer.measure(author, byStyle, constraints = wc).size.height + with(dens) { 4.dp.roundToPx() }
                        fun h(v: Float) = measurer.measure(text, quoteStyle.merge(TextStyle(fontSize = v.sp, lineHeight = (v * 1.35f).sp)), constraints = wc)
                        var v = 17f
                        while (v > 9.5f && h(v).size.height + byH > hPx) v -= .5f
                        v to Int.MAX_VALUE
                    }
                    Column(Modifier.fillMaxSize().graphicsLayer { alpha = fade.value }.padding(horizontal = 16.dp, vertical = 10.dp), verticalArrangement = Arrangement.Center) {
                        Text(text, style = quoteStyle.merge(TextStyle(fontSize = sp.sp, lineHeight = (sp * 1.35f).sp)), color = p.ink, maxLines = lines, overflow = TextOverflow.Ellipsis)
                        Text(author, style = byStyle, color = p.muted, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.fillMaxWidth().padding(top = 4.dp))
                    }
                }
            }
        }
    }
}

/**
 * 5.0: tabbladen in onderstreepstijl. Alle labels in dezelfde warme kleur ([Pal.tabText]); het actieve tabblad heeft alleen
 * een kort groenblauw balkje onder het label (schuift mee, 200 ms) en een iets zwaarder gewicht. Over de hele breedte een dunne
 * lijn, tussen elk paar tabbladen een kort streepje. "Inspiratie" is iets breder (1,3×). Past het niet (smal scherm, grote
 * systeemletters), dan worden eerst de tussenruimtes en daarna de letters iets kleiner, tot alles volledig leesbaar naast elkaar past.
 */
@Composable private fun TabRow(tabs: List<String>, sel: Int, strong: Boolean = false, photo: Boolean = false, onSel: (Int) -> Unit) {
    val dark = Ui.isDark(); val lightOnPhoto = strong && dark      // 22 dec: in donker lichte tabnamen met donkere schaduw; de groene zonder schaduw
    val p = LocalPal.current; val measurer = rememberTextMeasurer(); val density = LocalDensity.current; val base = androidx.compose.material3.LocalTextStyle.current
    // 22 dec (wens van Techpainter): de tabbladen blijven bovenin staan als je naar beneden scrolt (de zoekrij staat er dan net onder);
    // een zachte strook in de achtergrondkleur erachter, zodat de tekst eronder niet door de tabnamen heen loopt
    Column(Modifier.stickyTop(tabs = true).onSizeChanged { Sticky.tabH = it.height.toFloat() }
        .padding(bottom = 10.dp)) {
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            val side = with(density) { TABS_SIDE.roundToPx() }
            val avail = constraints.maxWidth - with(density) { 2.dp.roundToPx() } - 2 * side      // wat speling voor afronding
            val (fs, pad, weights) = remember(tabs, avail, density, base) {
                // gemeten met het zwaarste gewicht (actief), zodat geen enkel tabblad afgekapt wordt
                // 5.13 (wens van Techpainter, 22 dec): één maat in alle talen, zodat de tabs niet groter of kleiner worden bij een andere taal;
                // gemeten over de namen in alle vijf talen, met dezelfde letterafstand als web (0,5)
                val all = I18n.LANGS.keys.map { l -> listOf(trl(l, "day"), trl(l, "habits"), trl(l, "inspiration"), trl(l, "month")) } + listOf(tabs)
                // 22 dec (Techpainter): vier even brede tabbladen, de tekst hoogstens 16 sp en zo nodig kleiner, zodat elke naam in zijn tabblad past
                fun tw(name: String, sp: Float) = measurer.measure(name, base.merge(TextStyle(fontSize = sp.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 0.5.sp)), maxLines = 1, softWrap = false).size.width
                fun fits(sp: Float, padDp: Float) = all.all { names -> names.all { tw(it, sp) + with(density) { (padDp * 2).dp.roundToPx() } <= avail / names.size } }
                // eerst kleinere letters (tot 12 sp), zodat er ruimte tussen de namen blijft; pas daarna minder ruimte en nog kleinere letters
                var sp = 16f; var pd = 8f
                while (sp > 12f && !fits(sp, pd)) sp -= 0.5f
                while (pd > 2f && !fits(sp, pd)) pd -= 1f
                while (sp > 9f && !fits(sp, pd)) sp -= 0.5f
                Triple(sp, pd, tabs.map { 1f })
            }
            val centers = remember { mutableStateMapOf<Int, Float>() }
            val widths = remember { mutableStateMapOf<Int, Float>() }
            val spot by androidx.compose.animation.core.animateFloatAsState(if (photo) 1f else 0f, androidx.compose.animation.core.tween(300), label = "spot")
            // balkje schuift naar het nieuwe tabblad (ease-out, 200 ms); de eerste keer staat het meteen goed
            val bar = remember { androidx.compose.animation.core.Animatable(-1f) }
            LaunchedEffect(sel, centers[sel]) {
                val target = centers[sel] ?: return@LaunchedEffect
                if (bar.value < 0f) bar.snapTo(target) else bar.animateTo(target, androidx.compose.animation.core.tween(200, easing = androidx.compose.animation.core.LinearOutSlowInEasing))
            }
            val barX = bar.value
            val pillW by androidx.compose.animation.core.animateFloatAsState(widths[sel] ?: 0f, androidx.compose.animation.core.tween(200, easing = androidx.compose.animation.core.LinearOutSlowInEasing), label = "pil")
            Row(Modifier.fillMaxWidth().drawBehind {
                // 22 dec (wens van Techpainter): de tabs als een ronde balk (matglas bij een achtergrondfoto) met een groene knop onder het
                // gekozen tabblad, die meeschuift; geen dun lijntje en geen streepje meer
                // 22 dec (Techpainter: het randje werd bij scrollen soms afgekapt): de balk en zijn randje liggen iets binnen de rij
                val e = 1.5.dp.toPx(); val sw = 1.dp.toPx(); val bh = size.height - 2 * e
                val r = androidx.compose.ui.geometry.CornerRadius(bh / 2f)
                val strip = if (dark) Color.Black.copy(alpha = .22f * spot).compositeOver(Color(0xFF30353C).copy(alpha = 1f - spot))
                    else Color.White.copy(alpha = .34f * spot).compositeOver(Color(0xFFE7E0D3).copy(alpha = 1f - spot))
                drawRoundRect(strip, Offset(0f, e), Size(size.width, bh), r)
                // 31 dec (Techpainter: een haarlijntje net onder de tabs): het lichte randje alleen bovenin; naar onderen loopt het weg, zodat
                // er onder de balk geen witte lijn over de inhoud ligt
                val rimA = if (dark) .07f else .5f
                drawRoundRect(androidx.compose.ui.graphics.Brush.verticalGradient(0f to Color.White.copy(alpha = rimA), .55f to Color.White.copy(alpha = rimA * .35f), .85f to Color.Transparent,
                    startY = e, endY = e + bh), Offset(sw / 2f, e + sw / 2f), Size(size.width - sw, bh - sw), r,
                    style = androidx.compose.ui.graphics.drawscope.Stroke(sw))
                if (barX >= 0f && sel in tabs.indices && pillW > 0f) {      // geen knop zolang Instellingen open is
                    val inset = 4.dp.toPx() + e; val w = pillW - 2 * inset;      // 22 dec (Techpainter): rondom dezelfde ruimte tot de rand
                     val h = size.height - 2 * inset; val pr = androidx.compose.ui.geometry.CornerRadius(h / 2f)
                    val o = Offset(barX - w / 2f, inset)
                    drawRoundRect(Color.Black.copy(alpha = if (dark) .3f else .16f), o + Offset(0f, 1.5.dp.toPx()), Size(w, h), pr)      // zachte schaduw
                    drawRoundRect(if (dark) TAB_PILL_DARK else TAB_PILL, o, Size(w, h), pr)
                    // 22 dec (Techpainter): een subtiel glanslaagje en een licht randje bovenin, zoals bij de habits
                    val path = androidx.compose.ui.graphics.Path().apply { addRoundRect(androidx.compose.ui.geometry.RoundRect(o.x, o.y, o.x + w, o.y + h, pr)) }
                    clipPath(path) {
                        drawRect(androidx.compose.ui.graphics.Brush.verticalGradient(listOf(Color.White.copy(alpha = if (dark) .18f else .24f), Color.White.copy(alpha = .04f), Color.Black.copy(alpha = if (dark) .12f else .1f)), o.y, o.y + h), o, Size(w, h))      // verloop van licht naar iets donkerder, zoals de habits
                        drawRect(Color.White.copy(alpha = if (dark) .3f else .45f), o, Size(w, 1.2.dp.toPx()))
                    }
                }
            }, verticalAlignment = Alignment.Top) {
                // 5.5: handgetekende groene cirkel (zie [TabCircle]); het omcirkelde woord wordt tegelijk iets groter
                val circle = rememberTabCircle()
                Spacer(Modifier.width(TABS_SIDE))
                tabs.forEachIndexed { i, label ->
                    val chosen = i == sel
                    // (het spotje op het gekozen tabblad wordt in de rij hierboven getekend, onder het lijntje)
                    Box(Modifier.weight(weights[i]).heightIn(min = 44.dp)
                        .onGloballyPositioned { centers[i] = it.positionInParent().x + it.size.width / 2f; widths[i] = it.size.width.toFloat() }
                        .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, role = Role.Tab) { onSel(i) }
                        .semantics { contentDescription = label; stateDescription = if (chosen) tr("selected") else "" }
                        .padding(vertical = 12.dp), contentAlignment = Alignment.Center) {      // 22 dec (Techpainter): de namen in het midden van de balk
                        var tl by remember { mutableStateOf<androidx.compose.ui.text.TextLayoutResult?>(null) }
                        val mine = Ui.circleTab == i
                        // 22 dec (Techpainter): in licht nooit een witte schaduw; de andere tabbladen donkergrijs. In donker met een sterke foto
                        // lichtgrijs met een donkere schaduw, het groene tabblad zonder schaduw
                        Text(label, color = if (chosen) (if (dark) Color(0xFF17211B) else Color.White) else if (dark) p.tabText else p.ink,
                            fontSize = fs.sp, fontWeight = if (chosen) FontWeight.SemiBold else FontWeight.Medium, letterSpacing = 0.5.sp,
                            textAlign = TextAlign.Center, onTextLayout = { tl = it }, modifier = Modifier.fillMaxWidth().padding(horizontal = pad.dp)
                                .then(if (mine) Modifier.graphicsLayer { scaleX = circle.scale; scaleY = circle.scale } else Modifier)
                                .then(if (mine) Modifier.drawBehind { tl?.let { drawTabCircle(it, circle, p.green) } } else Modifier)
                                .then(when (i) { 0 -> Modifier.testTag("tab-dag"); 1 -> Modifier.testTag("tab-habits"); else -> Modifier }))
                    }
                }
                Spacer(Modifier.width(TABS_SIDE))
            }
        }
    }
}

/** 22 dec (Techpainter): ruimte tussen de rand van de tabbalk en het eerste en laatste tabblad */
val TABS_SIDE = 0.dp

/** 22 dec (Techpainter): vaste hoogte van de quote (drie regels en de auteur) */
val QUOTE_H = 118.dp

/** 22 dec (Techpainter): gekozen tabblad in licht met een foto: donkergroen op een lichtgroene gloed (zelfde groenfamilie als de app) */
val TAB_DARK_GREEN = Color(0xFF3B6248); val TAB_GLOW = Color(0xFFD3E9D7)
/** 22 dec (Techpainter): groene knop onder het gekozen tabblad */
val TAB_PILL = Color(0xFF5F8369); val TAB_PILL_DARK = Color(0xFF93B59C)

/** Kleine viering als alles van vandaag gedaan is. Niet bij "animaties uit". */
@Composable private fun Confetti(trigger: Int) {
    val ctx = LocalContext.current
    if (remember { AndroidSettings.Global.getFloat(ctx.contentResolver, AndroidSettings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f }) return
    class Bit(var x: Float, var y: Float, var vx: Float, var vy: Float, val s: Float, var r: Float, val c: Color)
    val cols = LocalPal.current.confetti
    var frame by remember(trigger) { mutableIntStateOf(0) }
    val bits = remember(trigger) { mutableListOf<Bit>() }
    LaunchedEffect(trigger) { var f = 0; while (f < 110) { withFrameNanos { }; f++; frame = f } }
    if (frame >= 110) return
    Canvas(Modifier.fillMaxSize()) {
        if (bits.isEmpty()) repeat(70) { i -> bits += Bit(size.width / 2, size.height * .35f, (Random.nextFloat() - .5f) * 24f, -Random.nextFloat() * 20f - 6f, 10f + Random.nextFloat() * 12f, Random.nextFloat() * 6f, cols[i % 5]) }
        frame.let { }
        bits.forEach { b -> b.vy += .7f; b.x += b.vx; b.y += b.vy; b.r += .2f
            rotate(Math.toDegrees(b.r.toDouble()).toFloat(), Offset(b.x, b.y)) { drawRect(b.c, Offset(b.x - b.s / 2, b.y - b.s / 2), Size(b.s, b.s * .6f)) } }
    }
}

/**
 * 5.5: handgetekende cirkel om een tabnaam. Eén vloeiende penstreek (±430 ms), ±300 ms zichtbaar, dan vervagen (±220 ms): samen ±1 s.
 * Het woord wordt tijdens het tekenen iets groter en daarna weer gewoon. Een nieuwe trigger begint netjes opnieuw (geen opstapeling).
 * Bij "animaties verwijderen" (Android): geen tekenanimatie en geen vergroting, alleen kort de hele cirkel.
 */
class TabCircleState { var draw by mutableFloatStateOf(0f); var alpha by mutableFloatStateOf(0f); var scale by mutableFloatStateOf(1f) }

@Composable fun rememberTabCircle(): TabCircleState {
    val st = remember { TabCircleState() }; val ctx = LocalContext.current
    val reduced = remember { AndroidSettings.Global.getFloat(ctx.contentResolver, AndroidSettings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f }
    LaunchedEffect(Ui.circleSeq) {
        if (Ui.circleSeq == 0) return@LaunchedEffect
        if (reduced) { st.scale = 1f; st.draw = 1f; st.alpha = 1f; kotlinx.coroutines.delay(600); st.alpha = 0f; return@LaunchedEffect }
        st.draw = 0f; st.alpha = 1f; st.scale = 1f
        val t0 = withFrameNanos { it }
        while (true) {
            val ms = (withFrameNanos { it } - t0) / 1_000_000f
            val d = (ms / 430f).coerceIn(0f, 1f)
            st.draw = androidx.compose.animation.core.FastOutSlowInEasing.transform(d)
            st.scale = 1f + 0.10f * kotlin.math.sin(Math.PI * (ms / 730f).coerceIn(0f, 1f)).toFloat()      // iets groter, daarna terug
            st.alpha = if (ms < 730f) 1f else (1f - (ms - 730f) / 220f).coerceIn(0f, 1f)
            if (ms >= 950f) break
        }
        st.draw = 0f; st.alpha = 0f; st.scale = 1f
    }
    return st
}

/**
 * Tekent de licht onregelmatige ovaal om de werkelijke tekstbreedte (gemeten, dus passend in elke taal en op elke schermbreedte).
 * Bewust smal: weinig ruimte naast het woord, en onder het woord blijft hij ruim boven het streepje van het actieve tabblad.
 */
fun androidx.compose.ui.graphics.drawscope.DrawScope.drawTabCircle(tl: androidx.compose.ui.text.TextLayoutResult, st: TabCircleState, color: Color) {
    if (st.alpha <= 0f || st.draw <= 0f) return
    val left = tl.getLineLeft(0); val right = tl.getLineRight(0); val top = tl.getLineTop(0); val bottom = tl.getLineBottom(0)
    val cx = (left + right) / 2f; val cy = (top + bottom) / 2f
    val rx = (right - left) / 2f + 5.dp.toPx(); val ry = (bottom - top) / 2f + 2.dp.toPx()
    val path = androidx.compose.ui.graphics.Path(); val n = 64
    val start = Math.toRadians(-140.0); val sweep = Math.toRadians(380.0)      // iets meer dan rond: de pen sluit met een kleine overlap
    for (k in 0..n) {
        val t = k / n.toDouble(); val a = start + sweep * t
        val wob = 1.0 + 0.035 * kotlin.math.sin(3 * a + 0.6) + 0.05 * t            // licht onregelmatig, aan het eind iets naar buiten
        val x = cx + (rx * wob * kotlin.math.cos(a)).toFloat(); val y = cy + (ry * wob * kotlin.math.sin(a)).toFloat()
        if (k == 0) path.moveTo(x, y) else path.lineTo(x, y)
    }
    val pm = androidx.compose.ui.graphics.PathMeasure().apply { setPath(path, false) }
    val part = androidx.compose.ui.graphics.Path(); pm.getSegment(0f, pm.length * st.draw, part, true)
    drawPath(part, color.copy(alpha = st.alpha), style = androidx.compose.ui.graphics.drawscope.Stroke(width = 2.dp.toPx(), cap = androidx.compose.ui.graphics.StrokeCap.Round, join = androidx.compose.ui.graphics.StrokeJoin.Round))
    TabCircleDebug.last = androidx.compose.ui.geometry.Rect(cx - rx * 1.09f, cy - ry * 1.09f, cx + rx * 1.09f, cy + ry * 1.09f)
}
/** Voor de tests: het laatst getekende kader van de cirkel (in de coördinaten van de tabnaam). */
object TabCircleDebug { var last: androidx.compose.ui.geometry.Rect? = null }
