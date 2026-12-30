package app.habittracker

import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.ExperimentalFoundationApi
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
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/*
 * Taken / To-do's (4.0): eenmalige taken, alleen in Te doen en alleen voor vandaag.
 * Geen herhaling, meldingen, deadlines, prioriteiten of subtaken. Tik op het rondje = afvinken, tik op de tekst = bewerken,
 * lang indrukken = slepen. Elke nieuwe dag schuiven open taken van eerdere dagen door naar vandaag (zie Db.rollTasks); afgevinkte blijven op hun dag.
 */

/** Melding bij een ongeldige taak. */
fun taskProblemText(problem: String?): String? = when (problem) {
    "empty" -> tr("type_a_to_do_first")
    "long" -> tr("a_to_do_can_be_at", TASK_MAX)
    "dup" -> tr("this_to_do_is_already_on")
    else -> null
}

/**
 * Kop met inklappijltje (Gepland, Ongepland, Taken en Archief hebben dezelfde stijl). Rechts van de naam [badge]
 * (voortgang "2/5" of een aantal); [badgeDesc] is hoe de schermlezer dat uitspreekt.
 */
@Composable fun FoldHeader(title: String, badge: String, open: Boolean, modifier: Modifier = Modifier, actions: List<CustomAccessibilityAction> = emptyList(),
                           icon: List<String>? = null, badgeDesc: String = badge, day: Boolean = false, onToggle: () -> Unit) {
    val p = LocalPal.current
    Row(modifier.fillMaxWidth().heightIn(min = 48.dp).clip(RoundedCornerShape(10.dp))
        .clickable(interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }, indication = null, role = Role.Button) { AppStore.introAct(); onToggle() }   // geen tikanimatie; 5.6: telt voor de uitleg (H1)
        .semantics(mergeDescendants = true) {
            heading(); contentDescription = "$title, $badgeDesc"; stateDescription = if (open) tr("expanded") else tr("collapsed")
            if (actions.isNotEmpty()) customActions = actions
        }
        .padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        // 22 dec (Techpainter): in Dag op een te donkere foto wit, met een lichte schaduw
        // 30 dec: ook bijna zwart op een lichte foto in donker
        val onDark = day && Frost.clashes(p)
        val shade = if (onDark) photoShadow() else androidx.compose.ui.text.TextStyle.Default
        Text(if (open) "▾" else "▸", color = if (onDark) photoText(p.muted) else p.muted, fontSize = 16.sp, style = shade, modifier = Modifier.width(22.dp))
        // met icoon (Archief): alleen het icoon, de schermlezer zegt de naam
        if (icon != null) SvgPaths(icon, 24.dp, p.ink, 1.9f)
        else {
            // 5.13 (gelijk aan web): in Dag (To-do's, Gedaan) kleiner maar vet, of in het handschrift als dat gekozen is
            val head = DayTokens.of(AppStore.db.settings.dayView).headSp
            val hand = day && AppStore.db.settings.dayFont == DayFonts.HAND
            Text(title, color = if (onDark) photoText(p.ink, strong = true) else p.ink, style = shade, fontSize = (if (hand) Math.round(head * 1.1f).toFloat() else if (day) Math.round(head * 0.82f).toFloat() else head).sp,
                fontFamily = if (hand) DayFonts.family(DayFonts.HAND) else null, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false))
        }
        if (badge.isNotEmpty() && !day) Muted("  $badge", 13.sp)        // 5.13 (gelijk aan web): in Dag geen tellertjes naast To-do's en Gedaan
    }
}

/**
 * Het blok Taken: kop (lang indrukken = heel blok verslepen), actieve taken, plusknop onder de laatste taak, en onderaan het Archief.
 * [rowOuter] geeft per actieve taak de vaste buitenkant met het sleepgebaar, [rowInner] de laag die met de vinger meeschuift.
 */
