package app.habittracker

import androidx.compose.ui.draw.shadow

import androidx.compose.foundation.layout.offset

import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.keyframes
import androidx.compose.animation.core.tween
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import android.view.HapticFeedbackConstants
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.zIndex
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.geometry.Size
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.ui.composed
import androidx.compose.ui.layout.LayoutCoordinates
import kotlinx.coroutines.flow.first
import kotlin.math.cos
import kotlinx.coroutines.launch
import kotlin.math.roundToInt
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.layout.onPlaced
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitLongPressOrCancellation
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.Dp
import kotlin.math.sin

/**
 * Lang indrukken en slepen. Na het lang indrukken neemt dit gebaar alle aanrakingen over (ook het loslaten),
 * zodat lang indrukken + loslaten nooit ook nog een tik wordt (afvinken of bewerken).
 * Geeft de plek van de vinger in schermcoördinaten door (niet een verschuiving): die klopt ook als de lijst intussen meescrolt.
 * De terugroepfuncties zijn altijd de nieuwste (geen verouderde lijsten na een eerdere verplaatsing).
 */
fun Modifier.liftDrag(key: Any?, onStart: (Float) -> Unit, onMove: (Float) -> Unit, onEnd: () -> Unit, onCancel: () -> Unit, holdMs: Long? = null): Modifier = composed {
    val start by rememberUpdatedState(onStart); val move by rememberUpdatedState(onMove)
    val end by rememberUpdatedState(onEnd); val cancel by rememberUpdatedState(onCancel)
    val coords = remember { arrayOfNulls<LayoutCoordinates>(1) }
    fun rootY(local: Offset) = coords[0]?.takeIf { it.isAttached }?.localToRoot(local)?.y ?: local.y
    onGloballyPositioned { coords[0] = it }.pointerInput(key) {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false)
            val lp = if (holdMs == null) awaitLongPressOrCancellation(down.id) ?: return@awaitEachGesture else {
                // 31 dec (Techpainter: een groep verslepen vroeg te lang indrukken): een kortere, vaste wachttijd, los van de systeeminstelling;
                // bewegen (scrollen), loslaten of een ander gebaar dat de aanraking overneemt, breekt het af
                var last = down
                val early = withTimeoutOrNull(holdMs) {
                    while (true) {
                        val ev = awaitPointerEvent()
                        val ch = ev.changes.firstOrNull { it.id == down.id } ?: return@withTimeoutOrNull true
                        if (!ch.pressed || ch.isConsumed || (ch.position - down.position).getDistance() > viewConfiguration.touchSlop) return@withTimeoutOrNull true
                        last = ch
                    }
                    @Suppress("UNREACHABLE_CODE") true
                }
                if (early != null) return@awaitEachGesture
                last
            }
            start(rootY(lp.position))
            var ended = false
            try {
                while (true) {
                    val ev = awaitPointerEvent(PointerEventPass.Initial)
                    val ch = ev.changes.firstOrNull { it.id == lp.id } ?: break
                    ch.consume()
                    if (!ch.pressed) { ended = true; break }
                    move(rootY(ch.position))
                }
            } finally { if (ended) end() else cancel() }
        }
    }
}

/** 31 dec (Techpainter): zo kort hoef je een groep in Dag vast te houden om hem te verslepen (het systeem wacht 400 tot 500 ms, of langer) */
const val BLOCK_HOLD_MS = 250L

/**
 * Volledige plek van een element op het scherm, ook het deel dat buiten beeld valt. (boundsInRoot() knipt af op het zichtbare deel:
 * een half zichtbare regel kreeg dan een te klein vak, waardoor het neerzetlijntje soms ver van de vinger stond.)
 */
fun LayoutCoordinates.fullRect(): Rect = Rect(positionInRoot(), androidx.compose.ui.geometry.Size(size.width.toFloat(), size.height.toFloat()))

/**
 * Snelheid van meescrollen tijdens slepen (pixels per seconde; min = omhoog). Nul zolang de vinger niet bij de rand is;
 * binnen 80dp van de boven- of onderrand van het zichtbare deel loopt hij zacht op tot maximaal 900dp per seconde.
 */
fun edgeScrollSpeed(fingerY: Float, density: Float): Float {
    val v = Ui.viewport ?: return 0f
    val zone = 80f * density; val max = 900f * density
    val depth = when {
        fingerY < v.top + zone -> -(v.top + zone - fingerY) / zone
        fingerY > v.bottom - zone -> (fingerY - (v.bottom - zone)) / zone
        else -> 0f
    }.coerceIn(-1f, 1f)
    return depth * kotlin.math.abs(depth) * max
}

/** Te doen: afvinklijst met drie blokken (met tijd, zonder tijd, Taken). Habits maak en bewerk je in Inspiratie; taken hier. */
@Composable fun TodayScreen(onAllDone: () -> Unit) {
    val ctx = LocalContext.current; val p = LocalPal.current
    val db = AppStore.db; val rt = AppStore.rt; val now = today(); val date = Ui.selDate(); val filter = Ui.hf
    val past = date < now; val future = date > now
    if (Ui.taskEdit != null && Ui.taskEdit != "new" && db.task(Ui.taskEdit)?.active != true) Ui.taskEdit = null     // taak intussen gearchiveerd of weg

    val parts = db.todayParts(date, filter).let { pt ->          // na "Over 1 uur" of een eigen tijd voor die dag staat de regel op zijn nieuwe tijd
        Db.TodayParts(pt.untimed, pt.timed.sortedBy { Planner.shownTime(rt, it.dateOn(date), it.habit.id, it.time, db) }) }
    val list = parts.all; val (done, total) = db.progress(date, filter)     // per tijdstip één regel; alleen habits
    // 5.8 (19): afgevinkte habits staan in de groep Gedaan; even na het afvinken blijven ze nog op hun plek staan
    fun isDone(sl: Slot) = DoneMove.inDone("$date|${sl.id}", db.isChecked(sl.habit.id, sl.dateOn(date), sl.time))
    val open = Db.TodayParts(parts.untimed.filter { !isDone(it) }, parts.timed.filter { !isDone(it) })
    // 5.10 (briefing 11): in Gedaan de laatst afgevinkte bovenaan; wat geen plek in de volgorde heeft, houdt zijn eigen plek (stabiel sorteren)
    val doneSlots = (parts.timed + parts.untimed).filter { isDone(it) }.sortedBy { db.doneRank(it.dateOn(date), doneKeyHabit(it.habit.id, it.time)) }
    // 5.10: to-do's van deze dag; afgevinkt (op deze dag) staan ze in Gedaan, onder de habits, de rest blijft bij Taken
    val isDoneTask: (Task) -> Boolean = { DoneMove.inDone("$date|task:${it.id}", date in it.completions) }
    val dayTasks = db.tasksOn(date)
    val doneTasks = (dayTasks + db.completedOn(date)).distinctBy { it.id }.filter(isDoneTask).sortedBy { db.doneRank(date, doneKeyTask(it.id)) }
    val openTasks = dayTasks.filter { !isDoneTask(it) }
    val scope = rememberCoroutineScope(); val reduced = rememberReducedMotion()
    ExportReminder()                                              // 5.8: rustige herinnering als de laatste export > 30 dagen geleden is
    // 5.10: Leef vandaag als (alleen op de echte vandaag). In de eigen dag, na eerder een persoon: alleen de knop "Leef als [naam]".
    val trying = if (date == now) db.overridePerson(now) else null
    // 5.13 (gelijk aan web, 19 dec): wisselen tussen Jezelf en een persoon zoals het menu van Apple TV (zie [TvSwap])
    val tvScope = rememberCoroutineScope(); val tvReduced = rememberReducedMotion()
    Box(Modifier.tvBar()) {
    PersonaBar(trying, if (date == now) db.lastPerson() else null, db.lang,
        onMe = { TvSwap.run(tvScope, tvReduced) { AppStore.dbRaw.endOverride(); Ui.commit(ctx) } },
        onBack = { val lp = AppStore.dbRaw.lastPerson() ?: return@PersonaBar; TvSwap.run(tvScope, tvReduced) { AppStore.dbRaw.startOverride(lp.id, now); Ui.commit(ctx) } },
        onDismiss = { AppStore.dbRaw.endOverride(clearLast = true); Ui.commit(ctx); Ui.scope?.launch { Ui.toast(tr("ov_toast_off")) } })
    }
    // 5.10 (briefing 7): staan er habits van een gepauzeerde categorie gepland, dan één regel boven de voortgangsbalk; tikken opent Instellingen
    db.pausedToday(date)?.let { pz ->
        Row(Modifier.fillMaxWidth().padding(bottom = 8.dp).heightIn(min = 48.dp).clip(RoundedCornerShape(10.dp)).background(p.chipBg)
            .clickable(role = Role.Button) {
                // 5.12 (gelijk aan web): naar Habits, naar de eerste gepauzeerde map
                AppStore.db.folders.firstOrNull { it.paused }?.let { f -> f.expanded = true; InspoDrag.justAdded = f.id }; Ui.openTab(1)
            }.padding(horizontal = 10.dp, vertical = 6.dp).testTag("pauze-regel"), verticalAlignment = Alignment.CenterVertically) {
            Body(trn("category_paused_banner", pz.hidden, pz.names.joinToString(", ")), 13.sp)
        }
    }
    // één regel: filtertrechter (met chip zolang er een filter actief is), dan de voortgangsbalk, rechts de voortgang in cijfers
    Row(Modifier.padding(bottom = if (past || future) 6.dp else 8.dp), verticalAlignment = Alignment.CenterVertically) {
        FilterButton("today")
        ProgressBar(done, total, Modifier.weight(1f).padding(horizontal = 6.dp))
        if (db.settings.paused) Muted(tr("paused_no_reminders"), 12.sp, Modifier.padding(end = 8.dp))
        if (total > 0) Text("$done/$total", color = if (done == total) p.chipText else photoText(p.muted), style = photoShadow(), fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(end = 2.dp).semantics { contentDescription = if (date == now) tr("0_of_1_done_today", done, total) else tr("0_of_1_done", done, total) })
    }
    // 5.13 (gelijk aan web, 21 dec): de gekozen mappen als kleine chips onder de voortgangsbalk, zodat ze er nooit overheen vallen
    FilterChip("today", Modifier.offset(y = (-2).dp).padding(bottom = 6.dp))
    // andere dag: korte uitleg; in de toekomst kijk je alleen vooruit
    if (past || future) Box(Modifier.fillMaxWidth().padding(bottom = 10.dp).clip(RoundedCornerShape(10.dp)).background(p.chipBg).padding(horizontal = 10.dp, vertical = 6.dp)
        .semantics { liveRegion = LiveRegionMode.Polite }) {
        val d = Days.long(date, now, db.lang)
        Body(if (past) tr("you_are_editing_0", d) else tr("you_are_looking_ahead_to_0", d), 13.sp)
    }
    // 31 dec (Techpainter): staat direct op de foto, dus wit als die te donker is
    if (list.isEmpty()) Text(if (db.habits.none { it.active }) tr("no_habits_planned_yet_pick_habits")
        else if (date == now) tr("no_habits_planned_for_today") else tr("no_habits_planned_for_this_day"), color = photoText(p.muted), style = photoShadow(), fontSize = 15.sp, lineHeight = 20.sp,
        modifier = Modifier.padding(vertical = 12.dp, horizontal = 4.dp).testTag("niets-gepland"))
    val toggled: (Slot, Boolean) -> Unit = { sl, nowDone ->
        if (nowDone && date == now && trying == null) Planner.dismiss(rt, sl.habit.id, sl.time)
        DoneMove.moved(scope, "$date|${sl.id}", nowDone, reduced)
        val allDone = db.progress(date, ALL).let { it.first == it.second && it.second > 0 }
        Ui.commit(ctx)
        if (nowDone && allDone && date == now) onAllDone()
    }
    // 5.12: afspraken uit de agenda-apps van dit toestel (live; niet in Leef vandaag als)
    LaunchedEffect(Agenda.on) { Agenda.watch(ctx) }
    val agenda = if (trying != null) emptyList() else remember(date, Agenda.version, Agenda.on, Ui.clock) { Agenda.itemsOn(ctx, date) }
    TodayList(open, parts, doneSlots, date, !future, toggled, showTasks = date >= now, readOnly = trying != null, openTasks = openTasks, doneTasks = doneTasks, allTasks = dayTasks, agenda = agenda)
    // 5.13 (gelijk aan web, 19 en 20 dec): onder Leef als één kleine regel met je eigen afspraken van vandaag; een tik brengt je naar Jezelf
    if (trying != null) {
        val appts = remember(date, Agenda.version, Agenda.on, Ui.clock) { Agenda.itemsOn(ctx, date).size }
        // 22 dec (Techpainter): leesbaar op een foto: wit op een te donkere foto, anders donkergroen; in donker met een donkere schaduw
        val onDark = Frost.clashes(p); val photoOn = Frost.img != null && Frost.pct > 0f
        if (appts > 0) Text(tr("myself_line_0", if (appts == 1) tr("myself_appt_1") else tr("myself_appts_0", appts)) + " ›",
            color = if (onDark) photoText(p.sage, strong = true) else if (photoOn && !p.dark) TAB_DARK_GREEN else p.sage, fontSize = 13.sp,
            style = if (onDark) photoShadow() else if (photoOn) androidx.compose.ui.text.TextStyle(shadow = androidx.compose.ui.graphics.Shadow(if (p.dark) Color(0x80000000) else Color(0x80FFFFFF), androidx.compose.ui.geometry.Offset(0f, 1.5f), 5f)) else androidx.compose.ui.text.TextStyle.Default,
            fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth().padding(top = 14.dp).clip(RoundedCornerShape(8.dp)).clickable(role = Role.Button) { TvSwap.run(tvScope, tvReduced) { AppStore.dbRaw.endOverride(); Ui.commit(ctx) } }
                .padding(8.dp).testTag("mezelf-regel"))
    }
    // 5.5: de uitleg staat er alleen tijdens de eerste 5 keer dat de app wordt geopend; wie 5.4 al had, ziet hem niet meer
    if (AppStore.introThisOpening) {      // 22 dec: gelijk met "Nog niets gedaan"; op een te donkere foto wit (Techpainter)
        Text(tr("day_hint_short"), color = photoText(p.muted), fontSize = 11.sp, lineHeight = (11 * 1.35f).sp, style = photoShadow(),
            modifier = Modifier.padding(start = 26.dp, top = 6.dp))
    }
}

