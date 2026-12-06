package app.habittracker

import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.foundation.text.KeyboardOptions
import android.app.TimePickerDialog
import android.content.Context
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalViewConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.material3.DropdownMenu
import kotlinx.coroutines.launch
import kotlin.math.abs
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import androidx.compose.foundation.interaction.collectIsPressedAsState
import java.time.LocalTime
import androidx.compose.ui.composed
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.foundation.relocation.bringIntoViewRequester

/* ---------------- kleuren (dezelfde als 1.x) ---------------- */

/**
 * Het themaobject: alle kleuren van de app komen hier vandaan (geen vaste kleuren in schermen).
 * Contrast (WCAG) tekst/achtergrond minimaal 4,5:1 in beide thema's, ook uitgeschakeld en ingedrukt.
 */
data class Pal(
    val bg: Color, val surface: Color, val ink: Color, val muted: Color, val line: Color,
    val acc: Color, val on: Color,                         // accent (gevulde knop) + tekst erop
    val add: Color, val onAdd: Color, val remove: Color, val onRemove: Color,
    val accPressed: Color, val disabledBg: Color, val disabledFg: Color,
    val chipBg: Color, val chipText: Color,
    val dateBg: Color,                                     // achtergrondje van de datumkiezer bovenaan
    val confetti: List<Color>, val dark: Boolean,
    /** 5.0: tabbladen en datumpijltjes: één warme bruingrijze tekstkleur (actief en niet-actief gelijk) en de streepjes ertussen. */
    val tabText: Color = Color(0xFF5E5347), val tabDivider: Color = Color(0xFFD3C6B1),
    /** 5.1: compacte uitklapmenu's (mapkeuze, sorteren): achtergrond, dunne rand en scheidingslijn, tint van de gekozen rij, lichte tekst voor "Ongesorteerd". */
    val menuBg: Color = Color(0xFFFAF7F1), val menuLine: Color = Color(0x1F2B2118), val selTint: Color = Color(0xFFE4F2EF), val softText: Color = Color(0xFF8C8174),
)
val LightPal = Pal(Color(0xFFF3EDE2), Color(0xFFFFFCF6), Color(0xFF2A241C), Color(0xFF6B6152), Color(0xFFE2D8C6),
    Color(0xFF0B7A7C), Color(0xFFFFFFFF), Color(0xFF2F7D47), Color(0xFFFFFFFF), Color(0xFFB03F37), Color(0xFFFFFFFF),
    Color(0xFF096668), Color(0xFFE2D8C6), Color(0xFF5E5446), Color(0x260B7A7C), Color(0xFF096668), Color(0xFFE8E0D2),
    listOf(Color(0xFF0B7A7C), Color(0xFFF2B134), Color(0xFFE4572E), Color(0xFF7BC47F), Color(0xFF6C8CFF)), dark = false)
val DarkPal = Pal(Color(0xFF1B1814), Color(0xFF25211B), Color(0xFFEFE8DC), Color(0xFFA99E8D), Color(0xFF3A3329),
    Color(0xFF3CC4C6), Color(0xFF1B1814), Color(0xFF5FC07C), Color(0xFF1B1814), Color(0xFFE07A70), Color(0xFF1B1814),
    Color(0xFF2FA8AA), Color(0xFF3A3329), Color(0xFFC9BFAE), Color(0x263CC4C6), Color(0xFF3CC4C6), Color(0xFF2C2721),
    listOf(Color(0xFF3CC4C6), Color(0xFFF2B134), Color(0xFFE4572E), Color(0xFF7BC47F), Color(0xFF8CA4FF)), dark = true,
    tabText = Color(0xFFD2C8B7), tabDivider = Color(0xFF4A4237),
    menuBg = Color(0xFF2A251F), menuLine = Color(0x1FEFE8DC), selTint = Color(0xFF1E3A39), softText = Color(0xFF948A7C))
val LocalPal = staticCompositionLocalOf { LightPal }
/** Handgeschreven lettertype (Caveat, OFL), meegeleverd: alleen voor habitnamen in Vandaag. */
val HandFont = FontFamily(Font(R.font.caveat))

@Composable fun AppTheme(content: @Composable () -> Unit) {
    val sys = androidx.compose.foundation.isSystemInDarkTheme()      // donkere modus van Android (ook als de zuinige stand die aanzet)
    SideEffect { Ui.systemDark = sys }                                // voor plekken buiten Compose (bijv. de tijdkiezer)
    val dark = when (AppStore.db.settings.theme) { "dark" -> true; "light" -> false; else -> sys || Ui.powerSave }; val p = if (dark) DarkPal else LightPal
    val scheme = (if (dark) darkColorScheme() else lightColorScheme()).copy(
        primary = p.acc, onPrimary = p.on, secondary = p.acc, onSecondary = p.on, background = p.bg, onBackground = p.ink,
        surface = p.surface, onSurface = p.ink, surfaceVariant = p.surface, onSurfaceVariant = p.muted, outline = p.line,
        surfaceContainer = p.surface, surfaceContainerHigh = p.surface, surfaceContainerHighest = p.surface,
        inverseSurface = p.ink, inverseOnSurface = p.bg, inversePrimary = p.acc)
    CompositionLocalProvider(LocalPal provides p) { MaterialTheme(colorScheme = scheme, content = content) }
}

/** Tekst uit de Android-resources (values / values-nl) in de taal van de app, niet die van het systeem. */
@Composable fun str(id: Int): String {
    val ctx = LocalContext.current; val lang = AppStore.db.lang
    return remember(lang, id) { langRes(ctx, lang).getString(id) }
}
fun langRes(ctx: Context, lang: String): android.content.res.Resources =
    ctx.createConfigurationContext(android.content.res.Configuration(ctx.resources.configuration).apply { setLocale(java.util.Locale.forLanguageTag(if (lang == "en") "en" else "nl")) }).resources

/** Vertaling: Nederlands of Engels, volgens de instelling. Leest de database, dus tekent mee bij taalwissel. */
fun t(nl: String, en: String) = if (AppStore.db.lang == "en") en else nl

/* ---------------- gedeelde toestand ---------------- */

