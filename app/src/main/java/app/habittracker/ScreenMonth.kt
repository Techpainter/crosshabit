package app.habittracker

import androidx.compose.runtime.getValue

import androidx.compose.ui.graphics.graphicsLayer

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.animation.core.tween
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.gestures.animateScrollBy
import kotlinx.coroutines.launch
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.time.LocalDate
import androidx.compose.ui.draw.drawBehind
import java.time.format.DateTimeFormatter
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.semantics.selected
import java.util.Locale
import kotlin.math.roundToInt

private val CELL_TEXT = TextStyle(lineHeight = 14.sp, lineHeightStyle = LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.Both),
    platformStyle = PlatformTextStyle(includeFontPadding = false))

/** Maand: voltooiing per dag op basis van de afvinkingen (historie blijft, ook na wijzigen of verwijderen). */
@Composable fun MonthScreen() {
    val p = LocalPal.current; val db = AppStore.db
    var off by rememberSaveable { mutableIntStateOf(0) }
    val filter = Ui.hf; val status = Ui.habitStatus
    val now = LocalDate.now(Reminders.zone); val first = now.withDayOfMonth(1).plusMonths(off.toLong())
    val n = first.lengthOfMonth(); val upto = if (off == 0) now.dayOfMonth else n
    val loc = I18n.locale(db.lang)
    // 5.6: tik op het zoekveld of kies een categorie: de pagina schuift vloeiend terug tot de maandnaam bovenaan staat (zoekbalk eronder)
    val header = remember { arrayOfNulls<androidx.compose.ui.layout.LayoutCoordinates>(1) }
    val scope = rememberCoroutineScope()
    // 5.9 (2.2): de zoekrij komt op dezelfde vaste hoogte als in de andere schermen (onder statusbalk en cameragat)
    val searchRow = remember { arrayOfNulls<androidx.compose.ui.layout.LayoutCoordinates>(1) }
    val limit = safeTopPx() + with(androidx.compose.ui.platform.LocalDensity.current) { SEARCH_GAP.toPx() }
    val dens = androidx.compose.ui.platform.LocalDensity.current.density
    fun toTop() = scope.launch {
        kotlinx.coroutines.delay(60)
        val vp = Ui.viewport ?: return@launch
        // 30 dec: de zoekrij blijft niet meer staan; staat de tabbalk vast, dan komen maandnaam en zoekbalk er net onder
        val below = searchRowTarget(dens)
        val c = (if (below != null) header[0] else searchRow[0])?.takeIf { it.isAttached } ?: return@launch
        val delta = c.localToRoot(androidx.compose.ui.geometry.Offset.Zero).y - (below ?: (vp.top + limit))
        if (kotlin.math.abs(delta) > 1f) Ui.scroll?.animateScrollBy(delta, androidx.compose.animation.core.tween(280, easing = androidx.compose.animation.core.FastOutSlowInEasing))
    }
    Row(Modifier.fillMaxWidth().padding(bottom = 8.dp).onGloballyPositioned { header[0] = it }, verticalAlignment = Alignment.CenterVertically) {
        NavBtn("‹", tr("previous_month"), true) { off-- }
        // 30 dec (Techpainter): maand en jaar staan direct op de foto en worden wit als die te donker is
        Text(first.format(DateTimeFormatter.ofPattern("MMMM yyyy", loc)).replaceFirstChar { it.titlecase(loc) }, color = photoText(p.ink, strong = true), fontSize = 16.sp,
            fontWeight = FontWeight.Bold, textAlign = TextAlign.Center, style = photoShadow(), modifier = Modifier.weight(1f).testTag("maandtitel"))
        NavBtn("›", tr("next_month"), off < 0) { if (off < 0) off++ }
    }
    // 5.3: zoekbalk (zoals bij Inspiratie) met het filter ernaast. Bij zoeken schuift het veld omhoog, maar maand en jaar blijven in beeld.
    var query by rememberSaveable { mutableStateOf("") }
    var focused by remember { mutableStateOf(false) }
    // 5.4: het filter staat links ín het zoekveld (zoals in Habits); rechts ernaast het sorteericoon (zoals in de andere tabbladen)
    val q = query.trim()
    val ctx = androidx.compose.ui.platform.LocalContext.current
    // 5.6: alle habits in je planning staan in Maand (ook zonder afvinking), standaard ingeklapt; daarnaast habits met een afvinking deze maand
    // 5.6.1: verwijderde habits met geschiedenis staan apart onderaan in "Archief"; wat net definitief is verwijderd (melding loopt nog) is al weg
    // 5.13 (gelijk aan web, 19 dec): onder Alles ook Actief en Gepauzeerd (dezelfde keuze als in Habits)
    // 31 dec (Techpainter: na een reset stond er nog een habit onder "Nog nooit afgevinkt"): wat in deze sessie werd onthouden, hoort bij de
    // vorige gegevens; na een reset of import begint Voortgang weer leeg
    if (MonthKeepOf[0] !== db) { MonthKeepOf[0] = db; MonthKeep.clear() }
    val all = db.sortMonth(db.month(first, filter, MonthKeep)).filter { it.habitId !in MonthPurging }
        .filter { r -> status == "" || (if (r.archived) null else db.habit(r.habitId))?.let { db.statusPass(it, status) } == true }
    // 5.13 (gelijk aan web): de mappen komen uit het filter (gedeeld met Dag en Habits)
    // 31 dec: een habit die niet in je planning staat en nog nooit is afgevinkt, hoort nergens in Voortgang (ook niet bij de verborgen habits)
    val everAll = db.everTicked()
    val live = all.filter { !it.archived && (db.habit(it.habitId)?.active == true || it.habitId in everAll) }; val gone = all.filter { it.archived }
    // geplande dagen van de hele maand (ook komende) per habit, voor de holle en gestippelde cellen en het percentage
    fun plannedOf(r: Db.MonthRow): Set<Int> {
        val out = HashSet<Int>()
        val h = (if (r.archived) db.archived(r.habitId)?.habit else db.habit(r.habitId)) ?: return out
        for (d in 1..n) { val date = first.withDayOfMonth(d); if (if (r.archived) date.dayOfWeek.value in h.days else db.scheduledOn(h, date.toString())) out += d }
        return out
    }
    // 31 dec (wens van Techpainter): een habit die nog nooit is afgevinkt (ook niet deels) staat niet in het overzicht, ook niet als hij gepland
    // is; pas na de eerste afvinking wel. Onderaan staat hoeveel er verborgen zijn; "Tonen" laat ze alsnog zien. Tijdens zoeken staat hij er wel.
    // 31 dec (Techpainter): ook een habit die je net uitvinkte en daardoor geen enkele afvinking meer heeft, gaat meteen naar de verborgen habits
    var showEmpty by rememberSaveable(db) { mutableStateOf(false) }      // na een reset weer verborgen
    val ever = everAll
    val empty = live.filter { it.habitId !in ever }
    val visible = if (showEmpty) live else live.filter { it !in empty }
    // alleen zichtbare habits tellen mee; staat er één dicht, dan klapt één tik alles uit
    val shownIds = visible.map { it.habitId }
    // 5.6: tijdens zoeken klappen de gevonden habits tijdelijk uit; hier dichtgetikt = alleen voor deze zoekopdracht
    val searchClosed = remember { mutableStateListOf<String>() }
    LaunchedEffect(q.isEmpty()) { if (q.isEmpty()) searchClosed.clear() }
    var seenFilter by remember { mutableStateOf(filter) }
    LaunchedEffect(filter) { if (filter != seenFilter) { seenFilter = filter; toTop() } }
    Row(Modifier.stickyTop(searching = q.isNotEmpty() || focused).fillMaxWidth().padding(bottom = 8.dp).onGloballyPositioned { searchRow[0] = it }, verticalAlignment = Alignment.CenterVertically) {
        // 30 dec (Techpainter): het zoekveld houdt de kleuren van het thema, ook op een donkere foto
        androidx.compose.runtime.CompositionLocalProvider(LocalPal provides themeText()) { MonthSearch(query, { focused = it; if (it) toTop() }, { toTop() }, Modifier.weight(1f)) { query = it } }
        val anyOpen = shownIds.isNotEmpty() && shownIds.all { it in db.settings.monthOpen }
        FoldAllButton(anyOpen, enabled = q.isEmpty()) {
            // 22 dec (wens van Techpainter): in één keer, zonder in- of uitklapanimatie
            FoldAllNow.run { if (anyOpen) db.settings.monthOpen.removeAll(shownIds.toSet()) else db.settings.monthOpen.addAll(shownIds.filter { it !in db.settings.monthOpen }); Ui.commit(ctx) }
        }
        SortIcon(db.settings.monthSort, 26.dp, MONTH_SORTS, default = "color") { db.setMonthSort(it) }
    }
    FilterChip("month")
    // 5.3: alleen habits waarin deze maand iets is afgevinkt, en habits met dezelfde mapkleur bij elkaar (in de volgorde waarin de kleur voor het eerst voorkomt)
    // 5.4: in de gekozen volgorde (standaard "Op kleur")
    // 5.5: een habit die je hier net hebt af- of uitgevinkt, blijft tijdens deze sessie staan (ook als er niets meer is afgevinkt)
    val total = all.sumOf { it.checks }                          // 5.13 (gelijk aan web, 22 dec): elk afgevinkt tijdstip telt
    val firstDay = firstDayOfWeek(loc)
    // zolang je zoekt, blijft de zoekbalk bovenaan staan: genoeg ruimte eronder, ook bij weinig of geen treffers
    // 5.6.2: ook als de gekozen categorie leeg is ("Nog niets om te tellen"): anders schoot de pagina terug en zakte de zoekbalk weg
    val searchRoom = @Composable { if (q.isNotEmpty() || focused) Spacer(Modifier.height(with(androidx.compose.ui.platform.LocalDensity.current) { (Ui.viewport?.height ?: 0f).toDp() })) }
    // 30 dec (Techpainter): teksten direct op de foto volgen de helderheid van de foto
    if (all.isEmpty()) { Text(tr("nothing_to_count_yet"), color = photoText(p.muted), style = photoShadow(), fontSize = 15.sp, modifier = Modifier.padding(16.dp)); searchRoom(); return }
    // 31 dec (wens van Techpainter, variant B): staat er nog niets in het overzicht (alles nog nooit afgevinkt), dan één kaart met uitleg en
    // een knop om de habits alsnog te tonen; de totaalzin, het info-rondje en "geen habit gevonden" horen daar niet bij
    val main = live.filter { it !in empty }
    val emptyView = q.isEmpty() && main.isEmpty() && empty.isNotEmpty() && !showEmpty
    val fade = if (rememberReducedMotion()) 0 else 320
    if (!emptyView) Text((if (off == 0) tr("month_total_so_far", trn("n_times", total), trn("n_days", upto)) else tr("month_total", trn("n_times", total), trn("n_days", upto))),
        color = photoText(p.muted), style = photoShadow(), fontSize = 13.sp, lineHeight = 18.sp, modifier = Modifier.padding(bottom = 2.dp))          // 22 dec (gelijk aan web .mlegend-head margin -6): het info-rondje dichter onder de zin
    val rows = if (q.isEmpty()) main else live.filter { monthMatches(it.name, q) }
    // na "Tonen" staan de nog nooit afgevinkte habits apart onder hun eigen kopje
    val hiddenRows = if (q.isEmpty() && showEmpty) empty else emptyList()
    val goneRows = if (q.isEmpty()) gone else gone.filter { monthMatches(it.name, q) }
    if (q.isNotEmpty() && rows.isEmpty() && goneRows.isEmpty()) Text(tr("no_habit_found_for_0", q), color = photoText(p.muted), style = photoShadow(), fontSize = 14.sp, modifier = Modifier.padding(vertical = 8.dp, horizontal = 4.dp))
    val lead = (first.dayOfWeek.value - firstDay + 7) % 7
    val letters = dayLetters(db.lang)
    val heads = List(7) { i -> letters.getOrElse((firstDay - 1 + i) % 7) { "" }.replaceFirstChar { it.titlecase(loc) } }
    // afgevinkte geplande dagen ÷ geplande dagen tot en met vandaag (ook eenmalige, zonder overgeslagen dagen)
    fun percentOf(r: Db.MonthRow, planned: Set<Int>): String {
        val plan = planned.filter { it <= upto }
        // een deels afgevinkte dag telt naar verhouding mee (1 van 2 tijdstippen = een halve dag)
        return formatPercent(if (plan.isEmpty()) null else plan.sumOf { r.credit[it] ?: 0.0 } / plan.size, loc, tr("month_percent_none"))
    }
    if (!emptyView) MonthLegend(first)
    androidx.compose.animation.AnimatedVisibility(emptyView, enter = androidx.compose.animation.fadeIn(tween(fade)),
        exit = androidx.compose.animation.fadeOut(tween(fade)) + androidx.compose.animation.shrinkVertically(tween(fade))) {
        MonthEmptyCard(empty.size) { showEmpty = true }
    }
    var renaming by remember { mutableStateOf<String?>(null) }; var renameText by remember { mutableStateOf("") }
    // 5.6.2: icoonvak per lijst (actieve habits en Archief apart): heeft er minstens één een icoon, dan beginnen alle namen op dezelfde x
    val liveSlot = (rows + hiddenRows).any { !db.habit(it.habitId)?.icon.isNullOrEmpty() }      // 31 dec: ook de habits onder "Nog nooit afgevinkt"
    val goneSlot = goneRows.any { !db.archived(it.habitId)?.habit?.icon.isNullOrEmpty() }
    @Composable fun card(r: Db.MonthRow, handle: Modifier) {
        // 5.6: eigen stand (bewaard), behalve tijdens zoeken: dan zijn de gevonden habits uitgeklapt
        val id = r.habitId
        val open = if (q.isNotEmpty()) id !in searchClosed else id in db.settings.monthOpen
        // 5.6.1: vegen. Actief: rechts = alleen de naam wijzigen, links niets. Archief: rechts = knop "Herstellen", links = rode knop "Verwijderen".
        if (!r.archived && renaming == id) { MonthRename(renameText, { renameText = it }, onSave = {
            if (db.renameHabit(id, renameText)) { renaming = null; Ui.commit(ctx) } }) { renaming = null }; return }
        if (r.archived) SwipeCard(onEdit = { restoreFromArchive(ctx, id) }, onDelete = { purgeWithUndo(ctx, id, r.name) },
            editButton = tr("restore"), editLabel = tr("restore_0", r.name), deleteLabel = tr("delete_0", r.name), modifier = Modifier.padding(bottom = 8.dp).testTag("archief-$id")) {
            val planned = plannedOf(r)
            MonthCard(r, null, null, planned, db.archived(id)?.habit?.icon, goneSlot, open, upto, n, lead, heads, today = if (off == 0) now.dayOfMonth else 0, first = first, percent = percentOf(r, planned), handle = handle) {
                if (q.isNotEmpty()) { if (id in searchClosed) searchClosed.remove(id) else searchClosed.add(id) }
                else { if (id in db.settings.monthOpen) db.settings.monthOpen.remove(id) else db.settings.monthOpen.add(id); Ui.commit(ctx) }
            }
        } else SwipeCard(onEdit = { renaming = id; renameText = r.name }, onDelete = null, modifier = Modifier.padding(bottom = 8.dp).testTag("maand-$id")) {
        val planned = plannedOf(r); val fo = db.habit(id)?.let { db.folder(it.folderId) }
        MonthCard(r, folderFill(fo?.color), fo?.name(db.lang), planned, db.habit(id)?.icon, liveSlot, open, upto, n, lead, heads, today = if (off == 0) now.dayOfMonth else 0,
            first = first, percent = percentOf(r, planned), handle = handle) {
            if (q.isNotEmpty()) { if (id in searchClosed) searchClosed.remove(id) else searchClosed.add(id) }
            else { if (id in db.settings.monthOpen) db.settings.monthOpen.remove(id) else db.settings.monthOpen.add(id); Ui.commit(ctx) }
        }
        }
    }
    // 5.5: bij "Handmatig" (en niet zoekend) lang indrukken en slepen om de volgorde te veranderen; die volgorde blijft bewaard
    if (db.settings.monthSort == "manual" && q.isEmpty()) {
        val ids = rows.map { it.habitId }
        ReorderColumn(rows, { it.habitId }, { from, to -> db.moveInMonth(ids, from, to); Ui.commit(ctx) }) { r, _, handle -> card(r, handle) }
    } else for (r in rows) key(r.habitId) { card(r, Modifier) }
    // 31 dec (wens van Techpainter, variant B): onder je habits een rustige regel met de knop Tonen
    if (q.isEmpty() && empty.isNotEmpty() && !showEmpty && !emptyView) Row(Modifier.fillMaxWidth().padding(start = 4.dp, top = 4.dp, bottom = 8.dp).testTag("maand-verborgen"),
        verticalAlignment = Alignment.CenterVertically) {
        Text(trn("month_hidden_habits", empty.size), color = photoText(p.muted), style = photoShadow(), fontSize = 14.sp, modifier = Modifier.weight(1f))
        MonthPill(tr("month_hidden_show"), Modifier.semantics { stateDescription = tr("collapsed") }.testTag("maand-tonen")) { showEmpty = true }
    }
    // na Tonen: onder "Nog nooit afgevinkt", iets gedimd; vink je er een af, dan gaat hij vanzelf naar je andere habits
    val keptHidden = remember { arrayOf(emptyList<Db.MonthRow>()) }; if (hiddenRows.isNotEmpty()) keptHidden[0] = hiddenRows
    androidx.compose.animation.AnimatedVisibility(hiddenRows.isNotEmpty(),
        enter = androidx.compose.animation.fadeIn(tween(fade)) + androidx.compose.animation.expandVertically(tween(fade)),
        exit = androidx.compose.animation.fadeOut(tween(fade)) + androidx.compose.animation.shrinkVertically(tween(fade))) {
        Column(Modifier.fillMaxWidth()) {
            Row(Modifier.fillMaxWidth().padding(start = 4.dp, top = if (main.isEmpty()) 4.dp else 10.dp, bottom = 8.dp).testTag("maand-nooit"), verticalAlignment = Alignment.CenterVertically) {
                Text(tr("month_never_head"), color = photoText(p.muted), style = photoShadow(), fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                Box(Modifier.padding(start = 10.dp).weight(1f).height(1.dp).background(photoText(p.muted).copy(alpha = .35f)))
            }
            for (r in keptHidden[0]) key("nooit:" + r.habitId) { Box(Modifier.alpha(.82f)) { card(r, Modifier) } }
            Row(Modifier.fillMaxWidth().padding(top = 2.dp, bottom = 8.dp), horizontalArrangement = Arrangement.End) {
                MonthPill(tr("month_hidden_hide"), Modifier.semantics { stateDescription = tr("expanded") }.testTag("maand-tonen")) { showEmpty = false }
            }
        }
    }
    // 5.6.1: Archief: verwijderde habits met geschiedenis, onderaan, standaard dicht. Geen lege groep.
    if (goneRows.isNotEmpty()) {
        val aOpen = q.isNotEmpty() || db.settings.monthArchiveOpen
        ArchiveHeader(goneRows.size, aOpen, enabled = q.isEmpty()) { db.settings.monthArchiveOpen = !db.settings.monthArchiveOpen; Ui.commit(ctx) }
        if (aOpen) for (r in goneRows) key("archief:" + r.habitId) { card(r, Modifier) }
    }
    searchRoom()
}

/** 31 dec (wens van Techpainter, variant B): omrande knop in Voortgang (Tonen, Verbergen, "5 habits tonen"); leesbaar op een foto */
@Composable private fun MonthPill(text: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val p = LocalPal.current; val shape = RoundedCornerShape(20.dp)
    Box(modifier.heightIn(min = 48.dp).clickable(role = Role.Button, interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }, indication = null, onClick = onClick),
        contentAlignment = Alignment.Center) {
        Text(text, color = p.ink, fontSize = 14.sp, fontWeight = FontWeight.SemiBold,
            modifier = Modifier.clip(shape).background(p.surface.copy(alpha = .92f)).border(1.dp, p.sage, shape).padding(horizontal = 18.dp, vertical = 9.dp))
    }
}

