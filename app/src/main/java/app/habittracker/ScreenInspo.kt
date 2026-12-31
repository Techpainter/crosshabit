package app.habittracker

import androidx.compose.ui.draw.rotate

import androidx.compose.animation.core.tween

import androidx.compose.animation.core.snap

import androidx.compose.ui.platform.testTag
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.geometry.Offset
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch


/** Sleepstand en zoekstand in Inspiratie. */
object InspoDrag {
    var dragging by mutableStateOf<String?>(null)
    var hover by mutableStateOf<String?>(null)
    val targets = mutableStateMapOf<String, Rect>()
    /** Net aangemaakte map: daar scrollt het scherm naartoe. */
    var justAdded by mutableStateOf<String?>(null)
    /** Habitfilter: zoekterm bovenaan de lijst. */
    var query by mutableStateOf("")
    /** Volgorde van de mappen tijdens zoeken, bevroren zodra het slepen begint. */
    var frozen by mutableStateOf<List<String>?>(null)
    /** Tijdens zoeken zelf open- of dichtgeklapt (geldt alleen zolang je zoekt). */
    val searchOpen = mutableStateMapOf<String, Boolean>()
}

/**
 * Inspiratie. Bovenaan één vaste rij: zoekbalk (met filter-icoon) en het icoon "Nieuwe map".
 *  - sorteren (prioriteit): lang indrukken en slepen binnen een map;
 *  - indelen: slepen naar een andere map, of terug naar "Ongesorteerd" (eruit halen); ook via het bewerkscherm;
 *  - zoeken: mappen met een treffer staan bovenaan en open, de rest is ingeklapt (alleen zolang je zoekt).
 * Mappen zijn alleen voor overzicht: los van categorieën, geen invloed op Vandaag, Maand of meldingen.
 */