@Composable fun TasksSection(tasks: List<Task>, date: String, all: List<Task> = tasks, iconSlot: Boolean = false, headerDrag: Modifier, headerActions: List<CustomAccessibilityAction>, rowOuter: (Task) -> Modifier, rowInner: (Task) -> Modifier) {
    val ctx = LocalContext.current; val db = AppStore.db; val today = today()
    val scope = rememberCoroutineScope(); val reduced = rememberReducedMotion()
    val canCheck = date == today          // 5.8: een to-do voor later kun je pas op die dag afvinken
    val open = db.settings.tasksOpen
    val loose = tasks.filter { it.dueTime == null }         // 5.8: alleen to-do's zonder tijd hebben een eigen volgorde
    // kop met rechts het plusje (alleen uitgeklapt); de kop zelf blijft de sleepgreep voor het hele blok
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        val doneCount = all.count { date in it.completions }          // 5.10: afgevinkte to-do's staan in Gedaan; de teller telt ze nog wel mee
        FoldHeader(tr("tasks_title"), "$doneCount/${all.size}", open, Modifier.weight(1f).then(headerDrag), headerActions,
            badgeDesc = tr("0_of_1_done", doneCount, all.size), day = true) {
            db.settings.tasksOpen = !open; if (open) Ui.taskEdit = null; Ui.commit(ctx)
        }
        // zelfde afstand tot de rand als de vinkrondjes eronder (CheckCard: 8dp), dus precies eronder uitgelijnd
        // 5.6: ook zichtbaar als Taken is ingeklapt; tikken klapt Taken dan open en begint een nieuwe taak
        Box(Modifier.padding(end = 8.dp)) { AddTaskButton { if (!db.settings.tasksOpen) { db.settings.tasksOpen = true; Ui.commit(ctx) }; Ui.taskEdit = "new" } }
    }
    // 5.13 (gelijk aan web, 19 dec): to-do's met een tijd staan tussen de geplande habits; hier alleen die zonder tijd (en een to-do die je bewerkt)
    // 30 dec (wens van Techpainter): een to-do met een tijd bewerk je op zijn eigen plek tussen de geplande habits
    if (open) tasks.filter { it.dueTime == null }.forEach { task ->
        val i = loose.indexOf(task)
        key(task.id) {
            if (Ui.taskEdit == task.id) TaskEditor(task, date)
            // 4.9: veeg → bewerken, ← verwijderen (zoals bij habits); tik op de tekst blijft ook bewerken
            else Box(rowOuter(task)) { SwipeCard(onEdit = { Ui.taskEdit = task.id }, onDelete = { deleteTask(ctx, task) }, modifier = Modifier.padding(bottom = 6.dp),
                deleteLabel = tr("delete_to_do_0", task.text)) { CheckCard(task.text, task.done, canCheck = canCheck, style = CardStyle.Task, iconSlot = iconSlot,
                modifier = rowInner(task).semantics {
                    customActions = buildList {
                        if (i > 0) add(CustomAccessibilityAction(tr("move_up")) { db.moveTask(task.id, i - 1); Ui.commit(ctx); true })
                        if (i in 0 until loose.lastIndex) add(CustomAccessibilityAction(tr("move_down")) { db.moveTask(task.id, i + 1); Ui.commit(ctx); true })
                    }
                },
                onNameClick = { Ui.taskEdit = task.id }, nameLabel = tr("edit"),
                onToggle = { db.toggleTask(task.id, today) }, onToggled = { nowDone -> DoneMove.moved(scope, "$date|task:${task.id}", nowDone, reduced); Ui.commit(ctx) },
                middle = { TaskDeadline(task); if (task.dueTime == null) TaskClock(task) else TaskTime(task) }) } }
        }
    }
    // nieuwe taak: het invoerveld komt onder de laatste taak
    if (open) {
        if (Ui.taskEdit == "new") TaskEditor(null, date)
    }
}

/** Alleen een plusje (48dp tikvlak); de schermlezer zegt "Taak toevoegen". */
@Composable private fun AddTaskButton(onClick: () -> Unit) {
    val p = LocalPal.current
    // 5.0: geen tikanimatie (geen ripple, schaal of kleurwisseling); raakvlak blijft 48dp
    Box(Modifier.size(DayTokens.of(AppStore.db.settings.dayView).touch.dp).clip(CircleShape).clickable(interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }, indication = null, role = Role.Button, onClick = onClick)
        .semantics { contentDescription = tr("add_to_do") }, contentAlignment = Alignment.Center) {
        // 5.6: Hindeloopen-blauw plusje zonder cirkel
        PlusMark(20.dp, 2.6.dp, p.acc)
    }
}