/** 31 dec (wens van Techpainter, variant B): nog niets in het overzicht: wat je moet doen, en de verborgen habits alsnog tonen */
@Composable private fun MonthEmptyCard(n: Int, onShow: () -> Unit) {
    val p = LocalPal.current
    Column(Modifier.fillMaxWidth().padding(top = 14.dp, bottom = 8.dp).glassCard(p, RoundedCornerShape(18.dp), p.surface)
        .padding(horizontal = 22.dp, vertical = 24.dp).testTag("maand-verborgen"), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.size(46.dp).clip(androidx.compose.foundation.shape.CircleShape).background(p.sage.copy(alpha = .16f)), contentAlignment = Alignment.Center) {
            androidx.compose.foundation.Canvas(Modifier.size(24.dp)) {
                val u = size.width / 24f
                val path = androidx.compose.ui.graphics.Path().apply { moveTo(5f * u, 12.5f * u); lineTo(9.5f * u, 17f * u); lineTo(19f * u, 7.5f * u) }
                drawPath(path, p.sage, style = androidx.compose.ui.graphics.drawscope.Stroke(2.2f * u, cap = androidx.compose.ui.graphics.StrokeCap.Round, join = androidx.compose.ui.graphics.StrokeJoin.Round))
            }
        }
        Text(tr("month_empty_title"), color = p.ink, fontSize = 18.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 14.dp))
        Text(tr("month_empty_hint"), color = p.muted, fontSize = 14.5.sp, lineHeight = 21.sp, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 6.dp, bottom = 10.dp))
        MonthPill(trn("month_show_n", n), Modifier.testTag("maand-tonen"), onShow)
    }
}

