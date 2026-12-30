package app.habittracker

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/*
 * 5.9 (8.6): één gedeeld onderblad voor alle bevestigingsvensters (opruimen, reset, categorie-opties, export, personen importeren).
 * Een laag in het app-venster (geen apart systeemvenster): zo blijft hij boven het toetsenbord (imePadding) en werkt hij in de
 * tests. Het scherm erachter is lichtjes verduisterd; tikken naast het blad of terug sluit hem, behalve als [locked].
 * Met "animaties uit" verschijnt hij direct.
 */

/** Toont [content] als laag boven de app zolang [open] waar is (via Ui.overlay, zoals de andere lagen). */
@Composable fun SheetHost(open: Boolean, content: @Composable () -> Unit) {
    val c = rememberUpdatedState(content)
    DisposableEffect(open) {
        if (!open) return@DisposableEffect onDispose { }
        val layer: @Composable () -> Unit = { c.value() }
        Ui.overlay = layer
        onDispose { if (Ui.overlay === layer) Ui.overlay = null }
    }
}

@Composable fun BottomSheet(tag: String, title: String, onDismiss: () -> Unit, locked: Boolean = false, compact: Boolean = false, content: @Composable ColumnScope.() -> Unit) =
    // 30 dec: een onderblad houdt de tekstkleur van het thema
    androidx.compose.runtime.CompositionLocalProvider(LocalPal provides themeText()) { BottomSheetIn(tag, title, onDismiss, locked, compact, content) }
@Composable private fun BottomSheetIn(tag: String, title: String, onDismiss: () -> Unit, locked: Boolean, compact: Boolean, content: @Composable ColumnScope.() -> Unit) {
    val p = LocalPal.current; val reduced = rememberReducedMotion()
    val dismiss by rememberUpdatedState { if (!locked) onDismiss() }
    androidx.activity.compose.BackHandler { dismiss() }
    val shown = remember { Animatable(if (reduced) 1f else 0f) }
    LaunchedEffect(Unit) { if (!reduced) shown.animateTo(1f, tween(240)) }
    Box(Modifier.fillMaxSize().graphicsLayer { alpha = 1f }.background(Color.Black.copy(alpha = .32f * shown.value))
        .pointerInput(Unit) { detectTapGestures { dismiss() } }
        .imePadding(), contentAlignment = Alignment.BottomCenter) {
        Column(Modifier.widthIn(max = 560.dp).fillMaxWidth()
            .graphicsLayer { translationY = (1f - shown.value) * size.height }
            .clip(RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp)).background(p.surface)
            .pointerInput(Unit) { detectTapGestures { } }               // tikken op het blad zelf sluit het niet
            .semantics { paneTitle = title }
            .windowInsetsPadding(WindowInsets.navigationBars)
            // 30 dec: past het blad toch niet boven het toetsenbord, dan kun je erin scrollen in plaats van dat de bovenkant wegvalt
            .then(if (compact) Modifier.verticalScroll(androidx.compose.foundation.rememberScrollState()) else Modifier)
            .padding(start = 20.dp, end = 20.dp, top = if (compact) 8.dp else 10.dp, bottom = if (compact) 12.dp else 16.dp).testTag(tag)) {
            Box(Modifier.align(Alignment.CenterHorizontally).size(40.dp, 5.dp).clip(RoundedCornerShape(3.dp)).background(p.line))
            Spacer(Modifier.height(if (compact) 10.dp else 14.dp))
            content()
        }
    }
}

@Composable fun SheetTitle(text: String, color: Color = LocalPal.current.ink, size: Int = 20) =
    Text(text, color = color, fontSize = size.sp, fontWeight = FontWeight.Bold, lineHeight = (size * 1.25f).sp, modifier = Modifier.padding(bottom = 6.dp))