/**
 * Voortgangsbalk. Verstopt extraatje: 3 seconden ingedrukt houden zet de regenboogmodus aan (blijft na loslaten);
 * nog eens 3 seconden zet hem weer uit. De stand wordt bewaard.
 */
@Composable private fun ProgressBar(done: Int, total: Int, modifier: Modifier = Modifier) {
    val p = LocalPal.current; val ctx = LocalContext.current; val view = LocalView.current
    val rainbow = AppStore.db.settings.rainbow
    val colors = remember { listOf(Color(0xFFE85D75), Color(0xFFF29E4C), Color(0xFFF1D45B), Color(0xFF6CC48A), Color(0xFF4FA3E0), Color(0xFF8A7BD8), Color(0xFFC77DD1)) }
    // ruimer tikvlak dan de dunne balk zelf; een korte tik of scrollen doet niets
    Box(modifier.fillMaxWidth().height(22.dp).pointerInput(Unit) {
        awaitEachGesture {
            awaitFirstDown(requireUnconsumed = false)
            val released = withTimeoutOrNull(3000L) { waitForUpOrCancellation(); true }
            if (released == null) {                                   // 3 seconden vastgehouden
                val db = AppStore.db; db.settings.rainbow = !db.settings.rainbow; Ui.commit(ctx); Feedback.haptic(view)
                Ui.say(if (db.settings.rainbow) tr("rainbow_mode_on") else tr("rainbow_mode_off"), 2000)      // 5.6: 2 seconden
                waitForUpOrCancellation()
            }
        }
    }.semantics { contentDescription = tr("progress"); stateDescription = "$done/$total" }, contentAlignment = Alignment.Center) {
        // 5.13 (gelijk aan web, 20 dec): een glazen buisje: doorzichtige goot met schaduw binnenin, glanzende vulling met een licht randje bovenin
        Box(Modifier.fillMaxWidth().height(10.dp).drawBehind {
            val r = CornerRadius(size.height / 2); val px = 1.dp.toPx()
            drawRoundRect(if (p.dark) Color.White.copy(alpha = .06f) else Color.White.copy(alpha = .35f), cornerRadius = r)
            clipPath(Path().apply { addRoundRect(androidx.compose.ui.geometry.RoundRect(0f, 0f, size.width, size.height, r)) }) {
                drawRect(Brush.verticalGradient(listOf(if (p.dark) Color.Black.copy(alpha = .6f) else Color(0x40281E0F), Color.Transparent), 0f, 3.5f * px), size = Size(size.width, 3.5f * px))
                drawRect(if (p.dark) Color.White.copy(alpha = .08f) else Color.White.copy(alpha = .6f), Offset(0f, size.height - px), Size(size.width, px))
                if (total > 0 && done > 0) {
                    val w = (size.width * done / total).coerceAtMost(size.width)
                    clipPath(Path().apply { addRoundRect(androidx.compose.ui.geometry.RoundRect(0f, 0f, w, size.height, r)) }) {
                        if (rainbow) drawRect(Brush.horizontalGradient(colors, 0f, size.width), size = Size(w, size.height))
                        else drawRect(Brush.verticalGradient(0f to lerp(p.sage, Color.White, .3f), .55f to p.sage, 1f to lerp(p.sage, Color.Black, .15f), startY = 0f, endY = size.height)      /* 22 dec: salie, als de tabnamen */, size = Size(w, size.height))
                        drawRect(Color.White.copy(alpha = .6f), size = Size(w, 1.5f * px))
                        drawRect(Color.Black.copy(alpha = .12f), Offset(0f, size.height - 1.5f * px), Size(w, 1.5f * px))
                    }
                }
            }
        })
    }
}

/**
 * Drie blokken in de volgorde van [Settings.blocks]: habits met tijd (één kader, op tijd, niet los te verslepen), habits zonder tijd
 * (los te verslepen binnen hun blok) en Taken (alleen vandaag; los te verslepen binnen de actieve taken).
 * Een heel blok verplaats je door het kader met tijden of de kop "Taken" lang in te drukken; het blok zonder tijd schuift dan vanzelf mee.
 * Een lijntje in de accentkleur toont de neerzetplek.
 */