/**
 * 5.6: één klein icoon naast de zoekbalk, zonder menu. Staat er een kalender open: twee chevrons naar elkaar toe (alles inklappen);
 * alles dicht: twee chevrons van elkaar af (alles uitklappen). Tijdens zoeken gedempt en zonder functie.
 */
@Composable fun FoldAllButton(anyOpen: Boolean, enabled: Boolean, tag: String = "maand-alles", modifier: Modifier = Modifier.size(44.dp), onClick: () -> Unit) {
    val p = LocalPal.current
    val reduce = rememberReducedMotion()
    // 0 = van elkaar af (uitklappen), 1 = naar elkaar toe (inklappen); veert zacht mee
    // 22 dec (wens van Techpainter: voelde traag): het icoon draait meteen om; het open- of dichtklappen volgt een beeld later
    var shown by remember { mutableStateOf(anyOpen) }
    LaunchedEffect(anyOpen) { shown = anyOpen }
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    val tap = { shown = !shown; scope.launch { androidx.compose.runtime.withFrameNanos { }; onClick() }; Unit }
    val k by androidx.compose.animation.core.animateFloatAsState(if (shown) 1f else 0f,
        if (reduce) androidx.compose.animation.core.snap() else androidx.compose.animation.core.spring(dampingRatio = .7f, stiffness = 900f), label = "fold-all")
    val label = if (anyOpen) tr("collapse_all") else tr("expand_all")
    val ink = photoText(p.ink, strong = true)      // 30 dec: naast de zoekbalk staat het icoon direct op de foto
    Box(modifier.alpha(if (enabled) 1f else .35f).clip(androidx.compose.foundation.shape.CircleShape)
        .then(if (enabled) Modifier.clickable(interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }, indication = null, role = Role.Button, onClick = tap) else Modifier)
        .semantics { contentDescription = label; if (!enabled) disabled() }.testTag(tag), contentAlignment = Alignment.Center) {
        androidx.compose.foundation.Canvas(Modifier.size(22.dp)) {
            val w = size.width; val h = size.height; val sw = 2.2.dp.toPx(); val c = ink
            // bovenste chevron: punt naar beneden (k=1) of naar boven (k=0); onderste andersom
            fun chev(yBase: Float, dir: Float) {
                val tip = yBase + dir * h * .11f
                drawLine(c, androidx.compose.ui.geometry.Offset(w * .2f, yBase - dir * h * .11f), androidx.compose.ui.geometry.Offset(w * .5f, tip), sw, androidx.compose.ui.graphics.StrokeCap.Round)
                drawLine(c, androidx.compose.ui.geometry.Offset(w * .8f, yBase - dir * h * .11f), androidx.compose.ui.geometry.Offset(w * .5f, tip), sw, androidx.compose.ui.graphics.StrokeCap.Round)
            }
            val d = 2f * k - 1f
            chev(h * .22f, d); chev(h * .78f, -d)
        }
    }
}
/** 5.6.1: habits die net definitief zijn verwijderd; de melding "Ongedaan maken" loopt nog (pas daarna is de geschiedenis echt weg). */
private val MonthPurging = mutableStateListOf<String>()

