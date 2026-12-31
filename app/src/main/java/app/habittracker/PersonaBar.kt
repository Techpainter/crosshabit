package app.habittracker
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned

import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.ui.graphics.graphicsLayer
import kotlinx.coroutines.launch
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.draw.drawBehind

import androidx.compose.ui.draw.shadow

import androidx.compose.ui.draw.drawWithContent

import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay

/** Duur van de hele wissel (tekst, lijst) en het uitfaden van de oude inhoud, gelijk aan web. */
const val OV_SWITCH_MS = 1000L
const val PERSONA_FADE_MS = 150

/** Twee letters: voornaam en achternaam (of de eerste twee letters van één woord). */
fun initialsOf(name: String): String {
    val w = name.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
    if (w.isEmpty()) return "?"
    if (w.size == 1) return w[0].take(2).uppercase()
    return (w.first().take(1) + w.last().take(1)).uppercase()
}

/** Heeft deze persoon een avatar (eigen foto of aangeleverd)? */
fun hasAvatar(ctx: android.content.Context, person: Person, lang: String) = OwnAvatars.has(ctx, person.id) || Avatars.fileFor(person.name(lang)) != null

/** Naam op de knop "Leef als ...": de volledige naam, of alleen de korte naam als die te lang is. */
fun backName(p: Person, lang: String): String { val full = p.name(lang); return if (full.length > 18) p.shortName(lang) else full }

/**
 * 5.10: één avatar voor overal (kaart en balk): de aangeleverde avatar, anders het icoon, anders de initialen; altijd binnen de cirkel.
 * Er worden geen nieuwe avatars gemaakt: wie er geen heeft, houdt zijn icoon of de initialen.
 */