@Composable private fun TodayList(parts: Db.TodayParts, full: Db.TodayParts, done: List<Slot>, date: String, canCheck: Boolean, toggled: (Slot, Boolean) -> Unit, showTasks: Boolean,
                                  openTasks: List<Task>, doneTasks: List<Task>, allTasks: List<Task>, readOnly: Boolean = false, agenda: List<AgItem> = emptyList()) {
    val p = LocalPal.current; val ctx = LocalContext.current; val view = LocalView.current; val db = AppStore.db
    val density = androidx.compose.ui.platform.LocalDensity.current
    // plekken op het scherm, altijd gemeten op de vaste buitenkant (nooit op de meebewegende, gesleepte laag)
    val rows = remember { mutableStateMapOf<String, Rect>() }          // regels (habits zonder tijd: slot-id, taken: "task:id")
    val blockRects = remember { mutableStateMapOf<String, Rect>() }
    var origin by remember { mutableStateOf(Offset.Zero) }
    var dragId by remember { mutableStateOf<String?>(null) }           // gesleepte regel of "block:naam"
    var fingerY by remember { mutableFloatStateOf(0f) }                // vinger, in schermcoördinaten
    var grab by remember { mutableFloatStateOf(0f) }                   // afstand vinger – bovenkant van het item bij het oppakken
    var startY by remember { mutableFloatStateOf(0f) }                 // vinger bij het oppakken (meescrollen pas na echt bewegen)
    var target by remember { mutableStateOf<(() -> Pair<Int, Float>?)?>(null) }   // dé neerzetberekening van de huidige sleep
    val gap = 12.dp; val half = with(density) { gap.toPx() / 2f }; val rowGap = with(density) { 3.dp.toPx() }
    val tasks = openTasks                  // 5.8: de to-do's van de gekozen dag (met tijd eerst); 5.10: alleen de open, de afgevinkte staan in Gedaan
    val visible = db.settings.blocks.filter { when (it) { "timed" -> parts.timed.isNotEmpty() || agenda.isNotEmpty() || openTasks.any { it.dueTime != null }; "untimed" -> parts.untimed.isNotEmpty(); "done" -> true;          // 5.13 (gelijk aan web): Gedaan staat er altijd, leeg met een korte regel
 else -> showTasks } }

    /**
     * Meetpunt van het gesleepte item (volgt alleen de vinger, ook tijdens meescrollen): omhoog de bovenrand, omlaag de onderrand.
     * Het item wisselt van plek zodra die rand over het midden van de buur gaat; ook een hoog blok dat je aan de kop sleept.
     */
    fun probe(r: Rect): Float { val top = fingerY - grab; return when { top < r.top -> top; top > r.top -> top + r.height; else -> r.center.y } }
    /**
     * Neerzetplek binnen een lijst regels: index tussen de andere regels en de hoogte van het lijntje (de dichtstbijzijnde naad bij de vinger).
     * Eén berekening voor het lijntje én het neerzetten, zodat ze nooit van elkaar verschillen.
     */
    fun dropIn(ids: List<String>, id: String): Pair<Int, Float>? {
        val r = rows[id] ?: return null; val cy = fingerY            // losse regels: het lijntje volgt de vinger zelf (staat altijd vlak bij de vinger)
        val others = ids.filter { it != id && rows[it] != null }
        val idx = others.count { rows[it]!!.center.y < cy }
        val y = when { others.isEmpty() -> r.top; idx > 0 -> rows[others[idx - 1]]!!.bottom - rowGap; else -> rows[others[0]]!!.top - rowGap }
        return idx to y
    }
    fun dropBlock(b: String): Pair<Int, Float>? {
        val r = blockRects[b] ?: return null; val cy = probe(r)
        val others = visible.filter { it != b && blockRects[it] != null }
        val idx = others.count { blockRects[it]!!.center.y < cy }
        val y = when { others.isEmpty() -> r.top; idx > 0 -> blockRects[others[idx - 1]]!!.bottom + half; else -> blockRects[others[0]]!!.top - half }
        return idx to y
    }
    fun placeBlock(b: String, idx: Int) {
        val others = visible.filter { it != b }; db.moveBlocks(others.toMutableList().apply { add(idx.coerceIn(0, size), b) }); AppStore.introAct(); Ui.commit(ctx); Feedback.haptic(view)
    }
    fun reset() { dragId = null; target = null; Ui.dragTarget = null }
    /** Begin van een sleep: [rect] = vaste plek van het item, [calc] = de neerzetberekening. */
    fun start(id: String, y: Float, rect: Rect?, calc: () -> Pair<Int, Float>?) {
        dragId = id; fingerY = y; startY = y; grab = y - (rect?.top ?: y); target = calc; Ui.dragTarget = calc()?.first
        view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
    }
    fun move(y: Float) { fingerY = y; Ui.dragTarget = target?.invoke()?.first }
    /** Sleepgebaar: vinger volgen; bij loslaten neerzetten op precies de plek van het lijntje. */
    fun dragOf(id: String, rect: () -> Rect?, calc: () -> Pair<Int, Float>?, holdMs: Long? = null, drop: (Int) -> Unit) = Modifier.liftDrag(id,
        onStart = { start(id, it, rect(), calc) }, onMove = { move(it) },
        onEnd = { calc()?.let { (i, _) -> drop(i) }; reset() }, onCancel = { reset() }, holdMs = holdMs)
    /** Sleepgebaar voor een heel blok. 31 dec (Techpainter): al na kort vasthouden ([BLOCK_HOLD_MS]). */
    fun blockDrag(b: String) = dragOf("block:$b", { blockRects[b] }, { dropBlock(b) }, BLOCK_HOLD_MS) { i -> if (i != visible.indexOf(b)) placeBlock(b, i) }
    /** Toegankelijk alternatief voor blokslepen (TalkBack): blok omhoog of omlaag. */
    fun blockActions(b: String, name: String): List<CustomAccessibilityAction> {
        val i = visible.indexOf(b); val out = mutableListOf<CustomAccessibilityAction>()
        if (i > 0) out += CustomAccessibilityAction(tr("move_block_0_up", name)) { placeBlock(b, i - 1); true }
        if (i in 0 until visible.lastIndex) out += CustomAccessibilityAction(tr("move_block_0_down", name)) { placeBlock(b, i + 1); true }
        return out
    }
    /** Binnenste laag van een item: schuift mee met de vinger (zichtbare plek = vinger – grijppunt). */
    fun Modifier.lifted(id: String, rect: () -> Rect?) = graphicsLayer {
        if (dragId == id) { val r = rect(); translationY = if (r == null) 0f else fingerY - grab - r.top }      // 5.0: geen schaduw of vergroting
    }

    // meescrollen: zolang de vinger bij de boven- of onderrand van het zichtbare deel is, schuift de lijst rustig mee
    // (pas als de vinger echt bewogen heeft: alleen lang indrukken vlak bij de rand scrolt nog niet)
    val slop = with(density) { 12.dp.toPx() }
    fun speed() = if (kotlin.math.abs(fingerY - startY) < slop) 0f else edgeScrollSpeed(fingerY, density.density)
    LaunchedEffect(dragId) {
        if (dragId == null) return@LaunchedEffect
        var last = 0L
        while (true) {
            val v = speed()
            if (v == 0f) { last = 0L; snapshotFlow { speed() != 0f }.first { it }; continue }
            val now = withFrameNanos { it }
            val dt = if (last == 0L) 0f else ((now - last) / 1e9f).coerceAtMost(0.05f); last = now
            if (dt == 0f) continue
            val sc = Ui.scroll ?: break
            if (sc.dispatchRawDelta(v * dt) == 0f) { last = 0L; val y = fingerY; snapshotFlow { fingerY }.first { it != y } }   // rand van de lijst bereikt
            else { withFrameNanos { }; Ui.dragTarget = target?.invoke()?.first }      // na de nieuwe meting: lijntje en neerzetplek bijwerken
        }
    }

    @Composable fun Untimed(sl: Slot) {
        val k = sl.id; val ids = parts.untimed.map { it.id }; val i = ids.indexOf(k)
        fun place(to: Int) {                                          // to = index tussen de andere regels
            val others = parts.untimed.filter { it.id != k }
            db.placeToday(sl.habit.id, others.getOrNull(to)?.habit?.id, others.getOrNull(to - 1)?.habit?.id); AppStore.introAct(); Ui.commit(ctx); Feedback.haptic(view)
        }
        val tName = tr("without_time")
        // 22 dec: de veer op het buitenste vak (dat schuift in de kolom); op het binnenste vak zag hij nooit dat de regel opschoof
        Box(Modifier.springPlace(dragId == null).zIndex(if (dragId == k) 1f else 0f).onGloballyPositioned { rows[k] = it.fullRect() }
            .then(if (readOnly) Modifier else dragOf(k, { rows[k] }, { dropIn(ids, k) }) { to -> if (to != i) place(to) })          // 5.10: Leef vandaag als: de volgorde van de persoon staat vast
            .semantics { customActions = buildList {
                if (!readOnly && i > 0) add(CustomAccessibilityAction(tr("move_up")) { place(i - 1); true })
                if (!readOnly && i < ids.lastIndex) add(CustomAccessibilityAction(tr("move_down")) { place(i + 1); true })
                addAll(blockActions("untimed", tName))
            } }
        ) { Box(Modifier.lifted(k) { rows[k] }.doneFade(date, sl)) { TodayCard(sl, date, canCheck, framed = true, iconSlot = parts.untimed.any { !it.habit.icon.isNullOrEmpty() }, readOnly = readOnly) { toggled(sl, it) } } }
    }

    Box(Modifier.fillMaxWidth().onGloballyPositioned { origin = it.positionInRoot() }
        .drawWithContent {
            drawContent()
            if (dragId != null) target?.invoke()?.let { (_, y0) ->   // neerzetplek: een lijntje in de accentkleur, nooit binnen het kader
                val y = y0 - origin.y
                drawLine(p.acc, Offset(8.dp.toPx(), y), Offset(size.width - 8.dp.toPx(), y), 3.dp.toPx(), StrokeCap.Round)
            }
        }) {
        Column(Modifier.fillMaxWidth()) {
            // 22 dec (Techpainter: bij afvinken versprongen de balkjes): een groep die leeg raakt (bijv. de laatste geplande habit naar Gedaan)
            // krimpt nu met dezelfde veer weg in plaats van ineens te verdwijnen; de ruimte ervoor krimpt mee
            val reducedB = rememberReducedMotion()
            db.settings.blocks.forEach { b -> key(b) {
                val bi = visible.indexOf(b)
                androidx.compose.animation.AnimatedVisibility(bi >= 0,
                    enter = if (reducedB) androidx.compose.animation.EnterTransition.None else androidx.compose.animation.expandVertically(DoneMove.spring(), expandFrom = Alignment.Top) + androidx.compose.animation.fadeIn(tween(DoneMove.FADE)),
                    exit = if (reducedB) androidx.compose.animation.ExitTransition.None else androidx.compose.animation.shrinkVertically(DoneMove.spring(), shrinkTowards = Alignment.Top) + androidx.compose.animation.fadeOut(tween(DoneMove.FADE))) {
                Column(Modifier.fillMaxWidth()) {
                    val gapNow by androidx.compose.animation.core.animateDpAsState(if (bi > 0) gap else 0.dp, if (reducedB) tween(0) else DoneMove.spring(), label = "ruimte")
                    Spacer(Modifier.height(gapNow))
                    val bi = maxOf(bi, 0)

                    // het blok met de gesleepte regel ligt bovenop de andere blokken
                    val front = dragId == "block:$b" || (b == "tasks" && dragId?.startsWith("task:") == true) || (b == "untimed" && parts.untimed.any { it.id == dragId })
                    // 5.8: groepen groeien en krimpen zacht mee als een habit naar of uit Gedaan gaat (de rest schuift mee)
                    SideEffect { TvSwap.blocks = visible.size }
                    val outer = Modifier.fillMaxWidth().tvBlock(bi).zIndex(if (front) 1f else 0f).onGloballyPositioned { blockRects[b] = it.fullRect() }
                        .animateContentSize(DoneMove.spring())
                    val inner = Modifier.fillMaxWidth().lifted("block:$b") { blockRects[b] }
                    /** 5.13 (gelijk aan web, 19 en 20 dec): kop van een habitgroep als greepje (tik = in- of uitklappen, ingedrukt houden = slepen), zonder
                     *  tellertje; ingeklapt een regel met de iconen van de habits. De naam en de voortgang blijven er voor de schermlezer bij. */
                    @Composable fun GroupHeader(title: String, slots: List<Slot>, open: Boolean, drag: Modifier, onToggle: () -> Unit) {
                        val n = slots.count { db.isChecked(it.habit.id, it.dateOn(date), it.time) }
                        val icons = slots.mapNotNull { it.habit.icon?.takeIf { i -> i.isNotEmpty() } }.distinct()
                        GripHeader(title, "$n/${slots.size}", tr("0_of_1_done", n, slots.size), open, drag, blockActions(b, title), icons, slots.size - icons.size, onToggle)
                    }
                    when (b) {
                        // het hele blok (kop en kader) is de sleepgreep, zoals eerder het kader
                        "timed" -> Box(outer.then(blockDrag(b))) {
                            Column(inner) {
                                val open = db.settings.timedOpen
                                GroupHeader(tr("scheduled"), full.timed, open, Modifier) { db.settings.timedOpen = !open; Ui.commit(ctx) }
                                // 5.12: hele-dag-afspraken uit je agenda als smalle regel boven de geplande habits
                                // 22 dec (Techpainter): hebben de habits een icoon, dan staat het kalendericoon in hetzelfde icoonvak (namen op één lijn);
                                // zonder iconen bij de habits heeft alleen de afspraak een icoon en schuift er verder niets op
                                val agSlot = parts.timed.any { !it.habit.icon.isNullOrEmpty() }
                                if (open) for (a in agenda.filter { it.allDay }) key("ag:" + a.key) { AgendaAllDay(a, agSlot) }
                                val timedAgenda = agenda.filter { !it.allDay }
                                // regels op volgorde van tijd: habits, to-do's met een tijd en afspraken door elkaar; en waar de nu-lijn valt (alleen vandaag)
                                // 5.13 (gelijk aan web, 19 dec): to-do's met een tijd staan hier met de chip To-do; de volgorde wijzig je alleen met de tijd
                                fun minOf(t: String?) = if (t != null && Regex("^\\d\\d:\\d\\d$").matches(t)) t.substring(0, 2).toInt() * 60 + t.substring(3).toInt() else 0
                                val entries = buildList {
                                    parts.timed.forEach { sl ->
                                        val on = sl.dateOn(date)
                                        val t = Planner.shownTime(AppStore.rt, on, sl.habit.id, sl.time, db) ?: sl.time ?: ""
                                        add(TimedEntry.Hab(sl, t, minOf(t) - if (on < date) 1440 else 0))
                                    }
                                    for (t in tasks) if (t.dueTime != null) add(TimedEntry.Todo(t, minOf(t.dueTime)))      // 30 dec: ook tijdens bewerken op zijn plek
                                    for (a in timedAgenda) add(TimedEntry.Ag(a, minOf(a.start)))
                                }.sortedBy { it.min }
                                val nowMin = rememberMinute()
                                val nowHm = if (date == today()) "%02d:%02d".format(nowMin / 60, nowMin % 60) else null
                                val nowAt = if (nowHm == null) -1 else entries.count { it.min <= nowMin }
                                if (open && nowAt == 0 && entries.isNotEmpty()) Box(Modifier.padding(bottom = 6.dp)) { NowLine(nowHm!!) }
                                if (open && entries.isNotEmpty()) Column(Modifier.fillMaxWidth().padding(bottom = 4.dp).glassCard(p, RoundedCornerShape(16.dp), p.surface)      // 22 dec: ruimte voor het schaduwrandje onderaan (anders viel het weg)
                                   
                                    .semantics { contentDescription = tr("habits_with_a_time"); customActions = blockActions(b, tr("with_time")) }
                                    // 22 dec (wens van Techpainter): ook de bovenste habit krijgt het lichte randje bovenin (over de rij heen getekend)
                                    .drawWithContent { drawContent(); drawRect(Color.White.copy(alpha = if (p.dark) .13f else .6f), size = androidx.compose.ui.geometry.Size(size.width, 1.5f.dp.toPx())) }
                                    .animateContentSize(DoneMove.spring())) {      // 5.9: kader krimpt met dezelfde veer, de regel blijft zichtbaar tijdens het schuiven
                                    // 5.6.2: één besluit voor de hele groep; 22 dec: een afspraak heeft altijd een icoon, dus dan ook een icoonvak
                                    val timedSlot = agSlot
                                    // 5.12: afspraken uit je agenda op hun tijd tussen de habits (alleen lezen, tellen niet mee)
                                    // 5.13 (gelijk aan web, 20 dec): tussen geplande habits een ingedrukte lijn tot de randen; de nu-lijn staat op de grens tussen
                                    // twee regels (neemt geen ruimte in), of boven of onder het kader (zie hieronder)
                                    var idx = 0
                                    @Composable fun entry(nowHere: Boolean, content: @Composable () -> Unit) {
                                        val i = idx++
                                        Box(Modifier.fillMaxWidth().springPlace(dragId == null)) {          // de veer op de hele regel (met lijn)
                                            if (i > 0 && !nowHere) TimedDivider()
                                            content()
                                            if (i > 0 && nowHere) Box(Modifier.align(Alignment.TopStart).offset(y = (-9).dp).zIndex(3f)) { NowLine(nowHm!!) }
                                        }
                                    }
                                    // de sleutel om de hele regel (buiten de keuze habit/afspraak), zodat een regel die opschuift dezelfde blijft en kan veren
                                    for (e in entries) key(when (e) { is TimedEntry.Hab -> e.sl.id; is TimedEntry.Todo -> "ttask:" + e.t.id; is TimedEntry.Ag -> "ag:" + e.a.key }) {
                                        entry(idx == nowAt) {
                                            when (e) {
                                                is TimedEntry.Hab -> Box(Modifier.doneFade(date, e.sl)) { TodayCard(e.sl, date, canCheck, framed = false, iconSlot = timedSlot, readOnly = readOnly) { toggled(e.sl, it) } }
                                                is TimedEntry.Ag -> AgendaRow(e.a, timedSlot)
                                                is TimedEntry.Todo -> TimedTask(e.t, date, timedSlot)
                                            }
                                        }
                                    }
                                }
                                if (open && nowAt == entries.size && entries.isNotEmpty()) Box(Modifier.padding(top = 6.dp, bottom = 2.dp)) { NowLine(nowHm!!) }
                            }
                        }
                        // hier alleen de kop als sleepgreep: de regels zelf versleep je los binnen de groep
                        "untimed" -> Box(outer) { Column(inner) {
                            val open = db.settings.untimedOpen
                            GroupHeader(tr("unscheduled"), full.untimed, open, blockDrag(b)) { db.settings.untimedOpen = !open; Ui.commit(ctx) }
                            if (open) for (sl in parts.untimed) key(sl.id) { Untimed(sl) }
                        } }
                        // 22 dec (wens van Techpainter): de groep Gedaan wordt bij afvinken niet meer even onzichtbaar (alleen de regel zelf komt binnen)
                        "done" -> Box(outer) { Column(inner) {
                            val dOpen = DoneMove.open
                            FoldHeader(tr("done_group"), "${done.size + doneTasks.size}", dOpen, blockDrag(b), blockActions(b, tr("done_group")),
                                badgeDesc = "${done.size + doneTasks.size}", day = true) { DoneMove.open = !dOpen }
                            if (dOpen && done.isEmpty() && doneTasks.isEmpty()) {
                                // 22 dec (Techpainter): op een te donkere foto wit, anders met een foto de gewone tekstkleur (beter leesbaar dan grijs)
                                val onDarkE = Frost.clashes(p); val photoE = Frost.img != null && Frost.pct > 0f
                                Text(tr(if (date == today()) "day_done_empty" else "day_done_empty_day"), color = if (onDarkE) photoText(p.ink, strong = true) else if (photoE) p.ink else p.muted, fontSize = 14.sp, lineHeight = 20.sp,
                                    style = if (onDarkE) photoShadow() else if (photoE) androidx.compose.ui.text.TextStyle(shadow = androidx.compose.ui.graphics.Shadow(if (p.dark) Color(0x66000000) else Color(0x80FFFFFF), androidx.compose.ui.geometry.Offset(0f, 1.5f), 4f)) else androidx.compose.ui.text.TextStyle.Default,
                                    modifier = Modifier.padding(start = 26.dp, end = 4.dp, top = 2.dp, bottom = 8.dp).testTag("gedaan-leeg")) }
                            if (dOpen) Column(Modifier.fillMaxWidth().semantics { contentDescription = tr("habits_done") }) {
                                val slot = done.any { !it.habit.icon.isNullOrEmpty() }
                                for (sl in done) key("d:" + sl.id) {
                                    Box(Modifier.springPlace(dragId == null).padding(bottom = 6.dp).doneFade(date, sl)) { TodayCard(sl, date, canCheck, framed = true, iconSlot = slot, readOnly = readOnly) { toggled(sl, it) } }
                                }
                                for (t in doneTasks) key("dt:" + t.id) { Box(Modifier.springPlace(dragId == null).padding(bottom = 6.dp)) { DoneTaskRow(t, date, slot) } }
                            }
                        } }
                        else -> Box(outer) {
                            Column(inner) {
                                val ids = tasks.filter { it.dueTime == null }.map { "task:${it.id}" }      // 5.8: alleen to-do's zonder tijd zijn te verslepen
                                // 22 dec (Techpainter): to-do's op één lijn met de habits: met een icoonvak als habits in Dag een icoon hebben
                                val taskSlot = (parts.timed + parts.untimed).any { !it.habit.icon.isNullOrEmpty() }
                                TasksSection(tasks, date, all = allTasks, iconSlot = taskSlot, headerDrag = blockDrag(b), headerActions = blockActions(b, tr("tasks_title")),
                                    rowOuter = { task ->
                                        val k = "task:${task.id}"; val i = ids.indexOf(k)
                                        val m = Modifier.zIndex(if (dragId == k) 1f else 0f).onGloballyPositioned { rows[k] = it.fullRect() }
                                        if (task.dueTime != null) m
                                        else m.then(dragOf(k, { rows[k] }, { dropIn(ids, k) }) { to -> if (to != i) { db.moveTask(task.id, to); Ui.commit(ctx); Feedback.haptic(view) } })
                                    },
                                    rowInner = { task -> val k = "task:${task.id}"; Modifier.lifted(k) { rows[k] } })
                            }
                        }
                    }
                
                } }
            } }
        }
    }
}

