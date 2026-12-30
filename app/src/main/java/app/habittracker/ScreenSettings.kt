package app.habittracker

import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.layout.offset
import androidx.compose.ui.draw.alpha
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.ui.draw.shadow
import androidx.compose.runtime.DisposableEffect

import kotlin.math.roundToInt

import androidx.compose.runtime.setValue

import androidx.compose.runtime.getValue

import androidx.compose.ui.graphics.graphicsLayer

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
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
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

/**
 * Instellingen, achter het tandwiel. 5.9 (briefing 7, 7a, 7b; gelijk aan web): titel, Categorieën, Weergave, Dagplanning,
 * Lettertype dagplanning, Taal, Meldingen, Exporteren en importeren, Personen, Standaardinhoud, Opruimen en Opnieuw beginnen.
 * Kaarten in één vormgeving; keuzes als pillen; bevestigingen als onderblad (Sheets.kt). Het agendabestand bestaat alleen op web
 * (Android stuurt zelf meldingen).
 */
@Composable fun SettingsScreen() {
    val ctx = LocalContext.current; val db = AppStore.db; val p = LocalPal.current
    // 5.12 (gelijk aan web): geen zichtbare titel (het tandwiel staat al aan); de kop blijft voor de schermlezer
    Text(tr("settings"), modifier = Modifier.size(1.dp).semantics { heading() }, fontSize = 1.sp, color = androidx.compose.ui.graphics.Color.Transparent)
    // geen categorieën meer (wens van Techpainter, 19 dec): pauzeren gaat per map in Habits
    SGroup(tr("settings_group_language"), "groep-taal", I18n.LANGS[db.lang] ?: db.lang) {
    SCard(null) { LanguageDropdown(db.lang, row = true) { db.setLang(it); Ui.commit(ctx) } }
    }
    SGroup(tr("settings_group_appearance"), "groep-weergave", tr(when (db.settings.theme) { "light" -> "light"; "dark" -> "dark"; else -> "auto" })) {
    SCard(null) {
        val t = db.settings.theme.takeIf { it == "light" || it == "dark" } ?: "auto"
        PillGroup(t, listOf(Pill("light", tr("light"), SUN), Pill("dark", tr("dark"), MOON), Pill("auto", tr("auto"), MONITOR)), Modifier.testTag("weergave")) {
            db.settings.theme = it; Ui.commit(ctx)
        }
        // 30 dec (wens van Techpainter): zelf kiezen of het bovenste blok bij scrollen blijft staan
        Row(Modifier.fillMaxWidth().padding(top = 14.dp).heightIn(min = 48.dp).clip(RoundedCornerShape(12.dp))
            .clickable(role = androidx.compose.ui.semantics.Role.Switch) { TopPin.set(ctx, !TopPin.on) }
            .semantics(mergeDescendants = true) { stateDescription = if (TopPin.on) tr("on") else tr("off") }.testTag("vastzetten-schakelaar"),
            verticalAlignment = Alignment.CenterVertically) {
            Text(tr("sticky_top"), color = p.ink, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
            MiniSwitch(TopPin.on)
        }
        Muted(tr("sticky_top_hint"), 13.sp, Modifier.padding(top = 2.dp))
        // 22 dec (gelijk aan web): alleen bij Auto de korte uitleg, onder de knoppen
        if (t == "auto") Muted(tr("theme_follows"), 14.sp, Modifier.padding(top = 10.dp))
    }
    }
    SGroup(tr("settings_group_day"), "groep-dag", tr("sg_sum_day2")) {
    // 22 dec (gelijk aan web U4): Dag is één kaart zonder scheiding: Dagplanning, Lettertype en de uitleg over slepen (het geluid staat bij Meldingen)
    SCard(null) {
        @Composable fun title(t: String) = Text(t, color = p.ink, fontSize = 15.sp, fontWeight = FontWeight.Bold, lineHeight = 20.sp, modifier = Modifier.padding(bottom = 6.dp).semantics { heading() })
        title(tr("day_planner"))
        PillGroup(if (db.settings.dayView == "large") "large" else "compact", listOf(Pill("compact", tr("view_compact")), Pill("large", tr("view_large"))), Modifier.testTag("dagweergave")) {
            db.settings.dayView = it; Ui.commit(ctx)
        }
        Muted(tr("only_for_the_day_tab"), 14.sp, Modifier.padding(top = 10.dp, bottom = 22.dp))
        title(tr("day_planner_font"))
        val font = if (db.settings.dayFont == DayFonts.STANDARD) DayFonts.STANDARD else DayFonts.HAND
        // 22 dec (gelijk aan web): Standaard eerst
        PillGroup(font, listOf(Pill(DayFonts.STANDARD, tr("font_standard"), tag = "lettertype-standard"), Pill(DayFonts.HAND, tr("font_handwritten"), tag = "lettertype-hand")),
            Modifier.testTag("lettertype")) { db.settings.dayFont = it; Ui.commit(ctx) }
        val size = DayTokens.of(db.settings.dayView).nameSp * dayFontScale(font)
        Text(tr("font_sample"), color = p.ink, fontSize = size.sp, fontFamily = dayFontFamily(font), fontWeight = if (font == DayFonts.HAND) FontWeight.SemiBold else FontWeight.Normal,
            textAlign = TextAlign.Center, maxLines = 1, modifier = Modifier.fillMaxWidth().padding(top = 12.dp, bottom = 16.dp).testTag("lettertype-voorbeeld").clearAndSetSemantics { })
        Spacer(Modifier.height(6.dp))
        title(tr("day_help_title"))
        Muted(tr("tap_a_header_to_fold_or"), 14.sp, Modifier.testTag("dag-uitleg"))
    }
    }
    // 22 dec (ontwerp van Techpainter): Meldingen (herinneringen en geluiden) en Agenda als twee aparte groepen
    SGroup(tr("settings_group_notifications"), "groep-meldingen", tr("sg_sum_notif2")) { NotificationsCard() }
    SGroup(tr("settings_group_calendar"), "groep-agenda", tr("sg_sum_calendar")) { AgendaCard() }
    // 5.13 (gelijk aan web): Transparantie & achtergrond onder Meldingen
    SGroup(tr("bg_card_title"), "groep-achtergrond", tr("sg_sum_bg")) { TransparencyCard() }
    SGroup(tr("settings_group_data"), "groep-gegevens", tr("sg_sum_data")) { DataCard(); PersonsCard(); CleanupCard() }
    SGroup(tr("settings_group_reset"), "groep-herstellen", tr("sg_sum_reset")) { DefaultContentCard(); StartOverCard() }
    val version = remember { runCatching { ctx.packageManager.getPackageInfo(ctx.packageName, 0).versionName }.getOrNull() ?: "" }
    // 5.11 (Techpainter, gelijk aan web): tik op de versie = wat er nieuw is
    var log by remember { mutableStateOf(false) }
    val openLabel = tr("changelog_open")
    Muted("CrossHabit $version", 12.sp, Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 16.dp).wrapContentWidth()
        .clickable(role = androidx.compose.ui.semantics.Role.Button, onClickLabel = openLabel) { log = true }.padding(8.dp).testTag("versie"))
    SheetHost(log) { ChangelogSheet { log = false } }
}

