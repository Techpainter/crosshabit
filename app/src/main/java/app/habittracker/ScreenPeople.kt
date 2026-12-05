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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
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
    // Persoon toevoegen: dezelfde compacte rij als bewerken; daarna dagschema en habits in de kaart zelf
    BigAddBox(t("Persoon toevoegen", "Add a person"), adding, { adding = true }) {
        Column(Modifier.padding(12.dp)) {
            NameRoleEditor("", "", onCancel = { adding = false }) { name, role ->
                val pr = db.addPerson(name, emptyList()); db.setPersonNameAndRole(pr.id, name, role); Ui.commit(ctx)
                adding = false; open = pr.id
                Ui.fb = t("$name staat bovenaan. Voeg activiteiten en habits toe in de kaart.", "$name is at the top. Add activities and habits in the card.")
            }
        }
    }
    // zoeken in personen (naam en omschrijving); zolang er een zoekterm staat geen slepen
    var query by rememberSaveable { mutableStateOf("") }
    PeopleSearch(query) { query = it }
    Muted(t("Tik op een persoon voor dagschema en habits. Veeg op de naam: → naam en rol bewerken, ← verwijderen. Lang indrukken en slepen om te ordenen.",
        "Tap a person for schedule and habits. Swipe the name: → edit name and role, ← delete. Press, hold and drag to reorder."), 12.sp, Modifier.padding(bottom = 8.dp))
    val q = query.trim()
    val shown = if (q.isEmpty()) db.persons.toList() else db.persons.filter { personMatches(it, q, db.lang) }
    if (q.isNotEmpty() && shown.isEmpty()) Muted(t("Geen personen gevonden voor \"$q\".", "No people found for \"$q\"."), 14.sp, Modifier.padding(vertical = 8.dp, horizontal = 4.dp))
    val reorder: (Int, Int) -> Unit = if (q.isEmpty()) { from, to -> db.movePerson(from, to); Ui.commit(ctx) } else { _, _ -> }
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
    var editLine by remember { mutableStateOf<Int?>(null) }
    var addingLine by remember { mutableStateOf(false) }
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
                // dagschema (op tijd): veeg → regel bewerken, ← knop "Verwijderen"
                val lines = person.lines(db.lang)
                lines.forEachIndexed { i, l ->
                    if (editLine == i) LineEditor(l, onCancel = { editLine = null }) { nl ->
                        db.setPersonLines(person.id, lines.toMutableList().also { it[i] = nl }); editLine = null; Ui.commit(ctx)
                    } else SwipeCard(onEdit = { editLine = i; addingLine = false }, onDelete = { db.setPersonLines(person.id, lines.filterIndexed { k, _ -> k != i }); Ui.commit(ctx) },
                        deleteLabel = t("Verwijder regel ${l.time}", "Delete line ${l.time}")) {
                        Row(Modifier.fillMaxWidth().background(p.surface).padding(vertical = 6.dp)) {
                            Text(l.time, color = p.acc, fontWeight = FontWeight.Bold, fontSize = 15.sp, maxLines = 1, softWrap = false, modifier = Modifier.widthIn(min = 52.dp).padding(end = 8.dp))
                            Body(l.text, 15.sp)
                        }
                    }
                }
                if (addingLine) {
                    val next = lines.lastOrNull()?.time?.let { val m = (toMin(it) + 60).coerceAtMost(23 * 60 + 59); "%02d:%02d".format(m / 60, m % 60) } ?: "08:00"
                    LineEditor(Line(next, ""), onCancel = { addingLine = false }) { nl -> db.setPersonLines(person.id, lines + nl); addingLine = false; Ui.commit(ctx) }
                } else Box(Modifier.padding(top = 4.dp)) { SmallChip("+ " + t("Activiteit", "Activity"), t("Activiteit toevoegen", "Add activity")) { addingLine = true; editLine = null } }
                Legend(t("Habits", "Habits"))
                val habits = person.habitIds.mapNotNull { db.habit(it) }
                ReorderColumn(habits, { it.id }, { from, to -> db.movePersonHabit(person.id, from, to); Ui.commit(ctx) }) { h, _, dragHandle ->
                    // veeg → bewerken, ← weghalen bij deze persoon (de habit zelf blijft bestaan); lang indrukken = slepen
                    PersonHabitRow(h, Modifier.padding(bottom = 6.dp), dragHandle, onEdit = { editHabit = h.id }) {
                        val idx = person.habitIds.indexOf(h.id); if (idx < 0) return@PersonHabitRow
                        person.habitIds.removeAt(idx); Ui.commit(ctx)
                        scope.launch {
                            Ui.snack.currentSnackbarData?.dismiss()
                            if (Ui.snack.showSnackbar(t("\"${h.name(db.lang)}\" weggehaald bij ${person.name(db.lang)}", "\"${h.name(db.lang)}\" removed from ${person.name(db.lang)}"),
                                    t("Ongedaan maken", "Undo"), duration = SnackbarDuration.Long) == SnackbarResult.ActionPerformed && h.id !in person.habitIds) {
                                person.habitIds.add(idx.coerceAtMost(person.habitIds.size), h.id); Ui.commit(ctx)
                            }
                        }
                    }
                }
                editHabit?.let { id -> db.habit(id)?.let { eh -> EditHabitDialog(eh) { editHabit = null } } }
                AddHabitButton { openSpotlight({ it in person.habitIds }, onPick = { h -> db.linkHabitToTop(person.id, h.id); Ui.commit(ctx) },
                    onCreate = { name -> db.addHabitForPerson(person.id, name, null); Ui.commit(ctx) }) }
            }
        }
    }
}

