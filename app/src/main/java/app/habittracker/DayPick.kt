package app.habittracker

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale

/*
 * Datum en dagkeuze (3.7). De gekozen dag geldt voor Te doen.
 * Links de datum op één regel, een tik opent de datumkiezer, vegen over de datumbalk wisselt van dag.
 */

object Days {
    private fun loc(lang: String): Locale = I18n.locale(lang)
    /** "Vandaag", "Gisteren", "Morgen", anders "wo 2 dec" (met jaartal als het niet dit jaar is). */
    fun label(key: String, todayKey: String, lang: String): String {
        val d = LocalDate.parse(key); val t0 = LocalDate.parse(todayKey)
        return when (d) {
            t0 -> trl(lang, "day_today")
            t0.minusDays(1) -> trl(lang, "yesterday")
            t0.plusDays(1) -> trl(lang, "tomorrow")
            else -> {
                val pat = "EEE d MMM"
                val s = d.format(DateTimeFormatter.ofPattern(pat, loc(lang))).replace(".", "")
                if (d.year != t0.year) "$s ${d.year}" else s
            }
        }
    }
    /** "30 november" (met jaartal als het niet dit jaar is), voor de hint in Vandaag. */
    fun long(key: String, todayKey: String, lang: String): String {
        val d = LocalDate.parse(key)
        return d.format(DateTimeFormatter.ofPattern(if (d.year != LocalDate.parse(todayKey).year) "d MMMM yyyy" else "d MMMM", loc(lang)))
    }
    /** 5.13 (gelijk aan web): "zaterdag 12 december" (met jaartal als het niet dit jaar is), voor "Gepland voor …". */
    fun longLabel(key: String, todayKey: String, lang: String): String {
        val d = LocalDate.parse(key); val y = d.year != LocalDate.parse(todayKey).year
        val pat = when (lang) {
            "en" -> if (y) "EEEE MMMM d yyyy" else "EEEE MMMM d"
            "de" -> if (y) "EEEE d. MMMM yyyy" else "EEEE d. MMMM"
            "es" -> if (y) "EEEE d 'de' MMMM 'de' yyyy" else "EEEE d 'de' MMMM"
            else -> if (y) "EEEE d MMMM yyyy" else "EEEE d MMMM"
        }
        return d.format(DateTimeFormatter.ofPattern(pat, loc(lang)))
    }
    /** Volledige datum voor de schermlezer. */
    fun spoken(key: String, lang: String): String = LocalDate.parse(key).format(DateTimeFormatter.ofPattern("EEEE d MMMM yyyy", loc(lang)))
    fun shift(key: String, n: Long): String = LocalDate.parse(key).plusDays(n).toString()
}

/** Kies een dag; vandaag = null (zodat "vandaag" na middernacht vanzelf meeschuift). */
fun selectDay(key: String) { Ui.day = if (key == today()) null else key }

/**
 * Bovenbalk: datum links, chip "Vandaag" direct rechts ervan (alleen als je een andere dag bekijkt), rechts het tandwiel ([trailing]).
 * Past het niet op één regel (smal toestel, grote letters), dan krijgt de chip een eigen smalle rij eronder.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable fun DateBar(onChange: () -> Unit, trailing: @Composable () -> Unit) {
    val p = LocalPal.current; val lang = AppStore.db.lang
    val now = today(); val sel = Ui.selDate(); val isToday = sel == now
    var picking by remember { mutableStateOf(false) }
    val go: (String) -> Unit = { k -> selectDay(k); onChange() }
    var dragX by remember { mutableFloatStateOf(0f) }
    Layout(
        modifier = Modifier.fillMaxWidth().padding(bottom = 6.dp)
            // vegen over de datumbalk: naar links = volgende dag, naar rechts = vorige dag
            .pointerInput(sel) {
                detectHorizontalDragGestures(onDragStart = { dragX = 0f }, onDragEnd = {
                    val limit = 60.dp.toPx()
                    if (dragX <= -limit) go(Days.shift(sel, 1)) else if (dragX >= limit) go(Days.shift(sel, -1))
                    dragX = 0f
                }) { _, d -> dragX += d }
            },
        content = {
            // 5.0: ‹ [Vandaag] ›  — enkele aanhalingshoeken (U+2039/U+203A) als echte tekens, licht en zonder tikanimatie
            Row(verticalAlignment = Alignment.CenterVertically) {
                DayArrow("\u2039", tr("previous_day")) { go(Days.shift(sel, -1)) }
                // pilvorm zoals de categorielabels (volledig afgeronde uiteinden); raakvlak blijft 48dp hoog, het beige vlak eromheen is compacter
                Box(Modifier.weight(1f, fill = false).heightIn(min = 48.dp)
                        .clickable(role = Role.Button, onClickLabel = tr("choose_date")) { picking = true }
                        .semantics {
                            heading(); contentDescription = Days.spoken(sel, lang) + tr("choose_date_2")
                            customActions = listOf(
                                CustomAccessibilityAction(tr("previous_day")) { go(Days.shift(sel, -1)); true },
                                CustomAccessibilityAction(tr("next_day")) { go(Days.shift(sel, 1)); true })
                        }, contentAlignment = Alignment.Center) {
                    FitText(Days.label(sel, now, lang), 20f, 13f, photoText(p.ink, strong = true), weight = FontWeight.Bold,      // 5.5: lange woorden (Aujourd'hui) worden kleiner, niet afgekapt
                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp))      // 5.11 (gelijk aan web): geen vlak achter de datum; 31 dec: pijltjes dichter op de datum
                }
                DayArrow("\u203A", tr("next_day")) { go(Days.shift(sel, 1)) }
            }
            Box { if (!isToday) TodayChip { go(now) } }
            Box { trailing() }
        }
    ) { ms, c ->
        val w = c.maxWidth
        val sm = ms[2].measure(Constraints())
        val chip = ms[1].measure(Constraints())
        val dateFull = ms[0].maxIntrinsicWidth(sm.height)
        // 31 dec (Techpainter): "terug naar vandaag" blijft op dezelfde regel zolang de datum (die zo nodig kleiner wordt) nog redelijk past
        val oneRow = dateFull + chip.width + sm.width <= w || w - chip.width - sm.width >= 168.dp.roundToPx()
        val date = ms[0].measure(Constraints(maxWidth = maxOf(0, w - sm.width - if (oneRow) chip.width else 0)))
        val rowH = maxOf(date.height, chip.height, sm.height)
        val h = if (oneRow || chip.width == 0) rowH else rowH + chip.height
        layout(w, h) {
            date.place(0, (rowH - date.height) / 2)
            sm.place(w - sm.width, (rowH - sm.height) / 2)
            if (oneRow) chip.place(date.width, (rowH - chip.height) / 2) else chip.place(0, rowH)
        }
    }
    if (picking) {
        val st = rememberDatePickerState(initialSelectedDateMillis = LocalDate.parse(sel).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli())
        DatePickerDialog(onDismissRequest = { picking = false },
            confirmButton = { TextButton(onClick = {
                st.selectedDateMillis?.let { go(java.time.Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate().toString()) }; picking = false
            }) { Text(tr("choose")) } },
            dismissButton = { TextButton(onClick = { picking = false }) { Text(tr("cancel")) } }) {
            DatePicker(st, showModeToggle = true)       // jaar en maand kies je snel via de kop van de kiezer
        }
    }
}

/**
 * 5.0: ‹ of › (raakvlak 44×48dp, onzichtbaar): licht (300), 30sp, in de tabkleur, zonder ripple, schaal of kleurwisseling.
 * Lettertype: de systeem-sans-serif (Roboto Light) tekent deze hoekjes netjes; alleen voor deze twee tekens gekozen.
 */
