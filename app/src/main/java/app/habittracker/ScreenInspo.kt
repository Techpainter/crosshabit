package app.habittracker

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
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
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
    val filter = Ui.filters["insp"] ?: ALL
    DisposableEffect(Unit) {
        InspoDrag.targets.clear()
        onDispose { InspoDrag.dragging = null; InspoDrag.hover = null; InspoDrag.targets.clear(); InspoDrag.query = ""; InspoDrag.frozen = null; InspoDrag.searchOpen.clear() }
    }
    val keyboard = LocalSoftwareKeyboardController.current; val focusManager = LocalFocusManager.current
    LaunchedEffect(InspoDrag.dragging != null) { if (InspoDrag.dragging != null) { keyboard?.hide(); focusManager.clearFocus() } }   // mappen zichtbaar tijdens slepen

    BigAddBox(t("Nieuwe habits", "New habits"), false, {
        openQuickAdd { name ->
            if (db.findByName(name) != null) false
            else { db.createInInspiration(name, null, ALL_DAYS, null); Ui.commit(ctx); true }      // bovenaan "Ongesorteerd"
        }
    }) {}
    InspoToolbar(filter) { addingFolder = true }
    if (addingFolder) NewFolderRow { addingFolder = false }
    val query = InspoDrag.query.trim()
    LaunchedEffect(query.isEmpty()) { if (query.isEmpty()) InspoDrag.searchOpen.clear() }
    SortBar()
    if (query.isEmpty()) Muted(t("Lang indrukken en slepen naar een map. Veeg → bewerken, ← verwijderen.", "Press, hold and drag onto a folder. Swipe → edit, ← delete."),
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
            Ui.fb = if (target == NEW_FOLDER) t("Terug naar Ongesorteerd.", "Back to Unsorted.") else t("In de map ${db.folder(target)?.name(db.lang)} gezet.", "Put in folder ${db.folder(target)?.name(db.lang)}.")
            true
        } else false
    }
    val onEdit: (String) -> Unit = { editing = it }

    if (query.isEmpty()) {
        // "Ongesorteerd" staat altijd bovenaan; de eigen mappen daaronder herorden je door lang indrukken op de naam
        val unsorted = db.folders.first { it.system }
        FolderSection(unsorted, db.sortHabits(db.folderHabits(NEW_FOLDER, filter)), unsorted.expanded, { unsorted.expanded = !unsorted.expanded; Ui.commit(ctx) }, null, filter, dragAt, dropAt, scope, null,
            false, {}, onEdit)
        ReorderColumn(db.userFolders(), { it.id }, { from, to -> db.moveFolder(from, to); Ui.commit(ctx) }) { f, _, handle ->
            FolderSection(f, db.sortHabits(db.folderHabits(f.id, filter)), f.expanded, { f.expanded = !f.expanded; Ui.commit(ctx) }, null, filter, dragAt, dropAt, scope, handle,
                renaming == f.id, { renaming = if (it) f.id else null }, onEdit)
        }
    } else {
        // zoeken: mappen met een treffer bovenaan en open, de rest ingeklapt; volgorde bevroren tijdens slepen
        fun hits(folderId: String) = db.sortHabits(db.folderHabits(folderId, filter)).filter { SpotSearch.match(it.id, it.name(db.lang), query) != null }
        val keys = db.folders.map { it.id }
        val withHits = keys.filter { k -> hits(k).isNotEmpty() }
        val order = InspoDrag.frozen ?: (withHits + keys.filter { it !in withHits })
        LaunchedEffect(InspoDrag.dragging) { InspoDrag.frozen = if (InspoDrag.dragging != null) order else null }
        if (withHits.isEmpty()) Muted(t("Geen habit gevonden voor \"$query\".", "No habit found for \"$query\"."), 13.sp, Modifier.padding(start = 4.dp, bottom = 8.dp))
        for (k in order) key(k) {
            val open = InspoDrag.searchOpen[k] ?: (k in withHits)
            val toggle = { InspoDrag.searchOpen[k] = !open }
            db.folder(k)?.let { f -> FolderSection(f, hits(f.id), open, toggle, f.name(db.lang), filter, dragAt, dropAt, scope, null,
                renaming == f.id, { renaming = if (it) f.id else null }, onEdit) }
        }
    }

    editing?.let { id -> db.habit(id)?.let { h -> EditHabitDialog(h) { editing = null } } }
}

