package app.habittracker

import android.os.Build
import android.view.HapticFeedbackConstants
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.text.Normalizer

/*
 * Spotlight-zoeker (fase 2): één herbruikbaar, schermvullend scherm om habits aan een persoon toe te voegen.
 * Zoekveld en ✓ staan onderaan, direct boven het toetsenbord; de beste treffer staat vlak boven het veld.
 */

/** Zoeken zonder Compose: hoofdletter- en accentongevoelig, woord voor woord. Score: begin van de naam > begin van een woord > ergens. */
object SpotSearch {
    class Hit(val id: String, val name: String, val score: Int, val ranges: List<IntRange>, val clear: Boolean)

    /** Per teken genormaliseerd (é → e), zodat posities gelijk blijven aan de oorspronkelijke naam. */
    fun norm(s: String) = buildString(s.length) {
        s.forEach { c -> append(Normalizer.normalize(c.toString(), Normalizer.Form.NFD).firstOrNull()?.lowercaseChar() ?: c.lowercaseChar()) }
    }
    fun words(q: String) = norm(q).split(Regex("\\s+")).filter { it.isNotEmpty() }

    /** null = geen treffer. clear = duidelijk de bedoelde habit (naam begint met de invoer, of elk woord begint een woord). */
    fun match(id: String, name: String, query: String): Hit? {
        val n = norm(name); val ws = words(query); if (ws.isEmpty()) return null
        var score = 0; val ranges = mutableListOf<IntRange>(); var allWordStarts = true
        for (w in ws) {
            val wordStart = Regex("(?<![\\p{L}\\p{N}])" + Regex.escape(w)).find(n)?.range?.first
            val (at, pts) = when {
                n.startsWith(w) -> 0 to 3
                wordStart != null -> wordStart to 2
                n.indexOf(w) >= 0 -> n.indexOf(w) to 1
                else -> return null
            }
            if (pts == 1) allWordStarts = false
            score += pts; ranges += at until at + w.length
        }
        val qn = ws.joinToString(" ")
        val exact = n.trim() == qn; val prefix = n.startsWith(qn)
        score = score * 10 + (if (exact) 100 else 0) + (if (prefix) 20 else 0)
        return Hit(id, name, score, ranges, clear = prefix || (allWordStarts && ws.size > 1) || exact)
    }

    /** Beste eerst; bij gelijke score de kortste naam, daarna de bestaande volgorde. */
    fun rank(items: List<Pair<String, String>>, query: String, limit: Int = 30): List<Hit> =
        items.mapIndexedNotNull { i, (id, name) -> match(id, name, query)?.let { it to i } }
            .sortedWith(compareByDescending<Pair<Hit, Int>> { it.first.score }.thenBy { it.first.name.length }.thenBy { it.second })
            .take(limit).map { it.first }
}

/** Opent de Spotlight-zoeker schermvullend boven alles. isLinked: staat al bij deze persoon. onPick/onCreate: toevoegen. */
fun openSpotlight(isLinked: (String) -> Boolean, onPick: (Habit) -> Unit, onCreate: (String) -> Unit) {
    Ui.overlay = { SpotlightAdd(isLinked, onPick, onCreate) { Ui.overlay = null } }
}

/**
 * Nieuwe habit in Inspiratie: hetzelfde schermvullende toevoegscherm, maar zonder zoeken in bestaande habits.
 * onCreate geeft false als de naam al bestaat (geen dubbele habits).
 */
fun openQuickAdd(onCreate: (String) -> Boolean) {
    Ui.overlay = { SpotlightAdd({ false }, onPick = {}, onCreate = { onCreate(it) }, search = false) { Ui.overlay = null } }
}

