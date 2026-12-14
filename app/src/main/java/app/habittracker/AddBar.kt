package app.habittracker

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.keyframes
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.scale
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.cos
import kotlin.math.sin

/*
 * 5.7 (gelijk aan de webversie): invoerbalk "Nieuwe habit" met een gevulde groene plus (40 dp, tikvlak 44 dp). Enter en de plus doen
 * hetzelfde: toevoegen, het veld leeg en geselecteerd laten voor de volgende. Lege invoer (alleen spaties) doet niets.
 * Bij toevoegen wordt de plus een groen vinkje in een cirkel van 44 dp (vinkje in ±300 ms getekend, de cirkel veert 0,6 → 1,08 → 1),
 * er lopen zes lichtgroene streepjes naar buiten die korter worden en vervagen (zoals de sparkle bij afvinken in Dag, 520 ms),
 * en na 1,6 s komt de plus terug. Bij "animaties uit" alleen het vinkje en de terugkeer.
 */

/** Hoe lang het vinkje blijft staan voordat de plus terugkomt. */
const val ADD_OK_MS = 1600L

/** Lichtgroen voor de streepjes rond de groene plus (in donker iets lichter). */
@Composable fun lightGreenRay(): Color = if (LocalPal.current.dark) Color(0xFFA8D4A8) else Color(0xFF6FAE6F)

/**
 * Streepjes rond een rond knopje: [t] = 0…1 (0 = net buiten de cirkel, 1 = verder weg, korter en vervaagd). [r0]/[r1] = afstand van
 * het midden aan het begin en het eind; [len] = lengte aan het begin.
 */
fun Modifier.rays(t: Float, color: Color, count: Int = 6, r0: Dp = 25.dp, r1: Dp = 36.dp, len: Dp = 6.dp, startDeg: Float = 30f): Modifier =
    if (t <= 0f || t >= 1f) this else drawBehind {
        val c = Offset(size.width / 2, size.height / 2)
        val a0 = r0.toPx() + (r1.toPx() - r0.toPx()) * t; val l = len.toPx() * (1 - t)
        for (k in 0 until count) {
            // 0° = recht omlaag, net als in de webversie (rotate(a) translateY(r))
            val a = Math.toRadians((startDeg + k * 360f / count).toDouble() + 90.0)
            val dx = cos(a).toFloat(); val dy = sin(a).toFloat()
            drawLine(color.copy(alpha = color.alpha * (1 - t)), Offset(c.x + dx * a0, c.y + dy * a0), Offset(c.x + dx * (a0 + l), c.y + dy * (a0 + l)),
                2.5.dp.toPx(), StrokeCap.Round)
        }
    }

/** Hoe lang de terugweg (vinkje weg, plus terug met streepjes) duurt. */
const val ADD_BACK_MS = 320

/**
 * Groene plus die na een verhoging van [pulse] kort een vinkje wordt. 5.9 (1.4): daarna animeert hij terug naar een plus op dezelfde
 * manier als de heenweg: het vinkje verdwijnt, de plus veert in en de streepjes lopen op hun normale manier vanuit het midden naar buiten.
 * Plus en vinkje gebruiken de gedeelde maat (Mark) en staan in het midden van de cirkel (40 dp, vast).
 */
@Composable fun AddPlus(label: String, pulse: Int, onClick: () -> Unit) {
    val p = LocalPal.current; val calm = rememberReducedMotion(); val ray = lightGreenRay()
    var ok by remember { mutableStateOf(false) }
    val draw = remember { Animatable(1f) }; val pop = remember { Animatable(1f) }; val burst = remember { Animatable(1f) }
    LaunchedEffect(pulse) {
        if (pulse == 0) return@LaunchedEffect
        ok = true
        launch { draw.snapTo(0f); draw.animateTo(1f, tween(300)) }
        if (!calm) {
            launch { pop.snapTo(.6f); pop.animateTo(1f, keyframes { durationMillis = 420; 1.08f at 250 }) }
            launch { burst.snapTo(0f); burst.animateTo(1f, tween(520, easing = LinearEasing)) }
        }
        delay(ADD_OK_MS)
        if (calm) { ok = false; return@LaunchedEffect }
        draw.animateTo(0f, tween(ADD_BACK_MS / 3))                // vinkje verdwijnt
        ok = false
        launch { pop.snapTo(.6f); pop.animateTo(1f, keyframes { durationMillis = ADD_BACK_MS; 1.08f at ADD_BACK_MS * 3 / 5 }) }
        burst.snapTo(0f); burst.animateTo(1f, tween(520, easing = LinearEasing))
    }
    Box(Modifier.size(44.dp).rays(burst.value, ray).clip(CircleShape)
        .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, role = Role.Button, onClick = onClick)
        .semantics { contentDescription = label }.testTag("invoer-plus"), contentAlignment = Alignment.Center) {
        Box(Modifier.size(40.dp).scale(pop.value).clip(CircleShape).background(p.add), contentAlignment = Alignment.Center) {
            Canvas(Modifier.fillMaxSize()) {
                val c = Offset(size.width / 2, size.height / 2)
                if (!ok) drawMarkPlus(c, p.onAdd) else drawMarkCheck(c, p.onAdd, draw.value)
            }
        }
    }
}

/**
 * De invoerbalk. [onAdd] krijgt de getrimde naam en geeft null terug als hij is toegevoegd (dan: vinkje, veld leeg, focus blijft),
 * of een melding (bijv. "bestaat al"). [done] wordt voorgelezen na toevoegen.
 * 5.10: met [onImport] kun je meerdere regels plakken. Eén regel blijft zoals altijd (max. 60 tekens, [onAdd]); bevat de tekst een regeleinde,
 * dan groeit het veld (tot 6 regels), is er geen limiet van 60 en doet Enter of de plus de import ([onImport] geeft null of een melding).
 */
@Composable fun AddBar(placeholder: String, buttonLabel: String, done: String, modifier: Modifier = Modifier, onImport: ((String) -> String?)? = null, onAdd: (String) -> String?) {
    val p = LocalPal.current; val view = LocalView.current
    var v by remember { mutableStateOf("") }; var pulse by remember { mutableIntStateOf(0) }
    val focus = remember { FocusRequester() }
    fun submit() {
        val n = v.trim(); if (n.isEmpty()) return
        val r = if (onImport != null && n.contains('\n')) onImport(n) else onAdd(n)
        if (r == null) { v = ""; pulse++; Feedback.haptic(view); runCatching { focus.requestFocus() }; view.announceForAccessibility(done) }
        else Ui.fb = r
    }
    Row(modifier.fillMaxWidth().padding(bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        OutlinedTextField(v, { v = if (onImport != null && it.trim().contains('\n')) it.take(ImportFlow.MAX_CHARS) else it.take(60) },
            Modifier.weight(1f).focusRequester(focus).testTag("habit-invoer"),
            singleLine = onImport == null, maxLines = if (onImport == null) 1 else 6,
            placeholder = { Text(placeholder, color = p.muted) },
            trailingIcon = { SpeechMic(v, 60, placeholder) { v = it } },
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { submit() }), shape = RoundedCornerShape(12.dp),
            colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = p.acc, unfocusedBorderColor = p.line, focusedContainerColor = p.surface, unfocusedContainerColor = p.surface,
                focusedTextColor = p.ink, unfocusedTextColor = p.ink, cursorColor = p.acc))
        Spacer(Modifier.width(8.dp))
        AddPlus(buttonLabel, pulse) { submit() }
    }
}
