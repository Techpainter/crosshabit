package app.habittracker

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.text.Normalizer
import java.util.Locale

/**
 * 5.8 (Deel A): zoeken en toevoegen in de zoekbalk onder de habits van een persoon. Puur (geen Compose, geen opslag);
 * gelijk aan src/core/personsearch.ts op web, met dezelfde tests.
 */
object PersonSearch {
    private val MARKS = Regex("\\p{Mn}+")
    /** Hoofdletter- en accentongevoelig: NFD, diakrieten weg, kleine letters, getrimd. */
    fun norm(s: String): String = Normalizer.normalize(s, Normalizer.Form.NFD).replace(MARKS, "").lowercase(Locale.ROOT).trim()

    /** Getrimd, eerste letter een hoofdletter (de rest blijft zoals getypt). */
    fun capitalizeFirst(s: String): String {
        val t = s.trim(); if (t.isEmpty()) return t
        val n = Character.charCount(t.codePointAt(0))
        return t.substring(0, n).uppercase() + t.substring(n)
    }

    data class Candidate(val id: String, val name: String, val atPerson: Boolean)
    data class Result(val hits: List<Candidate>, val exact: Candidate?, val showAdd: Boolean)

    /** Treffers: eerst "begint met", dan "bevat"; dubbele namen één keer (die bij de persoon gaat voor); hoogstens [max] (minstens 1). */
    fun search(cands: List<Candidate>, query: String, max: Int = 3): Result {
        val q = norm(query)
        if (q.isEmpty()) return Result(emptyList(), null, false)
        val byName = LinkedHashMap<String, Candidate>()
        for (c in cands) { val k = norm(c.name); val had = byName[k]; if (had == null || (!had.atPerson && c.atPerson)) byName[k] = c }
        val starts = ArrayList<Candidate>(); val contains = ArrayList<Candidate>()
        for ((k, c) in byName) { if (k.startsWith(q)) starts += c else if (k.contains(q)) contains += c }
        val exact = byName[q]
        return Result((starts + contains).take(maxOf(1, max)), exact, exact == null)
    }

    sealed class Done {
        object None : Done()
        data class Pulse(val id: String) : Done()
        data class Add(val id: String) : Done()
        data class Create(val name: String) : Done()
    }

    /** Klaar / Enter: exact bij de persoon → puls; exact in de bibliotheek → toevoegen; anders nieuw; leeg → niets. */
    fun doneAction(cands: List<Candidate>, query: String): Done {
        if (norm(query).isEmpty()) return Done.None
        val exact = search(cands, query).exact
        return when { exact?.atPerson == true -> Done.Pulse(exact.id); exact != null -> Done.Add(exact.id); else -> Done.Create(capitalizeFirst(query)) }
    }

    /** Het deel van [name] dat met [query] overeenkomt (posities in de originele naam), om vet te zetten; null als er niets is. */
    fun matchRange(name: String, query: String): IntRange? {
        val q = norm(query); if (q.isEmpty()) return null
        val flat = StringBuilder(); val starts = ArrayList<Int>()
        var pos = 0
        while (pos < name.length) {
            val len = Character.charCount(name.codePointAt(pos)); val ch = name.substring(pos, pos + len)
            val n = Normalizer.normalize(ch, Normalizer.Form.NFD).replace(MARKS, "").lowercase(Locale.ROOT)
            repeat(n.length) { starts += pos }; flat.append(n); pos += len
        }
        val at = flat.indexOf(q); if (at < 0) return null
        val from = starts[at]; val lastStart = starts[at + q.length - 1]
        return from until lastStart + Character.charCount(name.codePointAt(lastStart))
    }

    /** Focusmodus: hoeveel resultaten bij deze beschikbare hoogte (dp). */
    fun maxResultsFor(available: Float): Int = if (available >= 400) 3 else if (available >= 320) 2 else 1
}