/**
 * 5.12 (wens van Techpainter): afspraken uit de agenda-apps van dit toestel in Dag. Aan = toestemming vragen (READ_CALENDAR);
 * geweigerd = uitleg en een knop naar de Android-instellingen van de app. Alleen lezen, live, niet in de export.
 */
@Composable fun AgendaCard() {
    val p = LocalPal.current; val ctx = LocalContext.current
    Agenda.load(ctx)
    var denied by remember { mutableStateOf(false) }
    val ask = androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.RequestPermission()) { ok ->
        denied = !ok; if (ok) Agenda.set(ctx, true)
    }
    val on = Agenda.on && Agenda.granted(ctx)
    SCard(tr("agenda_title"), tr("agenda_intro"), tag = "agenda-kaart") {
        Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).clip(RoundedCornerShape(12.dp))
            .clickable(role = androidx.compose.ui.semantics.Role.Switch) {
                if (on) Agenda.set(ctx, false)
                else if (Agenda.granted(ctx)) Agenda.set(ctx, true)
                else ask.launch(android.Manifest.permission.READ_CALENDAR)
            }
            .semantics(mergeDescendants = true) { stateDescription = if (on) tr("on") else tr("off") }.testTag("agenda-schakelaar"),
            verticalAlignment = Alignment.CenterVertically) {
            Text(tr("agenda_android_on"), color = p.ink, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
            MiniSwitch(on)
        }
        if (on) {
            val n = remember(Agenda.version) { Agenda.itemsOn(ctx, today()).size }
            Muted(tr("agenda_android_today_0", n), 13.sp, Modifier.padding(top = 4.dp).testTag("agenda-stand"))
        }
        if (denied && !Agenda.granted(ctx)) {
            Text(tr("agenda_android_denied"), color = p.remove, fontSize = 13.sp, modifier = Modifier.padding(top = 6.dp))
            Btn(tr("agenda_android_open"), modifier = Modifier.padding(top = 6.dp)) {
                runCatching { ctx.startActivity(Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", ctx.packageName, null)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
            }
        }
        Muted(tr("agenda_android_note"), 12.sp, Modifier.padding(top = 8.dp))
        // 5.13 (wens van Techpainter, 22 dec): daarnaast een lokale agenda als .ics-bestand, bijvoorbeeld uit Fossify Agenda
        val pickFile = androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.OpenDocument()) { u -> if (u != null) Agenda.setIcs(ctx, u, false) }
        val pickFolder = androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.OpenDocumentTree()) { u -> if (u != null) Agenda.setIcs(ctx, u, true) }
        // 22 dec (ontwerp van Techpainter): een lijn, dan de lokale agenda met brede knoppen
        Box(Modifier.fillMaxWidth().padding(top = 14.dp).height(1.dp).background(p.line))
        Text(tr("agenda_ics_title"), color = p.ink, fontSize = 15.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 14.dp).semantics { heading() })
        Muted(tr("agenda_ics_note"), 12.5.sp, Modifier.padding(top = 2.dp, bottom = 6.dp))
        if (Agenda.hasIcs(ctx)) {
            val info = remember(Agenda.version) { Agenda.icsDoc(ctx)?.let { d -> d.name to Agenda.itemsOn(ctx, today()).size } }
            Muted(info?.let { tr("agenda_ics_status_0_1", it.first, it.second) } ?: tr("agenda_ics_missing"), 13.sp, Modifier.testTag("agenda-ics-stand"))
        }
        @Composable fun wide(text: String, tag: String, onClick: () -> Unit) = Btn(text, modifier = Modifier.testTag(tag), onClick = onClick)
        Row(Modifier.padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            wide(tr("agenda_ics_file"), "agenda-ics-bestand") { runCatching { pickFile.launch(arrayOf("text/calendar", "text/x-vcalendar", "application/octet-stream", "*/*")) } }
            wide(tr("agenda_ics_folder"), "agenda-ics-map") { runCatching { pickFolder.launch(null) } }
            if (Agenda.hasIcs(ctx)) Btn(tr("agenda_remove"), modifier = Modifier.testTag("agenda-ics-weg")) { Agenda.clearIcs(ctx) }
        }
    }
}

/** 22 dec: het voorbeeldvierkantje (92 x 92): de achtergrond zoals nu (of een ruitjespatroon zonder foto) en daarop het hoekje van een habit. */
@Composable private fun BgPreview() {
    val ctx = LocalContext.current; val db = AppStore.db; val p = LocalPal.current
    val minute = rememberMinute()
    val path = remember(minute, Backdrop.version, AppStore.version) { Backdrop.current(ctx, minute) }
    val a = (1f - db.settings.bgCards / 100f).coerceIn(0f, 1f)
    val surface = (if (p.dark) DarkPal else LightPal).surface
    val h = db.habits.firstOrNull { it.active && !it.icon.isNullOrEmpty() } ?: db.habits.firstOrNull()
    val shape = RoundedCornerShape(12.dp)
    Box(Modifier.size(92.dp).clip(shape).background(p.bg).border(1.dp, p.line, shape).testTag("transparantie-voorbeeld")
        .semantics { contentDescription = tr("bg_preview") }) {
        if (path != null) PhotoThumb(path, false, 92.dp, Modifier.fillMaxSize().alpha(db.settings.bgImage / 100f))
        else androidx.compose.foundation.Canvas(Modifier.fillMaxSize().alpha(.5f)) {
            val c = 8.dp.toPx(); val col = if (p.dark) Color(0xFF454B54) else Color(0xFFD8CFC0)
            var y = 0; while (y * c < size.height) { var x = 0; while (x * c < size.width) { if ((x + y) % 2 == 0) drawRect(col, Offset(x * c, y * c), androidx.compose.ui.geometry.Size(c, c)); x++ }; y++ }
        }
        Box(Modifier.wrapContentSize(Alignment.TopStart, unbounded = true).offset(16.dp, 20.dp).size(150.dp, 100.dp).cardShadow(p, shape).clip(shape).background(surface.copy(alpha = surface.alpha * a))
            .background(androidx.compose.ui.graphics.Brush.verticalGradient(listOf(p.sheenHi, plainLo(p))))
            .drawBehind { drawRect(Color.White.copy(alpha = if (p.dark) .13f else .6f), Offset.Zero, androidx.compose.ui.geometry.Size(size.width, 1.5f.dp.toPx())) }
            .padding(horizontal = 10.dp, vertical = 12.dp)) {
            Row {
                if (!h?.icon.isNullOrEmpty()) Text(Emoji.show(h!!.icon, ""), fontSize = 15.sp, lineHeight = 20.sp, modifier = Modifier.padding(end = 6.dp))
                Text(h?.name(db.lang) ?: tr("bg_preview"), color = p.ink, fontSize = 15.sp, lineHeight = 20.sp, fontWeight = FontWeight.Medium, maxLines = 1, softWrap = false,
                    fontFamily = dayFontFamily(db.settings.dayFont))
            }
        }
    }
}

