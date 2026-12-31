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
 * "Mezelf" en "Leef als [naam]" zijn vervangen door de theatermaskers in de bovenbalk ([MasksButton]). Bij het wisselen vliegt de avatar
 * naar de maskers of komt eruit ([AvatarFly]). Met "animaties uit" alleen een korte fade.
 */
@Composable fun PersonaBar(person: Person?, lang: String) {
    val p = LocalPal.current; val reduced = rememberReducedMotion()
    val key = person?.id ?: "none"
    val shownFor = remember { mutableMapOf<String, Person>() }; if (person != null) shownFor[key] = person       // de oude inhoud blijft tijdens het uitfaden zoals hij was
    // 22 dec (wens van Techpainter): "Leef als …" is wit als de achtergrond daar donker is (ook in licht), anders de donkere kleur;
    // in donker een subtiele lichte schaduw, in licht een subtiele donkere
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val bgPath = Backdrop.current(ctx, rememberMinute())
    // 30 dec: passen de teksten zich aan een donkere (of lichte) foto aan, dan ook de gloed en de naam hier
    val lightText = if (LocalPal.current.ink != LocalThemePal.current.ink) !p.dark else p.dark
    val shadowStyle = androidx.compose.ui.text.TextStyle(shadow = androidx.compose.ui.graphics.Shadow(if (p.dark) Color(0x40FFFFFF) else Color(0x40000000), androidx.compose.ui.geometry.Offset(0f, 1.5f), 4f))
    Box(Modifier.fillMaxWidth().animateContentSize(if (reduced) tween(0) else tween(250)).semantics { liveRegion = LiveRegionMode.Polite }.testTag("leef-als-zone")) {
        Crossfade(key, animationSpec = tween(if (reduced) 80 else PERSONA_FADE_MS), label = "persona") { k ->
            // de inhoud die bij deze sleutel hoort (de oude blijft tijdens het uitfaden staan)
            val t = shownFor[k]
            if (k == "none" || t == null) Spacer(Modifier.height(0.dp))
            else Row(Modifier.fillMaxWidth()
                // 22 dec (wens van Techpainter): met een achtergrondfoto een lange, zachte gloed achter de avatar en "Leef als …", zodat het
                // leesbaar blijft: wit in licht, donker in donker, in het midden ruim half dekkend en naar de randen helemaal weg
                .then(if (bgPath != null) Modifier.drawBehind {
                    val col = if (lightText) Color(0xFF16191D) else Color.White
                    val a = .42f + .16f * AppStore.db.settings.bgImage / 100f      // 22 dec (Techpainter): niet te dekkend
                    val rx = minOf(size.width * .5f, 128.dp.toPx())
                    softGlow(androidx.compose.ui.geometry.Offset(rx, size.height * .5f), rx, size.height * .5f - 1f, col, a)
                } else Modifier)
                .padding(vertical = 16.dp).heightIn(min = 64.dp).testTag("leef-als-balk"), verticalAlignment = Alignment.CenterVertically) {
                // 5.12 (gelijk aan web): avatar 72, alleen een schaduw aan de binnenkant (geen slagschaduw).
                // 31 dec: zijn plek is het begin- of eindpunt van de vlucht naar de maskers; tijdens de vlucht is hij hier onzichtbaar
                Box(Modifier.size(72.dp).onGloballyPositioned { AvatarFly.bar = it.boundsInRoot() }
                    .graphicsLayer { alpha = if (AvatarFly.hideBar) 0f else 1f }.innerShadowCircle(p.dark)) { PersonAvatar(t, lang, 72.dp) }
                Column(Modifier.weight(1f).padding(horizontal = 12.dp).testTag("leef-als-tekst")) {
                    Text(tr("ov_bar_line1"), color = if (!lightText && bgPath != null) TAB_DARK_GREEN else p.sage,      /* 22 dec (Techpainter): hetzelfde groen als het gekozen tabblad */ fontSize = 15.sp, lineHeight = 20.sp, fontStyle = FontStyle.Italic, style = shadowStyle)
                    Text(t.name(lang), color = if (lightText) Color.White else Color.Black,      /* 22 dec (Techpainter): wit in donker, zwart in licht */ fontSize = 16.sp, lineHeight = 21.sp, fontWeight = FontWeight.SemiBold, maxLines = 3, overflow = TextOverflow.Ellipsis, style = shadowStyle)
                }
            }
        }
    }
}

/**
 * 31 dec (wens van Techpainter): de avatar vliegt bij het wisselen tussen de balk en de maskers. [bar] en [mask] zijn de plekken op het
 * scherm (wortelcoördinaten); [run] start een vlucht (0 = bij de balk, 1 = bij de maskers). De laag zelf staat in MainActivity ([AvatarFlyLayer]).
 */