@Composable fun InspoScreen() {
    val ctx = LocalContext.current; val db = AppStore.db; val scope = rememberCoroutineScope()
    var editing by remember { mutableStateOf<String?>(null) }
    var renaming by remember { mutableStateOf<String?>(null) }
    var addingFolder by remember { mutableStateOf(false) }
    val filter = Ui.hf; val status = Ui.habitStatus
    /** Habits van een map met het filter, ook Actief of Gepauzeerd. */
    fun inFolder(id: String) = db.sortHabits(db.folderHabits(id, filter).filter { db.statusPass(it, status) })
    // 5.12 (gelijk aan web): met een filter alleen mappen waar iets in staat
    val filtering = status != "" || filter.folders.isNotEmpty()
    fun showFolder(id: String) = folderPass(filter, id) && (!filtering || inFolder(id).isNotEmpty())
    DisposableEffect(Unit) {
        InspoDrag.targets.clear()
        onDispose { InspoDrag.dragging = null; InspoDrag.hover = null; InspoDrag.targets.clear(); InspoDrag.query = ""; InspoDrag.frozen = null; InspoDrag.searchOpen.clear() }
    }
    val keyboard = LocalSoftwareKeyboardController.current; val focusManager = LocalFocusManager.current
    LaunchedEffect(InspoDrag.dragging != null) { if (InspoDrag.dragging != null) { keyboard?.hide(); focusManager.clearFocus() } }   // mappen zichtbaar tijdens slepen

    InspoToolbar(filter) { addingFolder = true }
    if (addingFolder) NewFolderRow { addingFolder = false }
    LaunchedEffect(Unit) { androidx.compose.runtime.snapshotFlow { InspoDrag.query.isNotBlank() }.collect { if (it) Sticky.searchInFlow() } }      // 22 dec: treffers nooit over de lijst
    val query = debounced { InspoDrag.query.trim() }      // 22 dec (Techpainter: zoeken was traag): de lijst filtert pas na een korte pauze in het typen
    LaunchedEffect(query.isEmpty()) { if (query.isEmpty()) InspoDrag.searchOpen.clear() }
    // 5.12 (gelijk aan web): bij sortering Handmatig een korte uitleg over slepen, tot je een keer gesleept hebt
    if (query.isEmpty() && db.settings.sort == "manual" && !DeviceHints.seen(ctx, "drag-habits")) Muted(tr("manual_sort_drag_hint"),
        11.sp, Modifier.padding(start = 4.dp, bottom = 8.dp))

    // indelen: waar laat je de habit los?
    fun sectionOf(id: String) = db.habit(id)?.folderId ?: NEW_FOLDER
    val dragAt: (String, Float) -> Unit = { id, y ->
        InspoDrag.dragging = if (y.isNaN()) null else id
        InspoDrag.hover = if (y.isNaN()) null else InspoDrag.targets.entries.firstOrNull { (k, r) -> y >= r.top && y <= r.bottom && k != sectionOf(id) }?.key
    }
    val dropAt: (String, Float) -> Boolean = { id, _ ->
        val target = InspoDrag.hover; InspoDrag.hover = null; InspoDrag.dragging = null
        if (target != null) {
            db.setHabitFolder(id, target); Ui.commit(ctx)
            Ui.fb = if (target == NEW_FOLDER) tr("back_to_unsorted") else tr("put_in_folder_0", db.folder(target)?.name(db.lang))
            true
        } else false
    }
    val onEdit: (String) -> Unit = { editing = it }

    if (query.isEmpty()) {
        // "Ongesorteerd" staat altijd bovenaan; de eigen mappen daaronder herorden je door lang indrukken op de naam
        val unsorted = db.folders.first { it.system }
        if (showFolder(NEW_FOLDER)) FolderSection(unsorted, inFolder(NEW_FOLDER), unsorted.expanded, { unsorted.expanded = !unsorted.expanded; Ui.commit(ctx) }, null, filter, dragAt, dropAt, scope, null,
            renaming == unsorted.id, { renaming = if (it) unsorted.id else null }, onEdit)      // 31 dec: ook Ongesorteerd te bewerken (alleen de kleur)
        val mine = db.userFolders().filter { showFolder(it.id) }
        ReorderColumn(mine, { it.id }, { from, to -> val all = db.userFolders(); db.moveFolder(all.indexOf(mine[from]), all.indexOf(mine[to])); Ui.commit(ctx) }) { f, _, handle ->
            FolderSection(f, inFolder(f.id), f.expanded, { f.expanded = !f.expanded; Ui.commit(ctx) }, null, filter, dragAt, dropAt, scope, handle,
                renaming == f.id, { renaming = if (it) f.id else null }, onEdit)
        }
    } else {
        // zoeken: mappen met een treffer bovenaan en open, de rest ingeklapt; volgorde bevroren tijdens slepen
        fun hits(folderId: String) = inFolder(folderId).filter { SpotSearch.match(it.id, it.name(db.lang), query) != null }
        val keys = db.folders.map { it.id }.filter { showFolder(it) }
        val withHits = keys.filter { k -> hits(k).isNotEmpty() }
        val order = InspoDrag.frozen ?: (withHits + keys.filter { it !in withHits })
        LaunchedEffect(InspoDrag.dragging) { InspoDrag.frozen = if (InspoDrag.dragging != null) order else null }
        if (withHits.isEmpty()) Muted(tr("no_habit_found_for_0", query), 13.sp, Modifier.padding(start = 4.dp, bottom = 8.dp))
        for (k in order) key(k) {
            val open = InspoDrag.searchOpen[k] ?: (k in withHits)
            val toggle = { InspoDrag.searchOpen[k] = !open }
            db.folder(k)?.let { f -> FolderSection(f, hits(f.id), open, toggle, f.name(db.lang), filter, dragAt, dropAt, scope, null,
                renaming == f.id, { renaming = if (it) f.id else null }, onEdit) }
        }
    }

    editing?.let { id -> db.habit(id)?.let { h -> EditHabitDialog(h) { editing = null } } }
}