/** Knop over de volle breedte. [fill] = rood gevuld (Verwijder, Reset app). */
@Composable fun WideBtn(text: String, modifier: Modifier = Modifier, primary: Boolean = false, enabled: Boolean = true, fill: Boolean = false, onClick: () -> Unit) {
    val p = LocalPal.current
    if (!fill) { Btn(text, primary = primary, enabled = enabled, modifier = modifier.fillMaxWidth(), onClick = onClick); return }
    val bg = if (enabled) p.remove else p.disabledBg; val fg = if (enabled) p.onRemove else p.disabledFg
    Box(modifier.fillMaxWidth().heightIn(min = 48.dp).clip(RoundedCornerShape(10.dp)).background(bg)
        .clickable(enabled = enabled, role = Role.Button, onClick = onClick).padding(horizontal = 14.dp, vertical = 10.dp), contentAlignment = Alignment.Center) {
        Text(text, color = fg, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
    }
}

/** Rij in een onderblad (Hernoemen, Icoon kiezen, Verwijderen). */
@Composable fun SheetAction(text: String, modifier: Modifier = Modifier, danger: Boolean = false, onClick: () -> Unit) {
    val p = LocalPal.current
    Box(modifier.fillMaxWidth().heightIn(min = 52.dp).clip(RoundedCornerShape(10.dp)).clickable(role = Role.Button, onClick = onClick).padding(horizontal = 6.dp),
        contentAlignment = Alignment.CenterStart) {
        Text(text, color = if (danger) p.remove else p.ink, fontSize = 16.sp, fontWeight = if (danger) FontWeight.SemiBold else FontWeight.Normal)
    }
}

/** 5.9 (7a): keuzeknoppen als pillen in één groep met een lichte achtergrond (radiogroep). */
/** 22 dec: true binnen Instellingen (zie [PillGroup]). */
val LocalInSettings = androidx.compose.runtime.compositionLocalOf { false }
class Pill(val value: String, val text: String, val icon: List<String>? = null, val tag: String? = null)
@Composable fun PillGroup(value: String, options: List<Pill>, modifier: Modifier = Modifier, onPick: (String) -> Unit) {
    val p = LocalPal.current
    // 22 dec (wens van Techpainter): de gekozen knop blijft blauw; in Instellingen hebben de andere opties een prettiger grijs
    val selBg = p.accBtn
    val segBg = if (LocalInSettings.current) (if (p.dark) Color(0xFF30353C) else Color(0xFFECEAE6)) else if (p.dark) Color(0xFF2C2721) else Color(0xFFF8F3EA)
    Row(modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(segBg).border(1.dp, p.line, RoundedCornerShape(24.dp)).padding(4.dp).selectableGroup(),
        horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        options.forEach { o ->
            val sel = o.value == value; val fg = if (sel) p.onBtn else p.ink
            Row(Modifier.weight(1f).heightIn(min = 44.dp).clip(RoundedCornerShape(20.dp)).background(if (sel) selBg else Color.Transparent)
                .selectable(sel, role = Role.RadioButton) { onPick(o.value) }
                .then(if (o.tag != null) Modifier.testTag(o.tag) else Modifier)
                .padding(horizontal = 6.dp), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                o.icon?.let { SvgPaths(it, 16.dp, fg, 1.8f); Spacer(Modifier.width(6.dp)) }
                FitText(o.text, 14f, 10f, fg, weight = FontWeight.SemiBold)
            }
        }
    }
}

/** Keuze met rondje en aantal rechts (opruimvenster). */
@Composable fun SheetRadio(text: String, count: Int, selected: Boolean, tag: String, onClick: () -> Unit) {
    val p = LocalPal.current
    Row(Modifier.fillMaxWidth().heightIn(min = 52.dp).clip(RoundedCornerShape(12.dp))
        .border(if (selected) 2.dp else 1.dp, if (selected) p.accBtn else p.line, RoundedCornerShape(12.dp))
        .selectable(selected, role = Role.RadioButton, onClick = onClick).padding(horizontal = 14.dp).testTag(tag), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(20.dp).clip(CircleShape).border(2.dp, if (selected) p.accBtn else p.muted, CircleShape), contentAlignment = Alignment.Center) {
            if (selected) Box(Modifier.size(10.dp).clip(CircleShape).background(p.accBtn))
        }
        Text(text, color = p.ink, fontSize = 15.sp, modifier = Modifier.weight(1f).padding(start = 12.dp))
        Text(count.toString(), color = p.muted, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
    }
}

/** Ruimte tussen blokken in een onderblad. */
@Composable fun SheetGap(h: Dp = 12.dp) = Spacer(Modifier.height(h))