/** Knop die de Spotlight-zoeker opent (in de kaart van een persoon en in het formulier). */
@Composable fun AddHabitButton(onClick: () -> Unit) {
    val p = LocalPal.current
    Row(Modifier.fillMaxWidth().padding(top = 6.dp).heightIn(min = 48.dp).clip(RoundedCornerShape(12.dp)).background(p.surface)
        .border(1.dp, p.acc.copy(alpha = .5f), RoundedCornerShape(12.dp)).clickable(role = Role.Button, onClick = onClick).padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically) {
        // 5.4: tekst links, kleine ronde turquoise plus rechts (de plus staat overal rechts van een toevoegactie)
        Text(t("Habit toevoegen", "Add a habit"), color = p.ink, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
        Box(Modifier.size(28.dp).clip(CircleShape).background(p.acc), contentAlignment = Alignment.Center) {
            androidx.compose.foundation.Canvas(Modifier.size(12.dp)) { val w = 2.4.dp.toPx(); val m = size.height / 2
                drawLine(p.on, androidx.compose.ui.geometry.Offset(0f, m), androidx.compose.ui.geometry.Offset(size.width, m), w, androidx.compose.ui.graphics.StrokeCap.Round)
                drawLine(p.on, androidx.compose.ui.geometry.Offset(m, 0f), androidx.compose.ui.geometry.Offset(m, size.height), w, androidx.compose.ui.graphics.StrokeCap.Round) }
        }
    }
}

/** Categorie als kleine, niet-tikbare chip: 12sp, accentkleur op ~15%, volledig afgerond (contrast ≥ 4,5:1). */
@Composable fun CategoryChip(categoryId: String?) {
    val p = LocalPal.current; val db = AppStore.db
    val c = db.category(categoryId) ?: return
    Text((c.emoji?.let { "$it " } ?: "") + c.name(db.lang), color = p.chipText, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 1,
        overflow = TextOverflow.Ellipsis, modifier = Modifier.clip(RoundedCornerShape(50)).background(p.chipBg).padding(horizontal = 8.dp, vertical = 2.dp))
}

private const val NEW_ROW = "\u0000new"

@Composable fun SpotlightAdd(isLinked: (String) -> Boolean, onPick: (Habit) -> Unit, onCreate: (String) -> Any?, search: Boolean = true, onClose: () -> Unit) {
    val p = LocalPal.current; val db = AppStore.db; val view = LocalView.current
    val keyboard = LocalSoftwareKeyboardController.current; val focusManager = LocalFocusManager.current
    val focus = remember { FocusRequester() }
    var q by remember { mutableStateOf("") }
    var status by remember { mutableStateOf("") }
    var flash by remember { mutableStateOf<String?>(null) }           // + wordt kort ✓
    var hits by remember { mutableStateOf<List<SpotSearch.Hit>>(emptyList()) }
    val added = remember { mutableStateListOf<String>() }               // zonder zoeken: wat je net hebt toegevoegd
    val query = q.trim()
    val close = { keyboard?.hide(); focusManager.clearFocus(); onClose() }
    BackHandler(onBack = close)
    LaunchedEffect(Unit) { focus.requestFocus(); keyboard?.show() }

    // Bibliotheek = alle habits in Inspiratie (ook in mappen), in de bestaande volgorde. Zoeken gebeurt in alle habits.
    val library = db.library()
    LaunchedEffect(query, db.habits.size, db.lang) {
        if (query.isEmpty() || !search) { hits = emptyList(); return@LaunchedEffect }
        delay(100)                                                   // debounce
        // 4.9: kopieën met dezelfde naam (bij personen en in Habits) één keer; die in Habits gaat voor
        val snap = (db.library() + db.habits.filter { !it.inLibrary }).distinctBy { it.name(db.lang).trim().lowercase() }.map { it.id to it.name(db.lang) }
        hits = withContext(Dispatchers.Default) { SpotSearch.rank(snap, query) }
    }
    val exact = if (query.isEmpty() || !search) null else db.findByName(query)
    val best = hits.firstOrNull { !isLinked(it.id) }
    // gemarkeerde rij: de beste treffer als die duidelijk is, anders de eigen tekst als nieuwe habit
    val marked: String? = when {
        query.isEmpty() -> null
        !search -> NEW_ROW
        exact != null -> exact.id
        best != null && best.clear -> best.id
        else -> NEW_ROW
    }
    fun confirm() { view.performHapticFeedback(if (Build.VERSION.SDK_INT >= 30) HapticFeedbackConstants.CONFIRM else HapticFeedbackConstants.VIRTUAL_KEY) }
    fun pick(h: Habit) {
        if (isLinked(h.id)) { status = t("\"${h.name(db.lang)}\" staat al bij deze persoon.", "\"${h.name(db.lang)}\" is already linked."); return }
        onPick(h); confirm(); flash = h.id; q = ""; status = t("\"${h.name(db.lang)}\" toegevoegd.", "\"${h.name(db.lang)}\" added.")
    }
    fun create(name: String) {
        val n = name.trim(); if (n.isEmpty()) return
        if (!search) {
            if (onCreate(n) == false) { status = t("\"$n\" bestaat al.", "\"$n\" already exists."); return }
            confirm(); q = ""; added.add(0, n); status = t("\"$n\" staat bovenaan in Ongesorteerd.", "\"$n\" is at the top of Unsorted."); return
        }
        db.findByName(n)?.let { pick(it); return }                     // nooit een dubbele habit
        onCreate(n); confirm(); q = ""; status = t("Nieuwe habit \"$n\" toegevoegd.", "New habit \"$n\" added.")
    }
    LaunchedEffect(flash) { if (flash != null) { delay(700); flash = null } }

    Column(Modifier.fillMaxSize().background(p.bg)
        .pointerInput(Unit) { awaitPointerEventScope { while (true) awaitPointerEvent() } }      // niets gaat naar het scherm eronder
        .windowInsetsPadding(WindowInsets.systemBars.union(WindowInsets.displayCutout)).imePadding()) {
        // kopbalk
        Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(48.dp).clip(CircleShape).clickable(role = Role.Button, onClick = close).semantics { contentDescription = t("Sluiten", "Close") },
                contentAlignment = Alignment.Center) { Text("✕", color = p.ink, fontSize = 20.sp) }
            Text(if (search) t("Habit toevoegen", "Add a habit") else t("Nieuwe habits", "New habits"), color = p.ink, fontSize = 18.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(start = 4.dp))
        }
        Box(Modifier.fillMaxWidth().height(1.dp).background(p.line))
        // resultaten: beste onderaan, vlak boven het veld
        val listState = rememberLazyListState()
        LaunchedEffect(query.isEmpty(), hits) { listState.scrollToItem(0) }
        LazyColumn(Modifier.weight(1f).fillMaxWidth(), state = listState, reverseLayout = true,
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(6.dp, Alignment.Bottom)) {
            if (query.isNotEmpty() && exact == null) item(key = NEW_ROW) {
                NewRow(query, marked == NEW_ROW, search) { create(query) }
            }
            if (!search) items(added, key = { "a:$it" }) { n -> AddedRow(n) }
            else if (query.isEmpty()) items(library, key = { it.id }) { h ->
                SpotRow(h, AnnotatedString(h.name(db.lang)), isLinked(h.id) || flash == h.id, false) { pick(h) }
            } else items(hits, key = { it.id }) { hit ->
                db.habit(hit.id)?.let { h -> SpotRow(h, highlight(hit, p.acc), isLinked(h.id) || flash == h.id, marked == h.id) { pick(h) } }
            }
            if (search && query.isNotEmpty() && hits.isEmpty() && exact == null) item { Muted(t("Geen bestaande habit gevonden.", "No existing habit found."), 13.sp, Modifier.padding(4.dp)) }
        }
        // statusregel (voorleesbaar) of het label van de lijst
        Text(status.ifEmpty { if (query.isEmpty() && search) t("Bibliotheek · ${library.size} habits", "Library · ${library.size} habits") else "" },
            color = p.muted, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 2.dp).semantics { liveRegion = LiveRegionMode.Polite })
        // vaste rij onderaan: zoekveld + ✓
        Row(Modifier.fillMaxWidth().padding(start = 12.dp, end = 12.dp, bottom = 8.dp, top = 2.dp), verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(q, { q = it.take(60); if (status.isNotEmpty()) status = "" }, Modifier.aboveKeyboard().weight(1f).focusRequester(focus), singleLine = true,
                placeholder = { Text(if (search) t("Zoek of typ een habit", "Search or type a habit") else t("Naam van de nieuwe habit", "Name of the new habit")) }, shape = RoundedCornerShape(12.dp),
                trailingIcon = { SpeechMic(q, 60, if (search) t("Zoek of typ een habit", "Search or type a habit") else t("Naam van de nieuwe habit", "Name of the new habit")) { q = it; if (status.isNotEmpty()) status = "" } },
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, autoCorrectEnabled = false, imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { keyboard?.hide() }),           // de toetsenbordknop voegt niets toe
                colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = p.acc, unfocusedBorderColor = p.line, focusedTextColor = p.ink, unfocusedTextColor = p.ink,
                    cursorColor = p.acc, focusedPlaceholderColor = p.muted, unfocusedPlaceholderColor = p.muted, focusedContainerColor = p.surface, unfocusedContainerColor = p.surface))
            Spacer(Modifier.width(8.dp))
            val enabled = query.isNotEmpty()
            Box(Modifier.size(48.dp).clip(CircleShape).background(if (enabled) p.acc else p.disabledBg)
                .clickable(enabled = enabled, role = Role.Button) {
                    when (marked) { null -> Unit; NEW_ROW -> create(query); else -> db.habit(marked)?.let { pick(it) } }
                }.semantics { contentDescription = t("Toevoegen", "Add") }, contentAlignment = Alignment.Center) {
                Text("✓", color = if (enabled) p.on else p.disabledFg, fontSize = 22.sp, fontWeight = FontWeight.Bold)
            }
        }
    }
}