/** Welke persoon heeft de actieve balk (hoogstens één), en welke habit is net toegevoegd (licht 1,2 s op). */
object PersonBar {
    var active by mutableStateOf<String?>(null)
    var justAdded by mutableStateOf<String?>(null)
}

private const val MS = 280
private val ROW = 56

private fun candidates(db: Db, person: Person): List<PersonSearch.Candidate> {
    val lang = db.lang
    val own = person.habitIds.mapNotNull { db.habit(it) }
    val ownNames = own.map { PersonSearch.norm(it.name(lang)) }.toSet()
    // de habits van de persoon eerst: bij gelijke naam wint "al bij"
    return own.map { PersonSearch.Candidate(it.id, it.name(lang), true) } +
        db.library().map { PersonSearch.Candidate(it.id, it.name(lang), HabitLinks.isAtPerson(db, person.id, it.id) || PersonSearch.norm(it.name(lang)) in ownNames) }
}

/**
 * Zoekbalk onder de habits van een uitgeklapte persoon (vervangt de knop "Habit toevoegen" met het zoekscherm).
 * Resultaten staan in de layout (geen laag): hoogstens 3 treffers, daaronder de rij 'Habit toevoegen: "tekst"' met een stippelrand.
 * Terug: eerst het toetsenbord (systeem), dan het paneel, dan pas het scherm. De tekst blijft bewaard bij draaien.
 */
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable fun PersonAddBar(person: Person) {
    val p = LocalPal.current; val db = AppStore.db; val ctx = LocalContext.current; val view = LocalView.current
    val density = LocalDensity.current; val focusManager = LocalFocusManager.current
    val scope = rememberCoroutineScope(); val reduced = rememberReducedMotion()
    val pname = person.name(db.lang)
    var v by rememberSaveable(person.id) { mutableStateOf("") }
    var focused by remember { mutableStateOf(false) }
    var okId by remember { mutableStateOf<String?>(null) }
    var pulse by remember { mutableIntStateOf(0) }; var pulseId by remember { mutableStateOf<String?>(null) }
    var live by remember { mutableStateOf("") }
    val focus = remember { FocusRequester() }; val bring = remember { BringIntoViewRequester() }
    val isActive = PersonBar.active == person.id
    val q = v.trim()
    val open = isActive && focused && q.isNotEmpty()

    // Focusmodus: beschikbare hoogte = het zichtbare deel boven het toetsenbord (Ui.viewport is al zonder toetsenbord)
    val avail = with(density) { (Ui.viewport?.height ?: 2000f).toDp().value }
    val max = PersonSearch.maxResultsFor(avail)
    val addRoom = 56 + max * ROW + ROW + 12 + 16 <= avail
    val cands = candidates(db, person)
    val res = PersonSearch.search(cands, q, max)
    val showAdd = res.showAdd && addRoom
    val marked = res.exact?.takeIf { it.atPerson }?.id

    fun collapse() { focusManager.clearFocus(); focused = false; if (PersonBar.active == person.id) PersonBar.active = null }
    BackHandler(enabled = open) { collapse() }
    // een andere balk werd actief: dit paneel klapt in (de tekst blijft)
    LaunchedEffect(isActive) { if (!isActive && focused) focused = false }
    LaunchedEffect(live) { if (live.isNotEmpty()) { delay(2500); live = "" } }
    LaunchedEffect(pulse) { if (pulse > 0) { delay(700); pulseId = null } }

    fun added(habitId: String?, rowId: String?, say: String) {
        Ui.commit(ctx); Feedback.haptic(view)
        if (habitId != null) { PersonBar.justAdded = habitId; scope.launch { delay(1300); if (PersonBar.justAdded == habitId) PersonBar.justAdded = null } }
        live = say; view.announceForAccessibility(say)
        if (rowId != null && !reduced) { okId = rowId; scope.launch { delay(150); okId = null; v = ""; runCatching { focus.requestFocus() } } }
        else { v = ""; runCatching { focus.requestFocus() } }
    }
    fun addLibrary(id: String) {
        val d = AppStore.dbRaw; val h = d.habit(id) ?: return
        val copy = HabitLinks.addToPerson(d, person.id, id)
        added(copy?.id, id, tr("0_added", h.name(d.lang)))
    }
    fun create(name: String) {
        val h = AppStore.dbRaw.addHabitForPerson(person.id, name, null) ?: return
        added(h.id, null, tr("new_habit_0_added", name))
    }
    fun onDone() {
        when (val a = PersonSearch.doneAction(cands, v)) {
            is PersonSearch.Done.Pulse -> { pulseId = a.id; pulse++; live = tr("already_at_0", pname) }
            is PersonSearch.Done.Add -> addLibrary(a.id)
            is PersonSearch.Done.Create -> create(a.name)
            PersonSearch.Done.None -> {}
        }
        runCatching { focus.requestFocus() }                    // het toetsenbord blijft open
    }

    // Past het blok niet boven het toetsenbord: meebewegen, alleen omhoog (bringIntoView schuift zo weinig mogelijk)
    var blockH by remember { mutableIntStateOf(0) }
    LaunchedEffect(focused, blockH, Ui.viewport?.height) { if (focused) { delay(if (reduced) 0 else 40); bring.bringIntoView() } }

    Column(Modifier.fillMaxWidth().padding(top = 2.dp).bringIntoViewRequester(bring).onSizeChanged { blockH = it.height }.testTag("persoon-zoekbalk")) {
        OutlinedTextField(v, { v = it.take(60) }, Modifier.fillMaxWidth().focusRequester(focus)
            .onFocusChanged { f -> if (f.isFocused) { focused = true; PersonBar.active = person.id } else focused = false }
            .semantics { stateDescription = if (open) trn("n_results", res.hits.size) else "" }
            .testTag("persoon-zoekveld"), singleLine = true,
            placeholder = { Text(tr("search_or_type_habit"), color = p.muted, maxLines = 1, overflow = TextOverflow.Ellipsis) },
            trailingIcon = { SpeechMic(v, 60, tr("search_or_type_habit")) { v = it } },
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, autoCorrectEnabled = false, imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { onDone() }), shape = RoundedCornerShape(SEARCH_R),
            colors = searchFieldColors(p))
        AnimatedVisibility(open,
            enter = if (reduced) fadeIn(tween(100)) else expandVertically(tween(MS, easing = PanelEasing), expandFrom = Alignment.Top) + fadeIn(tween(MS)),
            exit = if (reduced) fadeOut(tween(100)) else shrinkVertically(tween(MS, easing = PanelEasing), shrinkTowards = Alignment.Top) + fadeOut(tween(180))) {
            Column(Modifier.fillMaxWidth().padding(top = 14.dp).clip(RoundedCornerShape(12.dp)).background(resultsBg(p)).border(1.dp, p.line, RoundedCornerShape(12.dp))
                .padding(4.dp).semantics { contentDescription = tr("suggestions_for_0", pname) }.testTag("persoon-resultaten")) {
                res.hits.forEachIndexed { i, h -> key(h.id) { SuggestRow(h, q, pname, okId == h.id, h.id == marked, pulseId == h.id, pulse, i, reduced) { addLibrary(h.id) } } }
                if (showAdd) AddRow(tr("add_habit_0", q)) { create(PersonSearch.capitalizeFirst(q)) }
            }
        }
        // statusregel voor schermlezers (aantal resultaten, en wat er net gebeurde)
        Box(Modifier.size(1.dp).semantics { liveRegion = LiveRegionMode.Polite; contentDescription = listOf(if (open) trn("n_results", res.hits.size) else "", live).filter { it.isNotEmpty() }.joinToString(" ") })
    }
}