/** Vaste rij (5.12, gelijk aan web): zoek- en invoerveld (filter links), uitklappen, dagknoppen bij alles, sorteren en "Nieuwe map". */
@Composable private fun InspoToolbar(filter: HabitFilter, onNewFolder: () -> Unit) {
    val p = LocalPal.current; val db = AppStore.db; val ctx = LocalContext.current
    // 30 dec: alleen opnieuw opbouwen als het zoeken begint of stopt, niet bij elke letter
    val searchingNow by remember { androidx.compose.runtime.derivedStateOf { InspoDrag.query.isNotBlank() } }
    Box(Modifier.stickyTop(searching = searchingNow).fillMaxWidth().padding(bottom = 8.dp)) {
        HabitSearchBar(InspoDrag.query, { InspoDrag.query = it }) {
            val narrow = Modifier.size(38.dp, 48.dp)
            FoldAllButton(db.folders.all { it.expanded }, enabled = InspoDrag.query.isBlank() || InspoDrag.query.trim().contains('\n'), tag = "habits-alles", modifier = narrow) {
                // staat er één map dicht, dan klapt één tik alles uit; pas als alles open is klapt hij alles in
                // 22 dec (wens van Techpainter): in één keer, zonder in- of uitklapanimatie
                FoldAllNow.run { val open = AppStore.dbRaw.folders.all { it.expanded }; AppStore.dbRaw.folders.forEach { it.expanded = !open }; AppStore.save(); AppStore.bump() }
            }
            val all = HabitCardState.all
            Box(narrow.clip(RoundedCornerShape(10.dp)).clickable(role = Role.Button) { HabitCardState.toggleAll(ctx) }
                .semantics { contentDescription = tr(if (all) "days_hide_all" else "days_show_all"); stateDescription = if (all) tr("expanded") else tr("collapsed") }
                .testTag("dagen-alle"), contentAlignment = Alignment.Center) { SvgPaths(CAL_DAYS, 24.dp, if (all) p.sage else p.ink) }
            Box(narrow, contentAlignment = Alignment.Center) { SortIcon(db.settings.sort, 24.dp) { db.setHabitSort(it) } }
            Box(narrow.clip(RoundedCornerShape(10.dp)).clickable(role = Role.Button, onClick = onNewFolder)
                .semantics { contentDescription = tr("new_folder") }.testTag("nieuwe-map"), contentAlignment = Alignment.Center) { SvgPaths(FOLDER_PLUS, 24.dp, p.ink) }
        }
    }
    FilterChip("insp")
}

@Composable private fun NewFolderRow(onDone: () -> Unit) {
    val p = LocalPal.current; val ctx = LocalContext.current; val db = AppStore.db
    var name by remember { mutableStateOf("") }; val focus = remember { FocusRequester() }
    var color by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(Unit) { focus.requestFocus() }
    Row(Modifier.padding(bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        PastelPicker(color) { color = it }          // 5.4: kleur links van de mapnaam, ook bij een nieuwe map
        OutlinedTextField(name, { name = it.take(40) }, Modifier.aboveKeyboard().weight(1f).focusRequester(focus), singleLine = true, placeholder = { Text(tr("folder_name")) },
            trailingIcon = { SpeechMic(name, 40, tr("folder_name")) { name = it } },
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
            // 31 dec (Techpainter): ook bij een nieuwe map wit op een te donkere foto
            shape = RoundedCornerShape(10.dp), colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = p.acc, unfocusedBorderColor = p.line,
                focusedTextColor = photoText(p.ink, strong = true), unfocusedTextColor = photoText(p.ink, strong = true),
                focusedPlaceholderColor = photoText(p.muted), unfocusedPlaceholderColor = photoText(p.muted)))
        Btn("✓", primary = true, enabled = name.isNotBlank(), modifier = Modifier.padding(start = 6.dp)) {
            val nf = db.addFolder(name)
            if (nf != null) { db.setFolderColor(nf.id, color); Ui.commit(ctx); InspoDrag.justAdded = nf.id; onDone() }                // naar de nieuwe map scrollen
            else Ui.fb = tr("that_folder_already_exists_or_is")
        }
        Btn(tr("cancel"), modifier = Modifier.padding(start = 6.dp), onClick = onDone)
    }
}

