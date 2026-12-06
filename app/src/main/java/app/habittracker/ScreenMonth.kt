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
import androidx.compose.ui.layout.layout
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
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
    Row(Modifier.padding(bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) { FilterButton("month"); FilterChip("month", Modifier) }
    val rows = db.month(first, filter).filter { it.days.isNotEmpty() || off == 0 }
    val total = rows.sumOf { it.days.size }
    if (rows.isEmpty()) { Muted(t("Nog niets om te tellen.", "Nothing to count yet."), 15.sp, Modifier.padding(16.dp)); return }
    Muted(t("In totaal $total keer afgevinkt${if (off == 0) " tot nu toe" else ""}, over $upto dagen.", "Ticked off $total times in total${if (off == 0) " so far" else ""}, over $upto days."),
        13.sp, Modifier.padding(bottom = 8.dp))
    val lead = first.dayOfWeek.value - 1
    val letters = dayLetters(db.lang).map { it.lowercase() }
    for (r in rows) Card {
        // 4.9: vakjes in de kleur van de map van de habit (zonder mapkleur: de accentkleur)
        val tint = db.habit(r.habitId)?.let { db.habitColor(it) }?.let { pastel(it, p) }
        // 5.2: een balk in de kleur van de map achter de naam, over de hele breedte van de kaart. De dagen zelf krijgen die kleur alleen als ze zijn afgevinkt.
        Row(Modifier.then(if (tint != null) Modifier.fullBleed(12.dp, 10.dp).background(tint).padding(horizontal = 12.dp, vertical = 8.dp) else Modifier),
            verticalAlignment = Alignment.CenterVertically) {
            Body(r.name, 15.sp, FontWeight.SemiBold, Modifier.weight(1f).padding(end = 12.dp))      // 4.9: wat meer lucht tot de telling
            Row(Modifier.padding(start = 4.dp, top = 2.dp, bottom = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                Body("${r.days.size}×", 15.sp, FontWeight.Bold); Muted("  ${(r.days.size * 100f / upto).roundToInt()}%", 12.sp)
            }
        }
        Column(Modifier.padding(top = 6.dp).semantics(mergeDescendants = true) { contentDescription = t("${r.name}: ${r.days.size} van $upto dagen", "${r.name}: ${r.days.size} of $upto days") }) {
            Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) { letters.forEach { Text(it, Modifier.weight(1f), color = p.muted, fontSize = 10.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center) } }
            (List(lead) { 0 } + (1..n).toList()).chunked(7).forEach { week ->
                Row(Modifier.padding(top = 3.dp), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                    for (i in 0 until 7) {
                        val d = week.getOrNull(i) ?: 0
                        if (d == 0) Spacer(Modifier.weight(1f).height(20.dp)) else {
                            val on = d in r.days; val part = d in r.partial          // deels: niet alle tijdstippen afgevinkt
                            Box(Modifier.weight(1f).height(20.dp).alpha(if (d > upto) .35f else 1f).clip(RoundedCornerShape(4.dp))
                                .background(when { on -> tint ?: p.acc; part -> (tint ?: p.acc).copy(alpha = .4f); else -> p.line })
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
/** Laat een element de opvulling van de kaart negeren: [side] links en rechts, [top] bovenaan, zodat het tot de randen van de kaart loopt. */
private fun Modifier.fullBleed(side: androidx.compose.ui.unit.Dp, top: androidx.compose.ui.unit.Dp) = this.layout { m, c ->
    val sx = side.roundToPx(); val ty = top.roundToPx()
    val w = (if (c.hasBoundedWidth) c.maxWidth else 0) + 2 * sx
    val pl = m.measure(c.copy(minWidth = w, maxWidth = w))
    layout(c.maxWidth, (pl.height - ty).coerceAtLeast(0)) { pl.place(-sx, -ty) }
}
@Composable private fun NavBtn(txt: String, label: String, enabled: Boolean, onClick: () -> Unit) {
    val p = LocalPal.current
    Box(Modifier.size(40.dp).alpha(if (enabled) 1f else .35f).clip(RoundedCornerShape(10.dp)).background(p.surface).border(1.dp, p.line, RoundedCornerShape(10.dp))
        .clickable(enabled = enabled, role = Role.Button, onClick = onClick).semantics { contentDescription = label }, contentAlignment = Alignment.Center) { Text(txt, color = p.ink, fontSize = 18.sp) }
}
