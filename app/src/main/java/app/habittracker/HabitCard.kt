package app.habittracker

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/*
 * 5.12 (gelijk aan web, versie 25-27, Techpainter): de habitkaart in Habits.
 * Dicht: icoonvak, naam (met klein de tijd en "+n" eronder), een v-tje en de agendaschakelaar.
 * Open (tik op de naam of het v-tje): het doel, dan de dagknoppen als één verzonken balk met Once, en het potlood.
 * Tik op het icoonvak = icoon kiezen; vegen naar rechts = bewerken, naar links = verwijderen.
 */

/** Welke kaarten openstaan (onthouden zolang de app draait). */
object HabitCardState {
    val open = mutableStateMapOf<String, Boolean>()
    /** De kalenderknop in Habits: dagknoppen bij alle habits tonen of verbergen (onthouden op dit toestel). Ook zelf opengeklapte kaarten gaan mee. */
    var all by mutableStateOf(false)
    private var loaded = false
    fun load(ctx: android.content.Context) { if (!loaded) { loaded = true; all = DeviceHints.flag(ctx, "days-all") } }
    fun toggleAll(ctx: android.content.Context) { all = !all; open.clear(); DeviceHints.setFlag(ctx, "days-all", all) }
}

/** Kleur van een aangezette dagknop: niet doorzichtig, licht groen (gelijk aan web). */
fun wkOnColor(p: Pal): Color = if (p.dark) Color(0xFF5A8B67) else Color(0xFFB6D1BC)
fun wkOnInk(p: Pal): Color = if (p.dark) Color(0xFFF3F8F4) else Color(0xFF1E3326)
/** Onthouden dagen terwijl het schema uit staat: licht grijsblauw. */
fun wkPickColor(p: Pal): Color = if (p.dark) Color(0xFF3A4652) else Color(0xFFDCE5EC)

