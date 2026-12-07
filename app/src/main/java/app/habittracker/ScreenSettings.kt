package app.habittracker

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextOverflow
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings as AndroidSettings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.foundation.border
import androidx.compose.foundation.background
import kotlinx.coroutines.launch
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.SnackbarDuration
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.time.LocalDate

/** Instellingen: taal, Meldingen, Categorieën, Exporteren/Importeren. */
@Composable fun SettingsScreen() {
    val ctx = LocalContext.current; val db = AppStore.db
    CategoriesCard()                                          // Categorieën bovenaan
    Card {
        Heading(t("Weergave", "Appearance"))
        ThemeChoice(db.settings.theme) { db.settings.theme = it; Ui.commit(ctx) }       // werkt direct, zonder herstart
        // 5.4: icoongrootte en tekstgrootte, alleen voor het tabblad Dag
        SizeChoice(t("Icoongrootte", "Icon size"), t("Voor de iconen bij habits in Dag.", "For the icons next to habits in Day."), db.settings.iconSize, "icoongrootte") { db.settings.iconSize = it; Ui.commit(ctx) }
        SizeChoice(t("Tekstgrootte dagplanning", "Day planner text size"), t("Geldt alleen voor het tabblad Dag (habits en to-do's). Klein = meer op het scherm, Groot = beter leesbaar.",
            "Only for the Day tab (habits and to-dos). Small = more on screen, Large = easier to read."), db.settings.dayText, "tekstgrootte") { db.settings.dayText = it; Ui.commit(ctx) }
    }
    Card {
        Heading(t("Taal", "Language"))
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Chip("Nederlands", db.lang == "nl") { db.setLang("nl"); Ui.commit(ctx) }
            Chip("English", db.lang == "en") { db.setLang("en"); Ui.commit(ctx) }
        }
    }
    NotificationsCard(); DataCard(); RestoreCard()
}

/** 5.4: Klein of Groot, als twee knoppen naast elkaar (zelfde stijl als de taalkeuze). */
@Composable private fun SizeChoice(title: String, note: String, cur: String, tag: String, onPick: (String) -> Unit) {
    Body(title, 15.sp, FontWeight.SemiBold, Modifier.padding(top = 14.dp, bottom = 6.dp))
    Row(Modifier.testTag(tag), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Chip(t("Klein", "Small"), cur == "small") { onPick("small") }
        Chip(t("Groot", "Large"), cur != "small") { onPick("large") }
    }
    Muted(note, 12.sp, Modifier.padding(top = 4.dp))
}

/**
 * 5.4: helemaal onderaan: de oorspronkelijke bekende personen en hun habits terugzetten. Eerst een bevestiging.
 * Eigen personen en habits, Habits, planning, afvinkingen, categorieën, mappen en instellingen blijven zoals ze zijn.
 */
@Composable private fun RestoreCard() {
    val ctx = LocalContext.current; val db = AppStore.db
    var ask by remember { mutableStateOf(false) }
    Card {
        Heading(t("Standaardinhoud", "Default content"))
        Muted(t("Spijt van aanpassingen aan de bekende personen in Inspiratie? Zet ze terug zoals ze bij de app zaten.",
            "Regret changes to the well-known people in Inspiration? Put them back the way they came with the app."), 12.sp, Modifier.padding(bottom = 8.dp))
        Btn(t("Herstel standaardinhoud", "Restore default content")) { ask = true }
    }
    if (ask) AlertDialog(onDismissRequest = { ask = false },
        title = { Text(t("Standaardinhoud herstellen?", "Restore default content?")) },
        text = { Text(t("De oorspronkelijke personen in Inspiratie en hun standaardhabits worden teruggezet: naam, omschrijving, icoon, dagen en tijden. Ook personen en habits die je had verwijderd, komen terug.\n\nWat je zelf hebt gemaakt blijft staan: eigen personen, eigen habits, je Habits, je planning, je afgevinkte habits, categorieën, mappen en instellingen.",
            "The original people in Inspiration and their default habits are put back: name, description, icon, days and times. People and habits you deleted come back too.\n\nEverything you made yourself stays: your own people and habits, your Habits, your schedule, your ticked habits, categories, folders and settings.")) },
        confirmButton = { TextButton(onClick = { db.restoreDefaults(); Ui.commit(ctx); ask = false
            Ui.fb = t("Standaardinhoud hersteld. Je eigen inhoud en voortgang zijn bewaard.", "Default content restored. Your own content and progress are kept.") }) { Text(t("Herstellen", "Restore")) } },
        dismissButton = { TextButton(onClick = { ask = false }) { Text(t("Annuleren", "Cancel")) } })
}
private operator fun <T> List<T>.component5() = this[4]

