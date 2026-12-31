package app.habittracker

import androidx.compose.ui.graphics.compositeOver

import androidx.compose.ui.semantics.liveRegion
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
import kotlinx.coroutines.flow.collectLatest
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.alpha
import androidx.compose.foundation.selection.toggleable
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.addOutline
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
    val tabText: Color = Color(0xFF4A4D52),      // 22 dec (wens van Techpainter): donkergrijs
    val tabDivider: Color = Color(0xFFD3C6B1),
    /** 5.1: compacte uitklapmenu's (mapkeuze, sorteren): achtergrond, dunne rand en scheidingslijn, tint van de gekozen rij, lichte tekst voor "Ongesorteerd". */
    val menuBg: Color = Color(0xFFFAF7F1), val menuLine: Color = Color(0x1F2B2118), val selTint: Color = Color(0xFFECE9E4), val softText: Color = Color(0xFF8C8174),
    /** 5.4: vandaag in de maandkalender zonder afvinking: iets donkerder beige dan de andere dagen. */
    val todayCell: Color = Color(0xFFD3C6B1),
    /** 5.5: knoppen met witte tekst (Opslaan, gekozen keuzes): een donkerdere tint van Hindeloopen blauw, zodat de tekst goed leesbaar blijft. */
    val accBtn: Color = Color(0xFF55738A), val onBtn: Color = Color(0xFFFFFFFF),
    /** 5.5: groen: plusje en vinkje bij personen (Habits-bibliotheek), vinkjes in keuzemenu's, plusje in de icoonkiezer en de handgetekende cirkel. */
    val green: Color = Color(0xFF2E7B46),
    /** 5.5: algemene toevoegknoppen (personen en habits toevoegen): alleen een plusteken, donker beige; wit in de donkere modus. */
    val addPlus: Color = Color(0xFF6A6052),
    /** 5.11 (gelijk aan web, 21 dec): gedempt salie: actief tabblad en het balkje eronder, schakelaars aan, quote- en instellingenknop als ze open zijn. */
    val sage: Color = Color(0xFF6F8F78),
    /** 5.11: de lijn onder de tabbladen en tussen onderdelen in Instellingen: donkerder beige (licht), lichter grijs (donker). */
    val rule: Color = Color(0xFFC9BAA1),
    /** 5.11: verloop over kaarten en balken: licht bovenaan, iets donkerder onderaan (over de kaartkleur heen). */
    val sheenHi: Color = Color(0x24FFFFFF), val sheenLo: Color = Color(0x123C2814),      // 22 dec (wens van Techpainter, gelijk aan web): subtieler (.14 en .07)
    /** 5.11: korte schaduw onder habits, mappen en groepen in Dag. */
    val shadow: Color = Color(0x663C2D19),
)
/**
 * 5.11 (gelijk aan web, 20-21 dec): kaart of balk in de nieuwe stijl: korte schaduw eronder, de vlakkleur met een verloop
 * (licht bovenaan, iets donkerder onderaan) en een dun licht randje bovenaan. Geen rand rondom, behalve [border].
 */
/**
 * 22 dec (wens van Techpainter, gelijk aan web --habit-shadow: 0 2px 3px -1px): een klein, strak schaduwrandje onderaan de kaart.
 * Drie lagen 1, 2 en 3 dp naar beneden, 1 dp smaller aan elke kant; nooit onder de kaart zelf (zoals CSS), zodat een doorzichtige kaart schoon blijft.
 */
fun Modifier.cardShadow(p: Pal, shape: androidx.compose.ui.graphics.Shape): Modifier = this.drawBehind {
    val base = if (p.dark) Color.Black.copy(alpha = .88f) else Color(60 / 255f, 45 / 255f, 25 / 255f, .40f)
    val card = androidx.compose.ui.graphics.Path().apply { addOutline(shape.createOutline(size, layoutDirection, this@drawBehind)) }
    val inset = 1.dp.toPx()
    val small = androidx.compose.ui.graphics.Path().apply { addOutline(shape.createOutline(Size(size.width - 2 * inset, size.height), layoutDirection, this@drawBehind)) }
    clipPath(card, androidx.compose.ui.graphics.ClipOp.Difference) {
        for ((dy, w) in listOf(1f to .5f, 2f to .32f, 3f to .16f)) {
            translate(inset, dy.dp.toPx()) { drawPath(small, base.copy(alpha = base.alpha * w)) }
        }
    }
}

fun Modifier.glassCard(p: Pal, shape: androidx.compose.ui.graphics.Shape, base: Color, border: BorderStroke? = null, shadow: Boolean = true,
                       /** 22 dec: doorzichtig op een foto: de foto wazig erachter (niet bij een kaart ín een andere kaart) */ frost: Boolean = true): Modifier =
    (if (shadow) this.cardShadow(p, shape) else this)
        .clip(shape).then(if (frost && base.alpha < .999f) Modifier.graphicsLayer().frostBehind(p).graphicsLayer() else Modifier).background(base)      /* 22 dec: de inhoud in een eigen laag, zodat scrollen alleen de foto erachter opnieuw tekent (sneller) */
        .background(androidx.compose.ui.graphics.Brush.verticalGradient(listOf(p.sheenHi, p.sheenLo)))
        .drawBehind { drawRect(Color.White.copy(alpha = if (p.dark) .13f else .6f), Offset.Zero, Size(size.width, 1.5f.dp.toPx())) }
        .then(if (border != null) Modifier.border(border, shape) else Modifier)

/** 5.11 (gelijk aan web): schakelaars aan in gedempt salie met een witte knop. */
@Composable fun appSwitchColors(): SwitchColors { val p = LocalPal.current
    return SwitchDefaults.colors(checkedTrackColor = p.sage, checkedThumbColor = Color.White, checkedBorderColor = p.sage,
        uncheckedTrackColor = if (p.dark) Color(0xFF3A3F47) else Color(0xFFE6DED0), uncheckedThumbColor = Color.White, uncheckedBorderColor = if (p.dark) Color(0xFF4A505A) else Color(0xFFD3C6B1)) }
/** 5.5: Hindeloopen blauw, de centrale accentkleur (was turquoise): tabbladen, vinkjes en nieuwe tijden in Dag, accenten. */
val HINDELOOPEN = Color(0xFF7895AC)
val LightPal = Pal(Color(0xFFEFE8DC), Color(0xFFFFFCF5), Color(0xFF2B2620), Color(0xFF4A443C), Color(0xFFE2D8C6),
    HINDELOOPEN, Color(0xFFFFFFFF), Color(0xFF2F7D47), Color(0xFFFFFFFF), Color(0xFFB03F37), Color(0xFFFFFFFF),
    Color(0xFF55738A), Color(0xFFE2D8C6), Color(0xFF5E5446), Color(0x267895AC), Color(0xFF4F6B80), Color(0xFFE8E0D2),
    listOf(HINDELOOPEN, Color(0xFFF2B134), Color(0xFFE4572E), Color(0xFF7BC47F), Color(0xFF6C8CFF)), dark = false, softText = Color(0xFF766B5E))
// 5.11 (gelijk aan web): donker is neutraal grijsblauw in plaats van bruin; de achtergrond is iets lichter dan de kaarten
val DarkPal = Pal(Color(0xFF272B31), Color(0xFF23272D), Color(0xFFEEF1F4), Color(0xFFAEB6C0), Color(0xFF3A3F47),
    HINDELOOPEN, Color(0xFF16191D), Color(0xFF5FC07C), Color(0xFF16191D), Color(0xFFE07A70), Color(0xFF16191D),
    Color(0xFF55738A), Color(0xFF3A3F47), Color(0xFFC3CAD3), Color(0x267895AC), Color(0xFF8FA9BD), Color(0xFF333840),
    listOf(HINDELOOPEN, Color(0xFFF2B134), Color(0xFFE4572E), Color(0xFF7BC47F), Color(0xFF8CA4FF)), dark = true,
    tabText = Color(0xFFD5DBE2), tabDivider = Color(0xFF454B54),
    menuBg = Color(0xFF2A2E35), menuLine = Color(0x1FEEF1F4), selTint = Color(0xFF363B43), softText = Color(0xFF9AA3AD), todayCell = Color(0xFF4A515B),
    addPlus = Color(0xFFFFFFFF), sage = Color(0xFF93B59C), rule = Color(0xFF5E6570),
    sheenHi = Color(0x0DFFFFFF), sheenLo = Color(0x2B000000), shadow = Color(0xE0000000))   // 22 dec: subtieler (.05 en .17)
val LocalPal = staticCompositionLocalOf { LightPal }
/** Handgeschreven lettertype (Caveat, OFL), meegeleverd: alleen voor habitnamen in Vandaag. */
val HandFont = FontFamily(Font(R.font.caveat))
/**
 * 5.6: de twee lettertypen van de dagplanning, met per lettertype een schaalfactor op deze ene plek.
 * "standard" is het lettertype van de rest van de app (het standaardlettertype van Android, meestal Roboto); er komt geen lettertypebestand bij.
 * Roboto heeft een veel grotere x-hoogte dan het handschrift (Caveat), dus bij dezelfde sp-waarde oogt het groter; met 0,76 lijken ze even groot (gemeten op de x-hoogte in de screenshots).
 */
object DayFonts {
    const val HAND = "hand"; const val STANDARD = "standard"
    fun family(font: String): FontFamily = if (font == STANDARD) FontFamily.Default else HandFont
    fun scale(font: String): Float = if (font == STANDARD) 0.76f else 1f
    /** Een bewaarde keuze blijft; "serif" uit 5.5 wordt het standaardlettertype. 30 dec (wens van Techpainter): niets bewaard (een nieuwe
     *  gebruiker) = het handschrift. */
    fun migrate(stored: String?): String = if (stored.isNullOrEmpty() || stored == HAND) HAND else STANDARD
}

@Composable fun AppTheme(content: @Composable () -> Unit) {
    val sys = androidx.compose.foundation.isSystemInDarkTheme()      // donkere modus van Android (ook als de zuinige stand die aanzet)
    SideEffect { Ui.systemDark = sys }                                // voor plekken buiten Compose (bijv. de tijdkiezer)
    val dark = when (AppStore.db.settings.theme) { "dark" -> true; "light" -> false; else -> sys || Ui.powerSave }; val p = if (dark) DarkPal else LightPal
    val scheme = (if (dark) darkColorScheme() else lightColorScheme()).copy(
        primary = p.acc, onPrimary = p.on, secondary = p.acc, onSecondary = p.on, background = p.bg, onBackground = p.ink,
        surface = p.surface, onSurface = p.ink, surfaceVariant = p.surface, onSurfaceVariant = p.muted, outline = p.line,
        surfaceContainer = p.surface, surfaceContainerHigh = p.surface, surfaceContainerHighest = p.surface,
        inverseSurface = p.ink, inverseOnSurface = p.bg, inversePrimary = p.acc)
    CompositionLocalProvider(LocalPal provides p) {
        MaterialTheme(colorScheme = scheme) {
            // 5.5: nergens indruk-, ripple- of schaalfeedback bij tikken (centraal, voor de hele app); het resultaat van een tik is meteen zichtbaar
            @OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
            CompositionLocalProvider(androidx.compose.foundation.LocalIndication provides NoIndication,
                androidx.compose.material3.LocalRippleConfiguration provides null, content = content)
        }
    }
}