/**
 * Invoer of bewerken op de plek van de taak: tekstveld (met microfoon en, bij bewerken, prullenbak in het veld), Opslaan en Annuleren.
 * Het veld krijgt meteen focus en het toetsenbord; veld en knoppen schuiven boven het toetsenbord in beeld.
 */
@OptIn(ExperimentalFoundationApi::class, ExperimentalLayoutApi::class)
@Composable private fun TaskEditor(task: Task?, date: String) {
    val p = LocalPal.current; val ctx = LocalContext.current; val db = AppStore.db; val keyboard = LocalSoftwareKeyboardController.current
    val scope = rememberCoroutineScope()
    var text by remember { mutableStateOf(task?.text ?: "") }; var error by remember { mutableStateOf<String?>(null) }
    // 5.8: optionele tijd en de dag (vandaag of later); bij bewerken de huidige waarden
    val now = today()
    var time by remember { mutableStateOf(task?.dueTime) }
    var day by remember { mutableStateOf(task?.day ?: if (date >= now) date else now) }
    var deadline by remember { mutableStateOf(task?.deadline) }          // 5.12 (gelijk aan web): deadline naast Tijd en Dag
    val focus = remember { FocusRequester() }; val bring = remember { BringIntoViewRequester() }
    val density = androidx.compose.ui.platform.LocalDensity.current
    val ime = WindowInsets.ime.getBottom(density)
    val below = with(density) { 16.dp.toPx() }; var size by remember { mutableStateOf(androidx.compose.ui.unit.IntSize.Zero) }
    LaunchedEffect(Unit) { focus.requestFocus(); keyboard?.show() }
    // bij elke stap van het opschuivende toetsenbord opnieuw (de laatste keer als het stilstaat): veld én Opslaan volledig in beeld
    LaunchedEffect(ime, size) { delay(40); bring.bringIntoView(androidx.compose.ui.geometry.Rect(0f, 0f, size.width.toFloat(), size.height + below)) }
    fun save() {
        val problem = db.taskProblem(text, task?.id, day)
        if (problem != null) { error = taskProblemText(problem); return }
        if (task == null) db.addTask(text, day, time)?.let { it.deadline = deadline }
        else { db.editTask(task.id, text); db.setTaskTime(task.id, time); db.task(task.id)?.deadline = deadline; if (task.active) db.setTaskDay(task.id, day, now) }
        Ui.taskEdit = null; Ui.commit(ctx)
        // 5.13 (gelijk aan web, briefing 5): gepland voor een andere dag: melding met de datum en "Bekijk" (zet Dag op die dag); minstens 5 s
        if (day != date) (Ui.scope ?: scope).launch { if (Ui.toast(tr("todo_planned_for", Days.longLabel(day, now, db.lang)), tr("todo_view"), TODO_TOAST_MS)) { selectDay(day); Ui.commit(ctx) } }
    }
    val label = if (task == null) tr("new_to_do") else tr("edit_to_do")
    Column(Modifier.fillMaxWidth().padding(bottom = 6.dp).bringIntoViewRequester(bring).onSizeChanged { size = it }) {
        // 5.6: zelfde lettertype en grootte als de taken zelf; ook het label volgt Compact/Groot
        val d = DayTokens.of(db.settings.dayView)
        OutlinedTextField(text, { text = it.replace("\n", " ").take(TASK_MAX); error = null }, Modifier.fillMaxWidth().focusRequester(focus), singleLine = true,
            textStyle = androidx.compose.ui.text.TextStyle(fontFamily = dayFontFamily(db.settings.dayFont), fontSize = (d.taskSp * dayFontScale(db.settings.dayFont)).sp, color = p.ink),
            label = { Text(label, fontSize = d.labelSp.sp) }, isError = error != null,
            trailingIcon = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    SpeechMic(text, TASK_MAX, label) { text = it; error = null }
                    if (task != null) Box(Modifier.size(48.dp).clip(CircleShape).clickable(role = Role.Button) { deleteTask(ctx, task) }
                        .semantics { contentDescription = tr("delete_to_do") }, contentAlignment = Alignment.Center) { SvgPaths(TRASH, 22.dp, p.remove) }
                }
            },
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { save() }), shape = RoundedCornerShape(12.dp),
            colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = p.acc, unfocusedBorderColor = p.line, focusedTextColor = p.ink, unfocusedTextColor = p.ink, cursorColor = p.acc))
        error?.let { Text(it, color = p.remove, fontSize = 13.sp, modifier = Modifier.padding(top = 2.dp, start = 4.dp)) }
        // 5.8: tijd (met ×) en dag
        // 30 dec (wens van Techpainter): Tijd, Dag en Deadline alle drie naast elkaar, ook bij een to-do tussen de geplande habits
        FlowRow(Modifier.padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            TimeField(tr("time"), time, clearable = true) { time = it }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            if (task == null || task.active) Row(verticalAlignment = Alignment.CenterVertically) {
                Body(tr("task_day"), 14.sp, modifier = Modifier.padding(end = 6.dp))
                Box(Modifier.heightIn(min = 40.dp).clip(RoundedCornerShape(8.dp)).background(p.bg).border(androidx.compose.foundation.BorderStroke(1.dp, p.line), RoundedCornerShape(8.dp))
                    .clickable(role = Role.Button) { pickDate(ctx, day, min = now) { k -> if (k < now) Ui.fb = tr("task_day_past") else day = k } }
                    .semantics { contentDescription = tr("task_day") + " " + Days.long(day, now, db.lang) }
                    .padding(horizontal = 10.dp, vertical = 8.dp), contentAlignment = Alignment.Center) { Text(Days.label(day, now, db.lang), color = p.ink, fontSize = 15.sp) }
            }
            // deadline: klein vlaggetje naast de to-do; voorbij en nog niet af = rood
            Row(verticalAlignment = Alignment.CenterVertically) {
                Body(tr("task_deadline"), 14.sp, modifier = Modifier.padding(end = 6.dp))
                Box(Modifier.heightIn(min = 40.dp).clip(RoundedCornerShape(8.dp)).background(p.bg).border(androidx.compose.foundation.BorderStroke(1.dp, p.line), RoundedCornerShape(8.dp))
                    .clickable(role = Role.Button) { pickDate(ctx, deadline ?: day, min = now) { k -> deadline = k } }
                    .semantics { contentDescription = tr("task_deadline") + " " + (deadline?.let { Days.spoken(it, db.lang) } ?: tr("none")) }.testTag("taak-deadline")
                    .padding(horizontal = 10.dp, vertical = 8.dp), contentAlignment = Alignment.Center) { Text(deadline?.let { Days.label(it, now, db.lang) } ?: "--", color = p.ink, fontSize = 15.sp) }
                if (deadline != null) Box(Modifier.size(36.dp, 44.dp).clickable(role = Role.Button) { deadline = null }.semantics { contentDescription = tr("remove_deadline") },
                    contentAlignment = Alignment.Center) { Text("✕", color = p.muted, fontSize = 13.sp) }
            }
            }
        }
        // 5.13 (gelijk aan web): Annuleren links, Opslaan rechts
        Row(Modifier.padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Btn(tr("cancel")) { Ui.taskEdit = null }
            Btn("✓  " + tr("save"), primary = true, enabled = text.isNotBlank()) { save() }
        }
    }
}