/** Vaste rij: zoekbalk over de volle breedte met filter-icoon aan het eind, rechts ernaast "Nieuwe map". Eronder een chip zolang er een filter actief is. */
@Composable private fun InspoToolbar(filter: String, onNewFolder: () -> Unit) {
    val p = LocalPal.current; val db = AppStore.db; val keyboard = LocalSoftwareKeyboardController.current
    Row(Modifier.fillMaxWidth().padding(bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        OutlinedTextField(InspoDrag.query, { InspoDrag.query = it.take(60) }, Modifier.scrollToTopOnFocus().weight(1f), singleLine = true,
            placeholder = { Text(t("Zoek in je habits", "Search your habits"), maxLines = 1, overflow = TextOverflow.Ellipsis) },
            // filter links, tekst in het midden, microfoon rechts (met ✕ ervoor zolang er een zoekterm staat)
            leadingIcon = { FilterButton("insp") },
            trailingIcon = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (InspoDrag.query.isNotEmpty()) Box(Modifier.size(40.dp).clip(CircleShape).clickable(role = Role.Button) { InspoDrag.query = "" }
                        .semantics { contentDescription = t("Zoekterm wissen", "Clear search") }, contentAlignment = Alignment.Center) { Text("✕", color = p.muted, fontSize = 15.sp) }
                    SpeechMic(InspoDrag.query, 60, t("Zoek in je habits", "Search your habits")) { InspoDrag.query = it }
                }
            },
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, autoCorrectEnabled = false, imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { keyboard?.hide() }), shape = RoundedCornerShape(12.dp),
            colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = p.acc, unfocusedBorderColor = p.line, focusedContainerColor = p.surface, unfocusedContainerColor = p.surface,
                focusedTextColor = p.ink, unfocusedTextColor = p.ink, cursorColor = p.acc, focusedPlaceholderColor = p.muted, unfocusedPlaceholderColor = p.muted))
        Box(Modifier.padding(start = 4.dp).size(48.dp).clip(CircleShape).clickable(role = Role.Button, onClick = onNewFolder)
            .semantics { contentDescription = t("Nieuwe map", "New folder") }, contentAlignment = Alignment.Center) { SvgPaths(FOLDER_PLUS, 26.dp, p.ink) }
    }
    FilterChip("insp")
}

/** 4.9: sorteren met een compacte, rustige dropdownknop (sorteericoon, huidige keuze, chevron), rechts uitgelijnd. Geen vinkjes, geen "Handmatig". */
@Composable fun SortBar(current: String = AppStore.db.settings.sort, onPick: (String) -> Unit = { AppStore.db.settings.sort = it }) {
    val p = LocalPal.current; val ctx = LocalContext.current
    var open by remember { mutableStateOf(false) }
    fun label(k: String) = when (k) { "az" -> t("Naam (A–Z)", "Name (A–Z)"); "za" -> t("Naam (Z–A)", "Name (Z–A)"); "old" -> t("Oudste", "Oldest"); else -> t("Nieuwste", "Newest") }
    // 4.9.1: geen label meer; de compacte knop staat helemaal rechts boven de lijst
    Row(Modifier.fillMaxWidth().padding(bottom = 6.dp), horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically) {
        Box {
            Row(Modifier.heightIn(min = 40.dp).clip(RoundedCornerShape(10.dp)).background(p.dateBg)
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, role = Role.DropdownList) { open = true }
                .semantics { contentDescription = t("Sorteren op: ", "Sort by: ") + label(current) }
                .padding(horizontal = 10.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                SvgPaths(SORT, 16.dp, p.muted)
                Text(label(current), color = p.ink, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, softWrap = false,
                    modifier = Modifier.padding(horizontal = 6.dp))
                SvgPaths(CHEVRON_DOWN, 14.dp, p.muted)
            }
            DropdownMenu(open, { open = false }, containerColor = p.surface) {
                for (k in listOf("az", "za", "new", "old")) DropdownMenuItem(text = { Text(label(k), color = p.ink, fontSize = 14.sp) },
                    onClick = { onPick(k); open = false; Ui.commit(ctx) })
            }
        }
    }
}

