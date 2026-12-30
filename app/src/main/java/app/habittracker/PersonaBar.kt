package app.habittracker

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

private val BarTextLight = Color(0xFF2F4A60); private val BarTextDark = Color.White      // 22 dec (wens van Techpainter): wit op donker

/**
 * 5.10 (gelijk aan web 14 dec): balk "Leef vandaag als" bovenaan Dag en de wisselknop.
 * Persoon actief: links de avatar, "Leef vandaag als" met daaronder de volledige naam, rechts de knop "Mezelf".
 * Eigen dag, maar er was eerder een persoon actief: alleen de knop "Leef als [naam]" rechts. Nog nooit een persoon actief: niets.
 * Wisselen: de oude inhoud vervaagt (150 ms), de hoogte volgt in 250 ms; tijdens de overgang (1 s) staan de knoppen uit, zodat dubbel tikken niets doet.
 * Met "animaties uit" alleen een korte fade.
 */
@Composable fun PersonaBar(person: Person?, last: Person?, lang: String, onMe: () -> Unit, onBack: () -> Unit, onDismiss: () -> Unit = {}) {
    val p = LocalPal.current; val reduced = rememberReducedMotion()
    val mode = if (person != null) "bar" else if (last != null) "pill" else "none"
    val target = person ?: last
    val key = mode + ":" + (target?.id ?: "")
    val shownFor = remember { mutableMapOf<String, Person>() }; if (target != null) shownFor[key] = target       // de oude inhoud blijft tijdens het uitfaden zoals hij was
    var busy by remember { mutableStateOf(false) }; var first by remember { mutableStateOf(true) }
    LaunchedEffect(key) { if (first) { first = false; return@LaunchedEffect }; busy = true; delay(if (reduced) PERSONA_FADE_MS.toLong() else OV_SWITCH_MS); busy = false }
    // 22 dec (wens van Techpainter): "Leef als …" is wit als de achtergrond daar donker is (ook in licht), anders de donkere kleur;
    // in donker een subtiele lichte schaduw, in licht een subtiele donkere
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val bgPath = Backdrop.current(ctx, rememberMinute())
    var lum by remember(bgPath) { mutableStateOf<Float?>(null) }
    LaunchedEffect(bgPath) { lum = bgPath?.let { Images.topLuminance(ctx, it) } }
    val k = AppStore.db.settings.bgImage / 100f
    // 30 dec: passen de teksten zich aan een donkere (of lichte) foto aan, dan ook de gloed en de naam hier
    val lightText = if (LocalPal.current.ink != LocalThemePal.current.ink) !p.dark else p.dark
    val pageLum = if (p.dark) .12f else .9f
    val shown = lum?.let { pageLum + (it - pageLum) * k } ?: pageLum
    val barText = if (p.dark || shown < .5f) Color.White else BarTextLight
    val btnText = if (lightText) BarTextDark else Color.Black          // de knoppen hebben een eigen licht vlak; 22 dec (Techpainter): zwart in licht
    val shadowStyle = androidx.compose.ui.text.TextStyle(shadow = androidx.compose.ui.graphics.Shadow(if (p.dark) Color(0x40FFFFFF) else Color(0x40000000), androidx.compose.ui.geometry.Offset(0f, 1.5f), 4f))
    val banner = if (p.dark) Color(0xE623272D) else Color(0xE6FFFCF6)
    Box(Modifier.fillMaxWidth().animateContentSize(if (reduced) tween(0) else tween(250)).semantics { liveRegion = LiveRegionMode.Polite }.testTag("leef-als-zone")) {
        Crossfade(key, animationSpec = tween(if (reduced) 80 else PERSONA_FADE_MS), label = "persona") { k ->
            // de inhoud die bij deze sleutel hoort (de oude blijft tijdens het uitfaden staan)
            val t = shownFor[k]
            if (k.startsWith("none") || t == null) Spacer(Modifier.height(0.dp))
            else if (k.startsWith("bar")) Row(Modifier.fillMaxWidth()
                // 22 dec (wens van Techpainter): met een achtergrondfoto een lange, zachte gloed achter de avatar en "Leef als …", zodat het
                // leesbaar blijft: wit in licht, donker in donker, in het midden ruim half dekkend en naar de randen helemaal weg
                .then(if (bgPath != null) Modifier.drawBehind {
                    // 22 dec (Techpainter): een zachte gloed achter de avatar en "Leef als …", zichtbaar genoeg om het op een donkere foto te
                    // lezen, met een heel geleidelijke rand en zonder banding; binnen de balk, zodat er niets afgekapt wordt
                    val col = if (lightText) Color(0xFF16191D) else Color.White
                    val a = .42f + .16f * AppStore.db.settings.bgImage / 100f      // 22 dec (Techpainter): niet te dekkend
                    // 22 dec (Techpainter): iets groter, maar helemaal binnen de balk (de zone eromheen knipt af): zo loopt hij overal zacht uit
                    val rx = minOf(size.width * .5f, 128.dp.toPx())
                    softGlow(androidx.compose.ui.geometry.Offset(rx, size.height * .5f), rx, size.height * .5f - 1f, col, a)      // 22 dec (Techpainter): vooral achter "Leef als …" (de avatar is 72 breed, de tekst begint daarna)
                } else Modifier)
                .padding(vertical = 16.dp).heightIn(min = 64.dp).testTag("leef-als-balk")      /* 22 dec: wat ruimte voor de gloed */, verticalAlignment = Alignment.CenterVertically) {
                // 5.12 (gelijk aan web): avatar 72, alleen een schaduw aan de binnenkant (geen slagschaduw)
                Box(Modifier.size(72.dp).innerShadowCircle(p.dark)) { PersonAvatar(t, lang, 72.dp) }
                Column(Modifier.weight(1f).padding(horizontal = 12.dp).testTag("leef-als-tekst")) {
                    Text(tr("ov_bar_line1"), color = if (!lightText && bgPath != null) TAB_DARK_GREEN else p.sage,      /* 22 dec (Techpainter): hetzelfde groen als het gekozen tabblad */ fontSize = 15.sp, lineHeight = 20.sp, fontStyle = FontStyle.Italic, style = shadowStyle)
                    Text(t.name(lang), color = if (lightText) Color.White else Color.Black,      /* 22 dec (Techpainter): wit in donker, zwart in licht */ fontSize = 16.sp, lineHeight = 21.sp, fontWeight = FontWeight.SemiBold, maxLines = 3, overflow = TextOverflow.Ellipsis, style = shadowStyle)
                }
                PersonaButton(tr("ov_me"), CHEVRON_R, tr("ov_me_description"), !busy, btnText, banner, "mezelf", onMe)
            } else Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), horizontalArrangement = Arrangement.End) {
                // 22 dec (wens van Techpainter): naar rechts vegen laat de knop verdampen en zet de schakelaar bij die persoon uit
                SwipeAway(reduced, onDismiss) {
                    PersonaButton(tr("ov_back_0", backName(t, lang)), BACK_ROUND, tr("ov_back_description_0", t.name(lang)), !busy, btnText, banner, "leef-als-terug", onBack)
                }
            }
        }
    }
}