@Composable private fun LineEditor(l: Line, onCancel: () -> Unit, onSave: (Line) -> Unit) {
    val p = LocalPal.current
    var time by remember { mutableStateOf(l.time) }; var text by remember { mutableStateOf(l.text) }
    Column(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            TimeField("", time) { if (it != null) time = it }
            OutlinedTextField(text, { text = it.take(120) }, Modifier.aboveKeyboard().weight(1f).padding(start = 6.dp), singleLine = true, label = { Text(t("Activiteit", "Activity")) },
                trailingIcon = { SpeechMic(text, 120, t("Activiteit", "Activity")) { text = it } },
                shape = RoundedCornerShape(10.dp), colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = p.acc, unfocusedBorderColor = p.line))
        }
        Row(Modifier.padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Btn("✓", primary = true, enabled = text.isNotBlank()) { onSave(Line(time, text.trim())) }
            Btn(t("Annuleren", "Cancel"), onClick = onCancel)
        }
    }
}

/** Habit bij een persoon: boekjes met + = in Inspiratie (de bibliotheek) zetten, nog niet op Vandaag; boekjes met − = uit Inspiratie halen. */
@Composable private fun PersonHabitRow(h: Habit, modifier: Modifier, dragHandle: Modifier, onEdit: () -> Unit, onRemove: () -> Unit) {
    val ctx = LocalContext.current; val db = AppStore.db; val name = h.name(db.lang)
    HabitRow(h, modifier, dragHandle, bg = LocalPal.current.bg, showPlan = false, onEdit = onEdit, onDelete = onRemove, deleteLabel = t("Haal $name weg bij deze persoon", "Remove $name from this person"),
        subline = when { h.active -> t("In Inspiratie · op Vandaag", "In Inspiration · in your schedule"); h.inLibrary -> t("In Inspiratie", "In Inspiration"); else -> "" }) {
        LibraryToggle(h.inLibrary, addLabel = t("Zet $name in Inspiratie", "Add $name to Inspiration"), removeLabel = t("Haal $name uit Inspiratie", "Remove $name from Inspiration")) {
            val on = !h.inLibrary; db.setInLibrary(h.id, on); Ui.commit(ctx)
            Ui.fb = if (on) t("\"$name\" staat nu in Inspiratie. Daar zet je hem met de groene + op Vandaag.", "\"$name\" is now in Inspiration. Use the green + there to put it in your schedule.")
                    else t("\"$name\" is uit Inspiratie gehaald.", "\"$name\" was removed from Inspiration.")
        }
    }
}

