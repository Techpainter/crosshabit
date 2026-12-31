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
    // 22 dec (wens van Techpainter): "Leef als …" is wit als de achtergrond daar donker is (ook in licht), anders de donkere kleur;
    // in donker een subtiele lichte schaduw, in licht een subtiele donkere
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val bgPath = Backdrop.current(ctx, rememberMinute())
    // 30 dec: passen de teksten zich aan een donkere (of lichte) foto aan, dan ook de gloed en de naam hier
    val lightText = if (LocalPal.current.ink != LocalThemePal.current.ink) !p.dark else p.dark
    val shadowStyle = androidx.compose.ui.text.TextStyle(shadow = androidx.compose.ui.graphics.Shadow(if (p.dark) Color(0x40FFFFFF) else Color(0x40000000), androidx.compose.ui.geometry.Offset(0f, 1.5f), 4f))
    // 31 dec (wens van Techpainter): geen vliegende avatar meer. De balk komt rustig op in de stijl van het Apple TV-menu (iets kleiner en
    // doorzichtig naar zijn plek, met een zachte doorschiet), terwijl de habits er met een ease-out plaats voor maken; weg gaat hij korter.
    // 31 dec (Techpainter: alles ging te snel): rustiger opkomen en weggaan
    val enterMs = 900; val roomMs = 760
    Box(Modifier.fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite }.testTag("leef-als-zone")) {
        androidx.compose.animation.AnimatedVisibility(person != null && !PersonaOut.hiding,
            enter = if (reduced) androidx.compose.animation.fadeIn(tween(80)) else
                androidx.compose.animation.expandVertically(tween(roomMs, easing = androidx.compose.animation.core.LinearOutSlowInEasing), expandFrom = Alignment.Top) +
                androidx.compose.animation.fadeIn(tween(enterMs, delayMillis = 80, easing = androidx.compose.animation.core.LinearOutSlowInEasing)) +
                androidx.compose.animation.scaleIn(tween(enterMs, delayMillis = 80, easing = TvSwap.IN_EASE), initialScale = .9f),
            // 31 dec (Techpainter: weggaan was niet even mooi als opkomen): het spiegelbeeld van het opkomen, even rustig; begint meteen bij de
            // tik (samen met het uitvagen van de habits) en de habits schuiven daarna met een ease-out omhoog
            exit = if (reduced) androidx.compose.animation.fadeOut(tween(80)) else
                androidx.compose.animation.fadeOut(tween(760, easing = androidx.compose.animation.core.FastOutLinearInEasing)) +
                androidx.compose.animation.scaleOut(tween(820, easing = androidx.compose.animation.core.FastOutLinearInEasing), targetScale = .9f) +
                androidx.compose.animation.shrinkVertically(tween(roomMs + 140, delayMillis = 320, easing = androidx.compose.animation.core.FastOutSlowInEasing), shrinkTowards = Alignment.Top)) {
            val t = person ?: shownFor.values.lastOrNull() ?: return@AnimatedVisibility
            // een andere persoon terwijl de balk er al staat: kort overvloeien
            Crossfade(t.id, animationSpec = tween(if (reduced) 80 else 500), label = "persona") { id ->
                val who = shownFor[id] ?: t
                Row(Modifier.fillMaxWidth()
                    // 22 dec (wens van Techpainter): met een achtergrondfoto een lange, zachte gloed achter de avatar en "Leef als …", zodat het
                    // leesbaar blijft: wit in licht, donker in donker, in het midden ruim half dekkend en naar de randen helemaal weg
                    .then(if (bgPath != null) Modifier.drawBehind {
                        val col = if (lightText) Color(0xFF16191D) else Color.White
                        val a = .42f + .16f * AppStore.db.settings.bgImage / 100f      // 22 dec (Techpainter): niet te dekkend
                        // 31 dec: de gloed staat in het midden, achter de gecentreerde avatar en naam
                        val rx = minOf(size.width * .5f, 170.dp.toPx())
                        softGlow(androidx.compose.ui.geometry.Offset(size.width * .5f, size.height * .5f), rx, size.height * .5f - 1f, col, a)
                    } else Modifier)
                    // 31 dec (Techpainter): avatar en "Leef als …" samen in het midden
                    .padding(vertical = 16.dp).heightIn(min = 64.dp).testTag("leef-als-balk"), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
                    // 5.12 (gelijk aan web): avatar 72, alleen een schaduw aan de binnenkant (geen slagschaduw)
                    Box(Modifier.size(72.dp).innerShadowCircle(p.dark)) { PersonAvatar(who, lang, 72.dp) }
                    Column(Modifier.weight(1f, fill = false).padding(horizontal = 12.dp).testTag("leef-als-tekst")) {
                        Text(tr("ov_bar_line1"), color = if (!lightText && bgPath != null) TAB_DARK_GREEN else p.sage,      /* 22 dec (Techpainter): hetzelfde groen als het gekozen tabblad */ fontSize = 15.sp, lineHeight = 20.sp, fontStyle = FontStyle.Italic, style = shadowStyle)
                        Text(who.name(lang), color = if (lightText) Color.White else Color.Black,      /* 22 dec (Techpainter): wit in donker, zwart in licht */ fontSize = 16.sp, lineHeight = 21.sp, fontWeight = FontWeight.SemiBold, maxLines = 3, overflow = TextOverflow.Ellipsis, style = shadowStyle)
                    }
                }
            }
        }
    }
}

