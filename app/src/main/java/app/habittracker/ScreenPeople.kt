package app.habittracker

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

/** Dagritmes: bekende en eigen personen met hun dagschema (alleen weergave) en gekoppelde habits. Maakt nooit meldingen. */
@Composable fun PeopleScreen() {
    val ctx = LocalContext.current; val db = AppStore.db; val scope = rememberCoroutineScope()
    var adding by remember { mutableStateOf(false) }
    var open by Ui.openPerson                                               // één persoon tegelijk open; blijft open bij wisselen van tabblad
    var editing by remember { mutableStateOf<String?>(null) }             // inline: alleen naam en rol
    // 5.1: één compacte kopregel: zoekbalk, sorteericoon en de ronde plusknop (de grote kaart "Persoon toevoegen" is weg)
    var query by rememberSaveable { mutableStateOf("") }
    var searchFocused by remember { mutableStateOf(false) }
    Row(Modifier.fillMaxWidth().padding(bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        PeopleSearch(query, { searchFocused = it }, Modifier.weight(1f)) { query = it }
        SortIcon(db.settings.personSort) { db.setPersonSort(it) }
        RoundAddButton(t("Persoon toevoegen", "Add a person")) { adding = true }
    }
    // nieuwe persoon: dezelfde compacte rij als bewerken, direct onder de kopregel; daarna habits in de kaart zelf
    if (adding) Column(Modifier.padding(bottom = 8.dp)) {
        NameRoleEditor("", "", onCancel = { adding = false }) { name, role ->
            val pr = db.addPerson(name, emptyList()); db.setPersonNameAndRole(pr.id, name, role); Ui.commit(ctx)
            adding = false; open = pr.id
            Ui.fb = t("$name staat bovenaan. Voeg habits toe in de kaart.", "$name is at the top. Add habits in the card.")
        }
    }
    val showHint = remember { DeviceHints.firstOpenings(ctx, "hint-people") }       // eigen teller, los van die in Habits
    if (db.persons.isEmpty()) {
        if (!adding) Muted(t("Nog geen personen. Tik op de plus om er een toe te voegen.", "No people yet. Tap the plus to add one."), 13.sp, Modifier.padding(start = 4.dp, bottom = 8.dp))
    } else if (showHint) Muted(t("Tik op een persoon voor de habits. Veeg op de naam: → naam en rol bewerken, ← verwijderen.",
        "Tap a person for the habits. Swipe the name: → edit name and role, ← delete."), 12.sp, Modifier.padding(bottom = 8.dp))
    val q = query.trim()
    val shown = db.sortedPersons(if (q.isEmpty()) db.persons.toList() else db.persons.filter { personMatches(it, q, db.lang) })
    if (q.isNotEmpty() && shown.isEmpty()) Muted(t("Geen personen gevonden voor \"$q\".", "No people found for \"$q\"."), 14.sp, Modifier.padding(vertical = 8.dp, horizontal = 4.dp))
    // de volgorde komt uit het sorteermenu; 5.2: bij "Handmatig" (en niet tijdens zoeken) versleep je personen zelf
    val reorder: (Int, Int) -> Unit = { from, to -> if (db.settings.personSort == "manual" && q.isEmpty()) { db.movePerson(from, to); Ui.commit(ctx) } }
    ReorderColumn(shown, { it.id }, reorder) { person, _, handle ->
        PersonCard(person, open == person.id, editing == person.id, if (q.isEmpty()) handle else Modifier, onToggle = { open = if (open == person.id) null else person.id },
            onEdit = { editing = person.id }, onEditDone = { editing = null }, onDelete = {
            val name = person.name(db.lang); val removed = db.deletePerson(person.id) ?: return@PersonCard; Ui.commit(ctx)
            scope.launch {
                Ui.snack.currentSnackbarData?.dismiss()
                if (Ui.snack.showSnackbar(t("$name verwijderd", "$name deleted"), t("Ongedaan maken", "Undo"), duration = SnackbarDuration.Long) == SnackbarResult.ActionPerformed) {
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

/** Compacte bewerking van alleen naam en rol, met ✓ (bevestigen) en Annuleren. Ook voor een nieuwe persoon. */
@Composable private fun NameRoleEditor(initName: String, initRole: String, onCancel: () -> Unit, onSave: (String, String) -> Unit) {
    val p = LocalPal.current
    var name by remember { mutableStateOf(initName) }; var role by remember { mutableStateOf(initRole) }
    val field = OutlinedTextFieldDefaults.colors(focusedBorderColor = p.acc, unfocusedBorderColor = p.line)
    val caps = KeyboardOptions(capitalization = KeyboardCapitalization.Words)
    Column(Modifier.fillMaxWidth()) {
        OutlinedTextField(name, { name = it.take(60) }, Modifier.aboveKeyboard().fillMaxWidth(), singleLine = true, label = { Text(t("Naam", "Name")) }, keyboardOptions = caps,
            trailingIcon = { SpeechMic(name, 60, t("Naam", "Name")) { name = it } },
            shape = RoundedCornerShape(10.dp), colors = field)
        OutlinedTextField(role, { role = it.take(60) }, Modifier.aboveKeyboard().fillMaxWidth().padding(top = 6.dp), singleLine = true, label = { Text(t("Rol", "Role")) },
            placeholder = { Text(t("Bijvoorbeeld: Componist", "For example: Composer")) }, trailingIcon = { SpeechMic(role, 60, t("Rol", "Role")) { role = it } }, keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
            shape = RoundedCornerShape(10.dp), colors = field)
        Row(Modifier.padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Btn("✓  " + t("Bevestigen", "Confirm"), primary = true, enabled = name.isNotBlank(), modifier = Modifier.weight(1f)) { onSave(name.trim(), role.trim()) }
            Btn(t("Annuleren", "Cancel"), modifier = Modifier.weight(1f), onClick = onCancel)
        }
    }
}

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
        else SwipeCard(onEdit = onEdit, onDelete = onDelete, deleteLabel = t("Verwijder ${person.name(db.lang)}", "Delete ${person.name(db.lang)}")) {
            Row(Modifier.fillMaxWidth().background(p.surface).then(handle).clickable(role = Role.Button, onClick = onToggle)
                .semantics { stateDescription = if (isOpen) t("uitgeklapt", "expanded") else t("ingeklapt", "collapsed") }.padding(horizontal = 6.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically) {
                EmojiButton(person.emoji(), DEFAULT_PERSON_ICON, if (person.emoji().isEmpty()) t("Icoon kiezen voor ${person.name(db.lang)}", "Choose icon for ${person.name(db.lang)}")
                    else t("Icoontje: ${person.emoji()}", "Icon: ${person.emoji()}"), size = 40, clearable = true,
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
                Legend(t("Habits", "Habits"))
                val habits = person.habitIds.mapNotNull { db.habit(it) }
                ReorderColumn(habits, { it.id }, { from, to -> db.movePersonHabit(person.id, from, to); Ui.commit(ctx) }) { h, _, dragHandle ->
                    // veeg → bewerken, ← verwijderen (met Ongedaan maken); een kopie in Habits blijft gewoon staan. Lang indrukken = slepen
                    PersonHabitRow(h, Modifier.padding(bottom = 6.dp), dragHandle, onEdit = { editHabit = h.id }) {
                        val removed = db.deleteHabit(h.id) ?: return@PersonHabitRow; Ui.commit(ctx)
                        scope.launch {
                            Ui.snack.currentSnackbarData?.dismiss()
                            if (Ui.snack.showSnackbar(t("\"${h.name(db.lang)}\" verwijderd bij ${person.name(db.lang)}", "\"${h.name(db.lang)}\" deleted from ${person.name(db.lang)}"),
                                    t("Ongedaan maken", "Undo"), duration = SnackbarDuration.Long) == SnackbarResult.ActionPerformed && db.canUndoDelete(removed)) {
                                db.undoDelete(removed); Ui.commit(ctx)
                            }
                        }
                    }
                }
                editHabit?.let { id -> db.habit(id)?.let { eh -> EditHabitDialog(eh) { editHabit = null } } }
                // kiezen uit bestaande habits = een eigen kopie voor deze persoon; Habits verandert niet
                AddHabitButton { openSpotlight({ id -> db.habit(id)?.let { db.personHasName(person.id, it.name(db.lang)) } == true },
                    onPick = { h -> db.addPersonCopy(person.id, h.id); Ui.commit(ctx) },
                    onCreate = { name -> db.addHabitForPerson(person.id, name, null); Ui.commit(ctx) }) }
            }
        }
    }
}

/**
 * Habit bij een persoon (4.9). 5.4: de boekjesknop met een klein turquoise + zet hem in Habits (alleen als hij daar nog niet staat);
 * staat hij al in Habits, dan staat er op dezelfde plek een klein turquoise vinkje: alleen een teken, niet aan te tikken.
 * Uit Habits halen gaat in Habits zelf (veeg ←); dan komt het + vanzelf terug. De habit bij de persoon blijft altijd staan.
 */
@Composable private fun PersonHabitRow(h: Habit, modifier: Modifier, dragHandle: Modifier, onEdit: () -> Unit, onDelete: () -> Unit) {
    val ctx = LocalContext.current; val db = AppStore.db; val name = h.name(db.lang); val scope = rememberCoroutineScope()
    val copy = db.libraryCopyOf(h.id)
    HabitRow(h, modifier, dragHandle, bg = LocalPal.current.bg, showPlan = false, onEdit = onEdit, onDelete = onDelete, deleteLabel = t("Verwijder $name", "Delete $name"),
        subline = when { copy?.active == true -> t("Op je planning", "On your schedule"); copy != null -> t("In Habits", "In Habits"); else -> planLabel(h, db.lang) }) {
        LibraryToggle(copy != null, addLabel = t("Zet $name in Habits", "Add $name to Habits"), presentLabel = t("$name staat in je Habits-bibliotheek", "$name is in your Habits library")) {
            val n = db.habits.size; db.copyToLibrary(h.id); Ui.commit(ctx)
            // 5.4: geen melding bovenaan (die liet het scherm verspringen); een korte melding onderin. Bestond hij al, dan alleen het vinkje.
            if (db.habits.size > n) scope.launch {
                Ui.snack.currentSnackbarData?.dismiss()
                Ui.snack.showSnackbar(t("Habit toegevoegd aan je Habits-bibliotheek.", "Habit added to your Habits library."), duration = SnackbarDuration.Short)
            }
        }
    }
}

/**
 * Bibliotheekknop (4.6): boekjes met daaronder een klein turquoise rondje met + (in Habits zetten, aan te tikken).
 * 5.4: staat de habit al in Habits, dan op precies dezelfde plek en in dezelfde kleur een vinkje, rustiger (open rondje) en niet aan te tikken:
 * geen tik, geen animatie, geen melding.
 */
@Composable fun LibraryToggle(inLibrary: Boolean, addLabel: String, presentLabel: String, onAdd: () -> Unit) {
    val p = LocalPal.current
    Box(Modifier.size(48.dp).then(if (inLibrary) Modifier.semantics { contentDescription = presentLabel }
        else Modifier.clip(androidx.compose.foundation.shape.CircleShape).clickable(role = androidx.compose.ui.semantics.Role.Button, onClick = onAdd).semantics { contentDescription = addLabel })
        .testTag(if (inLibrary) "boek-vinkje" else "boek-plus"), contentAlignment = Alignment.Center) {
        val ink = if (inLibrary) p.ink else p.muted; val badge = p.acc; val onBadge = p.on          // turquoise, voor + en vinkje gelijk
        androidx.compose.foundation.Canvas(Modifier.size(40.dp)) {
            val u = size.minDimension / 24f; val w = 2.4f * u
            fun bar(x0: Float, y0: Float, x1: Float, y1: Float) =
                drawLine(ink, androidx.compose.ui.geometry.Offset(x0 * u, y0 * u), androidx.compose.ui.geometry.Offset(x1 * u, y1 * u), w, androidx.compose.ui.graphics.StrokeCap.Round)
            // boven: drie rechtopstaande boeken en één scheve, zoals op een boekenplank
            bar(5f, 1.8f, 5f, 13.5f); bar(9f, 4f, 9f, 13.5f); bar(13f, 2.6f, 13f, 13.5f); bar(16.2f, 3f, 19.4f, 13.5f)
            // eronder, los van de boeken: klein rondje met + (actie) of vinkje (status)
            val c = androidx.compose.ui.geometry.Offset(12f * u, 19.8f * u)
            val a = 2.2f * u; val sw = 1.5f * u
            if (!inLibrary) {
                drawCircle(badge, 4.2f * u, c)
                drawLine(onBadge, androidx.compose.ui.geometry.Offset(c.x - a, c.y), androidx.compose.ui.geometry.Offset(c.x + a, c.y), sw, androidx.compose.ui.graphics.StrokeCap.Round)
                drawLine(onBadge, androidx.compose.ui.geometry.Offset(c.x, c.y - a), androidx.compose.ui.geometry.Offset(c.x, c.y + a), sw, androidx.compose.ui.graphics.StrokeCap.Round)
            } else {
                drawCircle(badge, 4.2f * u - 0.6f * u, c, style = androidx.compose.ui.graphics.drawscope.Stroke(1.2f * u))
                drawPath(androidx.compose.ui.graphics.Path().apply { moveTo(c.x - 2.0f * u, c.y + 0.1f * u); lineTo(c.x - 0.6f * u, c.y + 1.5f * u); lineTo(c.x + 2.1f * u, c.y - 1.4f * u) },
                    badge, style = androidx.compose.ui.graphics.drawscope.Stroke(sw, cap = androidx.compose.ui.graphics.StrokeCap.Round, join = androidx.compose.ui.graphics.StrokeJoin.Round))
            }
        }
    }
}

/** Zoekt in naam en omschrijving, zonder op hoofdletters of accenten te letten. */
fun personMatches(pr: Person, q: String, lang: String): Boolean {
    fun norm(s: String) = java.text.Normalizer.normalize(s, java.text.Normalizer.Form.NFD).replace(Regex("\\p{M}+"), "").lowercase()
    val n = norm(q.trim()); if (n.isEmpty()) return true
    return norm(pr.name(lang)).contains(n) || norm(pr.about(lang)).contains(n)
}

/** Zoekbalk in de kopregel: zelfde stijl als het zoekveld in Habits. */
@Composable private fun PeopleSearch(query: String, onFocus: (Boolean) -> Unit, modifier: Modifier = Modifier, onQuery: (String) -> Unit) {
    val p = LocalPal.current; val keyboard = androidx.compose.ui.platform.LocalSoftwareKeyboardController.current
    val label = t("Zoek personen", "Search people")
    OutlinedTextField(query, { onQuery(it.take(60)) }, modifier.scrollToTopOnFocus(key = query.isEmpty()).onFocusChanged { onFocus(it.isFocused) }, singleLine = true,
        placeholder = { Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis) },
        leadingIcon = { SvgPaths(SEARCH_ICON, 20.dp, p.muted) },
        trailingIcon = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (query.isNotEmpty()) Box(Modifier.size(40.dp).clip(androidx.compose.foundation.shape.CircleShape).clickable(role = androidx.compose.ui.semantics.Role.Button) { onQuery("") }
                    .semantics { contentDescription = t("Zoekterm wissen", "Clear search") }, contentAlignment = Alignment.Center) { Text("✕", color = p.muted, fontSize = 15.sp) }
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
