package app.habittracker

import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.keyframes
import androidx.compose.animation.core.tween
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
fun Modifier.liftDrag(key: Any?, onStart: (Float) -> Unit, onMove: (Float) -> Unit, onEnd: () -> Unit, onCancel: () -> Unit): Modifier = composed {
    val start by rememberUpdatedState(onStart); val move by rememberUpdatedState(onMove)
    val end by rememberUpdatedState(onEnd); val cancel by rememberUpdatedState(onCancel)
    val coords = remember { arrayOfNulls<LayoutCoordinates>(1) }
    fun rootY(local: Offset) = coords[0]?.takeIf { it.isAttached }?.localToRoot(local)?.y ?: local.y
    onGloballyPositioned { coords[0] = it }.pointerInput(key) {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false)
            val lp = awaitLongPressOrCancellation(down.id) ?: return@awaitEachGesture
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
    val db = AppStore.db; val rt = AppStore.rt; val now = today(); val date = Ui.selDate(); val filter = Ui.filters["today"] ?: ALL
    val past = date < now; val future = date > now
    if (Ui.taskEdit != null && Ui.taskEdit != "new" && db.task(Ui.taskEdit)?.active != true) Ui.taskEdit = null     // taak intussen gearchiveerd of weg

    val parts = db.todayParts(date, filter).let { pt ->          // na "Over 1 uur" of een eigen tijd voor die dag staat de regel op zijn nieuwe tijd
        Db.TodayParts(pt.untimed, pt.timed.sortedBy { Planner.shownTime(rt, date, it.habit.id, it.time, db) }) }
    val list = parts.all; val (done, total) = db.progress(date, filter)     // per tijdstip één regel; alleen habits
    // één regel: filtertrechter (met chip zolang er een filter actief is), dan de voortgangsbalk, rechts de voortgang in cijfers
    Row(Modifier.padding(bottom = if (past || future) 6.dp else 8.dp), verticalAlignment = Alignment.CenterVertically) {
        FilterButton("today"); FilterChip("today", Modifier)
        ProgressBar(done, total, Modifier.weight(1f).padding(horizontal = 6.dp))
        if (db.settings.paused) Muted(t("Pauze: geen meldingen", "Paused: no reminders"), 12.sp, Modifier.padding(end = 8.dp))
        if (total > 0) Text("$done/$total", color = if (done == total) p.chipText else p.muted, fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(end = 2.dp).semantics { contentDescription = if (date == now) t("$done van $total vandaag gedaan", "$done of $total done today") else t("$done van $total gedaan", "$done of $total done") })
    }
    // andere dag: korte uitleg; in de toekomst kijk je alleen vooruit
    if (past || future) Box(Modifier.fillMaxWidth().padding(bottom = 10.dp).clip(RoundedCornerShape(10.dp)).background(p.chipBg).padding(horizontal = 10.dp, vertical = 6.dp)
        .semantics { liveRegion = LiveRegionMode.Polite }) {
        val d = Days.long(date, now, db.lang)
        Body(if (past) t("Je bewerkt $d.", "You are editing $d.") else t("Je kijkt vooruit naar $d. Afvinken kan op de dag zelf.", "You are looking ahead to $d. You can tick off on the day itself."), 13.sp)
    }
    if (list.isEmpty()) Muted(if (db.habits.none { it.active }) t("Nog geen habits gepland. Kies habits in Habits met de groene +.", "No habits planned yet. Pick habits in Habits with the green +.")
        else if (date == now) t("Vandaag staan er geen habits gepland.", "No habits planned for today.") else t("Op deze dag staan er geen habits gepland.", "No habits planned for this day."), 15.sp, Modifier.padding(vertical = 12.dp, horizontal = 4.dp))
    val toggled: (Slot, Boolean) -> Unit = { sl, nowDone ->
        if (nowDone && date == now) Planner.dismiss(rt, sl.habit.id, sl.time)
        val allDone = db.progress(date, ALL).let { it.first == it.second && it.second > 0 }
        Ui.commit(ctx)
        if (nowDone && allDone && date == now) onAllDone()
    }
    TodayList(parts, date, !future, toggled, showTasks = date == now)
    // 5.4: de uitleg staat er alleen op de eerste 5 verschillende dagen dat je Dag gebruikt; daarna blijft hij weg (teller op het toestel)
    val showHint = remember { DeviceHints.firstDays(ctx, "hint-day") }
    if (showHint) Muted(t("Tik op een kop om de groep in of uit te klappen. Lang indrukken en slepen: een kop verplaatst de hele groep; habits zonder tijdstip en taken versleep je binnen hun groep.",
        "Tap a header to fold or unfold the group. Press and hold to drag: a header moves the whole group; habits without a time and to-do's move within their group."), 11.sp, Modifier.padding(top = 6.dp))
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
                Ui.fb = if (db.settings.rainbow) t("🌈 Regenboogmodus aan", "🌈 Rainbow mode on") else t("Regenboogmodus uit", "Rainbow mode off")
                waitForUpOrCancellation()
            }
        }
    }.semantics { contentDescription = t("Voortgang", "Progress"); stateDescription = "$done/$total" }, contentAlignment = Alignment.Center) {
        Box(Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)).background(p.line).drawBehind {
            if (total <= 0) return@drawBehind
            val w = size.width * done / total
            if (rainbow) drawRect(Brush.horizontalGradient(colors, 0f, size.width), size = Size(w, size.height))
            else drawRect(p.acc, size = Size(w, size.height))
        })
    }
}