/**
 * Kop van een map (5.12, gelijk aan web): pijltje (draait 90 graden), mapicoon, naam, aantal en rechts de pauzeknop.
 * Gepauzeerd: alles behalve de knop half doorzichtig, met het woord "Gepauzeerd". Als sleepdoel een blauwe rand en tint.
 */
@Composable private fun SectionHeader(title: String, count: Int, expanded: Boolean, highlighted: Boolean, folderIcon: Boolean, handle: Modifier?,
                                      description: String, color: String? = null, fixed: Boolean = false, paused: Boolean = false, onPause: (() -> Unit)? = null, onToggle: () -> Unit) {
    val p = LocalPal.current; val reduced = rememberReducedMotion()
    val rot by animateFloatAsState(if (expanded) 90f else 0f, if (reduced) snap() else tween(220), label = "map-pijl")
    Row(Modifier.fillMaxWidth().then(handle ?: Modifier)
        // mapbalk met verloop en korte schaduw, zonder rand. 31 dec (Techpainter): "Ongesorteerd" is niet meer half doorzichtig maar even dekkend
        // als een habit, en heeft net als de andere mappen een eigen kleur (veeg naar rechts), zodat te zien is dat mappen te bewerken zijn
        .glassCard(p, RoundedCornerShape(12.dp), if (highlighted) p.acc.copy(alpha = .22f) else pastel(color, p)?.let { colorFill(it) } ?: if (fixed) p.surface else p.surface.copy(alpha = p.surface.alpha * .85f),
            if (highlighted) androidx.compose.foundation.BorderStroke(2.dp, p.acc) else null)          // 22 dec (gelijk aan web): ook Ongesorteerd met het schaduwrandje
        .clickable(role = Role.Button, onClick = onToggle)
        .semantics { contentDescription = description; stateDescription = if (expanded) tr("expanded") else tr("collapsed") }
        .padding(start = 4.dp, end = 4.dp, top = 4.dp, bottom = 4.dp).heightIn(min = 44.dp).testTag("map-kop"), verticalAlignment = Alignment.CenterVertically) {      // 5.13 (gelijk aan web): 52 hoog
        val dim = 1f      // 31 dec: Ongesorteerd niet meer gedimd; tekst en pijl volgen dezelfde regels als bij de habits
        val tint = if (highlighted) p.acc else p.muted
        val fade = if (paused) .45f else 1f
        Box(Modifier.size(36.dp, 44.dp).alpha(dim * fade), contentAlignment = Alignment.Center) {
            androidx.compose.foundation.Canvas(Modifier.size(16.dp).rotate(rot)) {
                val w = 2.dp.toPx(); val s = size.width / 16f
                drawLine(tint, Offset(6 * s, 3 * s), Offset(11 * s, 8 * s), w, StrokeCap.Round)
                drawLine(tint, Offset(11 * s, 8 * s), Offset(6 * s, 13 * s), w, StrokeCap.Round)
            }
        }
        if (folderIcon) Box(Modifier.alpha(dim * fade)) { SvgPaths(FOLDER, 20.dp, tint) }
        Text(title, color = if (highlighted) p.acc else if (count == 0) p.muted else p.ink, fontSize = 16.sp, lineHeight = 24.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f).padding(start = 8.dp).alpha(fade))
        if (paused) Text(tr("filter_paused"), color = p.muted, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(start = 8.dp).testTag("map-gepauzeerd"))
        Muted("$count", 13.sp, Modifier.padding(start = 8.dp, end = if (onPause == null) 8.dp else 0.dp).alpha(if (paused) .45f else if (count == 0) .6f else 1f))
        if (onPause != null) Box(Modifier.size(44.dp).clip(CircleShape).clickable(role = Role.Button, onClick = onPause)
            .semantics { contentDescription = tr(if (paused) "resume_folder_0" else "pause_folder_0", title); stateDescription = if (paused) tr("filter_paused") else "" }
            .testTag("map-pauze"), contentAlignment = Alignment.Center) { SvgPaths(if (paused) PLAY else PAUSE, 20.dp, p.ink) }
    }
}