/**
 * 5.13 (gelijk aan web TransparencyCard): twee schuifjes (kaarten en balkjes 0-60 %, achtergrondafbeelding 0-100 %, stappen van 5),
 * meteen toegepast; daaronder de eigen achtergrondafbeelding van de app (staand kader), een opmerking en "Herstel standaardwaarden".
 */
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable fun TransparencyCard() {
    val ctx = LocalContext.current; val db = AppStore.db; val p = LocalPal.current
    var crop by remember { mutableStateOf<android.graphics.Bitmap?>(null) }
    val pick = rememberPhotoPicker { crop = it }
    SCard(null, tag = "transparantie") {
        // 22 dec (wens van Techpainter, gelijk aan web): klein vierkant voorbeeld: een hoekje van een habit in Dag over de achtergrond
        Row(Modifier.fillMaxWidth().padding(bottom = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f).padding(end = 14.dp)) {
                Muted(tr("bg_card_sub"), 14.sp)
                Muted(tr("bg_preview_desc"), 12.5.sp, Modifier.padding(top = 6.dp))
            }
            BgPreview()
        }
        @Composable fun pct(label: String, desc: String, value: Int, max: Int, tag: String, set: (Int) -> Unit) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom) {
                Text(label, color = p.ink, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                Text("$value%", color = p.ink, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
            }
            Muted(desc, 14.sp)
            // 22 dec (gelijk aan web input range): smalle baan en een rond knopje in de knopkleur
            val knob = p.accPressed
            val frac = value / max.toFloat()
            androidx.compose.material3.Slider(value.toFloat(), { set((it / 5).roundToInt() * 5) }, Modifier.fillMaxWidth().height(32.dp).testTag(tag).semantics { stateDescription = "$value%" },
                valueRange = 0f..max.toFloat(), steps = max / 5 - 1,
                thumb = { Box(Modifier.size(22.dp).shadow(1.dp, CircleShape).clip(CircleShape).background(knob)) },
                track = { Box(Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)).background(if (p.dark) Color(0xFF4A505A) else Color(0xFFE2DBD0))
                    .border(1.dp, p.line, RoundedCornerShape(3.dp))) { Box(Modifier.fillMaxWidth(frac).fillMaxHeight().background(knob)) } })
            Spacer(Modifier.height(8.dp))
        }
        pct(tr("bg_cards_label"), tr("bg_cards_desc"), db.settings.bgCards, 60, "bg-cards") { db.settings.bgCards = it; Ui.commit(ctx) }
        pct(tr("bg_image_label"), tr("bg_image_desc"), db.settings.bgImage, 100, "bg-image") { db.settings.bgImage = it; Ui.commit(ctx) }
        // eigen achtergrondafbeelding: klein vak met titel en uitleg ernaast (compact, gelijk aan web)
        val has = Backdrop.hasOwn(ctx, Backdrop.APP, 0)
        Row(Modifier.fillMaxWidth().padding(top = 4.dp).testTag("app-achtergrond"), verticalAlignment = Alignment.CenterVertically) {
            // 22 dec (gelijk aan web BgEditor): een vak met stippellijn en een plus; tik = foto kiezen; met foto een doorgetrokken lijn en Verwijderen eronder
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Box(Modifier.size(56.dp, 100.dp).clip(RoundedCornerShape(8.dp)).background(if (has) p.bg else p.chipBg)      // 22 dec: grijs zoals bij personen
                    .drawBehind {
                        val w = 1.dp.toPx()
                        drawRoundRect(if (has) p.line else p.muted.copy(alpha = .45f), topLeft = Offset(w / 2, w / 2), size = androidx.compose.ui.geometry.Size(size.width - w, size.height - w),
                            cornerRadius = androidx.compose.ui.geometry.CornerRadius(8.dp.toPx()),
                            style = androidx.compose.ui.graphics.drawscope.Stroke(w, pathEffect = if (has) null else androidx.compose.ui.graphics.PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 3.dp.toPx()))))
                    }
                    .clickable(role = androidx.compose.ui.semantics.Role.Button) { pick() }.semantics { contentDescription = tr(if (has) "bg_slot_edit_0" else "bg_slot_pick_0", tr("bg_app_label")) }
                    .testTag("app-achtergrond-kies"), contentAlignment = Alignment.Center) {
                    if (has) PhotoThumb(Backdrop.ownFile(ctx, Backdrop.APP, 0).path, false, 100.dp, Modifier.fillMaxSize()) else Text("+", color = p.ink, fontSize = 24.sp)
                }
                if (has) Text(tr("bg_slot_remove"), color = p.remove, fontSize = 12.sp, modifier = Modifier.clickable(role = androidx.compose.ui.semantics.Role.Button) { Backdrop.removeOwn(ctx, Backdrop.APP, 0) }
                    .semantics { contentDescription = tr("bg_slot_remove_0", tr("bg_app_label")) }.padding(4.dp).testTag("app-achtergrond-weg"))
            }
            Column(Modifier.weight(1f).padding(start = 16.dp)) {
                Text(tr("bg_app_title"), color = p.ink, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                Muted(tr("bg_hint_app"), 13.sp, Modifier.padding(top = 4.dp))
            }
        }
        Muted(tr("bg_when_note"), 12.5.sp, Modifier.padding(top = 8.dp, bottom = 10.dp))
        Btn(tr("bg_reset"), modifier = Modifier.testTag("transparantie-herstel")) { db.settings.bgCards = 0; db.settings.bgImage = 20; Ui.commit(ctx) }
    }
    crop?.let { b ->
        val title = tr("bg_app_title")
        DisposableEffect(b) {
            Ui.overlay = { CropLayer(b, 1080f / 2400f, false, 1080, title, onCancel = { crop = null; Ui.overlay = null }) { out -> Backdrop.saveOwn(ctx, Backdrop.APP, 0, out); crop = null; Ui.overlay = null } }
            onDispose { }
        }
    }
}

/** 5.12 (gelijk aan web): welke groep open staat; er staat er hoogstens één open, zo blijft Instellingen kort. */
object SettingsGroups {
    var open by mutableStateOf<String?>(null)
    /** 22 dec: verhoogt als je opnieuw op het tandwiel tikt terwijl Instellingen al open is; de balken veren dan kort naar voren. */
    var pulse by mutableIntStateOf(0)
    /** Alleen voor tests: alle groepen open, zodat een test elke kaart direct kan bereiken. */
    var allOpen = false
}
private val LocalInGroup = androidx.compose.runtime.compositionLocalOf { false }

