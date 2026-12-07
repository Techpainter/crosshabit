package app.habittracker

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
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
                         subline: String? = null, deleteLabel: String? = null, trailing: @Composable () -> Unit = {}) {
    val p = LocalPal.current; val db = AppStore.db; val name = h.name(db.lang)
    val content = @Composable {
        Row(Modifier.fillMaxWidth().then(dragHandle).heightIn(min = 56.dp).clip(RoundedCornerShape(12.dp)).background(bg)
            .border(if (h.active) 2.5.dp else 1.dp, if (h.active) p.acc.copy(alpha = .7f) else p.line, RoundedCornerShape(12.dp))      // 5.3: dikkere rand = staat in je planning
            .padding(start = 12.dp, end = 8.dp, top = 8.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Body(name, 15.sp, FontWeight.SemiBold)
                h.goal?.takeIf { it.isNotBlank() }?.let { Text(it, color = p.muted, fontSize = 12.sp, maxLines = 2, overflow = TextOverflow.Ellipsis) }
                val line = subline ?: if (showPlan) planLabel(h, db.lang) else null
                // 5.5: in de tab Habits linksonder een klein, rustig icoontje naast tijd en dagen (alleen om te zien, niet aan te tikken; geen icoon = geen ruimte)
                val small = h.icon?.takeIf { showPlan && it.isNotEmpty() }
                if (!line.isNullOrEmpty() || small != null) Row(Modifier.padding(top = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (small != null) Text(Emoji.show(small, ""), fontSize = 11.sp, lineHeight = 12.sp, maxLines = 1, softWrap = false,
                        modifier = Modifier.padding(end = 5.dp).alpha(.85f).testTag("habit-icoontje").clearAndSetSemantics { })
                    if (!line.isNullOrEmpty()) Text(line, color = p.muted, fontSize = 12.sp, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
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