/** 5.6.1: herstellen uit het Archief: de habit staat weer in Habits, met zijn geschiedenis en laatste instellingen. */
private fun restoreFromArchive(ctx: android.content.Context, id: String) {
    val h = AppStore.dbRaw.restoreArchived(id) ?: return
    Ui.commit(ctx); Ui.fb = tr("habit_0_restored", h.name(AppStore.dbRaw.lang))
}
/** 5.6.1: definitief verwijderen: meteen uit het Archief; pas als de melding "Ongedaan maken" verloopt, worden de afvinkingen gewist. */
private fun purgeWithUndo(ctx: android.content.Context, id: String, name: String) {
    MonthPurging += id
    Ui.scope?.launch {
        val undo = Ui.toast(tr("0_deleted", name), tr("undo"))
        MonthPurging -= id
        if (!undo) { AppStore.dbRaw.purgeArchived(id); Ui.commit(ctx) } else AppStore.bump()
    } ?: run { MonthPurging -= id; AppStore.dbRaw.purgeArchived(id); Ui.commit(ctx) }
}

/** 5.6.1: kop van de groep "Archief (n)" onderaan Maand: tik = open of dicht (tijdens zoeken open). */
@Composable private fun ArchiveHeader(count: Int, open: Boolean, enabled: Boolean, onToggle: () -> Unit) {
    val p = LocalPal.current; val title = tr("tasks_archive") + " ($count)"
    Row(Modifier.fillMaxWidth().padding(top = 10.dp, bottom = 6.dp).heightIn(min = 48.dp).clip(RoundedCornerShape(10.dp))
        .then(if (enabled) Modifier.clickable(interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }, indication = null, role = Role.Button, onClick = onToggle) else Modifier)
        .semantics(mergeDescendants = true) { heading(); stateDescription = if (open) tr("expanded") else tr("collapsed") }
        .testTag("maand-archief").padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Body(title, 15.sp, FontWeight.SemiBold, Modifier.weight(1f))
        Text(if (open) "▴" else "▾", color = p.muted, fontSize = 14.sp, modifier = Modifier.padding(end = 10.dp))
    }
}