object Ui {
    var fb by mutableStateOf("")
    /** Zuinige stand van de telefoon (live bijgewerkt via ACTION_POWER_SAVE_MODE_CHANGED). */
    var powerSave by mutableStateOf(false)
    /** Donkere modus van Android zelf (Instellingen > Display > Donker thema), bijgewerkt door AppTheme. */
    var systemDark by mutableStateOf(false)
    /** Weergave: Automatisch = volgt Android (donkere modus of zuinige stand = donker); Licht = beige; Donker = donker. */
    fun isDark(): Boolean = when (AppStore.db.settings.theme) { "dark" -> true; "light" -> false; else -> systemDark || powerSave }
    var askNotifPermission: () -> Unit = {}
    val snack = SnackbarHostState()
    /** Scope van het hoofdscherm (voor de snackbar met "Ongedaan maken" vanuit gewone functies). */
    var scope: kotlinx.coroutines.CoroutineScope? = null
    /** Categoriefilter per tabblad (ALL = "Alles"). */
    val filters = mutableStateMapOf("today" to ALL, "insp" to ALL, "month" to ALL)
    /** Welke persoon in Dagritmes opengeklapt is (blijft bewaard bij wisselen van tabblad). */
    val openPerson = mutableStateOf<String?>(null)
    /** Welke categorieën in Inspiratie opengeklapt zijn. */
    val open = mutableStateMapOf<String, Boolean>()
    /** Scrollpositie van het hoofdscherm (om bij een bewerkpagina bovenaan te beginnen). */
    var scroll: androidx.compose.foundation.ScrollState? = null
    /** Welke veegkaart open staat (met de knop "Verwijderen"). */
    var openSwipe by mutableStateOf<String?>(null)
    /** Vaste balk onderaan het scherm (bijv. "+ Nieuwe map" of Annuleer/vinkje). */
    var bottomBar by mutableStateOf<(@Composable () -> Unit)?>(null)
    /** Schermvullende laag boven alles (de Spotlight-zoeker). Het scherm eronder blijft staan, met zijn scrollpositie. */
    var overlay by mutableStateOf<(@Composable () -> Unit)?>(null)
    /** Gekozen dag in Te doen; null = vandaag. */
    var day by mutableStateOf<String?>(null)
    fun selDate(): String { clock; return day ?: today() }
    /** Tikt elk heel uur, om middernacht en bij een klok- of tijdzonewissel: schermen die de tijd gebruiken, tekenen opnieuw. */
    var clock by mutableIntStateOf(0)
    /** Zichtbaar deel van het hoofdscherm (schermcoördinaten): boven het toetsenbord en onder de statusbalk. Voor automatisch scrollen bij slepen. */
    var viewport: androidx.compose.ui.geometry.Rect? = null
    /** Neerzetplek (index) van de sleep die nu bezig is; dezelfde berekening als het lijntje. Voor de tests. */
    var dragTarget: Int? = null
    /** Welke taak open staat om te bewerken ("new" = de invoerregel voor een nieuwe taak). */
    var taskEdit by mutableStateOf<String?>(null)
    /** Bewaar, plan meldingen opnieuw, en teken bij. */
    fun commit(ctx: Context) { AppStore.save(); Reminders.herplanMeldingen(ctx); AppStore.bump() }
    fun resetFilters(categoryId: String) { filters.keys.toList().forEach { if (filters[it] == categoryId) filters[it] = ALL } }
}

/**
 * Houdt een tekstveld boven het toetsenbord: zodra het veld focus krijgt én telkens als het toetsenbord verschijnt of van hoogte
 * verandert, schuift de omliggende lijst zo dat het veld plus [below] ruimte eronder (knoppen zoals Opslaan) in beeld is.
 * Werkt samen met het hoofdscherm, waarvan het scrollgebied boven het toetsenbord eindigt (zie HabitApp).
 */
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
fun Modifier.aboveKeyboard(below: Dp = 88.dp): Modifier = composed {
    val bring = remember { androidx.compose.foundation.relocation.BringIntoViewRequester() }
    var focused by remember { mutableStateOf(false) }
    var h by remember { mutableIntStateOf(0) }; var w by remember { mutableIntStateOf(0) }
    val density = LocalDensity.current
    val ime = WindowInsets.ime.getBottom(density)
    val extra = with(density) { below.toPx() }
    LaunchedEffect(focused, ime) {
        if (focused) { kotlinx.coroutines.delay(40); bring.bringIntoView(androidx.compose.ui.geometry.Rect(0f, 0f, w.toFloat(), h + extra)) }
    }
    this.bringIntoViewRequester(bring)
        .onSizeChanged { h = it.height; w = it.width }
        .onFocusChanged { focused = it.isFocused || it.hasFocus }
}

/**
 * Zoekveld: bij aantikken schuift het veld naar de bovenkant van het scherm, zodat eronder ruimte is voor de resultaten
 * (ook als het toetsenbord opengaat).
 */
fun Modifier.scrollToTopOnFocus(margin: Dp = 8.dp, key: Any? = null): Modifier = composed {
    var focused by remember { mutableStateOf(false) }
    val box = remember { arrayOfNulls<androidx.compose.ui.layout.LayoutCoordinates>(1) }
    val density = LocalDensity.current; val ime = WindowInsets.ime.getBottom(density); val m = with(density) { margin.toPx() }
    LaunchedEffect(focused, ime, key) {
        if (!focused) return@LaunchedEffect
        kotlinx.coroutines.delay(60)
        val c = box[0]?.takeIf { it.isAttached } ?: return@LaunchedEffect
        val top = c.localToRoot(androidx.compose.ui.geometry.Offset.Zero).y; val vp = Ui.viewport ?: return@LaunchedEffect
        val delta = top - vp.top - m
        if (kotlin.math.abs(delta) > 1f) Ui.scroll?.animateScrollBy(delta)
    }
    this.onGloballyPositioned { box[0] = it }.onFocusChanged { focused = it.isFocused || it.hasFocus }
}

/**
 * Venster (Dialog) met invoervelden: het venster krimpt boven het toetsenbord in plaats van te verschuiven.
 * Zonder dit kiest Android vanaf versie 12 zelf "verschuiven": het veld blijft in beeld, maar Opslaan eronder verdwijnt achter het toetsenbord.
 */
@Composable fun DialogResizesForKeyboard() {
    val view = androidx.compose.ui.platform.LocalView.current
    SideEffect { (view.parent as? androidx.compose.ui.window.DialogWindowProvider)?.window?.setSoftInputMode(android.view.WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE) }
}

/**
 * Pastelkleur ([PASTELS]) als achtergrond. In donker: dezelfde tint, maar donkerder en wat voller van kleur, zodat de kleuren
 * duidelijk van elkaar te onderscheiden zijn én de lichte tekst goed leesbaar blijft.
 */