/* ---------------- 5.8 (19): Gedaan ---------------- */

/** Eén duur en één curve voor het verplaatsen naar en uit Gedaan (zelfde als het paneel van de zoekbalk). */
val PanelEasing = androidx.compose.animation.core.CubicBezierEasing(.22f, 1f, .36f, 1f)

/**
 * Overgang naar en uit Gedaan (5.9, briefing 1.1, gelijk aan web). Afvinken: de regel krijgt op zijn plek een korte schaalpuls
 * (1 → 1,04 → 0,98 → 1) en faadt tegelijk uit in [FADE] ms; de andere regels blijven dan staan. Daarna staat hij in Gedaan en verschijnt
 * daar met een fade en schaal 0,96 → 1, terwijl de regels eronder met een veer (stijfheid 400, demping 0,8) omhoog schuiven.
 * Terugzetten: hetzelfde, omgekeerd; de habit verschijnt direct op zijn plek. Met "animaties uit": meteen de eindstand.
 */
object DoneMove {
    const val FADE = 260
    var open by mutableStateOf(false)          // 22 dec (wens van Techpainter): Gedaan staat standaard dicht
    /** Regels die nog op hun oude plek uitfaden. */
    val pending = mutableStateMapOf<String, String>()
    val arrived = mutableStateMapOf<String, Boolean>()
    fun <T> spring() = androidx.compose.animation.core.spring<T>(dampingRatio = 0.8f, stiffness = 400f)
    fun inDone(key: String, checked: Boolean) = if (pending.containsKey(key)) !checked else checked
    /** 5.13 (gelijk aan web): afvinken laat de regel eerst [HOLD] ms staan (de afgeronde stand is goed te zien); terugzetten gaat meteen. */
    const val HOLD = 700
    /** 5.13 (gelijk aan web, 19 dec): eerst duidelijk naar achteren zakken (kleiner, licht wazig, vervagen). */
    const val LEAVE = 360
    fun moved(scope: kotlinx.coroutines.CoroutineScope, key: String, nowDone: Boolean, reduced: Boolean) {
        if (reduced) { pending.remove(key); return }
        if (pending.containsKey(key)) { pending.remove(key); return }        // tweede tik tijdens het terugtrekken: blijft staan
        val token = Any(); tokens[key] = token
        scope.launch {
            try {
                if (nowDone) { pending[key] = "hold"; kotlinx.coroutines.delay(HOLD.toLong()); if (tokens[key] !== token || pending[key] != "hold") return@launch }
                // 22 dec (wens van Techpainter): pas weghalen als het uitfaden echt klaar is (anders ging de regel ineens uit)
                pending[key] = "leave"; kotlinx.coroutines.delay(LEAVE + 90L)
                if (tokens[key] !== token || pending[key] != "leave") return@launch
                pending.remove(key); arrived[key] = true
                kotlinx.coroutines.delay(FADE + 80L); arrived.remove(key)
            } finally {
                // 30 dec (Techpainter: terug naar Dag verdween een afgevinkte habit opnieuw en bleef er een leeg blokje): wissel je van tab
                // terwijl de regel nog wegzakt, dan stopt deze beweging; de regel staat dan meteen op zijn nieuwe plek
                if (tokens[key] === token) { pending.remove(key); arrived.remove(key); tokens.remove(key) }
            }
        }
    }
    private val tokens = HashMap<String, Any>()
    fun state(date: String, sl: Slot): String? { val k = "$date|${sl.id}"; return if (pending[k] == "leave") "leave" else if (arrived[k] == true) "arrive" else null }
}