private val GROUP_ICONS = mapOf(
    "groep-taal" to listOf("M12 3a9 9 0 1 0 0 18a9 9 0 0 0 0-18z", "M3.5 12h17", "M12 3c2.6 2.8 2.6 15.2 0 18", "M12 3c-2.6 2.8-2.6 15.2 0 18"),
    "groep-weergave" to listOf("M19.5 14.6A7.8 7.8 0 1 1 9.4 4.5a6.2 6.2 0 0 0 10.1 10.1z"),
    "groep-dag" to listOf("M6.5 5.5h11a2.5 2.5 0 0 1 2.5 2.5v9.5a2.5 2.5 0 0 1-2.5 2.5h-11A2.5 2.5 0 0 1 4 17.5V8a2.5 2.5 0 0 1 2.5-2.5z", "M4 10.2h16", "M8.5 3.5v4M15.5 3.5v4"),
    "groep-agenda" to listOf("M6.5 5.5h11a2.5 2.5 0 0 1 2.5 2.5v9.5a2.5 2.5 0 0 1-2.5 2.5h-11A2.5 2.5 0 0 1 4 17.5V8a2.5 2.5 0 0 1 2.5-2.5z", "M4 10.2h16", "M8.5 3.5v4M15.5 3.5v4"),
    "groep-meldingen" to listOf("M6.2 16.5V11a5.8 5.8 0 0 1 11.6 0v5.5l1.6 2H4.6z", "M10 20.5a2 2 0 0 0 4 0"),
    "groep-achtergrond" to listOf("M6 5h12a2.5 2.5 0 0 1 2.5 2.5v9A2.5 2.5 0 0 1 18 19H6a2.5 2.5 0 0 1-2.5-2.5v-9A2.5 2.5 0 0 1 6 5z", "M9 8.6a1.6 1.6 0 1 0 0 3.2a1.6 1.6 0 0 0 0-3.2z", "M4.5 17l4.6-4.4 3 3 2.6-2.6 4.6 4.4"),
    "groep-gegevens" to listOf("M12 3.6c3.9 0 7 1.2 7 2.6s-3.1 2.6-7 2.6-7-1.2-7-2.6 3.1-2.6 7-2.6z", "M5 6.2v11.6c0 1.4 3.1 2.6 7 2.6s7-1.2 7-2.6V6.2", "M5 12c0 1.4 3.1 2.6 7 2.6s7-1.2 7-2.6"),
    "groep-herstellen" to listOf("M4.6 12a7.4 7.4 0 1 0 2.2-5.2", "M4.6 4.4v3.8h3.8"))

/**
 * 5.12 (gelijk aan web, versie 26): elke groep is een kaart met een rond beige icoon, titel, een korte regel over wat erin zit en het v-tje
 * van de habitkaart. Alle groepen zijn inklapbaar; er staat er één tegelijk open. De kaarten in een groep staan zonder eigen vlak onder elkaar.
 */
@Composable fun SGroup(title: String, tag: String, summary: String? = null, content: @Composable ColumnScope.() -> Unit) {
    val p = LocalPal.current; val reduced = rememberReducedMotion()
    val open = SettingsGroups.allOpen || SettingsGroups.open == tag
    val rot by androidx.compose.animation.core.animateFloatAsState(if (open) 180f else 0f,
        if (reduced) androidx.compose.animation.core.snap() else androidx.compose.animation.core.spring(dampingRatio = .62f, stiffness = androidx.compose.animation.core.Spring.StiffnessMediumLow), label = "sg-chev")
    val shape = RoundedCornerShape(16.dp)
    // 22 dec (wens van Techpainter): opnieuw op het tandwiel = de balken veren kort naar voren, één voor één
    val bump = remember { androidx.compose.animation.core.Animatable(1f) }
    val order = remember(tag) { GROUP_ICONS.keys.indexOf(tag).coerceAtLeast(0) }
    val seen = remember { intArrayOf(SettingsGroups.pulse) }          // 22 dec: alleen na een tik terwijl Instellingen al open is, niet bij binnenkomen
    LaunchedEffect(SettingsGroups.pulse) {
        if (SettingsGroups.pulse == seen[0] || reduced) return@LaunchedEffect
        seen[0] = SettingsGroups.pulse
        kotlinx.coroutines.delay(order * 45L)
        bump.animateTo(1.035f, androidx.compose.animation.core.tween(140, easing = androidx.compose.animation.core.FastOutSlowInEasing))
        bump.animateTo(1f, androidx.compose.animation.core.spring(dampingRatio = .45f, stiffness = 500f))
    }
    Column(Modifier.fillMaxWidth().padding(bottom = 8.dp).graphicsLayer { scaleX = bump.value; scaleY = bump.value }.glassCard(p, shape, p.surface).testTag(tag)) {
        Row(Modifier.fillMaxWidth().background(androidx.compose.ui.graphics.Brush.verticalGradient(listOf(p.sheenHi, if (p.dark) Color.Black.copy(alpha = .26f) else Color(0x1A46464B))))
            .clickable(role = androidx.compose.ui.semantics.Role.Button) { SettingsGroups.open = if (open) null else tag }
            .semantics(mergeDescendants = true) { heading(); stateDescription = if (open) tr("expanded") else tr("collapsed") }.testTag("$tag-kop")
            .padding(horizontal = 12.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(34.dp).clip(CircleShape).background(if (p.dark) Color(0xFF3A3F47) else Color(0xFFEDE4D4)), contentAlignment = Alignment.Center) {
                SvgPaths(GROUP_ICONS[tag] ?: emptyList(), 20.dp, if (p.dark) p.muted else Color(0xFF6D5E4B), 1.8f)
            }
            Column(Modifier.weight(1f).padding(start = 12.dp)) {
                Text(title, color = p.ink, fontSize = 15.5.sp, lineHeight = 20.sp, fontWeight = FontWeight.SemiBold)
                if (!summary.isNullOrEmpty()) Text(summary, color = p.muted, fontSize = 12.5.sp, lineHeight = 17.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            androidx.compose.foundation.Canvas(Modifier.size(20.dp).graphicsLayer { rotationZ = rot }) {
                val w = 2.dp.toPx(); val s = size.width / 24f
                drawLine(p.ink, Offset(6 * s, 9 * s), Offset(12 * s, 15 * s), w, androidx.compose.ui.graphics.StrokeCap.Round)
                drawLine(p.ink, Offset(12 * s, 15 * s), Offset(18 * s, 9 * s), w, androidx.compose.ui.graphics.StrokeCap.Round)
            }
        }
        androidx.compose.animation.AnimatedVisibility(open, enter = if (reduced) androidx.compose.animation.fadeIn(androidx.compose.animation.core.tween(0)) else androidx.compose.animation.expandVertically() + androidx.compose.animation.fadeIn(),
            exit = if (reduced) androidx.compose.animation.fadeOut(androidx.compose.animation.core.tween(0)) else androidx.compose.animation.shrinkVertically() + androidx.compose.animation.fadeOut()) {
            Column(Modifier.fillMaxWidth()) { androidx.compose.runtime.CompositionLocalProvider(LocalInGroup provides true) { content() } }
        }
    }
}

/** Kaart: titel (rood bij [danger]), optionele uitleg, inhoud. In een groep zonder eigen vlak, met een fijne lijn erboven. */
@Composable fun SCard(title: String?, text: String? = null, danger: Boolean = false, tag: String? = null, content: @Composable ColumnScope.() -> Unit) {
    val p = LocalPal.current; val shape = RoundedCornerShape(18.dp); val inGroup = LocalInGroup.current
    // 30 dec (wens van Techpainter): in een opengeklapte groep hetzelfde randje als tussen de geplande habits in Dag (donker lijntje met
    // een licht lijntje eronder)
    val ruleTop = if (p.dark) Color(0f, 0f, 0f, .45f) else Color(40 / 255f, 30 / 255f, 15 / 255f, .14f)
    val ruleBottom = if (p.dark) Color(1f, 1f, 1f, .07f) else Color(1f, 1f, 1f, .55f)
    Column(Modifier.fillMaxWidth().then(if (inGroup) Modifier.drawBehind { val w = 1.dp.toPx()
                drawRect(ruleTop, Offset.Zero, androidx.compose.ui.geometry.Size(size.width, w)); drawRect(ruleBottom, Offset(0f, w), androidx.compose.ui.geometry.Size(size.width, w)) }
            else Modifier.padding(bottom = 12.dp).clip(shape).background(p.surface).border(1.dp, p.line, shape)).padding(16.dp)
        .then(if (tag != null) Modifier.testTag(tag) else Modifier)) {
        if (title != null) Text(title, color = if (danger) p.remove else p.ink, fontSize = if (inGroup) 15.sp else 18.sp, fontWeight = FontWeight.Bold, lineHeight = if (inGroup) 20.sp else 24.sp,
            modifier = Modifier.padding(bottom = 4.dp).semantics { heading() })
        if (text != null) Muted(text, 14.sp, Modifier.padding(bottom = 12.dp))
        content()
    }
}

/* ---------------- 7.1: Standaardinhoud, Opruimen, Opnieuw beginnen ---------------- */

@Composable private fun Row2(content: @Composable RowScope.() -> Unit) = Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp), content = content)

