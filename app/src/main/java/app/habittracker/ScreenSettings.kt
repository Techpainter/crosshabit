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
import androidx.compose.material3.ButtonDefaults
import androidx.compose.foundation.Canvas
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.time.LocalDate

/** Instellingen: taal, Meldingen, Categorieën, Exporteren/Importeren. */
@Composable fun SettingsScreen() {
    val ctx = LocalContext.current; val db = AppStore.db
    CategoriesCard()                                          // Categorieën bovenaan
    Card {
        Heading(tr("appearance"))
        ThemeChoice(db.settings.theme) { db.settings.theme = it; Ui.commit(ctx) }       // werkt direct, zonder herstart
        // 5.5: één keuze voor de dagplanning (vervangt Icoongrootte en Tekstgrootte) en het lettertype van de namen in Dag
        Body(tr("day_planner_view"), 15.sp, FontWeight.SemiBold, Modifier.padding(top = 14.dp, bottom = 6.dp))
        Row(Modifier.testTag("dagweergave"), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Chip(tr("view_compact"), db.settings.dayView != "large") { db.settings.dayView = "compact"; Ui.commit(ctx) }
            Chip(tr("view_large"), db.settings.dayView == "large") { db.settings.dayView = "large"; Ui.commit(ctx) }
        }
        Muted(tr("only_for_the_day_tab"), 12.sp, Modifier.padding(top = 4.dp))
        Body(tr("day_planner_font"), 15.sp, FontWeight.SemiBold, Modifier.padding(top = 14.dp, bottom = 6.dp))
        FontCards(db.settings.dayFont, db.settings.dayView) { db.settings.dayFont = it; Ui.commit(ctx) }
    }
    Card {
        Heading(tr("language"))
        LanguageDropdown(db.lang) { db.setLang(it); Ui.commit(ctx) }       // 5.5: keuzemenu zoals de sortering
    }
    NotificationsCard(); DataCard(); RestoreCard()
}

/**
 * 5.6.1: twee gelijke fontkaarten naast elkaar (in elke taal): even breed, vaste hoogte, zelfde vorm en rand; alleen de tekst verschilt.
 * Rij 1: het voorbeeldwoord in het lettertype en de grootte van Dag (Groot = groter woord, de kaart blijft even groot). Rij 2: de naam.
 * Beide rijen staan in beide kaarten op precies dezelfde hoogte, gecentreerd. De namen hebben in beide kaarten dezelfde grootte.
 * De tekstgrootte wordt in één keer berekend (geen stapjes of vertraging); past iets niet, dan wordt het kleiner tot een vaste ondergrens.
 */