object AvatarFly {
    var bar: androidx.compose.ui.geometry.Rect? = null
    var mask: androidx.compose.ui.geometry.Rect? = null
    var person by mutableStateOf<Person?>(null)
    var toMask by mutableStateOf(true)
    var hideBar by mutableStateOf(false)
    val t = androidx.compose.animation.core.Animatable(0f)
    const val MS = 420
    /** Naar de maskers (uitzetten): de avatar vertrekt van de balk. */
    suspend fun out(p: Person) { if (bar == null || mask == null) return; person = p; toMask = true; hideBar = true; t.snapTo(0f); t.animateTo(1f, tween(MS, easing = androidx.compose.animation.core.FastOutSlowInEasing)); person = null; hideBar = false }
    /** Uit de maskers (aanzetten): de avatar landt op zijn plek in de balk, die intussen verschijnt. */
    suspend fun back(p: Person) {
        if (mask == null) return; person = p; toMask = false; hideBar = true; t.snapTo(1f)
        kotlinx.coroutines.delay(60)      // de balk staat er dan, zodat zijn plek bekend is
        if (bar == null) { person = null; hideBar = false; return }
        t.animateTo(0f, tween(MS + 80, easing = androidx.compose.animation.core.FastOutSlowInEasing)); person = null; hideBar = false
    }
}

/** De vliegende avatar, boven alles; van 72 dp bij de balk naar een klein rondje op de maskers. */
@Composable fun AvatarFlyLayer() {
    val who = AvatarFly.person ?: return; val a = AvatarFly.bar ?: return; val b = AvatarFly.mask ?: return
    val lang = AppStore.db.lang; val density = androidx.compose.ui.platform.LocalDensity.current
    val f = AvatarFly.t.value
    val small = with(density) { 18.dp.toPx() }
    val size = androidx.compose.ui.util.lerp(a.width, small, f)
    // een lichte boog: halverwege iets hoger dan de rechte lijn
    val cx = androidx.compose.ui.util.lerp(a.center.x, b.center.x, f)
    val cy = androidx.compose.ui.util.lerp(a.center.y, b.center.y, f) - with(density) { 24.dp.toPx() } * 4f * f * (1f - f)
    val sizeDp = with(density) { size.toDp() }
    Box(Modifier.offset { androidx.compose.ui.unit.IntOffset((cx - size / 2f).toInt(), (cy - size / 2f).toInt()) }.size(sizeDp)
        .graphicsLayer { alpha = 1f - .5f * f }.testTag("avatar-vlucht")) { PersonAvatar(who, lang, sizeDp) }
}

private val SWAP_ARROWS = "M280-160 80-360l200-200 56 57-103 103h287v80H233l103 103-56 57Zm400-240-56-57 103-103H440v-80h287L624-743l56-57 200 200-200 200Z"

/**
 * 31 dec (wens van Techpainter): de theatermaskers in de bovenbalk wisselen tussen Mezelf en de laatste persoon.
 * Aan: groene maskers (zoals de quoteknop). Uit: maskers in de kleur van de andere iconen, met rechtsonder een groen rondje met wisselpijlen.
 * Alleen zichtbaar als er een laatste persoon is: uitzetten bij de persoon in Inspiratie haalt de knop weg. Bij elke tik wordt het icoon
 * kort iets groter. Op een andere dag dan vandaag in Dag: lichter, en een tik zegt dat Leef als alleen voor vandaag geldt.
 */
@Composable fun MasksButton(onDay: Boolean) {
    val p = LocalPal.current; val ctx = androidx.compose.ui.platform.LocalContext.current; val db = AppStore.db
    val now = today(); val last = db.lastPerson() ?: return
    val on = db.overridePerson(now) != null
    val otherDay = onDay && Ui.selDate() != now
    val reduced = rememberReducedMotion(); val scope = rememberCoroutineScope()
    val pop = remember { androidx.compose.animation.core.Animatable(1f) }
    val green = if (p.dark || Frost.darkPage(p)) Color(0xFF7FCB95) else Color(0xFF4F8A62)
    val tint by androidx.compose.animation.animateColorAsState(if (on) green else photoText(p.ink, strong = true), tween(if (reduced) 0 else 300), label = "maskers")
    val badge = if (p.dark || Frost.darkPage(p)) Color(0xFF5FA076) else Color(0xFF4F8A62)
    val name = last.name(db.lang)
    Box(Modifier.size(48.dp).clip(CircleShape).onGloballyPositioned { AvatarFly.mask = it.boundsInRoot() }
        .clickable(interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }, indication = null, role = Role.Switch,
            onClickLabel = tr(if (on) "ov_me" else "ov_on_0", last.shortName(db.lang))) {
            if (!reduced) scope.launch { pop.snapTo(1f); pop.animateTo(1.3f, tween(110)); pop.animateTo(1f, androidx.compose.animation.core.spring(dampingRatio = .5f, stiffness = androidx.compose.animation.core.Spring.StiffnessMedium)) }
            if (otherDay) { Ui.fb = tr("ov_today_only"); return@clickable }
            if (TvSwap.busy) return@clickable
            val d = AppStore.dbRaw
            if (onDay) {
                val who = d.overridePerson(now) ?: last
                if (on) { if (!reduced) scope.launch { AvatarFly.out(who) }; TvSwap.run(scope, reduced) { d.endOverride(); Ui.commit(ctx) } }
                else TvSwap.run(scope, reduced) { d.startOverride(last.id, now); Ui.commit(ctx); if (!reduced) scope.launch { AvatarFly.back(last) } }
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