@Composable fun PersonAvatar(person: Person, lang: String, size: Dp) {
    val p = LocalPal.current; val name = person.name(lang); val emoji = person.emoji(); val ctx = androidx.compose.ui.platform.LocalContext.current
    // 5.13 (gelijk aan web): eigen foto, dan de aangeleverde avatar, dan het icoon, dan de initialen; koos je het laatst een icoon, dan het icoon
    val icon = person.iconFirst && emoji.isNotEmpty()
    if (!icon) {
        OwnAvatars.version
        if (OwnAvatars.has(ctx, person.id)) { PhotoThumb(OwnAvatars.path(ctx, person.id), true, size, Modifier.testTag("eigen-avatar")); return }
        if (Avatars.fileFor(name) != null) { AvatarImage(name, size); return }
    }
    val ini = emoji.isEmpty()
    Box(Modifier.size(size).clip(CircleShape).background(if (ini) (if (p.dark) Color(0xFF3A3F47) else Color(0xFFE9E1D2)) else p.bg)
        .border(1.dp, if (ini) Color.Transparent else p.line, CircleShape).semantics { contentDescription = "" }, contentAlignment = Alignment.Center) {
        if (ini) Text(initialsOf(name), color = if (p.dark) Color(0xFFE1E5EA) else Color(0xFF4A4438), fontSize = (size.value * .36f).sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
        else Text(Emoji.show(emoji, ""), fontSize = (size.value * .55f).sp, lineHeight = (size.value * .55f).sp, maxLines = 1)
    }
}


/**
 * 5.10 (gelijk aan web 14 dec): balk "Leef vandaag als" bovenaan Dag.
 * 31 dec (wens van Techpainter): alleen nog de balk (avatar, "Leef vandaag als" en de naam) zolang je vandaag als iemand leeft. De knoppen
 * "Mezelf" en "Leef als [naam]" zijn vervangen door de theatermaskers in de bovenbalk ([MasksButton]). Met "animaties uit" alleen een korte fade.
 */
@Composable fun PersonaBar(person: Person?, lang: String) {
    val p = LocalPal.current; val reduced = rememberReducedMotion()
    val shownFor = remember { linkedMapOf<String, Person>() }; if (person != null) { shownFor.remove(person.id); shownFor[person.id] = person }      // de oude inhoud blijft tijdens het uitfaden zoals hij was
    // 31 dec (wens van Techpainter): geen vliegende avatar meer. De balk komt rustig op in de stijl van het Apple TV-menu (iets kleiner en
    // doorzichtig naar zijn plek, met een zachte doorschiet), terwijl de habits er met een ease-out plaats voor maken; weg gaat hij korter.
    // 31 dec (Techpainter: alles ging te snel): rustiger opkomen en weggaan
    val enterMs = 900; val roomMs = 760
    Box(Modifier.fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite }.testTag("leef-als-zone")) {
        androidx.compose.animation.AnimatedVisibility(person != null,
            enter = if (reduced) androidx.compose.animation.fadeIn(tween(80)) else
                androidx.compose.animation.expandVertically(tween(roomMs, easing = androidx.compose.animation.core.LinearOutSlowInEasing), expandFrom = Alignment.Top) +
                androidx.compose.animation.fadeIn(tween(enterMs, delayMillis = 80, easing = androidx.compose.animation.core.LinearOutSlowInEasing)) +
                androidx.compose.animation.scaleIn(tween(enterMs, delayMillis = 80, easing = TvSwap.IN_EASE), initialScale = .8f),      // 31 dec (Techpainter): de pil groeit van klein naar zijn maat terwijl hij invaagt, met een zachte doorschiet
            // 31 dec (Techpainter: weggaan was niet even mooi als opkomen): het spiegelbeeld van het opkomen, even rustig; begint meteen bij de
            // tik (samen met het uitvagen van de habits) en de habits schuiven daarna met een ease-out omhoog
            exit = if (reduced) androidx.compose.animation.fadeOut(tween(80)) else
                androidx.compose.animation.fadeOut(tween(760, easing = androidx.compose.animation.core.FastOutLinearInEasing)) +
                androidx.compose.animation.scaleOut(tween(820, easing = androidx.compose.animation.core.FastOutLinearInEasing), targetScale = .85f) +
                androidx.compose.animation.shrinkVertically(tween(roomMs + 140, delayMillis = 320, easing = androidx.compose.animation.core.FastOutSlowInEasing), shrinkTowards = Alignment.Top)) {
            val t = person ?: shownFor.values.lastOrNull() ?: return@AnimatedVisibility
            // een andere persoon terwijl de balk er al staat: kort overvloeien
            Crossfade(t.id, animationSpec = tween(if (reduced) 80 else 500), label = "persona") { id ->
                val who = shownFor[id] ?: t
                // 31 dec (wens van Techpainter, voorstel B): avatar en "Leef als …" in een lichte matglazen pil in het midden, in dezelfde
                // glastaal als de tabbalk: de wazige foto erachter (de harde lijnen van de foto verdwijnen), in licht een dichte warme mist
                // (50 %) met bijna zwarte tekst, in donker een donkere rookmist met lichte tekst; een fijn randje en geen gloed
                Row(Modifier.fillMaxWidth().padding(vertical = 12.dp).testTag("leef-als-balk"), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                    val pill = androidx.compose.foundation.shape.RoundedCornerShape(percent = 50)
                    val fill = if (p.dark) Color(0x47121614) else Color(0xFFF5F2EC).copy(alpha = .5f)
                    val rim = if (p.dark) Color(0x24FFFFFF) else Color(0x73FFFFFF)
                    val line1 = if (p.dark) Color(0xFFDCE3DC).copy(alpha = .75f) else Color(0xFF2E3A32).copy(alpha = .9f)
                    val line2 = if (p.dark) Color(0xFFF4F6F2) else Color(0xFF141A16)
                    Row(Modifier.weight(1f, fill = false).clip(pill).graphicsLayer().frostBehind(p).graphicsLayer().background(fill).border(1.dp, rim, pill)
                        .padding(start = 6.dp, end = 22.dp, top = 6.dp, bottom = 6.dp).testTag("leef-als-pil"), verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(64.dp).innerShadowCircle(p.dark)) { PersonAvatar(who, lang, 64.dp) }
                        Column(Modifier.weight(1f, fill = false).padding(start = 12.dp).testTag("leef-als-tekst")) {
                            Text(tr("ov_bar_line1"), color = line1, fontSize = 15.sp, lineHeight = 20.sp, fontStyle = FontStyle.Italic)
                            Text(who.name(lang), color = line2, fontSize = 16.sp, lineHeight = 21.sp, fontWeight = FontWeight.SemiBold, maxLines = 3, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
        }
    }
}

private val SWAP_ARROWS = "M280-160 80-360l200-200 56 57-103 103h287v80H233l103 103-56 57Zm400-240-56-57 103-103H440v-80h287L624-743l56-57 200 200-200 200Z"

/**
 * 31 dec (wens van Techpainter): de theatermaskers in de bovenbalk wisselen tussen Mezelf en de laatste persoon.
 * Aan: groene maskers (zoals de quoteknop). Uit: maskers in de kleur van de andere iconen, met rechtsonder een groen rondje met wisselpijlen.
 * Alleen zichtbaar als er een laatste persoon is: uitzetten bij de persoon in Inspiratie haalt de knop weg. Bij elke tik wordt het icoon
 * kort iets groter. Op een andere dag dan vandaag in Dag: lichter, en een tik zegt dat Leef als alleen voor vandaag geldt.
 */
@Composable fun MasksButton(onDay: Boolean) {
    // 31 dec (Techpainter): de knop vaagt in en uit (aan- of uitzetten bij de persoon in Inspiratie); de quote en het tandwiel schuiven zacht mee
    val reducedV = rememberReducedMotion(); val db = AppStore.db
    val cur = db.lastPerson(); var kept by remember { mutableStateOf(cur) }; if (cur != null) kept = cur
    androidx.compose.animation.AnimatedVisibility(cur != null,
        enter = if (reducedV) androidx.compose.animation.fadeIn(tween(80)) else androidx.compose.animation.expandHorizontally(tween(300, easing = androidx.compose.animation.core.LinearOutSlowInEasing), expandFrom = Alignment.End) +
            androidx.compose.animation.fadeIn(tween(650, delayMillis = 150)),
        exit = if (reducedV) androidx.compose.animation.fadeOut(tween(80)) else androidx.compose.animation.fadeOut(tween(520)) +
            androidx.compose.animation.shrinkHorizontally(tween(380, delayMillis = 400, easing = androidx.compose.animation.core.FastOutSlowInEasing), shrinkTowards = Alignment.End)) {
        kept?.let { MasksIcon(onDay, it, frozen = cur == null) }
    }
}

@Composable private fun MasksIcon(onDay: Boolean, last: Person, frozen: Boolean = false) {
    val p = LocalPal.current; val ctx = androidx.compose.ui.platform.LocalContext.current; val db = AppStore.db
    val now = today()
    // 31 dec (Techpainter: bij uitzetten vanuit Inspiratie was het wisselrondje nog even te zien): vaagt de knop weg, dan blijft hij zoals hij was
    val onNow = db.overridePerson(now) != null; val lastOn = remember { booleanArrayOf(onNow) }; if (!frozen) lastOn[0] = onNow
    val on = if (frozen) lastOn[0] else onNow
    val otherDay = onDay && Ui.selDate() != now
    val reduced = rememberReducedMotion(); val scope = rememberCoroutineScope()
    val pop = remember { androidx.compose.animation.core.Animatable(1f) }
    val green = p.sage      // 31 dec (Techpainter): hetzelfde groen als de quoteknop als die aan staat
    val tint by androidx.compose.animation.animateColorAsState(if (on) green else photoText(p.ink, strong = true), tween(if (reduced) 0 else 450), label = "maskers")
    // 31 dec (Techpainter): het groene wisselrondje vaagt in en uit (met de uitsparing mee), tegelijk met de kleur van de maskers
    val badgeA by androidx.compose.animation.core.animateFloatAsState(if (on) 0f else 1f, tween(if (reduced) 0 else 450), label = "wisselrondje")
    val badge = p.sage      // ook het wisselrondje
    val name = last.name(db.lang)
    Box(Modifier.size(48.dp).clip(CircleShape)
        .clickable(interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }, indication = null, role = Role.Switch,
            onClickLabel = tr(if (on) "ov_me" else "ov_on_0", last.shortName(db.lang))) {
            if (!reduced) scope.launch { pop.snapTo(1f); pop.animateTo(1.3f, tween(110)); pop.animateTo(1f, androidx.compose.animation.core.spring(dampingRatio = .5f, stiffness = androidx.compose.animation.core.Spring.StiffnessMedium)) }
            if (otherDay) { Ui.fb = tr("ov_today_only"); return@clickable }
            if (TvSwap.busy) return@clickable
            val d = AppStore.dbRaw
            if (onDay) {
                if (on) TvSwap.run(scope, reduced) { d.endOverride(); Ui.commit(ctx) }
                else TvSwap.run(scope, reduced) { d.startOverride(last.id, now); Ui.commit(ctx) }
            } else {
                // in een ander tabblad zie je je dag niet: een korte melding zegt wat er gebeurde
                if (on) { d.endOverride(); Ui.fb = tr("ov_toast_off") } else { d.startOverride(last.id, now); Ui.fb = tr("ov_toast_on_0", last.shortName(d.lang)) }
                Ui.commit(ctx)
            }
        }
        .semantics { contentDescription = tr(if (on) "ov_status_on_0" else "ov_status_off_0", name); stateDescription = if (on) tr("on") else tr("off") }
        .testTag("maskers"), contentAlignment = Alignment.Center) {
        androidx.compose.foundation.Canvas(Modifier.size(28.dp).graphicsLayer { scaleX = pop.value; scaleY = pop.value; alpha = if (otherDay) .45f else 1f }) {
            val u = size.width / 24f
            val masks = androidx.compose.ui.graphics.vector.PathParser().parsePathString(THEATER).toPath()
            val arrows = androidx.compose.ui.graphics.vector.PathParser().parsePathString(SWAP_ARROWS).toPath()
            val cx = 19.2f * u; val cy = 19.2f * u
            fun drawMasks() = scale(24f / 960f * u, androidx.compose.ui.geometry.Offset.Zero) { translate(0f, 960f) { drawPath(masks, tint) } }
            if (badgeA <= 0f) drawMasks()
            else {
                // uitsparing rechtsonder voor het rondje, zodat het ook op een drukke foto los van de maskers staat; groeit mee met het rondje
                drawContext.canvas.saveLayer(androidx.compose.ui.geometry.Rect(-2f * u, -2f * u, 28f * u, 28f * u), androidx.compose.ui.graphics.Paint())
                drawMasks()
                drawCircle(Color.Black, 7.6f * u * badgeA, androidx.compose.ui.geometry.Offset(cx, cy), blendMode = androidx.compose.ui.graphics.BlendMode.Clear)
                drawContext.canvas.restore()
                val k = .6f + .4f * badgeA      // het rondje wordt bij het invagen ook iets groter
                scale(k, androidx.compose.ui.geometry.Offset(cx, cy)) {
                    drawCircle(badge.copy(alpha = badgeA), 6.4f * u, androidx.compose.ui.geometry.Offset(cx, cy))
                    val g = 9.6f * u
                    translate(cx - g / 2f, cy + g / 2f) { scale(g / 960f, androidx.compose.ui.geometry.Offset.Zero) { drawPath(arrows, Color.White.copy(alpha = badgeA)) } }
                }
            }
        }
    }
}

/** Schaduw aan de binnenkant van een ronde avatar (bovenaan iets dieper), zoals web .persona-bar .pavatar::after. */
fun Modifier.innerShadowCircle(dark: Boolean): Modifier = this.drawWithContent {
    drawContent()
    val r = size.minDimension / 2f; val c = androidx.compose.ui.geometry.Offset(size.width / 2f, size.height / 2f + 2.5.dp.toPx())
    val edge = if (dark) .75f else .50f
    drawCircle(androidx.compose.ui.graphics.Brush.radialGradient(0f to Color.Transparent, .78f to Color.Transparent, 1f to Color(0f, 0f, 0f, edge * .8f), center = c, radius = r + 1.dp.toPx()),
        radius = r, center = androidx.compose.ui.geometry.Offset(size.width / 2f, size.height / 2f))
    drawCircle(Color(0f, 0f, 0f, if (dark) .3f else .14f), radius = r - .5.dp.toPx(), style = androidx.compose.ui.graphics.drawscope.Stroke(1.dp.toPx()))
}