fun pastel(hex: String?, p: Pal): Color? {
    val c = hex?.toLongOrNull(16)?.let { Color(0xFF000000 or it) } ?: return null
    if (!p.dark) return c
    val r = c.red; val g = c.green; val b = c.blue
    val max = maxOf(r, g, b); val min = minOf(r, g, b); val l = (max + min) / 2f; val d = max - min
    val s = if (d == 0f) 0f else d / (1f - kotlin.math.abs(2f * l - 1f))
    val h = when { d == 0f -> 0f; max == r -> 60f * (((g - b) / d) % 6f); max == g -> 60f * ((b - r) / d + 2f); else -> 60f * ((r - g) / d + 4f) }.let { if (it < 0f) it + 360f else it }
    // zo licht mogelijk (goed te zien), maar altijd met genoeg contrast voor de lichte tekst (minstens 4,6 : 1)
    val sat = (0.12f + 0.5f * s).coerceAtMost(0.55f)
    var lt = 0.36f; var out = Color.hsl(h, sat, lt)
    while (lt > 0.18f && contrastRatio(out, p.ink) < 4.6) { lt -= 0.01f; out = Color.hsl(h, sat, lt) }
    return out
}
/** Contrastverhouding volgens WCAG. */
fun contrastRatio(a: Color, b: Color): Double {
    fun ch(v: Float) = if (v <= 0.03928f) v / 12.92 else Math.pow((v + 0.055) / 1.055, 2.4)
    fun rl(c: Color) = 0.2126 * ch(c.red) + 0.7152 * ch(c.green) + 0.0722 * ch(c.blue)
    val x = rl(a); val y = rl(b); return (maxOf(x, y) + 0.05) / (minOf(x, y) + 0.05)
}
/** Namen van de pasteltinten (voor de schermlezer). */
fun pastelName(hex: String): String = when (hex) {
    "F6D6DC" -> t("roze", "pink"); "F8D0C8" -> t("koraal", "coral"); "FADCC6" -> t("perzik", "peach"); "F3E3C3" -> t("zand", "sand")
    "F7EBB5" -> t("geel", "yellow"); "E6F0B8" -> t("limoen", "lime"); "E3E7CC" -> t("salie", "sage"); "D3ECD9" -> t("mint", "mint")
    "C9ECE6" -> t("aqua", "aqua"); "CFE4F4" -> t("blauw", "blue"); "CDD6F4" -> t("korenbloem", "cornflower"); "D8D2F4" -> t("lavendel", "lavender")
    "E0D6F2" -> t("lila", "lilac"); "F2D9EC" -> t("orchidee", "orchid"); "E4E1DC" -> t("steengrijs", "stone"); else -> hex
}
/** Achtergrond van een habitkaart: de kleur van zijn map, anders het gewone kaartvlak. */
@Composable fun habitBg(h: Habit): Color { val p = LocalPal.current; return pastel(AppStore.db.habitColor(h), p) ?: p.surface }

