package app.habittracker

import androidx.compose.ui.text.withStyle

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import kotlinx.coroutines.launch
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/*
 * Gedeelde onderdelen die elk scherm hergebruikt (fase 1): de habitrij.
 */

/**
 * Habitrij: naam, Doel (klein eronder) en planning ("08:00 · ma wo vr", tijdstip altijd op één regel). Geen categoriechip.
 * Met onEdit/onDelete: veeg rechts = bewerken, veeg links = knop "Verwijderen". dragHandle = lang indrukken om te slepen.
 */
@Composable fun HabitRow(h: Habit, modifier: Modifier = Modifier, dragHandle: Modifier = Modifier, bg: Color = habitBg(h),     // kleur van de map
                         onEdit: (() -> Unit)? = null, onDelete: (() -> Unit)? = null, showPlan: Boolean = true,
                         subline: String? = null, deleteLabel: String? = null, inDay: Boolean = false,
                         /** 5.10: klein label achter tijd en dagen (bijv. [EstimateBadge]). */
                         badge: (@Composable () -> Unit)? = null,
                         /** 5.12 (gelijk aan web titleTime): de tijd klein achter de naam. */
                         titleTime: String? = null,
                         /** 22 dec (wens van Techpainter, ook op web): kleinere tekst bij personen in Inspiratie. */
                         nameSp: Float = 16f, trailing: @Composable () -> Unit = {}) {
    val p = LocalPal.current; val db = AppStore.db; val name = h.name(db.lang)
    val content = @Composable {
        // 5.11 (gelijk aan web): kaart met verloop en korte schaduw; groene rand zolang de habit in je planning staat
        Row(Modifier.fillMaxWidth().then(dragHandle).heightIn(min = 56.dp).glassCard(p, RoundedCornerShape(12.dp), bg, if (h.active) androidx.compose.foundation.BorderStroke(2.dp, p.add) else null, frost = false)
            .padding(start = 12.dp, end = 8.dp, top = 8.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                // 5.7: naam en doel altijd volledig (geen afkappen); lange teksten lopen door op meer regels; de naam is groter dan het doel
                if (titleTime == null) Body(name, nameSp.sp, FontWeight.SemiBold)
                // 5.13 (gelijk aan web .rowtime): de tijd loopt in de zin mee, direct achter het laatste woord van de naam
                else Text(androidx.compose.ui.text.buildAnnotatedString {
                        append(name); append("\u2002")
                        pushStyle(androidx.compose.ui.text.SpanStyle(color = p.muted, fontSize = (nameSp * 0.75f).sp, fontWeight = FontWeight.Medium)); append(titleTime.replace(" ", "\u00A0")); pop()
                    }, color = p.ink, fontSize = nameSp.sp, lineHeight = (nameSp + 6f).sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.testTag("habit-titeltijd"))
                h.goal?.takeIf { it.isNotBlank() }?.let { Text(it, color = p.muted, fontSize = if (nameSp < 16f) 12.sp else 13.sp, lineHeight = if (nameSp < 16f) 16.sp else 18.sp, modifier = Modifier.padding(vertical = 3.dp).testTag("habit-doel")) }
                val plain = subline ?: if (showPlan) planLabel(h, db.lang) else null
                // 5.6.2: in de tab Habits achter tijd en dagen "· In dag" als de habit in je planning (Dag) staat. Op een smal scherm loopt de regel netjes door:
                // binnen een onderdeel wordt niet afgebroken (harde spaties), alleen na een middenpunt.
                val dayTag = if (inDay && h.active) tr("in_day") else null
                val line = if (dayTag == null) plain else (listOfNotNull(plain?.takeIf { it.isNotEmpty() }?.split(" · "), listOf(dayTag)).flatten()
                    .joinToString("\u00A0· ") { it.replace(' ', '\u00A0') })
                // 5.5: in de tab Habits linksonder een klein, rustig icoontje naast tijd en dagen (alleen om te zien, niet aan te tikken; geen icoon = geen ruimte)
                val small = h.icon?.takeIf { showPlan && it.isNotEmpty() }
                if (!line.isNullOrEmpty() || small != null || badge != null) Row(Modifier.padding(top = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                    // 5.7: icoontje groter (16), met dezelfde regelhoogte als de inforegel, zodat niets verspringt
                    if (small != null) Text(Emoji.show(small, ""), fontSize = 16.sp, lineHeight = 20.sp, maxLines = 1, softWrap = false,
                        modifier = Modifier.padding(end = 6.dp).testTag("habit-icoontje").clearAndSetSemantics { })
                    if (!line.isNullOrEmpty()) Text(line, color = p.muted, fontSize = 12.sp, lineHeight = 20.sp,
                        modifier = if (dayTag != null) Modifier.testTag("habit-infoline") else Modifier)
                    badge?.invoke()
                }
            }
            Spacer(Modifier.width(8.dp))
            trailing()
        }
    }
    if (onEdit != null || onDelete != null) SwipeCard(onEdit = onEdit ?: {}, onDelete = onDelete ?: {}, modifier = modifier,
        deleteLabel = deleteLabel ?: tr("delete_0", name)) { content() }
    else Box(modifier) { content() }
}


/**
 * 5.6.2: icoon vóór een naam in een lijst (Dag en Maand). [slot] = minstens één habit in deze lijst heeft een icoon:
 * dan krijgt elke regel een vak van dezelfde breedte (ook zonder icoon), zodat alle namen op dezelfde x beginnen.
 * Heeft geen enkele habit een icoon, dan is er geen vak en begint de naam helemaal links.
 */
@Composable fun IconSlot(icon: String?, slot: Boolean, sizeSp: Float, modifier: Modifier = Modifier, emptyTag: String = "icoonvak", content: @Composable () -> Unit) {
    val has = !icon.isNullOrEmpty()
    if (!has && !slot) return
    val measurer = androidx.compose.ui.text.rememberTextMeasurer(); val density = androidx.compose.ui.platform.LocalDensity.current
    // vaste breedte: een gewone emoji in dezelfde grootte (alle iconen zijn emoji en dus ongeveer even breed)
    val w = androidx.compose.runtime.remember(sizeSp, density) { with(density) { measurer.measure("😀", androidx.compose.ui.text.TextStyle(fontSize = sizeSp.sp), softWrap = false, maxLines = 1).size.width.toDp() } }
    Box(modifier.then(if (slot) Modifier.width(w) else Modifier).then(if (has) Modifier else Modifier.testTag(emptyTag)), contentAlignment = Alignment.Center) {
        if (has) Box(Modifier.wrapContentWidth(unbounded = true)) { content() }
    }
}