@Composable private fun DefaultContentCard() {
    val ctx = LocalContext.current; var ask by remember { mutableStateOf(false) }
    SCard(tr("default_content"), tr("restore_intro"), tag = "standaardinhoud") {
        WideBtn(tr("restore_default_content"), Modifier.testTag("herstel-knop")) { ask = true }
    }
    SheetHost(ask) {
        BottomSheet("herstel-vraag", tr("restore_default_content_2"), { ask = false }) {
            SheetTitle(tr("restore_default_content_2"))
            Muted(tr("the_original_people_in_inspiration_and"), 15.sp, Modifier.padding(bottom = 14.dp))
            Row2 {
                Btn(tr("cancel_short"), modifier = Modifier.weight(1f)) { ask = false }
                Btn(tr("restore"), primary = true, modifier = Modifier.weight(1f).testTag("herstel-ja")) {
                    AppStore.dbRaw.restoreDefaults(); Backdrop.clearChoice(ctx); Ui.commit(ctx); ask = false; Ui.fb = tr("default_content_restored_your_own_content")
                }
            }
        }
    }
}

/** "oudste van maart" (met jaartal als het niet dit jaar is), met de maandnamen uit de vertalingen. */
fun oldestLabel(date: String, now: String): String {
    val m = date.substring(5, 7).toInt(); val y = date.substring(0, 4)
    return tr("oldest_from_0", tr("month_name_$m") + if (y != now.substring(0, 4)) " $y" else "")
}

@Composable private fun CleanupCard() {
    val db = AppStore.db; val p = LocalPal.current; val t = today()
    var kind by remember { mutableStateOf<Cleanup.Kind?>(null) }
    SCard(tr("cleanup_title"), tr("cleanup_intro"), tag = "opruimen") {
        listOf(Triple(Cleanup.Kind.CHECKS, "habits_done", "records_n"), Triple(Cleanup.Kind.TASKS, "finished_todos", "items_n")).forEachIndexed { i, (k, title, unit) ->
            val st = Cleanup.stats(db, k, t); val key = k.name.lowercase()
            if (i > 0) Box(Modifier.fillMaxWidth().height(1.dp).background(p.line))
            Row(Modifier.fillMaxWidth().padding(vertical = 8.dp).testTag("opruimen-rij-$key"), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f).padding(end = 10.dp)) {
                    Body(tr(title), 16.sp, FontWeight.SemiBold)
                    Muted(if (st.total == 0) trn(unit, 0) else trn(unit, st.total) + " · " + oldestLabel(st.oldest!!, t), 13.sp)
                }
                Btn(if (st.total == 0) tr("cleanup_nothing") else tr("cleanup_button"), enabled = st.total > 0, modifier = Modifier.testTag("opruimen-$key")) { kind = k }
            }
        }
    }
    SheetHost(kind != null) { kind?.let { CleanupSheet(it) { kind = null } } }
}

/** Opruimvenster: drie keuzes als radiogroep met aantallen, live waarschuwing, Annuleer en "Verwijder N" (rood). */
@Composable private fun CleanupSheet(kind: Cleanup.Kind, onClose: () -> Unit) {
    val ctx = LocalContext.current; val p = LocalPal.current; val t = today()
    val st = Cleanup.stats(AppStore.db, kind, t)
    var choice by remember { mutableStateOf(Cleanup.DEFAULT) }
    val n = st.counts.getValue(choice)
    val checks = kind == Cleanup.Kind.CHECKS
    val title = tr(if (checks) "cleanup_checks_title" else "cleanup_tasks_title")
    BottomSheet("opruimen-vraag", title, onClose) {
        SheetTitle(title)
        Muted(tr(if (checks) "cleanup_checks_text" else "cleanup_tasks_text"), 15.sp, Modifier.padding(bottom = 14.dp))
        Column(Modifier.selectableGroup(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            val labels = mapOf(Cleanup.Choice.D30 to tr("older_than_30"), Cleanup.Choice.D90 to tr("older_than_90"), Cleanup.Choice.ALL to tr("cleanup_all"))
            Cleanup.Choice.entries.forEach { c -> SheetRadio(labels.getValue(c), st.counts.getValue(c), c == choice, "opruimen-" + c.name.lowercase()) { choice = c } }
        }
        Text(if (n == 0) tr("cleanup_nothing") else trn(if (checks) "cleanup_warn_records" else "cleanup_warn_items", n), color = p.remove, fontSize = 14.sp, lineHeight = 20.sp,
            modifier = Modifier.padding(top = 12.dp, bottom = 14.dp).heightIn(min = 40.dp).testTag("opruimen-waarschuwing").semantics { liveRegion = LiveRegionMode.Polite })
        Row2 {
            Btn(tr("cancel_short"), modifier = Modifier.weight(1f)) { onClose() }
            WideBtn(tr("delete_n", n), Modifier.weight(1f).testTag("opruimen-ja"), enabled = n > 0, fill = true) {
                val done = Cleanup.run(AppStore.dbRaw, kind, choice, t); onClose(); Ui.commit(ctx)
                Ui.fb = if (done > 0) tr("cleared_0", done) else tr("nothing_to_clear")
            }
        }
    }
}

@Composable private fun StartOverCard() {
    var ask by remember { mutableStateOf(false) }
    SCard(tr("start_over"), tr("reset_explain"), danger = true, tag = "opnieuw-beginnen") {
        WideBtn(tr("reset_to_default"), Modifier.testTag("reset-knop"), fill = true) { ask = true }
    }
    SheetHost(ask) { ResetSheet { ask = false } }
}

/** Alles wissen: pas na exact "RESET" (hoofdlettergevoelig). "Eerst exporteren" staat boven de knoppen. */
@Composable private fun ResetSheet(onClose: () -> Unit) {
    val ctx = LocalContext.current; val p = LocalPal.current
    var typed by remember { mutableStateOf("") }; val ok = typed == "RESET"
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
    val go = {
        if (ok) {
            onClose(); AppStore.resetAll(); Ui.resetState(); Backdrop.clearChoice(ctx); Backdrop.removeEverything(ctx); OwnAvatars.removeEverything(ctx); Ui.commit(ctx)
            Ui.fb = tr("reset_done")          // na de reset: in de (nieuwe) taal van de telefoon
        }
    }
    // 30 dec (wens van Techpainter): compacter, zodat alles met de knop Wissen boven het toetsenbord past (zelfde opbouw en stijl)
    BottomSheet("reset-vraag", tr("reset_title"), onClose, compact = true) {
        SheetTitle(tr("reset_title"), p.remove, size = 18)
        Muted(tr("reset_intro"), 14.sp, Modifier.padding(bottom = 4.dp))
        listOf("reset_list_1", "reset_list_2", "reset_list_3").forEach { k ->
            Row(Modifier.padding(start = 4.dp)) { Body("•", 14.sp); Body(tr(k), 14.sp, modifier = Modifier.padding(start = 8.dp)) }
        }
        Body(tr("reset_type_label"), 14.sp, FontWeight.SemiBold, Modifier.padding(top = 8.dp, bottom = 4.dp))
        OutlinedTextField(typed, { typed = it.take(20) }, Modifier.fillMaxWidth().focusRequester(focus).testTag("reset-invoer"), singleLine = true,
            placeholder = { Text("RESET") },
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters, autoCorrectEnabled = false, imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { go() }), shape = RoundedCornerShape(12.dp),
            colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = p.acc, unfocusedBorderColor = p.line, focusedTextColor = p.ink, unfocusedTextColor = p.ink, cursorColor = p.acc))
        Text(tr("reset_warn"), color = p.remove, fontSize = 13.sp, lineHeight = 17.sp, modifier = Modifier.padding(top = 6.dp, bottom = 8.dp))
        WideBtn(tr("export_first"), Modifier.testTag("reset-exporteren")) { onClose(); DataFlow.startExport() }
        SheetGap(6.dp)
        Row2 {
            Btn(tr("cancel_short"), modifier = Modifier.weight(1f)) { onClose() }
            WideBtn(tr("reset_button"), Modifier.weight(1f).testTag("reset-ja"), enabled = ok, fill = true) { go() }
        }
    }
}