@Composable private fun NewFolderRow(onDone: () -> Unit) {
    val p = LocalPal.current; val ctx = LocalContext.current; val db = AppStore.db
    var name by remember { mutableStateOf("") }; val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }
    Row(Modifier.padding(bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        OutlinedTextField(name, { name = it.take(40) }, Modifier.aboveKeyboard().weight(1f).focusRequester(focus), singleLine = true, placeholder = { Text(t("Map naam", "Folder name")) },
            trailingIcon = { SpeechMic(name, 40, t("Map naam", "Folder name")) { name = it } },
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
            shape = RoundedCornerShape(10.dp), colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = p.acc, unfocusedBorderColor = p.line))
        Btn("✓", primary = true, enabled = name.isNotBlank(), modifier = Modifier.padding(start = 6.dp)) {
            val nf = db.addFolder(name)
            if (nf != null) { Ui.commit(ctx); InspoDrag.justAdded = nf.id; onDone() }                // naar de nieuwe map scrollen
            else Ui.fb = t("Die map bestaat al (of heet \"Ongesorteerd\").", "That folder already exists (or is called \"Unsorted\").")
        }
        Btn(t("Annuleren", "Cancel"), modifier = Modifier.padding(start = 6.dp), onClick = onDone)
    }
}

/** Kop van een map: tint, rand en lichte vergroting zolang er een habit boven hangt. */
@Composable private fun SectionHeader(title: String, count: Int, expanded: Boolean, highlighted: Boolean, folderIcon: Boolean, handle: Modifier?,
                                      description: String, color: String? = null, fixed: Boolean = false, onToggle: () -> Unit) {
    val p = LocalPal.current
    val scale by animateFloatAsState(if (highlighted) 1.03f else 1f, label = "drop")
    Row(Modifier.fillMaxWidth().graphicsLayer { scaleX = scale; scaleY = scale }.then(handle ?: Modifier)
        .clip(RoundedCornerShape(12.dp)).background(if (highlighted) p.acc.copy(alpha = .22f) else (pastel(color, p) ?: p.surface).let { if (fixed) it.copy(alpha = .5f) else it })
        // 4.9: "Ongesorteerd" (vast, niet te verslepen of te vegen) zonder randje; alleen als sleepdoel wel een rand
        .then(if (fixed && !highlighted) Modifier else Modifier.border(if (highlighted) 2.dp else 1.dp, if (highlighted) p.acc else p.line, RoundedCornerShape(12.dp)))
        .clickable(role = Role.Button, onClick = onToggle)
        .semantics { contentDescription = description; stateDescription = if (expanded) t("uitgeklapt", "expanded") else t("ingeklapt", "collapsed") }
        .padding(horizontal = 12.dp, vertical = 11.dp), verticalAlignment = Alignment.CenterVertically) {
        // 4.9.1: bij "Ongesorteerd" (vast, niet te bewerken of te verslepen) zijn kop en mapicoon half doorzichtig; naam, aantal en habits niet
        val dim = if (fixed && !highlighted) .5f else 1f
        Text(if (expanded) "▾" else "▸", color = if (highlighted) p.acc else p.muted, fontSize = 14.sp, modifier = Modifier.width(18.dp).alpha(dim))
        if (folderIcon) Box(Modifier.alpha(dim)) { SvgPaths(FOLDER, 20.dp, if (highlighted) p.acc else p.muted) }
        Text(title, color = if (highlighted) p.acc else p.ink, fontSize = 16.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f).padding(start = if (folderIcon) 8.dp else 0.dp).alpha(if (count == 0) .5f else 1f))
        Muted("$count", 13.sp, Modifier.alpha(if (count == 0) .6f else 1f))       // gedimd met 0, maar je kunt erin slepen
    }
}