/** 22 dec: veeg naar rechts (verder dan 72 dp) = de inhoud verdampt (vervagen, iets groter, wazig) en daarna [onGone]; anders veert hij terug. */
@Composable private fun SwipeAway(reduced: Boolean, onGone: () -> Unit, content: @Composable () -> Unit) {
    val scope = androidx.compose.runtime.rememberCoroutineScope(); val density = androidx.compose.ui.platform.LocalDensity.current
    val dx = remember { androidx.compose.animation.core.Animatable(0f) }; val gone = remember { androidx.compose.animation.core.Animatable(0f) }
    val limit = with(density) { 72.dp.toPx() }
    Box(Modifier.graphicsLayer {
            translationX = dx.value; alpha = 1f - gone.value; val sc = 1f + .12f * gone.value; scaleX = sc; scaleY = sc
            if (!reduced && gone.value > 0f && android.os.Build.VERSION.SDK_INT >= 31) renderEffect = androidx.compose.ui.graphics.BlurEffect(8f * gone.value * density.density, 8f * gone.value * density.density)
        }
        .pointerInput(Unit) {
            detectHorizontalDragGestures(
                onDragEnd = {
                    scope.launch {
                        if (dx.value > limit) {
                            // weg is weg: niet terugzetten, anders verschijnt de knop nog even kort
                            gone.animateTo(1f, androidx.compose.animation.core.tween(if (reduced) 80 else 420)); onGone()
                        } else dx.animateTo(0f, androidx.compose.animation.core.spring(dampingRatio = .6f))
                    }
                },
                onDragCancel = { scope.launch { dx.animateTo(0f) } }) { change, amount ->
                change.consume(); scope.launch { dx.snapTo((dx.value + amount).coerceAtLeast(0f)) }
            }
        }.testTag("leef-als-veeg")) { content() }
}