/** 5.8: de tijd van een to-do, rechts in de rij, in de opmaak van de to-do-tekst (geen habit-stijl). */
/**
 * 5.10 (briefing 17, gelijk aan web): een afgevinkte to-do in Gedaan. Tik op het rondje = weer open; tik op de naam (alleen als hij vandaag is afgerond)
 * opent "Terug naar Taken": de afronding van vandaag verdwijnt en de to-do staat weer open bij de to-do's van vandaag, zonder tijd.
 */
@Composable fun DoneTaskRow(task: Task, date: String, iconSlot: Boolean = false) {
    val ctx = LocalContext.current; val db = AppStore.db; val now = today(); val scope = rememberCoroutineScope(); val reduced = rememberReducedMotion()
    var menu by remember { mutableStateOf(false) }
    val doneToday = date == now && now in task.completions
    CheckCard(task.text, true, canCheck = date == now && task.active, style = CardStyle.Task, iconSlot = iconSlot,
        onNameClick = if (doneToday) ({ menu = true }) else null, nameLabel = if (doneToday) task.text + ": " + tr("todo_undo_done") else null,
        onToggle = { db.toggleTask(task.id, now) }, onToggled = { nowDone -> DoneMove.moved(scope, "$date|task:${task.id}", nowDone, reduced); Ui.commit(ctx) }, middle = { TaskDeadline(task); TaskTime(task) })
    SheetHost(menu) {
        BottomSheet("gedaan-todo-menu", task.text, { menu = false }) {
            SheetAction(tr("todo_undo_done"), Modifier.testTag("todo-terug")) {
                menu = false; db.reopenTask(task.id, now); DoneMove.moved(scope, "$date|task:${task.id}", false, reduced); Ui.commit(ctx)
            }
            SheetGap(12.dp)
            WideBtn(tr("cancel_short")) { menu = false }
        }
    }
}