/* ---------------- 7b: Personen delen ---------------- */

@Composable private fun PersonsCard() {
    val ctx = LocalContext.current; val db = AppStore.db
    val (np, nh) = PersonsShare.ownCounts(db)
    var file by remember { mutableStateOf<PersonsShare.PersonsFile?>(null) }
    var outText by remember { mutableStateOf<String?>(null) }
    val exporter = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        val text = outText; outText = null
        if (uri == null || text == null) return@rememberLauncherForActivityResult
        Ui.fb = try { ctx.contentResolver.openOutputStream(uri)?.use { it.write(text.toByteArray()) } ?: error("geen stroom"); tr("export_saved") }
                catch (e: Exception) { tr("saving_failed") }
    }
    val importer = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        val text = try { ctx.contentResolver.openInputStream(uri)?.use { it.readBytes().decodeToString() } } catch (e: Exception) { null }
        if (text == null) { Ui.fb = tr("persons_bad_file"); return@rememberLauncherForActivityResult }
        when (val r = PersonsShare.parse(text)) { is PersonsShare.Parsed.Ok -> file = r.file; is PersonsShare.Parsed.Err -> Ui.fb = tr(r.code) }
    }
    SCard(tr("persons_title"), tr("persons_share_intro"), tag = "personen-delen") {
        Body(trn("own_persons_n", np) + " · " + trn("n_habits", nh), 14.sp, FontWeight.SemiBold, Modifier.padding(bottom = 12.dp).testTag("personen-telling"))
        WideBtn(tr("persons_export"), Modifier.testTag("personen-exporteren"), primary = true, enabled = np > 0) {
            outText = PersonsShare.exportText(AppStore.dbRaw); exporter.launch(PersonsShare.fileName())
        }
        if (np == 0) Muted(tr("persons_none"), 14.sp, Modifier.padding(top = 6.dp))
        SheetGap(8.dp)
        WideBtn(tr("persons_import"), Modifier.testTag("personen-importeren")) { importer.launch(arrayOf("application/json", "text/plain", "application/octet-stream")) }
    }
    SheetHost(file != null) { file?.let { PersonsImportSheet(it) { file = null } } }
    PersonsShareTest.open = { file = it }
}

/** Alleen voor de tests: een personenbestand openen zonder bestandskiezer. */
object PersonsShareTest { var open: (PersonsShare.PersonsFile) -> Unit = {} }

/** Overzicht vooraf (Nieuw en Overgeslagen); er verandert niets vóór "Importeer {n}". */
@Composable private fun PersonsImportSheet(file: PersonsShare.PersonsFile, onClose: () -> Unit) {
    val ctx = LocalContext.current
    val plan = PersonsShare.plan(AppStore.db, file); val n = plan.fresh.size; val m = plan.skipped.size
    BottomSheet("personen-import", tr("persons_import"), onClose) {
        SheetTitle(tr("persons_import"))
        Muted(tr("persons_summary", trn("persons_new_n", n), trn("persons_skipped_n", m)), 15.sp, Modifier.padding(bottom = 10.dp).testTag("personen-import-overzicht"))
        Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState())) {
            listOf(Triple("persons_new_label", plan.fresh, "personen-nieuw"), Triple("persons_skipped_label", plan.skipped, "personen-overgeslagen")).forEach { (label, list, tag) ->
                if (list.isNotEmpty()) Column(Modifier.padding(bottom = 10.dp).testTag(tag)) {
                    Body(tr(label), 14.sp, FontWeight.SemiBold)
                    list.forEach { Body("• " + it.name, 15.sp, modifier = Modifier.padding(start = 4.dp)) }
                }
            }
        }
        if (n == 0) Muted(tr("persons_nothing_new"), 15.sp, Modifier.padding(bottom = 10.dp).testTag("personen-niets"))
        Row2 {
            Btn(tr("cancel_short"), modifier = Modifier.weight(1f)) { onClose() }
            Btn(tr("persons_import_n", n), primary = true, enabled = n > 0, modifier = Modifier.weight(1f).testTag("personen-importeer")) {
                val added = PersonsShare.apply(AppStore.dbRaw, file); onClose()
                if (added > 0) Ui.commit(ctx)
                Ui.fb = trn("persons_added_n", added)
            }
        }
    }
}

/**
 * Categorieën (5.9, 7a): per categorie een icoonknop, de naam, het aantal habits en ⋯ (onderblad met Hernoemen, Icoon kiezen,
 * Verwijderen). Geen uitlegtekst, geen microfoon. Verwijderen: de habits krijgen "Geen categorie" (ongedaan maken kan).
 */
