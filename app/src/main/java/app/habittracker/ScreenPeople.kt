package app.habittracker

import androidx.compose.ui.platform.LocalDensity
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.draw.shadow
import androidx.compose.runtime.setValue

import androidx.compose.foundation.layout.aspectRatio

import androidx.compose.runtime.DisposableEffect

import androidx.compose.runtime.mutableIntStateOf

import androidx.compose.runtime.mutableStateMapOf

import androidx.compose.ui.graphics.asImageBitmap

import androidx.compose.ui.semantics.selected

import androidx.compose.animation.core.animateFloat

import androidx.compose.runtime.getValue

import androidx.compose.ui.composed

import androidx.compose.ui.draw.drawBehind

import androidx.compose.ui.graphics.graphicsLayer

import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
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
import androidx.compose.ui.draw.alpha
import androidx.compose.foundation.relocation.bringIntoViewRequester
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
/** 5.9 (5): de knop "persoon toevoegen" is groen zoals de plusknop in Habits, in licht én donker. */

/** Dagritmes: bekende en eigen personen met hun dagschema (alleen weergave) en gekoppelde habits. Maakt nooit meldingen. */
@Composable fun PeopleScreen() {
    val ctx = LocalContext.current; val db = AppStore.db; val scope = rememberCoroutineScope()
    var adding by remember { mutableStateOf(false) }
    val open = Ui.openPersons                                               // 5.6: meerdere personen tegelijk open; blijft open bij wisselen van tabblad
    var editing by remember { mutableStateOf<String?>(null) }             // inline: alleen naam en rol
    // 5.1: één compacte kopregel: zoekbalk, sorteericoon en de ronde plusknop (de grote kaart "Persoon toevoegen" is weg)
    val qs = rememberSaveable { mutableStateOf("") }
    // 22 dec (Techpainter: zoeken was traag): de lijst filtert pas als je even stopt met typen; het zoekveld zelf reageert meteen
    val query = debounced { qs.value }
    LaunchedEffect(Unit) { androidx.compose.runtime.snapshotFlow { qs.value.isNotBlank() }.collect { if (it) Sticky.searchInFlow() } }
    var searchFocused by remember { mutableStateOf(false) }
    // 5.7: bij zoeken staan de gevonden personen open; wat je dan dichtklapt onthouden we tot de zoekvraag verandert
    val foldedInSearch = remember { mutableStateListOf<String>() }
    // 5.10 (gelijk aan web): meerdere regels plakken = personen importeren; dan filtert het veld niet
    val multi = HabitImport.isMultiLine(query.trim())
    val view = androidx.compose.ui.platform.LocalView.current
    fun runImport(): Boolean {
        val e = ImportFlow.persons(ctx, qs.value.trim())
        if (e == null) { qs.value = ""; foldedInSearch.clear(); Feedback.haptic(view) } else Ui.fb = e
        return e == null
    }
    // 22 dec (wens van Techpainter): de treffers vullen de hele breedte; in- en uitklappen en sorteren blijven bovenaan naast het zoekveld
    val visible = db.sortedPersons(if (query.isBlank() || multi) db.persons.toList() else db.persons.filter { personMatches(it, query.trim(), db.lang) })
    val allOpen = visible.isNotEmpty() && visible.all { it.id in open }
    // 30 dec: alleen opnieuw opbouwen als het zoeken begint of stopt, niet bij elke letter
    val searchingNow by remember { androidx.compose.runtime.derivedStateOf { qs.value.isNotBlank() } }
    Box(Modifier.stickyTop(searching = searchingNow).fillMaxWidth().padding(bottom = 8.dp)) { Scoped {
        val live = qs.value
        PeopleSearch(live, HabitImport.isMultiLine(live.trim()), { searchFocused = it }, { runImport() }, Modifier.fillMaxWidth(), trailing = {
            // 5.8 (punt 15): alle personen in- of uitklappen, links van het sorteericoon (zelfde knop als in Maand)
            // 22 dec (gelijk aan web): inklappen pas als alle zichtbare personen open zijn; anders gaan ze allemaal open
            FoldAllButton(allOpen, enabled = query.isBlank() || multi, tag = "personen-alles") {
                // 22 dec (wens van Techpainter): alles in één keer open of dicht, zonder in- of uitklapanimatie (alles open mag wel)
                FoldAllNow.run { if (allOpen) open.removeAll(visible.map { it.id }.toSet()) else { open.clear(); open.addAll(visible.map { it.id }) } }
            }
            SortIcon(db.settings.personSort) { db.setPersonSort(it) }
        }, onAdded = { pr ->
            // 5.13 (gelijk aan web): na toevoegen meteen naar die persoon, met de melding "… toegevoegd"
            Ui.setPersonOpen(pr.id, true); foldedInSearch.clear(); PersonJump.to(pr.id); PersonBar.justAdded = pr.id
            Feedback.haptic(view); Ui.scope?.launch { Ui.toast(tr("0_added", pr.name(AppStore.dbRaw.lang))) }
        }, onJump = { id -> qs.value = ""; foldedInSearch.clear(); Ui.setPersonOpen(id, true); PersonJump.to(id) }) { qs.value = it; foldedInSearch.clear() } }
        // 5.12 (gelijk aan web, D4): geen groene knop "Persoon toevoegen" meer; toevoegen gaat via het zoekveld (de stippelrij)
    }
    // nieuwe persoon: dezelfde compacte rij als bewerken, direct onder de kopregel; daarna habits in de kaart zelf
    if (adding) Column(Modifier.padding(bottom = 8.dp)) {
        NameRoleEditor("", "", keepOpen = true, onCancel = { adding = false }) { name, role ->
            val pr = db.addPerson(name, emptyList()); db.setPersonNameAndRole(pr.id, name, role); Ui.commit(ctx)
            Ui.setPersonOpen(pr.id, true)
            Ui.fb = tr("0_is_at_the_top_add", name)
        }
    }
    // 5.13 (gelijk aan web, 19 dec): geen vaste uitleg meer onder het zoekveld; de uitleg over plakken staat de eerste keer in de zoeklijst
    if (db.persons.isEmpty() && !adding) Muted(tr("no_people_yet_tap_the_plus"), 13.sp, Modifier.padding(start = 4.dp, bottom = 8.dp))
    val q = if (multi) "" else query.trim()
    val shown = db.sortedPersons(if (q.isEmpty()) db.persons.toList() else db.persons.filter { personMatches(it, q, db.lang) })
    if (q.isNotEmpty() && shown.isEmpty()) Muted(tr("no_people_found_for_0", q), 14.sp, Modifier.padding(vertical = 8.dp, horizontal = 4.dp))
    // de volgorde komt uit het sorteermenu; 5.2: bij "Handmatig" (en niet tijdens zoeken) versleep je personen zelf
    val reorder: (Int, Int) -> Unit = { from, to -> if (db.settings.personSort == "manual" && q.isEmpty()) { db.movePerson(from, to); Ui.commit(ctx) } }
    ReorderColumn(shown, { it.id }, reorder) { person, _, handle ->
        PersonCard(person, if (q.isNotEmpty()) person.id !in foldedInSearch else person.id in open, editing == person.id, if (q.isEmpty()) handle else Modifier, onToggle = {
                when {
                    q.isNotEmpty() -> if (person.id in foldedInSearch) foldedInSearch.remove(person.id) else foldedInSearch += person.id
                    else -> Ui.setPersonOpen(person.id, person.id !in open)          // 5.13 (gelijk aan web): één persoon tegelijk open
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
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable private fun NameRoleEditor(initName: String, initRole: String, keepOpen: Boolean = false, onCancel: () -> Unit, extra: @Composable () -> Unit = {},
                                       icon: (@Composable () -> Unit)? = null, onSave: (String, String) -> Unit) {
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
      // 22 dec (wens van Techpainter): de avatar naast het naamveld; een tik opent hetzelfde venster als op de kaart (Avatar of emoji)
      Row(verticalAlignment = Alignment.CenterVertically) {
        if (icon != null) Box(Modifier.padding(end = 8.dp, top = 6.dp)) { icon() }
        OutlinedTextField(name, { name = it.take(60) }, Modifier.weight(1f).aboveKeyboard().focusRequester(nameReq).onFocusChanged { nameFocus = it.isFocused }.testTag("persoon-naam"),
            singleLine = true, label = { Text(tr("name")) },
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words, imeAction = ImeAction.Next),
            keyboardActions = KeyboardActions(onNext = { if (name.isNotBlank()) runCatching { roleReq.requestFocus() } }),
            trailingIcon = { SpeechMic(name, 60, tr("name")) { name = it } },
            shape = RoundedCornerShape(10.dp), colors = field)
      }
        OutlinedTextField(role, { role = it.take(60) }, Modifier.aboveKeyboard().fillMaxWidth().padding(top = 6.dp).focusRequester(roleReq).onFocusChanged { roleFocus = it.isFocused }.testTag("persoon-rol"),
            singleLine = true, label = { Text(tr("role")) },
            placeholder = { Text(tr("for_example_composer")) }, trailingIcon = { SpeechMic(role, 60, tr("role")) { role = it } },
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { save() }),
            shape = RoundedCornerShape(10.dp), colors = field)
        extra()                                                                   // 5.13: avatar en achtergrond (eigen personen)
        // 5.13 (gelijk aan web, U9): Annuleren links, Bevestigen rechts
        // 22 dec (wens van Techpainter): zolang je de naam of omschrijving typt, blijven de knoppen boven het toetsenbord
        val btnBring = remember { androidx.compose.foundation.relocation.BringIntoViewRequester() }
        val imeNow = WindowInsets.ime.getBottom(LocalDensity.current)
        LaunchedEffect(nameFocus || roleFocus, imeNow) { if (nameFocus || roleFocus) { kotlinx.coroutines.delay(80); runCatching { btnBring.bringIntoView() } } }
        Row(Modifier.padding(top = 6.dp).bringIntoViewRequester(btnBring), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Btn(tr("cancel"), modifier = Modifier.weight(1f), onClick = onCancel)
            val focused = nameFocus || roleFocus
            val bg = if (focused) CONFIRM_FOCUS_BG else p.disabledBg; val fg = if (focused) CONFIRM_FOCUS_FG else p.disabledFg
            // geen focus afpakken bij tikken: dan blijft het toetsenbord staan (focusProperties) en de kleur wisselt zonder overgang
            Box(Modifier.weight(1f).heightIn(min = 48.dp).clip(RoundedCornerShape(10.dp)).background(bg).border(1.dp, if (focused) bg else p.line, RoundedCornerShape(10.dp))
                .focusProperties { canFocus = false }
                .clickable(role = Role.Button) { save() }.semantics { if (name.isBlank()) disabled() }.testTag("persoon-bevestigen")
                .padding(horizontal = 14.dp, vertical = 10.dp), contentAlignment = Alignment.Center) {
                Text("✓  " + tr("confirm"), color = fg, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center)
            }
        }
    }
}

/** Bevestigen in het personenformulier zolang een veld geselecteerd is (contrast ±5:1). */
val CONFIRM_FOCUS_BG = androidx.compose.ui.graphics.Color(0xFF7895AC)
val CONFIRM_FOCUS_FG = androidx.compose.ui.graphics.Color(0xFF1B1814)

@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable private fun PersonCard(person: Person, isOpen: Boolean, isEditing: Boolean, handle: Modifier, onToggle: () -> Unit, onEdit: () -> Unit, onEditDone: () -> Unit, onDelete: () -> Unit) {
    val p = LocalPal.current; val ctx = LocalContext.current; val db = AppStore.db
    var editHabit by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    // 5.12 (gelijk aan web): glaskaart; kop met verloop, avatar 56 (groene puls zolang je vandaag als deze persoon leeft), theatericoon als status, v-tje
    val trying = db.lastPerson()?.id == person.id          // 22 dec (gelijk aan web livePerson)
    val reduced = rememberReducedMotion()
    // 5.13 (gelijk aan web, 21 dec): naar deze persoon springen (uit de zoeklijst): in beeld schuiven en kort, subtiel iets groter
    val bring = remember { androidx.compose.foundation.relocation.BringIntoViewRequester() }
    val grow = remember { androidx.compose.animation.core.Animatable(1f) }
    var ring by remember { mutableStateOf(false) }
    val cardCoords = remember { arrayOfNulls<androidx.compose.ui.layout.LayoutCoordinates>(1) }; val jumpDensity = androidx.compose.ui.platform.LocalDensity.current
    LaunchedEffect(PersonJump.n) {
        if (PersonJump.id != person.id || PersonJump.n == 0) return@LaunchedEffect
        PersonJump.busy = person.id; PersonJump.id = null
        jumpToResult(cardCoords, jumpDensity.density, grow, reduced, key = person.id) { ring = it }
        kotlinx.coroutines.delay(400); if (PersonJump.busy == person.id) PersonJump.busy = null
    }
    // 22 dec (wens van Techpainter): een persoon openen sluit de vorige; schuift daardoor alles omhoog, dan blijft deze kaart staan waar hij was
    // (en altijd onder de vaste zoekrij), zodat "Leef als …" in beeld blijft in plaats van meteen door te schuiven naar de habits
    var prevOpen by remember { mutableStateOf(isOpen) }
    LaunchedEffect(isOpen) {
        val opened = isOpen && !prevOpen; prevOpen = isOpen
        if (!opened || PersonJump.id == person.id || PersonJump.busy == person.id) return@LaunchedEffect
        val sc = Ui.scroll ?: return@LaunchedEffect
        val start = cardCoords[0]?.takeIf { it.isAttached }?.let { c -> c.localToRoot(androidx.compose.ui.geometry.Offset.Zero).y } ?: return@LaunchedEffect
        val target = maxOf(start, jumpTarget(jumpDensity.density))
        val t0 = androidx.compose.runtime.withFrameNanos { it }; var t = t0      // in beeldtijd, niet in kloktijd
        while (t - t0 < 600_000_000L) {
            t = androidx.compose.runtime.withFrameNanos { it }
            val top = cardCoords[0]?.takeIf { it.isAttached }?.let { c -> c.localToRoot(androidx.compose.ui.geometry.Offset.Zero).y } ?: break
            val d = top - target; if (d < -0.5f) sc.dispatchRawDelta(d)
        }
    }
    Column(Modifier.fillMaxWidth().padding(bottom = 10.dp).bringIntoViewRequester(bring).onGloballyPositioned { cardCoords[0] = it }.graphicsLayer { transformOrigin = androidx.compose.ui.graphics.TransformOrigin(.5f, 0f); scaleX = grow.value; scaleY = grow.value }
        .glassCard(p, RoundedCornerShape(16.dp), p.surface, if (ring) androidx.compose.foundation.BorderStroke(2.dp, p.sage) else null).testTag("persoon-kaart")) {
        if (isEditing) Column(Modifier.padding(12.dp)) {
            // 22 dec (wens van Techpainter): bij elke persoon (ook een bekende) onder naam en omschrijving een inklapbaar vak "Avatar en achtergrond";
            // bewaard bij Bevestigen
            val edit = remember(person.id) { PersonPhotoEdit() }
            var picking by remember { mutableStateOf(false) }
            NameRoleEditor(person.name(db.lang), person.about(db.lang), onCancel = onEditDone,
                extra = { PersonPhotoRows(person, edit) },
                icon = {
                    Box(Modifier.size(52.dp).clip(CircleShape).innerShadowCircle(p.dark).clickable(role = Role.Button, onClickLabel = tr("person_icon_pick_description")) { picking = true }
                        .semantics { contentDescription = tr("person_icon_pick_description") }.testTag("bewerk-avatar"), contentAlignment = Alignment.Center) { PersonAvatar(person, db.lang, 52.dp) }
                }) { name, role ->
                val key = person.key      // vóór het bewaren: de meegeleverde achtergronden horen bij de bekende persoon
                db.setPersonNameAndRole(person.id, name, role)
                edit.apply(ctx, person.id, key)
                Ui.commit(ctx); onEditDone()
            }
            if (picking) PersonAvatarSheet(person) { picking = false }
        }
        // veeg op de kop (naam + rol): → alleen naam en rol bewerken, ← knop "Verwijderen"
        else SwipeCard(onEdit = onEdit, onDelete = onDelete, deleteLabel = tr("delete_0", person.name(db.lang))) {
            Row(Modifier.fillMaxWidth().background(p.surface).background(androidx.compose.ui.graphics.Brush.verticalGradient(listOf(p.sheenHi, if (p.dark) Color.Black.copy(alpha = .26f) else Color(0x1A46464B))))
                .then(handle).clickable(role = Role.Button, onClick = onToggle)
                .semantics { stateDescription = if (isOpen) tr("expanded") else tr("collapsed") }.testTag("persoon-kop").padding(10.dp),
                verticalAlignment = Alignment.CenterVertically) {
                // 5.13 (gelijk aan web): een tik op de avatar opent de icoonkiezer; met een avatar bovenin de keuze Avatar of Icoon
                var picking by remember { mutableStateOf(false) }
                Box(Modifier.size(56.dp).ovPulse(trying && !reduced, p).clip(CircleShape).innerShadowCircle(p.dark)
                    .clickable(role = Role.Button, onClickLabel = tr("person_icon_pick_description")) { picking = true }
                    .semantics { contentDescription = tr("person_icon_pick_description") }.testTag("persoon-avatar"), contentAlignment = Alignment.Center) {
                    PersonAvatar(person, db.lang, 56.dp)
                }
                if (picking) PersonAvatarSheet(person) { picking = false }
                Column(Modifier.weight(1f).padding(start = 10.dp)) {
                    Body(person.name(db.lang), 17.sp, FontWeight.Bold)
                    person.about(db.lang).takeIf { it.isNotEmpty() }?.let { Muted(it, 13.sp) }
                }
                // 31 dec (Techpainter): het theatericoon is de knop voor Leef als (aan = groen, uit = grijs). Een tik zet het aan of uit, met
                // Ongedaan maken, en klapt de kaart niet meer open; het icoon wordt bij de tik kort iets groter
                val green = if (p.dark) Color(0xFF7FCB95) else p.add
                val tint by androidx.compose.animation.animateColorAsState(if (trying) green else p.muted, tween(if (reduced) 0 else 400), label = "theater")
                val pop = remember { androidx.compose.animation.core.Animatable(1f) }; val popScope = rememberCoroutineScope()
                Box(Modifier.size(40.dp).clip(CircleShape)
                    .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, role = Role.Switch,
                        onClickLabel = tr(if (trying) "ov_me" else "ov_on_0", person.name(db.lang))) {
                        if (!reduced) popScope.launch { pop.snapTo(1f); pop.animateTo(1.3f, tween(110)); pop.animateTo(1f, androidx.compose.animation.core.spring(dampingRatio = .5f, stiffness = androidx.compose.animation.core.Spring.StiffnessMedium)) }
                        flipLiveAs(ctx, person)
                    }
                    .semantics { contentDescription = tr(if (trying) "ov_status_on_0" else "ov_status_off_0", person.name(db.lang)); stateDescription = if (trying) tr("on") else tr("off") }
                    .testTag("leef-als-status"),
                    contentAlignment = Alignment.Center) { Box(Modifier.graphicsLayer { scaleX = pop.value; scaleY = pop.value }) { FilledIcon(THEATER, 22.dp, tint) } }
                val rot by androidx.compose.animation.core.animateFloatAsState(if (isOpen) 180f else 0f, if (reduced) tween(0) else androidx.compose.animation.core.spring(dampingRatio = .62f, stiffness = androidx.compose.animation.core.Spring.StiffnessMediumLow), label = "pchev")
                Box(Modifier.size(36.dp).graphicsLayer { rotationZ = rot }, contentAlignment = Alignment.Center) { SvgPaths(listOf("M6 9l6 6 6-6"), 16.dp, p.ink, 2.2f) }
            }
        }
        Expand(isOpen) { Column {
            Box(Modifier.fillMaxWidth().height(1.dp).background(p.line))       // dun lijntje: alleen de kop is horizontaal veegbaar (30 dec: weer zoals eerst)
            OvSwitchRow(person)
            Expand(trying) { DayBgRow(person) }                                   // 5.13 (gelijk aan web): de beelden van deze persoon (alleen als Leef als aan staat)
            Column(Modifier.padding(start = 12.dp, end = 12.dp, top = 8.dp, bottom = 12.dp)) {
                // 4.9: alleen de habits; het dagschema (tijden en activiteiten) blijft bewaard maar wordt niet meer getoond
                // 30 dec (wens van Techpainter): geen kopje Habits meer; die ruimte is voor de habits zelf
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
            } }
        }
    }
}

/**
 * Habit bij een persoon (4.9). 5.4: de boekjesknop met een klein groen + zet hem in Habits (alleen als hij daar nog niet staat);
 * staat hij al in Habits, dan staat er op dezelfde plek een klein groen vinkje: alleen een teken, niet aan te tikken.
 * Uit Habits halen gaat in Habits zelf (veeg ←); dan komt het + vanzelf terug. De habit bij de persoon blijft altijd staan.
 */
/** 22 dec (wens van Techpainter, ook op web): de tekst van habits bij personen is kleiner (was 16). */
const val PERSON_HABIT_SP = 14.5f

@Composable private fun PersonHabitRow(h: Habit, modifier: Modifier, dragHandle: Modifier, onEdit: () -> Unit, onDelete: () -> Unit) {
    val ctx = LocalContext.current; val db = AppStore.db; val name = h.name(db.lang); val scope = rememberCoroutineScope()
    val copy = HabitLinks.libraryHabitOf(db, h.id)
    // 5.8 (Deel A): net toegevoegd via de zoekbalk → 1,2 s een zacht blauwe achtergrond
    val pal = LocalPal.current
    // 22 dec (wens van Techpainter): geen kort oplichten meer van een net toegevoegde habit (dat gaf een sprong in helderheid)
    // 5.12 (gelijk aan web, versie 25): geen dagknoppen en geen bewerken in Inspiratie (bewerken alleen in Habits); de tijd klein achter de naam
    // 22 dec (Techpainter: bij 100 % transparantie bleven deze wit): doorzichtig mee met de andere kaarten (gelijk aan web --insp-card)
    val ca = LocalCardA.current
    val insp = (if (pal.dark) Color(0xFF2E333A) else Color(0xFFEDE5D6)).let { if (ca < 1f) it.copy(alpha = ca * .82f) else it }
    // 22 dec (wens van Techpainter, ook op web): habits bij personen zijn weer te bewerken (naar rechts vegen)
    HabitRow(h, modifier, dragHandle, bg = insp, showPlan = false, onEdit = onEdit, onDelete = onDelete, deleteLabel = tr("delete_0", name),
        subline = null, titleTime = h.times.joinToString(", ").ifEmpty { null }, nameSp = PERSON_HABIT_SP) {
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
 * 5.13 (gelijk aan web, 19 dec, versie 25): knop "naar je Habits" bij een habit van een persoon: een boekenplank (lijntekening) met rechtsonder een rond
 * groen plusje, zonder rondje erachter. Tik: het rondje springt even op en er wordt een vinkje in geschreven. Staat hij al in Habits, dan staat er het
 * vinkje (alleen een teken). Met "animaties uit" meteen de eindstand.
 */
@Composable fun LibraryToggle(inLibrary: Boolean, addLabel: String, presentLabel: String, onAdd: () -> Unit) {
    val p = LocalPal.current; val reduce = rememberReducedMotion()
    val badge = remember { androidx.compose.animation.core.Animatable(1f) }
    val write = remember { androidx.compose.animation.core.Animatable(if (inLibrary) 1f else 0f) }
    val rays = remember { androidx.compose.animation.core.Animatable(1f) }      // 30 dec: groene streepjes, net als bij afvinken in Dag
    var was by remember { mutableStateOf(inLibrary) }
    LaunchedEffect(inLibrary) {
        if (inLibrary && !was && !reduce) {
            launch { badge.animateTo(1f, androidx.compose.animation.core.keyframes { durationMillis = LIB_ANIM_MS; 1.35f at (LIB_ANIM_MS * .35f).toInt(); .94f at (LIB_ANIM_MS * .7f).toInt() }) }
            launch { rays.snapTo(0f); rays.animateTo(1f, androidx.compose.animation.core.tween(900, easing = androidx.compose.animation.core.LinearOutSlowInEasing)) }      // 30 dec (Techpainter): langer
            write.snapTo(0f); kotlinx.coroutines.delay(120); write.animateTo(1f, androidx.compose.animation.core.tween(520, easing = androidx.compose.animation.core.CubicBezierEasing(.45f, 0f, .25f, 1f)))
        } else write.snapTo(if (inLibrary) 1f else 0f)
        was = inLibrary
    }
    val plan = if (p.dark) Color(0xFF4FAE6E) else Color(0xFF2F7D47)
    val gap = if (p.dark) Color(0xFF2E333A) else Color(0xFFEDE5D6)          // de achtergrond van de habitregel bij een persoon
    Box(Modifier.size(48.dp).then(if (inLibrary) Modifier.semantics { contentDescription = presentLabel }
        else Modifier.clip(androidx.compose.foundation.shape.CircleShape).clickable(role = androidx.compose.ui.semantics.Role.Button, onClick = onAdd).semantics { contentDescription = addLabel })
        .testTag(if (inLibrary) "boek-vinkje" else "boek-plus"), contentAlignment = Alignment.Center) {
        androidx.compose.foundation.Canvas(Modifier.size(30.dp).offset(2.dp, 2.dp).testTag("boek-anim")) {
            val u = size.minDimension / 24f
            fun o(x: Float, y: Float) = androidx.compose.ui.geometry.Offset((x - .9f) * u, (y - 1.05f) * u)
            val st = androidx.compose.ui.graphics.drawscope.Stroke(1.7f * u, cap = androidx.compose.ui.graphics.StrokeCap.Round, join = androidx.compose.ui.graphics.StrokeJoin.Round)
            fun line(vararg pts: Pair<Float, Float>) {
                val path = androidx.compose.ui.graphics.Path().apply { moveTo(o(pts[0].first, pts[0].second).x, o(pts[0].first, pts[0].second).y); for (k in 1 until pts.size) { val q = o(pts[k].first, pts[k].second); lineTo(q.x, q.y) } }
                drawPath(path, p.ink, style = st)
            }
            // twee boeken rechtop, één scheef, op een plankje
            line(3.4f to 4.8f, 3.4f to 18.2f); line(6.8f to 4.8f, 6.8f to 18.2f); line(3.4f to 4.8f, 6.8f to 4.8f)
            line(8.6f to 6.2f, 8.6f to 18.2f); line(11.6f to 6.2f, 11.6f to 18.2f); line(8.6f to 6.2f, 11.6f to 6.2f)
            line(13f to 7.4f, 16.1f to 6.5f, 18.4f to 14.5f); line(1.8f to 19.4f, 16.4f to 19.4f)
            val c = o(17.6f, 17.6f)
            // 30 dec (wens van Techpainter): bij het toevoegen groene streepjes rond het rondje, net als bij afvinken in Dag
            val rs = rays.value
            if (rs < 1f) for (k in 0 until 8) {
                val ang = Math.toRadians(k * 45.0 + 22.5); val r1 = 6.3f * u * 1.25f * (1.1f + .9f * rs); val r2 = r1 + 6.dp.toPx() * (1 - rs)
                drawLine(plan.copy(alpha = 1 - rs), c + androidx.compose.ui.geometry.Offset((kotlin.math.cos(ang) * r1).toFloat(), (kotlin.math.sin(ang) * r1).toFloat()),
                    c + androidx.compose.ui.geometry.Offset((kotlin.math.cos(ang) * r2).toFloat(), (kotlin.math.sin(ang) * r2).toFloat()), 2.dp.toPx(), androidx.compose.ui.graphics.StrokeCap.Round)
            }
            // 22 dec (wens van Techpainter): het plusje en vinkje iets groter
            scale(1.25f, pivot = c) {
            drawCircle(gap, 6.3f * u, c)
            drawCircle(plan, 5.4f * u * badge.value, c)
            val mark = androidx.compose.ui.graphics.drawscope.Stroke(2f * u, cap = androidx.compose.ui.graphics.StrokeCap.Round, join = androidx.compose.ui.graphics.StrokeJoin.Round)
            if (!inLibrary) {
                drawLine(Color.White, o(14.9f, 17.6f), o(20.3f, 17.6f), 2f * u, androidx.compose.ui.graphics.StrokeCap.Round)
                drawLine(Color.White, o(17.6f, 14.9f), o(17.6f, 20.3f), 2f * u, androidx.compose.ui.graphics.StrokeCap.Round)
            } else {
                // het vinkje wordt geschreven: eerst het korte stuk, dan het lange
                val a = o(15f, 17.8f); val b = o(16.9f, 19.7f); val e = o(20.4f, 16f)
                val l1 = (b - a).getDistance(); val l2 = (e - b).getDistance(); var left = write.value * (l1 + l2)
                val path = androidx.compose.ui.graphics.Path().apply {
                    moveTo(a.x, a.y)
                    val f1 = minOf(1f, left / l1); lineTo(a.x + (b.x - a.x) * f1, a.y + (b.y - a.y) * f1); left -= l1
                    if (left > 0f) { val f2 = minOf(1f, left / l2); lineTo(b.x + (e.x - b.x) * f2, b.y + (e.y - b.y) * f2) }
                }
                drawPath(path, Color.White, style = mark)
            }
            }
        }
    }
}
/** Duur van de animatie plus → vinkje bij toevoegen aan Habits. */
const val LIB_ANIM_MS = 640

/** Zoekt in naam en omschrijving, zonder op hoofdletters of accenten te letten. */
fun personMatches(pr: Person, q: String, lang: String): Boolean {
    fun norm(s: String) = java.text.Normalizer.normalize(s, java.text.Normalizer.Form.NFD).replace(Regex("\\p{M}+"), "").lowercase()
    val n = norm(q.trim()); if (n.isEmpty()) return true
    return norm(pr.name(lang)).contains(n) || norm(pr.about(lang)).contains(n)
}

/** Zoekbalk in de kopregel: zelfde stijl als het zoekveld in Habits. */
/**
 * 5.13 (gelijk aan web SearchAddBar, 19-21 dec): zoek- en toevoegveld voor personen. Typen filtert de kaarten en opent een lijst met hoogstens 3 treffers
 * uit je eigen personen en de ingebouwde lijst. Een tik op een treffer die je al hebt, springt naar die persoon; een tik op een rolmodel dat je nog
 * niet hebt (ook op de naam), voegt hem toe en springt erheen. De stippelrij voegt de getypte naam toe. De eerste keer staat er een kleine uitleg over plakken.
 */
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable private fun PeopleSearch(query: String, multi: Boolean, onFocus: (Boolean) -> Unit, onImport: () -> Unit, modifier: Modifier = Modifier,
                                     trailing: @Composable RowScope.() -> Unit = {}, onAdded: (Person) -> Unit, onJump: (String) -> Unit, onQuery: (String) -> Unit) {
    val p = LocalPal.current; val db = AppStore.db; val ctx = LocalContext.current
    val keyboard = androidx.compose.ui.platform.LocalSoftwareKeyboardController.current; val focusManager = androidx.compose.ui.platform.LocalFocusManager.current
    val label = tr("search_or_add_people"); val reduced = rememberReducedMotion()
    var focused by remember { mutableStateOf(false) }
    var list by remember { mutableStateOf<List<RoleModel>>(emptyList()) }
    // 22 dec (wens van Techpainter): de lijst met rolmodellen alvast op de achtergrond laden, zodat het zoekveld bij de eerste tik even soepel
    // omhoog schuift als in Habits (eerst laden tijdens het schuiven gaf een hapering)
    LaunchedEffect(Unit) { kotlinx.coroutines.delay(400); if (list.isEmpty()) list = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) { RoleModels.list } }
    LaunchedEffect(focused || query.isNotBlank()) { if ((focused || query.isNotBlank()) && list.isEmpty()) list = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) { RoleModels.list } }
    val q = if (multi) "" else query.trim()
    // 22 dec (Techpainter: zoeken was traag): de eigen personen één keer per wijziging, het doorzoeken van alle rolmodellen op de achtergrond
    val own = remember(AppStore.version, db.lang) { db.persons.map { RoleModels.Own(it.id, it.name(db.lang), it.about(db.lang)) } }
    val sync = android.os.Build.FINGERPRINT == "robolectric"
    var res by remember { mutableStateOf(RoleModels.Result(emptyList(), false)) }
    if (sync) res = RoleModels.hits(list, own, q, db.lang, 3)
    else LaunchedEffect(list, own, q) { val lang = db.lang; res = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) { RoleModels.hits(list, own, q, lang, 3) } }
    val open = focused && q.isNotEmpty()
    val hintKey = "search-hint-rolmodel-zoekveld"
    val hintOn = remember { !DeviceHints.seen(ctx, hintKey) }
    var hintShown by remember { mutableStateOf(false) }
    val shown = open || (focused && q.isEmpty() && !multi && hintOn)
    LaunchedEffect(shown) { if (shown && hintOn) hintShown = true else if (!shown && hintShown) DeviceHints.done(ctx, hintKey) }
    androidx.activity.compose.BackHandler(enabled = open) { focusManager.clearFocus() }
    fun add(h: RoleHit) {
        if (h.inList) { focusManager.clearFocus(); onJump(h.id); return }
        val m = h.model ?: return
        val pr = AppStore.dbRaw.addRoleModel(m.n, RoleModels.roleLine(m, AppStore.dbRaw.lang)) ?: return
        Ui.commit(ctx); onQuery(""); focusManager.clearFocus(); onAdded(pr)
    }
    fun create() {
        val pr = AppStore.dbRaw.addRoleModel(PersonSearch.capitalizeFirst(q), "") ?: return
        Ui.commit(ctx); onQuery(""); focusManager.clearFocus(); onAdded(pr)
    }
    Column(modifier) {
        Row(Modifier.fillMaxWidth().stickyRow(), verticalAlignment = Alignment.Top) {
        // 5.10: bevat de tekst een regeleinde (geplakt), dan groeit het veld (tot 6 regels), geldt de limiet van 60 niet en importeert Enter
        // 30 dec (Techpainter): het zoekveld is bijna dekkend: tekst en icoontjes erin houden de kleuren van het thema, ook op een donkere foto
        androidx.compose.runtime.CompositionLocalProvider(LocalPal provides themeText()) {
        OutlinedTextField(query, { onQuery(if (it.trim().contains('\n')) it.take(ImportFlow.MAX_CHARS) else it.take(60)) },
            Modifier.weight(1f).scrollToTopOnFocus().onFocusChanged { focused = it.isFocused; onFocus(it.isFocused) }.testTag("personen-zoekveld"), singleLine = false, maxLines = 6,
            placeholder = { FitText(label, 14f, 11.5f, LocalPal.current.muted) },
            leadingIcon = { SvgPaths(SEARCH_ICON, 20.dp, LocalPal.current.muted) },
            trailingIcon = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                        // 30 dec (wens van Techpainter): het kruisje wist de tekst en sluit het zoeken meteen (geen toetsenbord, geen treffers)
                        val fm = androidx.compose.ui.platform.LocalFocusManager.current; val kb = androidx.compose.ui.platform.LocalSoftwareKeyboardController.current
                    if (query.isNotEmpty()) Box(Modifier.size(40.dp).clip(androidx.compose.foundation.shape.CircleShape).clickable(role = androidx.compose.ui.semantics.Role.Button) { onQuery(""); fm.clearFocus(force = true); kb?.hide() }
                        .semantics { contentDescription = tr("clear_search") }, contentAlignment = Alignment.Center) { Text("✕", color = LocalPal.current.muted, fontSize = 15.sp) }
                    // 5.13 (gelijk aan web): de microfoon alleen zolang het veld focus heeft of er tekst in staat
                    SpeechMic(query, 60, label) { onQuery(it) }          // 22 dec (wens van Techpainter): de microfoon staat er altijd
                }
            },
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words, autoCorrectEnabled = false, imeAction = androidx.compose.ui.text.input.ImeAction.Done),
            keyboardActions = androidx.compose.foundation.text.KeyboardActions(onDone = {
                if (multi) { onImport(); return@KeyboardActions }
                if (q.isEmpty()) { keyboard?.hide(); return@KeyboardActions }
                // 22 dec (Techpainter): staat de gezochte persoon er al, dan brengt Enter je naar die persoon (net onder de zoekbalk)
                val own = res.hits.firstOrNull { it.inList && PersonSearch.norm(it.name) == PersonSearch.norm(q) } ?: res.hits.firstOrNull { it.inList }.takeIf { res.hits.none { h -> !h.inList } }
                val first = res.hits.firstOrNull { !it.inList }
                if (own != null) add(own) else if (first != null) add(first) else if (!res.exact) create() else keyboard?.hide()
            }), shape = RoundedCornerShape(SEARCH_R), colors = searchFieldColors(p))
        }
            Row(Modifier.height(56.dp), verticalAlignment = Alignment.CenterVertically) { trailing() }
        }
        androidx.compose.animation.AnimatedVisibility(shown,
            enter = if (reduced) androidx.compose.animation.fadeIn(androidx.compose.animation.core.tween(100)) else androidx.compose.animation.expandVertically(androidx.compose.animation.core.tween(280, easing = PanelEasing), expandFrom = Alignment.Top) + androidx.compose.animation.fadeIn(androidx.compose.animation.core.tween(280)),
            exit = if (reduced) androidx.compose.animation.fadeOut(androidx.compose.animation.core.tween(100)) else androidx.compose.animation.shrinkVertically(androidx.compose.animation.core.tween(280, easing = PanelEasing), shrinkTowards = Alignment.Top) + androidx.compose.animation.fadeOut(androidx.compose.animation.core.tween(180))) {
            Column(Modifier.fillMaxWidth().padding(top = 14.dp).clip(RoundedCornerShape(12.dp)).background(resultsBg(p)).border(1.dp, p.line, RoundedCornerShape(12.dp))
                .padding(4.dp).semantics { contentDescription = label }.testTag("rolmodel-treffers")) {
                if (hintOn && hintShown) Text(tr("paste_hint_people"), color = p.muted, fontSize = 11.5.sp, lineHeight = 16.sp,
                    modifier = Modifier.padding(start = 10.dp, end = 10.dp, top = 6.dp, bottom = 4.dp).testTag("zoek-uitleg"))
                if (open) {
                    val anyAvatar = res.hits.any { Avatars.fileFor(it.name) != null }
                    res.hits.forEach { h -> key(h.id) {
                        // de hele regel is de knop: al in je lijst = naar die persoon, anders toevoegen
                        Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).clip(RoundedCornerShape(10.dp)).clickable(role = Role.Button) { add(h) }
                            .semantics(mergeDescendants = true) { if (h.inList) stateDescription = tr("already_in_list") }
                            .padding(start = 10.dp, top = 4.dp, bottom = 4.dp, end = 4.dp).testTag("rolmodel-${h.id}"), verticalAlignment = Alignment.CenterVertically) {
                            if (anyAvatar) Box(Modifier.size(36.dp), contentAlignment = Alignment.Center) { AvatarImage(h.name, 36.dp) }
                            Column(Modifier.weight(1f).padding(start = if (anyAvatar) 10.dp else 0.dp)) {
                                val r = PersonSearch.matchRange(h.name, q)
                                Text(buildAnnotatedString {
                                    if (r == null) append(h.name) else {
                                        append(h.name.substring(0, r.first)); withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { append(h.name.substring(r.first, r.last + 1)) }; append(h.name.substring(r.last + 1))
                                    }
                                }, color = p.ink, fontSize = 16.sp, lineHeight = 22.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                if (h.sub.isNotEmpty()) Muted(h.sub, 13.sp)
                            }
                            if (h.inList) Row(Modifier.widthIn(max = 140.dp).heightIn(min = 44.dp).padding(end = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                                Text(tr("in_list"), color = p.muted, fontSize = 11.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                                Text("✓", color = p.acc, fontSize = 15.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(start = 4.dp))
                            } else Box(Modifier.size(48.dp).clip(CircleShape).clickable(role = Role.Button) { add(h) }
                                .semantics { contentDescription = tr("add_role_model_0", h.name) }.testTag("rolmodel-plus-${h.id}"), contentAlignment = Alignment.Center) {
                                Text("+", color = p.acc, fontSize = 24.sp, fontWeight = FontWeight.SemiBold)
                            }
                        }
                    } }
                    if (!res.exact) AddRow(tr("add_role_model_0", q), "rolmodel-toevoegen-rij") { create() }
                }
            }
        }
    }
}

