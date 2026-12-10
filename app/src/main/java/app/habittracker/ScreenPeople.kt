package app.habittracker

import androidx.compose.animation.core.tween

import androidx.compose.ui.graphics.compositeOver

import androidx.compose.foundation.interaction.collectIsPressedAsState

import androidx.compose.foundation.interaction.MutableInteractionSource

import androidx.compose.ui.graphics.Color

import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.semantics.disabled
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch

/** 5.8 (11.3): kleur van de knop "Persoon toevoegen", gelijk in licht en donker. */
val PERSON_ADD = Color(0xFFCFD4C2); val PERSON_ADD_PRESSED = Color(0xFFBCC2AE); val PERSON_ADD_INK = Color(0xFF2A241C)

/** Dagritmes: bekende en eigen personen met hun dagschema (alleen weergave) en gekoppelde habits. Maakt nooit meldingen. */
@Composable fun PeopleScreen() {
    val ctx = LocalContext.current; val db = AppStore.db; val scope = rememberCoroutineScope()
    var adding by remember { mutableStateOf(false) }
    val open = Ui.openPersons                                               // 5.6: meerdere personen tegelijk open; blijft open bij wisselen van tabblad
    var editing by remember { mutableStateOf<String?>(null) }             // inline: alleen naam en rol
    // 5.1: één compacte kopregel: zoekbalk, sorteericoon en de ronde plusknop (de grote kaart "Persoon toevoegen" is weg)
    var query by rememberSaveable { mutableStateOf("") }
    var searchFocused by remember { mutableStateOf(false) }
    // 5.7: bij zoeken staan de gevonden personen open; wat je dan dichtklapt onthouden we tot de zoekvraag verandert
    val foldedInSearch = remember { mutableStateListOf<String>() }
    Row(Modifier.fillMaxWidth().padding(bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        PeopleSearch(query, { searchFocused = it }, Modifier.weight(1f)) { query = it; foldedInSearch.clear() }
        // 5.8 (punt 15): alle personen in- of uitklappen, links van het sorteericoon (zelfde knop als in Maand)
        val visible = db.sortedPersons(if (query.isBlank()) db.persons.toList() else db.persons.filter { personMatches(it, query.trim(), db.lang) })
        FoldAllButton(visible.any { it.id in open }, enabled = query.isBlank(), tag = "personen-alles") {
            if (visible.any { it.id in open }) open.removeAll(visible.map { it.id }.toSet()) else visible.forEach { if (it.id !in open) open += it.id }
        }
        SortIcon(db.settings.personSort) { db.setPersonSort(it) }
        // 5.7: cirkel (40 dp, tikvlak 48) met persoon-plus; opent alleen het formulier, opslaan pas bij Bevestigen
        // 5.8 (11.3): lichtgroen #CFD4C2 in licht én donker, icoon vast donker (contrast ±10:1), ingedrukt iets donkerder
        val src = remember { MutableInteractionSource() }; val pressed by src.collectIsPressedAsState()
        Box(Modifier.size(48.dp).clip(CircleShape).clickable(interactionSource = src, indication = null, role = Role.Button) { adding = true }
            .semantics { contentDescription = tr("new_person") }.testTag("nieuwe-persoon"), contentAlignment = Alignment.Center) {
            Box(Modifier.size(40.dp).clip(CircleShape).background(if (pressed) PERSON_ADD_PRESSED else PERSON_ADD), contentAlignment = Alignment.Center) {
                SvgPaths(USER_PLUS, 20.dp, PERSON_ADD_INK) }
        }
    }
    // nieuwe persoon: dezelfde compacte rij als bewerken, direct onder de kopregel; daarna habits in de kaart zelf
    if (adding) Column(Modifier.padding(bottom = 8.dp)) {
        NameRoleEditor("", "", keepOpen = true, onCancel = { adding = false }) { name, role ->
            val pr = db.addPerson(name, emptyList()); db.setPersonNameAndRole(pr.id, name, role); Ui.commit(ctx)
            if (pr.id !in open) open += pr.id
            Ui.fb = tr("0_is_at_the_top_add", name)
        }
    }
    val showHint = remember { DeviceHints.firstOpenings(ctx, "hint-people") }       // eigen teller, los van die in Habits
    if (db.persons.isEmpty()) {
        if (!adding) Muted(tr("no_people_yet_tap_the_plus"), 13.sp, Modifier.padding(start = 4.dp, bottom = 8.dp))
    } else if (showHint) Muted(tr("tap_a_person_for_the_habits"), 12.sp, Modifier.padding(bottom = 8.dp))
    val q = query.trim()
    val shown = db.sortedPersons(if (q.isEmpty()) db.persons.toList() else db.persons.filter { personMatches(it, q, db.lang) })
    if (q.isNotEmpty() && shown.isEmpty()) Muted(tr("no_people_found_for_0", q), 14.sp, Modifier.padding(vertical = 8.dp, horizontal = 4.dp))
    // de volgorde komt uit het sorteermenu; 5.2: bij "Handmatig" (en niet tijdens zoeken) versleep je personen zelf
    val reorder: (Int, Int) -> Unit = { from, to -> if (db.settings.personSort == "manual" && q.isEmpty()) { db.movePerson(from, to); Ui.commit(ctx) } }
    ReorderColumn(shown, { it.id }, reorder) { person, _, handle ->
        PersonCard(person, if (q.isNotEmpty()) person.id !in foldedInSearch else person.id in open, editing == person.id, if (q.isEmpty()) handle else Modifier, onToggle = {
                when {
                    q.isNotEmpty() -> if (person.id in foldedInSearch) foldedInSearch.remove(person.id) else foldedInSearch += person.id
                    person.id in open -> open.remove(person.id)
                    else -> open += person.id
                }
            },
            onEdit = { editing = person.id }, onEditDone = { editing = null }, onDelete = {
            val name = person.name(db.lang); val removed = db.deletePerson(person.id) ?: return@PersonCard; Ui.commit(ctx)
            scope.launch {
                if (Ui.toast(tr("0_deleted_2", name), tr("undo"))) {
                    db.undoDeletePerson(removed); Ui.commit(ctx)
                }
            }
        })
    }
    // 4.9: zolang je zoekt, blijft de zoekbalk bovenaan staan: genoeg ruimte eronder, ook als er weinig treffers zijn
    if (q.isNotEmpty() || searchFocused) {
        val h = Ui.viewport?.height ?: 0f
        Spacer(Modifier.height(with(androidx.compose.ui.platform.LocalDensity.current) { h.toDp() }))
    }
}

/**
 * Compacte bewerking van alleen naam en rol, met ✓ Bevestigen en Annuleren. Ook voor een nieuwe persoon ([keepOpen]: na opslaan
 * blijft het formulier open en leeg, met de cursor in Naam, voor de volgende persoon).
 * 5.7 (gelijk aan web): Enter in Naam → Rol (alleen als er een naam staat), Enter in Rol = bevestigen.
 * Bevestigen is #7895AC met donkere tekst zolang een van de velden geselecteerd is, anders donker beige.
 */
@Composable private fun NameRoleEditor(initName: String, initRole: String, keepOpen: Boolean = false, onCancel: () -> Unit, onSave: (String, String) -> Unit) {
    val p = LocalPal.current
    var name by remember { mutableStateOf(initName) }; var role by remember { mutableStateOf(initRole) }
    var nameFocus by remember { mutableStateOf(false) }; var roleFocus by remember { mutableStateOf(false) }
    val nameReq = remember { FocusRequester() }; val roleReq = remember { FocusRequester() }
    if (keepOpen) LaunchedEffect(Unit) { runCatching { nameReq.requestFocus() } }
    fun save() {
        val n = name.trim(); if (n.isEmpty()) { runCatching { nameReq.requestFocus() }; return }
        onSave(n, role.trim())
        if (keepOpen) { name = ""; role = ""; runCatching { nameReq.requestFocus() } }
    }
    // 5.8 (punt 14): Naam en Rol op de lichte vlakkleur, net als de andere invoervelden
    val field = OutlinedTextFieldDefaults.colors(focusedBorderColor = p.acc, unfocusedBorderColor = p.line, focusedContainerColor = p.surface, unfocusedContainerColor = p.surface)
    Column(Modifier.fillMaxWidth()) {
        OutlinedTextField(name, { name = it.take(60) }, Modifier.aboveKeyboard().fillMaxWidth().focusRequester(nameReq).onFocusChanged { nameFocus = it.isFocused }.testTag("persoon-naam"),
            singleLine = true, label = { Text(tr("name")) },
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words, imeAction = ImeAction.Next),
            keyboardActions = KeyboardActions(onNext = { if (name.isNotBlank()) runCatching { roleReq.requestFocus() } }),
            trailingIcon = { SpeechMic(name, 60, tr("name")) { name = it } },
            shape = RoundedCornerShape(10.dp), colors = field)
        OutlinedTextField(role, { role = it.take(60) }, Modifier.aboveKeyboard().fillMaxWidth().padding(top = 6.dp).focusRequester(roleReq).onFocusChanged { roleFocus = it.isFocused }.testTag("persoon-rol"),
            singleLine = true, label = { Text(tr("role")) },
            placeholder = { Text(tr("for_example_composer")) }, trailingIcon = { SpeechMic(role, 60, tr("role")) { role = it } },
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { save() }),
            shape = RoundedCornerShape(10.dp), colors = field)
        Row(Modifier.padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            val focused = nameFocus || roleFocus
            val bg = if (focused) CONFIRM_FOCUS_BG else p.disabledBg; val fg = if (focused) CONFIRM_FOCUS_FG else p.disabledFg
            // geen focus afpakken bij tikken: dan blijft het toetsenbord staan (focusProperties) en de kleur wisselt zonder overgang
            Box(Modifier.weight(1f).heightIn(min = 48.dp).clip(RoundedCornerShape(10.dp)).background(bg).border(1.dp, if (focused) bg else p.line, RoundedCornerShape(10.dp))
                .focusProperties { canFocus = false }
                .clickable(role = Role.Button) { save() }.semantics { if (name.isBlank()) disabled() }.testTag("persoon-bevestigen")
                .padding(horizontal = 14.dp, vertical = 10.dp), contentAlignment = Alignment.Center) {
                Text("✓  " + tr("confirm"), color = fg, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center)
            }
            Btn(tr("cancel"), modifier = Modifier.weight(1f), onClick = onCancel)
        }
    }
}