@Composable private fun CategoriesCard() {
    val ctx = LocalContext.current; val p = LocalPal.current; val db = AppStore.db; val scope = rememberCoroutineScope()
    var newName by remember { mutableStateOf("") }
    var editId by remember { mutableStateOf<String?>(null) }; var editName by remember { mutableStateOf("") }
    var menuId by remember { mutableStateOf<String?>(null) }; var iconId by remember { mutableStateOf<String?>(null) }
    val field = OutlinedTextFieldDefaults.colors(focusedBorderColor = p.acc, unfocusedBorderColor = p.line, focusedTextColor = p.ink, unfocusedTextColor = p.ink, cursorColor = p.acc)
    val add = { if (newName.isNotBlank()) { if (db.addCategory(newName) != null) { newName = ""; Ui.commit(ctx) } else Ui.fb = tr("that_category_already_exists") } }
    fun remove(id: String) {
        val c = db.categories.firstOrNull { it.id == id } ?: return; val name = c.name(db.lang)
        val removed = db.deleteCategory(id, null) ?: return
        Ui.resetFilters(id); Ui.commit(ctx)
        scope.launch { if (Ui.toast(tr("category_0_deleted_its_habits_now", name), tr("undo"))) { db.undoDeleteCategory(removed); Ui.commit(ctx) } }
    }
    SCard(tr("categories"), tag = "categorieen") {
        db.categories.toList().forEach { c -> key(c.id) {
            val name = c.name(db.lang)
            if (editId == c.id) Column(Modifier.fillMaxWidth().padding(vertical = 6.dp).testTag("categorie-bewerken")) {
                val ok = { if (db.renameCategory(c.id, editName)) { editId = null; Ui.commit(ctx) } else Ui.fb = tr("that_name_already_exists_or_is") }
                OutlinedTextField(editName, { editName = it.take(40) }, Modifier.aboveKeyboard().fillMaxWidth(), singleLine = true, label = { Text(tr("name")) },
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { if (editName.isNotBlank()) ok() }), shape = RoundedCornerShape(12.dp), colors = field)
                Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Btn(tr("confirm"), primary = true, enabled = editName.isNotBlank(), modifier = Modifier.weight(1f)) { ok() }
                    Btn(tr("cancel_short"), modifier = Modifier.weight(1f)) { editId = null }
                }
            } else Row(Modifier.fillMaxWidth().heightIn(min = 52.dp).drawBehind { drawRect(p.line, Offset(0f, size.height - 1.dp.toPx()), Size(size.width, 1.dp.toPx())) }
                .testTag("categorie"), verticalAlignment = Alignment.CenterVertically) {
                EmojiButton(c.emoji, "", tr("category_icon_for_0", name), size = 34, clearable = true, onPick = { e -> c.emoji = e; Ui.commit(ctx) })
                // 5.10 (briefing 7): naam met het aantal eronder (past ook op 360 dp), dan de schakelaar Gepauzeerd
                Column(Modifier.weight(1f).padding(start = 4.dp)) {
                    Text(name, color = p.ink, fontSize = 16.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Muted(trn("n_habits", db.categoryUsage(c.id)), 13.sp)
                }
                Switch(checked = db.isCategoryPaused(c.id), onCheckedChange = { db.setCategoryPaused(c.id, it); Ui.commit(ctx) },
                    modifier = Modifier.padding(start = 8.dp).semantics { contentDescription = tr("category_paused_switch") + ": " + name }.testTag("categorie-pauze"),
                    colors = appSwitchColors())
                Box(Modifier.size(44.dp).clip(CircleShape).clickable(role = Role.Button) { menuId = c.id }
                    .semantics { contentDescription = tr("category_options_for_0", name) }.testTag("categorie-opties"), contentAlignment = Alignment.Center) {
                    SvgPaths(MORE, 24.dp, p.ink, 3f)
                }
            }
        } }
        Muted(tr("category_pause_explanation"), 13.sp, Modifier.padding(top = 8.dp))
        Row(Modifier.padding(top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(newName, { newName = it.take(40) }, Modifier.aboveKeyboard().weight(1f).testTag("nieuwe-categorie"), singleLine = true,
                placeholder = { Text(tr("new_category")) },
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { add() }), shape = RoundedCornerShape(12.dp), colors = field)
            Btn(tr("add"), primary = true, enabled = newName.isNotBlank(), modifier = Modifier.padding(start = 8.dp).testTag("categorie-toevoegen")) { add() }
        }
    }
    val menuCat = db.categories.firstOrNull { it.id == menuId }
    SheetHost(menuCat != null) {
        val c = db.categories.firstOrNull { it.id == menuId } ?: return@SheetHost
        val name = c.name(db.lang)
        BottomSheet("categorie-menu", tr("category_options_for_0", name), { menuId = null }) {
            Text(name, color = p.ink, fontSize = 20.sp, fontWeight = FontWeight.Bold)
            Muted(trn("n_habits", db.categoryUsage(c.id)), 14.sp, Modifier.padding(bottom = 8.dp))
            SheetAction(tr("rename"), Modifier.testTag("categorie-hernoemen")) { menuId = null; editId = c.id; editName = name }
            SheetAction(tr("choose_icon"), Modifier.testTag("categorie-icoon")) { menuId = null; iconId = c.id }
            Box(Modifier.fillMaxWidth().height(1.dp).background(p.line))
            SheetAction(tr("delete"), Modifier.testTag("categorie-verwijderen"), danger = true) { val id = c.id; menuId = null; remove(id) }
            SheetGap(12.dp)
            WideBtn(tr("cancel_short")) { menuId = null }
        }
    }
    db.categories.firstOrNull { it.id == iconId }?.let { c ->
        EmojiSheet(clearable = !c.emoji.isNullOrEmpty(), onDismiss = { iconId = null }) { e -> c.emoji = e; iconId = null; Ui.commit(ctx) }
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
    SCard(tr("export_import"), tr("includes_habits_categories_people_daily_rhythms")) {
        Body(tr("no_auto_backup"), 14.sp, FontWeight.SemiBold, Modifier.padding(bottom = 10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Btn(tr("export"), modifier = Modifier.testTag("exporteren")) { DataFlow.startExport() }
            Btn(tr("import"), modifier = Modifier.testTag("importeren")) { DataFlow.startImport() }
        }
        Muted(if (whenText != null) tr("last_export_0", whenText) else tr("last_export_never"), 14.sp, Modifier.padding(top = 10.dp).testTag("laatste-export"))
        Muted(tr("your_data_stays_on_this_device"), 14.sp, Modifier.padding(top = 6.dp))
    }
}

/** Drie stippen (⋯) voor de categorie-opties. */
val MORE = listOf("M5 12h.01", "M12 12h.01", "M19 12h.01")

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

/** 22 dec (ontwerp van Techpainter): een tinte vlak per onderwerp (geluid, toestemming, exacte tijden, batterij), alle in dezelfde kleur. */
@Composable private fun InfoPanel(icon: List<String>, title: String, tag: String, chip: (@Composable () -> Unit)? = null, content: @Composable ColumnScope.() -> Unit) {
    val p = LocalPal.current
    Column(Modifier.fillMaxWidth().padding(top = 12.dp).clip(RoundedCornerShape(12.dp)).background(if (p.dark) Color.White.copy(alpha = .05f) else Color(0x0A281E0F))
        .padding(horizontal = 16.dp, vertical = 14.dp).testTag(tag)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            SvgPaths(icon, 18.dp, p.muted, 1.8f)
            Text(title, color = p.ink, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f).padding(start = 10.dp).semantics { heading() })
            chip?.invoke()
        }
        content()
    }
}

/** Een tekstlink met een pijltje, in de knopkleur (minstens 44 hoog). */
@Composable private fun ArrowLink(text: String, tag: String? = null, onClick: () -> Unit) {
    // 22 dec (wens van Techpainter): dezelfde knop als elders in Instellingen, zodat het bij de rest past
    Btn(text, modifier = Modifier.padding(top = 8.dp).then(if (tag != null) Modifier.testTag(tag) else Modifier), onClick = onClick)
}