/** 5.5: "geen indicatie": een tik tekent niets extra's (geen ripple, geen grijze laag, geen schaal). */
object NoIndication : androidx.compose.foundation.IndicationNodeFactory {
    override fun create(interactionSource: androidx.compose.foundation.interaction.InteractionSource): androidx.compose.ui.node.DelegatableNode =
        object : Modifier.Node() {}
    override fun equals(other: Any?) = other === this
    override fun hashCode() = 0
}

/** Tekst uit de Android-resources (values / values-nl) in de taal van de app, niet die van het systeem. */
@Composable fun str(id: Int): String {
    val ctx = LocalContext.current; val lang = AppStore.db.lang
    return remember(lang, id) { langRes(ctx, lang).getString(id) }
}
fun langRes(ctx: Context, lang: String): android.content.res.Resources =
    ctx.createConfigurationContext(android.content.res.Configuration(ctx.resources.configuration).apply { setLocale(I18n.locale(lang)) }).resources


/* ---------------- gedeelde toestand ---------------- */

object Ui {
    /** 5.5: handgetekende groene cirkel om een tabnaam: [circleTab] = welk tabblad (0 = Dag, 1 = Habits), [circleSeq] telt op bij elke trigger. */
    var circleTab by mutableIntStateOf(0)
    var circleSeq by mutableIntStateOf(0)
    /** 5.5: cirkel om Dag (habit vanuit Habits in de planning) of om Habits (habit vanuit een persoon in de bibliotheek). Niet bij gewone navigatie. */
    fun circle(tab: Int) { circleTab = tab; circleSeq++ }
    /**
     * 5.6: één centrale melding onder de tabbladen. Elke nieuwe tekst start de timer opnieuw (de vorige verdwijnt niet te vroeg en
     * valt er niet overheen); na [fbMs] fadet hij weg en schuift de rest soepel terug. Lege tekst = meteen weg.
     */
    private var fbText by mutableStateOf("")
    var fbSeq by mutableIntStateOf(0); private set
    var fbMs = FB_MS; private set
    var fb: String get() = fbText
        set(v) { fbText = v; fbMs = FB_MS; fbSeq++ }
    /** Melding met een eigen duur (regenboogstand: 2 s). */
    fun say(text: String, ms: Long) { fb = text; fbMs = ms }
    const val FB_MS = 3000L
    /** Toegankelijkheid: met TalkBack e.d. langer zichtbaar (aanbevolen duur van Android). Gezet door het hoofdscherm. */
    var a11y: androidx.compose.ui.platform.AccessibilityManager? = null
    fun showMs(ms: Long, controls: Boolean = false) = a11y?.calculateRecommendedTimeoutMillis(ms, containsIcons = false, containsText = true, containsControls = controls) ?: ms
    /**
     * 5.6: melding onderin (met eventueel "Ongedaan maken"): een nieuwe vervangt de vorige meteen, en hij blijft [ms] staan.
     * Geeft true als op de actie is getikt.
     */
    suspend fun toast(text: String, action: String? = null, ms: Long = FB_MS): Boolean = kotlinx.coroutines.coroutineScope {
        if (fb.isNotEmpty()) fb = ""                      // 22 dec: nooit twee meldingen onderin over elkaar
        snack.currentSnackbarData?.dismiss()
        val timer = launch { kotlinx.coroutines.delay(showMs(ms, action != null)); snack.currentSnackbarData?.takeIf { it.visuals.message == text }?.dismiss() }
        val r = snack.showSnackbar(text, action, duration = SnackbarDuration.Indefinite)
        timer.cancel(); r == SnackbarResult.ActionPerformed
    }
    /** 5.6: verhoogt bij "Reset naar standaard": het hoofdscherm gaat dan terug naar Dag, zoals bij het eerste gebruik. */
    var resetSeq by mutableIntStateOf(0)
    /** 5.6 (F3): schermtoestand terug naar het begin (filters, open personen en categorieën, gekozen dag, open venster of balk). */
    fun resetState() {
        clearHabitFilter(); openPersons.clear(); open.clear()
        day = null; openSwipe = null; taskEdit = null; overlay = null; bottomBar = null; fb = ""
        snack.currentSnackbarData?.dismiss(); resetSeq++
    }
    /** Zuinige stand van de telefoon (live bijgewerkt via ACTION_POWER_SAVE_MODE_CHANGED). */
    var powerSave by mutableStateOf(false)
    /** Donkere modus van Android zelf (Instellingen > Display > Donker thema), bijgewerkt door AppTheme. */
    var systemDark by mutableStateOf(false)
    /** Weergave: Automatisch = volgt Android (donkere modus of zuinige stand = donker); Licht = beige; Donker = donker. */
    fun isDark(): Boolean = when (AppStore.db.settings.theme) { "dark" -> true; "light" -> false; else -> systemDark || powerSave }
    var askNotifPermission: () -> Unit = {}
    /** 5.10: opent Instellingen (bijv. vanuit de regel over gepauzeerde categorieën bovenaan Dag). */
    var openSettings: () -> Unit = {}
    /** 5.12: naar een tab (0 Dag, 1 Habits, 2 Inspiratie, 3 Voortgang). */
    var openTab: (Int) -> Unit = {}
    val snack = SnackbarHostState()
    /** Scope van het hoofdscherm (voor de snackbar met "Ongedaan maken" vanuit gewone functies). */
    var scope: kotlinx.coroutines.CoroutineScope? = null
    /** 5.13 (gelijk aan web): één gecombineerd filter (mappen), gedeeld door Dag, Habits en Voortgang. Leeg = alles. */
    var hf by mutableStateOf(HabitFilter())
    fun toggleHabitFilter(kind: String, id: String) {
        hf = if (kind == "cat") hf.copy(cats = if (id in hf.cats) hf.cats - id else hf.cats + id)
             else hf.copy(folders = if (id in hf.folders) hf.folders - id else hf.folders + id)
    }
    /** [status] false: laat de keuze Actief of Gepauzeerd staan. */
    fun clearHabitFilter(status: Boolean = true) { hf = HabitFilter(); if (status) habitStatus = "" }
    /** Een verwijderde map uit het filter halen. */
    fun dropFolderFilter(id: String) { if (id in hf.folders) hf = hf.copy(folders = hf.folders - id) }
    /** Habits en Voortgang: alleen actieve of alleen gepauzeerde habits ("" = alles). Werkt samen met de mappen. */
    var habitStatus by mutableStateOf("")
    fun toggleHabitStatus(s: String) { habitStatus = if (habitStatus == s) "" else s }
    /** Welke persoon in Dagritmes opengeklapt is (blijft bewaard bij wisselen van tabblad). */
    /** 5.6: welke personen in Inspiratie zijn uitgeklapt; meerdere tegelijk, elk los in en uit te klappen. */
    val openPersons = mutableStateListOf<String>()
    /** 5.13 (gelijk aan web, 19 dec): één persoon tegelijk open; een andere openen sluit de vorige. */
    fun setPersonOpen(id: String, on: Boolean) { if (on) { openPersons.clear(); openPersons += id } else openPersons.remove(id) }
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
    /** 22 dec: de scrollende inhoud zelf (voor plekken die niet van de scrollstand afhangen) */
    var content: androidx.compose.ui.layout.LayoutCoordinates? = null
    /** Neerzetplek (index) van de sleep die nu bezig is; dezelfde berekening als het lijntje. Voor de tests. */
    var dragTarget: Int? = null
    /** Welke taak open staat om te bewerken ("new" = de invoerregel voor een nieuwe taak). */
    var taskEdit by mutableStateOf<String?>(null)
    /** Bewaar, plan meldingen opnieuw, en teken bij. */
    /**
     * 22 dec (wens van Techpainter: minder sloom): eerst het scherm bijwerken, de meldingen pas daarna en samengevoegd herplannen
     * (een paar tikken achter elkaar = één keer herplannen). In tests meteen, zoals voorheen.
     */
    fun commit(ctx: Context) {
        AppStore.saveSoon(); AppStore.bump()
        if (android.os.Build.FINGERPRINT == "robolectric") { Reminders.herplanMeldingen(ctx); return }
        val app = ctx.applicationContext
        replan.removeCallbacksAndMessages(null); replan.postDelayed({ Reminders.herplanMeldingen(app) }, 400)
    }
    private val replan = android.os.Handler(android.os.Looper.getMainLooper())
    fun resetFilters(categoryId: String) { if (categoryId in hf.cats) hf = hf.copy(cats = hf.cats - categoryId) }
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
fun Modifier.scrollToTopOnFocus(margin: Dp = SEARCH_GAP, key: Any? = null): Modifier = composed {
    var focused by remember { mutableStateOf(false) }
    val box = remember { arrayOfNulls<androidx.compose.ui.layout.LayoutCoordinates>(1) }
    val density = LocalDensity.current; val ime = WindowInsets.ime.getBottom(density); val m = safeTopPx() + with(density) { margin.toPx() }
    LaunchedEffect(focused, ime, key) {
        if (!focused) return@LaunchedEffect
        kotlinx.coroutines.delay(60)
        val c = box[0]?.takeIf { it.isAttached } ?: return@LaunchedEffect
        val top = c.localToRoot(androidx.compose.ui.geometry.Offset.Zero).y; val vp = Ui.viewport ?: return@LaunchedEffect
        // 30 dec: het veld komt net onder de vaste tabbalk (de zoekrij zelf blijft niet staan), anders bovenaan
        val target = searchRowTarget(density.density) ?: (vp.top + m)
        val delta = top - target
        if (kotlin.math.abs(delta) > 1f) Ui.scroll?.animateScrollBy(delta)
    }
    androidx.compose.runtime.DisposableEffect(Unit) { onDispose { Sticky.searchFocus = false } }
    this.onGloballyPositioned { box[0] = it }.onFocusChanged { focused = it.isFocused || it.hasFocus; Sticky.searchFocus = focused }
}

/** 5.9 (2.2): vaste marge onder statusbalk en cameragat voor de zoekbalken. */
val SEARCH_GAP = 8.dp
/** Hoogte van statusbalk of cameragat (de grootste), in px. */
@Composable fun safeTopPx(): Float {
    val d = LocalDensity.current
    return maxOf(WindowInsets.statusBars.getTop(d), WindowInsets.displayCutout.getTop(d)).toFloat()
}

/**
 * 5.9 (2.2): de zoekrij blijft bij scrollen vastzitten op dezelfde hoogte in elk scherm: net onder statusbalk en cameragat
 * (systeeminsets) plus [SEARCH_GAP]. Werkt in de ene scrollende kolom van de app: de rij schuift mee tot die hoogte en blijft
 * daar staan (verschoven in de tekenlaag, zonder opnieuw op te bouwen), met de achtergrondkleur erachter.
 */
/**
 * 30 dec (wens van Techpainter): Tabs en bovenkant vastzetten. Per toestel (device-ui), niet in de export, zodat het exportformaat gelijk
 * blijft aan web. Standaard aan.
 */
object TopPin {
    private const val KEY = "flag-sticky-top"
    var on by androidx.compose.runtime.mutableStateOf(true); private set
    private var loaded = false
    fun load(ctx: android.content.Context) { if (loaded) return; loaded = true; on = ctx.applicationContext.getSharedPreferences("device-ui", android.content.Context.MODE_PRIVATE).getBoolean(KEY, true) }
    fun set(ctx: android.content.Context, v: Boolean) { on = v; loaded = true; ctx.applicationContext.getSharedPreferences("device-ui", android.content.Context.MODE_PRIVATE).edit().putBoolean(KEY, v).apply() }
    /** alleen voor tests: opnieuw inlezen */
    fun reset() { loaded = false; on = true }
}
/** 22 dec: hoogte van de vaste tabbalk en de onderkant van de vaste zoekrij (px, in het venster), voor stickyTop en het springen. */
object Sticky { var tabH by androidx.compose.runtime.mutableFloatStateOf(0f)
    /** onderkant van de vaste zoekrij (zonder treffers) op het scherm, px */
    var searchBottom by androidx.compose.runtime.mutableFloatStateOf(0f)
    /** hoogte van de datumregel bovenaan, die bij scrollen samen met de tabbalk blijft staan */
    var headH by androidx.compose.runtime.mutableFloatStateOf(0f)
    /** 22 dec: hoogte van de quote onder de datumregel (0 als hij dicht is); hij hoort bij het vaste blok */
    var quoteH by androidx.compose.runtime.mutableFloatStateOf(0f)
    /** plek van de tabbalk in de inhoud bij scrollstand 0 (px, t.o.v. het venster) en de hoogte waarop hij blijft staan */
    var tabTop by androidx.compose.runtime.mutableFloatStateOf(Float.NaN); var tabLimit = 0f
    var searchOn by androidx.compose.runtime.mutableIntStateOf(0)
    /** 22 dec (Techpainter): in Instellingen blijven datumregel en tabs niet staan, zodat je bovenaan de instellingen ziet.
     *  30 dec (Techpainter): ook niet als Tabs en bovenkant vastzetten uit staat. */
    var off by androidx.compose.runtime.mutableStateOf(false)
    /** 30 dec (Techpainter): de zoekrij scrolt mee en blijft alleen staan zolang er tekst in de zoekbalk staat */
    var searching by androidx.compose.runtime.mutableStateOf(false)
    /** 30 dec: ook zolang het zoekveld actief is (je gaat typen), zodat de zoekrij niet onder de tabs verdwijnt */
    var searchFocus by androidx.compose.runtime.mutableStateOf(false)
    /** 30 dec (Techpainter: te veel haperingen): de zoekrij blijft nooit meer staan; hij scrolt altijd gewoon mee */
    fun searchHolds(): Boolean = false
    /** plek van de vaste zoekrij in de inhoud (bij scrollstand 0) en de hoogte waarop hij blijft staan, px */
    var searchNat = 0f; var searchLimit = 0f
    /**
     * 22 dec (wens van Techpainter): tijdens het zoeken liggen de treffers nooit over de lijst heen: staat de zoekrij vast (je was naar
     * beneden gescrold), dan scrolt de lijst terug tot de zoekrij weer op zijn eigen plek staat; de treffers duwen de lijst dan omlaag.
     */
    suspend fun searchInFlow() {
        val sc = Ui.scroll ?: return; val target = (searchNat - searchLimit).coerceAtLeast(0f).toInt()
        if (sc.value > target) sc.animateScrollTo(target)
    }
    /** hoogte van alleen de zoekrij zelf (zonder de treffers eronder), zodat het laagje erachter niet meerekt als de treffers openklappen */
    var rowH by androidx.compose.runtime.mutableFloatStateOf(0f)
    /** 30 dec: onderkant van de zoekbalk binnen de zoekrij (zonder treffers), px */
    var searchRowOff = 0f
    fun tabsStuck(scroll: Int): Boolean = !off && !tabTop.isNaN() && tabTop - scroll < tabLimit + 0.5f }
/**
 * [tabs] = de tabbalk (blijft onder de datumregel staan); [header] = de datumregel zelf (blijft bovenaan, onder statusbalk en cameragat);
 * anders een zoekrij die net onder de vaste tabbalk blijft staan.
 * 22 dec (wens van Techpainter): het hele bovenste blok (datumregel en tabs) blijft bij scrollen staan.
 */
fun Modifier.stickyTop(tabs: Boolean = false, header: Boolean = false, quote: Boolean = false, searching: Boolean = false): Modifier = composed {
    val p = LocalPal.current; val d = LocalDensity.current
    // 22 dec (wens van Techpainter): het blok staat net onder de statusbalk en het cameragat (bijv. Pixel), zonder extra ruimte;
    // daaronder de datumregel, de tabbalk en de zoekrij
    // 22 dec (Techpainter): iets hoger, een klein stukje onder de statusbalk in (de systeemiconen houden hun ruimte)
    val top0 = maxOf(0f, safeTopPx() - with(d) { TOP_LIFT.toPx() })
    // 22 dec (Techpainter): de quote hoort bij het vaste blok: open je hem verder naar beneden, dan verschijnt hij onder de datumregel en
    // schuiven de tabs en de zoekrij eronder mee, zonder dat er iets van eronder doorheen komt
    // 22 dec (Techpainter: bij het in- en uitklappen van de quote kwam er soms iets doorheen): de hoogte wordt pas bij het tekenen bepaald,
    // in hetzelfde beeld als de nieuwe maat van de quote (niet een beeld later bij het opnieuw opbouwen)
    fun lim(): Float = when { header -> top0; quote -> top0 + Sticky.headH; tabs -> top0 + Sticky.headH + Sticky.quoteH; Sticky.off -> top0; else -> top0 + Sticky.headH + Sticky.quoteH + Sticky.tabH }      // direct onder de tabbalk (die heeft zelf al ruimte onderaan): zo springt de rij niet
    val natural = remember { floatArrayOf(Float.NaN, 0f) }        // plek in de inhoud bij scrollstand 0, t.o.v. de bovenkant van het venster, en x op het scherm
    // 22 dec (Techpainter: de bovenkant zag er na het opstarten raar uit): de plek wordt gemeten in de scrollende inhoud zelf (los van de
    // scrollstand), en opnieuw bij elke beeldwissel, zodat een herstelde scrollstand bij het opstarten geen verkeerde plek meer geeft
    val me = remember { arrayOfNulls<androidx.compose.ui.layout.LayoutCoordinates>(1) }
    // als staat, zodat de verschuiving opnieuw berekend wordt zodra de plek bekend is (ook als de scrollstand niet meer verandert)
    val natState = remember { androidx.compose.runtime.mutableFloatStateOf(Float.NaN) }
    fun nat(): Float { val c = me[0]?.takeIf { it.isAttached } ?: return natural[0]; val cc = Ui.content?.takeIf { it.isAttached } ?: return natural[0]
        return cc.localPositionOf(c, Offset.Zero).y.also { natural[0] = it } }
    // 22 dec: staat er een vaste zoekrij onder de tabbalk, dan loopt het laagje van de tabbalk niet over het zoekveld heen
    val search = !tabs && !header && !quote
    if (search) androidx.compose.runtime.DisposableEffect(Unit) { Sticky.searchOn++; onDispose { Sticky.searchOn--; Sticky.searching = false } }
    if (search) SideEffect { Sticky.searching = searching }
    // blijft dit deel nu staan? (de zoekrij alleen tijdens het zoeken; staat het blok niet vast, dan staat hij bovenaan)
    fun holds(): Boolean = if (search) Sticky.searchHolds() else !Sticky.off
    this.zIndex(if (header) 7f else if (quote) 6.5f else if (tabs) 6f else 5f)
        .onGloballyPositioned { c -> me[0] = c; val r = c.positionInRoot(); natural[0] = r.y + (Ui.scroll?.value ?: 0) - (Ui.viewport?.top ?: 0f); natural[1] = r.x
            val limit = lim(); nat(); if (!(natural[0].isNaN()) && !(kotlin.math.abs(natural[0] - natState.floatValue) <= .5f)) natState.floatValue = natural[0]
            if (tabs) { Sticky.tabTop = natural[0]; Sticky.tabLimit = limit } }
        .graphicsLayer { natState.floatValue; val limit = lim(); val y = nat() - (Ui.scroll?.value ?: 0); if (tabs && !y.isNaN() && kotlin.math.abs(natural[0] - Sticky.tabTop) > .5f) Sticky.tabTop = natural[0]; translationY = if (y.isNaN() || !holds()) 0f else maxOf(0f, limit - y)
            if (tabs) Sticky.tabLimit = limit
            if (search) { Sticky.searchNat = natural[0]; Sticky.searchLimit = limit; Sticky.searchRowOff = rowBottom(size.height, d); val sb = (Ui.viewport?.top ?: 0f) + (if (y.isNaN()) limit else if (holds()) maxOf(limit, y) else y) + rowBottom(size.height, d); if (kotlin.math.abs(sb - Sticky.searchBottom) > .5f) Sticky.searchBottom = sb } }
        // 22 dec (wens van Techpainter): zodra het blok blijft staan (je scrolt naar beneden) wazig glas erachter: de geblurde foto met een
        // lichte tint (zonder foto de achtergrondkleur). Met een zoekrij loopt het door tot onder die rij, anders tot het lijntje onder de
        // tabs; daar een korte, zachte uitloop. De drie delen sluiten precies op elkaar aan.
        .drawBehind {
            val sc = Ui.scroll?.value ?: 0; natState.floatValue; val limit = lim()
            if (!holds()) return@drawBehind
            val y = nat() - sc; if (y.isNaN()) return@drawBehind
            // de datumregel staat al op zijn plek: zijn laagje komt op zodra je scrolt
            val stuck = (if (header) sc / 12.dp.toPx() else (limit - y) / 12.dp.toPx()).coerceIn(0f, 1f); if (stuck <= 0f) return@drawBehind
            val origin = Offset(natural[1], (Ui.viewport?.top ?: 0f) + maxOf(limit, y))
            val short = FROST_FADE.toPx(); val line = TAB_PAD.toPx()
            val soft = FROST_SOFT.toPx()
            val seam = 1.5f      // 22 dec: de delen overlappen een fractie, zodat er geen dun lijntje tussen valt
            val below = FROST_BELOW.toPx(); val wide = FROST_WIDE.toPx()
            when {
                header -> drawFrost(p, origin, -origin.y, size.height + seam, if (Sticky.tabsStuck(sc)) 0f else short, stuck)
                quote -> drawFrost(p, origin, -seam, size.height + seam, 0f, stuck)
                // 22 dec (Techpainter): zonder zoekbalk houdt het glas op bij het lijntje, met een zachte overgang die daar eindigt;
                // met zoekbalk loopt het door en houdt het precies op bij de onderkant van de zoekbalk
                tabs -> if (Sticky.searchOn > 0 && Sticky.searchHolds()) drawFrost(p, origin, -seam, size.height + seam, 0f, stuck) else drawFrost(p, origin, -seam, size.height - line + TABS_END.toPx() - FROST_TABS.toPx(), FROST_TABS.toPx(), stuck)      // 22 dec (Techpainter): een zachte rand iets onder de tabbalk
                // 22 dec (Techpainter): iets voorbij de zoekbalk, met een brede zachte overgang, zodat zoekbalk en habits duidelijk gescheiden zijn
                // 30 dec: staat het bovenste blok niet vast, dan loopt het glas achter de zoekrij door tot de bovenkant van het scherm
                else -> drawFrost(p, origin, if (Sticky.off) -origin.y else -seam, rowBottom(size.height, this) + below, wide, stuck)
            }
        }
}
/** korte uitloop onder het glas */
val FROST_FADE = 10.dp
/** 22 dec (Techpainter): zachte, langere overgang onderaan het glas, die precies bij het lijntje of de onderkant van de zoekbalk ophoudt */
val FROST_SOFT = 22.dp
/** 22 dec (Techpainter): het glas loopt zoveel voorbij de onderkant van de zoekbalk door, en vervaagt daarna over een brede rand */
val FROST_BELOW = 2.dp
val FROST_WIDE = 10.dp      // 22 dec (Techpainter): kort onder de zoekbalk, zodat de treffers geen verloop over zich krijgen      // 22 dec (Techpainter): de rand stopt eerder onder de zoekbalk
/**
 * zachte overgang die bij het lijntje onder de tabs eindigt (zonder zoekbalk); 31 dec (Techpainter, voorstel 1): wijder, minder abrupt.
 * 31 dec (Techpainter: het verloop mag net onder de tabs stoppen, zonder haarstreepje): even lang als [TABS_END], zodat het glas tot de
 * onderkant van de tabbalk dicht is (de balk ligt helemaal op glas, niet deels op de scherpe foto) en daarna in 6 dp zacht uitloopt.
 */
val FROST_TABS = 6.dp
/**
 * 30 dec (Techpainter): zonder zoekbalk houdt het glas (met zijn zachte rand) zoveel onder de tabbalk op: net eronder.
 * 31 dec (Techpainter: een dun haarlijntje net onder de tabs zodra je scrolt): de zachte rand begon 7 dp boven de onderkant van de
 * tabbalk, zodat de inhoud door het onderste deel van de (doorschijnende) balk scheen en het randje van de balk als een lijntje over
 * die inhoud lag. Nu is het glas tot net onder de balk dicht en loopt het daarna in 8 dp zacht uit.
 * 31 dec (Techpainter, voorstel 1): iets eerder klaar (6 dp onder de balk) met een wijdere uitloop van 14 dp; het lichte randje van de
 * balk loopt onderaan weg, zodat er geen lijntje meer over de inhoud ligt.
 */
val TABS_END = 6.dp
/** 22 dec (Techpainter): het bovenste blok staat zoveel hoger dan de onderkant van de statusbalk */
val TOP_LIFT = 12.dp      // 22 dec (Techpainter): nog iets hoger, met ruimte onder de systeemiconen
/** ruimte onder het lijntje van de tabbalk */
val TAB_PAD = 10.dp
/** onderkant van de zoekrij zelf (zonder treffers), met een klein randje */
private fun rowBottom(h: Float, d: androidx.compose.ui.unit.Density): Float =
    with(d) { if (Sticky.rowH > 0f && Sticky.rowH < h) Sticky.rowH else h - 8.dp.toPx() }      // 22 dec: precies de onderkant van de zoekbalk

/**
 * 22 dec (wens van Techpainter): zachte gloed zonder banding: een ovale radiale overgang met veel tussenstappen (vloeiend aflopend,
 * (1 - t²)²) en dithering, zodat er geen zichtbare ringen in de rand ontstaan. [clip] beperkt de gloed (bijv. tot boven het lijntje).
 */
fun androidx.compose.ui.graphics.drawscope.DrawScope.softGlow(center: Offset, rx: Float, ry: Float, color: Color, alpha: Float,
                                                              clip: androidx.compose.ui.geometry.Rect? = null) {
    if (alpha <= 0f || rx <= 0f || ry <= 0f) return
    val n = 16
    val stops = FloatArray(n + 1) { it / n.toFloat() }
    val cols = IntArray(n + 1) { i -> val t = stops[i]; val k = (1f - t * t).let { it * it }; color.copy(alpha = (alpha * k).coerceIn(0f, 1f)).toArgb() }
    val sh = android.graphics.RadialGradient(0f, 0f, 1f, cols, stops, android.graphics.Shader.TileMode.CLAMP)
    sh.setLocalMatrix(android.graphics.Matrix().apply { setScale(rx, ry); postTranslate(center.x, center.y) })
    val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply { shader = sh; isDither = true }
    drawIntoCanvas { cv ->
        val nc = cv.nativeCanvas; nc.save()
        clip?.let { nc.clipRect(it.left, it.top, it.right, it.bottom) }
        nc.drawOval(center.x - rx, center.y - ry, center.x + rx, center.y + ry, paint); nc.restore()
    }
}

/** 22 dec: markeert de zoekrij zelf (veld en knoppen) binnen een vaste zoekrij met treffers eronder. */
fun Modifier.stickyRow(): Modifier = composed {
    androidx.compose.runtime.DisposableEffect(Unit) { onDispose { Sticky.rowH = 0f } }
    this.onSizeChanged { Sticky.rowH = it.height.toFloat() }
}

/**
 * 22 dec (Techpainter: zoeken was traag): de grote lijst filtert pas als je even stopt met typen; leegmaken werkt meteen.
 * [read] wordt buiten de compositie gelezen, zodat het scherm zelf niet bij elke letter opnieuw opbouwt.
 */
@Composable fun debounced(ms: Long = 90, read: () -> String): String {
    var v by remember { mutableStateOf(read()) }
    LaunchedEffect(Unit) {
        androidx.compose.runtime.snapshotFlow(read).collectLatest { n -> if (n.isBlank() || ms <= 0 || android.os.Build.FINGERPRINT == "robolectric") v = n else { kotlinx.coroutines.delay(ms); v = n } }
    }
    return v
}
/** Een eigen herteken-bereik: wat hierin gelezen wordt, bouwt alleen dit stuk opnieuw op. */
@Composable fun Scoped(content: @Composable () -> Unit) { content() }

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
    val c = hex?.let { freshHex(it) }?.toLongOrNull(16)?.let { Color(0xFF000000 or it) } ?: return null
    if (!p.dark) return c
    val r = c.red; val g = c.green; val b = c.blue
    val max = maxOf(r, g, b); val min = minOf(r, g, b); val l = (max + min) / 2f; val d = max - min
    val s = if (d == 0f) 0f else d / (1f - kotlin.math.abs(2f * l - 1f))
    val h = when { d == 0f -> 0f; max == r -> 60f * (((g - b) / d) % 6f); max == g -> 60f * ((b - r) / d + 2f); else -> 60f * ((r - g) / d + 4f) }.let { if (it < 0f) it + 360f else it }
    // zo licht mogelijk (goed te zien), maar altijd met genoeg contrast voor de lichte tekst (minstens 4,6 : 1)
    val sat = (0.16f + 0.38f * s).coerceAtMost(0.48f)      // 5.11 (gelijk aan web): voller dan vroeger, maar niet fel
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
/** Namen van de pasteltinten (voor de schermlezer); nieuwe tinten via hun oude naam. */
private val OLD_BY_FRESH = FRESH.entries.associate { (o, n) -> n to o }
fun pastelName(hex: String): String = when (OLD_BY_FRESH[freshHex(hex)] ?: hex) {
    "F6D6DC" -> tr("pink"); "F8D0C8" -> tr("coral"); "FADCC6" -> tr("peach"); "F3E3C3" -> tr("sand")
    "F7EBB5" -> tr("yellow"); "E6F0B8" -> tr("lime"); "E3E7CC" -> tr("sage"); "D3ECD9" -> tr("mint")
    "C9ECE6" -> tr("aqua"); "CFE4F4" -> tr("blue"); "CDD6F4" -> tr("cornflower"); "D8D2F4" -> tr("lavender")
    "E0D6F2" -> tr("lilac"); "F2D9EC" -> tr("orchid"); "E4E1DC" -> tr("stone")
    "EBD8C8" -> tr("latte"); "DCEBC5" -> tr("pistachio"); "C6E5DA" -> tr("seafoam"); "DCD8E6" -> tr("lilac_grey"); else -> hex
}
/** Achtergrond van een habitkaart: de kleur van zijn map, anders het gewone kaartvlak. */
/** 5.13 (gelijk aan web): een gekleurde habit is de mapkleur (0,85, volgt "Kaarten en balkjes"); zonder kleur de kaartkleur. Het verloop komt van [glassCard]. */
@Composable fun habitBg(h: Habit): Color { val p = LocalPal.current; return pastel(AppStore.db.habitColor(h), p)?.let { colorFill(it) } ?: p.surface }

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
            .semantics { contentDescription = tr("folder_colour") + (value?.let { pastelName(it) } ?: tr("none")) }, contentAlignment = Alignment.Center) {
            Dot(value, 30.dp, false)
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            FlowRow(Modifier.widthIn(max = 280.dp).padding(horizontal = 10.dp, vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(4.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                (listOf<String?>(null) + PASTELS).forEach { hex ->
                    Box(Modifier.size(48.dp).clip(CircleShape).clickable(role = Role.Button) { onChange(hex); open = false }
                        .semantics { contentDescription = hex?.let { pastelName(it) } ?: tr("no_colour"); if (hex == value) stateDescription = tr("selected_2") },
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
fun dayLetters(lang: String): List<String> = trl(lang, "day_letters").split(",")
/** Compacte planning: "08:00 · ma wo vr", "elke dag", "09:30 · werkdagen"; zonder dagen: "08:00" of "". */
fun planLabel(h: Habit, lang: String): String {
    val d = h.days.sorted()
    val days = when {
        d.size == 7 -> trl(lang, "every_day")
        d == listOf(1, 2, 3, 4, 5) -> trl(lang, "plan_weekdays")
        d == listOf(6, 7) -> trl(lang, "weekend")
        else -> d.joinToString(" ") { dayLetters(lang)[it - 1].lowercase() }
    }
    // 12-2026: zonder dagen alleen de tijd (of leeg), geen losse " · "
    return listOfNotNull(h.time, days).filter { it.isNotEmpty() }.joinToString(" · ")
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
// 5.12 (gelijk aan web): kalender met v-tje (dagknoppen bij alle habits), pauze en afspelen (map pauzeren)
val CAL_DAYS = listOf("M5.5 5.5h13a2 2 0 0 1 2 2v11a2 2 0 0 1-2 2h-13a2 2 0 0 1-2-2v-11a2 2 0 0 1 2-2z", "M3.5 10h17", "M8 3.5v4", "M16 3.5v4", "M9 14l3 3 3-3")
val PAUSE = listOf("M9 6.5v11", "M15 6.5v11")
val PLAY = listOf("M8.5 6v12l9.5-6z")
val CAL_ICON = listOf("M5.5 5.5h13a2 2 0 0 1 2 2v11a2 2 0 0 1-2 2h-13a2 2 0 0 1-2-2v-11a2 2 0 0 1 2-2z", "M3.5 10h17", "M8 3.5v4", "M16 3.5v4")
/** 4.9: sorteericoon (drie streepjes, steeds korter) en chevron omlaag. */
val SORT = listOf("M4 7h16", "M4 12h11", "M4 17h6")
/** 5.7: persoon met plus (nieuwe persoon toevoegen). */
val USER_PLUS = listOf("M8 7a4 4 0 1 0 8 0a4 4 0 0 0 -8 0", "M16 19h6", "M19 16v6", "M6 21v-2a4 4 0 0 1 4 -4h4")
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
@Composable fun Btn(text: String, primary: Boolean = false, enabled: Boolean = true, modifier: Modifier = Modifier, danger: Boolean = false, small: Boolean = false, onClick: () -> Unit) {
    val p = LocalPal.current
    val src = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
    val pressed by src.collectIsPressedAsState()
    // tekstkleur altijd uit het thema: ook uitgeschakeld en ingedrukt minimaal 4,5:1
    // 5.8: danger = rustig rood (rode tekst, lichtrode rand en vulling), voor opschoonknoppen
    val bg = when { !enabled -> p.disabledBg; primary -> p.accBtn; danger -> p.remove.copy(alpha = if (pressed) .14f else .07f).compositeOver(p.surface); pressed -> p.line; else -> p.surface }
    val fg = when { !enabled -> p.disabledFg; primary -> p.onBtn; danger -> p.remove; else -> p.ink }
    // 22 dec: [small] = compacte knop op één regel (36 hoog), bijvoorbeeld onder de achtergrondvakjes
    Box(modifier.heightIn(min = if (small) 36.dp else 48.dp).clip(RoundedCornerShape(10.dp)).background(bg)
        .border(1.dp, if (primary && enabled) bg else if (danger && enabled) p.remove.copy(alpha = .35f) else p.line, RoundedCornerShape(10.dp))
        .clickable(interactionSource = src, indication = null, enabled = enabled, role = Role.Button, onClick = onClick).padding(horizontal = if (small) 12.dp else 14.dp, vertical = if (small) 6.dp else 10.dp),
        contentAlignment = Alignment.Center) {
        Text(text, color = fg, fontSize = if (small) 13.sp else 14.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center, maxLines = if (small) 1 else Int.MAX_VALUE, softWrap = !small)
    }
}
@Composable fun Chip(text: String, selected: Boolean, onClick: () -> Unit) {
    val p = LocalPal.current
    Box(Modifier.heightIn(min = 40.dp).clip(RoundedCornerShape(10.dp)).background(if (selected) p.accBtn else p.surface)
        .border(1.dp, if (selected) p.accBtn else p.line, RoundedCornerShape(10.dp))
        .clickable(role = Role.RadioButton, onClick = onClick).semantics { contentDescription = text + if (selected) ", ${tr("selected_2")}" else "" }
        .padding(horizontal = 12.dp, vertical = 8.dp), contentAlignment = Alignment.Center) {
        Text(text, color = if (selected) p.onBtn else p.ink, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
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
        .semantics { stateDescription = if (selected) tr("selected_2") else tr("not_selected") }.padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically) {
        RadioButton(selected = selected, onClick = onClick, colors = RadioButtonDefaults.colors(selectedColor = p.acc, unselectedColor = p.muted))
        Column(Modifier.padding(end = 4.dp)) { Body(title, 15.sp, if (desc != null) FontWeight.SemiBold else FontWeight.Normal); if (desc != null) Muted(desc, 12.sp) }
    }
}
@Composable fun SwitchLine(title: String, desc: String? = null, checked: Boolean, onChange: (Boolean) -> Unit) {
    val p = LocalPal.current
    // 5.13 (gelijk aan web): dezelfde schakelaar als de agendaschakelaar; de hele rij is de knop
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).toggleable(checked, role = Role.Switch) { onChange(it) }.heightIn(min = 48.dp).padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f).padding(end = 8.dp)) { Body(title, 14.sp); if (desc != null) Muted(desc, 12.sp) }
        Box(Modifier.padding(end = 4.dp)) { MiniSwitch(checked) }
    }
}
/** Tijdknop: toont "09:00" of "--:--", opent de tijdkiezer; optioneel wissen (= geen tijdstip). */
/** 5.8: datumkiezer van het systeem (lokale datum "yyyy-MM-dd"); [min] = vroegste dag die gekozen kan worden. */
fun pickDate(ctx: Context, initial: String, min: String? = null, onPick: (String) -> Unit) {
    val d = runCatching { java.time.LocalDate.parse(initial) }.getOrElse { java.time.LocalDate.now() }
    val theme = if (Ui.isDark()) android.R.style.Theme_DeviceDefault_Dialog else android.R.style.Theme_DeviceDefault_Light_Dialog
    val dlg = android.app.DatePickerDialog(ctx, theme, { _, y, m, day -> onPick(java.time.LocalDate.of(y, m + 1, day).toString()) }, d.year, d.monthValue - 1, d.dayOfMonth)
    min?.let { runCatching { dlg.datePicker.minDate = java.time.LocalDate.parse(it).atStartOfDay(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli() } }
    dlg.show()
}

@Composable fun TimeField(label: String, value: String?, clearable: Boolean = false, compact: Boolean = false, onPick: (String?) -> Unit) {
    val ctx = LocalContext.current; val p = LocalPal.current
    Row(verticalAlignment = Alignment.CenterVertically) {
        if (label.isNotEmpty()) Body(label, if (compact) 13.sp else 14.sp, modifier = Modifier.padding(end = if (compact) 4.dp else 6.dp))
        Box(Modifier.heightIn(min = 40.dp).clip(RoundedCornerShape(8.dp)).background(p.bg).border(BorderStroke(1.dp, p.line), RoundedCornerShape(8.dp))
            .clickable(role = Role.Button) { pickTime(ctx, value) { onPick(it) } }
            .semantics { contentDescription = "$label ${value ?: tr("no_time")}" }
            .padding(horizontal = if (compact) 8.dp else 10.dp, vertical = 8.dp), contentAlignment = Alignment.Center) { Text(value ?: "--:--", color = p.ink, fontSize = 15.sp) }
        if (clearable && value != null) Box(Modifier.size(if (compact) 28.dp else 40.dp, 40.dp).clip(CircleShape).clickable(role = Role.Button) { onPick(null) }
            .semantics { contentDescription = tr("clear_time") }, contentAlignment = Alignment.Center) { Text("×", color = p.muted, fontSize = 20.sp) }
    }
}

/**
 * 30 dec (Techpainter): alles op één regel. Past de rij niet (smal scherm, lange woorden), dan wordt hij als geheel iets kleiner getekend
 * in plaats van af te breken; tikken werkt gewoon mee.
 */
@Composable fun FitRow(modifier: Modifier = Modifier, gap: androidx.compose.ui.unit.Dp = 8.dp, content: @Composable RowScope.() -> Unit) {
    androidx.compose.ui.layout.Layout(content = { Row(horizontalArrangement = Arrangement.spacedBy(gap), verticalAlignment = Alignment.CenterVertically, content = content) }, modifier) { ms, c ->
        val pl = ms[0].measure(c.copy(minWidth = 0, maxWidth = androidx.compose.ui.unit.Constraints.Infinity))
        val s = if (c.hasBoundedWidth && pl.width > c.maxWidth) c.maxWidth.toFloat() / pl.width else 1f
        layout(kotlin.math.ceil(pl.width * s).toInt(), kotlin.math.ceil(pl.height * s).toInt()) {
            pl.placeWithLayer(0, 0) { scaleX = s; scaleY = s; transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0f, 0f) }
        }
    }
}

/** Kleine ronde actieknop: groen + = toevoegen aan de planning, rood − = uit de planning halen. */
@Composable fun RoundToggle(active: Boolean, name: String, addLabel: String? = null, removeLabel: String? = null, onClick: () -> Unit) {
    val p = LocalPal.current; val c = if (active) p.remove else p.add
    Box(Modifier.size(36.dp).clip(CircleShape).background(c).clickable(role = Role.Button, onClick = onClick)
        .semantics { contentDescription = if (active) removeLabel ?: tr("remove_0_from_the_plan", name) else addLabel ?: tr("add_0_to_the_plan", name) },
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
/** Weekdagen Ma t/m Zo aan te tikken. */
@Composable fun WeekdayPicker(days: Set<Int>, off: Boolean = false, onChange: (Set<Int>) -> Unit) {
    val p = LocalPal.current; val letters = dayLetters(AppStore.db.lang)
    // 5.13 (gelijk aan web, 19 dec): dezelfde dagenbalk als op de habitkaart (verzonken bakje), iets groter en over de hele breedte
    val tray = if (p.dark) Color.Black.copy(alpha = .38f) else Color(0xFF281E0F).copy(alpha = .12f)
    val divider = if (p.dark) Color.Black.copy(alpha = .55f) else Color(0xFF281E0F).copy(alpha = .22f)
    Row(Modifier.fillMaxWidth().height(42.dp).clip(RoundedCornerShape(10.dp)).background(tray)
        .drawBehind { drawRect(androidx.compose.ui.graphics.Brush.verticalGradient(listOf(if (p.dark) Color.Black.copy(alpha = .7f) else Color(0xFF281E0F).copy(alpha = .3f), Color.Transparent), 0f, 4.dp.toPx()), size = Size(size.width, 4.dp.toPx())) }
        .padding(2.dp).testTag("dagenbalk")) {
        for (d in 1..7) {
            val on = d in days
            // 5.12 (gelijk aan web): staat het schema uit, dan zijn de onthouden dagen grijsblauw
            val fill = if (on && off) wkPickColor(p) else if (on) wkOnColor(p) else if (p.dark) Color.White.copy(alpha = .05f) else Color.White.copy(alpha = .55f)
            val first = d == 1; val last = d == 7
            Box(Modifier.weight(1f).fillMaxHeight()
                .clip(RoundedCornerShape(topStart = if (first) 8.dp else 0.dp, bottomStart = if (first) 8.dp else 0.dp, topEnd = if (last) 8.dp else 0.dp, bottomEnd = if (last) 8.dp else 0.dp))
                .background(fill)
                .drawBehind { if (!first) drawRect(divider, Offset.Zero, Size(1.dp.toPx(), size.height)) }
                .clickable(role = Role.Checkbox) { onChange(if (on) days - d else days + d) }
                .semantics { contentDescription = letters[d - 1]; stateDescription = if (on) tr("on") else tr("off") }, contentAlignment = Alignment.Center) {
                Text(letters[d - 1], color = if (on && !off) wkOnInk(p) else p.ink, fontSize = 14.sp, fontWeight = if (on) FontWeight.Bold else FontWeight.Medium)
            }
        }
    }
}

/** Formulier voor een habit: naam, tijdstip (optioneel), weekdagen, categorie. Enige plek voor tijdstip en weekdagen. */
/**
 * Habit bewerken, zo compact mogelijk: naam, tijden als kleine chips (tik = wijzigen, ✕ = weg, "+ Tijd" = extra melding),
 * Doel (altijd een veld), weekdagen, categorie (en eventueel map). Elke tijd = eigen melding en eigen regel in Vandaag.
 */
/** Korte samenvatting van dagen en tijden onder de dagenrij (gelijk aan web planSummary). */
fun planSummary(days: Set<Int>, times: List<String>, lang: String): String {
    val d = days.sorted()
    if (d.isEmpty()) return trl(lang, "habit_not_scheduled")
    if (d.size == 7 && times.isEmpty()) return trl(lang, "habit_every_day_no_time")
    val which = if (d.size == 7) trl(lang, "every_day").replaceFirstChar { it.titlecase() } else d.joinToString(", ") { dayLetters(lang)[it - 1] }
    return if (times.isEmpty()) trl(lang, "habit_days_no_time", which) else trl(lang, "habit_days_at", which, times.joinToString(", "))
}

/**
 * Habit bewerken (5.12, gelijk aan web): naam met icoon, Doel, tijden als chips, dagenrij met rechts de schakelaar "Gepland",
 * samenvatting eronder en de map. Geen categorie meer. Tik op een tijd: de dagenrij geldt dan alleen voor die tijd; nog een tik = tijd wijzigen.
 * Zonder dagen of met Gepland uit is de habit niet gepland; alleen een lege naam blokkeert Opslaan.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable fun HabitForm(initName: String = "", initTimes: List<String> = emptyList(), initDays: Set<Int> = ALL_DAYS, initCat: String? = null, initGoal: String? = null,
                          initIcon: String? = null, onCancel: (() -> Unit)? = null, extra: @Composable () -> Unit = {}, modifier: Modifier = Modifier,
                          scheduleSwitch: Boolean = false, initScheduled: Boolean? = null, initTimeDays: Map<String, List<Int>> = emptyMap(),
                          onSave: (name: String, times: List<String>, days: Set<Int>, cat: String?, goal: String?, icon: String?, scheduled: Boolean, timeDays: Map<String, List<Int>>) -> Unit) {
    val p = LocalPal.current; val ctx = LocalContext.current; val lang = AppStore.db.lang
    var name by remember { mutableStateOf(initName) }; val times = remember { mutableStateListOf<String>().apply { addAll(normTimes(initTimes)) } }
    var icon by remember { mutableStateOf(initIcon) }
    var days by remember { mutableStateOf(initDays) }; val cat = initCat
    var goal by remember { mutableStateOf(initGoal ?: "") }
    var scheduled by remember { mutableStateOf(initScheduled ?: initDays.isNotEmpty()) }
    val timeDays = remember { mutableStateMapOf<String, List<Int>>().apply { putAll(initTimeDays) } }
    var selTime by remember { mutableStateOf<String?>(null) }
    val field = OutlinedTextFieldDefaults.colors(focusedBorderColor = p.acc, unfocusedBorderColor = p.line)
    fun setTimes(l: List<String?>) { val n = normTimes(l); times.clear(); times.addAll(n) }
    fun cleanTD(): Map<String, List<Int>> = times.mapNotNull { t -> val v = (timeDays[t] ?: emptyList()).filter { it in days }.sorted(); if (v.isNotEmpty() && v.size < days.size) t to v else null }.toMap()
    var timeMsg by remember { mutableStateOf("") }
    LaunchedEffect(timeMsg) { if (timeMsg.isNotEmpty()) { kotlinx.coroutines.delay(3000); timeMsg = "" } }
    val noDays = if (scheduleSwitch) !scheduled || days.isEmpty() else days.isEmpty()
    val letters = dayLetters(lang)
    val summary = if (scheduleSwitch && !scheduled) (if (days.isNotEmpty()) tr("schedule_off_days_0", days.sorted().joinToString(", ") { letters[it - 1] }) else tr("habit_not_scheduled"))
        else planSummary(days, times.toList(), lang)
    // geen categorie meer (wens van Techpainter, 19 dec): alleen de map
    val pickers = @Composable { Column(Modifier.padding(top = 8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) { extra() } }
    BoxWithConstraints(modifier) {
    val fixed = maxHeight >= (90.dp * LocalDensity.current.fontScale.coerceAtLeast(1f)) + 130.dp
    Column {
      Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState())) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            EmojiButton(icon, "", if (icon.isNullOrEmpty()) tr("choose_icon") else tr("icon_0_2", icon), size = 40, clearable = true, onPick = { icon = it })
            OutlinedTextField(name, { name = it.take(60) }, Modifier.aboveKeyboard().weight(1f).padding(start = 4.dp), singleLine = true, label = { Text(tr("name")) },
                trailingIcon = { SpeechMic(name, 60, tr("name")) { name = it } }, keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences), shape = RoundedCornerShape(12.dp), colors = field)
        }
        OutlinedTextField(goal, { goal = it.take(80) }, Modifier.aboveKeyboard().fillMaxWidth().padding(top = 6.dp).testTag("doelveld"), singleLine = true,
            label = { Text(tr("goal_optional")) }, placeholder = { Text(tr("goal_placeholder")) },
            trailingIcon = { SpeechMic(goal, 80, tr("goal")) { goal = it } },
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences), shape = RoundedCornerShape(12.dp), colors = field)
        FlowRow(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            times.toList().forEach { tm ->
                val sel = selTime == tm
                Row(Modifier.height(40.dp).clip(RoundedCornerShape(20.dp)).background(if (sel) wkOnColor(p) else p.chipBg)
                    .then(if (sel) Modifier.border(2.dp, p.sage, RoundedCornerShape(20.dp)) else Modifier), verticalAlignment = Alignment.CenterVertically) {
                    // eerste tik kiest de tijd (de dagenrij geldt dan voor die tijd); nog een tik wijzigt de tijd
                    Box(Modifier.fillMaxHeight().clickable(role = Role.Button) {
                        if (!sel) selTime = tm
                        else pickTime(ctx, tm) { nv ->
                            if (nv == tm) return@pickTime
                            if (nv in times) timeMsg = tr("time_exists", nv)
                            else { setTimes(times.map { if (it == tm) nv else it }); timeDays.remove(tm)?.let { timeDays[nv] = it }; selTime = nv }
                        }
                    }.semantics { contentDescription = if (sel) tr("change_time_0", tm) else tr("days_for_time_0", tm); stateDescription = if (sel) tr("on") else "" }
                        .testTag("tijdchip-$tm").padding(start = 12.dp, end = 4.dp), contentAlignment = Alignment.Center) {
                        Text(tm, color = if (sel) wkOnInk(p) else p.chipText, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                    }
                    Box(Modifier.size(36.dp).clip(CircleShape).clickable(role = Role.Button) { times.remove(tm); timeDays.remove(tm); if (sel) selTime = null }
                        .semantics { contentDescription = tr("remove_time_0", tm) }, contentAlignment = Alignment.Center) { Text("✕", color = if (sel) wkOnInk(p) else p.chipText, fontSize = 13.sp) }
                }
            }
            SmallChip("+ " + tr("time"), tr("add_time"), enabled = !noDays) {      // 5.13 (gelijk aan web): uit zolang de habit niet gepland is
                pickTime(ctx, suggestNextTime(times)) { nv -> if (nv in times) timeMsg = tr("time_exists", nv) else { setTimes(times + nv); selTime = nv } }
            }
        }
        if (timeMsg.isNotEmpty()) Text(timeMsg, color = p.muted, fontSize = 13.sp, modifier = Modifier.padding(top = 4.dp).testTag("tijd-melding")
            .semantics { liveRegion = androidx.compose.ui.semantics.LiveRegionMode.Polite })
        Row(Modifier.fillMaxWidth().padding(top = 6.dp, bottom = 8.dp), verticalAlignment = Alignment.Bottom) {
            Box(Modifier.weight(1f)) { selTime?.let { Legend(tr("days_for_time_0", it)) } }       // 5.13 (gelijk aan web): geen kopje Weekdagen meer
            if (scheduleSwitch) Row(Modifier.heightIn(min = 48.dp).clip(RoundedCornerShape(24.dp))
                .clickable(role = Role.Switch) { if (scheduled) scheduled = false else { scheduled = true; if (days.isEmpty()) days = ALL_DAYS } }
                .semantics(mergeDescendants = true) { stateDescription = if (scheduled) tr("on") else tr("off") }.testTag("gepland-schakelaar")
                .padding(horizontal = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(tr("scheduled"), color = p.ink, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(end = 8.dp))
                MiniSwitch(scheduled)
            } else Btn(tr(if (noDays) "habit_days_all_on" else "habit_days_all_off"), modifier = Modifier.testTag("dagen-alles-uit")) {
                if (noDays) days = ALL_DAYS else { days = emptySet(); times.clear() }
            }
        }
        val st = selTime
        if (st != null) WeekdayPicker(timeDays[st]?.takeIf { it.isNotEmpty() }?.toSet() ?: days, off = scheduleSwitch && !scheduled) { d ->
            if (d.isNotEmpty()) { days = days + d; if (scheduleSwitch && !scheduled) scheduled = true; timeDays[st] = d.sorted() }
        } else WeekdayPicker(days, off = scheduleSwitch && !scheduled) { d ->
            if (scheduleSwitch) { if (!scheduled) scheduled = true; days = d; if (d.isEmpty()) scheduled = false } else { days = d; if (d.isEmpty()) times.clear() }
        }
        Text(summary, color = p.muted, fontSize = 14.sp, modifier = Modifier.padding(top = 6.dp).testTag("plan-samenvatting")
            .semantics { liveRegion = androidx.compose.ui.semantics.LiveRegionMode.Polite })
        if (!fixed) pickers()
      }
        if (fixed) pickers()
        // Annuleren links van Opslaan, beide rechts uitgelijnd (web U9)
        FlowRow(Modifier.fillMaxWidth().padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.End), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            if (onCancel != null) Btn(tr("cancel"), onClick = onCancel)
            Btn("✓  " + tr("save"), primary = true, enabled = name.isNotBlank()) {
                onSave(name.trim(), times.toList(), days, cat, goal.trim().ifEmpty { null }, icon, if (scheduleSwitch) scheduled && days.isNotEmpty() else days.isNotEmpty(), cleanTD())
            }
        }
    }
    }
}

/** Kleine schakelaar (44 bij 26, salie), alleen om te tonen; de rij eromheen is de knop. */
@Composable fun MiniSwitch(on: Boolean) {
    val p = LocalPal.current
    val x by androidx.compose.animation.core.animateFloatAsState(if (on) 1f else 0f, label = "mini-sw")
    @Suppress("UNUSED_VARIABLE") val unused = p
    SwitchLook(on, x)
}
@Composable fun SmallChip(text: String, description: String, enabled: Boolean = true, onClick: () -> Unit) {
    val p = LocalPal.current
    // 5.13 (gelijk aan web): uit = half doorzichtig en niet te tikken
    Box(Modifier.alpha(if (enabled) 1f else .45f).height(40.dp).clip(RoundedCornerShape(20.dp)).border(1.dp, p.acc.copy(alpha = .6f), RoundedCornerShape(20.dp)).clickable(enabled = enabled, role = Role.Button, onClick = onClick)
        .semantics { contentDescription = description }.padding(horizontal = 14.dp), contentAlignment = Alignment.Center) {
        Text(text, color = p.chipText, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
    }
}

/** Groot vak met een dikke + die openklapt naar een formulier. */
@Composable fun BigAddBox(title: String, open: Boolean, onOpen: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    val p = LocalPal.current
    Column(Modifier.fillMaxWidth().padding(bottom = 12.dp).clip(RoundedCornerShape(14.dp)).background(p.surface).border(1.5.dp, p.line, RoundedCornerShape(14.dp))) {
        // 5.5: tekst links, rechts alleen een donker beige plusteken (wit in de donkere modus), zonder cirkel; geen tikanimatie
        if (!open) Row(Modifier.fillMaxWidth().clickable(interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }, indication = null,
                role = Role.Button, onClick = onOpen).semantics(mergeDescendants = true) { }.padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Body(title, 16.sp, FontWeight.SemiBold, Modifier.weight(1f))
            Box(Modifier.size(40.dp), contentAlignment = Alignment.Center) { PlusMark(20.dp, 3.dp, p.addPlus) }
        } else Column(Modifier.padding(14.dp)) { Body(title, 16.sp, FontWeight.SemiBold, Modifier.padding(bottom = 8.dp)); content() }
    }
}

/**
 * Vegen: rechts = bewerken; links schuift de kaart open met een knop "Verwijderen" (een veeg alleen verwijdert nooit).
 * Alleen een duidelijk horizontale beweging telt (minstens 2,5x zo horizontaal als verticaal, met minimale afstand);
 * begon de beweging verticaal, dan is het scrollen. Een open kaart sluit bij scrollen of bij aanraken van een andere kaart.
 */
/*
 * 5.6.1: [onEdit] of [onDelete] null = die veegrichting doet niets. Met [editButton] toont vegen naar rechts eerst een knop met die tekst
 * (bijv. "Herstellen" in het Archief van Maand); pas een tik erop voert [onEdit] uit. Zonder [editButton] opent vegen naar rechts meteen het bewerken.
 */
/** 31 dec (Techpainter: er zat een kier tussen de rode knop en de kaart): de knop is precies zo breed als de kaart opzij schuift */
val SWIPE_REVEAL = 116.dp

@Composable fun SwipeCard(onEdit: (() -> Unit)?, onDelete: (() -> Unit)?, modifier: Modifier = Modifier, deleteLabel: String? = null,
                          editButton: String? = null, editLabel: String? = null, deleteText: String? = null, radius: Dp = 12.dp, bottomGap: Dp = 0.dp,
                          content: @Composable () -> Unit) {
    val p = LocalPal.current; val scope = rememberCoroutineScope(); val density = LocalDensity.current
    val me = remember { newId("sw") }
    val offset = remember { Animatable(0f) }
    var width by remember { mutableIntStateOf(1) }
    val reveal = with(density) { SWIPE_REVEAL.toPx() }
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
                if (dragging) { ch.consume(); x = (x + d.x).coerceIn(if (onDeleteNow != null) -reveal * 1.3f else 0f, if (onEditNow == null) 0f else if (editButton != null) reveal * 1.3f else width * 0.6f)
                    val v = x; scope.launch { offset.snapTo(v) } }
            }
            if (dragging) scope.launch {
                when {
                    x < -reveal * 0.5f && onDeleteNow != null -> { offset.animateTo(-reveal, tween(160)); Ui.openSwipe = me }       // open: knop "Verwijderen" zichtbaar
                    editButton != null && x > reveal * 0.5f && onEditNow != null -> { offset.animateTo(reveal, tween(160)); Ui.openSwipe = me }   // open: knop links
                    editButton == null && x > 0.35f * width && onEditNow != null -> { offset.animateTo(0f, tween(160)); onEditNow?.invoke() }
                    else -> offset.animateTo(0f, tween(160))
                }
            } else if (offset.value != 0f) scope.launch { offset.animateTo(0f, tween(160)) }           // tik op open kaart = dicht
        }
    }) {
        if (offset.value > 0f && editButton != null) Box(Modifier.matchParentSize(), contentAlignment = Alignment.CenterStart) {
            Box(Modifier.fillMaxHeight().width(SWIPE_REVEAL).clip(RoundedCornerShape(12.dp)).background(p.accBtn)
                .clickable(role = Role.Button) { scope.launch { offset.snapTo(0f) }; Ui.openSwipe = null; onEditNow?.invoke() }
                .semantics { contentDescription = editLabel ?: editButton }, contentAlignment = Alignment.Center) {
                Text(editButton, color = p.onBtn, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
            }
        } else if (offset.value > 0f) Box(Modifier.matchParentSize().clip(RoundedCornerShape(12.dp)).background(p.accBtn).padding(horizontal = 18.dp), contentAlignment = Alignment.CenterStart) {
            Text(tr("edit"), color = p.onBtn, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
        }
        // 5.13: [deleteText] = andere tekst op de rode knop (Dag: "Weghalen"), [radius] = hoeken, [bottomGap] = ruimte onder de kaart die niet rood wordt
        if (offset.value < 0f) Box(Modifier.matchParentSize().padding(bottom = bottomGap), contentAlignment = Alignment.CenterEnd) {
            Box(Modifier.fillMaxHeight().width(SWIPE_REVEAL).clip(RoundedCornerShape(radius)).background(p.remove)
                .clickable(role = Role.Button) { scope.launch { offset.snapTo(0f) }; Ui.openSwipe = null; onDeleteNow?.invoke() }
                .semantics { contentDescription = deleteLabel ?: tr("delete") }, contentAlignment = Alignment.Center) {
                Text(deleteText ?: tr("delete"), color = p.onRemove, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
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
                Box(Modifier.zIndex(if (dragging) 1f else if (JumpZ.key == k) .5f else 0f).onGloballyPositioned { c -> tops[k] = c.positionInRoot().y; heights[k] = c.size.height; if (dragging) waitLayout = false }) {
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
    OutlinedTextField(q, { q = it.take(40) }, Modifier.aboveKeyboard().fillMaxWidth(), singleLine = true, label = { Text(tr("choose_an_existing_habit")) },
        placeholder = { Text(tr("type_to_search")) }, shape = RoundedCornerShape(12.dp),
        trailingIcon = { SpeechMic(q, 40, tr("choose_an_existing_habit")) { q = it } },
        colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = p.acc, unfocusedBorderColor = p.line))
    if (q.isNotBlank()) {
        val matches = db.library().filter { it.id !in exclude && it.name(db.lang).contains(q.trim(), ignoreCase = true) }.take(6)
        if (matches.isEmpty()) Muted(tr("nothing_found_in_habits"), 12.sp, Modifier.padding(top = 4.dp))
        matches.forEach { h ->
            Row(Modifier.fillMaxWidth().padding(top = 4.dp).clip(RoundedCornerShape(10.dp)).background(p.surface).border(1.dp, p.line, RoundedCornerShape(10.dp))
                .clickable(role = Role.Button) { onPick(h); q = "" }.padding(horizontal = 12.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                Body(h.name(db.lang), 14.sp, modifier = Modifier.weight(1f)); Text("+", color = p.acc, fontSize = 18.sp, fontWeight = FontWeight.Bold)
            }
        }
    }
}

/**
 * 5.13 (gelijk aan web, 19 en 21 dec): wat er in het filter gekozen is, als kleine chips met ✕ (✕ haalt alleen die weg). Een map heeft de mapkleur
 * (even doorzichtig als de kaarten), zonder mapicoontje. In Habits en Voortgang ook Actief of Gepauzeerd. Alleen zichtbaar zolang er iets gekozen is.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable fun FilterChip(key: String, modifier: Modifier = Modifier.padding(bottom = 8.dp)) {
    val db = AppStore.db; val p = LocalPal.current; val cardA = LocalCardA.current
    val f = Ui.hf; val st = if (key == "insp" || key == "month") Ui.habitStatus else ""
    class Chip(val kind: String, val id: String, val text: String, val color: Color?)
    val chips = buildList {
        statusLabel(st)?.let { add(Chip("status", st, it, null)) }
        f.cats.forEach { id -> db.category(id)?.let { c -> add(Chip("cat", id, (c.emoji?.let { "$it " } ?: "") + c.name(db.lang), null)) } }
        f.folders.forEach { id -> db.folder(id)?.let { fo -> add(Chip("folder", id, fo.name(db.lang), pastel(fo.color, p)?.let { c -> c.copy(alpha = c.alpha * cardA * .85f) })) } }
    }
    if (chips.isEmpty()) return
    FlowRow(modifier.fillMaxWidth().testTag("filter-chips"), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        chips.forEach { x -> key(x.kind + x.id) {
            val shape = RoundedCornerShape(12.dp)
            Row(Modifier.height(24.dp).shadow(1.dp, shape, ambientColor = p.shadow, spotColor = p.shadow).clip(shape).background(x.color ?: p.chipBg)
                .drawBehind { drawRect(Color.White.copy(alpha = if (p.dark) .16f else .6f), Offset.Zero, Size(size.width, 1.dp.toPx())) }
                .clickable(role = Role.Button) { if (x.kind == "status") Ui.toggleHabitStatus(x.id) else Ui.toggleHabitFilter(x.kind, x.id) }
                .semantics { contentDescription = tr("clear_filter_0", x.text) }.testTag(if (x.kind == "status") "filter-chip-status" else "filter-chip")
                .padding(horizontal = 9.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(x.text, color = p.ink, fontSize = 12.sp, lineHeight = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                Text("  ✕", color = p.ink, fontSize = 12.sp, lineHeight = 12.sp, fontWeight = FontWeight.Bold)
            }
        } }
    }
}

@Composable fun NoTapAnimation(content: @Composable () -> Unit) {
    androidx.compose.runtime.CompositionLocalProvider(androidx.compose.foundation.LocalIndication provides NoIndication, content = content)
}

/** 5.5: het plusteken zelf (zonder cirkel), voor de algemene toevoegknoppen. */
@Composable fun PlusMark(size: androidx.compose.ui.unit.Dp, stroke: androidx.compose.ui.unit.Dp, color: Color) {
    Canvas(Modifier.size(size).testTag("plusteken")) { val w = stroke.toPx(); val m = this.size.height / 2
        drawLine(color, Offset(0f, m), Offset(this.size.width, m), w, StrokeCap.Round); drawLine(color, Offset(m, 0f), Offset(m, this.size.height), w, StrokeCap.Round) }
}

/**
 * 5.5: tekst op één regel die nooit wordt afgekapt: past hij niet (lange woorden in DE/FR/ES, smal scherm, grote systeemletters),
 * dan wordt hij stapsgewijs iets kleiner, tot [minSp]. Pas daarna (uitzonderlijk) een beletselteken.
 */
@Composable fun FitText(text: String, maxSp: Float, minSp: Float, color: Color, modifier: Modifier = Modifier, weight: FontWeight? = null, family: FontFamily? = null) {
    var sp by remember(text, maxSp, family) { mutableFloatStateOf(maxSp) }
    Text(text, color = color, fontSize = sp.sp, fontWeight = weight, fontFamily = family, maxLines = 1, softWrap = false, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis, modifier = modifier,
        onTextLayout = { if (it.hasVisualOverflow && sp > minSp) sp = (sp - 0.5f).coerceAtLeast(minSp) })
}

/** 5.6: staat "animaties verwijderen" aan op de telefoon? Dan korte of geen animatie. */
@Composable fun rememberReducedMotion(): Boolean {
    val ctx = LocalContext.current
    return remember { android.provider.Settings.Global.getFloat(ctx.contentResolver, android.provider.Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f }
}

/** 5.9: oog (wachtwoord tonen) en doorgestreept oog (verbergen). */
val EYE = listOf("M2.5 12s3.5-6.5 9.5-6.5s9.5 6.5 9.5 6.5s-3.5 6.5-9.5 6.5S2.5 12 2.5 12z", "M12 9a3 3 0 1 0 0 6a3 3 0 1 0 0-6z")
val EYE_OFF = EYE + listOf("M4 4l16 16")

/**
 * 5.9 (1.3): in- en uitklappen zoals in de tab Maand (rustig open in 220 ms, sluiten met een stevige veer en een korte fade).
 * Gedeeld door Maand, Habits (mappen) en Inspiratie (personen). Met "animaties uit": meteen open of dicht.
 */
/** 22 dec (wens van Techpainter): "alles in- of uitklappen" gaat in één keer, zonder animatie; zolang [on] staat, slaat [Expand] de animatie over. */
object FoldAllNow {
    var on by mutableStateOf(false)
    fun run(block: () -> Unit) { on = true; block(); Ui.scope?.launch { kotlinx.coroutines.delay(450); on = false } ?: run { on = false } }
}
@Composable fun Expand(open: Boolean, content: @Composable () -> Unit) {
    val reduced = rememberReducedMotion() || FoldAllNow.on
    androidx.compose.animation.AnimatedVisibility(open,
        enter = if (reduced) androidx.compose.animation.EnterTransition.None else
            androidx.compose.animation.expandVertically(androidx.compose.animation.core.tween(220, easing = androidx.compose.animation.core.FastOutSlowInEasing), expandFrom = Alignment.Top) +
            androidx.compose.animation.fadeIn(androidx.compose.animation.core.tween(220)),
        exit = if (reduced) androidx.compose.animation.ExitTransition.None else
            androidx.compose.animation.shrinkVertically(androidx.compose.animation.core.spring(stiffness = 600f), shrinkTowards = Alignment.Top) +
            androidx.compose.animation.fadeOut(androidx.compose.animation.core.tween(150))) { content() }
}


/** 22 dec (wens van Techpainter): schuif zo dat [c] net onder de vaste zoekrij staat (bij springen naar een habit of persoon). */
/**
 * 30 dec (wens van Techpainter): naar een gevonden habit of persoon springen in één vloeiende beweging. Eerst wachten tot de lijst stilstaat
 * (de treffers en het toetsenbord zijn weg, een map is opengeklapt), dan met ease-in/ease-out precies naar de plek onder de zoekbalk (of
 * onder de tabs), zonder na te schuiven. Daarna wordt het resultaat duidelijk even groter, vanaf de bovenkant, zodat het nooit onder de
 * zoekbalk verdwijnt. Met animaties beperken: kort een salie rand.
 */
/** 30 dec (Techpainter): het resultaat dat groter wordt, ligt boven de kaarten eromheen (en niet eronder) */
object JumpZ { var key by androidx.compose.runtime.mutableStateOf<Any?>(null) }
suspend fun jumpToResult(cards: Array<androidx.compose.ui.layout.LayoutCoordinates?>, density: Float, grow: androidx.compose.animation.core.Animatable<Float, *>,
                         reduced: Boolean, key: Any? = null, ring: (Boolean) -> Unit) {
    // 30 dec (Techpainter: het schuiven moet in één vloeiende beweging): niet eerst wachten tot alles stilstaat en dan schuiven, maar meteen
    // één beweging langs een vaste curve. Elk beeld wordt gemeten waar de kaart echt staat en de scroll zo bijgestuurd dat hij precies op die
    // curve ligt; schuift er intussen iets (het toetsenbord gaat dicht, een andere persoon klapt in, de lijst wordt weer volledig), dan wordt
    // dat in dezelfde beweging opgevangen in plaats van een tweede beweging te geven. Daarna houdt hij de kaart nog even op zijn plek.
    androidx.compose.runtime.withFrameNanos { }; androidx.compose.runtime.withFrameNanos { }
    fun topNow(): Float? = cards[0]?.takeIf { it.isAttached }?.localToRoot(Offset.Zero)?.y
    val sc = Ui.scroll ?: return; val y0 = topNow() ?: return
    val dist = (y0 - jumpTarget(density)).coerceIn(-sc.value.toFloat(), (sc.maxValue - sc.value).toFloat())
    val ms = if (kotlin.math.abs(dist) <= 1f) 0 else (300 + kotlin.math.abs(dist) / density * 0.3f).toInt().coerceAtMost(650)      // verder weg iets langer, nooit traag
    val hold = 280L
    val ease = androidx.compose.animation.core.FastOutSlowInEasing
    val t0 = androidx.compose.runtime.withFrameNanos { it }; var t = t0
    while (true) {
        t = androidx.compose.runtime.withFrameNanos { it }
        val el = (t - t0) / 1_000_000f; if (el > ms + hold) break
        if (sc.isScrollInProgress) break      // de gebruiker veegt zelf: loslaten
        val top = topNow() ?: break
        val f = if (ms == 0) 1f else ease.transform((el / ms).coerceIn(0f, 1f))
        val want = y0 - dist * f
        val d = top - want; if (kotlin.math.abs(d) > .25f) sc.dispatchRawDelta(d)
    }
    if (reduced) { ring(true); kotlinx.coroutines.delay(900); ring(false); return }
    JumpZ.key = key
    try {
        grow.animateTo(JUMP_GROW, androidx.compose.animation.core.tween(220, easing = androidx.compose.animation.core.FastOutSlowInEasing))
        kotlinx.coroutines.delay(140)
        grow.animateTo(1f, androidx.compose.animation.core.tween(340, easing = androidx.compose.animation.core.FastOutSlowInEasing))
    } finally { if (JumpZ.key == key) JumpZ.key = null }
}
/** 30 dec (Techpainter): duidelijk groter (was 1,2 %) */
const val JUMP_GROW = 1.04f
/** 30 dec: waar een zoekrij komt als je erop tikt: net onder de vaste tabbalk (null als die niet vaststaat) */
// 31 dec (Techpainter: het zoekveld schoof bij aantikken een stukje omhoog): precies de plek waar het bovenaan de lijst al staat
@Suppress("UNUSED_PARAMETER") fun searchRowTarget(density: Float): Float? =
    if (!Sticky.off && !Sticky.tabTop.isNaN() && Sticky.tabH > 0f) (Ui.viewport?.top ?: 0f) + Sticky.tabLimit + Sticky.tabH else null
/** waar de bovenkant van een gevonden resultaat moet komen: net onder het glas van de zoekbalk tijdens het zoeken, anders onder de tabs */
fun jumpTarget(density: Float): Float {
    val vt = Ui.viewport?.top ?: 0f; val gap = JUMP_GAP.value * density
    return when {
        Sticky.searchOn > 0 && Sticky.searchHolds() -> vt + Sticky.searchLimit + Sticky.searchRowOff + gap
        !Sticky.off && !Sticky.tabTop.isNaN() -> vt + Sticky.tabLimit + Sticky.tabH + (TABS_END.value - TAB_PAD.value) * density
        else -> vt + 12f * density
    }
}
/** 22 dec (Techpainter): een gevonden habit of persoon komt precies onder de zachte rand van het glas onder de zoekbalk, zodat er geen
 *  andere habit of persoon boven hem te zien is */
val JUMP_GAP get() = FROST_BELOW + FROST_WIDE