@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable fun HabitCard(h: Habit, modifier: Modifier = Modifier, dragHandle: Modifier = Modifier, onEdit: () -> Unit, onDelete: () -> Unit) {
    val p = LocalPal.current; val db = AppStore.db; val ctx = LocalContext.current; val view = LocalView.current
    val name = h.name(db.lang); val now = today()
    val reduced = rememberReducedMotion()
    HabitCardState.load(ctx)
    val open = HabitCardState.open[h.id] ?: HabitCardState.all
    // naar deze habit springen (uit de zoeklijst): in beeld schuiven en even iets groter (met animaties beperken: kort een salie rand)
    val bring = remember { androidx.compose.foundation.relocation.BringIntoViewRequester() }
    val grow = remember { androidx.compose.animation.core.Animatable(1f) }
    var ring by remember { mutableStateOf(false) }
    LaunchedEffect(HabitJump.n) {
        if (HabitJump.id != h.id || HabitJump.n == 0) return@LaunchedEffect
        HabitJump.id = null
        kotlinx.coroutines.delay(60); runCatching { bring.bringIntoView() }; kotlinx.coroutines.delay(if (reduced) 0 else 300)
        if (reduced) { ring = true; kotlinx.coroutines.delay(900); ring = false }
        else { grow.animateTo(1.035f, tween(200)); grow.animateTo(1f, tween(320)) }
    }
    var picking by remember { mutableStateOf(false) }
    val bg = habitBg(h)
    val green = db.inAgenda(h, now)
    val shape = RoundedCornerShape(16.dp)
    val toggle = { HabitCardState.open[h.id] = !open }
    val paused = db.isPausedHabit(h)
    val content = @Composable {
        Column(Modifier.fillMaxWidth().then(dragHandle).testTag("habitkaart")
            .bringIntoViewRequester(bring).graphicsLayer { scaleX = grow.value; scaleY = grow.value; alpha = if (paused) .45f else 1f }
            .glassCard(p, shape, bg, if (ring) BorderStroke(2.dp, p.sage) else if (green) BorderStroke(2.dp, p.add) else null)
            .padding(start = 10.dp, end = 8.dp, top = 10.dp, bottom = 10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                // icoonvak: iets donkerder dan de kaart, zonder schaduw; tik = icoon kiezen
                Box(Modifier.size(44.dp).clip(RoundedCornerShape(12.dp)).background(if (p.dark) Color.White.copy(alpha = .07f) else Color.Black.copy(alpha = .06f))
                    .clickable(role = Role.Button, onClickLabel = tr("choose_icon_for_0", name)) { picking = true }
                    .semantics { contentDescription = tr("choose_icon_for_0", name) }.testTag("ri-emoji"), contentAlignment = Alignment.Center) {
                    if (h.icon.isNullOrEmpty()) Box(Modifier.clearAndSetSemantics { }) { SmileyPlus(20.dp) }
                    else Text(Emoji.show(h.icon, ""), fontSize = 22.sp, modifier = Modifier.clearAndSetSemantics { })
                }
                Spacer(Modifier.width(10.dp))
                // naam (tik = open/dicht) met klein de tijd eronder
                Column(Modifier.weight(1f).clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, role = Role.Button, onClick = toggle)
                    .semantics { stateDescription = if (open) tr("expanded") else tr("collapsed") }.testTag("hc-name")) {
                    Text(name, color = p.ink, fontSize = 15.sp, lineHeight = 19.sp, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    val times = h.times
                    if (times.isNotEmpty()) Text(times.first() + if (times.size > 1) "  +${times.size - 1}" else "", color = p.muted, fontSize = 12.sp, lineHeight = 16.sp,
                        modifier = Modifier.padding(top = 1.dp).testTag("hc-when"))
                }
                // v-tje: draait soepel 180 graden met een lichte veer
                val rot by animateFloatAsState(if (open) 180f else 0f, if (reduced) tween(0) else spring(dampingRatio = .62f, stiffness = Spring.StiffnessMediumLow), label = "chev")
                Box(Modifier.size(32.dp).clip(CircleShape).clickable(role = Role.Button, onClickLabel = if (open) tr("collapsed") else tr("expanded"), onClick = toggle),
                    contentAlignment = Alignment.Center) {
                    Canvas(Modifier.size(12.dp).rotate(rot)) {
                        val w = 1.8.dp.toPx()
                        drawLine(p.ink, Offset(0f, size.height * .3f), Offset(size.width / 2, size.height * .75f), w, StrokeCap.Round)
                        drawLine(p.ink, Offset(size.width / 2, size.height * .75f), Offset(size.width, size.height * .3f), w, StrokeCap.Round)
                    }
                }
                Spacer(Modifier.width(4.dp))
                PlanSwitch(h)
            }
            AnimatedVisibility(open, enter = if (reduced) fadeIn(tween(0)) else expandVertically(spring(dampingRatio = .78f, stiffness = Spring.StiffnessMediumLow)) + fadeIn(tween(220)),
                exit = if (reduced) fadeOut(tween(0)) else shrinkVertically(tween(240)) + fadeOut(tween(180))) {
                Column(Modifier.padding(start = 54.dp, top = 8.dp)) {
                    h.goal?.takeIf { it.isNotBlank() }?.let {
                        Text(it, color = p.muted, fontSize = 13.sp, lineHeight = 18.sp, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(bottom = 8.dp).testTag("habit-doel"))
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        WeekButtons(h, Modifier.weight(1f))
                        Box(Modifier.size(40.dp).clip(CircleShape).clickable(role = Role.Button, onClickLabel = tr("edit")) { onEdit() }
                            .semantics { contentDescription = tr("edit") + ": " + name }.testTag("habit-bewerk"), contentAlignment = Alignment.Center) {
                            SvgPaths(listOf("M4.5 19.5h3.8L18.6 9.2a2.2 2.2 0 0 0-3.1-3.1L5.2 16.4z", "M14 7.6l3.1 3.1"), 17.dp, p.muted, 1.9f)
                        }
                    }
                }
            }
        }
    }
    SwipeCard(onEdit = onEdit, onDelete = onDelete, modifier = modifier, deleteLabel = tr("delete_0", name)) { content() }
    if (picking) EmojiSheet(clearable = true, onDismiss = { picking = false }) { e -> AppStore.db.setHabitIcon(h.id, e); Ui.commit(ctx); picking = false }
    @Suppress("UNUSED_EXPRESSION") view
}

/** De agendaschakelaar (44 bij 26, salie): aan = in Dag op de gekozen dagen; uit = dagen onthouden. */
@Composable fun PlanSwitch(h: Habit) {
    val p = LocalPal.current; val db = AppStore.db; val ctx = LocalContext.current; val now = today()
    val on = db.inAgenda(h, now)
    val x by animateFloatAsState(if (on) 1f else 0f, spring(dampingRatio = .7f, stiffness = Spring.StiffnessMedium), label = "sw")
    Box(Modifier.size(48.dp).clickable(role = Role.Switch) {
        val d = AppStore.db
        if (on) { if (d.onceAdded(h, now)) d.setOnce(h.id, false, now); if (d.schedOn(h)) d.setSchedule(h.id, false, emptySet(), now) }
        else { d.setSchedule(h.id, true, d.formDays(h), now); Ui.circle(0); if (h.time != null) Ui.askNotifPermission() }
        Ui.commit(ctx)
    }.semantics { contentDescription = tr(if (on) "take_off_daylist" else "put_on_daylist") + ": " + h.name(db.lang); toggleableState = ToggleableState(on) }
        .testTag("daglijst-knop"), contentAlignment = Alignment.Center) {
        Box(Modifier.size(44.dp, 26.dp).clip(RoundedCornerShape(13.dp)).background(if (on) p.sage else if (p.dark) Color(0xFF3A3F47) else Color(0xFFE6DED0))
            .drawBehind { drawRect(Color.Black.copy(alpha = if (p.dark) .25f else .08f), Offset.Zero, androidx.compose.ui.geometry.Size(size.width, 1.5f.dp.toPx())) }) {
            Box(Modifier.offset(x = 3.dp + 18.dp * x, y = 3.dp).size(20.dp).clip(CircleShape).background(Color.White))
        }
    }
}