private val ICON_SPEAKER = listOf("M4 9.5h3l4-3.5v12l-4-3.5H4z", "M14.5 9.5a3.5 3.5 0 0 1 0 5", "M17 7a7 7 0 0 1 0 10")
private val ICON_ALERT = listOf("M12 3a9 9 0 1 0 0 18a9 9 0 0 0 0-18z", "M12 7.5v5.5", "M12 16.2v.3")
private val ICON_CLOCK = listOf("M12 3a9 9 0 1 0 0 18a9 9 0 0 0 0-18z", "M12 7.5v4.5l3 2")
private val ICON_BATTERY = listOf("M4.5 8h13a1.5 1.5 0 0 1 1.5 1.5v5a1.5 1.5 0 0 1-1.5 1.5h-13A1.5 1.5 0 0 1 3 14.5v-5A1.5 1.5 0 0 1 4.5 8z", "M21.5 10.5v3", "M6.5 10.5v3")

@Composable private fun NotificationsCard() {
    val ctx = LocalContext.current; val db = AppStore.db; val p = LocalPal.current
    SCard(null) {
        Text(tr("notif_prefs"), color = p.ink, fontSize = 15.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(bottom = 6.dp).semantics { heading() })
        SwitchLine(tr("pause"), tr("a_moment_of_rest_no_notifications"), db.settings.paused) { on ->
            Planner.setPaused(db, AppStore.rt, on, System.currentTimeMillis()); Ui.commit(ctx)
            Ui.fb = if (on) tr("pause_is_on") else tr("reminders_follow_your_plan_again")
        }
        Box(Modifier.fillMaxWidth().padding(vertical = 10.dp).height(1.dp).background(p.line))
        SwitchLine(tr("sound_when_ticking_off"), tr("a_short_soft_strike_through_sound"), db.settings.sound) { on -> db.settings.sound = on; Ui.commit(ctx) }
        InfoPanel(ICON_SPEAKER, tr("sound_preview"), "geluid-proberen") {
            Row(Modifier.fillMaxWidth().padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Muted(tr("sound_preview_desc"), 13.sp, Modifier.weight(1f))
                Btn(tr("test_sound"), enabled = db.settings.sound && !db.settings.paused, modifier = Modifier.testTag("test-geluid")) { Feedback.pencil(ctx) }
            }
        }
        val can = Reminders.canPost(ctx)
        InfoPanel(ICON_ALERT, tr("notif_permission"), "melding-toestemming", chip = {
            val (bg, fg) = if (can) (if (p.dark) Color(0xFF2E4A37) else Color(0xFFDCEBDD)) to (if (p.dark) Color(0xFFA8D5B2) else Color(0xFF2F6B3F))
                else (if (p.dark) Color(0x33E07A70) else Color(0xFFF3D5C6)) to (if (p.dark) Color(0xFFF0B2A9) else Color(0xFF8A3B1E))
            Text(tr(if (can) "notif_enabled" else "notif_not_enabled"), color = fg, fontSize = 12.5.sp, fontWeight = FontWeight.Medium,
                modifier = Modifier.clip(RoundedCornerShape(10.dp)).background(bg).padding(horizontal = 8.dp, vertical = 3.dp).testTag("melding-stand"))
        }) {
            Muted(tr(if (can) "notif_allowed_desc" else "notifications_are_not_allowed_yet_until"), 13.sp, Modifier.padding(top = 6.dp))
            Muted(tr("a_habit_gets_a_reminder_when"), 12.sp, Modifier.padding(top = 4.dp))
            if (!can) {
                // 30 dec (wens van Techpainter): twee gelijke knoppen, even breed en even hoog
                Row(Modifier.padding(top = 8.dp).height(androidx.compose.foundation.layout.IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (Build.VERSION.SDK_INT >= 33) Btn(tr("allow_notifications"), modifier = Modifier.weight(1f).fillMaxHeight().testTag("meldingen-toestaan")) { Ui.askNotifPermission() }
                    Btn(tr("open_settings"), modifier = Modifier.weight(1f).fillMaxHeight().testTag("meldingen-instellingen")) { ctx.startActivity(Intent(AndroidSettings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(AndroidSettings.EXTRA_APP_PACKAGE, ctx.packageName)) }
                }
            } else ArrowLink(tr("test_notification"), "testmelding") { Reminders.testNotice(ctx) }
        }
        // 5.8 (audit): Android 12 kent alleen SCHEDULE_EXACT_ALARM (toestemming van de gebruiker); vanaf 13 geldt USE_EXACT_ALARM
        // (automatisch toegestaan), maar een fabrikant of beleid kan het toch uitzetten: dan een waarschuwing.
        val exact = Reminders.canExact(ctx)
        if (Build.VERSION.SDK_INT in 31..32) InfoPanel(ICON_CLOCK, tr("exact_times_title"), "exact-uitleg") {
            Muted(tr("exact_alarm_12") + if (exact) "" else " " + tr("reminders_may_now_arrive_a_few"), 13.sp, Modifier.padding(top = 6.dp))
            if (!exact) ArrowLink(tr("allow_exact_times")) {
                runCatching { ctx.startActivity(Intent(AndroidSettings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:" + ctx.packageName))) }
            }
        } else if (Build.VERSION.SDK_INT >= 33 && !exact) InfoPanel(ICON_CLOCK, tr("exact_times_title"), "exact-waarschuwing") {
            Muted(tr("exact_alarm_off"), 13.sp, Modifier.padding(top = 6.dp))
            ArrowLink(tr("open_device_settings")) {
                runCatching { ctx.startActivity(Intent(AndroidSettings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + ctx.packageName))) }
            }
        }
        // 5.8 (audit): batterijbesparing kan meldingen uitstellen; alleen uitleg en een link naar de lijst (geen directe vrijstellingsvraag)
        InfoPanel(ICON_BATTERY, tr("battery_title"), "batterij") {
            Muted(tr("battery_explain"), 13.sp, Modifier.padding(top = 6.dp))
            ArrowLink(tr("battery_settings"), "batterij-knop") {
                runCatching { ctx.startActivity(Intent(AndroidSettings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)) }
                    .onFailure { runCatching { ctx.startActivity(Intent(AndroidSettings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + ctx.packageName))) } }
            }
        }
    }
}

/** Zon, maan en scherm (24-raster) voor de weergavekeuze. */
val SUN = listOf("M12 8.5a3.5 3.5 0 1 0 0 7a3.5 3.5 0 1 0 0-7z", "M12 3v2M12 19v2M3 12h2M19 12h2M5.6 5.6l1.4 1.4M17 17l1.4 1.4M5.6 18.4L7 17M17 7l1.4-1.4")
val MOON = listOf("M19.5 14.5A7.5 7.5 0 0 1 9.5 4.5a7.5 7.5 0 1 0 10 10z")
val MONITOR = listOf("M4 5h16a1 1 0 0 1 1 1v9a1 1 0 0 1-1 1H4a1 1 0 0 1-1-1V6a1 1 0 0 1 1-1z", "M9 20h6M12 16v4")
