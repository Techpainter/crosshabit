package app.habittracker

import kotlinx.coroutines.launch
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
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextFieldColors
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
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

/*
 * 5.12 (gelijk aan web, D3 en versie 25-27, Techpainter): één veld "Zoek of voeg een habit toe" in Habits.
 * Typen filtert je habits eronder en opent een lijst met hoogstens 3 treffers uit je eigen habits en de standaardhabits,
 * met daaronder de stippelrij "Habit toevoegen". Een treffer die al in je lijst staat, springt ernaartoe (de kaart wordt even iets groter).
 * Enter: de eerste toevoegbare treffer, anders de getypte tekst (met tijd en dagen). Meer regels plakken = importeren.
 * De eerste keer staat er bij een tik in het lege veld een kleine uitleg over plakken.
 */

/** Lichte zoekvelden (web 21 dec): bijna wit met een fijn randje; in donker licht doorschijnend. */
/** 22 dec (Techpainter): hoekradius van alle zoekbalken: zacht, maar geen pil */
val SEARCH_R = 18.dp

@Composable fun searchFieldColors(p: Pal): TextFieldColors {
    // 22 dec (wens van Techpainter): bijna wit en bijna ondoorzichtig, ook als kaarten doorzichtig staan (de tekst eronder mengt niet)
    // 22 dec (Techpainter): donker antraciet (in licht bijna wit) voor 88 % dekkend, op het wazige glas; een heel subtiele rand van 1 dp,
    // geen schaduw of gloed
    val bg = if (p.dark) Color(0xE0353A41) else Color(0xE0FCFAF6)
    val t = if (p.dark) DarkPal else LightPal      // 30 dec: het veld is bijna dekkend, dus de tekst volgt het thema en niet de foto
    val line = if (p.dark) Color.White.copy(alpha = .09f) else Color(0xFF281E0F).copy(alpha = .08f)
    // 22 dec (Techpainter): de zoekbalk houdt tijdens het typen dezelfde vorm: geen gloed of schaduw bij focus.
    // 31 dec (Techpainter): wel een blauw randje zolang het veld actief is, net als bij het wijzigen van een mapnaam
    return OutlinedTextFieldDefaults.colors(focusedBorderColor = p.acc, unfocusedBorderColor = line, focusedContainerColor = bg, unfocusedContainerColor = bg,
        focusedTextColor = t.ink, unfocusedTextColor = t.ink, cursorColor = p.acc, focusedPlaceholderColor = t.muted, unfocusedPlaceholderColor = t.muted)
}

/** 31 dec (Techpainter): hoogte van de zoekbalken en het mapnaamveld, gelijk aan de knoppen ernaast (✓ en Annuleren) */
val FIELD_H = 48.dp

/**
 * 31 dec (wens van Techpainter): één lage invoerbalk voor alle zoekbalken en de mapnaam: [FIELD_H] hoog (zo hoog als de knoppen ernaast),
 * hetzelfde bijna dekkende vlak, en een blauw randje bij typen (2 dp; de rand ligt binnen het veld, dus de balk houdt zijn maat).
 * Groeit mee als er meer regels zijn ([maxLines]).
 */
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable fun CompactField(value: String, onValueChange: (String) -> Unit, modifier: Modifier = Modifier, singleLine: Boolean = true, maxLines: Int = 1,
                             placeholder: (@Composable () -> Unit)? = null, leadingIcon: (@Composable () -> Unit)? = null, trailingIcon: (@Composable () -> Unit)? = null,
                             keyboardOptions: KeyboardOptions = KeyboardOptions.Default, keyboardActions: KeyboardActions = KeyboardActions.Default,
                             shape: androidx.compose.ui.graphics.Shape = RoundedCornerShape(SEARCH_R), colors: TextFieldColors) {
    val src = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
    val focused by src.collectIsFocusedAsState()
    androidx.compose.foundation.text.BasicTextField(value, onValueChange, modifier.heightIn(min = FIELD_H), singleLine = singleLine, maxLines = if (singleLine) 1 else maxLines,
        interactionSource = src, textStyle = androidx.compose.ui.text.TextStyle(color = if (focused) colors.focusedTextColor else colors.unfocusedTextColor, fontSize = 16.sp),
        cursorBrush = androidx.compose.ui.graphics.SolidColor(colors.cursorColor), keyboardOptions = keyboardOptions, keyboardActions = keyboardActions) { inner ->
        OutlinedTextFieldDefaults.DecorationBox(value = value, innerTextField = inner, enabled = true, singleLine = singleLine,
            visualTransformation = androidx.compose.ui.text.input.VisualTransformation.None, interactionSource = src,
            placeholder = placeholder, leadingIcon = leadingIcon, trailingIcon = trailingIcon, colors = colors,
            contentPadding = androidx.compose.foundation.layout.PaddingValues(start = if (leadingIcon == null) 14.dp else 0.dp, end = if (trailingIcon == null) 14.dp else 0.dp, top = 8.dp, bottom = 8.dp),
            container = { OutlinedTextFieldDefaults.Container(enabled = true, isError = false, interactionSource = src, colors = colors, shape = shape,
                focusedBorderThickness = 2.dp, unfocusedBorderThickness = 1.dp) })      // 31 dec (Techpainter): het blauwe randje iets dikker; het veld blijft even groot
    }
}