/** 5.6.1: vegen naar rechts op een actieve habit in Maand: alleen de naam wijzigen. Annuleren (of terug) verandert niets. */
@Composable private fun MonthRename(text: String, onText: (String) -> Unit, onSave: () -> Unit, onCancel: () -> Unit) {
    val p = LocalPal.current
    val field = androidx.compose.material3.OutlinedTextFieldDefaults.colors(focusedBorderColor = p.acc, unfocusedBorderColor = p.line, focusedTextColor = p.ink, unfocusedTextColor = p.ink)
    Column(Modifier.fillMaxWidth().padding(bottom = 8.dp)) {
        androidx.compose.material3.OutlinedTextField(text, { onText(it.take(60)) }, Modifier.aboveKeyboard().fillMaxWidth().testTag("maand-naam"), singleLine = true,
            label = { Text(tr("name")) }, shape = RoundedCornerShape(10.dp), colors = field)
        Row(Modifier.padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Btn(tr("save"), primary = true, enabled = text.isNotBlank(), modifier = Modifier.weight(1f)) { onSave() }
            Btn(tr("cancel"), modifier = Modifier.weight(1f)) { onCancel() }
        }
    }
}

/** 5.5: habits die in deze sessie vanuit Maand zijn af- of uitgevinkt: die blijven zichtbaar, ook zonder afvinking. */
private val MonthKeep = mutableStateListOf<String>()
private val MonthKeepOf = arrayOfNulls<Db>(1)

/** Zoekt in de naam van de habit, zonder op hoofdletters of accenten te letten. */
fun monthMatches(name: String, q: String): Boolean {
    fun norm(x: String) = java.text.Normalizer.normalize(x, java.text.Normalizer.Form.NFD).replace(Regex("\\p{M}+"), "").lowercase()
    return norm(name).contains(norm(q.trim()))
}

/** Tekst op een gevulde cel: wit of donkere inkt (#2B2620), wat het meeste contrast geeft. */
internal fun cellInk(fill: androidx.compose.ui.graphics.Color): androidx.compose.ui.graphics.Color {
    val dark = androidx.compose.ui.graphics.Color(0xFF2B2620)
    return if (contrastRatio(fill, androidx.compose.ui.graphics.Color.White) >= contrastRatio(fill, dark)) androidx.compose.ui.graphics.Color.White else dark
}
/**
 * De mapkleur als rand en cijfer op de kaart. Lichte pastels zijn op de lichte kaart onleesbaar; dan wordt de kleur stap voor stap
 * donkerder (in donker: lichter) tot hij 4,5:1 haalt. Zo blijft het de kleur van de map, maar wel leesbaar.
 */
internal fun folderStrong(fill: androidx.compose.ui.graphics.Color, surface: androidx.compose.ui.graphics.Color, dark: Boolean): androidx.compose.ui.graphics.Color {
    val toward = if (dark) androidx.compose.ui.graphics.Color.White else androidx.compose.ui.graphics.Color(0xFF2B2620)
    for (i in 0..20) { val c = androidx.compose.ui.graphics.lerp(fill, toward, i / 20f); if (contrastRatio(c, surface) >= 4.5) return c }
    return toward
}
/** Eerste dag van de week (1 = maandag tot 7 = zondag) voor [loc]. */
internal fun firstDayOfWeek(loc: Locale): Int = java.time.temporal.WeekFields.of(loc).firstDayOfWeek.value
/** "9%" volgens de taal (geheel getal), of [none] zonder geplande dagen. */
internal fun formatPercent(f: Double?, loc: Locale, none: String): String =
    if (f == null) none else java.text.NumberFormat.getPercentInstance(loc).apply { maximumFractionDigits = 0 }.format(f)
/** De mapkleur van een habit ("RRGGBB" uit de pastelreeks), of null zonder kleur. */
internal fun folderFill(hex: String?): androidx.compose.ui.graphics.Color? = hex?.toLongOrNull(16)?.let { androidx.compose.ui.graphics.Color(0xFF000000 or it) }

/** Gestippelde rand met afgeronde hoeken (komend en deels). */
private fun Modifier.dashedBorder(color: androidx.compose.ui.graphics.Color, width: androidx.compose.ui.unit.Dp, radius: androidx.compose.ui.unit.Dp): Modifier = this.drawBehind {
    val w = width.toPx()
    drawRoundRect(color, topLeft = androidx.compose.ui.geometry.Offset(w / 2, w / 2), size = androidx.compose.ui.geometry.Size(size.width - w, size.height - w),
        cornerRadius = androidx.compose.ui.geometry.CornerRadius(radius.toPx()),
        style = androidx.compose.ui.graphics.drawscope.Stroke(w, pathEffect = androidx.compose.ui.graphics.PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 3.dp.toPx()))))
}