/** Uitklapbare map. Swipe rechts op de naam = hernoemen, links = knop "Verwijderen". De hele map (ook ingeklapt) is een sleepdoel. */
@OptIn(ExperimentalFoundationApi::class)
@Composable private fun FolderSection(f: Folder, habits: List<Habit>, expanded: Boolean, onToggle: () -> Unit, searchLabel: String?, filter: HabitFilter,
                                      dragAt: (String, Float) -> Unit, dropAt: (String, Float) -> Boolean, scope: CoroutineScope,
                                      handle: Modifier?, renaming: Boolean, setRenaming: (Boolean) -> Unit, onEdit: (String) -> Unit) {
    val p = LocalPal.current; val ctx = LocalContext.current; val db = AppStore.db
    val highlighted = InspoDrag.hover == f.id
    val bring = remember { BringIntoViewRequester() }
    LaunchedEffect(InspoDrag.justAdded) { if (InspoDrag.justAdded == f.id) { bring.bringIntoView(); InspoDrag.justAdded = null } }
    DisposableEffect(f.id) { onDispose { InspoDrag.targets.remove(f.id) } }     // geen sleepdoel meer als de map weg is
    Column(Modifier.padding(bottom = 8.dp).bringIntoViewRequester(bring).onGloballyPositioned { InspoDrag.targets[f.id] = it.boundsInRoot() }) {
        if (renaming) {
            var name by remember { mutableStateOf(f.name(db.lang)) }; var color by remember { mutableStateOf(f.color) }
            Row(verticalAlignment = Alignment.CenterVertically) {
                // 5.4: pastelkleur van de map (en haar habits, ook in Te doen) links van de naam, in dezelfde rij; wordt bewaard met ✓
                PastelPicker(color) { color = it }
                // 31 dec (Techpainter): bij Ongesorteerd kies je alleen de kleur; de naam ligt vast
                if (f.system) Text(f.name(db.lang), color = photoText(p.ink, strong = true), fontSize = 16.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f).padding(start = 8.dp)) else OutlinedTextField(name, { name = it.take(40) }, Modifier.aboveKeyboard().weight(1f), singleLine = true, label = { Text(tr("folder_name")) },
                    trailingIcon = { SpeechMic(name, 40, tr("folder_name")) { name = it } },
                    // 31 dec (Techpainter): het woord "Mapnaam" en de naam zelf worden wit als de foto erachter te donker is; het blauwe label bij typen blijft
                    shape = RoundedCornerShape(10.dp), colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = p.acc, unfocusedBorderColor = p.line,
                        focusedTextColor = photoText(p.ink, strong = true), unfocusedTextColor = photoText(p.ink, strong = true), unfocusedLabelColor = photoText(p.muted)))
                Btn("✓", primary = true, enabled = name.isNotBlank(), modifier = Modifier.padding(start = 2.dp)) {
                    if (f.system) { db.setFolderColor(f.id, color); setRenaming(false); Ui.commit(ctx) }
                    else if (db.renameFolder(f.id, name)) { db.setFolderColor(f.id, color); setRenaming(false); Ui.commit(ctx) } else Ui.fb = tr("that_name_already_exists")
                }
                Btn(tr("cancel"), modifier = Modifier.padding(start = 6.dp)) { setRenaming(false) }
            }
        } else {
            val header = @Composable { SectionHeader(f.name(db.lang), habits.size, expanded, highlighted, true, handle, tr("folder_0_2", f.name(db.lang)), f.color, f.system,
                f.paused, { AppStore.dbRaw.setFolderPaused(f.id, !f.paused); Ui.commit(ctx) }, onToggle) }
            // 31 dec: Ongesorteerd veeg je naar rechts om de kleur te kiezen; verwijderen kan niet
            if (f.system) SwipeCard(onEdit = { setRenaming(true) }, onDelete = null) { header() }
            else SwipeCard(onEdit = { setRenaming(true) }, onDelete = {
                val name = f.name(db.lang); db.deleteFolder(f.id); Ui.dropFolderFilter(f.id); Ui.commit(ctx)
                Ui.fb = tr("folder_0_deleted_its_habits_are", name)
            }, deleteLabel = tr("delete_folder_0", f.name(db.lang))) { header() }
        }
        Expand(expanded && !renaming) { Column(Modifier.padding(top = 6.dp, start = 10.dp)) {
            if (habits.isEmpty()) Text(if (Ui.habitStatus != "") tr("no_habits_with_this_filter") else tr("empty_drag_a_habit_here"), color = photoText(p.muted), style = photoShadow(), fontSize = 13.sp, modifier = Modifier.padding(6.dp))      // 30 dec: op de foto leesbaar
            HabitList(habits, searchLabel, dragAt, dropAt, scope, onEdit)
        } }
    }
}