/** Naar een habit springen: Habits klapt de map open, de kaart schuift in beeld en wordt even iets groter. */
object HabitJump {
    var id by mutableStateOf<String?>(null)
    var n by mutableIntStateOf(0)
    fun to(habitId: String) { id = habitId; n++ }
}

private const val MAX_HITS = 3
private const val MS = 280

private fun habitCandidates(db: Db): List<PersonSearch.Candidate> {
    val lang = db.lang; val lib = db.library()
    val names = lib.map { PersonSearch.norm(it.name(lang)) }.toSet(); val keys = lib.mapNotNull { it.key }.toSet()
    return lib.map { PersonSearch.Candidate(it.id, it.name(lang), true) } +
        STD_HABITS.filter { !it.key.startsWith("p.") && it.key !in keys }.map { val n = it.name.of(lang); PersonSearch.Candidate("std:" + it.key, n, PersonSearch.norm(n) in names) }
}

@Composable fun HabitSearchBar(query: String, setQuery: (String) -> Unit, icons: @Composable RowScope.() -> Unit) {
    val p = LocalPal.current; val db = AppStore.db; val ctx = LocalContext.current; val view = LocalView.current
    val focusManager = LocalFocusManager.current; val reduced = rememberReducedMotion()
    var focused by remember { mutableStateOf(false) }
    var live by remember { mutableStateOf("") }
    val focus = remember { FocusRequester() }
    val multi = query.trim().contains('\n')
    val q = if (multi) "" else query.trim()
    val cands = remember(AppStore.version, db.lang) { habitCandidates(db) }      // 22 dec: één keer per wijziging, niet bij elke letter
    val res = PersonSearch.search(cands, q, MAX_HITS)
    val open = focused && q.isNotEmpty()
    // de uitleg over plakken alleen de eerste keer: zodra de lijst met uitleg een keer dicht gaat, komt hij niet terug
    val hintKey = "search-hint-habits-zoekveld"
    val hintOn = remember { !DeviceHints.seen(ctx, hintKey) }
    var hintShown by remember { mutableStateOf(false) }
    val hintOnly = focused && q.isEmpty() && !multi && hintOn
    val shown = open || hintOnly
    LaunchedEffect(shown) { if (shown && hintOn) hintShown = true else if (!shown && hintShown) DeviceHints.done(ctx, hintKey) }
    LaunchedEffect(live) { if (live.isNotEmpty()) { delay(2500); live = "" } }
    BackHandler(enabled = open) { focusManager.clearFocus() }

    fun after(name: String?) {
        if (name == null) { live = tr("already_in_list"); Ui.fb = live; return }
        Ui.commit(ctx); Feedback.haptic(view); setQuery(""); live = tr("0_added", name); Ui.fb = live
        runCatching { focus.requestFocus() }
    }
    fun jump(id: String) {
        val d = AppStore.dbRaw; val h = d.habit(id) ?: return
        d.folder(h.folderId ?: NEW_FOLDER)?.expanded = true; InspoDrag.searchOpen[h.folderId ?: NEW_FOLDER] = true
        focusManager.clearFocus(); Ui.commit(ctx); HabitJump.to(id)
    }
    fun add(c: PersonSearch.Candidate) {
        // 22 dec (wens van Techpainter, gelijk aan web): staat hij er al, dan meteen naar die habit; de zoekopdracht blijft staan en de habit veert kort op
        if (c.atPerson) {
            val id = if (c.id.startsWith("std:")) AppStore.db.library().firstOrNull { PersonSearch.norm(it.name(AppStore.db.lang)) == PersonSearch.norm(c.name) }?.id else c.id
            if (id != null) jump(id) else live = tr("already_in_list"); return
        }
        // 22 dec (wens van Techpainter): ook een tik op de naam of het plusje van een nieuwe treffer: toevoegen en meteen naar die habit
        // (de zoektekst blijft, de habit veert kort op)
        val h = if (c.id.startsWith("std:")) AppStore.dbRaw.addStdToLibrary(c.id.removePrefix("std:")) else null
        if (h == null) { after(null); return }
        Feedback.haptic(view); live = tr("0_added", h.name(AppStore.dbRaw.lang)); val say = live; Ui.scope?.launch { Ui.toast(say) }
        jump(h.id)
    }
    fun create() {
        val r = ImportFlow.habitLine(ctx, PersonSearch.capitalizeFirst(q))
        if (r == null) { Feedback.haptic(view); setQuery(""); live = tr("0_added", PersonSearch.capitalizeFirst(q)); runCatching { focus.requestFocus() } } else Ui.fb = r
    }
    fun onDone() {
        if (multi) { val r = ImportFlow.habits(ctx, query.trim()); if (r == null) { Feedback.haptic(view); setQuery("") } else Ui.fb = r; return }
        if (q.isEmpty()) return
        val first = res.hits.firstOrNull { !it.atPerson }
        if (first != null) add(first) else if (res.showAdd) create() else live = tr("already_in_list")
        runCatching { focus.requestFocus() }
    }

    Column(Modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth().stickyRow(), verticalAlignment = Alignment.Top) {          // 22 dec: de knopjes blijven bovenaan, ook als het veld groeit
            // 30 dec (Techpainter): het zoekveld is bijna dekkend: tekst en icoontjes erin houden de kleuren van het thema, ook op een donkere foto
            androidx.compose.runtime.CompositionLocalProvider(LocalPal provides themeText()) {
            CompactField(query, { setQuery(if (it.trim().contains('\n')) it.take(ImportFlow.MAX_CHARS) else it.take(60)) },
                Modifier.scrollToTopOnFocus().weight(1f).focusRequester(focus).onFocusChanged { focused = it.isFocused }
                    .semantics { stateDescription = if (open) trn("n_results", res.hits.size) else "" }.testTag("habits-zoekveld"),
                singleLine = false, maxLines = if (multi) 6 else 1,
                placeholder = { FitText(tr("search_or_add_habits"), 14f, 11.5f, LocalPal.current.muted) },      // 5.13 (gelijk aan web): 14, kleiner als het niet past
                leadingIcon = { FilterButton("insp") },
                trailingIcon = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        // 30 dec (wens van Techpainter): het kruisje wist de tekst en sluit het zoeken meteen (geen toetsenbord, geen treffers)
                        val fm = androidx.compose.ui.platform.LocalFocusManager.current; val kb = androidx.compose.ui.platform.LocalSoftwareKeyboardController.current
                        if (query.isNotEmpty()) Box(Modifier.size(40.dp).clip(CircleShape).clickable(role = Role.Button) { setQuery(""); fm.clearFocus(force = true); kb?.hide() }
                            .semantics { contentDescription = tr("clear_search") }, contentAlignment = Alignment.Center) { Text("✕", color = LocalPal.current.muted, fontSize = 15.sp) }
                        // op een smal scherm alleen de microfoon zolang het veld focus heeft (web: max-width 430)
                        SpeechMic(query, 60, tr("search_or_add_habits")) { setQuery(it) }          // 22 dec (wens van Techpainter): de microfoon staat er altijd
                    }
                },
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, autoCorrectEnabled = false, imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { onDone() }), shape = RoundedCornerShape(SEARCH_R), colors = searchFieldColors(p))
            }
            Row(Modifier.height(FIELD_H), verticalAlignment = Alignment.CenterVertically) { icons() }
        }
        AnimatedVisibility(shown,
            enter = if (reduced) fadeIn(tween(100)) else expandVertically(tween(MS, easing = PanelEasing), expandFrom = Alignment.Top) + fadeIn(tween(MS)),
            exit = if (reduced) fadeOut(tween(100)) else shrinkVertically(tween(MS, easing = PanelEasing), shrinkTowards = Alignment.Top) + fadeOut(tween(180))) {
            Column(Modifier.fillMaxWidth().padding(top = 14.dp).clip(RoundedCornerShape(12.dp)).background(resultsBg(p)).border(1.dp, p.line, RoundedCornerShape(12.dp))
                .padding(4.dp).semantics { contentDescription = tr("search_or_add_habits") }.testTag("habit-treffers")) {
                if (hintOn && hintShown) Text(tr("paste_hint_habits"), color = p.muted, fontSize = 11.5.sp, lineHeight = 16.sp,
                    modifier = Modifier.padding(start = 10.dp, end = 10.dp, top = 6.dp, bottom = 4.dp).testTag("zoek-uitleg"))
                if (open) {
                    res.hits.forEachIndexed { i, c -> key(c.id) { HitRow(c, q, i, reduced) { add(c) } } }
                    if (res.showAdd) AddRow(tr("add_habit_0", q), tag = "toevoegen-rij") { create() }
                }
            }
        }
        Box(Modifier.size(1.dp).semantics { liveRegion = LiveRegionMode.Polite; contentDescription = listOf(if (open) trn("n_results", res.hits.size) else "", live).filter { it.isNotEmpty() }.joinToString(" ") })
    }
}