/**
 * 5.10 (gelijk aan web 5.13 tot 5.15): één habit in Maand: een uitklapbare kaart met een streep in de mapkleur links, daaronder de map als pil en
 * "N× afgevinkt · P%" (afgevinkte geplande dagen ÷ geplande dagen tot en met vandaag). De kalender heeft vaste cellen (breder dan hoog, 0,7):
 * afgevinkt = gevuld in de mapkleur, niet afgevinkt = rand, komend = stippellijn, deels = stippellijn met lichte vulling, vandaag = ring in de tekstkleur.
 * Kleur is nooit het enige verschil; elke cel heeft een label met datum en stand.
 */
@Composable private fun MonthCard(r: Db.MonthRow, fill: androidx.compose.ui.graphics.Color?, folderName: String?, planned: Set<Int>, icon: String?, iconSlot: Boolean, open: Boolean,
                                  upto: Int, n: Int, lead: Int, heads: List<String>, today: Int, first: LocalDate, percent: String, handle: Modifier, onToggle: () -> Unit) {
    val p = LocalPal.current; val db = AppStore.db; val ctx = androidx.compose.ui.platform.LocalContext.current; val view = androidx.compose.ui.platform.LocalView.current
    val habit = db.habit(r.habitId)
    var timesFor by remember { mutableStateOf<String?>(null) }          // datum waarvoor het tijdenmenu open staat
    /** 5.5: afvinken vanuit Maand werkt precies zoals in Dag: per dag, en bij meer tijden per tijdstip. Direct zichtbaar, geen klikanimatie. */
    fun tap(date: String) {
        val h = habit ?: return
        if (h.times.size > 1) { timesFor = date; return }
        if (r.habitId !in MonthKeep) MonthKeep += r.habitId
        val nowDone = db.toggleCheck(h.id, date, h.times.firstOrNull(), real = true); Ui.commit(ctx)
        Feedback.haptic(view); if (nowDone) Feedback.pencil(ctx)
    }
    val ff = fill ?: p.acc                                            // zonder mapkleur: de kleur van de knoppen
    val fi = if (fill != null) cellInk(fill) else p.on
    val fc = folderStrong(ff, p.surface, p.dark)
    val count = trn("month_done_count", r.checks, percent)
    val loc = I18n.locale(db.lang)
    val dayFmt = DateTimeFormatter.ofPattern("d MMMM", loc)
    Column(Modifier.fillMaxWidth().then(handle).glassCard(p, RoundedCornerShape(12.dp), p.surface)) {      // 5.11: verloop, licht randje bovenin en korte schaduw (gelijk aan web)
        // 5.4: geen klikanimatie (geen rimpel) bij tikken op de kop; de mapkleur staat als smalle streep links
        // 5.12 (gelijk aan web): de kopbalk heeft de mapkleur (licht, met verloop); een map zonder kleur krijgt een rustige beige balk
        val head = pastel(habit?.let { db.folder(it.folderId ?: NEW_FOLDER)?.color }, p)?.let { colorFill(it) } ?: (if (p.dark) androidx.compose.ui.graphics.Color(0xFF333840) else androidx.compose.ui.graphics.Color(0xFFE8E0D2)).copy(alpha = LocalCardA.current)
        Row(Modifier.fillMaxWidth().heightIn(min = 44.dp).background(head).background(androidx.compose.ui.graphics.Brush.verticalGradient(listOf(p.sheenHi, p.sheenLo)))
            .drawBehind { drawRect(androidx.compose.ui.graphics.Color.White.copy(alpha = if (p.dark) .13f else .6f), size = androidx.compose.ui.geometry.Size(size.width, 1.5f.dp.toPx())) }
            .testTag("maand-kop")
            .clickable(interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }, indication = null, role = Role.Button, onClick = onToggle)
            .semantics { contentDescription = "${r.name}: ${if (folderName != null) "$folderName, " else ""}$count"
                stateDescription = if (open) tr("expanded") else tr("collapsed") }
            .padding(horizontal = 12.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
            // 5.6: het icoon van de habit staat naast de naam
            // 5.6.2: met een icoon in de lijst een vast icoonvak voor elke regel (zie IconSlot)
            IconSlot(icon, iconSlot, 15f, Modifier.align(Alignment.Top).padding(end = 8.dp, top = 1.dp).then(if (icon.isNullOrEmpty()) Modifier else Modifier.testTag("maand-icoon")).clearAndSetSemantics { }, "maand-icoonvak") { Text(icon!!, fontSize = 15.sp, lineHeight = 20.sp) }
            Column(Modifier.weight(1f).padding(end = 12.dp)) {
                Body(r.name, 15.sp, FontWeight.Medium)
                Row(Modifier.padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (folderName != null) FolderPill(folderName, ff, Modifier.weight(1f, fill = false))
                    Text(count, color = p.ink, fontSize = 12.sp, lineHeight = 16.sp, modifier = Modifier.testTag("maand-telling"))
                }
            }
            // hetzelfde v-tje als op de habitkaart
            val reduced = rememberReducedMotion()
            val rot by androidx.compose.animation.core.animateFloatAsState(if (open) 180f else 0f, if (reduced) androidx.compose.animation.core.snap() else androidx.compose.animation.core.spring(dampingRatio = .62f, stiffness = androidx.compose.animation.core.Spring.StiffnessMediumLow), label = "mchev")
            Box(Modifier.padding(start = 10.dp).size(20.dp).graphicsLayer { rotationZ = rot }, contentAlignment = Alignment.Center) { SvgPaths(listOf("M6 9l6 6 6-6"), 18.dp, p.ink, 2f) }
        }
        Expand(open) {      // 5.4: rustig uitklappen zonder na te veren (5.9: gedeeld met Habits en Inspiratie)
            androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxWidth().padding(start = 10.dp, end = 10.dp, top = 12.dp, bottom = 14.dp)) {
                val gap = 4.dp
                val cell = minOf(46.dp, (maxWidth - 24.dp - gap * 6) / 7)          // nooit breder dan de kaart; op een smal scherm krimpen de cellen mee
                Column(Modifier.align(Alignment.Center).width(cell * 7 + gap * 6).semantics(mergeDescendants = false) { contentDescription = tr("calendar_0", r.name) },
                    verticalArrangement = Arrangement.spacedBy(gap)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(gap), modifier = Modifier.padding(bottom = 2.dp)) {
                        heads.forEach { Text(it, Modifier.width(cell), color = p.muted, fontSize = 12.sp, lineHeight = 16.sp, fontWeight = FontWeight.Medium, textAlign = TextAlign.Center, maxLines = 1) }
                    }
                    (List(lead) { 0 } + (1..n).toList()).chunked(7).forEach { week ->
                        Row(horizontalArrangement = Arrangement.spacedBy(gap)) {
                            for (i in 0 until 7) {
                                val d = week.getOrNull(i) ?: 0
                                if (d == 0) { Spacer(Modifier.width(cell).height(cell * 0.7f)); continue }
                                val on = d in r.days; val part = d in r.partial          // deels: niet alle tijdstippen afgevinkt
                                val isToday = d == today; val future = d > upto; val plan = d in planned
                                val canTap = habit != null && !future
                                val date = first.withDayOfMonth(d).toString()
                                val state = when { on -> tr("month_cell_done"); part -> tr("month_cell_partial"); plan -> tr(if (future) "month_cell_upcoming" else "month_cell_not_done"); else -> tr("month_cell_not_planned") }
                                val label = LocalDate.parse(date).format(dayFmt) + ", " + state + if (isToday) ", " + tr("today") else ""
                                val shape = RoundedCornerShape(9.dp)
                                val textColor = when { on -> fi; part || (plan && !on) -> fc; future -> p.muted; else -> p.ink }
                                Box(Modifier.width(cell).height(cell * 0.7f)
                                    .then(if (isToday) Modifier.drawBehind {          // ring van 2dp in de tekstkleur, 2dp buiten de cel
                                        val w = 2.dp.toPx(); val o = 2.dp.toPx() + w / 2
                                        drawRoundRect(p.ink, topLeft = androidx.compose.ui.geometry.Offset(-o, -o), size = androidx.compose.ui.geometry.Size(size.width + 2 * o, size.height + 2 * o),
                                            cornerRadius = androidx.compose.ui.geometry.CornerRadius(9.dp.toPx() + o), style = androidx.compose.ui.graphics.drawscope.Stroke(w))
                                    } else Modifier)
                                    .clip(shape)
                                    .background(when { on -> ff; part -> ff.copy(alpha = .35f); else -> androidx.compose.ui.graphics.Color.Transparent })
                                    .then(when {
                                        on -> Modifier
                                        part || (plan && future) -> Modifier.dashedBorder(fc, 1.5.dp, 9.dp)
                                        plan -> Modifier.border(1.5.dp, fc, shape)
                                        else -> Modifier
                                    })
                                    .then(if (canTap) Modifier.clickable(interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }, indication = null,
                                        role = Role.Checkbox, onClickLabel = tr("check_off")) { tap(date) } else Modifier)
                                    .semantics { contentDescription = label }
                                    .then(if (canTap) Modifier.testTag(if (isToday && !on && !part) "maand-vandaag" else "maand-dag-$d") else Modifier),
                                    contentAlignment = Alignment.Center) {
                                    Text("$d", fontSize = 14.sp, color = textColor, fontWeight = if (on) FontWeight.Medium else null, style = CELL_TEXT.copy(lineHeight = 14.sp))
                                }
                            }
                        }
                    }
                }
            }
        }
    }
    val tf = timesFor
    if (tf != null && habit != null) MonthTimesMenu(habit, tf, onKeep = { if (r.habitId !in MonthKeep) MonthKeep += r.habitId }) { timesFor = null }
}