/**
 * Verschuift een regel met een veer naar zijn nieuwe plek in de kolom (zoals FLIP op web). Een regel die net verschijnt, staat meteen
 * op zijn plek; regels die niet verschuiven, bewegen niet. Uit tijdens slepen en bij "animaties uit".
 */
@Composable fun Modifier.springPlace(enabled: Boolean = true): Modifier {
    val reduced = rememberReducedMotion(); val scope = rememberCoroutineScope()
    val anim = remember { arrayOfNulls<Animatable<Float, androidx.compose.animation.core.AnimationVector1D>>(1) }
    var target by remember { mutableFloatStateOf(Float.NaN) }
    return this.onPlaced { target = it.positionInParent().y }.offset {
        val t = target; if (t.isNaN()) return@offset IntOffset.Zero
        val a = anim[0] ?: Animatable(t).also { anim[0] = it }
        if (!enabled || reduced) { if (a.targetValue != t || a.value != t) scope.launch { a.snapTo(t) }; return@offset IntOffset.Zero }
        if (a.targetValue != t) scope.launch { a.animateTo(t, DoneMove.spring()) }
        IntOffset(0, (a.value - t).roundToInt())
    }
}

/** Uitfaden met schaalpuls (op de oude plek) of infaden met schaal 0,96 → 1 (op de nieuwe plek). */
@Composable private fun Modifier.doneFade(date: String, sl: Slot): Modifier = fadeFor(DoneMove.state(date, sl))
/** De groep Gedaan zelf komt en gaat met dezelfde fade als zijn regels. */
@Composable private fun Modifier.doneBlockFade(date: String, done: List<Slot>): Modifier {
    val st = done.map { DoneMove.state(date, it) }
    return fadeFor(if (st.isNotEmpty() && st.all { it == "leave" }) "leave" else if (st.isNotEmpty() && st.all { it == "arrive" }) "arrive" else null)
}
@Composable private fun Modifier.fadeFor(state: String?): Modifier {
    val a = remember { Animatable(if (state == "arrive") 0f else 1f) }
    val sc = remember { Animatable(1f) }
    LaunchedEffect(state) {
        when (state) {
            // 5.13 (gelijk aan web): naar achteren zakken: kleiner (0,93), licht wazig en vervagen, versnellend
            "leave" -> {
                val e = androidx.compose.animation.core.CubicBezierEasing(.4f, 0f, .6f, 1f)      // 22 dec: rustig uitlopen, geen harde stop
                launch { sc.animateTo(.93f, tween(DoneMove.LEAVE, easing = e)) }
                a.animateTo(0f, tween(DoneMove.LEAVE, easing = e))
            }
            // landen: invagen en 0,97 → 1, zonder stoot
            "arrive" -> { a.snapTo(0f); sc.snapTo(.97f); launch { sc.animateTo(1f, tween(DoneMove.FADE, easing = androidx.compose.animation.core.EaseIn)) }; a.animateTo(1f, tween(DoneMove.FADE, easing = androidx.compose.animation.core.EaseIn)) }
            else -> { a.snapTo(1f); sc.snapTo(1f) }
        }
    }
    // 22 dec (Techpainter): geen vervaging meer bij het wegzakken (die liet de lichte rand uitlopen); in plaats daarvan lossen de randen
    // van de kaart zacht op terwijl hij wegzakt, zodat je geen scherp randje in de diepte ziet verdwijnen
    val leaving = state == "leave"
    return graphicsLayer { alpha = a.value; scaleX = sc.value; scaleY = sc.value
            compositingStrategy = if (leaving) androidx.compose.ui.graphics.CompositingStrategy.Offscreen else androidx.compose.ui.graphics.CompositingStrategy.Auto }
        .then(if (!leaving) Modifier else Modifier.drawWithContent {
            drawContent()
            val f = (1f - a.value).coerceIn(0f, 1f) * 18.dp.toPx(); if (f < .5f) return@drawWithContent
            val w = size.width; val h = size.height; val clear = Color.Black; val none = Color.Transparent; val m = androidx.compose.ui.graphics.BlendMode.DstOut
            drawRect(Brush.verticalGradient(listOf(clear, none), 0f, f), size = androidx.compose.ui.geometry.Size(w, f), blendMode = m)
            drawRect(Brush.verticalGradient(listOf(none, clear), h - f, h), androidx.compose.ui.geometry.Offset(0f, h - f), androidx.compose.ui.geometry.Size(w, f), blendMode = m)
            drawRect(Brush.horizontalGradient(listOf(clear, none), 0f, f), size = androidx.compose.ui.geometry.Size(f, h), blendMode = m)
            drawRect(Brush.horizontalGradient(listOf(none, clear), w - f, w), androidx.compose.ui.geometry.Offset(w - f, 0f), androidx.compose.ui.geometry.Size(f, h), blendMode = m)
        })
}

