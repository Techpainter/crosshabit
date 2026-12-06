package app.habittracker

import androidx.compose.foundation.ExperimentalFoundationApi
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
 * lang indrukken = slepen. Elke nieuwe dag gaan de taken van eerdere dagen naar het Archief (zie Db.archiveTasks).
 */

/** Melding bij een ongeldige taak. */
fun taskProblemText(problem: String?): String? = when (problem) {
    "empty" -> t("Typ eerst een taak.", "Type a to-do first.")
    "long" -> t("Een taak mag maximaal $TASK_MAX tekens zijn.", "A to-do can be at most $TASK_MAX characters.")
    "dup" -> t("Deze taak staat al in je lijst.", "This to-do is already on your list.")
    else -> null
}

/**
 * Kop met inklappijltje (Gepland, Ongepland, Taken en Archief hebben dezelfde stijl). Rechts van de naam [badge]
 * (voortgang "2/5" of een aantal); [badgeDesc] is hoe de schermlezer dat uitspreekt.
 */
@Composable fun FoldHeader(title: String, badge: String, open: Boolean, modifier: Modifier = Modifier, actions: List<CustomAccessibilityAction> = emptyList(),
                           icon: List<String>? = null, badgeDesc: String = badge, onToggle: () -> Unit) {
    val p = LocalPal.current
    Row(modifier.fillMaxWidth().heightIn(min = 48.dp).clip(RoundedCornerShape(10.dp))
        .clickable(interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }, indication = null, role = Role.Button, onClick = onToggle)   // geen tikanimatie
        .semantics(mergeDescendants = true) {
            heading(); contentDescription = "$title, $badgeDesc"; stateDescription = if (open) t("uitgeklapt", "expanded") else t("ingeklapt", "collapsed")
            if (actions.isNotEmpty()) customActions = actions
        }
        .padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(if (open) "▾" else "▸", color = p.muted, fontSize = 16.sp, modifier = Modifier.width(22.dp))
        // met icoon (Archief): alleen het icoon, de schermlezer zegt de naam
        if (icon != null) SvgPaths(icon, 24.dp, p.ink, 1.9f)
        else Text(title, color = p.ink, fontSize = 18.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
        Muted("  $badge", 13.sp)
    }
}

/**
 * Het blok Taken: kop (lang indrukken = heel blok verslepen), actieve taken, plusknop onder de laatste taak, en onderaan het Archief.
 * [rowOuter] geeft per actieve taak de vaste buitenkant met het sleepgebaar, [rowInner] de laag die met de vinger meeschuift.
 */
@Composable fun TasksSection(tasks: List<Task>, headerDrag: Modifier, headerActions: List<CustomAccessibilityAction>, rowOuter: (Task) -> Modifier, rowInner: (Task) -> Modifier) {
    val ctx = LocalContext.current; val db = AppStore.db; val today = today()
    val open = db.settings.tasksOpen
    // kop met rechts het plusje (alleen uitgeklapt); de kop zelf blijft de sleepgreep voor het hele blok
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        val doneCount = tasks.count { it.done }
        FoldHeader(str(R.string.tasks_title), "$doneCount/${tasks.size}", open, Modifier.weight(1f).then(headerDrag), headerActions,
            badgeDesc = t("$doneCount van ${tasks.size} gedaan", "$doneCount of ${tasks.size} done")) {
            db.settings.tasksOpen = !open; if (open) Ui.taskEdit = null; Ui.commit(ctx)
        }
        // zelfde afstand tot de rand als de vinkrondjes eronder (CheckCard: 8dp), dus precies eronder uitgelijnd
        if (open) Box(Modifier.padding(end = 8.dp)) { AddTaskButton { Ui.taskEdit = "new" } }
    }
    if (open) tasks.forEachIndexed { i, task ->
        key(task.id) {
            if (Ui.taskEdit == task.id) TaskEditor(task)
            // 4.9: veeg → bewerken, ← verwijderen (zoals bij habits); tik op de tekst blijft ook bewerken
            else Box(rowOuter(task)) { SwipeCard(onEdit = { Ui.taskEdit = task.id }, onDelete = { deleteTask(ctx, task) },
                deleteLabel = t("Verwijder taak ${task.text}", "Delete to-do ${task.text}")) { CheckCard(task.text, task.done, canCheck = true, style = CardStyle.Task,
                modifier = rowInner(task).semantics {
                    customActions = buildList {
                        if (i > 0) add(CustomAccessibilityAction(t("Omhoog verplaatsen", "Move up")) { db.moveTask(task.id, i - 1); Ui.commit(ctx); true })
                        if (i < tasks.lastIndex) add(CustomAccessibilityAction(t("Omlaag verplaatsen", "Move down")) { db.moveTask(task.id, i + 1); Ui.commit(ctx); true })
                    }
                },
                onNameClick = { Ui.taskEdit = task.id }, nameLabel = t("Bewerken", "Edit"),
                onToggle = { db.toggleTask(task.id) }, onToggled = { Ui.commit(ctx) }) } }
        }
    }
    // nieuwe taak: het invoerveld komt onder de laatste taak
    if (open) {
        if (Ui.taskEdit == "new") TaskEditor(null)
        val archived = db.archivedTasks()
        if (archived.isNotEmpty()) {
            val aOpen = db.settings.archiveOpen
            FoldHeader(str(R.string.tasks_archive), "${archived.size}", aOpen, Modifier.padding(top = 8.dp), icon = ARCHIVE) { db.settings.archiveOpen = !aOpen; Ui.commit(ctx) }
            if (aOpen) archived.forEach { task -> key("a:" + task.id) { ArchivedRow(task, today) } }
        }
    }
}