@Composable private fun FontCards(cur: String, view: String, onPick: (String) -> Unit) {
    val p = LocalPal.current; val measurer = androidx.compose.ui.text.rememberTextMeasurer(); val density = androidx.compose.ui.platform.LocalDensity.current
    val fonts = listOf(DayFonts.HAND to tr("font_handwritten"), DayFonts.STANDARD to tr("font_standard"))
    val sample = tr("font_sample"); val name = DayTokens.of(view).nameSp
    BoxWithConstraints(Modifier.fillMaxWidth().testTag("lettertype")) {
        val gap = 8.dp; val pad = 12.dp
        val inner = with(density) { ((maxWidth - gap) / 2 - pad * 2).toPx() }.toInt().coerceAtLeast(1)
        fun fits(text: String, sp: Float, family: androidx.compose.ui.text.font.FontFamily?, weight: FontWeight? = null) =
            measurer.measure(text, androidx.compose.ui.text.TextStyle(fontSize = sp.sp, fontFamily = family, fontWeight = weight), maxLines = 1, softWrap = false).size.width <= inner
        fun fit(max: Float, min: Float, ok: (Float) -> Boolean): Float { var sp = max; while (sp > min && !ok(sp)) sp -= 0.5f; return sp.coerceAtLeast(min) }
        // namen: één grootte voor beide kaarten
        val labelSp = fit(13f, 10f) { sp -> fonts.all { (_, l) -> fits(l, sp, null, FontWeight.SemiBold) } }
        Row(horizontalArrangement = Arrangement.spacedBy(gap)) {
            fonts.forEach { (value, label) ->
                val sel = cur == value; val shape = RoundedCornerShape(12.dp)
                val fam = dayFontFamily(value); val max = name * dayFontScale(value)
                val sampleSp = fit(max, max * .6f) { fits(sample, it, fam) }
                Column(Modifier.weight(1f).height(FONT_CARD_H).clip(shape).background(p.surface).border(if (sel) 2.dp else 1.dp, if (sel) p.acc else p.line, shape)
                    .clickable(interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }, indication = null, role = Role.RadioButton) { onPick(value) }
                    .semantics(mergeDescendants = true) { selected = sel }.padding(horizontal = pad).testTag("lettertype-$value"),
                    horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                    Box(Modifier.fillMaxWidth().height(36.dp), contentAlignment = Alignment.Center) {
                        Text(sample, color = p.ink, fontSize = sampleSp.sp, fontFamily = fam, maxLines = 1, softWrap = false, style = FONT_CARD_TEXT, textAlign = TextAlign.Center,
                            modifier = Modifier.testTag("lettertype-voorbeeld-$value"))
                    }
                    Box(Modifier.fillMaxWidth().height(20.dp), contentAlignment = Alignment.Center) {
                        Text(label, color = if (sel) p.ink else p.muted, fontSize = labelSp.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, softWrap = false, style = FONT_CARD_TEXT,
                            textAlign = TextAlign.Center, modifier = Modifier.testTag("lettertype-naam-$value"))
                    }
                }
            }
        }
    }
}
private val FONT_CARD_H = 66.dp
/** Zelfde regelhoogte en verticale centrering voor beide lettertypen (geen extra lettertype-ruimte boven of onder). */
private val FONT_CARD_TEXT = androidx.compose.ui.text.TextStyle(
    lineHeightStyle = androidx.compose.ui.text.style.LineHeightStyle(androidx.compose.ui.text.style.LineHeightStyle.Alignment.Center, androidx.compose.ui.text.style.LineHeightStyle.Trim.Both),
    platformStyle = androidx.compose.ui.text.PlatformTextStyle(includeFontPadding = false))

/**
 * 5.4: helemaal onderaan: de oorspronkelijke bekende personen en hun habits terugzetten. Eerst een bevestiging.
 * Eigen personen en habits, Habits, planning, afvinkingen, categorieën, mappen en instellingen blijven zoals ze zijn.
 * 5.6: kop "Herstel en reset", met daaronder "Reset naar standaard": alles wissen en opnieuw beginnen zoals bij het eerste gebruik.
 */