/** 5.13 (gelijk aan web): naar een persoon springen (uit de zoeklijst): openklappen, in beeld schuiven en kort iets groter. */
object PersonJump {
    var id by mutableStateOf<String?>(null)
    /** 22 dec: de persoon waar nu naartoe gesprongen wordt (dan schuift het openen er niet doorheen) */
    var busy: String? = null
    var n by mutableIntStateOf(0)
    fun to(personId: String) { id = personId; n++ }
}

/**
 * 5.13 (gelijk aan web FamousBgRow/OwnBgRow): de beelden van de persoon. Een tik toont dat beeld nu (10 minuten), een tweede tik op het huidige
 * zet het vast tot middernacht (speldje); nog een tik maakt het los.
 */
@Composable private fun DayBgRow(person: Person) {
    val p = LocalPal.current; val ctx = LocalContext.current
    val minute = rememberMinute(); Backdrop.version; Backdrop.load(ctx)
    val row = remember(person.id, Backdrop.version) { Backdrop.rowFor(ctx, person) }
    if (row.isEmpty()) return
    val key = person.key ?: person.id
    val chosen = Backdrop.chosenIndex(Backdrop.choice, key, row.size)
    val now = if (chosen >= 0) chosen else Backdrop.rotationAt(minute, row.size)
    val pinned = Backdrop.isPinned(Backdrop.choice, key, row.size)
    // 22 dec (gelijk aan web .daybg-grid): hoogstens 320 breed, vakjes 9:16 met een dun lijntje; het huidige beeld met een groene ring en "nu" vet
    // 22 dec (wens van Techpainter, gelijk aan web): altijd vier kolommen, ook bij één of twee beelden (een enkel beeld wordt dus niet ineens groot)
    // 22 dec (wens van Techpainter): de vier vakjes over de hele breedte van de kaart, met ruimte aan de randen
    BoxWithConstraints(Modifier.padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 10.dp).fillMaxWidth()) {
    val tileW = (maxWidth - 36.dp) / 4
    Row(Modifier.fillMaxWidth().testTag("dagdeel-achtergronden"), horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally)) {
        row.forEachIndexed { i, path ->
            Column(Modifier.width(tileW), horizontalAlignment = Alignment.CenterHorizontally) {
                Box(Modifier.fillMaxWidth().aspectRatio(9f / 16f).clip(RoundedCornerShape(8.dp))
                    .border(if (i == now) 2.dp else 1.dp, if (i == now) p.sage else p.line, RoundedCornerShape(8.dp))
                    .clickable(role = Role.Button) { Backdrop.tap(ctx, key, i, now, row.size) }
                    .semantics { contentDescription = tr(if (i != now) "choose_background_0" else if (pinned) "unpin_background_0" else "pin_background_0", i + 1); selected = i == now }
                    .testTag(if (i == now) "achtergrond-nu" else "achtergrond-${i + 1}")) { PhotoThumb(path, false, 200.dp, Modifier.fillMaxSize()) }
                Row(Modifier.heightIn(min = 18.dp).padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (i == now && pinned) { SvgPaths(listOf("M9 3h6", "M10 3v6l-3 4h10l-3-4V3", "M12 13v8"), 12.dp, p.ink); Text(tr("background_pinned"), color = p.ink, fontSize = 11.sp, modifier = Modifier.padding(start = 2.dp)) }
                    else if (i == now) Text(tr("daypart_now"), color = p.ink, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
    }
}

/** Wat je in Persoon bewerken kiest; pas bij Bevestigen bewaard (gelijk aan web). */
class PersonPhotoEdit {
    var avatar by mutableStateOf<android.graphics.Bitmap?>(null); var avatarGone by mutableStateOf(false)
    val bg = mutableStateMapOf<Int, android.graphics.Bitmap?>()                 // null = weg
    /** 30 dec: bij een bekend persoon: meegeleverde foto in dit vakje weggehaald (true) of teruggezet (false) */
    val hidden = mutableStateMapOf<Int, Boolean>()
    fun apply(ctx: android.content.Context, id: String, key: String?) {
        avatar?.let { OwnAvatars.save(ctx, id, it); AppStore.dbRaw.setPersonIconFirst(id, false) } ?: run { if (avatarGone) OwnAvatars.remove(ctx, id) }
        for ((k, b) in bg) if (b == null) Backdrop.removeOwn(ctx, id, k) else Backdrop.saveOwn(ctx, id, k, b)
        if (key != null) for ((k, h) in hidden) Backdrop.setHidden(ctx, key, k, h)
    }
}

/** Avatar (foto, rond) en Achtergrond (vier foto's, met een v-tje) in Persoon bewerken. */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable private fun PersonPhotoRows(person: Person, edit: PersonPhotoEdit) {
    val p = LocalPal.current; val ctx = LocalContext.current; val db = AppStore.db; val name = person.name(db.lang)
    var crop by remember { mutableStateOf<Pair<android.graphics.Bitmap, Int>?>(null) }      // foto en doel (-1 = avatar, 0..3 = vakje)
    var target by remember { mutableIntStateOf(-1) }
    val pick = rememberPhotoPicker { crop = it to target }
    // 22 dec (wens van Techpainter): avatar en achtergrond samen in één inklapbaar vak, standaard dicht; daarin staat de achtergrond meteen open
    var fold by remember { mutableStateOf(false) }
    Row(Modifier.fillMaxWidth().padding(top = 8.dp).heightIn(min = 44.dp).clip(RoundedCornerShape(10.dp)).clickable(role = Role.Button) { fold = !fold }
        .semantics { stateDescription = if (fold) tr("expanded") else tr("collapsed") }.testTag("avatar-achtergrond-uitklap"), verticalAlignment = Alignment.CenterVertically) {
        // 30 dec (wens van Techpainter): een klein fotolijstje links, zodat je ziet dat hier foto's zitten
        Box(Modifier.padding(end = 8.dp).testTag("fotolijst-icoon")) { SvgPaths(listOf("M4 5h16v14H4z", "M4 16l5-5 4 4 3-3 4 4", "M15.5 9.5h.01"), 20.dp, p.ink, 1.8f) }
        // 22 dec (wens van Techpainter): het v-tje direct naast de tekst
        Text(tr("person_avatar_bg_fold"), color = p.ink, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
        val rot by androidx.compose.animation.core.animateFloatAsState(if (fold) 180f else 0f, label = "avbgfold")
        Box(Modifier.padding(start = 6.dp).size(20.dp).graphicsLayer { rotationZ = rot }) { SvgPaths(listOf("M6 9l6 6 6-6"), 18.dp, p.ink, 2f) }
        Spacer(Modifier.weight(1f))
    }
    Expand(fold) { Column(Modifier.fillMaxWidth()) {
    // avatar
    val hasAv = !edit.avatarGone && (edit.avatar != null || OwnAvatars.has(ctx, person.id))
    Row(Modifier.fillMaxWidth().padding(top = 10.dp).testTag("avatar-rij"), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(48.dp).clip(CircleShape).background(p.chipBg).clickable(role = Role.Button) { target = -1; pick() }
            .semantics { contentDescription = tr("person_avatar_thumb_description_0", name) }, contentAlignment = Alignment.Center) {
            val b = edit.avatar
            if (b != null) androidx.compose.foundation.Image(b.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = androidx.compose.ui.layout.ContentScale.Crop)
            else if (hasAv) PhotoThumb(OwnAvatars.path(ctx, person.id), true, 48.dp)
            else if (!edit.avatarGone || Avatars.fileFor(name) != null) AvatarImage(name, 48.dp)       // bij een bekend persoon de aangeleverde avatar
        }
        Column(Modifier.weight(1f).padding(start = 10.dp)) {
            Text(tr("person_avatar_row"), color = p.ink, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
            Muted(if (hasAv) tr("person_background_status_own") else tr("person_avatar_hint"), 12.sp)
        }
        Btn(tr(if (hasAv) "person_background_change" else "person_background_pick"), modifier = Modifier.testTag("avatar-kies")) { target = -1; pick() }
        if (hasAv) Btn(tr("person_background_delete"), modifier = Modifier.padding(start = 6.dp).testTag("avatar-weg")) { edit.avatar = null; edit.avatarGone = true }
    }
    // achtergrond: in het vak meteen open
    Text(tr("person_background_row"), color = p.ink, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 12.dp, bottom = 4.dp))
    Column(Modifier.fillMaxWidth().testTag("achtergrond-rij")) {
        Muted(tr("bg_hint_person"), 12.sp, Modifier.padding(bottom = 6.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            // 30 dec (Techpainter): het beeld dat nu als achtergrond staat (als je vandaag als deze persoon leeft) met een groene rand en "nu"
            val minute = rememberMinute()
            val nowPath = remember(minute, Backdrop.version, AppStore.version) { Backdrop.current(ctx, minute) }
            val live = db.overridePerson(today())?.id == person.id
            for (k in 0..3) {
                val label = tr("photo_0", k + 1)
                val pending = edit.bg.containsKey(k); val b = edit.bg[k]
                val ownNow = if (pending) b != null else Backdrop.hasOwn(ctx, person.id, k)
                val fam = Backdrop.famousAt(person, k)
                val famShown = fam != null && !ownNow && !(edit.hidden[k] ?: Backdrop.isHidden(ctx, person.key!!, k))
                val has = ownNow || famShown
                val path = if (b != null) null else if (ownNow) Backdrop.ownFile(ctx, person.id, k).path else if (famShown) fam else null
                val isNow = live && path != null && path == nowPath && edit.bg.isEmpty() && edit.hidden.isEmpty()
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(Modifier.fillMaxWidth().aspectRatio(1080f / 2400f).clip(RoundedCornerShape(8.dp)).background(p.chipBg)
                        .border(if (isNow) 2.dp else 0.dp, if (isNow) p.sage else Color.Transparent, RoundedCornerShape(8.dp))
                        .clickable(role = Role.Button) { target = k; pick() }
                        .semantics { contentDescription = tr(if (has) "bg_slot_edit_0" else "bg_slot_pick_0", label) }.testTag("achtergrond-vak-$k"), contentAlignment = Alignment.Center) {
                        if (b != null) androidx.compose.foundation.Image(b.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = androidx.compose.ui.layout.ContentScale.Crop)
                        else if (path != null) PhotoThumb(path, false, 200.dp, Modifier.fillMaxSize())
                        else Text("+", color = p.muted, fontSize = 22.sp)
                    }
                    if (isNow) Text(tr("daypart_now"), color = p.ink, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 2.dp))
                    else Text(label, color = p.muted, fontSize = 12.sp, modifier = Modifier.padding(top = 2.dp))
                    if (has) Text(tr("bg_slot_remove"), color = p.remove, fontSize = 12.sp, modifier = Modifier.clickable(role = Role.Button) {
                            if (ownNow) edit.bg[k] = null
                            if (fam != null) edit.hidden[k] = true            // weg is weg: ook de meegeleverde foto komt niet terug in dit vakje
                        }
                        .semantics { contentDescription = tr("bg_slot_remove_0", label) }.padding(4.dp).testTag("achtergrond-weg-$k"))
                }
            }
        }
        // één foto voor alle vier, of alles weg (gelijk aan web)
        fun ownAt(k: Int) = if (edit.bg.containsKey(k)) edit.bg[k] != null else Backdrop.hasOwn(ctx, person.id, k)
        fun famHidden(k: Int) = edit.hidden[k] ?: (person.key?.let { Backdrop.isHidden(ctx, it, k) } ?: false)
        val anyBg = (0..3).any { k -> ownAt(k) || (Backdrop.famousAt(person, k) != null && !famHidden(k)) }
        // 30 dec: bij een bekend persoon de meegeleverde foto's terugzetten (eigen foto's in die vakjes gaan dan weg)
        val canRestore = (0..3).any { k -> Backdrop.famousAt(person, k) != null && (famHidden(k) || ownAt(k)) }
        // 22 dec (wens van Techpainter): compacte knoppen op één regel; past het niet naast elkaar, dan onder elkaar
        // 30 dec (wens van Techpainter): de knoppen onder elkaar, allemaal even breed, de tekst in het midden
        Column(Modifier.fillMaxWidth().padding(top = 6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Btn(tr("bg_one_for_all"), small = true, modifier = Modifier.fillMaxWidth().testTag("achtergrond-alle")) { target = 4; pick() }
            if (anyBg) Btn(tr("bg_remove_all"), small = true, modifier = Modifier.fillMaxWidth().testTag("achtergrond-alles-weg")) {
                for (k in 0..3) { edit.bg[k] = null; if (Backdrop.famousAt(person, k) != null) edit.hidden[k] = true } }
            if (canRestore) Btn(tr("bg_restore_famous"), small = true, modifier = Modifier.fillMaxWidth().testTag("achtergrond-terug")) {
                for (k in 0..3) if (Backdrop.famousAt(person, k) != null) { edit.bg[k] = null; edit.hidden[k] = false } }
        }
    }
    } }
    crop?.let { (b, t) ->
        val title = if (t < 0) tr("person_avatar_crop_title") else if (t == 4) tr("bg_one_for_all") else tr("bg_slot_edit_0", tr("photo_0", t + 1))
        DisposableEffect(b) {
            Ui.overlay = { CropLayer(b, if (t < 0) 1f else 1080f / 2400f, t < 0, if (t < 0) 512 else 1080, title, onCancel = { crop = null; Ui.overlay = null }) { out ->
                if (t < 0) { edit.avatar = out; edit.avatarGone = false } else if (t == 4) { for (k in 0..3) edit.bg[k] = out } else edit.bg[t] = out
                crop = null; Ui.overlay = null } }
            onDispose { }
        }
    }
}

/**
 * 22 dec (wens van Techpainter): een tik op de avatar van een persoon opent dit venster met twee tabs. Avatar: de huidige avatar groot, "Foto toevoegen"
 * met een klein tekstje ernaast (rond bijsnijden), en "Gebruik deze avatar" als er al een is; Emoji: de emoji-kiezer. Wat je het laatst kiest, staat
 * op de kaart en in Dag. Wordt meteen bewaard.
 */
/** Knopkleur van het web (--acc-btn), voor de tabs en "Gebruik deze avatar". */
val AV_BTN = Color(0xFF55738A)

@Composable fun PersonAvatarSheet(person: Person, onDismiss: () -> Unit) {
    val p = LocalPal.current; val ctx = LocalContext.current; val db = AppStore.db; val name = person.name(db.lang)
    var tab by remember { mutableIntStateOf(if (person.iconFirst && person.emoji().isNotEmpty()) 1 else 0) }
    var crop by remember { mutableStateOf<android.graphics.Bitmap?>(null) }
    val pick = rememberPhotoPicker { crop = it }
    OwnAvatars.version
    // tijdens het bijsnijden staat het venster even weg (het bijsnijden ligt over de app)
    if (crop == null) androidx.compose.ui.window.Dialog(onDismissRequest = onDismiss, properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        Column(Modifier.fillMaxSize().background(p.bg).systemBarsPadding().padding(horizontal = 12.dp).padding(top = 8.dp, bottom = 8.dp).testTag("avatar-venster")) {
            // 22 dec (ontwerp van Techpainter, gelijk aan web): kruisje links van de titel, een lijn, tabs met de gekozen tab in de knopkleur
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(48.dp).clip(CircleShape).clickable(role = Role.Button, onClick = onDismiss)
                    .semantics { contentDescription = tr("close") }, contentAlignment = Alignment.Center) { Text("✕", color = p.ink, fontSize = 20.sp) }
                Text(tr("avatar_sheet_title"), color = p.ink, fontSize = 19.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f).padding(start = 4.dp))
                if (tab == 1 && person.emoji().isNotEmpty()) Btn(tr("no_icon")) { db.setPersonEmoji(person.id, null); Ui.commit(ctx); onDismiss() }
            }
            Box(Modifier.fillMaxWidth().padding(top = 8.dp).height(1.dp).background(p.line))
            Row(Modifier.fillMaxWidth().padding(top = 12.dp).clip(RoundedCornerShape(14.dp)).background(p.dateBg).padding(4.dp).semantics { contentDescription = tr("avatar_or_icon") },
                horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                @Composable fun seg(i: Int, label: String, tag: String) = Box(Modifier.weight(1f).heightIn(min = 44.dp).clip(RoundedCornerShape(11.dp)).background(if (tab == i) AV_BTN else Color.Transparent)
                    .clickable(role = Role.Tab) { tab = i }.semantics { selected = tab == i }.testTag(tag), contentAlignment = Alignment.Center) {
                    Text(label, color = if (tab == i) Color.White else p.ink, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                }
                seg(0, tr("seg_avatar"), "tab-avatar"); seg(1, tr("seg_emoji"), "tab-emoji")
            }
            if (tab == 0) Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(top = 20.dp, bottom = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                val own = OwnAvatars.has(ctx, person.id); val builtIn = Avatars.fileFor(name) != null
                // groot voorbeeld met de binnenschaduw (wens van Techpainter: geen witte rand)
                Box(Modifier.size(140.dp).clip(CircleShape).innerShadowCircle(p.dark).testTag("avatar-voorbeeld"), contentAlignment = Alignment.Center) {
                    if (own) PhotoThumb(OwnAvatars.path(ctx, person.id), true, 140.dp) else if (builtIn) AvatarImage(name, 140.dp)
                    else Box(Modifier.fillMaxSize().background(p.chipBg), contentAlignment = Alignment.Center) { Text(initialsOf(name), color = p.muted, fontSize = 40.sp, fontWeight = FontWeight.Bold) }
                }
                Muted(tr("avatar_preview"), 13.sp, Modifier.padding(top = 10.dp))
                if (own) Box(Modifier.heightIn(min = 36.dp).clip(RoundedCornerShape(8.dp)).clickable(role = Role.Button) { OwnAvatars.remove(ctx, person.id); Ui.commit(ctx) }
                    .padding(horizontal = 10.dp).testTag("avatar-foto-weg"), contentAlignment = Alignment.Center) {
                    Text(tr("avatar_remove_photo"), color = p.acc, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                }
                // brede uploadkaart
                Column(Modifier.fillMaxWidth().padding(top = 18.dp).clip(RoundedCornerShape(12.dp)).background(p.surface).border(1.dp, p.line, RoundedCornerShape(12.dp))
                    .clickable(role = Role.Button) { pick() }.padding(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 12.dp).testTag("avatar-foto"),
                    horizontalAlignment = Alignment.CenterHorizontally) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        UploadIcon(20.dp, p.acc)
                        Text(tr("avatar_upload"), color = p.ink, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(start = 10.dp))
                    }
                    Muted(tr("avatar_upload_hint"), 12.5.sp, Modifier.padding(top = 6.dp))
                }
                if (own || builtIn) Box(Modifier.fillMaxWidth().padding(top = 10.dp).heightIn(min = 50.dp).clip(RoundedCornerShape(12.dp)).background(AV_BTN)
                    .clickable(role = Role.Button) { db.setPersonIconFirst(person.id, false); Ui.commit(ctx); onDismiss() }.testTag("avatar-gebruik"), contentAlignment = Alignment.Center) {
                    Text(tr("avatar_use"), color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
                }
                Text(tr("avatar_switch_hint"), color = p.muted, fontSize = 12.5.sp, textAlign = androidx.compose.ui.text.style.TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(top = 10.dp))
            } else {
                key(p.dark) { androidx.compose.ui.viewinterop.AndroidView(factory = { c -> androidx.emoji2.emojipicker.EmojiPickerView(emojiContext(c, p.dark)).apply { emojiGridColumns = 8
                    setOnEmojiPickedListener { item -> Emoji.single(item.emoji)?.let { db.setPersonEmoji(person.id, it); Ui.commit(ctx); onDismiss() } } } },
                    modifier = Modifier.fillMaxWidth().weight(1f).padding(top = 6.dp)) }
            }
        }
    }
    crop?.let { b ->
        DisposableEffect(b) {
            Ui.overlay = { CropLayer(b, 1f, true, 512, tr("person_avatar_crop_title"), onCancel = { crop = null; Ui.overlay = null }) { out ->
                OwnAvatars.save(ctx, person.id, out); db.setPersonIconFirst(person.id, false); Ui.commit(ctx); crop = null; Ui.overlay = null; onDismiss() } }
            onDispose { }
        }
    }
}

/** 22 dec: uploadicoon (pijl omhoog in een bakje), gelijk aan het web. */
@Composable fun UploadIcon(size: androidx.compose.ui.unit.Dp, color: Color) {
    androidx.compose.foundation.Canvas(Modifier.size(size)) {
        val k = this.size.minDimension / 24f
        val st = androidx.compose.ui.graphics.drawscope.Stroke(2f * k, cap = androidx.compose.ui.graphics.StrokeCap.Round, join = androidx.compose.ui.graphics.StrokeJoin.Round)
        val path = androidx.compose.ui.graphics.Path().apply {
            moveTo(12f * k, 15f * k); lineTo(12f * k, 4f * k)
            moveTo(7f * k, 9f * k); lineTo(12f * k, 4f * k); lineTo(17f * k, 9f * k)
            moveTo(4f * k, 15f * k); lineTo(4f * k, 20f * k); lineTo(20f * k, 20f * k); lineTo(20f * k, 15f * k)
        }
        drawPath(path, color, style = st)
    }
}

/** Theatermaskers (Material-symbool, gevuld; viewBox 0 -960 960 960), gelijk aan web TheaterIcon. */
val THEATER = "M760-660q17 0 28.5-11.5T800-700q0-17-11.5-28.5T760-740q-17 0-28.5 11.5T720-700q0 17 11.5 28.5T760-660Zm-160 0q17 0 28.5-11.5T640-700q0-17-11.5-28.5T600-740q-17 0-28.5 11.5T560-700q0 17 11.5 28.5T600-660Zm-20 136h200q0-35-30.5-55.5T680-600q-39 0-69.5 20.5T580-524ZM280-80q-100 0-170-70T40-320v-280h480v280q0 100-70 170T280-80Zm0-80q66 0 113-47t47-113v-200H120v200q0 66 47 113t113 47Zm400-200q-26 0-51.5-5.5T580-382v-94q22 17 47.5 26.5T680-440q66 0 113-47t47-113v-200H520v140h-80v-220h480v280q0 100-70 170t-170 70Zm-480-20q17 0 28.5-11.5T240-420q0-17-11.5-28.5T200-460q-17 0-28.5 11.5T160-420q0 17 11.5 28.5T200-380Zm160 0q17 0 28.5-11.5T400-420q0-17-11.5-28.5T360-460q-17 0-28.5 11.5T320-420q0 17 11.5 28.5T360-380Zm-80 136q39 0 69.5-20.5T380-320H180q0 35 30.5 55.5T280-244Zm0-96Zm400-280Z"

/** Gevuld icoon uit een pad met viewBox 0 -960 960 960. */
@Composable fun FilledIcon(path: String, size: androidx.compose.ui.unit.Dp, color: Color) {
    val parsed = remember(path) { androidx.compose.ui.graphics.vector.PathParser().parsePathString(path).toPath() }
    androidx.compose.foundation.Canvas(Modifier.size(size)) {
        val k = this.size.minDimension / 960f
        drawContext.transform.scale(k, k, androidx.compose.ui.geometry.Offset.Zero); drawContext.transform.translate(0f, 960f)
        drawPath(parsed, color)
    }
}

/** 5.12 (gelijk aan web .ov-ring::after): zachte groene puls om de avatar zolang je vandaag als deze persoon leeft (alleen in Inspiratie). */
fun Modifier.ovPulse(on: Boolean, p: Pal): Modifier = if (!on) this else composed {
    val t = androidx.compose.animation.core.rememberInfiniteTransition(label = "ov").animateFloat(0f, 1f,
        androidx.compose.animation.core.infiniteRepeatable<Float>(tween(2400, easing = androidx.compose.animation.core.LinearEasing)), label = "ovp")
    val green = if (p.dark) Color(0xFF7FCB95) else p.add
    drawBehind {
        // 22 dec (wens van Techpainter, gelijk aan web): op de rand van de avatar rustig opkomen (eerste 10 %) in plaats van in één beeld, daarna uitfaden; iets dikker (3 naar 1,5)
        val lin = t.value; val k = androidx.compose.animation.core.CubicBezierEasing(.45f, 0f, .35f, 1f).transform(lin)
        val a = when { lin < .10f -> .85f * (lin / .10f); lin < .85f -> .85f * (1f - (lin - .10f) / .75f); else -> 0f }
        val sw = (3f - 1.5f * k) * density
        val r: Float = size.minDimension / 2f * (1f + .25f * k) - sw / 2f        // 22 dec: begint op de rand van de avatar
        drawCircle(green.copy(alpha = a), radius = r, style = androidx.compose.ui.graphics.drawscope.Stroke(sw))
    }
}

/** Vergrootglas (24-raster). */
val SEARCH_ICON = listOf("M10.5 4a6.5 6.5 0 1 0 0 13a6.5 6.5 0 1 0 0-13z", "M15.3 15.3L20 20")

/**
 * 5.10: dropdown onder het zoekveld in Inspiratie, gelijk aan web (RoleModelSearch): hoogstens 5 treffers uit je eigen personen en de
 * ingebouwde lijst (naam of alias, op woordbegin). "+" voegt toe met rol en jaartallen; de stippellijn voegt de getypte naam toe (rol leeg).
 * Een naam die al in je lijst staat wordt nooit een tweede rolmodel ("al in je lijst"). Heeft een persoon een aangeleverde avatar, dan staat die voor de naam.
 */
/**
 * 5.10 (gelijk aan web, rolmodellen 8.2): schakelaar "Leef vandaag als [naam]" in de uitgeklapte kaart, met een korte uitleg. Aan: vandaag het schema
 * van deze persoon in Dag (een andere actieve persoon gaat uit). Zonder habits staat de schakelaar uit, met de reden eronder.
 * Zet je hem uit, dan blijft de persoon bewaard voor de wisselknop in Dag, zodat je er met één tik naar terug kunt.
 */
/**
 * 31 dec (Techpainter): Leef als aan of uit voor [person], gedeeld door de schakelaar en het theatericoon. Allebei met Ongedaan maken
 * (dat zet ook de wisselknop in Dag terug zoals hij was). Zonder habits gaat het niet aan; dan zegt een melding waarom.
 */
fun flipLiveAs(ctx: android.content.Context, person: Person) {
    val d = AppStore.dbRaw; val lastBefore = d.lastPersonId
    if (d.lastPerson()?.id == person.id) {
        val prev = d.endOverride(clearLast = true); Ui.commit(ctx)
        Ui.scope?.launch { if (Ui.toast(tr("ov_toast_off"), tr("undo"))) { AppStore.dbRaw.restoreOverride(prev); AppStore.dbRaw.lastPersonId = lastBefore; Ui.commit(ctx) } }
        return
    }
    if (d.personHabits(person).isEmpty()) { Ui.fb = tr("ov_switch_no_habits_0", person.name(d.lang)); return }
    val prev = d.startOverride(person.id, today()); Ui.commit(ctx)
    Ui.scope?.launch { if (Ui.toast(tr("ov_toast_on_0", person.shortName(d.lang)), tr("undo"))) { AppStore.dbRaw.restoreOverride(prev); AppStore.dbRaw.lastPersonId = lastBefore; Ui.commit(ctx) } }
}

@Composable private fun OvSwitchRow(person: Person) {
    val p = LocalPal.current; val ctx = LocalContext.current; val db = AppStore.db; val now = today()
    val name = person.name(db.lang); val on = db.lastPerson()?.id == person.id;      // 22 dec (gelijk aan web livePerson): Jezelf in Dag laat de schakelaar aan; uitzetten haalt ook de knop in Dag weg
    val canTry = db.personHabits(person).isNotEmpty()
    fun flip() { if (canTry || on) flipLiveAs(ctx, person) }
    val sub = if (!canTry) tr("ov_switch_no_habits_0", name) else if (on) tr("ov_switch_on_0", name) else tr("ov_switch_off_0", name)
    Row(Modifier.fillMaxWidth().heightIn(min = 56.dp)
        .clickable(role = Role.Switch, interactionSource = remember { MutableInteractionSource() }, indication = null) { flip() }
        .semantics(mergeDescendants = true) { stateDescription = if (on) tr("on") else tr("off"); if (!canTry) disabled() }
        // 5.13 (gelijk aan web .ovswitch): een lijn erboven en eronder
        .drawBehind { val w = 2.dp.toPx(); drawRect(p.line, size = androidx.compose.ui.geometry.Size(size.width, w)); drawRect(p.line, androidx.compose.ui.geometry.Offset(0f, size.height - w), androidx.compose.ui.geometry.Size(size.width, w)) }
        .padding(horizontal = 12.dp, vertical = 10.dp).testTag("leef-als"), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f).padding(end = 12.dp)) {
            Text(tr("ov_on_0", name), color = p.ink, fontSize = 15.sp, lineHeight = 20.sp, fontWeight = FontWeight.SemiBold)
            Muted(sub, 12.sp, Modifier.padding(top = 2.dp))
        }
        Box(Modifier.alpha(if (canTry) 1f else .45f)) { MiniSwitch(on) }          // 5.13 (gelijk aan web): de schakelaar van de agenda
    }
}