@Composable private fun NotificationsCard() {
    val ctx = LocalContext.current; val db = AppStore.db
    Card {
        Heading(t("Meldingen", "Notifications"))
        SwitchLine(t("Pauze", "Pause"), t("Even rust: geen meldingen, geluiden of pop-ups. Er verandert niets aan je habits. Gemiste meldingen komen niet alsnog.",
            "A moment of rest: no notifications, sounds or pop-ups. Nothing changes in your habits. Missed reminders are not sent afterwards."), db.settings.paused) { on ->
            Planner.setPaused(db, AppStore.rt, on, System.currentTimeMillis()); Ui.commit(ctx)
            Ui.fb = if (on) t("Pauze staat aan.", "Pause is on.") else t("Meldingen komen weer volgens de planning.", "Reminders follow your plan again.")
        }
        SwitchLine(t("Geluid bij afvinken", "Sound when ticking off"), t("Een kort, zacht doorstreepgeluid bij \"Gedaan\". Volgt het volume en de stille modus van je telefoon.",
            "A short, soft strike-through sound on \"Done\". Follows your phone's volume and silent mode."), db.settings.sound) { on ->
            db.settings.sound = on; Ui.commit(ctx)
        }
        Muted(t("Een habit krijgt een melding als hij gepland is (groene +) en een tijdstip heeft, op zijn weekdagen. Dat stel je in bij Habits.",
            "A habit gets a reminder when it is planned (green +) and has a time, on its weekdays. You set that in Habits."), 12.sp, Modifier.padding(top = 4.dp, bottom = 6.dp))
        val can = Reminders.canPost(ctx)
        Btn(t("Test geluid", "Test sound")) {
            if (can) Reminders.testNotice(ctx) else { Ui.askNotifPermission(); Ui.fb = t("Sta eerst meldingen toe.", "Allow notifications first.") }
        }
        if (!can) {
            Muted(t("Meldingen zijn nog niet toegestaan. Tot die tijd zie je herinneringen alleen in de app.", "Notifications are not allowed yet. Until then you only see reminders in the app."), 12.sp, Modifier.padding(top = 8.dp))
            Row(Modifier.padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                if (Build.VERSION.SDK_INT >= 33) Btn(t("Toestemming geven", "Allow")) { Ui.askNotifPermission() }
                Btn(t("Instellingen openen", "Open settings")) { ctx.startActivity(Intent(AndroidSettings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(AndroidSettings.EXTRA_APP_PACKAGE, ctx.packageName)) }
            }
        }
        if (Build.VERSION.SDK_INT >= 31 && !Reminders.canExact(ctx)) {
            Muted(t("Herinneringen kunnen nu een paar minuten later komen. Voor precieze tijden: sta \"Wekkers en herinneringen\" toe.",
                "Reminders may now arrive a few minutes late. For exact times, allow \"Alarms & reminders\"."), 12.sp, Modifier.padding(top = 8.dp))
            Btn(t("Precieze tijden toestaan", "Allow exact times"), modifier = Modifier.padding(top = 6.dp)) {
                ctx.startActivity(Intent(AndroidSettings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:" + ctx.packageName)))
            }
        }
    }
}

/**
 * Categorieën: veeg naar rechts = naam inline bewerken (✓ en Annuleren), veeg naar links = knop "Verwijderen".
 * Bij verwijderen krijgen de habits "Geen categorie"; de habits zelf blijven bestaan (ongedaan maken kan).
 */
@Composable private fun CategoriesCard() {
    val ctx = LocalContext.current; val p = LocalPal.current; val db = AppStore.db; val scope = rememberCoroutineScope()
    var newName by remember { mutableStateOf("") }
    var editId by remember { mutableStateOf<String?>(null) }; var editName by remember { mutableStateOf("") }
    val field = OutlinedTextFieldDefaults.colors(focusedBorderColor = p.acc, unfocusedBorderColor = p.line, focusedTextColor = p.ink, unfocusedTextColor = p.ink)
    Card {
        Heading(t("Categorieën", "Categories"))
        Muted(t("Tik op het rondje voor een icoon. Veeg naar rechts om te hernoemen, naar links om te verwijderen.", "Tap the circle for an icon. Swipe right to rename, left to delete."), 12.sp, Modifier.padding(bottom = 6.dp))
        db.categories.toList().forEach { c -> key(c.id) {
            if (editId == c.id) Column(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                OutlinedTextField(editName, { editName = it.take(40) }, Modifier.aboveKeyboard().fillMaxWidth(), singleLine = true, label = { Text(t("Naam", "Name")) },
                    trailingIcon = { SpeechMic(editName, 40, t("Naam van de categorie", "Category name")) { editName = it } },
                    shape = RoundedCornerShape(10.dp), colors = field)
                Row(Modifier.padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Btn("✓  " + t("Bevestigen", "Confirm"), primary = true, enabled = editName.isNotBlank(), modifier = Modifier.weight(1f)) {
                        if (db.renameCategory(c.id, editName)) { editId = null; Ui.commit(ctx) } else Ui.fb = t("Die naam bestaat al of is leeg.", "That name already exists or is empty.")
                    }
                    Btn(t("Annuleren", "Cancel"), modifier = Modifier.weight(1f)) { editId = null }
                }
            } else SwipeCard(onEdit = { editId = c.id; editName = c.name(db.lang) }, onDelete = {
                val name = c.name(db.lang); val removed = db.deleteCategory(c.id, null) ?: return@SwipeCard
                Ui.resetFilters(c.id); Ui.commit(ctx)
                scope.launch {
                    Ui.snack.currentSnackbarData?.dismiss()
                    if (Ui.snack.showSnackbar(t("Categorie \"$name\" verwijderd. De habits staan nu op Geen categorie.", "Category \"$name\" deleted. Its habits now have no category."),
                            t("Ongedaan maken", "Undo"), duration = SnackbarDuration.Long) == SnackbarResult.ActionPerformed) { db.undoDeleteCategory(removed); Ui.commit(ctx) }
                }
            }, modifier = Modifier.padding(vertical = 3.dp), deleteLabel = t("Verwijder categorie ${c.name(db.lang)}", "Delete category ${c.name(db.lang)}")) {
                Row(Modifier.fillMaxWidth().heightIn(min = 52.dp).clip(RoundedCornerShape(12.dp)).background(p.surface).border(1.dp, p.line, RoundedCornerShape(12.dp))
                    .padding(start = 2.dp, end = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    // icoon kiezen met de emoji-kiezer van Android (zichtbaar in het filter van de habitlijst)
                    EmojiButton(c.emoji, "", t("Icoon voor ${c.name(db.lang)}", "Icon for ${c.name(db.lang)}"), size = 34, clearable = true,
                        onPick = { e -> c.emoji = e; Ui.commit(ctx) })
                    Body(c.name(db.lang), 15.sp, modifier = Modifier.weight(1f))
                    val n = db.categoryUsage(c.id); Muted(if (n == 1) t("1 habit", "1 habit") else t("$n habits", "$n habits"), 12.sp)
                }
            }
        } }
        Row(Modifier.padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(newName, { newName = it.take(40) }, Modifier.aboveKeyboard().weight(1f), singleLine = true, placeholder = { Text("+ " + t("Nieuwe categorie", "New category")) },
                trailingIcon = { SpeechMic(newName, 40, t("Nieuwe categorie", "New category")) { newName = it } },
                shape = RoundedCornerShape(10.dp), colors = field)
            Btn("✓", primary = true, enabled = newName.isNotBlank(), modifier = Modifier.padding(start = 6.dp).semantics { contentDescription = t("Categorie toevoegen", "Add category") }) {
                if (db.addCategory(newName) != null) { newName = ""; Ui.commit(ctx) } else Ui.fb = t("Die categorie bestaat al.", "That category already exists.")
            }
        }
    }
}

@Composable private fun DataCard() {
    val ctx = LocalContext.current; val db = AppStore.db
    var pending by remember { mutableStateOf<Db?>(null) }
    val exporter = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) try { ctx.contentResolver.openOutputStream(uri)?.use { it.write(Json.exportText(AppStore.dbRaw).toByteArray()) }; Ui.fb = t("Export bewaard.", "Export saved.") }
        catch (e: Exception) { Ui.fb = t("Het bewaren is niet gelukt.", "Saving failed.") }
    }
    val importer = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        val d = try { ctx.contentResolver.openInputStream(uri)?.use { it.readBytes().decodeToString() }?.let(Json::parseImport) } catch (e: Exception) { null }
        if (d == null) Ui.fb = t("Dit bestand kan niet worden geïmporteerd. Kies een exportbestand van deze app.", "This file can't be imported. Choose an export file from this app.") else pending = d
    }
    Card {
        Heading(t("Exporteren / Importeren", "Export / Import"))
        Muted(t("Met habits, categorieën, personen, dagritmes en afvinkgeschiedenis. Oude exports kun je ook importeren.",
            "Includes habits, categories, people, daily rhythms and tick history. Old exports can be imported too."), 12.sp, Modifier.padding(bottom = 8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Btn(t("Exporteren", "Export")) { exporter.launch("crosshabit-" + LocalDate.now() + ".json") }
            Btn(t("Importeren", "Import")) { importer.launch(arrayOf("application/json", "text/plain", "application/octet-stream")) }
        }
        Muted(t("Je gegevens staan alleen op dit apparaat en werken ook zonder internet.", "Your data stays on this device and works offline."), 12.sp, Modifier.padding(top = 8.dp))
    }
    pending?.let { d ->
        AlertDialog(onDismissRequest = { pending = null },
            text = { Text(t("${d.habits.count { it.active }} geplande habits importeren? Dit vervangt je huidige gegevens.", "Import ${d.habits.count { it.active }} planned habits? This replaces your current data.")) },
            confirmButton = { TextButton(onClick = { AppStore.replaceDb(d); AppStore.rt.cursor = System.currentTimeMillis(); Ui.filters.keys.toList().forEach { Ui.filters[it] = ALL }
                Ui.commit(ctx); Ui.fb = t("Geïmporteerd.", "Imported."); pending = null }) { Text(t("Importeren", "Import")) } },
            dismissButton = { TextButton(onClick = { pending = null }) { Text(t("Annuleren", "Cancel")) } })
    }
}

/** Weergave als drie knoppen naast elkaar (Licht, Donker, Auto) met icoon; de gekozen knop is gevuld. Eronder wat er gekozen is. */
@Composable private fun ThemeChoice(cur: String, onPick: (String) -> Unit) {
    val p = LocalPal.current
    // waarde, korte naam, volledige naam, uitleg, icoon
    val opts = listOf(
        listOf("light", t("Licht", "Light"), t("Licht", "Light"), t("Altijd beige.", "Always beige.")),
        listOf("dark", t("Donker", "Dark"), t("Donker", "Dark"), t("Altijd donker.", "Always dark.")),
        listOf("auto", t("Auto", "Auto"), t("Automatisch", "Automatic"), t("Volgt Android: donker als de donkere modus of de zuinige stand aan staat, anders beige.", "Follows Android: dark when dark theme or battery saver is on, otherwise beige.")))
    val icons = mapOf("light" to SUN, "dark" to MOON, "auto" to MONITOR)
    Row(Modifier.fillMaxWidth().padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        opts.forEach { (v, short, full, _) ->
            val sel = v == cur; val fg = if (sel) p.bg else p.ink
            Row(Modifier.weight(1f).heightIn(min = 48.dp).clip(RoundedCornerShape(24.dp)).background(if (sel) p.ink else Color.Transparent)
                .border(1.5.dp, if (sel) p.ink else p.line, RoundedCornerShape(24.dp))
                .clickable(role = Role.RadioButton) { onPick(v) }
                .semantics(mergeDescendants = true) { contentDescription = full; stateDescription = if (sel) t("gekozen", "selected") else t("niet gekozen", "not selected") }
                .padding(horizontal = 8.dp, vertical = 10.dp), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                SvgPaths(icons.getValue(v), 20.dp, fg, 1.8f)
                Text(short, color = fg, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(start = 6.dp))
            }
        }
    }
    val chosen = opts.firstOrNull { it[0] == cur } ?: opts.last()
    Muted(t("Geselecteerd: ", "Selected: ") + chosen[2], 13.sp, Modifier.padding(top = 8.dp))
    Muted(chosen[3], 12.sp)
}

/** Zon, maan en scherm (24-raster) voor de weergavekeuze. */
val SUN = listOf("M12 8.5a3.5 3.5 0 1 0 0 7a3.5 3.5 0 1 0 0-7z", "M12 3v2M12 19v2M3 12h2M19 12h2M5.6 5.6l1.4 1.4M17 17l1.4 1.4M5.6 18.4L7 17M17 7l1.4-1.4")
val MOON = listOf("M19.5 14.5A7.5 7.5 0 0 1 9.5 4.5a7.5 7.5 0 1 0 10 10z")
val MONITOR = listOf("M4 5h16a1 1 0 0 1 1 1v9a1 1 0 0 1-1 1H4a1 1 0 0 1-1-1V6a1 1 0 0 1 1-1z", "M9 20h6M12 16v4")