private val CHEVRON_R = listOf("M9 6l6 6-6 6")
private val BACK_ROUND = listOf("M4 12a8 8 0 1 0 2.4-5.7M4 4v4.5h4.5")

/** Schaduw aan de binnenkant van een ronde avatar (bovenaan iets dieper), zoals web .persona-bar .pavatar::after. */
fun Modifier.innerShadowCircle(dark: Boolean): Modifier = this.drawWithContent {
    drawContent()
    val r = size.minDimension / 2f; val c = androidx.compose.ui.geometry.Offset(size.width / 2f, size.height / 2f + 2.5.dp.toPx())
    val edge = if (dark) .75f else .50f
    drawCircle(androidx.compose.ui.graphics.Brush.radialGradient(0f to Color.Transparent, .78f to Color.Transparent, 1f to Color(0f, 0f, 0f, edge * .8f), center = c, radius = r + 1.dp.toPx()),
        radius = r, center = androidx.compose.ui.geometry.Offset(size.width / 2f, size.height / 2f))
    drawCircle(Color(0f, 0f, 0f, if (dark) .3f else .14f), radius = r - .5.dp.toPx(), style = androidx.compose.ui.graphics.drawscope.Stroke(1.dp.toPx()))
}

/** 5.12 (gelijk aan web): knop met een licht verloop, glasrandje en korte schaduw (geen lijn eromheen); rechts een lijnicoon. */
@Composable private fun PersonaButton(text: String, icon: List<String>, description: String, enabled: Boolean, ink: Color, @Suppress("UNUSED_PARAMETER") bg: Color, tag: String, onClick: () -> Unit) {
    val p = LocalPal.current
    val top = androidx.compose.ui.graphics.lerp(p.surface, Color.White, if (p.dark) .12f else .04f)
    val bottom = androidx.compose.ui.graphics.lerp(p.surface, if (p.dark) Color.Black else Color(0xFF6B5638), .20f)
    Box(Modifier.heightIn(min = 48.dp).widthIn(min = 48.dp), contentAlignment = Alignment.Center) {
        Row(Modifier.heightIn(min = 36.dp).shadow(3.dp, CircleShape, clip = false, ambientColor = p.shadow, spotColor = p.shadow).clip(CircleShape).background(androidx.compose.ui.graphics.Brush.verticalGradient(listOf(top, bottom)))
            .drawBehind { drawRect(Color.White.copy(alpha = if (p.dark) .13f else .6f), androidx.compose.ui.geometry.Offset.Zero, androidx.compose.ui.geometry.Size(size.width, 1.5f.dp.toPx())) }
            .clickable(enabled = enabled, role = Role.Button, interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }, indication = null, onClick = onClick)
            .semantics { contentDescription = description; if (!enabled) disabled() }.testTag(tag)
            .padding(horizontal = 14.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            Text(text, color = ink, fontSize = 14.sp, lineHeight = 18.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
            SvgPaths(icon, 16.dp, ink, 2f)
        }
    }
}