@Composable private fun TaskTime(task: Task) {
    val t = task.dueTime ?: return; val s = AppStore.db.settings; val d = DayTokens.of(s.dayView); val p = LocalPal.current
    Text(t, color = p.ink.copy(alpha = if (task.done) .55f else .8f), fontFamily = dayFontFamily(s.dayFont),
        fontSize = (d.taskSp * dayFontScale(s.dayFont) * .82f).sp, modifier = Modifier.padding(horizontal = 6.dp))
}

/** 5.12 (gelijk aan web): deadline klein links van het afvinkrondje, met een vlaggetje; voorbij en nog niet af = rood. */
@Composable private fun TaskDeadline(task: Task) {
    val dl = task.deadline ?: return; val p = LocalPal.current; val now = today(); val lang = AppStore.db.lang
    val late = !task.done && dl < now
    Row(Modifier.padding(start = 6.dp, end = 4.dp).semantics(mergeDescendants = true) { contentDescription = tr(if (late) "deadline_passed_0" else "deadline_0", Days.spoken(dl, lang)) }
        .testTag("taak-deadline-label"), verticalAlignment = Alignment.CenterVertically) {
        val c = if (late) p.remove else p.muted
        SvgPaths(listOf("M6 21V4M6 4h10l-2 4 2 4H6"), 12.dp, c, 2f)
        Text(Days.label(dl, now, lang), color = c, fontSize = 12.sp, lineHeight = 16.sp, fontWeight = if (late) FontWeight.Bold else FontWeight.Medium, maxLines = 1,
            modifier = Modifier.padding(start = 3.dp))
    }
}

/** Prullenbak in het bewerkveld of vegen naar links: taak direct weg (4.9: zonder melding of Ongedaan maken). */
private fun deleteTask(ctx: android.content.Context, task: Task) {
    AppStore.dbRaw.deleteTask(task.id) ?: return
    Ui.taskEdit = null; Ui.commit(ctx)
}

/** Prullenbak (24-raster). */
val TRASH = listOf("M4.5 7h15", "M9.5 7V4.5h5V7", "M6.5 7l.9 12.2a1.5 1.5 0 0 0 1.5 1.3h6.2a1.5 1.5 0 0 0 1.5-1.3L17.5 7", "M10.2 10.5v6.5M13.8 10.5v6.5")

/** Archief (24-raster): doos met deksel en handgreep. */
val ARCHIVE = listOf("M3.5 4.5h17v4.5h-17z", "M5 9v9.5a1.5 1.5 0 0 0 1.5 1.5h11a1.5 1.5 0 0 0 1.5-1.5V9", "M10 12.5h4")
/** Terugzetten uit het archief: doos met pijl omhoog. */
val UNARCHIVE = listOf("M3.5 4.5h17v4.5h-17z", "M5 9v9.5a1.5 1.5 0 0 0 1.5 1.5h11a1.5 1.5 0 0 0 1.5-1.5V9", "M12 17.5v-6", "M9.5 14l2.5-2.5 2.5 2.5")