/** 31 dec: de balk gaat al weg bij de tik op de maskers, niet pas na het uitvagen van de habits (dan is het weggaan het spiegelbeeld van het opkomen) */
object PersonaOut { var hiding by mutableStateOf(false) }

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
        kept?.let { MasksIcon(onDay, it) }
    }
}

@Composable private fun MasksIcon(onDay: Boolean, last: Person) {
    val p = LocalPal.current; val ctx = androidx.compose.ui.platform.LocalContext.current; val db = AppStore.db
    val now = today()
    val on = db.overridePerson(now) != null
    val otherDay = onDay && Ui.selDate() != now
    val reduced = rememberReducedMotion(); val scope = rememberCoroutineScope()
    val pop = remember { androidx.compose.animation.core.Animatable(1f) }
    val green = androidx.compose.ui.graphics.lerp(Color(0xFF4F8A62), Color(0xFF7FCB95), if (p.dark) 1f else Frost.darkAnim)      // 31 dec: vaagt mee met de foto
    val tint by androidx.compose.animation.animateColorAsState(if (on) green else photoText(p.ink, strong = true), tween(if (reduced) 0 else 300), label = "maskers")
    val badge = androidx.compose.ui.graphics.lerp(Color(0xFF4F8A62), Color(0xFF5FA076), if (p.dark) 1f else Frost.darkAnim)
    val name = last.name(db.lang)
    Box(Modifier.size(48.dp).clip(CircleShape)
        .clickable(interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }, indication = null, role = Role.Switch,
            onClickLabel = tr(if (on) "ov_me" else "ov_on_0", last.shortName(db.lang))) {
            if (!reduced) scope.launch { pop.snapTo(1f); pop.animateTo(1.3f, tween(110)); pop.animateTo(1f, androidx.compose.animation.core.spring(dampingRatio = .5f, stiffness = androidx.compose.animation.core.Spring.StiffnessMedium)) }
            if (otherDay) { Ui.fb = tr("ov_today_only"); return@clickable }
            if (TvSwap.busy) return@clickable
            val d = AppStore.dbRaw
            if (onDay) {
                if (on) { PersonaOut.hiding = !reduced; TvSwap.run(scope, reduced) { d.endOverride(); Ui.commit(ctx); PersonaOut.hiding = false } }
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
            if (on) drawMasks()
            else {
                // uitsparing rechtsonder voor het rondje, zodat het ook op een drukke foto los van de maskers staat
                drawContext.canvas.saveLayer(androidx.compose.ui.geometry.Rect(-2f * u, -2f * u, 28f * u, 28f * u), androidx.compose.ui.graphics.Paint())
                drawMasks()
                drawCircle(Color.Black, 7.6f * u, androidx.compose.ui.geometry.Offset(cx, cy), blendMode = androidx.compose.ui.graphics.BlendMode.Clear)
                drawContext.canvas.restore()
                drawCircle(badge, 6.4f * u, androidx.compose.ui.geometry.Offset(cx, cy))
                val g = 9.6f * u
                translate(cx - g / 2f, cy + g / 2f) { scale(g / 960f, androidx.compose.ui.geometry.Offset.Zero) { drawPath(arrows, Color.White) } }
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