/** Uitklapbare map. Swipe rechts op de naam = hernoemen, links = knop "Verwijderen". De hele map (ook ingeklapt) is een sleepdoel. */
@OptIn(ExperimentalFoundationApi::class)
@Composable private fun FolderSection(f: Folder, habits: List<Habit>, expanded: Boolean, onToggle: () -> Unit, searchLabel: String?, filter: String,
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
                OutlinedTextField(name, { name = it.take(40) }, Modifier.aboveKeyboard().weight(1f), singleLine = true, label = { Text(t("Map naam", "Folder name")) },
                    trailingIcon = { SpeechMic(name, 40, t("Map naam", "Folder name")) { name = it } },
                    shape = RoundedCornerShape(10.dp), colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = p.acc, unfocusedBorderColor = p.line))
                // pastelkleur van de map (en haar habits, ook in Te doen); wordt bewaard met ✓
                PastelPicker(color) { color = it }
                Btn("✓", primary = true, enabled = name.isNotBlank(), modifier = Modifier.padding(start = 2.dp)) {
                    if (db.renameFolder(f.id, name)) { db.setFolderColor(f.id, color); setRenaming(false); Ui.commit(ctx) } else Ui.fb = t("Die naam bestaat al.", "That name already exists.")
                }
                Btn(t("Annuleren", "Cancel"), modifier = Modifier.padding(start = 6.dp)) { setRenaming(false) }
            }
        } else {
            val header = @Composable { SectionHeader(f.name(db.lang), habits.size, expanded, highlighted, true, handle, t("Map ${f.name(db.lang)}", "Folder ${f.name(db.lang)}"), f.color, f.system, onToggle) }
            if (f.system) header()
            else SwipeCard(onEdit = { setRenaming(true) }, onDelete = {
                val name = f.name(db.lang); db.deleteFolder(f.id); Ui.commit(ctx)
                Ui.fb = t("Map \"$name\" verwijderd. De habits staan nu in Ongesorteerd.", "Folder \"$name\" deleted. Its habits are now in Unsorted.")
            }, deleteLabel = t("Verwijder map ${f.name(db.lang)}", "Delete folder ${f.name(db.lang)}")) { header() }
        }
        if (expanded && !renaming) Column(Modifier.padding(top = 6.dp, start = 10.dp)) {
            if (habits.isEmpty()) Muted(if (filter == ALL) t("Nog leeg. Sleep hier een habit naartoe.", "Empty. Drag a habit here.") else t("Geen habits van deze categorie.", "No habits in this category."), 13.sp, Modifier.padding(6.dp))
            HabitList(habits, searchLabel, dragAt, dropAt, scope, onEdit)
        }
    }
}

/** Habits sorteren (prioriteit) door lang indrukken en slepen; slepen naar een andere map deelt in. Bij zoeken staat de mapnaam bij elke habit. */
@Composable private fun HabitList(habits: List<Habit>, searchLabel: String?, dragAt: (String, Float) -> Unit, dropAt: (String, Float) -> Boolean, scope: CoroutineScope, onEdit: (String) -> Unit) {
    val ctx = LocalContext.current; val db = AppStore.db
    // 4.9: de volgorde komt uit "Sorteren op"; slepen dient alleen nog om in een andere map te zetten
    ReorderColumn(habits, { it.id }, { _, _ -> }, dragAt, dropAt) { h, _, dragHandle ->
        HabitRow(h, Modifier.padding(bottom = 6.dp), dragHandle, onEdit = { onEdit(h.id) }, onDelete = { deleteWithUndo(ctx, scope, h.id) },
            subline = searchLabel?.let { "📁 $it · " + planLabel(h, db.lang) }) { PlanToggle(h) }
    }
}

fun deleteWithUndo(ctx: android.content.Context, scope: CoroutineScope, id: String) {
    val db = AppStore.dbRaw; val name = db.habit(id)?.name(db.lang) ?: ""
    // 4.9: een kopie van een habit van een persoon is zelfstandig: verwijderen raakt de habit bij de persoon niet
    val removed = db.deleteHabit(id) ?: return
    Ui.commit(ctx)
    scope.launch {
        Ui.snack.currentSnackbarData?.dismiss()
        val r = Ui.snack.showSnackbar(t("\"$name\" verwijderd", "\"$name\" deleted"), actionLabel = t("Ongedaan maken", "Undo"), duration = SnackbarDuration.Long)
        if (r == SnackbarResult.ActionPerformed) { db.undoDelete(removed); Ui.commit(ctx) }     // herstelt ook koppelingen en meldingen
    }
}

/** Habit-kaart zonder gebaren (bijv. in lijsten elders): de gedeelde habitrij met de ronde knop. */
@Composable fun LibraryCard(h: Habit, bg: androidx.compose.ui.graphics.Color = habitBg(h)) = HabitRow(h, bg = bg) { PlanToggle(h) }

/** Ronde knop: groen + = op Vandaag zetten, rood − = eraf halen. */
@Composable fun PlanToggle(h: Habit) {
    val ctx = LocalContext.current; val db = AppStore.db
    RoundToggle(h.active, h.name(db.lang)) {
        val on = !h.active; db.setActive(h.id, on, today()); Ui.commit(ctx)
        if (on && h.time != null) Ui.askNotifPermission()
    }
}

/**
 * Habit bewerken. Geen apart Android-venster meer maar een laag over het app-scherm (net als het toevoegscherm):
 * zo krimpt de laag zeker boven het toetsenbord, schuift het venster met een actief veld naar boven en blijft Opslaan zichtbaar.
 */