@Composable private fun TodayCard(slot: Slot, screenDate: String, canCheck: Boolean, framed: Boolean, iconSlot: Boolean, readOnly: Boolean = false, onToggled: (Boolean) -> Unit) {
    val p = LocalPal.current; val ctx = LocalContext.current
    val date = slot.dateOn(screenDate)          // 5.6: een regel van gisteren na middernacht hoort bij gisteren
    val h = slot.habit; val time = slot.time
    val db = AppStore.db; val done = db.isChecked(h.id, date, time); val name = h.name(db.lang)
    val shownTime = Planner.shownTime(AppStore.rt, date, h.id, time, db); val moved = shownTime != time
    // nu aan de beurt: tijd binnen het huidige uur, alleen vandaag en alleen zolang hij niet gedaan is (elk uur bijgewerkt)
    val clock = Ui.clock
    val nowHour = remember(clock) { java.time.LocalTime.now(Reminders.zone).hour }
    val current = !done && shownTime != null && screenDate == today() && shownTime.take(2).toIntOrNull() == nowHour
    val scope = rememberCoroutineScope(); val view = LocalView.current
    // 5.13 (gelijk aan web, 19 en 20 dec): naar links vegen toont een rode knop; pas een tik erop haalt de habit alleen uit deze dag (niet uit Habits),
    // met Ongedaan maken. Niet bij Leef als of een dag in het verleden.
    val canRemove = !readOnly && date >= today()
    fun remove() {
        val before = AppStore.dbRaw.setInToday(h.id, false, date) ?: return
        Ui.commit(ctx); Feedback.haptic(view)
        (Ui.scope ?: scope).launch { if (Ui.toast(tr("habit_removed_today"), tr("habit_undo"), TODAY_TOAST_MS)) { AppStore.dbRaw.restoreToday(h.id, before); Ui.commit(ctx) } }
    }
    SwipeCard(null, if (canRemove) ({ remove() }) else null, Modifier.semantics {
            if (canRemove) customActions = listOf(CustomAccessibilityAction(tr("habit_remove_today_description")) { remove(); true }) },
        deleteLabel = tr("swipe_remove") + ": " + name, deleteText = tr("swipe_remove"), radius = if (framed) 12.dp else 0.dp, bottomGap = if (framed) 6.dp else 0.dp) {
    CheckCard(name, done, canCheck, if (framed) CardStyle.Framed else CardStyle.Plain, bold = current, tint = pastel(db.habitColor(h), p)?.let { colorFill(it) }, icon = h.icon, iconSlot = iconSlot,     // kleur van de map
        state = if (current) tr("due_now") else null,
        onToggle = { db.toggleCheck(h.id, date, time) }, onToggled = onToggled) {
        // tijdstip rechts uitgelijnd, op één regel; het vinkje staat helemaal rechts
        // tijdstip rechts; vandaag en later direct tikbaar: de tijdkiezer verandert alleen de tijd van deze dag (Inspiratie blijft gelijk)
        if (time != null) {
            val canEdit = screenDate >= today() && !readOnly          // 5.10: bij Leef vandaag als verander je geen tijden
            val label = tr("change_time_0", shownTime) + if (moved) tr("usually_0", time) else ""
            Box(Modifier.heightIn(min = 48.dp).widthIn(min = 48.dp).clip(RoundedCornerShape(10.dp))
                .then(if (canEdit) Modifier.clickable(role = Role.Button, onClickLabel = tr("change")) {
                    pickTime(ctx, shownTime) { tm -> db.setDayTime(date, h.id, time, tm); Planner.clearSlot(AppStore.rt, h.id, time, date); Ui.commit(ctx) }
                }.semantics { contentDescription = label } else if (moved) Modifier.semantics { contentDescription = tr("time_0_usually_1", shownTime, time) } else Modifier)
                .padding(start = 8.dp, end = 4.dp), contentAlignment = Alignment.CenterEnd) {
                Text(shownTime!!, color = if (moved) p.chipText else if (current) p.ink else p.muted, fontSize = DayTokens.of(db.settings.dayView).timeSp.sp,
                    fontWeight = if (current) FontWeight.Bold else if (moved) FontWeight.SemiBold else null, maxLines = 1, softWrap = false, textAlign = TextAlign.End)
            }
        }
        // zonder tijdstip: klein klokje met plus op de plek van de tijd; een tik opent de tijdkiezer
        else if (readOnly) Spacer(Modifier.size(48.dp))                // persoon-habit zonder tijd: niets om te kiezen
        else Box(Modifier.size(48.dp).clip(CircleShape).clickable(role = Role.Button) { pickTime(ctx, null) { tm -> db.addTime(h.id, tm); Ui.commit(ctx) } }
            .semantics { contentDescription = tr("add_time") }, contentAlignment = Alignment.Center) {
            SvgPaths(CLOCK_PLUS, 20.dp, p.muted, 1.7f)
        }
    }
    }
}

/** 5.13 (gelijk aan web): zo lang blijft "Uit vandaag gehaald" met Ongedaan maken staan. */
const val TODAY_TOAST_MS = 5000L

enum class CardStyle { Plain, Framed, Task, Archived }

/**
 * Eén afvinkregel (habit of taak): handgeschreven naam met pennenstreep, rechts het vinkrondje.
 * Habits en taken delen dit, zodat afvinken overal hetzelfde voelt (geluid, streep, lichtere stijl).
 * [onNameClick] maakt de naam tikbaar (taak bewerken); [onToggle] = null: alleen tonen (Archief).
 */
@Composable fun CheckCard(name: String, done: Boolean, canCheck: Boolean, style: CardStyle, bold: Boolean = false, state: String? = null, tint: Color? = null, icon: String? = null,
                          iconSlot: Boolean = false, modifier: Modifier = Modifier, onNameClick: (() -> Unit)? = null, nameLabel: String? = null,
                          onToggle: (() -> Boolean)?, onToggled: (Boolean) -> Unit = {}, small: Boolean = false, middle: @Composable RowScope.() -> Unit = {}) {
    val p = LocalPal.current; val ctx = LocalContext.current; val view = LocalView.current
    val strike = remember { Animatable(if (done) 1f else 0f) }
    val sparkle = remember { Animatable(1f) }      // 5.5: geen schaalanimatie (pop) meer op het vinkje
    var animate by remember { mutableStateOf(false) }
    LaunchedEffect(done) {
        if (done) strike.animateTo(1f, if (animate) tween(300, easing = FastOutSlowInEasing) else tween(0)) else strike.animateTo(0f, tween(if (animate) 160 else 0))
    }
    LaunchedEffect(done, animate) {
        if (done && animate) {
            sparkle.snapTo(0f)
            kotlinx.coroutines.coroutineScope {
                launch { sparkle.animateTo(1f, tween(520)) }
            }
        }
    }
    var layout by remember { mutableStateOf<TextLayoutResult?>(null) }
    val shape = RoundedCornerShape(12.dp)
    // taken: precies dezelfde kaart als habits (zelfde vlak p.surface, rand en vorm), alleen iets kleinere letters
    val frame = when (style) {
        // 5.13 (gelijk aan web, 20-22 dec): in het kader met tijden heeft elke habit een eigen verloop van boven naar onder;
        // gekleurd over de mapkleur, zonder kleur een grijs verloop over de kaartkleur
        // 30 dec (Techpainter): op een foto is het blok zelf de enige laag (net als een kaart in Habits); een regel houdt alleen zijn eigen kleur
        CardStyle.Plain -> if (p.surface.alpha < .999f) (if (tint != null) Modifier.background(tint) else Modifier)
            else Modifier.background(tint ?: p.surface).background(Brush.verticalGradient(listOf(p.sheenHi, if (tint != null) p.sheenLo else plainLo(p))))
        CardStyle.Framed, CardStyle.Archived -> Modifier.padding(bottom = 6.dp).glassCard(p, shape, tint ?: p.surface)
        // 5.6.2: bij een taak staat de ruimte eronder buiten de veegkaart (Tasks.kt), zodat Bewerken/Verwijderen precies even hoog zijn als het blokje
        CardStyle.Task -> Modifier.glassCard(p, shape, tint ?: p.surface)
    }
    // 5.5: één set maten voor heel Dag (habits, Ongepland en taken): Weergave dagplanning Compact of Groot
    val d = DayTokens.of(AppStore.db.settings.dayView)
    val task = style == CardStyle.Task || style == CardStyle.Archived
    val fontSize = ((if (task || small) d.taskSp else d.nameSp) * dayFontScale(AppStore.db.settings.dayFont)).sp
    val lineSp = fontSize.value + 4
    // 5.5: naam en icoon verticaal gecentreerd in het blokje, op één lijn met het vinkrondje
    // 5.6.2: een taak is precies even hoog als een habitblokje (dat heeft rechts een tikvlak van 48dp voor de tijd), ook in Compact
    Row(modifier.fillMaxWidth().then(frame).testTag("dag-kaart").padding(start = 12.dp, end = 8.dp, top = d.vpad.dp, bottom = d.vpad.dp)
        .then(if (style == CardStyle.Task) Modifier.heightIn(min = 48.dp) else Modifier), verticalAlignment = Alignment.CenterVertically) {
        // 5.4: icoon direct links van de naam, zonder rondje of vlak.
        // 5.6.2: heeft minstens één habit in deze groep een icoon ([iconSlot]), dan krijgt elke regel een even breed icoonvak en beginnen alle namen op dezelfde x.
        // Heeft geen enkele habit in de groep een icoon, dan is er geen lege ruimte.
        val emojiSp = fontSize.value * d.iconFactor
        // 22 dec: het icoonvak is overal zo breed als bij de habits (ook bij to-do's), zodat de namen op één lijn beginnen
        val slotSp = d.nameSp * dayFontScale(AppStore.db.settings.dayFont) * d.iconFactor
        IconSlot(icon, iconSlot, slotSp, Modifier.padding(end = 6.dp).alpha(if (done) .55f else 1f).then(if (icon.isNullOrEmpty()) Modifier else Modifier.testTag("dag-icoon")), "dag-icoonvak") {
            Text(Emoji.show(icon!!, ""), fontSize = emojiSp.sp, lineHeight = emojiSp.sp, maxLines = 1, softWrap = false)
        }
        Text(name, fontFamily = dayFontFamily(AppStore.db.settings.dayFont), fontSize = fontSize, lineHeight = lineSp.sp, color = if (done) p.muted else p.ink,
            fontWeight = if (bold) FontWeight.Bold else null,
            onTextLayout = { layout = it },
            modifier = Modifier.weight(1f).then(if (onNameClick != null) Modifier.heightIn(min = 36.dp).clip(RoundedCornerShape(6.dp))
                .clickable(role = Role.Button, onClickLabel = nameLabel, onClick = onNameClick).wrapContentHeight(Alignment.CenterVertically) else Modifier)   // 5.13: tekst midden in het tikvlak
                // 22 dec (Techpainter): in Compact in het kader met tijden ruimte boven en onder de naam voor de nu-lijn (die ligt op de grens tussen twee regels)
                .padding(vertical = if (style == CardStyle.Plain && AppStore.db.settings.dayView != "large") 10.dp else 2.dp).drawWithContent {
                drawContent()
                val l = layout ?: return@drawWithContent
                val f = strike.value; if (f <= 0f) return@drawWithContent
                // pennenstreep van links naar rechts, regel voor regel, licht golvend zoals met de hand
                val widths = (0 until l.lineCount).map { l.getLineRight(it) - l.getLineLeft(it) }
                var budget = widths.sum() * f
                for (i in 0 until l.lineCount) {
                    if (budget <= 0f) break
                    val left = l.getLineLeft(i) - 3f; val w = minOf(widths[i] + 6f, budget + 3f); budget -= widths[i]
                    val y = (l.getLineTop(i) + l.getLineBottom(i)) / 2f + 2.dp.toPx()
                    val path = Path().apply { moveTo(left, y + 1.5f); quadraticTo(left + w * 0.45f, y - 2.5f, left + w, y - 0.5f) }
                    drawPath(path, p.ink.copy(alpha = 0.85f), style = Stroke(width = 2.4.dp.toPx(), cap = StrokeCap.Round))
                }
            })
        middle()
        // Vinkje rechtsboven: afvinken en opnieuw tikken = ongedaan maken
        val st = (if (done) tr("done_2") else tr("not_done")) + (state?.let { ", $it" } ?: "")
        Box(Modifier.size(d.touch.dp).clip(CircleShape).then(if (onToggle != null) Modifier.clickable(enabled = canCheck, role = Role.Checkbox) {
                animate = true
                val nowDone = onToggle()
                Feedback.haptic(view)
                if (nowDone) Feedback.pencil(ctx)
                onToggled(nowDone)
            } else Modifier).semantics { contentDescription = name; stateDescription = st },
            contentAlignment = Alignment.Center) {
            Box(Modifier.size(d.check.dp)
                .drawBehind {
                    val s = sparkle.value
                    if (s < 1f) for (k in 0 until 8) {          // subtiele sparkle
                        val a = Math.toRadians(k * 45.0 + 22.5); val r1 = size.minDimension * (0.62f + 0.25f * s); val r2 = r1 + 5.dp.toPx() * (1 - s)
                        val c = Offset(size.width / 2, size.height / 2)
                        drawLine(p.acc.copy(alpha = 1 - s), c + Offset((cos(a) * r1).toFloat(), (sin(a) * r1).toFloat()), c + Offset((cos(a) * r2).toFloat(), (sin(a) * r2).toFloat()), 2.dp.toPx(), StrokeCap.Round)
                    }
                }
                .clip(CircleShape).background(if (done) p.acc else if (canCheck) p.surface else p.bg).border(2.dp, if (done) p.acc else checkEmpty(p), CircleShape), contentAlignment = Alignment.Center) {
                if (done) SvgPaths(CHECK, d.tick.dp, p.on, 2.6f)
            }
        }
    }
}