private fun highlight(hit: SpotSearch.Hit, acc: androidx.compose.ui.graphics.Color) = buildAnnotatedString {
    val marks = BooleanArray(hit.name.length); hit.ranges.forEach { r -> r.forEach { if (it in marks.indices) marks[it] = true } }
    hit.name.forEachIndexed { i, c -> if (marks[i]) withStyle(SpanStyle(color = acc, fontWeight = FontWeight.Bold)) { append(c) } else append(c) }
}

@Composable private fun SpotRow(h: Habit, title: AnnotatedString, linked: Boolean, marked: Boolean, onClick: () -> Unit) {
    val p = LocalPal.current; val db = AppStore.db
    Row(Modifier.fillMaxWidth().heightIn(min = 56.dp).clip(RoundedCornerShape(12.dp)).background(if (marked) p.acc.copy(alpha = .12f) else p.surface)
        .border(1.dp, if (marked) p.acc.copy(alpha = .6f) else p.line, RoundedCornerShape(12.dp))
        .clickable(role = Role.Button, onClick = onClick)
        .semantics { selected = marked; if (linked) stateDescription = t("staat al bij deze persoon", "already linked") }
        .padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, color = p.ink, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (h.categoryId != null) Box(Modifier.padding(top = 3.dp)) { CategoryChip(h.categoryId) }
        }
        Spacer(Modifier.width(8.dp))
        Box(Modifier.size(32.dp).clip(CircleShape).background(if (linked) p.acc else p.chipBg), contentAlignment = Alignment.Center) {
            Text(if (linked) "✓" else "+", color = if (linked) p.on else p.chipText, fontSize = 18.sp, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable private fun AddedRow(name: String) {
    val p = LocalPal.current
    Row(Modifier.fillMaxWidth().heightIn(min = 56.dp).clip(RoundedCornerShape(12.dp)).background(p.surface).border(1.dp, p.line, RoundedCornerShape(12.dp))
        .padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(name, color = p.ink, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f), maxLines = 2, overflow = TextOverflow.Ellipsis)
        Box(Modifier.size(32.dp).clip(CircleShape).background(p.acc), contentAlignment = Alignment.Center) { Text("✓", color = p.on, fontSize = 18.sp, fontWeight = FontWeight.Bold) }
    }
}

@Composable private fun NewRow(query: String, marked: Boolean, search: Boolean, onClick: () -> Unit) {
    val p = LocalPal.current
    Row(Modifier.fillMaxWidth().heightIn(min = 56.dp).clip(RoundedCornerShape(12.dp)).background(if (marked) p.acc.copy(alpha = .12f) else p.surface)
        .border(1.dp, if (marked) p.acc.copy(alpha = .6f) else p.line, RoundedCornerShape(12.dp))
        .clickable(role = Role.Button, onClick = onClick).semantics { selected = marked }
        .padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Text("＋", color = p.acc, fontSize = 18.sp, fontWeight = FontWeight.Bold); Spacer(Modifier.width(10.dp))
        Text(if (search) t("\"$query\" toevoegen als nieuwe habit", "Add \"$query\" as a new habit") else t("\"$query\" toevoegen", "Add \"$query\""), color = p.ink, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}