/** 5.5: bij een habit met meer tijden: een klein menu met de tijden van die dag; tik = af- of uitvinken (zoals de losse regels in Dag). */
@Composable private fun MonthTimesMenu(h: Habit, date: String, onKeep: () -> Unit, onDismiss: () -> Unit) {
    val p = LocalPal.current; val db = AppStore.db; val ctx = androidx.compose.ui.platform.LocalContext.current; val view = androidx.compose.ui.platform.LocalView.current
    MenuPopup(up = false, alignEnd = false, onDismiss = onDismiss) {
        Column(Modifier.widthIn(min = 160.dp, max = 240.dp).menuBox(p).testTag("maand-tijden")) {
            Box(Modifier.fillMaxWidth().heightIn(min = MENU_ROW).padding(horizontal = 14.dp), contentAlignment = Alignment.CenterStart) {
                Text(LocalDate.parse(date).format(DateTimeFormatter.ofPattern("EEEE d MMMM", I18n.locale(db.lang))), color = p.softText, fontSize = 14.sp, maxLines = 1)
            }
            MenuDivider()
            for (t in h.times) key(t) {
                MenuRow(t, db.hasCheck(h.id, date, t)) {
                    onKeep(); val nowDone = db.toggleCheck(h.id, date, t, real = true); Ui.commit(ctx)
                    Feedback.haptic(view); if (nowDone) Feedback.pencil(ctx)
                }
            }
        }
    }
}

/** Zoekveld in Maand: zelfde stijl als bij Inspiratie (vergrootglas links, microfoon rechts). */
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable private fun MonthSearch(query: String, onFocus: (Boolean) -> Unit, onTap: () -> Unit, modifier: Modifier, onQuery: (String) -> Unit) {
    val p = LocalPal.current; val keyboard = androidx.compose.ui.platform.LocalSoftwareKeyboardController.current
    val label = tr("search_your_habits")
    // 5.6: elke tik op het veld (ook als het al actief is) brengt maandnaam en zoekbalk vloeiend bovenaan; de tik zelf gaat gewoon door naar het veld
    // 22 dec (gelijk aan web): een lager zoekveld (44 hoog in plaats van 56), met dezelfde rand en kleuren
    val src = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
    val colors = searchFieldColors(p)
    androidx.compose.foundation.text.BasicTextField(query, { onQuery(it.take(60)) }, modifier.heightIn(min = 44.dp)
        .pointerInput(Unit) { awaitEachGesture { awaitFirstDown(pass = androidx.compose.ui.input.pointer.PointerEventPass.Initial, requireUnconsumed = false)
            val up = waitForUpOrCancellation(androidx.compose.ui.input.pointer.PointerEventPass.Initial); if (up != null) onTap() } }
        .onFocusChanged { onFocus(it.isFocused) }, singleLine = true, interactionSource = src,
        textStyle = androidx.compose.ui.text.TextStyle(color = (if (p.dark) DarkPal else LightPal).ink, fontSize = 16.sp), cursorBrush = androidx.compose.ui.graphics.SolidColor(p.acc),
        keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(capitalization = androidx.compose.ui.text.input.KeyboardCapitalization.Sentences, autoCorrectEnabled = false, imeAction = androidx.compose.ui.text.input.ImeAction.Search),
        keyboardActions = androidx.compose.foundation.text.KeyboardActions(onSearch = { keyboard?.hide() })) { inner ->
        androidx.compose.material3.OutlinedTextFieldDefaults.DecorationBox(value = query, innerTextField = inner, enabled = true, singleLine = true,
            visualTransformation = androidx.compose.ui.text.input.VisualTransformation.None, interactionSource = src,
            placeholder = { Text(label, color = p.muted, fontSize = 16.sp, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis) },
            leadingIcon = { FilterButton("month") },
            trailingIcon = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                        // 30 dec (wens van Techpainter): het kruisje wist de tekst en sluit het zoeken meteen (geen toetsenbord, geen treffers)
                        val fm = androidx.compose.ui.platform.LocalFocusManager.current; val kb = androidx.compose.ui.platform.LocalSoftwareKeyboardController.current
                    if (query.isNotEmpty()) Box(Modifier.size(40.dp).clip(androidx.compose.foundation.shape.CircleShape).clickable(role = Role.Button) { onQuery(""); fm.clearFocus(force = true); kb?.hide() }
                        .semantics { contentDescription = tr("clear_search") }, contentAlignment = Alignment.Center) { Text("✕", color = p.muted, fontSize = 15.sp) }
                    SpeechMic(query, 60, label) { onQuery(it) }
                }
            },
            colors = colors, contentPadding = androidx.compose.foundation.layout.PaddingValues(vertical = 6.dp),
            container = { androidx.compose.material3.OutlinedTextFieldDefaults.Container(enabled = true, isError = false, interactionSource = src, colors = colors, shape = RoundedCornerShape(SEARCH_R), focusedBorderThickness = 2.dp, unfocusedBorderThickness = 1.dp) })
    }
}