@Composable private fun HitRow(c: PersonSearch.Candidate, q: String, index: Int, reduced: Boolean, onClick: () -> Unit) {
    val p = LocalPal.current
    val enter = remember { Animatable(if (reduced) 1f else 0f) }
    LaunchedEffect(Unit) { if (!reduced) { delay(index * 40L); enter.animateTo(1f, tween(180, easing = PanelEasing)) } }
    Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).graphicsLayer { alpha = enter.value; translationY = (1 - enter.value) * 6.dp.toPx() }
        .clip(RoundedCornerShape(10.dp)).clickable(role = Role.Button, onClick = onClick)
        .semantics(mergeDescendants = true) { if (c.atPerson) stateDescription = tr("already_in_list") }
        .padding(start = 10.dp, top = 4.dp, bottom = 4.dp, end = 4.dp).testTag("treffer"), verticalAlignment = Alignment.CenterVertically) {
        val r = PersonSearch.matchRange(c.name, q)
        Text(buildAnnotatedString {
            if (r == null) append(c.name) else {
                append(c.name.substring(0, r.first)); withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { append(c.name.substring(r.first, r.last + 1)) }; append(c.name.substring(r.last + 1))
            }
        }, color = p.ink, fontSize = 14.sp, lineHeight = 19.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))      // 22 dec: kleiner, op één regel
        if (c.atPerson) Row(Modifier.heightIn(min = 44.dp).padding(end = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(tr("in_list"), color = p.muted, fontSize = 11.5.sp, maxLines = 1)      // 22 dec: korter en kleiner
            Text("✓", color = p.acc, fontSize = 15.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(start = 4.dp))
        } else Box(Modifier.size(44.dp).clip(CircleShape).clickable(role = Role.Button, onClick = onClick)
            .semantics { contentDescription = tr("add_0", c.name) }.testTag("treffer-plus"), contentAlignment = Alignment.Center) {
            Text("+", color = p.acc, fontSize = 24.sp, fontWeight = FontWeight.SemiBold)
        }
    }
}


/** 22 dec: vlak voor zoektreffers: altijd (bijna) ondoorzichtig, los van de transparantie van de kaarten. */
@Composable fun resultsBg(p: Pal): Color = (if (p.dark) DarkPal else LightPal).surface.copy(alpha = .97f)