/**
 * 5.5: Weergave dagplanning. Eén set maten bepaalt tegelijk tekst, icoon, ruimte boven/onder, vinkrondje en dus de hoogte van het blokje.
 * Compact = meer op het scherm, nog goed leesbaar; Groot = een bescheiden vergroting (iets kleiner dan Groot in 5.4).
 * Het icoon is altijd een vaste verhouding van de letters, zodat icoon en tekst nooit uit verhouding raken (ook in Ongepland en bij taken).
 */
data class DayTokens(val nameSp: Float, val taskSp: Float, val iconFactor: Float, val vpad: Int, val touch: Int, val check: Int, val tick: Int, val timeSp: Float, val headSp: Float, val labelSp: Float) {
    companion object {
        // 5.6: taken hebben dezelfde tekstgrootte als habits (taskSp = nameSp); handschrift in Groot iets groter (24 → 26)
        // 22 dec (Techpainter, gelijk aan web): Compact iets kleiner, zodat de nu-lijn nooit over de tekst valt
        val COMPACT = DayTokens(nameSp = 18f, taskSp = 16f, iconFactor = 0.78f, vpad = 1, touch = 44, check = 24, tick = 17, timeSp = 13f, headSp = 18f, labelSp = 14f)
        val LARGE = DayTokens(nameSp = 26f, taskSp = 26f, iconFactor = 0.78f, vpad = 4, touch = 48, check = 29, tick = 21, timeSp = 14f, headSp = 20f, labelSp = 16f)
        fun of(view: String) = if (view == "large") LARGE else COMPACT
    }
}
/** Lettertype en schaal van de namen in Dag (zie [DayFonts]). */
fun dayFontFamily(font: String) = DayFonts.family(font)
fun dayFontScale(font: String) = DayFonts.scale(font)

/** 5.12 (gelijk aan web): afspraak uit je agenda tussen de geplande habits: alleen lezen, met een licht verloop; tik = tijd (en notities). */
@Composable fun AgendaRow(item: AgItem, iconSlot: Boolean = false) {
    val p = LocalPal.current; val s = AppStore.db.settings; val d = DayTokens.of(s.dayView)
    val range = if (item.end.isNotEmpty()) "${item.start} – ${item.end}" else item.start
    Row(Modifier.fillMaxWidth().heightIn(min = 44.dp)
        // 22 dec (wens van Techpainter): hetzelfde verloop als de habits, boven de lichte accentkleur
        .background(p.acc.copy(alpha = .08f)).background(Brush.verticalGradient(listOf(p.sheenHi, plainLo(p))))
        .clickable(role = Role.Button) {
            Ui.fb = if (item.notes.isNotEmpty()) "$range · ${item.notes}" else if (item.end.isNotEmpty()) tr("agenda_tap_0_1", item.start, item.end) else tr("agenda_tap_at_0", item.start)
        }
        .semantics(mergeDescendants = true) { contentDescription = tr("agenda_item_0", item.title + ", " + range + if (item.loc.isNotEmpty()) ", " + item.loc else "") }
        .padding(start = 12.dp, top = if (s.dayView != "large") 10.dp else 4.dp, bottom = if (s.dayView != "large") 10.dp else 4.dp).testTag("agenda-afspraak"), verticalAlignment = Alignment.CenterVertically) {
        // 22 dec (Techpainter, ook op web): het kalendericoon in het icoonvak van de habits (de naam begint op dezelfde plek), groter in Groot; geen chip Cal
        AgendaIcon(iconSlot)
        Text(item.title, color = p.ink, fontSize = (d.nameSp * dayFontScale(s.dayFont)).sp      /* 22 dec: even groot als de habits */, fontFamily = dayFontFamily(s.dayFont), lineHeight = (d.nameSp * dayFontScale(s.dayFont) * 1.25f).sp,
            modifier = Modifier.weight(1f).padding(end = 6.dp), maxLines = 3, overflow = TextOverflow.Ellipsis)
        // 22 dec (Techpainter, ook op web): de tijd rechts in een vak van 44 breed, op één lijn met de tijden van de habits
        Box(Modifier.width(44.dp), contentAlignment = Alignment.CenterEnd) { Text(item.start, color = p.muted, fontSize = 13.sp, maxLines = 1, softWrap = false) }
        Spacer(Modifier.width((d.touch + 12).dp))
    }
}

/** 5.12 (gelijk aan web): hele-dag-afspraak als smalle regel boven de geplande habits. */
@Composable fun AgendaAllDay(item: AgItem, iconSlot: Boolean = false) {
    val p = LocalPal.current
    Row(Modifier.fillMaxWidth().padding(bottom = 8.dp).heightIn(min = 34.dp).clip(RoundedCornerShape(10.dp))
        // 22 dec (wens van Techpainter): ook een afspraak voor de hele dag heeft het verloop van de habits
        .background(p.acc.copy(alpha = .12f)).background(Brush.verticalGradient(listOf(p.sheenHi, p.sheenLo)))
        .clickable(role = Role.Button) { val t = item.notes.ifEmpty { item.loc }; if (t.isNotEmpty()) Ui.fb = t }
        .semantics(mergeDescendants = true) { contentDescription = tr("agenda_item_0", item.title + ", " + tr("agenda_all_day")) }
        .padding(start = 12.dp).testTag("agenda-hele-dag"), verticalAlignment = Alignment.CenterVertically) {
        AgendaIcon(iconSlot, allDay = true)
        // 22 dec (Techpainter, ook op web): in het lettertype van Dag, net als de andere regels (handschrift oogt bij dezelfde grootte kleiner)
        val font = AppStore.db.settings.dayFont
        Text(item.title, color = p.ink, fontSize = (DayTokens.of(AppStore.db.settings.dayView).nameSp * dayFontScale(font)).sp, fontFamily = dayFontFamily(font),      // 22 dec: even groot als de rest
            modifier = Modifier.weight(1f).padding(end = 12.dp).testTag("agenda-hele-dag-naam"), maxLines = 2, overflow = TextOverflow.Ellipsis)
        // 22 dec (Techpainter, ook op web): geen tekst "Hele dag" (de schermlezer zegt het wel) en geen chip Cal: het icoon zegt al dat het uit je agenda komt
    }
}

/** 22 dec (Techpainter): kalendericoon van een afspraak: 14 in Compact, 18 in Groot; met [slot] in een vak zo breed als het icoonvak van de habits. */
@Composable fun AgendaIcon(slot: Boolean, allDay: Boolean = false) {
    val p = LocalPal.current; val s = AppStore.db.settings; val d = DayTokens.of(s.dayView)
    // 22 dec (Techpainter): bij een afspraak voor de hele dag iets groter (17 en 21)
    val size = if (s.dayView == "large") (if (allDay) 21.dp else 18.dp) else (if (allDay) 17.dp else 14.dp)
    val emojiSp = d.nameSp * dayFontScale(s.dayFont) * d.iconFactor
    IconSlot("cal", slot, emojiSp, Modifier.padding(end = 6.dp)) { SvgPaths(CAL_ICON, size, p.muted) }
}