/** Alleen een plusje (48dp tikvlak); de schermlezer zegt "Taak toevoegen". */
@Composable private fun AddTaskButton(onClick: () -> Unit) {
    val p = LocalPal.current
    Box(Modifier.size(48.dp).clip(CircleShape).clickable(role = Role.Button, onClick = onClick)
        .semantics { contentDescription = t("Taak toevoegen", "Add to-do") }, contentAlignment = Alignment.Center) {
        Box(Modifier.size(30.dp).clip(CircleShape).border(2.dp, p.acc, CircleShape), contentAlignment = Alignment.Center) {
            Text("+", color = p.chipText, fontSize = 20.sp, fontWeight = FontWeight.Bold, lineHeight = 20.sp)
        }
    }
}

/** Archiefregel: zelfde vinkstijl (alleen tonen), gedaan = doorgestreept en lichter, en een duidelijke knop om terug te zetten. */
@Composable private fun ArchivedRow(task: Task, today: String) {
    val ctx = LocalContext.current; val db = AppStore.db; val p = LocalPal.current
    CheckCard(task.text, task.done, canCheck = false, style = CardStyle.Archived, onToggle = null) {
        // klein archiefdoosje met pijl omhoog: terug naar vandaag
        Box(Modifier.size(48.dp).clip(CircleShape).clickable(role = Role.Button) {
                db.reactivateTask(task.id, today); Ui.commit(ctx)
                Ui.fb = t("\"${task.text}\" staat weer bij Taken.", "\"${task.text}\" is back in To-do's.")
            }.semantics { contentDescription = t("${task.text} terugzetten naar vandaag", "Restore ${task.text} to today") }, contentAlignment = Alignment.Center) {
            SvgPaths(UNARCHIVE, 22.dp, p.chipText, 1.8f)
        }
    }
}

/**
 * Invoer of bewerken op de plek van de taak: tekstveld (met microfoon en, bij bewerken, prullenbak in het veld), Opslaan en Annuleren.
 * Het veld krijgt meteen focus en het toetsenbord; veld en knoppen schuiven boven het toetsenbord in beeld.
 */