@Composable private fun RestoreCard() {
    val ctx = LocalContext.current; val db = AppStore.db; val p = LocalPal.current
    var ask by remember { mutableStateOf(false) }
    var askReset by remember { mutableStateOf(false) }
    var clean by remember { mutableStateOf<Cleanup?>(null) }
    Card {
        Heading(tr("default_content"))
        Muted(tr("regret_changes_to_the_well_known"), 12.sp, Modifier.padding(bottom = 8.dp))
        Btn(tr("restore_default_content")) { ask = true }
        Muted(tr("reset_explain"), 12.sp, Modifier.padding(top = 14.dp, bottom = 8.dp))
        Btn(tr("reset_to_default"), modifier = Modifier.testTag("reset-knop")) { askReset = true }
        // 5.8 (21): opschonen; elke knop heeft een eigen bevestiging, Annuleren is de veilige keuze
        Muted(tr("cleanup_intro"), 12.sp, Modifier.padding(top = 14.dp, bottom = 4.dp))
        listOf("habits_done" to CLEANUPS.take(2), "finished_todos" to CLEANUPS.drop(2)).forEach { (title, list) ->
            Legend(tr(title))
            Column(Modifier.padding(bottom = 6.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                list.forEach { c -> Btn(tr(c.key), danger = true, modifier = Modifier.testTag("opschonen-" + c.key)) { clean = c } }
            }
        }
    }
    clean?.let { c ->
        AlertDialog(onDismissRequest = { clean = null }, modifier = Modifier.testTag("opschonen-vraag"),
            title = { Text(tr(c.key + "_title")) }, text = { Text(tr(c.key + "_body")) },
            confirmButton = { TextButton(onClick = {
                val n = c.run(AppStore.dbRaw, today()); clean = null; Ui.commit(ctx)
                Ui.fb = if (n > 0) tr("cleared_0", n) else tr("nothing_to_clear")
            }, colors = ButtonDefaults.textButtonColors(contentColor = p.remove), modifier = Modifier.testTag("opschonen-ja")) {
                Text(tr(if (c.all) "delete_all" else "delete"), fontWeight = FontWeight.SemiBold) } },
            dismissButton = { TextButton(onClick = { clean = null }) { Text(tr("cancel")) } })
    }
    if (ask) AlertDialog(onDismissRequest = { ask = false },
        title = { Text(tr("restore_default_content_2")) },
        text = { Text(tr("the_original_people_in_inspiration_and")) },
        confirmButton = { TextButton(onClick = { db.restoreDefaults(); Ui.commit(ctx); ask = false
            Ui.fb = tr("default_content_restored_your_own_content") }) { Text(tr("restore")) } },
        dismissButton = { TextButton(onClick = { ask = false }) { Text(tr("cancel")) } })
    // Annuleren is de veilige keuze (ook terugknop en tikken naast het venster); Resetten staat in rood.
    if (askReset) AlertDialog(onDismissRequest = { askReset = false },
        icon = { WarningSign(40.dp) },
        title = { Text(tr("reset_title"), textAlign = TextAlign.Center) },
        text = { Text(tr("reset_body")) },
        confirmButton = { TextButton(onClick = {
            askReset = false
            AppStore.resetAll(); Ui.resetState(); Ui.commit(ctx)
            Ui.fb = tr("reset_done")          // na de reset: in de (nieuwe) taal van de telefoon
        }, colors = ButtonDefaults.textButtonColors(contentColor = p.remove), modifier = Modifier.testTag("reset-ja")) { Text(tr("reset_button"), fontWeight = FontWeight.SemiBold) } },
        dismissButton = {
            TextButton(onClick = { askReset = false }) { Text(tr("cancel")) }
            TextButton(onClick = { askReset = false; DataFlow.startExport() }, modifier = Modifier.testTag("reset-exporteren")) { Text(tr("export_first")) }
        })
}

/** 5.8 (21): de vier opschoonacties. "Oud" = vóór de vorige kalendermaand, op afrondingsdatum. */
private class Cleanup(val key: String, val all: Boolean, val run: (Db, String) -> Int)
private val CLEANUPS = listOf(
    Cleanup("clear_all_checks", true) { db, _ -> db.clearAllChecks() },
    Cleanup("clear_old_checks", false) { db, t -> db.clearChecksBefore(t) },
    Cleanup("clear_all_tasks", true) { db, _ -> db.clearDoneTasks() },
    Cleanup("clear_old_tasks", false) { db, t -> db.clearDoneTasksBefore(t) })

/** 5.6: geel waarschuwingsbord met uitroepteken (vector, geen emoji). */
@Composable fun WarningSign(size: Dp, decorative: Boolean = false) {
    val desc = tr("warning")
    Canvas(Modifier.size(size).then(if (decorative) Modifier else Modifier.semantics { contentDescription = desc })) {
        val w = this.size.width; val h = this.size.height
        val tri = Path().apply { moveTo(w * .5f, h * .06f); lineTo(w * .97f, h * .90f); lineTo(w * .03f, h * .90f); close() }
        drawPath(tri, Color(0xFFF2C230))
        drawPath(tri, Color(0xFFF2C230), style = Stroke(w * .08f, join = StrokeJoin.Round))
        drawPath(tri, Color(0xFF6B5310), style = Stroke(w * .025f, join = StrokeJoin.Round))
        drawLine(Color(0xFF2A241C), Offset(w * .5f, h * .34f), Offset(w * .5f, h * .62f), w * .09f, StrokeCap.Round)
        drawCircle(Color(0xFF2A241C), w * .055f, Offset(w * .5f, h * .77f))
    }
}
private operator fun <T> List<T>.component5() = this[4]

@Composable private fun NotificationsCard() {
    val ctx = LocalContext.current; val db = AppStore.db
    Card {
        Heading(tr("notifications"))
        SwitchLine(tr("pause"), tr("a_moment_of_rest_no_notifications"), db.settings.paused) { on ->
            Planner.setPaused(db, AppStore.rt, on, System.currentTimeMillis()); Ui.commit(ctx)
            Ui.fb = if (on) tr("pause_is_on") else tr("reminders_follow_your_plan_again")
        }
        SwitchLine(tr("sound_when_ticking_off"), tr("a_short_soft_strike_through_sound"), db.settings.sound) { on ->
            db.settings.sound = on; Ui.commit(ctx)
        }
        Muted(tr("a_habit_gets_a_reminder_when"), 12.sp, Modifier.padding(top = 4.dp, bottom = 6.dp))
        val can = Reminders.canPost(ctx)
        Btn(tr("test_sound")) {
            if (can) Reminders.testNotice(ctx) else { Ui.askNotifPermission(); Ui.fb = tr("allow_notifications_first") }
        }
        if (!can) {
            Muted(tr("notifications_are_not_allowed_yet_until"), 12.sp, Modifier.padding(top = 8.dp))
            Row(Modifier.padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                if (Build.VERSION.SDK_INT >= 33) Btn(tr("allow")) { Ui.askNotifPermission() }
                Btn(tr("open_settings")) { ctx.startActivity(Intent(AndroidSettings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(AndroidSettings.EXTRA_APP_PACKAGE, ctx.packageName)) }
            }
        }
        // 5.8 (audit): Android 12 kent alleen SCHEDULE_EXACT_ALARM (toestemming van de gebruiker); vanaf 13 geldt USE_EXACT_ALARM
        // (automatisch toegestaan), maar een fabrikant of beleid kan het toch uitzetten: dan een waarschuwing.
        val exact = Reminders.canExact(ctx)
        if (Build.VERSION.SDK_INT in 31..32) {
            Muted(tr("exact_alarm_12") + if (exact) "" else " " + tr("reminders_may_now_arrive_a_few"), 12.sp, Modifier.padding(top = 8.dp).testTag("exact-uitleg"))
            if (!exact) Btn(tr("allow_exact_times"), modifier = Modifier.padding(top = 6.dp)) {
                runCatching { ctx.startActivity(Intent(AndroidSettings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:" + ctx.packageName))) }
            }
        } else if (Build.VERSION.SDK_INT >= 33 && !exact) {
            Row(Modifier.padding(top = 8.dp).testTag("exact-waarschuwing"), verticalAlignment = Alignment.CenterVertically) {
                WarningSign(20.dp, decorative = true); Muted(tr("exact_alarm_off"), 12.sp, Modifier.padding(start = 8.dp))
            }
            Btn(tr("open_settings"), modifier = Modifier.padding(top = 6.dp)) {
                runCatching { ctx.startActivity(Intent(AndroidSettings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + ctx.packageName))) }
            }
        }
        // 5.8 (audit): batterijbesparing kan meldingen uitstellen; alleen uitleg en een knop naar de lijst (geen directe vrijstellingsvraag)
        Body(tr("battery_title"), 14.sp, FontWeight.SemiBold, Modifier.padding(top = 14.dp))
        Muted(tr("battery_explain"), 12.sp, Modifier.padding(top = 2.dp, bottom = 6.dp))
        Btn(tr("battery_settings"), modifier = Modifier.testTag("batterij-knop")) {
            runCatching { ctx.startActivity(Intent(AndroidSettings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)) }
                .onFailure { runCatching { ctx.startActivity(Intent(AndroidSettings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + ctx.packageName))) } }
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
        Heading(tr("categories"))
        Muted(tr("tap_the_circle_for_an_icon"), 12.sp, Modifier.padding(bottom = 6.dp))
        db.categories.toList().forEach { c -> key(c.id) {
            if (editId == c.id) Column(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                OutlinedTextField(editName, { editName = it.take(40) }, Modifier.aboveKeyboard().fillMaxWidth(), singleLine = true, label = { Text(tr("name")) },
                    trailingIcon = { SpeechMic(editName, 40, tr("category_name")) { editName = it } },
                    shape = RoundedCornerShape(10.dp), colors = field)
                Row(Modifier.padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Btn("✓  " + tr("confirm"), primary = true, enabled = editName.isNotBlank(), modifier = Modifier.weight(1f)) {
                        if (db.renameCategory(c.id, editName)) { editId = null; Ui.commit(ctx) } else Ui.fb = tr("that_name_already_exists_or_is")
                    }
                    Btn(tr("cancel"), modifier = Modifier.weight(1f)) { editId = null }
                }
            } else SwipeCard(onEdit = { editId = c.id; editName = c.name(db.lang) }, onDelete = {
                val name = c.name(db.lang); val removed = db.deleteCategory(c.id, null) ?: return@SwipeCard
                Ui.resetFilters(c.id); Ui.commit(ctx)
                scope.launch {
                    if (Ui.toast(tr("category_0_deleted_its_habits_now", name), tr("undo"))) { db.undoDeleteCategory(removed); Ui.commit(ctx) }
                }
            }, modifier = Modifier.padding(vertical = 3.dp), deleteLabel = tr("delete_category_0", c.name(db.lang))) {
                Row(Modifier.fillMaxWidth().heightIn(min = 52.dp).clip(RoundedCornerShape(12.dp)).background(p.surface).border(1.dp, p.line, RoundedCornerShape(12.dp))
                    .padding(start = 2.dp, end = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    // icoon kiezen met de emoji-kiezer van Android (zichtbaar in het filter van de habitlijst)
                    EmojiButton(c.emoji, "", tr("icon_for_0", c.name(db.lang)), size = 34, clearable = true,
                        onPick = { e -> c.emoji = e; Ui.commit(ctx) })
                    Body(c.name(db.lang), 15.sp, modifier = Modifier.weight(1f))
                    val n = db.categoryUsage(c.id); Muted(trn("n_habits", n), 12.sp)
                }
            }
        } }
        Row(Modifier.padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(newName, { newName = it.take(40) }, Modifier.aboveKeyboard().weight(1f), singleLine = true, placeholder = { Text("+ " + tr("new_category")) },
                trailingIcon = { SpeechMic(newName, 40, tr("new_category")) { newName = it } },
                shape = RoundedCornerShape(10.dp), colors = field)
            Btn("✓", primary = true, enabled = newName.isNotBlank(), modifier = Modifier.padding(start = 6.dp).semantics { contentDescription = tr("add_category") }) {
                if (db.addCategory(newName) != null) { newName = ""; Ui.commit(ctx) } else Ui.fb = tr("that_category_already_exists")
            }
        }
    }
}

/**
 * Exporteren en importeren. 5.8: standaard met wachtwoord (DataFlow.kt), datum van de laatste export en de vaste tekst over back-ups
 * (allowBackup staat uit: er is geen automatische back-up).
 */
@Composable private fun DataCard() {
    val db = AppStore.db; val last = db.settings.lastExport
    val fmt = java.time.format.DateTimeFormatter.ofLocalizedDate(java.time.format.FormatStyle.LONG).withLocale(java.util.Locale.forLanguageTag(db.lang))
    val whenText = if (last > 0) java.time.Instant.ofEpochMilli(last).atZone(java.time.ZoneId.systemDefault()).toLocalDate().format(fmt) else null
    Card {
        Heading(tr("export_import"))
        Muted(tr("includes_habits_categories_people_daily_rhythms"), 12.sp, Modifier.padding(bottom = 6.dp))
        Body(tr("no_auto_backup"), 13.sp, FontWeight.SemiBold, Modifier.padding(bottom = 8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Btn(tr("export"), modifier = Modifier.testTag("exporteren")) { DataFlow.startExport() }
            Btn(tr("import"), modifier = Modifier.testTag("importeren")) { DataFlow.startImport() }
        }
        Muted(if (whenText != null) tr("last_export_0", whenText) else tr("last_export_never"), 12.sp, Modifier.padding(top = 8.dp).testTag("laatste-export"))
        Muted(tr("your_data_stays_on_this_device"), 12.sp, Modifier.padding(top = 6.dp))
    }
}

/** Weergave als drie knoppen naast elkaar (Licht, Donker, Auto) met icoon; de gekozen knop is gevuld. Eronder wat er gekozen is. */
@Composable private fun ThemeChoice(cur: String, onPick: (String) -> Unit) {
    val p = LocalPal.current
    // waarde, korte naam, volledige naam, uitleg, icoon
    val opts = listOf(
        listOf("light", tr("light"), tr("light"), tr("always_beige")),
        listOf("dark", tr("dark"), tr("dark"), tr("always_dark")),
        listOf("auto", tr("auto"), tr("automatic"), tr("follows_android_dark_when_dark_theme")))
    val icons = mapOf("light" to SUN, "dark" to MOON, "auto" to MONITOR)
    Row(Modifier.fillMaxWidth().padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        opts.forEach { (v, short, full, _) ->
            val sel = v == cur; val fg = if (sel) p.bg else p.ink
            Row(Modifier.weight(1f).heightIn(min = 48.dp).clip(RoundedCornerShape(24.dp)).background(if (sel) p.ink else Color.Transparent)
                .border(1.5.dp, if (sel) p.ink else p.line, RoundedCornerShape(24.dp))
                .clickable(role = Role.RadioButton) { onPick(v) }
                .semantics(mergeDescendants = true) { contentDescription = full; stateDescription = if (sel) tr("selected_2") else tr("not_selected") }
                .padding(horizontal = 8.dp, vertical = 10.dp), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                SvgPaths(icons.getValue(v), 20.dp, fg, 1.8f)
                FitText(short, 15f, 10f, fg, Modifier.padding(start = 6.dp), FontWeight.SemiBold)      // 5.5: kleiner in plaats van afgekapt (Dunkel, Sombre)
            }
        }
    }
    val chosen = opts.firstOrNull { it[0] == cur } ?: opts.last()
    Muted(tr("selected_3") + chosen[2], 13.sp, Modifier.padding(top = 8.dp))
    Muted(chosen[3], 12.sp)
}

/** Zon, maan en scherm (24-raster) voor de weergavekeuze. */
val SUN = listOf("M12 8.5a3.5 3.5 0 1 0 0 7a3.5 3.5 0 1 0 0-7z", "M12 3v2M12 19v2M3 12h2M19 12h2M5.6 5.6l1.4 1.4M17 17l1.4 1.4M5.6 18.4L7 17M17 7l1.4-1.4")
val MOON = listOf("M19.5 14.5A7.5 7.5 0 0 1 9.5 4.5a7.5 7.5 0 1 0 10 10z")
val MONITOR = listOf("M4 5h16a1 1 0 0 1 1 1v9a1 1 0 0 1-1 1H4a1 1 0 0 1-1-1V6a1 1 0 0 1 1-1z", "M9 20h6M12 16v4")
