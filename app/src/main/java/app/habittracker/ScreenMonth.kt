package app.habittracker

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.roundToInt

private val CELL_TEXT = TextStyle(lineHeight = 10.sp, lineHeightStyle = LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.Both),
    platformStyle = PlatformTextStyle(includeFontPadding = false))

/** Maand: voltooiing per dag op basis van de afvinkingen (historie blijft, ook na wijzigen of verwijderen). */
@Composable fun MonthScreen() {
    val p = LocalPal.current; val db = AppStore.db
    var off by rememberSaveable { mutableIntStateOf(0) }
    val filter = Ui.filters["month"] ?: ALL
    val now = LocalDate.now(Reminders.zone); val first = now.withDayOfMonth(1).plusMonths(off.toLong())
    val n = first.lengthOfMonth(); val upto = if (off == 0) now.dayOfMonth else n
    val loc = Locale.forLanguageTag(if (db.lang == "en") "en-GB" else "nl-NL")
    Row(Modifier.fillMaxWidth().padding(bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        NavBtn("‹", t("Vorige maand", "Previous month"), true) { off-- }
        Text(first.format(DateTimeFormatter.ofPattern("MMMM yyyy", loc)).replaceFirstChar { it.titlecase(loc) }, color = p.ink, fontSize = 16.sp,
            fontWeight = FontWeight.Bold, textAlign = TextAlign.Center, modifier = Modifier.weight(1f))
        NavBtn("›", t("Volgende maand", "Next month"), off < 0) { if (off < 0) off++ }
    }
    // 5.3: zoekbalk (zoals bij Inspiratie) met het filter ernaast. Bij zoeken schuift het veld omhoog, maar maand en jaar blijven in beeld.
    var query by rememberSaveable { mutableStateOf("") }
    var focused by remember { mutableStateOf(false) }
    // 5.4: het filter staat links ín het zoekveld (zoals in Habits); rechts ernaast het sorteericoon (zoals in de andere tabbladen)
    Row(Modifier.fillMaxWidth().padding(bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        MonthSearch(query, { focused = it }, Modifier.weight(1f)) { query = it }
        SortIcon(db.settings.monthSort, 26.dp, MONTH_SORTS, default = "color") { db.setMonthSort(it) }
    }
    FilterChip("month")
    val q = query.trim()
    // 5.3: alleen habits waarin deze maand iets is afgevinkt, en habits met dezelfde mapkleur bij elkaar (in de volgorde waarin de kleur voor het eerst voorkomt)
    // 5.4: in de gekozen volgorde (standaard "Op kleur")
    val all = db.sortMonth(db.month(first, filter).filter { it.days.isNotEmpty() || it.partial.isNotEmpty() })
    val total = all.sumOf { it.days.size }
    if (all.isEmpty()) { Muted(t("Nog niets om te tellen.", "Nothing to count yet."), 15.sp, Modifier.padding(16.dp)); return }
    Muted(t("In totaal $total keer afgevinkt${if (off == 0) " tot nu toe" else ""}, over $upto dagen.", "Ticked off $total times in total${if (off == 0) " so far" else ""}, over $upto days."),
        13.sp, Modifier.padding(bottom = 8.dp))
    val rows = if (q.isEmpty()) all else all.filter { monthMatches(it.name, q) }
    if (rows.isEmpty()) Muted(t("Geen habit gevonden voor \"$q\".", "No habit found for \"$q\"."), 14.sp, Modifier.padding(vertical = 8.dp, horizontal = 4.dp))
    val lead = first.dayOfWeek.value - 1
    val letters = dayLetters(db.lang).map { it.lowercase() }
    for (r in rows) key(r.habitId) {
        // tijdens zoeken staan de kalenders van de treffers open; anders tik je op de balk om uit of in te klappen
        val open = q.isNotEmpty() || MonthOpen[r.habitId] == true
        MonthCard(r, db.habit(r.habitId)?.let { db.habitColor(it) }?.let { pastel(it, p) }, open, upto, n, lead, letters, today = if (off == 0) now.dayOfMonth else 0) { MonthOpen[r.habitId] = !(MonthOpen[r.habitId] ?: false) }
    }
    // zolang je zoekt, blijft de zoekbalk bovenaan staan: genoeg ruimte eronder, ook bij weinig treffers
    if (q.isNotEmpty() || focused) Spacer(Modifier.height(with(androidx.compose.ui.platform.LocalDensity.current) { (Ui.viewport?.height ?: 0f).toDp() }))
}

/** Welke habits in Maand zijn uitgeklapt (blijft zo zolang de app open is). */
private val MonthOpen = mutableStateMapOf<String, Boolean>()

/** Zoekt in de naam van de habit, zonder op hoofdletters of accenten te letten. */
fun monthMatches(name: String, q: String): Boolean {
    fun norm(x: String) = java.text.Normalizer.normalize(x, java.text.Normalizer.Form.NFD).replace(Regex("\\p{M}+"), "").lowercase()
    return norm(name).contains(norm(q.trim()))
}

/**
 * 5.3: één habit in Maand: een uitklapbare balk in de kleur van de map (zonder mapkleur: rustig beige) met naam en telling.
 * De kalender klapt open op dezelfde manier als het quotevak. In de kalender heeft alleen een afgevinkte dag de kleur van de map.
 */
@Composable private fun MonthCard(r: Db.MonthRow, tint: androidx.compose.ui.graphics.Color?, open: Boolean, upto: Int, n: Int, lead: Int, letters: List<String>, today: Int, onToggle: () -> Unit) {
    val p = LocalPal.current
    Column(Modifier.fillMaxWidth().padding(bottom = 8.dp).clip(RoundedCornerShape(12.dp)).background(p.surface).border(1.dp, p.line, RoundedCornerShape(12.dp))) {
        // 5.4: geen klikanimatie (geen rimpel) bij tikken op de balk
        Row(Modifier.fillMaxWidth().background(tint ?: p.dateBg).clickable(interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }, indication = null,
                role = Role.Button, onClick = onToggle)
            .semantics { contentDescription = t("${r.name}: ${r.days.size} van $upto dagen", "${r.name}: ${r.days.size} of $upto days")
                stateDescription = if (open) t("uitgeklapt", "expanded") else t("ingeklapt", "collapsed") }
            .padding(horizontal = 12.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Body(r.name, 15.sp, FontWeight.SemiBold, Modifier.weight(1f).padding(end = 12.dp))
            Body("${r.days.size}×", 15.sp, FontWeight.Bold); Muted("  ${(r.days.size * 100f / upto).roundToInt()}%", 12.sp)
            Text(if (open) "▴" else "▾", color = p.muted, fontSize = 14.sp, modifier = Modifier.padding(start = 10.dp))
        }
        androidx.compose.animation.AnimatedVisibility(open,
            // 5.4: rustig uitklappen zonder na te veren
            enter = androidx.compose.animation.expandVertically(androidx.compose.animation.core.tween(220, easing = androidx.compose.animation.core.FastOutSlowInEasing), expandFrom = Alignment.Top) +
                androidx.compose.animation.fadeIn(androidx.compose.animation.core.tween(220)),
            exit = androidx.compose.animation.shrinkVertically(androidx.compose.animation.core.spring(stiffness = 600f), shrinkTowards = Alignment.Top) +
                androidx.compose.animation.fadeOut(androidx.compose.animation.core.tween(150))) {
            Column(Modifier.padding(start = 12.dp, end = 12.dp, top = 8.dp, bottom = 10.dp).semantics(mergeDescendants = true) { contentDescription = t("Kalender ${r.name}", "Calendar ${r.name}") }) {
                Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) { letters.forEach { Text(it, Modifier.weight(1f), color = p.muted, fontSize = 10.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center) } }
                (List(lead) { 0 } + (1..n).toList()).chunked(7).forEach { week ->
                    Row(Modifier.padding(top = 3.dp), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                        for (i in 0 until 7) {
                            val d = week.getOrNull(i) ?: 0
                            if (d == 0) Spacer(Modifier.weight(1f).height(20.dp)) else {
                                val on = d in r.days; val part = d in r.partial          // deels: niet alle tijdstippen afgevinkt
                                val isToday = d == today && !on && !part                    // 5.4: vandaag zonder afvinking: iets donkerder beige
                                Box(Modifier.weight(1f).height(20.dp).alpha(if (d > upto) .35f else 1f).clip(RoundedCornerShape(4.dp))
                                    .background(when { on -> tint ?: p.acc; part -> (tint ?: p.acc).copy(alpha = .4f); isToday -> p.todayCell; else -> p.line })
                                    .then(if (isToday) Modifier.semantics { stateDescription = t("vandaag", "today") }.testTag("maand-vandaag") else Modifier)
                                    .then(if (tint != null && (on || part)) Modifier.border(1.dp, p.ink.copy(alpha = .28f), RoundedCornerShape(4.dp)) else Modifier),
                                    contentAlignment = Alignment.Center) {
                                    Text("$d", fontSize = 10.sp, color = when { on -> if (tint != null) p.ink else p.on; part -> p.ink; else -> p.muted },
                                        fontWeight = if (on && tint != null) FontWeight.Bold else null, style = CELL_TEXT)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

/** Zoekveld in Maand: zelfde stijl als bij Inspiratie (vergrootglas links, microfoon rechts). */
@Composable private fun MonthSearch(query: String, onFocus: (Boolean) -> Unit, modifier: Modifier, onQuery: (String) -> Unit) {
    val p = LocalPal.current; val keyboard = androidx.compose.ui.platform.LocalSoftwareKeyboardController.current
    val label = t("Zoek in je habits", "Search your habits")
    // 56dp marge: de rij met maand en jaar (40dp + ruimte) blijft boven het veld in beeld
    androidx.compose.material3.OutlinedTextField(query, { onQuery(it.take(60)) }, modifier.scrollToTopOnFocus(56.dp, key = query.isEmpty()).onFocusChanged { onFocus(it.isFocused) }, singleLine = true,
        placeholder = { Text(label, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis) },
        leadingIcon = { FilterButton("month") },
        trailingIcon = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (query.isNotEmpty()) Box(Modifier.size(40.dp).clip(androidx.compose.foundation.shape.CircleShape).clickable(role = Role.Button) { onQuery("") }
                    .semantics { contentDescription = t("Zoekterm wissen", "Clear search") }, contentAlignment = Alignment.Center) { Text("✕", color = p.muted, fontSize = 15.sp) }
                SpeechMic(query, 60, label) { onQuery(it) }
            }
        },
        keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(capitalization = androidx.compose.ui.text.input.KeyboardCapitalization.Sentences, autoCorrectEnabled = false, imeAction = androidx.compose.ui.text.input.ImeAction.Search),
        keyboardActions = androidx.compose.foundation.text.KeyboardActions(onSearch = { keyboard?.hide() }), shape = RoundedCornerShape(12.dp),
        colors = androidx.compose.material3.OutlinedTextFieldDefaults.colors(focusedBorderColor = p.acc, unfocusedBorderColor = p.line, focusedContainerColor = p.surface, unfocusedContainerColor = p.surface,
            focusedTextColor = p.ink, unfocusedTextColor = p.ink, cursorColor = p.acc, focusedPlaceholderColor = p.muted, unfocusedPlaceholderColor = p.muted))
}

@Composable private fun NavBtn(txt: String, label: String, enabled: Boolean, onClick: () -> Unit) {
    val p = LocalPal.current
    Box(Modifier.size(40.dp).alpha(if (enabled) 1f else .35f).clip(RoundedCornerShape(10.dp)).background(p.surface).border(1.dp, p.line, RoundedCornerShape(10.dp))
        .clickable(enabled = enabled, role = Role.Button, onClick = onClick).semantics { contentDescription = label }, contentAlignment = Alignment.Center) { Text(txt, color = p.ink, fontSize = 18.sp) }
}