/** Habits sorteren (prioriteit) door lang indrukken en slepen; slepen naar een andere map deelt in. Bij zoeken staat de mapnaam bij elke habit. */
@Composable private fun HabitList(habits: List<Habit>, searchLabel: String?, dragAt: (String, Float) -> Unit, dropAt: (String, Float) -> Boolean, scope: CoroutineScope, onEdit: (String) -> Unit) {
    val ctx = LocalContext.current; val db = AppStore.db
    // de volgorde komt uit het sorteermenu; slepen zet een habit in een andere map.
    // 5.2: bij "Handmatig" (en niet tijdens zoeken) verschuif je met slepen ook de volgorde binnen de map.
    val manual = db.settings.sort == "manual" && searchLabel == null
    val ids = habits.map { it.id }
    ReorderColumn(habits, { it.id }, { from, to -> if (manual) { db.moveWithin(ids, from, to); DeviceHints.done(ctx, "drag-habits"); Ui.commit(ctx) } }, dragAt, dropAt) { h, _, dragHandle ->
        // 5.12 (gelijk aan web): de nieuwe habitkaart met icoonvak, dagknoppen, Once en de agendaschakelaar
        HabitCard(h, Modifier.padding(bottom = 6.dp), dragHandle, onEdit = { onEdit(h.id) }, onDelete = { deleteWithUndo(ctx, scope, h.id) })
    }
}

fun deleteWithUndo(ctx: android.content.Context, scope: CoroutineScope, id: String) {
    val db = AppStore.dbRaw; val name = db.habit(id)?.name(db.lang) ?: ""
    // 4.9: een kopie van een habit van een persoon is zelfstandig: verwijderen raakt de habit bij de persoon niet
    val removed = db.deleteHabit(id) ?: return
    Ui.commit(ctx)
    scope.launch {
        if (Ui.toast(tr("0_deleted", name), tr("undo")) && db.canUndoDelete(removed)) { db.undoDelete(removed); Ui.commit(ctx) }     // herstelt ook koppelingen; nooit een tweede exemplaar
    }
}

/** Habit-kaart zonder gebaren (bijv. in lijsten elders): de gedeelde habitrij met de ronde knop. */
@Composable fun LibraryCard(h: Habit, bg: androidx.compose.ui.graphics.Color = habitBg(h)) = HabitRow(h, bg = bg) { PlanToggle(h) }

/**
 * 5.7 (gelijk aan web): schakelaar op de habitkaart, omlijnd (36 dp, lijn 1,5 dp). Niet op de daglijst: groene plus "Op daglijst zetten";
 * wel: rode min "Van daglijst halen" (de habit blijft in Habits, eerder afvinken blijft bewaard).
 * Zonder gekozen dagen opent eerst het bewerkscherm; na opslaan met dagen staat hij op de daglijst.
 */