@Composable private fun NavBtn(txt: String, label: String, enabled: Boolean, onClick: () -> Unit) {
    val p = LocalPal.current
    Box(Modifier.size(40.dp).alpha(if (enabled) 1f else .35f).clip(RoundedCornerShape(10.dp)).background(p.surface).border(1.dp, p.line, RoundedCornerShape(10.dp))
        .clickable(enabled = enabled, role = Role.Button, onClick = onClick).semantics { contentDescription = label }, contentAlignment = Alignment.Center) { Text(txt, color = p.ink, fontSize = 18.sp) }
}

/** Mappil: bolletje in de mapkleur en de naam, op een lichte tint van die kleur. */
@Composable private fun FolderPill(name: String, color: androidx.compose.ui.graphics.Color, modifier: Modifier = Modifier) {
    val p = LocalPal.current
    Row(modifier.heightIn(min = 24.dp).clip(androidx.compose.foundation.shape.CircleShape).background(if (p.dark) androidx.compose.ui.graphics.Color.Black.copy(alpha = .25f) else androidx.compose.ui.graphics.Color.White.copy(alpha = .55f)).padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Box(Modifier.size(7.dp).clip(androidx.compose.foundation.shape.CircleShape).background(color).border(1.dp, color.copy(alpha = .55f).compositeOver(p.ink.copy(alpha = .2f)), androidx.compose.foundation.shape.CircleShape))
        Text(name, color = p.ink, fontSize = 12.sp, lineHeight = 16.sp, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
    }
}

/**
 * 5.10 (gelijk aan web): geen kaart achter "Mappen". Kopje en mapknoppen staan direct op de achtergrond (knoppen in de mapkleur, horizontaal te schuiven
 * bij veel mappen; alleen mappen met habits in deze maand). De uitleg van de vakjes zit achter een \u24d8 en klapt open als kaart onder de knoppen.
 */
@Composable private fun MonthLegend(first: LocalDate) {
    val p = LocalPal.current; val db = AppStore.db
    var info by rememberSaveable { mutableStateOf(false) }
    val iconOn = photoText(p.ink, strong = true); val iconOff = photoText(p.muted)      // 30 dec: het info-rondje staat direct op de foto
    Column(Modifier.fillMaxWidth().padding(bottom = 10.dp).testTag("maand-legenda")) {
        Row(Modifier.fillMaxWidth().heightIn(min = 44.dp), verticalAlignment = Alignment.CenterVertically) {
            // 5.12 (gelijk aan web, versie 25): geen rij Mappen meer; filteren gaat via het filtericoon, zoals in Habits
            Box(Modifier.size(44.dp).clip(androidx.compose.foundation.shape.CircleShape)
                .clickable(interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }, indication = null, role = Role.Button) { info = !info }
                .semantics { contentDescription = tr("month_legend_info"); stateDescription = if (info) tr("expanded") else tr("collapsed") }.testTag("maand-info"), contentAlignment = Alignment.Center) {
                androidx.compose.foundation.Canvas(Modifier.size(18.dp)) {
                    val c = if (info) iconOn else iconOff; val sw = 1.5.dp.toPx()
                    drawCircle(c, radius = size.width * .42f, style = androidx.compose.ui.graphics.drawscope.Stroke(sw))
                    drawLine(c, androidx.compose.ui.geometry.Offset(size.width / 2, size.height * .44f), androidx.compose.ui.geometry.Offset(size.width / 2, size.height * .72f), sw * 1.1f, androidx.compose.ui.graphics.StrokeCap.Round)
                    drawCircle(c, radius = sw * .7f, center = androidx.compose.ui.geometry.Offset(size.width / 2, size.height * .3f))
                }
            }
        }
        Expand(info) {
            Column(Modifier.fillMaxWidth().padding(top = 8.dp).clip(RoundedCornerShape(12.dp)).background(p.surface).border(0.5.dp, p.line, RoundedCornerShape(12.dp))
                .padding(horizontal = 12.dp, vertical = 10.dp).testTag("maand-legenda-paneel")) {
                Row(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
                    @Composable fun item(kind: Int, text: String) = Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        val sh = RoundedCornerShape(4.dp)
                        Box(Modifier.size(14.dp).clip(sh).then(when (kind) { 0 -> Modifier.background(p.muted); 1 -> Modifier.border(1.5.dp, p.muted, sh); else -> Modifier.dashedBorder(p.muted, 1.5.dp, 4.dp) }))
                        Text(text, color = p.ink, fontSize = 12.sp, lineHeight = 16.sp)
                    }
                    item(0, tr("month_legend_done")); item(1, tr("month_legend_missed")); item(2, tr("month_legend_upcoming"))
                }
                Row(Modifier.padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("\u2713", color = p.muted, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    Text(tr("month_legend_note"), color = p.muted, fontSize = 12.sp, lineHeight = 16.sp)
                }
            }
        }
    }
}