/**
 * Bibliotheekknop (4.6): boekjes met daaronder een klein groen + (in Inspiratie zetten) of rood − (eruit halen).
 * Bewust geen grote + meer: die leek op "toevoegen aan je dagschema", terwijl de habit alleen in Inspiratie komt.
 */
@Composable fun LibraryToggle(inLibrary: Boolean, addLabel: String, removeLabel: String, onClick: () -> Unit) {
    val p = LocalPal.current
    Box(Modifier.size(48.dp).clip(androidx.compose.foundation.shape.CircleShape).clickable(role = androidx.compose.ui.semantics.Role.Button, onClick = onClick)
        .semantics { contentDescription = if (inLibrary) removeLabel else addLabel }, contentAlignment = Alignment.Center) {
        val ink = if (inLibrary) p.ink else p.muted; val badge = if (inLibrary) p.remove else p.add; val onBadge = if (inLibrary) p.onRemove else p.onAdd
        androidx.compose.foundation.Canvas(Modifier.size(40.dp)) {
            val u = size.minDimension / 24f; val w = 2.4f * u
            fun bar(x0: Float, y0: Float, x1: Float, y1: Float) =
                drawLine(ink, androidx.compose.ui.geometry.Offset(x0 * u, y0 * u), androidx.compose.ui.geometry.Offset(x1 * u, y1 * u), w, androidx.compose.ui.graphics.StrokeCap.Round)
            // boven: drie rechtopstaande boeken en één scheve, zoals op een boekenplank
            bar(5f, 1.8f, 5f, 13.5f); bar(9f, 4f, 9f, 13.5f); bar(13f, 2.6f, 13f, 13.5f); bar(16.2f, 3f, 19.4f, 13.5f)
            // eronder, los van de boeken: klein rondje met + of −
            val c = androidx.compose.ui.geometry.Offset(12f * u, 19.8f * u)
            drawCircle(badge, 4.2f * u, c)
            val a = 2.2f * u; val sw = 1.5f * u
            drawLine(onBadge, androidx.compose.ui.geometry.Offset(c.x - a, c.y), androidx.compose.ui.geometry.Offset(c.x + a, c.y), sw, androidx.compose.ui.graphics.StrokeCap.Round)
            if (!inLibrary) drawLine(onBadge, androidx.compose.ui.geometry.Offset(c.x, c.y - a), androidx.compose.ui.geometry.Offset(c.x, c.y + a), sw, androidx.compose.ui.graphics.StrokeCap.Round)
        }
    }
}

/** Zoekt in naam en omschrijving, zonder op hoofdletters of accenten te letten. */
fun personMatches(pr: Person, q: String, lang: String): Boolean {
    fun norm(s: String) = java.text.Normalizer.normalize(s, java.text.Normalizer.Form.NFD).replace(Regex("\\p{M}+"), "").lowercase()
    val n = norm(q.trim()); if (n.isEmpty()) return true
    return norm(pr.name(lang)).contains(n) || norm(pr.about(lang)).contains(n)
}

/** Zoekbalk onder "Persoon toevoegen": zelfde stijl als het zoekveld in Inspiratie. */
@Composable private fun PeopleSearch(query: String, onQuery: (String) -> Unit) {
    val p = LocalPal.current; val keyboard = androidx.compose.ui.platform.LocalSoftwareKeyboardController.current
    val label = t("Zoek personen", "Search people")
    OutlinedTextField(query, { onQuery(it.take(60)) }, Modifier.scrollToTopOnFocus().fillMaxWidth().padding(bottom = 8.dp), singleLine = true,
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