@Composable private fun SuggestRow(h: PersonSearch.Candidate, q: String, pname: String, ok: Boolean, marked: Boolean, pulsing: Boolean, pulse: Int, index: Int,
                                   reduced: Boolean, onAdd: () -> Unit) {
    val p = LocalPal.current; val db = AppStore.db; val lib = db.habit(h.id)
    val at = h.atPerson || ok
    val enter = remember { Animatable(if (reduced) 1f else 0f) }
    LaunchedEffect(Unit) { if (!reduced) { delay(index * 40L); enter.animateTo(1f, tween(180, easing = PanelEasing)) } }
    val scale = remember { Animatable(1f) }
    LaunchedEffect(pulsing, pulse) { if (pulsing && !reduced) { scale.animateTo(1.08f, tween(180)); scale.animateTo(1f, tween(420)) } }
    Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).graphicsLayer { alpha = enter.value; translationY = (1 - enter.value) * 6.dp.toPx() }
        .clip(RoundedCornerShape(10.dp)).background(if (marked) p.chipBg else androidx.compose.ui.graphics.Color.Transparent)
        // 22 dec (wens van Techpainter): een tik op de naam voegt hem meteen toe, net als de plus
        .then(if (!at) Modifier.clickable(role = Role.Button, onClick = onAdd) else Modifier)
        .semantics(mergeDescendants = at) { if (at) { stateDescription = tr("already_at_0_desc", pname); disabled() } }
        .padding(start = 10.dp, top = 4.dp, bottom = 4.dp, end = 4.dp).testTag("suggestie-${h.id}"), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            val r = PersonSearch.matchRange(h.name, q)
            Text(buildAnnotatedString {
                if (r == null) append(h.name) else {
                    append(h.name.substring(0, r.first)); withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { append(h.name.substring(r.first, r.last + 1)) }; append(h.name.substring(r.last + 1))
                }
            }, color = p.ink, fontSize = 14.sp, lineHeight = 19.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)      // 22 dec: kleiner, op één regel
            if (lib?.inLibrary == true) Box(Modifier.padding(top = 2.dp)) { FolderChip(lib.folderId) }      // 5.9 (3.1): de map uit de bibliotheek
        }
        if (at) Row(Modifier.widthIn(max = 160.dp).heightIn(min = 44.dp).graphicsLayer { scaleX = scale.value; scaleY = scale.value }.padding(end = 10.dp),
            verticalAlignment = Alignment.CenterVertically) {
            Text(tr("already_present"), color = p.muted, fontSize = 11.5.sp,      // 22 dec: kort en klein, zoals "in lijst"
                maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
            Text("✓", color = p.acc, fontSize = 15.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(start = 4.dp))
        } else Box(Modifier.size(48.dp).clip(CircleShape).clickable(role = Role.Button, onClick = onAdd)
            .semantics { contentDescription = tr("add_0_to_1", h.name, pname) }.testTag("suggestie-plus-${h.id}"), contentAlignment = Alignment.Center) {
            Text("+", color = p.acc, fontSize = 24.sp, fontWeight = FontWeight.SemiBold)
        }
    }
}

@Composable internal fun AddRow(label: String, tag: String = "habit-toevoegen-rij", onClick: () -> Unit) {
    val p = LocalPal.current
    Row(Modifier.fillMaxWidth().padding(top = 4.dp).heightIn(min = 48.dp).clip(RoundedCornerShape(10.dp))
        .drawBehind {
            val w = 1.dp.toPx()
            drawRoundRect(p.line, topLeft = androidx.compose.ui.geometry.Offset(w / 2, w / 2), size = androidx.compose.ui.geometry.Size(size.width - w, size.height - w),
                cornerRadius = CornerRadius(10.dp.toPx()), style = Stroke(w * 1.5f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 4.dp.toPx()))))
        }
        .clickable(role = Role.Button, onClick = onClick).padding(horizontal = 12.dp, vertical = 4.dp).testTag(tag),
        verticalAlignment = Alignment.CenterVertically) {
        Text("+", color = p.acc, fontSize = 22.sp, modifier = Modifier.padding(end = 10.dp))
        Text(label, color = p.ink, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}
