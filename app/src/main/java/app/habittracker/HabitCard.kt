package app.habittracker

import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import kotlinx.coroutines.launch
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
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.text.withStyle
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
    val cardCoords = remember { arrayOfNulls<androidx.compose.ui.layout.LayoutCoordinates>(1) }; val density = androidx.compose.ui.platform.LocalDensity.current
    LaunchedEffect(HabitJump.n) {
        if (HabitJump.id != h.id || HabitJump.n == 0) return@LaunchedEffect
        HabitJump.id = null
        kotlinx.coroutines.delay(60)
        // 22 dec (Techpainter): net onder de zoekbalk (iets lager, onder het glas); het opveren begint zodra hij daar staat
        scrollUnderSearchArrive(cardCoords[0], JUMP_GAP.value * density.density) {
            if (reduced) { ring = true; kotlinx.coroutines.delay(900); ring = false }
            // 22 dec (Techpainter): heel subtiel groter, alleen als teken dat het resultaat bovenaan staat
            else { grow.animateTo(1.012f, tween(200)); grow.animateTo(1f, tween(320)) }
        }
    }
    var picking by remember { mutableStateOf(false) }
    val bg = habitBg(h)
    val green = db.inAgenda(h, now)
    val shape = RoundedCornerShape(16.dp)
    val toggle = { HabitCardState.open[h.id] = !open }
    val paused = db.isPausedHabit(h)
    val content = @Composable {
        Column(Modifier.fillMaxWidth().then(dragHandle).onGloballyPositioned { cardCoords[0] = it }.testTag("habitkaart")
            .bringIntoViewRequester(bring).graphicsLayer { scaleX = grow.value; scaleY = grow.value; alpha = if (paused) .45f else 1f }
            .glassCard(p, shape, bg, if (ring) BorderStroke(2.dp, p.sage) else if (green) BorderStroke(3.dp, if (p.dark) Color(0xFF4FAE6E) else Color(0xFF2F7D47)) else null)       // 5.13 (gelijk aan web): 3 dik, plangroen
            .padding(9.dp)) {          // 22 dec (wens van Techpainter, gelijk aan web): compacter, 9 rondom (was 13)
            Row(verticalAlignment = Alignment.CenterVertically) {
                // icoonvak: iets donkerder dan de kaart, zonder schaduw; tik = icoon kiezen
                Box(Modifier.size(38.dp).clip(RoundedCornerShape(11.dp)).background(if (p.dark) Color.White.copy(alpha = .07f) else Color(0xFF281E0F).copy(alpha = .07f))
                    .clickable(role = Role.Button, onClickLabel = tr("choose_icon_for_0", name)) { picking = true }
                    .semantics { contentDescription = tr("choose_icon_for_0", name) }.testTag("ri-emoji"), contentAlignment = Alignment.Center) {
                    if (h.icon.isNullOrEmpty()) Box(Modifier.clearAndSetSemantics { }) { SmileyPlus(18.dp) }
                    else Text(Emoji.show(h.icon, ""), fontSize = 21.sp, lineHeight = 26.sp, modifier = Modifier.clearAndSetSemantics { })
                }
                Spacer(Modifier.width(10.dp))
                // naam (tik = open/dicht) met klein de tijd eronder
                Column(Modifier.weight(1f).clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, role = Role.Button, onClick = toggle)
                    .semantics { stateDescription = if (open) tr("expanded") else tr("collapsed") }.testTag("hc-name")) {
                    // 22 dec (wens van Techpainter, ook op web): kleinere tekst op de kaarten in Habits
                    Text(name, color = p.ink, fontSize = 15.sp, lineHeight = 19.sp, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    val times = h.times
                    // 5.13 (gelijk aan web): "+2" in de accentkleur
                    if (times.isNotEmpty()) Text(androidx.compose.ui.text.buildAnnotatedString {
                            append(times.first())
                            if (times.size > 1) withStyle(androidx.compose.ui.text.SpanStyle(color = p.acc, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)) { append(" +${times.size - 1}") }
                        }, color = if (p.dark) p.muted else Color(0xFF4A443C), fontSize = 12.sp, lineHeight = 16.sp, fontWeight = FontWeight.Medium,
                        modifier = Modifier.padding(top = 1.dp).testTag("hc-when"))
                }
                // v-tje: draait soepel 180 graden met een lichte veer
                val rot by animateFloatAsState(if (open) 180f else 0f, if (reduced) tween(0) else spring(dampingRatio = .62f, stiffness = Spring.StiffnessMediumLow), label = "chev")
                Box(Modifier.size(24.dp, 44.dp).clip(RoundedCornerShape(8.dp)).clickable(role = Role.Button, onClickLabel = if (open) tr("collapsed") else tr("expanded"), onClick = toggle),
                    contentAlignment = Alignment.Center) {
                    Canvas(Modifier.size(12.dp).rotate(rot)) {
                        val w = 1.8.dp.toPx()
                        drawLine(p.ink, Offset(0f, size.height * .3f), Offset(size.width / 2, size.height * .75f), w, StrokeCap.Round)
                        drawLine(p.ink, Offset(size.width / 2, size.height * .75f), Offset(size.width, size.height * .3f), w, StrokeCap.Round)
                    }
                }
                Spacer(Modifier.width(8.dp))
                PlanSwitch(h)
            }
            // 22 dec (wens van Techpainter): sneller open en dicht
            AnimatedVisibility(open, enter = if (reduced) fadeIn(tween(0)) else expandVertically(spring(dampingRatio = .9f, stiffness = Spring.StiffnessMedium)) + fadeIn(tween(140)),
                exit = if (reduced) fadeOut(tween(0)) else shrinkVertically(tween(160)) + fadeOut(tween(110))) {
                // 5.13 (gelijk aan web, 20 dec): doel en dagenbalk beginnen links, onder het icoonvak
                Column(Modifier.padding(top = 12.dp)) {
                    h.goal?.takeIf { it.isNotBlank() }?.let {
                        Text(it, color = p.muted, fontSize = 12.5.sp, lineHeight = 17.sp, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(bottom = 10.dp).testTag("habit-doel"))
                    }
                    // 22 dec (wens van Techpainter): het potlood uiterst rechtsonder
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom) {
                        WeekButtons(h)
                        Spacer(Modifier.weight(1f))
                        Box(Modifier.size(34.dp).clip(CircleShape).clickable(role = Role.Button, onClickLabel = tr("edit")) { onEdit() }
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
    val view = LocalView.current
    Box(Modifier.size(52.dp, 44.dp).clickable(role = Role.Switch) {
        val d = AppStore.db; val before = d.schedSnap(h.id) ?: return@clickable
        if (on) { if (d.onceAdded(h, now)) d.setOnce(h.id, false, now); if (d.schedOn(h)) d.setSchedule(h.id, false, emptySet(), now) }
        else { d.setSchedule(h.id, true, d.formDays(h), now); h.skipDates = h.skipDates.filter { it != now }; Ui.circle(0); if (h.time != null) Ui.askNotifPermission() }
        Ui.commit(ctx); Feedback.haptic(view)
        // 5.13 (gelijk aan web): na elke actie een melding met Ongedaan
        Ui.scope?.launch { if (Ui.toast(tr(if (on) "schedule_deactivated" else "schedule_activated"), tr("habit_undo"), TODAY_TOAST_MS)) { AppStore.db.schedRestore(h.id, before); Ui.commit(ctx) } }
    }.semantics { contentDescription = tr(if (on) "take_off_daylist" else "put_on_daylist") + ": " + h.name(db.lang); toggleableState = ToggleableState(on) }
        .testTag("daglijst-knop"), contentAlignment = Alignment.Center) {
        SwitchLook(on, x)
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
    // 5.13 (gelijk aan web): een verzonken bakje van 200 breed en 38 hoog, met schaduw aan de binnenkant
    // 22 dec (wens van Techpainter): vierkante dagknoppen (34 x 34, kleiner op een smal scherm) en een vierkante kalenderknop
    BoxWithConstraints(modifier) {
    val cell = minOf(34.dp, (maxWidth - 4.dp - 10.dp - 44.dp - 38.dp) / 7)
    Row(Modifier.testTag("dagknoppen"), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(Modifier.width(cell * 7 + 4.dp).height(cell + 4.dp).clip(RoundedCornerShape(10.dp)).background(tray)
            .drawBehind { drawRect(androidx.compose.ui.graphics.Brush.verticalGradient(listOf(if (p.dark) Color.Black.copy(alpha = .7f) else Color(0xFF281E0F).copy(alpha = .3f), Color.Transparent), 0f, 4.dp.toPx()), size = androidx.compose.ui.geometry.Size(size.width, 4.dp.toPx())) }
            .padding(2.dp)
            .semantics { contentDescription = tr("weekdays") }) {
            for (d in 1..7) {
                val sel = d in picked
                val bgc = when { sel && green -> wkOnColor(p); sel && !onceOn -> wkPickColor(p); else -> if (p.dark) Color.White.copy(alpha = .05f) else Color.White.copy(alpha = .55f) }
                val first = d == 1; val last = d == 7
                Box(Modifier.size(cell)
                    .clip(RoundedCornerShape(topStart = if (first) 8.dp else 0.dp, bottomStart = if (first) 8.dp else 0.dp, topEnd = if (last) 8.dp else 0.dp, bottomEnd = if (last) 8.dp else 0.dp))
                    .background(bgc)
                    .drawBehind { if (!first) drawRect(divider, Offset.Zero, androidx.compose.ui.geometry.Size(1.dp.toPx(), size.height)) }
                    .clickable(role = Role.Checkbox) { AppStore.db.toggleDay(h.id, d, now); Ui.commit(ctx) }
                    .semantics { contentDescription = java.time.DayOfWeek.of(d).getDisplayName(java.time.format.TextStyle.FULL, java.util.Locale.forLanguageTag(db.lang)); toggleableState = ToggleableState(sel) }
                    .testTag("dagknop-$d"), contentAlignment = Alignment.Center) {
                    Text(letters[d - 1], color = if (sel && green) wkOnInk(p) else p.ink, fontSize = 13.sp, fontWeight = if (sel) FontWeight.Bold else FontWeight.Medium, maxLines = 1,
                        modifier = Modifier.clearAndSetSemantics { })
                }
            }
        }
        // Once (alleen als vandaag geen gekozen dag is); anders een lege plek van dezelfde breedte, zodat de balk niet verspringt
        val onceMod = Modifier.size(cell + 4.dp)
        if (showOnce) Box(onceMod.clip(RoundedCornerShape(10.dp)).background(if (onceOn) wkOnColor(p) else if (p.dark) Color(0xFF2E3238) else Color(0xFFECE8E1))
            .border(2.dp, if (p.dark) Color.Black.copy(alpha = .52f) else Color(0xFF281E0F).copy(alpha = .19f), RoundedCornerShape(10.dp))
            .clickable(role = Role.Checkbox) { val x = AppStore.db; if (onceOn) x.setOnce(h.id, false, now) else { x.setOnce(h.id, true, now); Ui.circle(0) }; Ui.commit(ctx) }
            .semantics { contentDescription = if (onceOn) tr("chip_once_sr") else tr("chip_once"); toggleableState = ToggleableState(onceOn) }.testTag("once-knop"),
            contentAlignment = Alignment.Center) {
            // 22 dec (wens van Techpainter, ook op web): het woord Once paste niet; nu een kalendertje met een 1 erop
            OnceIcon(22.dp, if (onceOn) wkOnInk(p) else p.ink, bold = onceOn)
        } else Spacer(onceMod)
    }
    }
}

/** 22 dec: kalendertje met een 1 erop (Eenmalig). */
@Composable fun OnceIcon(size: androidx.compose.ui.unit.Dp, color: Color, bold: Boolean = false) {
    // 22 dec (ontwerp van Techpainter): afgeronde kalender met twee ringen, een kopregel en een 1; in de kleur van de tekst in de dagknoppen
    Box(Modifier.size(size).clearAndSetSemantics { }, contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val k = this.size.minDimension / 24f; val w = (if (bold) 2.4f else 2.2f) * k
            drawRoundRect(color, topLeft = Offset(4f * k, 5.5f * k), size = androidx.compose.ui.geometry.Size(16f * k, 15f * k),
                cornerRadius = androidx.compose.ui.geometry.CornerRadius(3.5f * k), style = androidx.compose.ui.graphics.drawscope.Stroke(w))
            drawLine(color, Offset(4f * k, 10.2f * k), Offset(20f * k, 10.2f * k), w)
            drawLine(color, Offset(8.5f * k, 3.5f * k), Offset(8.5f * k, 7.1f * k), w, StrokeCap.Round)
            drawLine(color, Offset(15.5f * k, 3.5f * k), Offset(15.5f * k, 7.1f * k), w, StrokeCap.Round)
            drawLine(color, Offset(12.4f * k, 12.8f * k), Offset(12.4f * k, 17.6f * k), w, StrokeCap.Round)
            drawLine(color, Offset(10.9f * k, 13.9f * k), Offset(12.4f * k, 12.8f * k), w, StrokeCap.Round)
        }
    }
}

private fun Modifier.widthIn64(): Modifier = this.then(Modifier.width(61.dp))

/**
 * 5.13 (gelijk aan web, 20 dec): alle schakelaars zien eruit als de agendaschakelaar (44 bij 26): schaduw aan de binnenkant, een rand,
 * grijs uit en salie aan, met een witte knop met schaduw. [x] = 0 (uit) tot 1 (aan), voor de beweging.
 */
@Composable fun SwitchLook(on: Boolean, x: Float = if (on) 1f else 0f) {
    val p = LocalPal.current
    val off = if (p.dark) Color(0xFF3A3F46) else Color(0xFFE4DFD6); val offLine = if (p.dark) Color(0xFF4A5058) else Color(0xFFCFC7BA)
    val track = if (on) p.sage else off
    val line = if (on) androidx.compose.ui.graphics.lerp(p.sage, Color.Black, .2f) else offLine
    Box(Modifier.size(44.dp, 26.dp).clip(RoundedCornerShape(13.dp)).background(track).border(2.dp, line, RoundedCornerShape(13.dp))
        .drawBehind { drawRect(androidx.compose.ui.graphics.Brush.verticalGradient(listOf(Color.Black.copy(alpha = if (on) .30f else .22f), Color.Transparent), 0f, 4.dp.toPx()), size = androidx.compose.ui.geometry.Size(size.width, 4.dp.toPx())) }) {
        Box(Modifier.offset(x = 3.dp + 18.dp * x, y = 3.dp).size(20.dp).shadow(3.dp, CircleShape, ambientColor = Color.Black, spotColor = Color.Black).clip(CircleShape).background(Color.White))
    }
}
