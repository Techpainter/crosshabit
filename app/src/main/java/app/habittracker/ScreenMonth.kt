package app.habittracker

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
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
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.roundToInt

private val CELL_TEXT = TextStyle(lineHeight = 10.sp, lineHeightStyle = LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.Both),
    platformStyle = PlatformTextStyle(includeFontPadding = false))

/** Maand: voltooiing per dag op basis van de afvinkingen (historie blijft, ook na wijzigen of verwijderen). */
@Composable fun MonthScreen() {
    val p = LocalPal.current; val db = AppStore.db
    var off by rememberSaveable { mutableIntStateOf(0) }
    val filter = Ui.filters["month"] ?: ALL
    val now = LocalDate.now(Reminders.zone); val first = now.withDayOfMonth(1).plusMonths(off.toLong())
    val n = first.lengthOfMonth(); val upto = if (off == 0) now.dayOfMonth else n
    val loc = I18n.locale(db.lang)
    // 5.6: tik op het zoekveld of kies een categorie: de pagina schuift vloeiend terug tot de maandnaam bovenaan staat (zoekbalk eronder)
    val header = remember { arrayOfNulls<androidx.compose.ui.layout.LayoutCoordinates>(1) }
    val scope = rememberCoroutineScope()
    fun toTop() = scope.launch {
        kotlinx.coroutines.delay(60)
        val c = header[0]?.takeIf { it.isAttached } ?: return@launch; val vp = Ui.viewport ?: return@launch
        val delta = c.localToRoot(androidx.compose.ui.geometry.Offset.Zero).y - vp.top
        if (kotlin.math.abs(delta) > 1f) Ui.scroll?.animateScrollBy(delta, androidx.compose.animation.core.tween(280, easing = androidx.compose.animation.core.FastOutSlowInEasing))
    }
    Row(Modifier.fillMaxWidth().padding(bottom = 8.dp).onGloballyPositioned { header[0] = it }, verticalAlignment = Alignment.CenterVertically) {
        NavBtn("‹", tr("previous_month"), true) { off-- }
        Text(first.format(DateTimeFormatter.ofPattern("MMMM yyyy", loc)).replaceFirstChar { it.titlecase(loc) }, color = p.ink, fontSize = 16.sp,
            fontWeight = FontWeight.Bold, textAlign = TextAlign.Center, modifier = Modifier.weight(1f))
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
    val all = db.sortMonth(db.month(first, filter, MonthKeep)).filter { it.habitId !in MonthPurging }
    val live = all.filter { !it.archived }; val gone = all.filter { it.archived }
    val shownIds = live.map { it.habitId }
    // 5.6: tijdens zoeken klappen de gevonden habits tijdelijk uit; hier dichtgetikt = alleen voor deze zoekopdracht
    val searchClosed = remember { mutableStateListOf<String>() }
    LaunchedEffect(q.isEmpty()) { if (q.isEmpty()) searchClosed.clear() }
    var seenFilter by remember { mutableStateOf(filter) }
    LaunchedEffect(filter) { if (filter != seenFilter) { seenFilter = filter; toTop() } }
    Row(Modifier.fillMaxWidth().padding(bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        MonthSearch(query, { focused = it; if (it) toTop() }, { toTop() }, Modifier.weight(1f)) { query = it }
        val anyOpen = shownIds.any { it in db.settings.monthOpen }
        FoldAllButton(anyOpen, enabled = q.isEmpty()) {
            if (anyOpen) db.settings.monthOpen.removeAll(shownIds.toSet()) else db.settings.monthOpen.addAll(shownIds)
            Ui.commit(ctx)
        }
        SortIcon(db.settings.monthSort, 26.dp, MONTH_SORTS, default = "color") { db.setMonthSort(it) }
    }
    FilterChip("month")
    // 5.3: alleen habits waarin deze maand iets is afgevinkt, en habits met dezelfde mapkleur bij elkaar (in de volgorde waarin de kleur voor het eerst voorkomt)
    // 5.4: in de gekozen volgorde (standaard "Op kleur")
    // 5.5: een habit die je hier net hebt af- of uitgevinkt, blijft tijdens deze sessie staan (ook als er niets meer is afgevinkt)
    val total = all.sumOf { it.days.size }
    // zolang je zoekt, blijft de zoekbalk bovenaan staan: genoeg ruimte eronder, ook bij weinig of geen treffers
    // 5.6.2: ook als de gekozen categorie leeg is ("Nog niets om te tellen"): anders schoot de pagina terug en zakte de zoekbalk weg
    val searchRoom = @Composable { if (q.isNotEmpty() || focused) Spacer(Modifier.height(with(androidx.compose.ui.platform.LocalDensity.current) { (Ui.viewport?.height ?: 0f).toDp() })) }
    if (all.isEmpty()) { Muted(tr("nothing_to_count_yet"), 15.sp, Modifier.padding(16.dp)); searchRoom(); return }
    Muted((if (off == 0) tr("month_total_so_far", trn("n_times", total), trn("n_days", upto)) else tr("month_total", trn("n_times", total), trn("n_days", upto))),
        13.sp, Modifier.padding(bottom = 8.dp))
    val rows = if (q.isEmpty()) live else live.filter { monthMatches(it.name, q) }
    val goneRows = if (q.isEmpty()) gone else gone.filter { monthMatches(it.name, q) }
    if (rows.isEmpty() && goneRows.isEmpty()) Muted(tr("no_habit_found_for_0", q), 14.sp, Modifier.padding(vertical = 8.dp, horizontal = 4.dp))
    val lead = first.dayOfWeek.value - 1
    val letters = dayLetters(db.lang).map { it.lowercase() }
    var renaming by remember { mutableStateOf<String?>(null) }; var renameText by remember { mutableStateOf("") }
    // 5.6.2: icoonvak per lijst (actieve habits en Archief apart): heeft er minstens één een icoon, dan beginnen alle namen op dezelfde x
    val liveSlot = rows.any { !db.habit(it.habitId)?.icon.isNullOrEmpty() }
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
            MonthCard(r, null, db.archived(id)?.habit?.icon, goneSlot, open, upto, n, lead, letters, today = if (off == 0) now.dayOfMonth else 0, first = first, handle = handle) {
                if (q.isNotEmpty()) { if (id in searchClosed) searchClosed.remove(id) else searchClosed.add(id) }
                else { if (id in db.settings.monthOpen) db.settings.monthOpen.remove(id) else db.settings.monthOpen.add(id); Ui.commit(ctx) }
            }
        } else SwipeCard(onEdit = { renaming = id; renameText = r.name }, onDelete = null, modifier = Modifier.padding(bottom = 8.dp).testTag("maand-$id")) {
        MonthCard(r, db.habit(id)?.let { db.habitColor(it) }?.let { pastel(it, p) }, db.habit(id)?.icon, liveSlot, open, upto, n, lead, letters, today = if (off == 0) now.dayOfMonth else 0,
            first = first, handle = handle) {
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
    // 5.6.1: Archief: verwijderde habits met geschiedenis, onderaan, standaard dicht. Geen lege groep.
    if (goneRows.isNotEmpty()) {
        val aOpen = q.isNotEmpty() || db.settings.monthArchiveOpen
        ArchiveHeader(goneRows.size, aOpen, enabled = q.isEmpty()) { db.settings.monthArchiveOpen = !db.settings.monthArchiveOpen; Ui.commit(ctx) }
        if (aOpen) for (r in goneRows) key("archief:" + r.habitId) { card(r, Modifier) }
    }
    searchRoom()
}

/**
 * 5.6: één klein icoon naast de zoekbalk, zonder menu. Staat er een kalender open: twee chevrons naar elkaar toe (alles inklappen);
 * alles dicht: twee chevrons van elkaar af (alles uitklappen). Tijdens zoeken gedempt en zonder functie.
 */
@Composable fun FoldAllButton(anyOpen: Boolean, enabled: Boolean, tag: String = "maand-alles", onClick: () -> Unit) {
    val p = LocalPal.current
    val reduce = rememberReducedMotion()
    // 0 = van elkaar af (uitklappen), 1 = naar elkaar toe (inklappen); veert zacht mee
    val k by androidx.compose.animation.core.animateFloatAsState(if (anyOpen) 1f else 0f,
        if (reduce) androidx.compose.animation.core.snap() else androidx.compose.animation.core.spring(dampingRatio = .6f, stiffness = 500f), label = "fold-all")
    val label = if (anyOpen) tr("collapse_all") else tr("expand_all")
    Box(Modifier.size(44.dp).alpha(if (enabled) 1f else .35f).clip(androidx.compose.foundation.shape.CircleShape)
        .then(if (enabled) Modifier.clickable(interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }, indication = null, role = Role.Button, onClick = onClick) else Modifier)
        .semantics { contentDescription = label; if (!enabled) disabled() }.testTag(tag), contentAlignment = Alignment.Center) {
        androidx.compose.foundation.Canvas(Modifier.size(22.dp)) {
            val w = size.width; val h = size.height; val sw = 2.2.dp.toPx(); val c = p.ink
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

/** Zoekt in de naam van de habit, zonder op hoofdletters of accenten te letten. */
fun monthMatches(name: String, q: String): Boolean {
    fun norm(x: String) = java.text.Normalizer.normalize(x, java.text.Normalizer.Form.NFD).replace(Regex("\\p{M}+"), "").lowercase()
    return norm(name).contains(norm(q.trim()))
}

/**
 * 5.3: één habit in Maand: een uitklapbare balk in de kleur van de map (zonder mapkleur: rustig beige) met naam en telling.
 * De kalender klapt open op dezelfde manier als het quotevak. In de kalender heeft alleen een afgevinkte dag de kleur van de map.
 */
@Composable private fun MonthCard(r: Db.MonthRow, tint: androidx.compose.ui.graphics.Color?, icon: String?, iconSlot: Boolean, open: Boolean, upto: Int, n: Int, lead: Int, letters: List<String>, today: Int,
                                  first: LocalDate, handle: Modifier, onToggle: () -> Unit) {
    val p = LocalPal.current; val db = AppStore.db; val ctx = androidx.compose.ui.platform.LocalContext.current; val view = androidx.compose.ui.platform.LocalView.current
    val habit = db.habit(r.habitId)
    var timesFor by remember { mutableStateOf<String?>(null) }          // datum waarvoor het tijdenmenu open staat
    /** 5.5: afvinken vanuit Maand werkt precies zoals in Dag: per dag, en bij meer tijden per tijdstip. Direct zichtbaar, geen klikanimatie. */
    fun tap(date: String) {
        val h = habit ?: return
        if (h.times.size > 1) { timesFor = date; return }
        if (r.habitId !in MonthKeep) MonthKeep += r.habitId
        val nowDone = db.toggleCheck(h.id, date, h.times.firstOrNull()); Ui.commit(ctx)
        Feedback.haptic(view); if (nowDone) Feedback.pencil(ctx)
    }
    Column(Modifier.fillMaxWidth().then(handle).clip(RoundedCornerShape(12.dp)).background(p.surface).border(1.dp, p.line, RoundedCornerShape(12.dp))) {
        // 5.4: geen klikanimatie (geen rimpel) bij tikken op de balk
        Row(Modifier.fillMaxWidth().background(tint ?: p.dateBg).clickable(interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }, indication = null,
                role = Role.Button, onClick = onToggle)
            .semantics { contentDescription = tr("month_row_desc", r.name, r.days.size, trn("n_days", upto))
                stateDescription = if (open) tr("expanded") else tr("collapsed") }
            .padding(horizontal = 12.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            // 5.6: het icoon van de habit staat naast de naam
            // 5.6.2: met een icoon in de lijst een vast icoonvak voor elke regel (zie IconSlot)
            IconSlot(icon, iconSlot, 15f, Modifier.padding(end = 6.dp).then(if (icon.isNullOrEmpty()) Modifier else Modifier.testTag("maand-icoon")).clearAndSetSemantics { }, "maand-icoonvak") { Text(icon!!, fontSize = 15.sp) }
            Body(r.name, 15.sp, FontWeight.SemiBold, Modifier.weight(1f).padding(end = 12.dp))
            Body("${r.days.size}×", 15.sp, FontWeight.Bold); Muted("  ${(r.days.size * 100f / upto).roundToInt()}%", 12.sp)
            Text(if (open) "▴" else "▾", color = p.muted, fontSize = 14.sp, modifier = Modifier.padding(start = 10.dp))
        }
        androidx.compose.animation.AnimatedVisibility(open,
            // 5.4: rustig uitklappen zonder na te veren
            enter = androidx.compose.animation.expandVertically(androidx.compose.animation.core.tween(220, easing = androidx.compose.animation.core.FastOutSlowInEasing), expandFrom = Alignment.Top) +
                androidx.compose.animation.fadeIn(androidx.compose.animation.core.tween(220)),
            exit = androidx.compose.animation.shrinkVertically(androidx.compose.animation.core.spring(stiffness = 600f), shrinkTowards = Alignment.Top) +
                androidx.compose.animation.fadeOut(androidx.compose.animation.core.tween(150))) {
            Column(Modifier.padding(start = 12.dp, end = 12.dp, top = 8.dp, bottom = 10.dp).semantics(mergeDescendants = true) { contentDescription = tr("calendar_0", r.name) }) {
                Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) { letters.forEach { Text(it, Modifier.weight(1f), color = p.muted, fontSize = 10.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center) } }
                (List(lead) { 0 } + (1..n).toList()).chunked(7).forEach { week ->
                    Row(Modifier.padding(top = 3.dp), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                        for (i in 0 until 7) {
                            val d = week.getOrNull(i) ?: 0
                            if (d == 0) Spacer(Modifier.weight(1f).height(20.dp)) else {
                                val on = d in r.days; val part = d in r.partial          // deels: niet alle tijdstippen afgevinkt
                                val isToday = d == today && !on && !part                    // 5.4: vandaag zonder afvinking: iets donkerder beige
                                val date = first.withDayOfMonth(d).toString(); val canTap = habit != null && d <= upto
                                Box(Modifier.weight(1f).height(20.dp).alpha(if (d > upto) .35f else 1f).clip(RoundedCornerShape(4.dp))
                                    .then(if (canTap) Modifier.clickable(interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }, indication = null,
                                        role = Role.Checkbox, onClickLabel = tr("check_off")) { tap(date) }
                                        .semantics { contentDescription = "$d"; stateDescription = if (on) tr("done_2") else if (part) tr("partly_done") else if (d == today) tr("today") else tr("not_done") }
                                        .then(if (d == today && !on && !part) Modifier else Modifier.testTag("maand-dag-$d")) else Modifier)
                                    .background(when { on -> tint ?: p.acc; part -> (tint ?: p.acc).copy(alpha = .4f); isToday -> p.todayCell; else -> p.line })
                                    .then(if (isToday) Modifier.semantics { stateDescription = tr("today") }.testTag("maand-vandaag") else Modifier)
                                    .then(if (tint != null && (on || part)) Modifier.border(1.dp, p.ink.copy(alpha = .28f), RoundedCornerShape(4.dp)) else Modifier),
                                    contentAlignment = Alignment.Center) {
                                    Text("$d", fontSize = 10.sp, color = when { on -> if (tint != null) p.ink else p.on; part -> p.ink; else -> p.muted },
                                        fontWeight = if (on && tint != null) FontWeight.Bold else null, style = CELL_TEXT)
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
                MenuRow(t, db.isChecked(h.id, date, t)) {
                    onKeep(); val nowDone = db.toggleCheck(h.id, date, t); Ui.commit(ctx)
                    Feedback.haptic(view); if (nowDone) Feedback.pencil(ctx)
                }
            }
        }
    }
}

/** Zoekveld in Maand: zelfde stijl als bij Inspiratie (vergrootglas links, microfoon rechts). */
@Composable private fun MonthSearch(query: String, onFocus: (Boolean) -> Unit, onTap: () -> Unit, modifier: Modifier, onQuery: (String) -> Unit) {
    val p = LocalPal.current; val keyboard = androidx.compose.ui.platform.LocalSoftwareKeyboardController.current
    val label = tr("search_your_habits")
    // 5.6: elke tik op het veld (ook als het al actief is) brengt maandnaam en zoekbalk vloeiend bovenaan; de tik zelf gaat gewoon door naar het veld
    androidx.compose.material3.OutlinedTextField(query, { onQuery(it.take(60)) }, modifier
        .pointerInput(Unit) { awaitEachGesture { awaitFirstDown(pass = androidx.compose.ui.input.pointer.PointerEventPass.Initial, requireUnconsumed = false)
            val up = waitForUpOrCancellation(androidx.compose.ui.input.pointer.PointerEventPass.Initial); if (up != null) onTap() } }
        .onFocusChanged { onFocus(it.isFocused) }, singleLine = true,
        placeholder = { Text(label, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis) },
        leadingIcon = { FilterButton("month") },
        trailingIcon = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (query.isNotEmpty()) Box(Modifier.size(40.dp).clip(androidx.compose.foundation.shape.CircleShape).clickable(role = Role.Button) { onQuery("") }
                    .semantics { contentDescription = tr("clear_search") }, contentAlignment = Alignment.Center) { Text("✕", color = p.muted, fontSize = 15.sp) }
                SpeechMic(query, 60, label) { onQuery(it) }
            }
        },
        keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(capitalization = androidx.compose.ui.text.input.KeyboardCapitalization.Sentences, autoCorrectEnabled = false, imeAction = androidx.compose.ui.text.input.ImeAction.Search),
        keyboardActions = androidx.compose.foundation.text.KeyboardActions(onSearch = { keyboard?.hide() }), shape = RoundedCornerShape(12.dp),
        colors = androidx.compose.material3.OutlinedTextFieldDefaults.colors(focusedBorderColor = p.acc, unfocusedBorderColor = p.line, focusedContainerColor = p.surface, unfocusedContainerColor = p.surface,
            focusedTextColor = p.ink, unfocusedTextColor = p.ink, cursorColor = p.acc, focusedPlaceholderColor = p.muted, unfocusedPlaceholderColor = p.muted))
}

@Composable private fun NavBtn(txt: String, label: String, enabled: Boolean, onClick: () -> Unit) {
    val p = LocalPal.current
    Box(Modifier.size(40.dp).alpha(if (enabled) 1f else .35f).clip(RoundedCornerShape(10.dp)).background(p.surface).border(1.dp, p.line, RoundedCornerShape(10.dp))
        .clickable(enabled = enabled, role = Role.Button, onClick = onClick).semantics { contentDescription = label }, contentAlignment = Alignment.Center) { Text(txt, color = p.ink, fontSize = 18.sp) }
}