/**
 * Drie blokken in de volgorde van [Settings.blocks]: habits met tijd (één kader, op tijd, niet los te verslepen), habits zonder tijd
 * (los te verslepen binnen hun blok) en Taken (alleen vandaag; los te verslepen binnen de actieve taken).
 * Een heel blok verplaats je door het kader met tijden of de kop "Taken" lang in te drukken; het blok zonder tijd schuift dan vanzelf mee.
 * Een lijntje in de accentkleur toont de neerzetplek.
 */
@Composable private fun TodayList(parts: Db.TodayParts, date: String, canCheck: Boolean, toggled: (Slot, Boolean) -> Unit, showTasks: Boolean) {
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
    val tasks = db.activeTasks()
    val visible = db.settings.blocks.filter { when (it) { "timed" -> parts.timed.isNotEmpty(); "untimed" -> parts.untimed.isNotEmpty(); else -> showTasks } }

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
        val others = visible.filter { it != b }; db.moveBlocks(others.toMutableList().apply { add(idx.coerceIn(0, size), b) }); Ui.commit(ctx); Feedback.haptic(view)
    }
    fun reset() { dragId = null; target = null; Ui.dragTarget = null }
    /** Begin van een sleep: [rect] = vaste plek van het item, [calc] = de neerzetberekening. */
    fun start(id: String, y: Float, rect: Rect?, calc: () -> Pair<Int, Float>?) {
        dragId = id; fingerY = y; startY = y; grab = y - (rect?.top ?: y); target = calc; Ui.dragTarget = calc()?.first
        view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
    }
    fun move(y: Float) { fingerY = y; Ui.dragTarget = target?.invoke()?.first }
    /** Sleepgebaar: vinger volgen; bij loslaten neerzetten op precies de plek van het lijntje. */
    fun dragOf(id: String, rect: () -> Rect?, calc: () -> Pair<Int, Float>?, drop: (Int) -> Unit) = Modifier.liftDrag(id,
        onStart = { start(id, it, rect(), calc) }, onMove = { move(it) },
        onEnd = { calc()?.let { (i, _) -> drop(i) }; reset() }, onCancel = { reset() })
    /** Sleepgebaar voor een heel blok. */
    fun blockDrag(b: String) = dragOf("block:$b", { blockRects[b] }, { dropBlock(b) }) { i -> if (i != visible.indexOf(b)) placeBlock(b, i) }
    /** Toegankelijk alternatief voor blokslepen (TalkBack): blok omhoog of omlaag. */
    fun blockActions(b: String, name: String): List<CustomAccessibilityAction> {
        val i = visible.indexOf(b); val out = mutableListOf<CustomAccessibilityAction>()
        if (i > 0) out += CustomAccessibilityAction(t("Blok $name omhoog", "Move block $name up")) { placeBlock(b, i - 1); true }
        if (i in 0 until visible.lastIndex) out += CustomAccessibilityAction(t("Blok $name omlaag", "Move block $name down")) { placeBlock(b, i + 1); true }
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
            db.placeToday(sl.habit.id, others.getOrNull(to)?.habit?.id, others.getOrNull(to - 1)?.habit?.id); Ui.commit(ctx); Feedback.haptic(view)
        }
        val tName = t("zonder tijd", "without time")
        Box(Modifier.zIndex(if (dragId == k) 1f else 0f).onGloballyPositioned { rows[k] = it.fullRect() }
            .then(dragOf(k, { rows[k] }, { dropIn(ids, k) }) { to -> if (to != i) place(to) })
            .semantics { customActions = buildList {
                if (i > 0) add(CustomAccessibilityAction(t("Omhoog verplaatsen", "Move up")) { place(i - 1); true })
                if (i < ids.lastIndex) add(CustomAccessibilityAction(t("Omlaag verplaatsen", "Move down")) { place(i + 1); true })
                addAll(blockActions("untimed", tName))
            } }
        ) { Box(Modifier.lifted(k) { rows[k] }) { TodayCard(sl, date, canCheck, framed = true) { toggled(sl, it) } } }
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
            visible.forEachIndexed { bi, b ->
                if (bi > 0) Spacer(Modifier.height(gap))
                key(b) {
                    // het blok met de gesleepte regel ligt bovenop de andere blokken
                    val front = dragId == "block:$b" || (b == "tasks" && dragId?.startsWith("task:") == true) || (b == "untimed" && parts.untimed.any { it.id == dragId })
                    val outer = Modifier.fillMaxWidth().zIndex(if (front) 1f else 0f).onGloballyPositioned { blockRects[b] = it.fullRect() }
                    val inner = Modifier.fillMaxWidth().lifted("block:$b") { blockRects[b] }
                    /** Kop van een habitgroep: inklapbaar, met voortgang rechts van de naam; lang indrukken = hele groep verslepen. */
                    @Composable fun GroupHeader(title: String, slots: List<Slot>, open: Boolean, drag: Modifier, onToggle: () -> Unit) {
                        val n = slots.count { db.isChecked(it.habit.id, date, it.time) }
                        FoldHeader(title, "$n/${slots.size}", open, drag, blockActions(b, title), badgeDesc = t("$n van ${slots.size} gedaan", "$n of ${slots.size} done"), onToggle = onToggle)
                    }
                    when (b) {
                        // het hele blok (kop en kader) is de sleepgreep, zoals eerder het kader
                        "timed" -> Box(outer.then(blockDrag(b))) {
                            Column(inner) {
                                val open = db.settings.timedOpen
                                GroupHeader(t("Gepland", "Scheduled"), parts.timed, open, Modifier) { db.settings.timedOpen = !open; Ui.commit(ctx) }
                                if (open) Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(p.surface).border(1.5.dp, p.acc.copy(alpha = .4f), RoundedCornerShape(16.dp))
                                    .semantics { contentDescription = t("Habits met een tijdstip", "Habits with a time"); customActions = blockActions(b, t("met tijd", "with time")) }) {
                                    parts.timed.forEachIndexed { i, sl ->
                                        if (i > 0) Box(Modifier.fillMaxWidth().padding(horizontal = 12.dp).height(0.5.dp).background(p.line))
                                        key(sl.id) { TodayCard(sl, date, canCheck, framed = false) { toggled(sl, it) } }
                                    }
                                }
                            }
                        }
                        // hier alleen de kop als sleepgreep: de regels zelf versleep je los binnen de groep
                        "untimed" -> Box(outer) { Column(inner) {
                            val open = db.settings.untimedOpen
                            GroupHeader(t("Ongepland", "Unscheduled"), parts.untimed, open, blockDrag(b)) { db.settings.untimedOpen = !open; Ui.commit(ctx) }
                            if (open) for (sl in parts.untimed) key(sl.id) { Untimed(sl) }
                        } }
                        else -> Box(outer) {
                            Column(inner) {
                                val ids = tasks.map { "task:${it.id}" }
                                TasksSection(tasks, headerDrag = blockDrag(b), headerActions = blockActions(b, str(R.string.tasks_title)),
                                    rowOuter = { task ->
                                        val k = "task:${task.id}"; val i = ids.indexOf(k)
                                        Modifier.zIndex(if (dragId == k) 1f else 0f).onGloballyPositioned { rows[k] = it.fullRect() }
                                            .then(dragOf(k, { rows[k] }, { dropIn(ids, k) }) { to -> if (to != i) { db.moveTask(task.id, to); Ui.commit(ctx); Feedback.haptic(view) } })
                                    },
                                    rowInner = { task -> val k = "task:${task.id}"; Modifier.lifted(k) { rows[k] } })
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable private fun TodayCard(slot: Slot, date: String, canCheck: Boolean, framed: Boolean, onToggled: (Boolean) -> Unit) {
    val p = LocalPal.current; val ctx = LocalContext.current
    val h = slot.habit; val time = slot.time
    val db = AppStore.db; val done = db.isChecked(h.id, date, time); val name = h.name(db.lang)
    val shownTime = Planner.shownTime(AppStore.rt, date, h.id, time, db); val moved = shownTime != time
    // nu aan de beurt: tijd binnen het huidige uur, alleen vandaag en alleen zolang hij niet gedaan is (elk uur bijgewerkt)
    val clock = Ui.clock
    val nowHour = remember(clock) { java.time.LocalTime.now(Reminders.zone).hour }
    val current = !done && shownTime != null && date == today() && shownTime.take(2).toIntOrNull() == nowHour
    CheckCard(name, done, canCheck, if (framed) CardStyle.Framed else CardStyle.Plain, bold = current, tint = pastel(db.habitColor(h), p), icon = h.icon,     // kleur van de map
        state = if (current) t("nu aan de beurt", "due now") else null,
        onToggle = { db.toggleCheck(h.id, date, time) }, onToggled = onToggled) {
        // tijdstip rechts uitgelijnd, op één regel; het vinkje staat helemaal rechts
        // tijdstip rechts; vandaag en later direct tikbaar: de tijdkiezer verandert alleen de tijd van deze dag (Inspiratie blijft gelijk)
        if (time != null) {
            val canEdit = date >= today()
            val label = t("Tijdstip $shownTime wijzigen", "Change time $shownTime") + if (moved) t(" (standaard $time)", " (usually $time)") else ""
            Box(Modifier.heightIn(min = 48.dp).widthIn(min = 48.dp).clip(RoundedCornerShape(10.dp))
                .then(if (canEdit) Modifier.clickable(role = Role.Button, onClickLabel = t("Wijzigen", "Change")) {
                    pickTime(ctx, shownTime) { tm -> db.setDayTime(date, h.id, time, tm); Planner.clearSlot(AppStore.rt, h.id, time, date); Ui.commit(ctx) }
                }.semantics { contentDescription = label } else if (moved) Modifier.semantics { contentDescription = t("Tijdstip $shownTime (standaard $time)", "Time $shownTime (usually $time)") } else Modifier)
                .padding(start = 8.dp, end = 4.dp), contentAlignment = Alignment.CenterEnd) {
                Text(shownTime!!, color = if (moved) p.chipText else if (current) p.ink else p.muted, fontSize = 14.sp,
                    fontWeight = if (current) FontWeight.Bold else if (moved) FontWeight.SemiBold else null, maxLines = 1, softWrap = false, textAlign = TextAlign.End)
            }
        }
        // zonder tijdstip: klein klokje met plus op de plek van de tijd; een tik opent de tijdkiezer
        else Box(Modifier.size(48.dp).clip(CircleShape).clickable(role = Role.Button) { pickTime(ctx, null) { tm -> db.addTime(h.id, tm); Ui.commit(ctx) } }
            .semantics { contentDescription = t("Tijd toevoegen", "Add time") }, contentAlignment = Alignment.Center) {
            SvgPaths(CLOCK_PLUS, 20.dp, p.muted, 1.7f)
        }
    }
}

enum class CardStyle { Plain, Framed, Task, Archived }

/**
 * Eén afvinkregel (habit of taak): handgeschreven naam met pennenstreep, rechts het vinkrondje.
 * Habits en taken delen dit, zodat afvinken overal hetzelfde voelt (geluid, streep, lichtere stijl).
 * [onNameClick] maakt de naam tikbaar (taak bewerken); [onToggle] = null: alleen tonen (Archief).
 */
@Composable fun CheckCard(name: String, done: Boolean, canCheck: Boolean, style: CardStyle, bold: Boolean = false, state: String? = null, tint: Color? = null, icon: String? = null,
                          modifier: Modifier = Modifier, onNameClick: (() -> Unit)? = null, nameLabel: String? = null,
                          onToggle: (() -> Boolean)?, onToggled: (Boolean) -> Unit = {}, middle: @Composable RowScope.() -> Unit = {}) {
    val p = LocalPal.current; val ctx = LocalContext.current; val view = LocalView.current
    val strike = remember { Animatable(if (done) 1f else 0f) }
    val pop = remember { Animatable(1f) }; val sparkle = remember { Animatable(1f) }
    var animate by remember { mutableStateOf(false) }
    LaunchedEffect(done) {
        if (done) strike.animateTo(1f, if (animate) tween(300, easing = FastOutSlowInEasing) else tween(0)) else strike.animateTo(0f, tween(if (animate) 160 else 0))
    }
    LaunchedEffect(done, animate) {
        if (done && animate) {
            sparkle.snapTo(0f)
            kotlinx.coroutines.coroutineScope {
                launch { pop.animateTo(1f, keyframes { durationMillis = 320; 1.25f at 120; 0.95f at 220 }) }
                launch { sparkle.animateTo(1f, tween(520)) }
            }
        }
    }
    var layout by remember { mutableStateOf<TextLayoutResult?>(null) }
    val shape = RoundedCornerShape(12.dp)
    // taken: precies dezelfde kaart als habits (zelfde vlak p.surface, rand en vorm), alleen iets kleinere letters
    val frame = when (style) {
        CardStyle.Plain -> if (tint != null) Modifier.background(tint) else Modifier            // in het kader met tijden: een gekleurde band
        CardStyle.Framed, CardStyle.Task, CardStyle.Archived -> Modifier.padding(bottom = 6.dp).clip(shape).background(tint ?: p.surface).border(1.dp, p.line, shape)
    }
    // 5.4: tekstgrootte in Dag (Instellingen): Groot = zoals altijd, Klein = compacter (kleinere letters, minder ruimte per regel)
    val settings = AppStore.db.settings; val small = settings.dayText == "small"
    val task = style == CardStyle.Task || style == CardStyle.Archived
    val fontSize = (if (task) (if (small) 19f else 23f) else (if (small) 21f else 26f)).sp
    val vpad = if (small) 2.dp else 6.dp
    Row(modifier.fillMaxWidth().then(frame).padding(start = 12.dp, end = 8.dp, top = vpad, bottom = vpad), verticalAlignment = Alignment.Top) {
        // 5.4: icoon direct links van de naam, zonder rondje of vlak; midden op de eerste regel. Geen icoon = geen lege ruimte.
        // De icoongrootte (Klein/Groot) is de basis; de tekstgrootte schaalt mee, zodat de verhouding altijd klopt.
        if (!icon.isNullOrEmpty()) {
            val emojiSp = fontSize.value * dayIconFactor(settings.iconSize)
            val lineDp = with(androidx.compose.ui.platform.LocalDensity.current) { (fontSize.value + 4).sp.toDp() }
            Box(Modifier.padding(top = 2.dp, end = 6.dp).height(lineDp).alpha(if (done) .55f else 1f).testTag("dag-icoon"), contentAlignment = Alignment.Center) {
                Text(Emoji.show(icon, ""), fontSize = emojiSp.sp, lineHeight = emojiSp.sp, maxLines = 1, softWrap = false)
            }
        }
        Text(name, fontFamily = HandFont, fontSize = fontSize, lineHeight = (fontSize.value + 4).sp, color = if (done) p.muted else p.ink,
            fontWeight = if (bold) FontWeight.Bold else null,
            onTextLayout = { layout = it },
            modifier = Modifier.weight(1f).then(if (onNameClick != null) Modifier.heightIn(min = 36.dp).clip(RoundedCornerShape(6.dp))
                .clickable(role = Role.Button, onClickLabel = nameLabel, onClick = onNameClick) else Modifier)
                .padding(top = 2.dp, bottom = 2.dp).drawWithContent {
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
        val st = (if (done) t("gedaan", "done") else t("niet gedaan", "not done")) + (state?.let { ", $it" } ?: "")
        Box(Modifier.size(if (small) 44.dp else 48.dp).clip(CircleShape).then(if (onToggle != null) Modifier.clickable(enabled = canCheck, role = Role.Checkbox) {
                animate = true
                val nowDone = onToggle()
                Feedback.haptic(view)
                if (nowDone) Feedback.pencil(ctx)
                onToggled(nowDone)
            } else Modifier).semantics { contentDescription = name; stateDescription = st },
            contentAlignment = Alignment.Center) {
            Box(Modifier.size(if (small) 26.dp else 30.dp).graphicsLayer { scaleX = pop.value; scaleY = pop.value }
                .drawBehind {
                    val s = sparkle.value
                    if (s < 1f) for (k in 0 until 8) {          // subtiele sparkle
                        val a = Math.toRadians(k * 45.0 + 22.5); val r1 = size.minDimension * (0.62f + 0.25f * s); val r2 = r1 + 5.dp.toPx() * (1 - s)
                        val c = Offset(size.width / 2, size.height / 2)
                        drawLine(p.acc.copy(alpha = 1 - s), c + Offset((cos(a) * r1).toFloat(), (sin(a) * r1).toFloat()), c + Offset((cos(a) * r2).toFloat(), (sin(a) * r2).toFloat()), 2.dp.toPx(), StrokeCap.Round)
                    }
                }
                .clip(CircleShape).background(if (done) p.acc else if (canCheck) p.surface else p.bg).border(2.dp, if (done) p.acc else p.line, CircleShape), contentAlignment = Alignment.Center) {
                if (done) SvgPaths(CHECK, if (small) 19.dp else 22.dp, p.on, 2.6f)
            }
        }
    }
}

/** 5.4: icoongrootte ten opzichte van de tekst in Dag: Groot iets kleiner dan de letters zelf, Klein duidelijk kleiner. Bewust bescheiden. */
fun dayIconFactor(size: String) = if (size == "small") 0.62f else 0.8f