@Composable private fun DayArrow(arrow: String, label: String, onClick: () -> Unit) {
    val p = LocalPal.current
    // 31 dec (Techpainter): smaller (36 breed, 48 hoog), zodat de pijltjes dichter op de datum staan en "terug naar vandaag" op dezelfde regel past
    Box(Modifier.size(width = 36.dp, height = 48.dp)
        .clickable(interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }, indication = null, role = Role.Button, onClick = onClick)
        .semantics { contentDescription = label }, contentAlignment = Alignment.Center) {
        // 22 dec (Techpainter): dezelfde kleur als de datum (Today)
        Text(arrow, color = photoText(p.ink, strong = true), fontSize = 30.sp, fontWeight = FontWeight.Light, fontFamily = androidx.compose.ui.text.font.FontFamily.SansSerif,
            maxLines = 1, softWrap = false, style = androidx.compose.ui.text.TextStyle(lineHeight = 30.sp,
                lineHeightStyle = androidx.compose.ui.text.style.LineHeightStyle(androidx.compose.ui.text.style.LineHeightStyle.Alignment.Center, androidx.compose.ui.text.style.LineHeightStyle.Trim.Both),
                platformStyle = androidx.compose.ui.text.PlatformTextStyle(includeFontPadding = false)))
    }
}

/** Kleine ronde knop met een kalendertje (raakvlak 48dp): terug naar vandaag. */
@Composable private fun TodayChip(onClick: () -> Unit) {
    val p = LocalPal.current
    Box(Modifier.sizeIn(minWidth = 48.dp, minHeight = 48.dp).clickable(role = Role.Button, onClick = onClick).semantics { contentDescription = tr("back_to_today") },
        contentAlignment = Alignment.Center) {
        // 4.9: compact, alleen het ↻-icoon (de tekst staat in de schermlezer)
        // 22 dec (wens van Techpainter): hetzelfde groen als de quoteknop
        Box(Modifier.size(32.dp).clip(CircleShape).background(p.sage.copy(alpha = .16f)), contentAlignment = Alignment.Center) {
            // 22 dec (wens van Techpainter, gelijk aan web CalendarDot): een kalendertje met een stip in plaats van ↻
            androidx.compose.foundation.Canvas(Modifier.size(18.dp)) {
                val k = size.minDimension / 24f; val w = 2f * k; val c = p.sage
                drawRoundRect(c, topLeft = androidx.compose.ui.geometry.Offset(3f * k, 5f * k), size = androidx.compose.ui.geometry.Size(18f * k, 16f * k),
                    cornerRadius = androidx.compose.ui.geometry.CornerRadius(3f * k), style = androidx.compose.ui.graphics.drawscope.Stroke(w))
                drawLine(c, androidx.compose.ui.geometry.Offset(3f * k, 10f * k), androidx.compose.ui.geometry.Offset(21f * k, 10f * k), w)
                drawLine(c, androidx.compose.ui.geometry.Offset(8f * k, 3f * k), androidx.compose.ui.geometry.Offset(8f * k, 7f * k), w, androidx.compose.ui.graphics.StrokeCap.Round)
                drawLine(c, androidx.compose.ui.geometry.Offset(16f * k, 3f * k), androidx.compose.ui.geometry.Offset(16f * k, 7f * k), w, androidx.compose.ui.graphics.StrokeCap.Round)
                drawCircle(c, 1.8f * k, androidx.compose.ui.geometry.Offset(12f * k, 15.5f * k))
            }
        }
    }
}