/** Kleurkeuze voor een map: rond knopje met de huidige kleur; een tik toont de pasteltinten (en "geen kleur"). */
@OptIn(ExperimentalLayoutApi::class)
@Composable fun PastelPicker(value: String?, onChange: (String?) -> Unit) {
    val p = LocalPal.current; var open by remember { mutableStateOf(false) }
    @Composable fun Dot(hex: String?, size: Dp, selected: Boolean, modifier: Modifier = Modifier) {
        val c = pastel(hex, p)
        Box(modifier.size(size).clip(CircleShape).background(c ?: p.surface).border(if (selected) 2.5.dp else 1.dp, if (selected) p.acc else p.line, CircleShape)
            .then(if (c == null) Modifier.drawBehind { drawLine(p.muted, Offset(size.toPx() * .25f, size.toPx() * .75f), Offset(size.toPx() * .75f, size.toPx() * .25f), 1.5.dp.toPx()) } else Modifier))
    }
    Box {
        Box(Modifier.size(48.dp).clip(CircleShape).clickable(role = Role.Button) { open = true }
            .semantics { contentDescription = t("Kleur van de map: ", "Folder colour: ") + (value?.let { pastelName(it) } ?: t("geen", "none")) }, contentAlignment = Alignment.Center) {
            Dot(value, 30.dp, false)
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            FlowRow(Modifier.widthIn(max = 280.dp).padding(horizontal = 10.dp, vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(4.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                (listOf<String?>(null) + PASTELS).forEach { hex ->
                    Box(Modifier.size(48.dp).clip(CircleShape).clickable(role = Role.Button) { onChange(hex); open = false }
                        .semantics { contentDescription = hex?.let { pastelName(it) } ?: t("Geen kleur", "No colour"); if (hex == value) stateDescription = t("gekozen", "selected") },
                        contentAlignment = Alignment.Center) { Dot(hex, 34.dp, hex == value) }
                }
            }
        }
    }
}

fun pickTime(ctx: Context, initial: String?, onPick: (String) -> Unit) {
    val tm = initial?.takeIf { HM_RE.matches(it) }?.let { LocalTime.parse(it) } ?: LocalTime.of(9, 0)
    val theme = if (Ui.isDark()) android.R.style.Theme_DeviceDefault_Dialog else android.R.style.Theme_DeviceDefault_Light_Dialog
    TimePickerDialog(ctx, theme, { _, h, m -> onPick("%02d:%02d".format(h, m)) }, tm.hour, tm.minute, true).show()
}
fun dayLetters(lang: String) = if (lang == "en") listOf("Mo", "Tu", "We", "Th", "Fr", "Sa", "Su") else listOf("Ma", "Di", "Wo", "Do", "Vr", "Za", "Zo")
/** Compacte planning: "08:00 · ma wo vr", "elke dag", "09:30 · werkdagen". */
fun planLabel(h: Habit, lang: String): String {
    val d = h.days.sorted()
    val days = when {
        d.size == 7 -> if (lang == "en") "every day" else "elke dag"
        d == listOf(1, 2, 3, 4, 5) -> if (lang == "en") "weekdays" else "werkdagen"
        d == listOf(6, 7) -> if (lang == "en") "weekend" else "weekend"
        else -> d.joinToString(" ") { dayLetters(lang)[it - 1].lowercase() }
    }
    return listOfNotNull(h.time, days).joinToString(" · ")
}

/* ---------------- icoontjes ---------------- */

private val pathCache = HashMap<String, Path>()
private fun parse(d: String): Path = pathCache.getOrPut(d) { PathParser().parsePathString(d).toPath() }
@Composable fun SvgPaths(paths: List<String>, size: Dp, color: Color, stroke: Float = 1.8f) {
    val parsed = remember(paths) { paths.map(::parse) }
    Canvas(Modifier.size(size)) {
        val s = this.size.minDimension / 24f
        withTransform({ scale(s, s, pivot = Offset.Zero) }) { parsed.forEach { drawPath(it, color, style = Stroke(width = stroke, cap = StrokeCap.Round, join = StrokeJoin.Round)) } }
    }
}
private const val FACE = "M12 3a9 9 0 1 0 0.01 0zM9 10h.01M15 10h.01"
val FACE_HIGH = listOf(FACE, "M8 14.2c1 1.6 2.4 2.4 4 2.4s3-.8 4-2.4")
val CHECK = listOf("M6 12.5l4 4L18 8")
/** Klokje met een plusje rechtsonder ("Tijd toevoegen"): de cirkel laat rechtsonder ruimte voor de plus. */
val CLOCK_PLUS = listOf("M18 11A8 8 0 1 0 11 19", "M10 6.5V10.5l2.8 1.8", "M18.5 14.5v6M15.5 17.5h6")
/** Map-icoon: alleen bij mappen, nooit bij categorieën. */
val FOLDER = listOf("M3 7a2 2 0 0 1 2-2h4l2 2h8a2 2 0 0 1 2 2v8a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2z")
/** Map met plusje: "Nieuwe map". */
val FOLDER_PLUS = FOLDER + listOf("M12 10.5v5M9.5 13h5")
/** 4.9: sorteericoon (drie streepjes, steeds korter) en chevron omlaag. */
val SORT = listOf("M4 7h16", "M4 12h11", "M4 17h6")
val CHEVRON_DOWN = listOf("M6 9l6 6l6-6")
/** Trechter: categoriefilter. */
val FILTER = listOf("M4 5h16l-6 7.5V18l-4 2v-7.5z")
val GEAR = listOf("M12 15a3 3 0 1 0 0-6a3 3 0 0 0 0 6z",
    "M19.4 15a1.65 1.65 0 0 0 .33 1.82l.06.06a2 2 0 0 1-2.83 2.83l-.06-.06a1.65 1.65 0 0 0-1.82-.33a1.65 1.65 0 0 0-1 1.51V21a2 2 0 0 1-4 0v-.09A1.65 1.65 0 0 0 9 19.4a1.65 1.65 0 0 0-1.82.33l-.06.06a2 2 0 0 1-2.83-2.83l.06-.06a1.65 1.65 0 0 0 .33-1.82a1.65 1.65 0 0 0-1.51-1H3a2 2 0 0 1 0-4h.09A1.65 1.65 0 0 0 4.6 9a1.65 1.65 0 0 0-.33-1.82l-.06-.06a2 2 0 0 1 2.83-2.83l.06.06a1.65 1.65 0 0 0 1.82.33H9a1.65 1.65 0 0 0 1-1.51V3a2 2 0 0 1 4 0v.09a1.65 1.65 0 0 0 1 1.51a1.65 1.65 0 0 0 1.82-.33l.06-.06a2 2 0 0 1 2.83 2.83l-.06.06a1.65 1.65 0 0 0-.33 1.82V9a1.65 1.65 0 0 0 1.51 1H21a2 2 0 0 1 0 4h-.09a1.65 1.65 0 0 0-1.51 1z")

/* ---------------- bouwstenen ---------------- */

@Composable fun Card(modifier: Modifier = Modifier, accent: Boolean = false, content: @Composable ColumnScope.() -> Unit) {
    val p = LocalPal.current
    Column(modifier.fillMaxWidth().padding(bottom = 8.dp).clip(RoundedCornerShape(12.dp)).background(p.surface).border(1.dp, p.line, RoundedCornerShape(12.dp))
        .drawBehind { if (accent) drawRect(p.acc, size = Size(3.dp.toPx(), size.height)) }
        .padding(start = if (accent) 15.dp else 12.dp, end = 12.dp, top = 10.dp, bottom = 10.dp), content = content)
}
@Composable fun Btn(text: String, primary: Boolean = false, enabled: Boolean = true, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val p = LocalPal.current
    val src = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
    val pressed by src.collectIsPressedAsState()
    // tekstkleur altijd uit het thema: ook uitgeschakeld en ingedrukt minimaal 4,5:1
    val bg = when { !enabled -> p.disabledBg; primary && pressed -> p.accPressed; primary -> p.acc; pressed -> p.line; else -> p.surface }
    val fg = when { !enabled -> p.disabledFg; primary -> p.on; else -> p.ink }
    Box(modifier.heightIn(min = 48.dp).clip(RoundedCornerShape(10.dp)).background(bg)
        .border(1.dp, if (primary && enabled) bg else p.line, RoundedCornerShape(10.dp))
        .clickable(interactionSource = src, indication = null, enabled = enabled, role = Role.Button, onClick = onClick).padding(horizontal = 14.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center) {
        Text(text, color = fg, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center)
    }
}
@Composable fun Chip(text: String, selected: Boolean, onClick: () -> Unit) {
    val p = LocalPal.current
    Box(Modifier.heightIn(min = 40.dp).clip(RoundedCornerShape(10.dp)).background(if (selected) p.acc else p.surface)
        .border(1.dp, if (selected) p.acc else p.line, RoundedCornerShape(10.dp))
        .clickable(role = Role.RadioButton, onClick = onClick).semantics { contentDescription = text + if (selected) ", ${t("gekozen", "selected")}" else "" }
        .padding(horizontal = 12.dp, vertical = 8.dp), contentAlignment = Alignment.Center) {
        Text(text, color = if (selected) p.on else p.ink, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
    }
}
@Composable fun Muted(text: String, size: TextUnit = 13.sp, modifier: Modifier = Modifier) = Text(text, color = LocalPal.current.muted, fontSize = size, modifier = modifier, lineHeight = (size.value * 1.35f).sp)
@Composable fun Body(text: String, size: TextUnit = 15.sp, weight: FontWeight = FontWeight.Normal, modifier: Modifier = Modifier, color: Color = LocalPal.current.ink) =
    Text(text, color = color, fontSize = size, fontWeight = weight, modifier = modifier, lineHeight = (size.value * 1.35f).sp)
@Composable fun Heading(text: String) = Text(text, color = LocalPal.current.ink, fontSize = 15.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(bottom = 6.dp))
@Composable fun Legend(text: String) = Text(text, color = LocalPal.current.muted, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 8.dp, bottom = 4.dp))

/** Keuzerondje met titel en uitleg; de hele regel is tikbaar (minimaal 48dp). */
@Composable fun RadioLine(title: String, desc: String? = null, selected: Boolean, onClick: () -> Unit) {
    val p = LocalPal.current
    Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).clip(RoundedCornerShape(8.dp)).clickable(role = Role.RadioButton, onClick = onClick)
        .semantics { stateDescription = if (selected) t("gekozen", "selected") else t("niet gekozen", "not selected") }.padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically) {
        RadioButton(selected = selected, onClick = onClick, colors = RadioButtonDefaults.colors(selectedColor = p.acc, unselectedColor = p.muted))
        Column(Modifier.padding(end = 4.dp)) { Body(title, 15.sp, if (desc != null) FontWeight.SemiBold else FontWeight.Normal); if (desc != null) Muted(desc, 12.sp) }
    }
}
@Composable fun SwitchLine(title: String, desc: String? = null, checked: Boolean, onChange: (Boolean) -> Unit) {
    val p = LocalPal.current
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).clickable(role = Role.Switch) { onChange(!checked) }.padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f).padding(end = 8.dp)) { Body(title, 14.sp); if (desc != null) Muted(desc, 12.sp) }
        Switch(checked = checked, onCheckedChange = onChange, colors = SwitchDefaults.colors(checkedTrackColor = p.acc, checkedThumbColor = p.on, uncheckedBorderColor = p.line))
    }
}
/** Tijdknop: toont "09:00" of "--:--", opent de tijdkiezer; optioneel wissen (= geen tijdstip). */
@Composable fun TimeField(label: String, value: String?, clearable: Boolean = false, onPick: (String?) -> Unit) {
    val ctx = LocalContext.current; val p = LocalPal.current
    Row(verticalAlignment = Alignment.CenterVertically) {
        if (label.isNotEmpty()) Body(label, 14.sp, modifier = Modifier.padding(end = 6.dp))
        Box(Modifier.heightIn(min = 40.dp).clip(RoundedCornerShape(8.dp)).background(p.bg).border(BorderStroke(1.dp, p.line), RoundedCornerShape(8.dp))
            .clickable(role = Role.Button) { pickTime(ctx, value) { onPick(it) } }
            .semantics { contentDescription = "$label ${value ?: t("geen tijd", "no time")}" }
            .padding(horizontal = 10.dp, vertical = 8.dp), contentAlignment = Alignment.Center) { Text(value ?: "--:--", color = p.ink, fontSize = 15.sp) }
        if (clearable && value != null) Box(Modifier.size(40.dp).clip(CircleShape).clickable(role = Role.Button) { onPick(null) }
            .semantics { contentDescription = t("Tijdstip wissen", "Clear time") }, contentAlignment = Alignment.Center) { Text("×", color = p.muted, fontSize = 20.sp) }
    }
}