/** 5.13 (gelijk aan web, 19 dec): klokje met plus bij een to-do zonder tijd; een tijd kiezen zet hem tussen de geplande habits. */
@Composable private fun TaskClock(task: Task) {
    val p = LocalPal.current; val ctx = LocalContext.current
    Box(Modifier.size(48.dp).clip(CircleShape).clickable(role = Role.Button) { pickTime(ctx, null) { tm -> AppStore.db.setTaskTime(task.id, tm); Ui.commit(ctx) } }
        .semantics { contentDescription = tr("add_time") + ": " + task.text }.testTag("taak-klok"), contentAlignment = Alignment.Center) {
        SvgPaths(CLOCK_PLUS, 20.dp, p.muted, 1.7f)
    }
}

/** 5.13 (gelijk aan web, 19 dec): een to-do met een tijd tussen de geplande habits: kleinere tekst, chip To-do en de tijd (tik = andere tijd). */
@Composable fun TimedTask(task: Task, date: String, iconSlot: Boolean = false) {
    val p = LocalPal.current; val ctx = LocalContext.current; val db = AppStore.db; val now = today()
    val scope = rememberCoroutineScope(); val reduced = rememberReducedMotion(); val view = androidx.compose.ui.platform.LocalView.current
    // 30 dec (wens van Techpainter): ook een to-do met een tijd verwijder je met naar links vegen, met Ongedaan maken
    val remove = {
        val removed = AppStore.dbRaw.deleteTask(task.id)
        if (removed != null) {
            Ui.taskEdit = null; Ui.commit(ctx); Feedback.haptic(view)
            (Ui.scope ?: scope).launch { if (Ui.toast(tr("0_deleted", task.text), tr("undo"), TODAY_TOAST_MS)) { AppStore.dbRaw.undoDeleteTask(removed); Ui.commit(ctx) } }
        }
        Unit
    }
    // 30 dec (wens van Techpainter): bewerken op de plek zelf (tik op de tekst of naar rechts vegen)
    if (Ui.taskEdit == task.id) { Box(Modifier.padding(horizontal = 2.dp, vertical = 6.dp)) { TaskEditor(task, date) }; return }
    SwipeCard({ Ui.taskEdit = task.id }, { remove() }, Modifier.semantics { customActions = listOf(androidx.compose.ui.semantics.CustomAccessibilityAction(tr("delete_0", task.text)) { remove(); true }) }.testTag("geplande-taak-veeg"),
        deleteLabel = tr("delete_0", task.text), deleteText = tr("delete"), radius = 0.dp, bottomGap = 0.dp) {
    CheckCard(task.text, task.done, canCheck = date == now, style = CardStyle.Plain, small = true      /* 22 dec (Techpainter): met hetzelfde verloop als de habits */, iconSlot = iconSlot      /* 22 dec: de naam op één lijn met de habits en afspraken */, modifier = Modifier.testTag("geplande-taak"),
        onNameClick = { Ui.taskEdit = task.id; Ui.commit(ctx) }, nameLabel = tr("edit"),
        onToggle = { db.toggleTask(task.id, now) }, onToggled = { nowDone -> DoneMove.moved(scope, "$date|task:${task.id}", nowDone, reduced); Ui.commit(ctx) }) {
        TaskDeadline(task)
        RowChip(tr("chip_todo"))
        // 22 dec: even breed als de tijd van een afspraak, zodat To-do en Cal op één lijn staan
        // 22 dec (wens van Techpainter): de chip iets naar links, zodat de tijd op één regel in het midden staat
        Box(Modifier.heightIn(min = 48.dp).width(56.dp).clip(RoundedCornerShape(8.dp)).clickable(role = Role.Button) { pickTime(ctx, task.dueTime) { tm -> db.setTaskTime(task.id, tm); Ui.commit(ctx) } }
            .semantics { contentDescription = tr("change_time_0", task.dueTime ?: "") }.padding(end = 4.dp), contentAlignment = Alignment.CenterEnd) {
            Text(task.dueTime ?: "", color = p.muted, fontSize = 13.sp, lineHeight = 18.sp, maxLines = 1, softWrap = false)
        }
    }
    }
}

/** 5.13 (gelijk aan web): zo lang blijft "Gepland voor …" minstens staan. */
const val TODO_TOAST_MS = 5000L