@Composable fun PlanToggle(h: Habit) {
    val ctx = LocalContext.current; val db = AppStore.db; val p = LocalPal.current; val scope = rememberCoroutineScope()
    var planEdit by remember { mutableStateOf(false) }
    val on = h.active; val label = tr(if (on) "take_off_daylist" else "put_on_daylist"); val c = if (on) p.remove else p.add
    Box(Modifier.size(48.dp).clip(CircleShape).clickable(role = Role.Button) {
        when {
            on -> { db.setActive(h.id, false, today()); Ui.commit(ctx); scope.launch { Ui.toast(tr("taken_off_daylist")) } }
            h.days.isEmpty() -> { Ui.fb = tr("choose_days_first"); planEdit = true }
            else -> {
                db.setActive(h.id, true, today()); Ui.commit(ctx)
                Ui.circle(0)              // 5.5: handgetekende groene cirkel om Dag
                if (h.time != null) Ui.askNotifPermission()
            }
        }
    }.semantics { contentDescription = "$label: ${h.name(db.lang)}"; stateDescription = if (on) tr("on") else tr("off") }.testTag("daglijst-knop"),
        contentAlignment = Alignment.Center) {
        Box(Modifier.size(36.dp).border(1.5.dp, c, CircleShape), contentAlignment = Alignment.Center) {
            Canvas(Modifier.size(12.dp)) {
                val w = 2.dp.toPx(); val m = size.height / 2
                drawLine(c, Offset(0f, m), Offset(size.width, m), w, StrokeCap.Round)
                if (!on) drawLine(c, Offset(size.width / 2, 0f), Offset(size.width / 2, size.height), w, StrokeCap.Round)
            }
        }
    }
    if (planEdit) EditHabitDialog(h, planOnSave = true) { planEdit = false }
}

/**
 * Habit bewerken. Geen apart Android-venster meer maar een laag over het app-scherm (net als het toevoegscherm):
 * zo krimpt de laag zeker boven het toetsenbord, schuift het venster met een actief veld naar boven en blijft Opslaan zichtbaar.
 */
@Composable fun EditHabitDialog(h: Habit, planOnSave: Boolean = false, onClose: () -> Unit) {
    val close by rememberUpdatedState(onClose)
    val layer = remember(h.id) { @Composable { AppStore.db.habit(h.id)?.let { EditHabitLayer(it, planOnSave) { close() } } ?: Unit } }
    DisposableEffect(h.id) { Ui.overlay = layer; onDispose { if (Ui.overlay === layer) Ui.overlay = null } }
}