/** Kleine ronde actieknop: groen + = toevoegen aan de planning, rood − = uit de planning halen. */
@Composable fun RoundToggle(active: Boolean, name: String, addLabel: String? = null, removeLabel: String? = null, onClick: () -> Unit) {
    val p = LocalPal.current; val c = if (active) p.remove else p.add
    Box(Modifier.size(36.dp).clip(CircleShape).background(c).clickable(role = Role.Button, onClick = onClick)
        .semantics { contentDescription = if (active) removeLabel ?: t("Haal $name uit de planning", "Remove $name from the plan") else addLabel ?: t("Zet $name in de planning", "Add $name to the plan") },
        contentAlignment = Alignment.Center) {
        Canvas(Modifier.size(14.dp)) {
            val w = 2.4.dp.toPx(); val m = size.height / 2
            val fg = if (active) p.onRemove else p.onAdd
            drawLine(fg, Offset(0f, m), Offset(size.width, m), w, StrokeCap.Round)
            if (!active) drawLine(fg, Offset(size.width / 2, 0f), Offset(size.width / 2, size.height), w, StrokeCap.Round)
        }
    }
}

/** Categorieselector: overal dezelfde. ALL = "Alles", null = geen categorie. */
@Composable fun CategoryDropdown(value: String?, includeAll: Boolean, includeNone: Boolean = false, label: String? = null, onChange: (String?) -> Unit) {
    val db = AppStore.db; val p = LocalPal.current
    var open by remember { mutableStateOf(false) }
    val current = when { value == ALL && includeAll -> t("Alles", "All"); value == null -> t("Geen categorie", "No category"); else -> db.categoryName(value) ?: t("Alles", "All") }
    Box {
        Row(Modifier.heightIn(min = 40.dp).clip(RoundedCornerShape(10.dp)).background(p.surface).border(1.dp, p.line, RoundedCornerShape(10.dp))
            .clickable(role = Role.DropdownList) { open = true }.semantics { contentDescription = (label ?: t("Categorie", "Category")) + ": " + current }
            .padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            if (label != null) Muted("$label ", 14.sp)
            Text(current, color = p.ink, fontSize = 14.sp, fontWeight = FontWeight.SemiBold); Text("  ▾", color = p.muted, fontSize = 12.sp)
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            if (includeAll) DropdownMenuItem(text = { Text(t("Alles", "All")) }, onClick = { open = false; onChange(ALL) })
            db.categories.forEach { c -> DropdownMenuItem(text = { Text(c.name(db.lang)) }, onClick = { open = false; onChange(c.id) }) }
            if (includeNone) DropdownMenuItem(text = { Text(t("Geen categorie", "No category")) }, onClick = { open = false; onChange(null) })
        }
    }
}