/** Klein label in een regel (gelijk aan web .rowchip). */
@Composable fun RowChip(text: String) {
    val p = LocalPal.current
    // 5.13 (gelijk aan web .rowchip): een pil van 44 breed, 6 links en 8 rechts ruimte
    Box(Modifier.padding(start = 6.dp, end = 8.dp).width(44.dp).clip(RoundedCornerShape(50)).background(p.chipBg).padding(vertical = 1.dp), contentAlignment = Alignment.Center) {
        Text(text, color = p.chipText, fontSize = 9.5.sp, lineHeight = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Clip, softWrap = false)      // 22 dec (Techpainter): kleiner
    }
}

/** 5.13 (gelijk aan web, 20 dec): nu-lijn zonder eigen vlak, met links een pil "Nu 13:00"; in donker wit met grijsblauwe tekst. */
@Composable fun NowLine(hm: String) {
    val p = LocalPal.current; val label = tr("now_0", hm); val bg = LocalCardA.current < 1f
    val line = if (p.dark) Color.White else p.accPressed; val ink = if (p.dark) Color(0xFF55738A) else Color.White
    Row(Modifier.fillMaxWidth().height(18.dp).padding(start = 10.dp, end = 12.dp).semantics { contentDescription = label }.testTag("nu-lijn"),      // 22 dec (Techpainter): kleiner, raakt de tekst niet
        verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.then(if (bg) Modifier.shadow(2.dp, CircleShape) else Modifier).clip(CircleShape).background(line).padding(horizontal = 6.dp, vertical = 0.dp)) {
            Text(label, color = ink, fontSize = 9.5.sp, lineHeight = 13.sp, fontWeight = FontWeight.Bold)
        }
        Box(Modifier.padding(start = 6.dp).weight(1f).height(2.dp).clip(RoundedCornerShape(1.dp)).background(line))
    }
}

/** Een regel in het kader met tijden: een habit of een afspraak uit je agenda, met de tijd waarop hij staat. */
sealed class TimedEntry(val time: String, val min: Int) {
    class Hab(val sl: Slot, t: String, m: Int) : TimedEntry(t, m)
    class Todo(val t: Task, m: Int) : TimedEntry(t.dueTime ?: "", m)
    class Ag(val a: AgItem, m: Int) : TimedEntry(a.start, m)
}

/** Grijs verloop onderaan voor regels zonder kleur (web --plain-lo). */
fun plainLo(p: Pal): Color = if (p.dark) Color(0f, 0f, 0f, .14f) else Color(70 / 255f, 70 / 255f, 75 / 255f, .05f)     // 22 dec: subtieler (gelijk aan web)

/** 5.13 (gelijk aan web .tdiv): ingedrukte lijn tussen geplande habits, tot de randen: donker erboven, licht eronder. */
@Composable fun TimedDivider() {
    val p = LocalPal.current
    val top = if (p.dark) Color(0f, 0f, 0f, .45f) else Color(40 / 255f, 30 / 255f, 15 / 255f, .14f)
    val bottom = if (p.dark) Color(1f, 1f, 1f, .07f) else Color(1f, 1f, 1f, .55f)
    Box(Modifier.fillMaxWidth().height(0.dp).zIndex(1f).drawBehind {
        val w = 1.dp.toPx()
        drawRect(top, androidx.compose.ui.geometry.Offset(0f, -w), androidx.compose.ui.geometry.Size(size.width, w))
        drawRect(bottom, androidx.compose.ui.geometry.Offset(0f, 0f), androidx.compose.ui.geometry.Size(size.width, w))
    }.testTag("tijd-scheiding"))
}

/** 5.13 (gelijk aan web): rand van een leeg vinkrondje. */
fun checkEmpty(p: Pal) = if (p.dark) Color(0xFF6B7480) else Color(0xFFA89F8F)

/**
 * 5.13 (gelijk aan web, 19 en 20 dec): kop van Gepland en Ongepland als greepje. Tik = in- of uitklappen, ingedrukt houden = slepen ([drag]).
 * Geen tellertje; ingeklapt een regel met de iconen van de habits (hoogstens 8, met +n voor de rest) en een v-tje.
 */
@Composable fun GripHeader(title: String, badge: String, badgeDesc: String, open: Boolean, drag: Modifier, actions: List<CustomAccessibilityAction>,
                           icons: List<String>, more: Int, onToggle: () -> Unit) {
    val p = LocalPal.current
    val noRipple = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
    Column(Modifier.fillMaxWidth().padding(bottom = 6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Box(drag.fillMaxWidth().height(22.dp).testTag("groep-greep")
            .clickable(interactionSource = noRipple, indication = null, role = Role.Button) { AppStore.introAct(); onToggle() }
            .semantics(mergeDescendants = true) {
                heading(); contentDescription = "$title, $badgeDesc"; stateDescription = if (open) tr("expanded") else tr("collapsed")
                if (actions.isNotEmpty()) customActions = actions
            }, contentAlignment = Alignment.Center) {
            Box(Modifier.size(36.dp, 5.dp).clip(RoundedCornerShape(3.dp)).background(if (LocalCardA.current < 1f) p.ink.copy(alpha = .75f) else p.muted.copy(alpha = .7f)))
        }
        // 22 dec (wens van Techpainter): de ingeklapte regel heeft hetzelfde verloop als de habits, van boven naar onder
        if (!open) Row(Modifier.fillMaxWidth().heightIn(min = 44.dp).clip(RoundedCornerShape(14.dp)).then(if (p.surface.alpha < .999f) Modifier.frostBehind(p) else Modifier).background(p.surface)      /* 22 dec: ook wazig op een foto */
            .background(Brush.verticalGradient(listOf(p.sheenHi, plainLo(p)))).testTag("groep-ingeklapt")
            .clickable(interactionSource = noRipple, indication = null) { AppStore.introAct(); onToggle() }
            .clearAndSetSemantics { }
            .padding(start = 12.dp, end = 10.dp, top = 8.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                icons.take(8).forEach { Text(Emoji.show(it, ""), fontSize = 18.sp, lineHeight = 22.sp) }
                if (icons.isEmpty() || more > 0) Text(if (icons.isEmpty()) badge else "+" + maxOf(0, more), color = p.muted, fontSize = 12.5.sp)
            }
            SvgPaths(listOf("M6 9l6 6 6-6"), 20.dp, p.ink, 2.2f)
        }
    }
}

/**
 * 5.13 (gelijk aan web, 19 dec, versie 25): wisselen tussen Jezelf en een persoon, zoals het menu van Apple TV. Eerst zakken de huidige groepen
 * naar achteren (kleiner, wazig, vervagen, kort na elkaar); dan komen de nieuwe van iets dichterbij binnen en zakken met een lichte veer op hun
 * plek. De balk van Leef als schuift mee. Met "animaties beperken" meteen wisselen.
 */
object TvSwap {
    const val OUT = 420; const val OUT_STEP = 50; const val IN = 850; const val IN_STEP = 70; const val IN_WINDOW = 1400L
    var outSeq by mutableIntStateOf(0); var inSeq by mutableIntStateOf(0)
    /** Tot wanneer nieuw verschenen groepen nog binnenkomen (zodat een groep die later verschijnt dat niet opnieuw doet). */
    var freshUntil = 0L
    var blocks = 1
    var busy by mutableStateOf(false)
    fun run(scope: kotlinx.coroutines.CoroutineScope, reduced: Boolean, change: () -> Unit) {
        if (reduced) { change(); return }
        if (busy) return
        busy = true
        scope.launch {
            outSeq++
            kotlinx.coroutines.delay((OUT + OUT_STEP * (blocks - 1).coerceAtLeast(0)).toLong())
            freshUntil = System.currentTimeMillis() + IN_WINDOW
            change(); inSeq++; busy = false
        }
    }
    fun fresh() = System.currentTimeMillis() < freshUntil
    val OUT_EASE = androidx.compose.animation.core.CubicBezierEasing(.4f, 0f, 1f, 1f)
    val IN_EASE = androidx.compose.animation.core.CubicBezierEasing(.2f, .9f, .25f, 1.12f)
}

@Composable fun Modifier.tvBlock(i: Int): Modifier {
    val out = remember { Animatable(0f) }; val inn = remember { Animatable(if (TvSwap.fresh()) 0f else 1f) }
    val density = androidx.compose.ui.platform.LocalDensity.current
    LaunchedEffect(TvSwap.outSeq) { if (TvSwap.busy) { kotlinx.coroutines.delay(i * TvSwap.OUT_STEP.toLong()); out.animateTo(1f, tween(TvSwap.OUT, easing = TvSwap.OUT_EASE)) } }
    LaunchedEffect(TvSwap.inSeq) {
        if (!TvSwap.fresh()) { out.snapTo(0f); inn.snapTo(1f); return@LaunchedEffect }
        inn.snapTo(0f); out.snapTo(0f); kotlinx.coroutines.delay(i * TvSwap.IN_STEP.toLong()); inn.animateTo(1f, tween(TvSwap.IN, easing = TvSwap.IN_EASE))
    }
    return graphicsLayer {
        val o = out.value; val p = inn.value; val shown = (p / .6f).coerceIn(0f, 1f)
        alpha = (1f - o) * shown
        val sc = (1f - .06f * o) * (1.06f - .06f * p)
        scaleX = sc; scaleY = sc; transformOrigin = androidx.compose.ui.graphics.TransformOrigin(.5f, .3f)
        translationY = with(density) { 18.dp.toPx() } * (1f - p)
        val b = with(density) { 6.dp.toPx() } * maxOf(o, 1f - shown)
        if (android.os.Build.VERSION.SDK_INT >= 31) renderEffect = if (b > .5f) androidx.compose.ui.graphics.BlurEffect(b, b) else null
    }
}

/** De balk van Leef als schuift bij het wisselen van links binnen. */
@Composable fun Modifier.tvBar(): Modifier {
    val p = remember { Animatable(1f) }; val density = androidx.compose.ui.platform.LocalDensity.current
    LaunchedEffect(TvSwap.inSeq) { if (TvSwap.fresh()) { p.snapTo(0f); p.animateTo(1f, tween(800, easing = TvSwap.IN_EASE)) } }
    return graphicsLayer {
        val v = p.value; alpha = v.coerceIn(0f, 1f)
        translationX = with(density) { (-14).dp.toPx() } * (1f - v); val sc = .97f + .03f * v; scaleX = sc; scaleY = sc
    }
}