/** Dagknoppen als één verzonken balk (Ma … Zo) en Once ernaast; gelijk aan web. */
@Composable fun WeekButtons(h: Habit, modifier: Modifier = Modifier) {
    val p = LocalPal.current; val db = AppStore.db; val ctx = LocalContext.current; val now = today(); val wd = db.weekday(now)
    val letters = dayLetters(db.lang)
    val picked = db.formDays(h); val green = db.schedOn(h)
    val showOnce = wd !in picked; val onceOn = showOnce && db.onceAdded(h, now)
    val tray = if (p.dark) Color.Black.copy(alpha = .38f) else Color(0xFF281E0F).copy(alpha = .12f)
    val divider = if (p.dark) Color.Black.copy(alpha = .55f) else Color(0xFF281E0F).copy(alpha = .22f)
    Row(modifier.testTag("dagknoppen"), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(Modifier.weight(1f).height(34.dp).clip(RoundedCornerShape(10.dp)).background(tray).padding(2.dp)
            .semantics { contentDescription = tr("weekdays") }) {
            for (d in 1..7) {
                val sel = d in picked
                val bgc = when { sel && green -> wkOnColor(p); sel && !onceOn -> wkPickColor(p); else -> if (p.dark) Color.White.copy(alpha = .05f) else Color.White.copy(alpha = .55f) }
                val first = d == 1; val last = d == 7
                Box(Modifier.weight(1f).height(30.dp)
                    .clip(RoundedCornerShape(topStart = if (first) 8.dp else 0.dp, bottomStart = if (first) 8.dp else 0.dp, topEnd = if (last) 8.dp else 0.dp, bottomEnd = if (last) 8.dp else 0.dp))
                    .background(bgc)
                    .drawBehind { if (!first) drawRect(divider, Offset.Zero, androidx.compose.ui.geometry.Size(1.dp.toPx(), size.height)) }
                    .clickable(role = Role.Checkbox) { AppStore.db.toggleDay(h.id, d, now); Ui.commit(ctx) }
                    .semantics { contentDescription = java.time.DayOfWeek.of(d).getDisplayName(java.time.format.TextStyle.FULL, java.util.Locale.forLanguageTag(db.lang)); toggleableState = ToggleableState(sel) }
                    .testTag("dagknop-$d"), contentAlignment = Alignment.Center) {
                    Text(letters[d - 1], color = if (sel && green) wkOnInk(p) else p.ink, fontSize = 12.sp, fontWeight = if (sel) FontWeight.Bold else FontWeight.Medium, maxLines = 1,
                        modifier = Modifier.clearAndSetSemantics { })
                }
            }
        }
        // Once (alleen als vandaag geen gekozen dag is); anders een lege plek van dezelfde breedte, zodat de balk niet verspringt
        val onceMod = Modifier.height(34.dp).widthIn64()
        if (showOnce) Box(onceMod.clip(RoundedCornerShape(10.dp)).background(if (onceOn) wkOnColor(p) else Color.Transparent)
            .border(2.dp, if (p.dark) Color.Black.copy(alpha = .52f) else Color(0xFF281E0F).copy(alpha = .19f), RoundedCornerShape(10.dp))
            .clickable(role = Role.Checkbox) { val x = AppStore.db; if (onceOn) x.setOnce(h.id, false, now) else { x.setOnce(h.id, true, now); Ui.circle(0) }; Ui.commit(ctx) }
            .semantics { contentDescription = if (onceOn) tr("chip_once_sr") else tr("chip_once"); toggleableState = ToggleableState(onceOn) }.testTag("once-knop"),
            contentAlignment = Alignment.Center) {
            Text(tr("chip_once"), color = if (onceOn) wkOnInk(p) else p.ink, fontSize = 12.sp, fontWeight = if (onceOn) FontWeight.Bold else FontWeight.Medium, maxLines = 1,
                modifier = Modifier.padding(horizontal = 10.dp).clearAndSetSemantics { })
        } else Spacer(onceMod)
    }
}

private fun Modifier.widthIn64(): Modifier = this.then(Modifier.width(64.dp))