/** Bevestigen in het personenformulier zolang een veld geselecteerd is (contrast ±5:1). */
val CONFIRM_FOCUS_BG = androidx.compose.ui.graphics.Color(0xFF7895AC)
val CONFIRM_FOCUS_FG = androidx.compose.ui.graphics.Color(0xFF1B1814)

@Composable private fun PersonCard(person: Person, isOpen: Boolean, isEditing: Boolean, handle: Modifier, onToggle: () -> Unit, onEdit: () -> Unit, onEditDone: () -> Unit, onDelete: () -> Unit) {
    val p = LocalPal.current; val ctx = LocalContext.current; val db = AppStore.db
    var editHabit by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    Column(Modifier.fillMaxWidth().padding(bottom = 10.dp).clip(RoundedCornerShape(14.dp)).background(p.surface).border(1.dp, p.line, RoundedCornerShape(14.dp))) {
        if (isEditing) Column(Modifier.padding(12.dp)) {
            NameRoleEditor(person.name(db.lang), person.about(db.lang), onCancel = onEditDone) { name, role ->
                db.setPersonNameAndRole(person.id, name, role); Ui.commit(ctx); onEditDone()
            }
        }
        // veeg op de kop (naam + rol): → alleen naam en rol bewerken, ← knop "Verwijderen"
        else SwipeCard(onEdit = onEdit, onDelete = onDelete, deleteLabel = tr("delete_0", person.name(db.lang))) {
            Row(Modifier.fillMaxWidth().background(p.surface).then(handle).clickable(role = Role.Button, onClick = onToggle)
                .semantics { stateDescription = if (isOpen) tr("expanded") else tr("collapsed") }.padding(horizontal = 6.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically) {
                EmojiButton(person.emoji(), DEFAULT_PERSON_ICON, if (person.emoji().isEmpty()) tr("choose_icon_for_0", person.name(db.lang))
                    else tr("icon_0", person.emoji()), size = 40, clearable = true,
                    onPick = { e -> db.setPersonEmoji(person.id, e); Ui.commit(ctx) })
                Column(Modifier.weight(1f).padding(start = 6.dp)) {
                    Body(person.name(db.lang), 17.sp, FontWeight.Bold)
                    person.about(db.lang).takeIf { it.isNotEmpty() }?.let { Muted(it, 13.sp) }
                }
                Text(if (isOpen) "▴" else "▾", color = p.muted, fontSize = 16.sp, modifier = Modifier.padding(end = 6.dp))
            }
        }
        if (isOpen) {
            Box(Modifier.fillMaxWidth().height(1.dp).background(p.line))       // dun lijntje: alleen de kop is horizontaal veegbaar
            Column(Modifier.padding(start = 12.dp, end = 12.dp, top = 8.dp, bottom = 12.dp)) {
                // 4.9: alleen de habits; het dagschema (tijden en activiteiten) blijft bewaard maar wordt niet meer getoond
                Legend(tr("habits"))
                val habits = person.habitIds.mapNotNull { db.habit(it) }
                ReorderColumn(habits, { it.id }, { from, to -> db.movePersonHabit(person.id, from, to); Ui.commit(ctx) }) { h, _, dragHandle ->
                    // veeg → bewerken, ← verwijderen (met Ongedaan maken); een kopie in Habits blijft gewoon staan. Lang indrukken = slepen
                    PersonHabitRow(h, Modifier.padding(bottom = 6.dp), dragHandle, onEdit = { editHabit = h.id }) {
                        val removed = db.deleteHabit(h.id) ?: return@PersonHabitRow; Ui.commit(ctx)
                        scope.launch {
                            if (Ui.toast(tr("0_deleted_from_1", h.name(db.lang), person.name(db.lang)), tr("undo")) && db.canUndoDelete(removed)) {
                                db.undoDelete(removed); Ui.commit(ctx)
                            }
                        }
                    }
                }
                editHabit?.let { id -> db.habit(id)?.let { eh -> EditHabitDialog(eh) { editHabit = null } } }
                // 5.8 (Deel A): zoekbalk met resultaten in de layout, in plaats van de knop "Habit toevoegen" met het zoekscherm
                PersonAddBar(person)
            }
        }
    }
}

/**
 * Habit bij een persoon (4.9). 5.4: de boekjesknop met een klein groen + zet hem in Habits (alleen als hij daar nog niet staat);
 * staat hij al in Habits, dan staat er op dezelfde plek een klein groen vinkje: alleen een teken, niet aan te tikken.
 * Uit Habits halen gaat in Habits zelf (veeg ←); dan komt het + vanzelf terug. De habit bij de persoon blijft altijd staan.
 */
@Composable private fun PersonHabitRow(h: Habit, modifier: Modifier, dragHandle: Modifier, onEdit: () -> Unit, onDelete: () -> Unit) {
    val ctx = LocalContext.current; val db = AppStore.db; val name = h.name(db.lang); val scope = rememberCoroutineScope()
    val copy = HabitLinks.libraryHabitOf(db, h.id)
    // 5.8 (Deel A): net toegevoegd via de zoekbalk → 1,2 s een zacht blauwe achtergrond
    val pal = LocalPal.current; val fresh = PersonBar.justAdded == h.id
    val bg by androidx.compose.animation.animateColorAsState(if (fresh) pal.acc.copy(alpha = .18f).compositeOver(pal.bg) else pal.bg,
        tween(if (fresh) 150 else 1000), label = "nieuw")
    HabitRow(h, modifier, dragHandle, bg = bg, showPlan = false, onEdit = onEdit, onDelete = onDelete, deleteLabel = tr("delete_0", name),
        // 5.6.1: tijd en dagen blijven altijd staan; staat de habit in Habits, dan rechts daarvan "•  In Habits" (alleen een status, geen knop)
        // 5.7: hetzelfde kleine middenpunt als tussen tijd en dagen; geen losse scheidingstekens als er geen planning is
        subline = listOf(planLabel(h, db.lang), if (copy != null) tr("in_habits") else "").filter { it.isNotEmpty() }.joinToString(" · ")) {
        LibraryToggle(copy != null, addLabel = tr("add_0_to_habits", name), presentLabel = tr("0_is_in_your_habits_library", name)) {
            val n = db.habits.size; HabitLinks.addToLibrary(db, h.id); Ui.commit(ctx)
            // 5.4: geen melding bovenaan (die liet het scherm verspringen); een korte melding onderin. Bestond hij al, dan alleen het vinkje.
            if (db.habits.size > n) Ui.circle(1)          // 5.5: handgetekende groene cirkel om Habits
            if (db.habits.size > n) scope.launch {
                Ui.toast(tr("habit_added_to_your_habits_library"))
            }
        }
    }
}

/**
 * Bibliotheekknop (4.6): boekjes met rechtsonder een groen rondje met + (in Habits zetten, aan te tikken).
 * 5.6.1 (ontwerp van Rik): na een tik verandert het plusje met een korte, rustige animatie in een vinkje: een boogje draait om het rondje,
 * het rondje kleurt naar de kleur van de boeken, achter de boeken verschijnt een zacht rondje en er springen kort een paar streepjes weg.
 * Daarna (en als de habit al in Habits stond): boeken op een zacht rondje met een donker rondje met vinkje, zonder streepjes.
 * Niet aan te tikken als hij al in Habits staat. Met "animaties uit" (Android) meteen de eindstand.
 */
@Composable fun LibraryToggle(inLibrary: Boolean, addLabel: String, presentLabel: String, onAdd: () -> Unit) {
    val p = LocalPal.current; val reduce = rememberReducedMotion()
    val t = remember { androidx.compose.animation.core.Animatable(if (inLibrary) 1f else 0f) }
    LaunchedEffect(inLibrary) {
        if (!inLibrary) t.snapTo(0f)
        else if (t.value < 1f) { if (reduce) t.snapTo(1f) else t.animateTo(1f, androidx.compose.animation.core.tween(LIB_ANIM_MS, easing = androidx.compose.animation.core.LinearEasing)) }
    }
    Box(Modifier.size(48.dp).then(if (inLibrary) Modifier.semantics { contentDescription = presentLabel }
        else Modifier.clip(androidx.compose.foundation.shape.CircleShape).clickable(role = androidx.compose.ui.semantics.Role.Button, onClick = onAdd).semantics { contentDescription = addLabel })
        .testTag(if (inLibrary) "boek-vinkje" else "boek-plus"), contentAlignment = Alignment.Center) {
        val ink = p.ink; val green = p.green; val onBadge = if (p.dark) p.bg else androidx.compose.ui.graphics.Color.White
        val halo = androidx.compose.ui.graphics.lerp(p.bg, green, if (p.dark) .28f else .16f)
        androidx.compose.foundation.Canvas(Modifier.size(40.dp).testTag("boek-anim")) {
            val k = t.value; val u = size.minDimension / 24f
            fun seg(a: Float, b: Float) = ((k - a) / (b - a)).coerceIn(0f, 1f)
            fun ease(x: Float) = 1f - (1f - x) * (1f - x) * (1f - x)
            fun o(x: Float, y: Float) = androidx.compose.ui.geometry.Offset(x * u, y * u)
            val round = androidx.compose.ui.graphics.StrokeCap.Round
            // zacht rondje achter de boeken (veert iets na)
            val hs = ease(seg(.35f, .75f)); val hb = hs + .06f * kotlin.math.sin(Math.PI * seg(.55f, .9f)).toFloat()
            if (hs > 0f) drawCircle(halo.copy(alpha = hs), 11.2f * u * hb, o(11.5f, 11.8f))
            // drie boeken: twee rechtop, één scheef (met een dun streepje op de rug)
            val bw = 3.2f * u
            fun book(x0: Float, y0: Float, x1: Float, y1: Float) {
                drawLine(ink, o(x0, y0), o(x1, y1), bw, round)
            }
            book(6.2f, 7.2f, 6.2f, 17.2f); book(10.4f, 4.6f, 10.4f, 17.2f); book(14.4f, 7.4f, 15.6f, 16.0f)
            val stripe = if (p.dark) p.bg.copy(alpha = .55f) else androidx.compose.ui.graphics.Color.White.copy(alpha = .75f)
            drawLine(stripe, o(5.6f, 9.2f), o(6.8f, 9.2f), .5f * u, round); drawLine(stripe, o(9.8f, 6.8f), o(11.0f, 6.8f), .5f * u, round)
            drawLine(stripe, o(5.6f, 15.6f), o(6.8f, 15.6f), .5f * u, round)
            // rondje rechtsonder: groen met + → (boogje) → donker met vinkje; even groter in het midden van de animatie
            val c = o(17.2f, 17.4f); val pop = 1f + .14f * kotlin.math.sin(Math.PI * seg(.25f, .6f)).toFloat()
            val r = 4.9f * u * pop
            // groen → licht saliegroen (tussenstap) → kleur van de boeken
            val sage = androidx.compose.ui.graphics.lerp(green, p.bg, .55f)
            val col = if (k < .45f) androidx.compose.ui.graphics.lerp(green, sage, ease(seg(.08f, .4f))) else androidx.compose.ui.graphics.lerp(sage, ink, ease(seg(.45f, .75f)))
            // een dunne rand in de achtergrondkleur maakt het rondje los van de boeken
            drawCircle(p.bg, r + .9f * u, c); drawCircle(col, r, c)
            val arc = seg(.05f, .5f)
            if (arc > 0f && arc < 1f) drawArc(ink.copy(alpha = .35f * (1f - arc)), -90f, 300f * ease(arc), false,
                androidx.compose.ui.geometry.Offset(c.x - r - 2.2f * u, c.y - r - 2.2f * u), androidx.compose.ui.geometry.Size((r + 2.2f * u) * 2, (r + 2.2f * u) * 2),
                style = androidx.compose.ui.graphics.drawscope.Stroke(.8f * u, cap = round))
            val plus = 1f - seg(0f, .3f)
            if (plus > 0f) {
                val a = 2.5f * u * pop; val sw = 1.6f * u
                drawLine(onBadge.copy(alpha = plus), androidx.compose.ui.geometry.Offset(c.x - a, c.y), androidx.compose.ui.geometry.Offset(c.x + a, c.y), sw, round)
                drawLine(onBadge.copy(alpha = plus), androidx.compose.ui.geometry.Offset(c.x, c.y - a), androidx.compose.ui.geometry.Offset(c.x, c.y + a), sw, round)
            }
            val chk = ease(seg(.2f, .55f))
            if (chk > 0f) {
                val p0 = androidx.compose.ui.geometry.Offset(c.x - 2.4f * u * pop, c.y + .1f * u); val p1 = androidx.compose.ui.geometry.Offset(c.x - .7f * u * pop, c.y + 1.9f * u * pop)
                val p2 = androidx.compose.ui.geometry.Offset(c.x + 2.6f * u * pop, c.y - 1.9f * u * pop)
                val first = .35f
                val path = androidx.compose.ui.graphics.Path().apply {
                    moveTo(p0.x, p0.y)
                    if (chk <= first) { val f = chk / first; lineTo(p0.x + (p1.x - p0.x) * f, p0.y + (p1.y - p0.y) * f) }
                    else { lineTo(p1.x, p1.y); val f = (chk - first) / (1f - first); lineTo(p1.x + (p2.x - p1.x) * f, p1.y + (p2.y - p1.y) * f) }
                }
                drawPath(path, onBadge, style = androidx.compose.ui.graphics.drawscope.Stroke(1.6f * u, cap = round, join = androidx.compose.ui.graphics.StrokeJoin.Round))
            }
            // streepjes: alleen tijdens de animatie (springen naar buiten en verdwijnen)
            val burst = seg(.55f, 1f)
            if (burst > 0f && burst < 1f) {
                val alpha = if (burst < .4f) 1f else 1f - (burst - .4f) / .6f
                for (deg in listOf(-40f, 0f, 40f, 80f, 120f)) {
                    val rad = Math.toRadians(deg.toDouble()); val cx = kotlin.math.cos(rad).toFloat(); val cy = kotlin.math.sin(rad).toFloat()
                    val d0 = r + (1.6f + 2.2f * ease(burst)) * u; val d1 = d0 + 1.9f * u
                    drawLine(green.copy(alpha = alpha), androidx.compose.ui.geometry.Offset(c.x + cx * d0, c.y + cy * d0), androidx.compose.ui.geometry.Offset(c.x + cx * d1, c.y + cy * d1), .9f * u, round)
                }
            }
        }
    }
}
/** Duur van de animatie plus → vinkje bij toevoegen aan Habits. */
const val LIB_ANIM_MS = 900

/** Zoekt in naam en omschrijving, zonder op hoofdletters of accenten te letten. */
fun personMatches(pr: Person, q: String, lang: String): Boolean {
    fun norm(s: String) = java.text.Normalizer.normalize(s, java.text.Normalizer.Form.NFD).replace(Regex("\\p{M}+"), "").lowercase()
    val n = norm(q.trim()); if (n.isEmpty()) return true
    return norm(pr.name(lang)).contains(n) || norm(pr.about(lang)).contains(n)
}

/** Zoekbalk in de kopregel: zelfde stijl als het zoekveld in Habits. */
@Composable private fun PeopleSearch(query: String, onFocus: (Boolean) -> Unit, modifier: Modifier = Modifier, onQuery: (String) -> Unit) {
    val p = LocalPal.current; val keyboard = androidx.compose.ui.platform.LocalSoftwareKeyboardController.current
    val label = tr("search_people")
    OutlinedTextField(query, { onQuery(it.take(60)) }, modifier.scrollToTopOnFocus(key = query.isEmpty()).onFocusChanged { onFocus(it.isFocused) }, singleLine = true,
        placeholder = { Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis) },
        leadingIcon = { SvgPaths(SEARCH_ICON, 20.dp, p.muted) },
        trailingIcon = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (query.isNotEmpty()) Box(Modifier.size(40.dp).clip(androidx.compose.foundation.shape.CircleShape).clickable(role = androidx.compose.ui.semantics.Role.Button) { onQuery("") }
                    .semantics { contentDescription = tr("clear_search") }, contentAlignment = Alignment.Center) { Text("✕", color = p.muted, fontSize = 15.sp) }
                SpeechMic(query, 60, label) { onQuery(it) }
            }
        },
        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words, autoCorrectEnabled = false, imeAction = androidx.compose.ui.text.input.ImeAction.Search),
        keyboardActions = androidx.compose.foundation.text.KeyboardActions(onSearch = { keyboard?.hide() }), shape = RoundedCornerShape(12.dp),
        colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = p.acc, unfocusedBorderColor = p.line, focusedContainerColor = p.surface, unfocusedContainerColor = p.surface,
            focusedTextColor = p.ink, unfocusedTextColor = p.ink, cursorColor = p.acc, focusedPlaceholderColor = p.muted, unfocusedPlaceholderColor = p.muted))
}

/** Vergrootglas (24-raster). */
val SEARCH_ICON = listOf("M10.5 4a6.5 6.5 0 1 0 0 13a6.5 6.5 0 1 0 0-13z", "M15.3 15.3L20 20")