@Composable fun EditHabitLayer(h: Habit, planOnSave: Boolean = false, onClose: () -> Unit) {
    val ctx = LocalContext.current; val p = LocalPal.current; val db = AppStore.db
    // 5.13 (gelijk aan web, 20 dec): het venster komt op (van iets lager, iets kleiner, vervagend) en gaat op dezelfde manier terug
    val reduced = rememberReducedMotion(); val scope = rememberCoroutineScope()
    val shown = remember { androidx.compose.animation.core.Animatable(if (reduced) 1f else 0f) }
    LaunchedEffect(Unit) { if (!reduced) shown.animateTo(1f, tween(340, easing = androidx.compose.animation.core.CubicBezierEasing(.2f, .9f, .3f, 1.1f))) }
    val closeNow by rememberUpdatedState(onClose)
    var closing by remember { mutableStateOf(false) }
    val onClose: () -> Unit = {
        if (!closing) {
            if (reduced) closeNow()
            else { closing = true; scope.launch { shown.animateTo(0f, tween(260, easing = androidx.compose.animation.core.CubicBezierEasing(.4f, 0f, .6f, 1f))); closeNow() } }
        }
    }
    androidx.activity.compose.BackHandler(onBack = onClose)
    val imeOpen = WindowInsets.ime.getBottom(androidx.compose.ui.platform.LocalDensity.current) > 0
    // donkere achtergrond (tik = sluiten); randen én toetsenbord eraf; met toetsenbord staat het venster bovenaan
    Box(Modifier.fillMaxSize().background(androidx.compose.ui.graphics.Color.Black.copy(alpha = .45f * shown.value.coerceIn(0f, 1f))).clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onClose)
        .windowInsetsPadding(WindowInsets.safeDrawing).padding(16.dp), contentAlignment = if (imeOpen) Alignment.TopCenter else Alignment.Center) {
        Column(Modifier.widthIn(max = 520.dp).fillMaxWidth()
            .graphicsLayer { val v = shown.value; alpha = v.coerceIn(0f, 1f); translationY = 18.dp.toPx() * (1f - v); val sc = .94f + .06f * v; scaleX = sc; scaleY = sc }
            .shadow(18.dp, RoundedCornerShape(16.dp), ambientColor = androidx.compose.ui.graphics.Color(0x4D281C0C), spotColor = androidx.compose.ui.graphics.Color(0x4D281C0C))
            .clip(RoundedCornerShape(16.dp)).background(p.bg).border(2.dp, p.line, RoundedCornerShape(16.dp))
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { }      // tik in het venster sluit niet
            .semantics { paneTitle = tr("edit_habit") }
            .padding(16.dp)) {
            // 5.5: geen titel "Habit bewerken" meer (meer ruimte); de schermlezer hoort hem nog wel (paneTitle hierboven)
            // 5.5: bij een habit van een persoon staat de mapkeuze vooraf op de map van de gekoppelde habit in Habits (alleen een voorselectie)
            var folder by remember { mutableStateOf(if (!h.inLibrary && h.folderId == NEW_FOLDER) HabitLinks.libraryHabitOf(db, h.id)?.folderId ?: h.folderId else h.folderId) }
            var error by remember { mutableStateOf<String?>(null) }
            val sw = h.inLibrary || planOnSave
            HabitForm(h.name(db.lang), h.times, if (sw) db.formDays(h) else h.days, h.categoryId, h.goal, h.icon, onCancel = onClose,
                extra = { FolderDropdown(folder) { folder = it } }, modifier = Modifier.weight(1f, fill = false),
                scheduleSwitch = sw, initScheduled = h.active && h.days.isNotEmpty(), initTimeDays = h.timeDays) { name, times, days, cat, goal, icon, scheduled, timeDays ->
                // 5.2: alleen een nieuwe naam wordt gecontroleerd; het bijwerken gebeurt altijd op het id van deze habit
                val renamed = !name.trim().equals(h.name(db.lang).trim(), ignoreCase = true)
                if (renamed && db.nameTakenFor(h, name)) { error = tr("a_habit_with_that_name_already"); return@HabitForm }
                val wasActive = h.active
                db.editHabit(h.id, name, times, days, cat, goal); db.setHabitIcon(h.id, icon); db.setHabitFolder(h.id, folder); db.habit(h.id)?.timeDays = timeDays
                // dagen gekozen = gepland op die dagen; geen dagen of Gepland uit = niet gepland (één bron: days + active)
                if (sw) db.setSchedule(h.id, scheduled, days, today())
                val plan = !wasActive && db.habit(h.id)?.active == true
                Ui.commit(ctx); onClose()
                if (plan) Ui.circle(0)
                if (db.habit(h.id)?.active == true && times.isNotEmpty()) Ui.askNotifPermission()
            }
            // de melding staat in het venster zelf (niet onder de donkere laag), zodat je ziet waarom er niet is opgeslagen
            error?.let { Text(it, color = p.remove, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 6.dp).semantics { liveRegion = androidx.compose.ui.semantics.LiveRegionMode.Polite }) }
        }
    }
}