/** Weekdagen Ma t/m Zo aan te tikken. */
@Composable fun WeekdayPicker(days: Set<Int>, onChange: (Set<Int>) -> Unit) {
    val p = LocalPal.current; val letters = dayLetters(AppStore.db.lang)
    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        for (d in 1..7) {
            val on = d in days
            Box(Modifier.weight(1f).height(40.dp).clip(RoundedCornerShape(8.dp)).background(if (on) p.acc else p.surface)
                .border(1.dp, if (on) p.acc else p.line, RoundedCornerShape(8.dp))
                .clickable(role = Role.Checkbox) { onChange(if (on) days - d else days + d) }
                .semantics { contentDescription = letters[d - 1]; stateDescription = if (on) t("aan", "on") else t("uit", "off") }, contentAlignment = Alignment.Center) {
                Text(letters[d - 1], color = if (on) p.on else p.ink, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

/** Formulier voor een habit: naam, tijdstip (optioneel), weekdagen, categorie. Enige plek voor tijdstip en weekdagen. */
/**
 * Habit bewerken, zo compact mogelijk: naam, tijden als kleine chips (tik = wijzigen, ✕ = weg, "+ Tijd" = extra melding),
 * Doel (altijd een veld), weekdagen, categorie (en eventueel map). Elke tijd = eigen melding en eigen regel in Vandaag.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable fun HabitForm(initName: String = "", initTimes: List<String> = emptyList(), initDays: Set<Int> = ALL_DAYS, initCat: String? = null, initGoal: String? = null,
                          onCancel: (() -> Unit)? = null, extra: @Composable () -> Unit = {}, modifier: Modifier = Modifier, onSave: (name: String, times: List<String>, days: Set<Int>, cat: String?, goal: String?) -> Unit) {
    val p = LocalPal.current; val ctx = LocalContext.current
    var name by remember { mutableStateOf(initName) }; val times = remember { mutableStateListOf<String>().apply { addAll(normTimes(initTimes)) } }
    var days by remember { mutableStateOf(initDays) }; var cat by remember { mutableStateOf(initCat) }
    var goal by remember { mutableStateOf(initGoal ?: "") }
    val field = OutlinedTextFieldDefaults.colors(focusedBorderColor = p.acc, unfocusedBorderColor = p.line)
    fun setTimes(l: List<String?>) { val n = normTimes(l); times.clear(); times.addAll(n) }
    // Alleen de velden scrollen; Opslaan en Annuleren blijven altijd zichtbaar, ook boven het toetsenbord.
    Column(modifier) {
      Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState())) {
        OutlinedTextField(name, { name = it.take(60) }, Modifier.aboveKeyboard().fillMaxWidth(), singleLine = true, label = { Text(t("Naam", "Name")) },
            trailingIcon = { SpeechMic(name, 60, t("Naam", "Name")) { name = it } }, keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences), shape = RoundedCornerShape(12.dp), colors = field)
        // Doel is altijd meteen een invulveld (ook bij een net toegevoegde habit)
        OutlinedTextField(goal, { goal = it.take(80) }, Modifier.aboveKeyboard().fillMaxWidth().padding(top = 6.dp), singleLine = true,
            label = { Text(t("Doel (optioneel)", "Goal (optional)")) }, placeholder = { Text(t("Bijv. 10 bladzijden", "E.g. 10 pages")) },
            trailingIcon = { SpeechMic(goal, 80, t("Doel", "Goal")) { goal = it } },
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences), shape = RoundedCornerShape(12.dp), colors = field)
        // tijden en "+ Tijd" in één compacte rij die alleen meegroeit als het nodig is
        FlowRow(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            times.toList().forEach { tm ->
                Row(Modifier.height(40.dp).clip(RoundedCornerShape(20.dp)).background(p.chipBg), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.fillMaxHeight().clickable(role = Role.Button) { pickTime(ctx, tm) { nv -> setTimes(times.map { if (it == tm) nv else it }) } }
                        .semantics { contentDescription = t("Tijdstip $tm wijzigen", "Change time $tm") }.padding(start = 12.dp, end = 4.dp), contentAlignment = Alignment.Center) {
                        Text(tm, color = p.chipText, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                    }
                    Box(Modifier.size(36.dp).clip(CircleShape).clickable(role = Role.Button) { times.remove(tm) }
                        .semantics { contentDescription = t("Tijdstip $tm weghalen", "Remove time $tm") }, contentAlignment = Alignment.Center) { Text("✕", color = p.chipText, fontSize = 13.sp) }
                }
            }
            SmallChip("+ " + t("Tijd", "Time"), t("Tijd toevoegen", "Add time")) {
                val last = times.lastOrNull()?.let { val m = (toMin(it) + 60).coerceAtMost(23 * 60 + 59); "%02d:%02d".format(m / 60, m % 60) }
                pickTime(ctx, last) { nv -> setTimes(times + nv) }
            }
        }
        if (times.isEmpty()) Muted(t("Zonder tijdstip: geen melding.", "No time: no reminder."), 12.sp, Modifier.padding(top = 2.dp))
        Legend(t("Weekdagen", "Weekdays")); WeekdayPicker(days) { days = it }
        FlowRow(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            CategoryDropdown(cat, includeAll = false, includeNone = true, label = t("Categorie:", "Category:")) { cat = it }
            extra()
        }
      }
        // past het niet naast elkaar (grote letters), dan schuift Annuleren naar een eigen regel; Opslaan blijft altijd eerst en in beeld
        FlowRow(Modifier.padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Btn("✓  " + t("Opslaan", "Save"), primary = true, enabled = name.isNotBlank() && days.isNotEmpty()) { onSave(name.trim(), times.toList(), days, cat, goal.trim().ifEmpty { null }) }
            if (onCancel != null) Btn(t("Annuleren", "Cancel"), onClick = onCancel)
        }
        if (days.isEmpty()) Muted(t("Kies minstens één dag.", "Choose at least one day."), 12.sp, Modifier.padding(top = 4.dp))
    }
}
@Composable fun SmallChip(text: String, description: String, onClick: () -> Unit) {
    val p = LocalPal.current
    Box(Modifier.height(40.dp).clip(RoundedCornerShape(20.dp)).border(1.dp, p.acc.copy(alpha = .6f), RoundedCornerShape(20.dp)).clickable(role = Role.Button, onClick = onClick)
        .semantics { contentDescription = description }.padding(horizontal = 14.dp), contentAlignment = Alignment.Center) {
        Text(text, color = p.chipText, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
    }
}

/** Groot vak met een dikke + die openklapt naar een formulier. */
@Composable fun BigAddBox(title: String, open: Boolean, onOpen: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    val p = LocalPal.current
    Column(Modifier.fillMaxWidth().padding(bottom = 12.dp).clip(RoundedCornerShape(14.dp)).background(p.surface).border(1.5.dp, p.line, RoundedCornerShape(14.dp))) {
        if (!open) Row(Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onOpen).padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(44.dp).clip(CircleShape).background(p.acc), contentAlignment = Alignment.Center) {
                Canvas(Modifier.size(20.dp)) { val w = 3.5.dp.toPx(); val m = size.height / 2
                    drawLine(p.on, Offset(0f, m), Offset(size.width, m), w, StrokeCap.Round); drawLine(p.on, Offset(m, 0f), Offset(m, size.height), w, StrokeCap.Round) }
            }
            Body(title, 16.sp, FontWeight.SemiBold, Modifier.padding(start = 12.dp))
        } else Column(Modifier.padding(14.dp)) { Body(title, 16.sp, FontWeight.SemiBold, Modifier.padding(bottom = 8.dp)); content() }
    }
}

/**
 * Vegen: rechts = bewerken; links schuift de kaart open met een knop "Verwijderen" (een veeg alleen verwijdert nooit).
 * Alleen een duidelijk horizontale beweging telt (minstens 2,5x zo horizontaal als verticaal, met minimale afstand);
 * begon de beweging verticaal, dan is het scrollen. Een open kaart sluit bij scrollen of bij aanraken van een andere kaart.
 */
@Composable fun SwipeCard(onEdit: () -> Unit, onDelete: () -> Unit, modifier: Modifier = Modifier, deleteLabel: String? = null, content: @Composable () -> Unit) {
    val p = LocalPal.current; val scope = rememberCoroutineScope(); val density = LocalDensity.current
    val me = remember { newId("sw") }
    val offset = remember { Animatable(0f) }
    var width by remember { mutableIntStateOf(1) }
    val reveal = with(density) { 116.dp.toPx() }
    val slop = LocalViewConfiguration.current.touchSlop
    val onEditNow by rememberUpdatedState(onEdit); val onDeleteNow by rememberUpdatedState(onDelete)
    // sluiten bij scrollen of als een andere kaart opengaat
    LaunchedEffect(Unit) { snapshotFlow { Ui.scroll?.value }.collect { if (offset.value != 0f && !offset.isRunning) offset.animateTo(0f, tween(160)) } }
    LaunchedEffect(Unit) { snapshotFlow { Ui.openSwipe }.collect { if (it != me && offset.value != 0f) offset.animateTo(0f, tween(160)) } }
    Box(modifier.onSizeChanged { width = it.width }.pointerInput(Unit) {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false)
            if (Ui.openSwipe != me) Ui.openSwipe = null
            var dx = 0f; var dy = 0f; var dragging = false; var x = offset.value
            while (true) {
                val ev = awaitPointerEvent(); val ch = ev.changes.firstOrNull { it.id == down.id } ?: break
                if (!ch.pressed) break
                if (!dragging && ch.isConsumed) break
                val d = ch.positionChange()
                if (!dragging) {
                    dx += d.x; dy += d.y
                    if (abs(dy) > slop) break                                  // verticaal begonnen: scrollen
                    if (abs(dx) > slop * 2f && abs(dx) > 2.5f * abs(dy)) dragging = true
                }
                if (dragging) { ch.consume(); x = (x + d.x).coerceIn(-reveal * 1.3f, width * 0.6f); val v = x; scope.launch { offset.snapTo(v) } }
            }
            if (dragging) scope.launch {
                when {
                    x < -reveal * 0.5f -> { offset.animateTo(-reveal, tween(160)); Ui.openSwipe = me }       // open: knop "Verwijderen" zichtbaar
                    x > 0.35f * width -> { offset.animateTo(0f, tween(160)); onEditNow() }
                    else -> offset.animateTo(0f, tween(160))
                }
            } else if (offset.value != 0f) scope.launch { offset.animateTo(0f, tween(160)) }           // tik op open kaart = dicht
        }
    }) {
        if (offset.value > 0f) Box(Modifier.matchParentSize().clip(RoundedCornerShape(12.dp)).background(p.acc).padding(horizontal = 18.dp), contentAlignment = Alignment.CenterStart) {
            Text(t("Bewerken", "Edit"), color = p.on, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
        }
        if (offset.value < 0f) Box(Modifier.matchParentSize(), contentAlignment = Alignment.CenterEnd) {
            Box(Modifier.fillMaxHeight().width(108.dp).clip(RoundedCornerShape(12.dp)).background(p.remove)
                .clickable(role = Role.Button) { scope.launch { offset.snapTo(0f) }; Ui.openSwipe = null; onDeleteNow() }
                .semantics { contentDescription = deleteLabel ?: t("Verwijderen", "Delete") }, contentAlignment = Alignment.Center) {
                Text(t("Verwijderen", "Delete"), color = p.onRemove, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
            }
        }
        Box(Modifier.graphicsLayer { translationX = offset.value }) { content() }
    }
}

/**
 * Lijst die je herordent door lang in te drukken en te slepen (sorteren).
 * item krijgt een "handvat"-modifier: lang indrukken daarop start het slepen.
 * onDragAt/onDropAt geven de vingerpositie (in schermcoördinaten) door, bijvoorbeeld om naar een andere categorie te slepen.
 */
@Composable fun <T> ReorderColumn(items: List<T>, key: (T) -> String, onMove: (Int, Int) -> Unit,
                                  onDragAt: ((String, Float) -> Unit)? = null, onDropAt: ((String, Float) -> Boolean)? = null,
                                  item: @Composable (T, Boolean, Modifier) -> Unit) {
    val view = LocalView.current
    var dragKey by remember { mutableStateOf<String?>(null) }
    var acc by remember { mutableFloatStateOf(0f) }; var topAtStart by remember { mutableFloatStateOf(0f) }; var grab by remember { mutableFloatStateOf(0f) }
    var waitLayout by remember { mutableStateOf(false) }
    val tops = remember { mutableStateMapOf<String, Float>() }; val heights = remember { mutableStateMapOf<String, Int>() }
    val latest by rememberUpdatedState(items); val move by rememberUpdatedState(onMove)
    val dragAt by rememberUpdatedState(onDragAt); val dropAt by rememberUpdatedState(onDropAt)
    var edge by remember { mutableIntStateOf(0) }                    // -1 boven, 1 onder: lijst scrolt mee
    val edgePx = with(LocalDensity.current) { 72.dp.toPx() }
    fun checkSwap(k: String) {
        if (waitLayout) return
        val list = latest; val i = list.indexOfFirst { x -> key(x) == k }
        val center = topAtStart + acc + (heights[k] ?: 0) / 2f
        val next = list.getOrNull(i + 1)?.let(key); val prev = list.getOrNull(i - 1)?.let(key)
        if (next != null && center > (tops[next] ?: Float.MAX_VALUE) + (heights[next] ?: 0) / 2f) { waitLayout = true; move(i, i + 1) }
        else if (prev != null && center < (tops[prev] ?: -Float.MAX_VALUE) + (heights[prev] ?: 0) / 2f) { waitLayout = true; move(i, i - 1) }
    }
    LaunchedEffect(dragKey, edge) {
        val k = dragKey ?: return@LaunchedEffect
        while (edge != 0 && dragKey == k) {
            withFrameNanos { }
            val sc = Ui.scroll ?: break
            val moved = sc.dispatchRawDelta(edge * 14f)
            if (moved == 0f) break
            // het gesleepte item blijft vanzelf onder de vinger (zijn zichtbare plek hangt alleen van de vinger af)
            dragAt?.invoke(k, topAtStart + grab + acc); checkSwap(k)
        }
    }
    Column {
        for (it in items) {
            val k = key(it)
            key(k) {
                val dragging = dragKey == k
                Box(Modifier.zIndex(if (dragging) 1f else 0f).onGloballyPositioned { c -> tops[k] = c.positionInRoot().y; heights[k] = c.size.height; if (dragging) waitLayout = false }) {
                    val handle = Modifier.pointerInput(k) {
                        detectDragGesturesAfterLongPress(
                            onDragStart = { off -> dragKey = k; acc = 0f; topAtStart = tops[k] ?: 0f; grab = off.y; waitLayout = false; Feedback.haptic(view) },
                            onDragEnd = {
                                val y = topAtStart + grab + acc
                                dropAt?.invoke(k, y); dragKey = null; acc = 0f; edge = 0
                            },
                            onDragCancel = { dropAt?.invoke(k, Float.NaN); dragKey = null; acc = 0f; edge = 0 },
                            onDrag = { change, d ->
                                change.consume(); acc += d.y
                                val y = topAtStart + grab + acc; dragAt?.invoke(k, y)
                                edge = when { y < edgePx * 2.2f -> -1; y > view.height - edgePx -> 1; else -> 0 }
                                checkSwap(k)
                            })
                    }
                    Box(Modifier.graphicsLayer {
                        // 5.0: tijdens slepen alleen verschuiven: geen schaduw, geen vergroting, geen achtergrond eromheen
                        if (dragging) translationY = acc - ((tops[k] ?: topAtStart) - topAtStart)
                    }) { item(it, dragging, handle) }
                }
            }
        }
    }
}

/** Standaardicoon van een persoon (ook als het toestel een gekozen emoji niet kan tonen). Kiezen: EmojiSheet (Emoji.kt). */
const val DEFAULT_PERSON_ICON = "🌱"

/** Invulveld om een bestaande habit uit Inspiratie te kiezen (geen dubbel exemplaar). */
@Composable fun HabitPicker(exclude: Collection<String>, onPick: (Habit) -> Unit) = Column(Modifier.fillMaxWidth()) {   // resultaten onder het veld, niet erop
    val p = LocalPal.current; val db = AppStore.db
    var q by remember { mutableStateOf("") }
    OutlinedTextField(q, { q = it.take(40) }, Modifier.aboveKeyboard().fillMaxWidth(), singleLine = true, label = { Text(t("Kies een bestaande habit", "Choose an existing habit")) },
        placeholder = { Text(t("Typ om te zoeken", "Type to search")) }, shape = RoundedCornerShape(12.dp),
        trailingIcon = { SpeechMic(q, 40, t("Kies een bestaande habit", "Choose an existing habit")) { q = it } },
        colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = p.acc, unfocusedBorderColor = p.line))
    if (q.isNotBlank()) {
        val matches = db.library().filter { it.id !in exclude && it.name(db.lang).contains(q.trim(), ignoreCase = true) }.take(6)
        if (matches.isEmpty()) Muted(t("Niets gevonden in Habits.", "Nothing found in Habits."), 12.sp, Modifier.padding(top = 4.dp))
        matches.forEach { h ->
            Row(Modifier.fillMaxWidth().padding(top = 4.dp).clip(RoundedCornerShape(10.dp)).background(p.surface).border(1.dp, p.line, RoundedCornerShape(10.dp))
                .clickable(role = Role.Button) { onPick(h); q = "" }.padding(horizontal = 12.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                Body(h.name(db.lang), 14.sp, modifier = Modifier.weight(1f)); Text("+", color = p.acc, fontSize = 18.sp, fontWeight = FontWeight.Bold)
            }
        }
    }
}

/** Categorie-selector als trechter (48dp): neutraal zonder filter, accentkleur met filter. key = tabblad ("today", "insp", "month"). */
@Composable fun FilterButton(key: String) {
    val p = LocalPal.current; val db = AppStore.db; var open by remember { mutableStateOf(false) }
    val filter = Ui.filters[key] ?: ALL
    Box {
        Box(Modifier.size(48.dp).clip(CircleShape).clickable(role = Role.DropdownList) { open = true }
            .semantics { contentDescription = t("Filter", "Filter"); stateDescription = db.categoryName(filter.takeIf { it != ALL }) ?: t("Alles", "All") },
            contentAlignment = Alignment.Center) { SvgPaths(FILTER, 22.dp, if (filter != ALL) p.acc else p.muted, if (filter != ALL) 2.4f else 1.8f) }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            DropdownMenuItem(text = { Text(t("Alles", "All")) }, onClick = { open = false; Ui.filters[key] = ALL })
            db.categories.forEach { c -> DropdownMenuItem(text = { Text((c.emoji?.let { "$it  " } ?: "") + c.name(db.lang)) }, onClick = { open = false; Ui.filters[key] = c.id }) }
        }
    }
}
/** Gekozen categorie als chip met ✕ (wist het filter). Alleen zichtbaar zolang er een filter actief is. */
@Composable fun FilterChip(key: String, modifier: Modifier = Modifier.padding(bottom = 8.dp)) {
    val p = LocalPal.current; val db = AppStore.db
    val filter = Ui.filters[key] ?: ALL
    if (filter != ALL) db.category(filter)?.let { c ->
        Row(modifier.heightIn(min = 32.dp).clip(RoundedCornerShape(50)).background(p.chipBg)
            .clickable(role = Role.Button) { Ui.filters[key] = ALL }.semantics { contentDescription = t("Filter wissen: ${c.name(db.lang)}", "Clear filter: ${c.name(db.lang)}") }
            .padding(start = 12.dp, end = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Text((c.emoji?.let { "$it " } ?: "") + c.name(db.lang), color = p.chipText, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
            Text("  ✕", color = p.chipText, fontSize = 13.sp, fontWeight = FontWeight.Bold)
        }
    }
}

/** 4.9: geen tikanimatie (ripple) in Habits en Inspiratie; vegen, slepen en tikken werken gewoon. */
private object NoIndication : androidx.compose.foundation.IndicationNodeFactory {
    override fun create(interactionSource: androidx.compose.foundation.interaction.InteractionSource): androidx.compose.ui.node.DelegatableNode = object : Modifier.Node() {}
    override fun equals(other: Any?) = other === this
    override fun hashCode() = 7
}
@Composable fun NoTapAnimation(content: @Composable () -> Unit) {
    androidx.compose.runtime.CompositionLocalProvider(androidx.compose.foundation.LocalIndication provides NoIndication, content = content)
}