@OptIn(ExperimentalFoundationApi::class, ExperimentalLayoutApi::class)
@Composable private fun TaskEditor(task: Task?) {
    val p = LocalPal.current; val ctx = LocalContext.current; val db = AppStore.db; val keyboard = LocalSoftwareKeyboardController.current
    var text by remember { mutableStateOf(task?.text ?: "") }; var error by remember { mutableStateOf<String?>(null) }
    val focus = remember { FocusRequester() }; val bring = remember { BringIntoViewRequester() }
    val density = androidx.compose.ui.platform.LocalDensity.current
    val ime = WindowInsets.ime.getBottom(density)
    val below = with(density) { 16.dp.toPx() }; var size by remember { mutableStateOf(androidx.compose.ui.unit.IntSize.Zero) }
    LaunchedEffect(Unit) { focus.requestFocus(); keyboard?.show() }
    // bij elke stap van het opschuivende toetsenbord opnieuw (de laatste keer als het stilstaat): veld én Opslaan volledig in beeld
    LaunchedEffect(ime, size) { delay(40); bring.bringIntoView(androidx.compose.ui.geometry.Rect(0f, 0f, size.width.toFloat(), size.height + below)) }
    fun save() {
        val problem = db.taskProblem(text, task?.id)
        if (problem != null) { error = taskProblemText(problem); return }
        if (task == null) db.addTask(text, today()) else db.editTask(task.id, text)
        Ui.taskEdit = null; Ui.commit(ctx)
    }
    val label = if (task == null) t("Nieuwe taak", "New to-do") else t("Taak bewerken", "Edit to-do")
    Column(Modifier.fillMaxWidth().padding(bottom = 6.dp).bringIntoViewRequester(bring).onSizeChanged { size = it }) {
        OutlinedTextField(text, { text = it.replace("\n", " ").take(TASK_MAX); error = null }, Modifier.fillMaxWidth().focusRequester(focus), singleLine = true,
            label = { Text(label) }, isError = error != null,
            trailingIcon = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    SpeechMic(text, TASK_MAX, label) { text = it; error = null }
                    if (task != null) Box(Modifier.size(48.dp).clip(CircleShape).clickable(role = Role.Button) { deleteTask(ctx, task) }
                        .semantics { contentDescription = t("Taak verwijderen", "Delete to-do") }, contentAlignment = Alignment.Center) { SvgPaths(TRASH, 22.dp, p.remove) }
                }
            },
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { save() }), shape = RoundedCornerShape(12.dp),
            colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = p.acc, unfocusedBorderColor = p.line, focusedTextColor = p.ink, unfocusedTextColor = p.ink, cursorColor = p.acc))
        error?.let { Text(it, color = p.remove, fontSize = 13.sp, modifier = Modifier.padding(top = 2.dp, start = 4.dp)) }
        Row(Modifier.padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Btn("✓  " + t("Opslaan", "Save"), primary = true, enabled = text.isNotBlank()) { save() }
            Btn(t("Annuleren", "Cancel")) { Ui.taskEdit = null }
        }
    }
}

/** Prullenbak in het bewerkveld: taak weg, met "Ongedaan maken". */
private fun deleteTask(ctx: android.content.Context, task: Task) {
    val db = AppStore.dbRaw; val removed = db.deleteTask(task.id) ?: return
    Ui.taskEdit = null; Ui.commit(ctx)
    Ui.scope?.launch {
        Ui.snack.currentSnackbarData?.dismiss()
        if (Ui.snack.showSnackbar(t("Taak \"${task.text}\" verwijderd.", "To-do \"${task.text}\" deleted."), t("Ongedaan maken", "Undo"), duration = SnackbarDuration.Long) == SnackbarResult.ActionPerformed) {
            db.undoDeleteTask(removed); Ui.commit(ctx)
        }
    }
}

/** Prullenbak (24-raster). */
val TRASH = listOf("M4.5 7h15", "M9.5 7V4.5h5V7", "M6.5 7l.9 12.2a1.5 1.5 0 0 0 1.5 1.3h6.2a1.5 1.5 0 0 0 1.5-1.3L17.5 7", "M10.2 10.5v6.5M13.8 10.5v6.5")

/** Archief (24-raster): doos met deksel en handgreep. */
val ARCHIVE = listOf("M3.5 4.5h17v4.5h-17z", "M5 9v9.5a1.5 1.5 0 0 0 1.5 1.5h11a1.5 1.5 0 0 0 1.5-1.5V9", "M10 12.5h4")
/** Terugzetten uit het archief: doos met pijl omhoog. */
val UNARCHIVE = listOf("M3.5 4.5h17v4.5h-17z", "M5 9v9.5a1.5 1.5 0 0 0 1.5 1.5h11a1.5 1.5 0 0 0 1.5-1.5V9", "M12 17.5v-6", "M9.5 14l2.5-2.5 2.5 2.5")