@Composable fun EditHabitDialog(h: Habit, onClose: () -> Unit) {
    val close by rememberUpdatedState(onClose)
    val layer = remember(h.id) { @Composable { AppStore.db.habit(h.id)?.let { EditHabitLayer(it) { close() } } ?: Unit } }
    DisposableEffect(h.id) { Ui.overlay = layer; onDispose { if (Ui.overlay === layer) Ui.overlay = null } }
}

@Composable fun EditHabitLayer(h: Habit, onClose: () -> Unit) {
    val ctx = LocalContext.current; val p = LocalPal.current; val db = AppStore.db
    androidx.activity.compose.BackHandler(onBack = onClose)
    val imeOpen = WindowInsets.ime.getBottom(androidx.compose.ui.platform.LocalDensity.current) > 0
    // donkere achtergrond (tik = sluiten); randen én toetsenbord eraf; met toetsenbord staat het venster bovenaan
    Box(Modifier.fillMaxSize().background(androidx.compose.ui.graphics.Color.Black.copy(alpha = .45f)).clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onClose)
        .windowInsetsPadding(WindowInsets.safeDrawing).padding(16.dp), contentAlignment = if (imeOpen) Alignment.TopCenter else Alignment.Center) {
        Column(Modifier.widthIn(max = 520.dp).fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(p.bg)
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { }      // tik in het venster sluit niet
            .padding(16.dp)) {
            Body(t("Habit bewerken", "Edit habit"), 17.sp, FontWeight.Bold, Modifier.padding(bottom = 10.dp))
            var folder by remember { mutableStateOf(h.folderId) }
            HabitForm(h.name(db.lang), h.times, h.days, h.categoryId, h.goal, onCancel = onClose,
                extra = { FolderDropdown(folder) { folder = it } }, modifier = Modifier.weight(1f, fill = false)) { name, times, days, cat, goal ->
                if (db.nameTakenFor(h, name)) { Ui.fb = t("Er bestaat al een habit met die naam.", "A habit with that name already exists."); return@HabitForm }
                db.editHabit(h.id, name, times, days, cat, goal); db.setHabitFolder(h.id, folder); Ui.commit(ctx); onClose()
                if (h.active && times.isNotEmpty()) Ui.askNotifPermission()
            }
        }
    }
}

/** Mapkeuze in het bewerkscherm; "Ongesorteerd" = eruit halen. */
@Composable fun FolderDropdown(value: String?, onChange: (String?) -> Unit) {
    val db = AppStore.db; val p = LocalPal.current; var open by remember { mutableStateOf(false) }
    val current = (db.folder(value) ?: db.folders.first { it.system }).name(db.lang)
    Box {
        Row(Modifier.heightIn(min = 40.dp).clip(RoundedCornerShape(10.dp)).background(pastel(db.folder(value)?.color, p) ?: p.surface).border(1.dp, p.line, RoundedCornerShape(10.dp))
            .clickable(role = Role.DropdownList) { open = true }.semantics { contentDescription = t("Map: $current", "Folder: $current") }
            .padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Muted(t("Map: ", "Folder: "), 14.sp); SvgPaths(FOLDER, 16.dp, p.muted)
            Text(" $current", color = p.ink, fontSize = 14.sp, fontWeight = FontWeight.SemiBold); Text("  ▾", color = p.muted, fontSize = 12.sp)
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }, containerColor = p.surface) {
            // 5.0: compacte rijen (44dp, geen tussenruimte), geen rondjes; de gekozen map krijgt een klein vinkje rechts.
            // Een map met een kleur houdt zijn eigen achtergrondkleur, zoals in de rest van de app.
            val chosen = (db.folder(value) ?: db.folders.first { it.system }).id
            db.folders.forEach { f ->
                val c = pastel(f.color, p); val on = f.id == chosen
                Row(Modifier.widthIn(min = 180.dp).heightIn(min = 44.dp).then(if (c != null) Modifier.background(c) else Modifier)
                    .clickable(role = Role.Button) { open = false; onChange(f.id) }
                    .semantics { if (on) stateDescription = t("gekozen", "selected") }
                    .padding(horizontal = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(f.name(db.lang), color = p.ink, fontSize = 14.sp, fontWeight = if (on) FontWeight.SemiBold else null, maxLines = 1, overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false).padding(end = 12.dp))
                    Spacer(Modifier.weight(1f))
                    Text(if (on) "✓" else "", color = p.acc, fontSize = 14.sp, fontWeight = FontWeight.Bold, modifier = Modifier.width(16.dp))
                }
            }
        }
    }
}
