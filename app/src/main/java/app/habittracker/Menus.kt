package app.habittracker

import android.content.Context
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import androidx.compose.ui.window.PopupProperties
import kotlinx.coroutines.launch
import androidx.compose.animation.animateContentSize

/*
 * 5.1: compacte uitklapmenu's in één stijl: de mapkeuze in "Habit bewerken" en het sorteren in Habits en Inspiratie.
 * Gebroken wit, hoek 12dp, rand 0,5dp, geen schaduw. Rijen van 38dp, 15sp, normaal gewicht, gewone letterafstand.
 * De gekozen rij krijgt een lichte tint over de hele breedte en een klein vinkje rechts. Geen animaties bij tikken.
 */
val MENU_ROW = 38.dp
/** Hoogstens 6,5 rij: de half zichtbare laatste rij laat zien dat er meer is. */
val MENU_MAX = 247.dp
/** Nooit lager dan 3 rijen. */
val MENU_MIN = 114.dp
private val MENU_GAP = 4.dp
private val MENU_MARGIN = 8.dp

/** Richting en hoogte van een menu: [up] = boven de knop, [height] = de hoogte die past, [tooSmall] = ook de kleinste hoogte past aan geen van beide kanten. */
data class MenuFit(val up: Boolean, val height: Dp, val tooSmall: Boolean)
/** Laatst getoonde plaatsing van het mapmenu (voor de tests). */
/** Voor de tests: maat van het laatste menu, en het open menu sluiten (zoals tikken ernaast). */
object MenuDebug { var last: MenuFit? = null; var dismiss: (() -> Unit)? = null }

/**
 * Meet de vrije ruimte onder en boven de knop tot de schermrand, het toetsenbord, de navigatiebalk en de statusbalk.
 * Wordt opnieuw berekend zodra het toetsenbord opent of sluit, of de knop verschuift (de waarden zijn Compose-state).
 *  - past [need] onder de knop: omlaag;
 *  - anders, als boven meer ruimte is en het daar past: omhoog;
 *  - anders de kant met de meeste ruimte, met het menu verkleind tot die ruimte (nooit lager dan [min]).
 */
@Composable fun menuFit(anchor: Rect?, need: Dp, min: Dp, allowUp: Boolean): MenuFit {
    val density = LocalDensity.current; val view = LocalView.current
    val ins = androidx.compose.foundation.layout.WindowInsets.safeDrawing
    val top = ins.getTop(density); val bottom = ins.getBottom(density)
    if (anchor == null) return MenuFit(false, need, false)
    return with(density) {
        val winH = view.rootView.height.toFloat()
        val gap = MENU_GAP.toPx() + MENU_MARGIN.toPx()
        val below = (winH - bottom - anchor.bottom - gap).coerceAtLeast(0f).toDp()
        val above = (anchor.top - top - gap).coerceAtLeast(0f).toDp()
        val floor = minOf(min, need)
        when {
            below >= need -> MenuFit(false, need, false)
            allowUp && above >= need && above > below -> MenuFit(true, need, false)
            else -> {
                val up = allowUp && above > below; val side = if (up) above else below
                MenuFit(up, maxOf(minOf(side, need), floor), side < floor)
            }
        }
    }
}

/** Plaatst het menu direct onder (of boven) de knop: links uitgelijnd, of rechts op [endInset] van de rechterrand. Altijd binnen het scherm. */
private class MenuPosition(val up: Boolean, val alignEnd: Boolean, val endInset: Int, val gap: Int, val margin: Int) : PopupPositionProvider {
    override fun calculatePosition(anchorBounds: IntRect, windowSize: IntSize, layoutDirection: LayoutDirection, popupContentSize: IntSize): IntOffset {
        val x = if (alignEnd) anchorBounds.right - endInset - popupContentSize.width else anchorBounds.left
        val maxX = (windowSize.width - popupContentSize.width - margin).coerceAtLeast(margin)
        val y = if (up) anchorBounds.top - gap - popupContentSize.height else anchorBounds.bottom + gap
        return IntOffset(x.coerceIn(margin, maxX), y)
    }
}

/** Het menuvenster zelf: verschijnt en verdwijnt direct. Tikken buiten het menu sluit het zonder iets te veranderen. */
@Composable fun MenuPopup(up: Boolean, alignEnd: Boolean, onDismiss: () -> Unit, endInset: Dp = 0.dp, content: @Composable () -> Unit) {
    val density = LocalDensity.current
    val provider = remember(up, alignEnd, endInset, density) {
        with(density) { MenuPosition(up, alignEnd, endInset.roundToPx(), MENU_GAP.roundToPx(), MENU_MARGIN.roundToPx()) }
    }
    DisposableEffect(onDismiss) { MenuDebug.dismiss = onDismiss; onDispose { if (MenuDebug.dismiss === onDismiss) MenuDebug.dismiss = null } }
    Popup(popupPositionProvider = provider, onDismissRequest = onDismiss, properties = PopupProperties(focusable = true)) {
        androidx.compose.runtime.CompositionLocalProvider(LocalPal provides themeText()) { content() }      // 30 dec: menu's houden de tekstkleur van het thema
    }
}

fun Modifier.menuBox(p: Pal): Modifier = this.clip(RoundedCornerShape(12.dp)).background(p.menuBg).border(0.5.dp, p.menuLine, RoundedCornerShape(12.dp))

@Composable fun MenuDivider() { val p = LocalPal.current; Box(Modifier.fillMaxWidth().height(0.5.dp).background(p.menuLine)) }

/** Eén menuregel: 38dp, 15sp, normaal gewicht. Gekozen = lichte tint over de hele breedte en een vinkje rechts. Geen rondjes, geen tikanimatie. */
@Composable fun MenuRow(label: String, selected: Boolean, color: Color? = null, bg: Color? = null, onClick: () -> Unit) {
    val p = LocalPal.current
    // 5.3: een keuze met een mapkleur heeft altijd die kleur (ook als hij niet gekozen is); de gekozen rij zonder kleur wordt lichtgrijs
    val fill = bg ?: if (selected) p.selTint else null
    Row(Modifier.fillMaxWidth().heightIn(min = MENU_ROW).then(if (fill != null) Modifier.background(fill) else Modifier)
        .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, role = Role.Button, onClick = onClick)
        .semantics { if (selected) { this.selected = true; stateDescription = tr("selected_2") } }
        .padding(horizontal = 14.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, color = color ?: p.ink, fontSize = 15.sp, fontWeight = FontWeight.Normal, letterSpacing = 0.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f))
        if (selected) Box(Modifier.padding(start = 10.dp).testTag("menu-vinkje")) { SvgPaths(CHECK, 20.dp, p.green, 2.4f) }      // 5.3: iets groter; 5.5: groen
    }
}

/** Ankerpositie van de knop in het venster (niet afgesneden door een scrollende ouder). */
fun Modifier.trackAnchor(onRect: (Rect) -> Unit): Modifier = this.onGloballyPositioned { c ->
    val pos = c.positionInWindow(); onRect(Rect(pos, androidx.compose.ui.geometry.Size(c.size.width.toFloat(), c.size.height.toFloat())))
}

/** Eén keuze in een keuzemenu (id null = "geen"). */
class Choice(val id: String?, val label: String, val color: Color? = null)

/**
 * 5.3: gedeeld keuzemenu voor map, categorie en filter: dezelfde vorm, maten, plaatsbepaling en interactie.
 * [pinned] staat vast bovenaan (lichter, met een lijntje eronder), de rest scrolt. Meer dan 10 keuzes: klein zoekveld bovenaan.
 */
@Composable fun ChoicePopup(fit: MenuFit, maxW: Dp, pinned: Choice, items: List<Choice>, selected: String?, searchPlaceholder: String, emptyText: String,
                            tag: String, extra: List<Choice> = emptyList(), extraSelected: String? = null, pinnedSelected: Boolean = selected == pinned.id,
                            onExtra: (String) -> Unit = {}, onDismiss: () -> Unit, onPick: (String?) -> Unit) {
    val p = LocalPal.current
    var query by rememberSaveable { mutableStateOf("") }
    // 5.4: soepel openen en sluiten: kort uitschuiven vanaf de knop en vervagen (de rest van het venster verschuift niet)
    val vis = remember { androidx.compose.animation.core.MutableTransitionState(false) }
    LaunchedEffect(Unit) { vis.targetState = true }
    var after by remember { mutableStateOf<(() -> Unit)?>(null) }
    fun close(then: () -> Unit) { if (after == null) { after = then; vis.targetState = false } }
    LaunchedEffect(vis.isIdle, vis.currentState) { if (vis.isIdle && !vis.currentState) after?.let { it() } }
    MenuPopup(fit.up, alignEnd = false, onDismiss = { close(onDismiss) }) {
        SideEffect { MenuDebug.last = fit }
        androidx.compose.animation.AnimatedVisibility(vis,
            enter = androidx.compose.animation.fadeIn(androidx.compose.animation.core.tween(140)) +
                androidx.compose.animation.expandVertically(androidx.compose.animation.core.tween(160, easing = androidx.compose.animation.core.FastOutSlowInEasing), expandFrom = if (fit.up) Alignment.Bottom else Alignment.Top),
            exit = androidx.compose.animation.fadeOut(androidx.compose.animation.core.tween(110)) +
                androidx.compose.animation.shrinkVertically(androidx.compose.animation.core.tween(120), shrinkTowards = if (fit.up) Alignment.Bottom else Alignment.Top)) {
        val searchable = items.size > 10
        val q = query.trim()
        val shown = if (searchable && q.isNotEmpty()) items.filter { it.label.contains(q, ignoreCase = true) } else items
        Column(Modifier.widthIn(min = 160.dp, max = maxW).width(IntrinsicSize.Max).heightIn(max = fit.height).menuBox(p).testTag(tag)) {
            if (searchable) MenuSearch(query, searchPlaceholder) { query = it }
            MenuRow(pinned.label, pinnedSelected, p.softText) { onPick(pinned.id); close(onDismiss) }
            // Habits: Actief en Gepauzeerd onder Alles
            extra.forEach { c -> key(c.id) { Box(Modifier.testTag("filter-" + c.id)) { MenuRow(c.label, c.id == extraSelected) { onExtra(c.id!!); close(onDismiss) } } } }
            MenuDivider()
            Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState())) {
                if (shown.isEmpty()) Box(Modifier.fillMaxWidth().heightIn(min = MENU_ROW).padding(horizontal = 14.dp), contentAlignment = Alignment.CenterStart) {
                    Text(emptyText, color = p.softText, fontSize = 14.sp, letterSpacing = 0.sp, maxLines = 1)
                }
                shown.forEach { c -> key(c.id) { MenuRow(c.label, c.id == selected, bg = c.color) { onPick(c.id); close(onDismiss) } } }
            }
        }
        }
    }
}

/** Hoogte die een keuzemenu nodig heeft: vaste rij + keuzes (+ zoekveld), hoogstens 6,5 rij. Hangt niet af van de zoekterm. */
fun choiceNeed(count: Int): Dp = minOf(MENU_ROW * (1 + count.coerceAtLeast(1)) + (if (count > 10) MENU_ROW + 8.dp else 0.dp) + 1.dp, MENU_MAX)

/**
 * Keuzeknop met menu (map en categorie in "Habit bewerken"): "Label: [icoon] keuze ▾". Het pijltje wijst omhoog zolang het menu open is.
 * Past het menu nergens, dan schuift het venster de knop eerst omhoog.
 */
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable fun ChoiceDropdown(prefix: String, icon: List<String>?, current: String, description: String, bg: Color?, pinned: Choice, items: List<Choice>, selected: String?,
                               searchPlaceholder: String, emptyText: String, tag: String, block: Boolean = false, onPick: (String?) -> Unit) {
    val p = LocalPal.current; val density = LocalDensity.current; val view = LocalView.current
    var open by rememberSaveable { mutableStateOf(false) }
    var anchor by remember { mutableStateOf<Rect?>(null) }
    val bring = remember { BringIntoViewRequester() }; val scope = rememberCoroutineScope()
    val fit = menuFit(anchor, choiceNeed(items.size), MENU_MIN, allowUp = true)
    val maxW = with(density) { (view.rootView.width - (anchor?.left ?: 0f)).toDp() - 32.dp }.coerceIn(160.dp, 240.dp)
    Box(Modifier.trackAnchor { anchor = it }.bringIntoViewRequester(bring)) {
        // 5.5: een nieuwe keuze (ook "Ongesorteerd") gaat nooit in één frame: kleur, breedte en tekst lopen in ±200 ms over
        val fill by androidx.compose.animation.animateColorAsState(bg ?: p.surface, androidx.compose.animation.core.tween(200), label = "keuzekleur")
        // 5.9 (3.2): als blok even breed als de mapkiezer, zonder inkrimpanimatie; lange tekst eindigt op ".."
        Row((if (block) Modifier.fillMaxWidth() else Modifier.animateContentSize(androidx.compose.animation.core.tween(200, easing = androidx.compose.animation.core.FastOutSlowInEasing)))
            .heightIn(min = 36.dp).clip(RoundedCornerShape(10.dp)).background(fill).border(1.dp, p.line, RoundedCornerShape(10.dp))
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, role = Role.DropdownList) {      // 5.3: geen klikanimatie
                if (fit.tooSmall) scope.launch {
                    // past ook de kleinste hoogte nergens: eerst de knop omhoog schuiven, dan openen
                    val a = anchor
                    if (a != null) with(density) { bring.bringIntoView(Rect(0f, 0f, a.width, a.height + MENU_MIN.toPx() + MENU_GAP.toPx() + MENU_MARGIN.toPx())) }
                    open = true
                } else open = true
            }
            .semantics { contentDescription = description }
            .padding(horizontal = 10.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {      // 5.4: iets kleiner (36dp hoog)
            Muted(prefix, 13.sp); icon?.let { SvgPaths(it, 15.dp, p.muted) }
            if (block) DotsText(if (icon != null) " $current" else current, p.ink, Modifier.weight(1f))
            else androidx.compose.animation.Crossfade(current, animationSpec = androidx.compose.animation.core.tween(200), label = "keuze") { c ->
                Text(if (icon != null) " $c" else c, color = p.ink, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
            }
            Text(if (open) "  ▴" else "  ▾", color = p.muted, fontSize = 12.sp)
        }
        if (open) ChoicePopup(fit, maxW, pinned, items, selected, searchPlaceholder, emptyText, tag, onDismiss = { open = false }) { onPick(it) }      // 5.4: de keuze geldt meteen; het menu sluit daarna soepel
    }
}

/** Mapkeuze in het bewerkscherm; "Ongesorteerd" = eruit halen (altijd bovenaan, vast, lichter). */
@Composable fun FolderDropdown(value: String?, onChange: (String?) -> Unit) {
    val db = AppStore.db; val p = LocalPal.current
    val unsorted = db.folders.first { it.system }; val chosen = db.folder(value) ?: unsorted
    ChoiceDropdown(tr("folder"), FOLDER, chosen.name(db.lang), tr("folder_0", chosen.name(db.lang)), pastel(db.folder(value)?.color, p),
        Choice(unsorted.id, unsorted.name(db.lang)), db.userFolders().map { Choice(it.id, it.name(db.lang), pastel(it.color, p)) }, chosen.id,
        tr("search_folder"), tr("no_folders_found"), "mapmenu", block = true) { onChange(it) }
}

/** 5.9 (3.2): tekst op één regel die, als hij niet past, eindigt op ".." (zoals "Lange categorienaam.."); direct, zonder animatie. */
fun fitDots(text: String, width: Float, measure: (String) -> Float): String {
    if (width <= 0f || measure(text) <= width) return text
    var lo = 0; var hi = text.length
    while (lo < hi) { val mid = (lo + hi + 1) / 2; if (measure(text.take(mid).trimEnd() + "..") <= width) lo = mid else hi = mid - 1 }
    return text.take(lo).trimEnd() + ".."
}

@Composable private fun DotsText(text: String, color: androidx.compose.ui.graphics.Color, modifier: Modifier) {
    val measurer = androidx.compose.ui.text.rememberTextMeasurer()
    val style = TextStyle(fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
    BoxWithConstraints(modifier) {
        val w = constraints.maxWidth.toFloat()
        val shown = remember(text, w, style) { if (constraints.hasBoundedWidth) fitDots(text, w) { measurer.measure(it, style).size.width.toFloat() } else text }
        Text(shown, color = color, style = style, maxLines = 1, softWrap = false, overflow = TextOverflow.Clip)
    }
}

/** 5.9 (3.1): map als kleine, niet-tikbare chip met het mapicoon en de mapkleur (zoekresultaten bij een persoon). */
@Composable fun FolderChip(folderId: String?) {
    val p = LocalPal.current; val db = AppStore.db
    val f = db.folder(folderId) ?: db.folders.firstOrNull { it.system } ?: return
    Row(Modifier.clip(RoundedCornerShape(50)).background(pastel(f.color, p) ?: p.chipBg).padding(horizontal = 8.dp, vertical = 2.dp).testTag("map-chip"),
        verticalAlignment = Alignment.CenterVertically) {
        SvgPaths(FOLDER, 13.dp, p.ink, 2f)
        Text(f.name(db.lang), color = p.ink, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(start = 4.dp))
    }
}

/** 5.3: categorie kiezen, in dezelfde stijl als de mapkeuze. "Geen categorie" (of "Alles") staat vast bovenaan. */
@Composable fun CategoryDropdown(value: String?, includeAll: Boolean, includeNone: Boolean = false, label: String? = null, block: Boolean = false, onChange: (String?) -> Unit) {
    val db = AppStore.db
    val current = when { value == ALL && includeAll -> tr("all"); value == null -> tr("no_category"); else -> db.categoryName(value) ?: tr("all") }
    val pinned = if (includeAll) Choice(ALL, tr("all")) else Choice(null, tr("no_category"))
    val items = db.categories.map { Choice(it.id, it.name(db.lang)) } + (if (includeAll && includeNone) listOf(Choice(null, tr("no_category"))) else emptyList())
    ChoiceDropdown(if (label != null) "$label " else "", null, current, (label ?: tr("category")) + ": " + current, null,
        pinned, items, value, tr("search_category"), tr("no_categories_found"), "categoriemenu", block = block) { onChange(it) }
}

/**
 * 5.13 (gelijk aan web, 19 dec): filtericoon (48) met één menu voor Dag, Habits en Voortgang: zoekveld, "Alles", in Habits en Voortgang ook Actief en
 * Gepauzeerd, daaronder de mappen (meerdere tegelijk). Een tik werkt meteen en het menu blijft open; het sluit door erbuiten te tikken.
 * Wat er gekozen is, staat als chip eronder ([FilterChip]). [key] = "today", "insp" of "month".
 */
@Composable fun FilterButton(key: String) {
    // 30 dec (Techpainter): in het zoekveld (Habits, Voortgang) de gewone donkergrijze kleur van het thema, ook op een donkere foto;
    // in Dag staat de trechter direct op de foto en volgt hij die
    val idle = if (key == "today") photoText(LocalPal.current.muted) else (if (LocalPal.current.dark) DarkPal else LightPal).muted
    val p = LocalPal.current; val db = AppStore.db; val density = LocalDensity.current; val view = LocalView.current
    var open by rememberSaveable { mutableStateOf(false) }
    var anchor by remember { mutableStateOf<Rect?>(null) }
    val withStatus = key == "insp" || key == "month"
    val f = Ui.hf; val status = if (withStatus) Ui.habitStatus else ""
    val count = f.cats.size + f.folders.size + (if (status != "") 1 else 0)
    val on = count > 0
    val rows = db.folders.size + 2 + (if (withStatus) 2 else 0)
    val fit = menuFit(anchor, minOf(MENU_ROW * rows + 2 * 28.dp + MENU_ROW + 8.dp, 440.dp), MENU_MIN, allowUp = true)
    val maxW = with(density) { (view.rootView.width - (anchor?.left ?: 0f)).toDp() - 16.dp }.coerceIn(180.dp, 260.dp)
    Box(Modifier.trackAnchor { anchor = it }) {
        Box(Modifier.size(48.dp).clip(CircleShape).clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, role = Role.DropdownList) { open = true }
            .semantics { contentDescription = tr("filter"); stateDescription = if (count == 0) tr("all") else tr("filters_active_0", count.toString()) }
            .testTag("filter-$key"), contentAlignment = Alignment.Center) { SvgPaths(FILTER, 22.dp, if (on) p.acc else idle, if (on) 2.4f else 1.8f) }
        if (open) MultiFilterPopup(fit, maxW, withStatus) { open = false }
    }
}

/** Kopje boven een groep in een menu (Mappen). */
@Composable private fun MenuHeading(text: String) {
    val p = LocalPal.current
    Text(text.uppercase(I18n.locale(AppStore.db.lang)), color = p.softText, fontSize = 12.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.24.sp,
        modifier = Modifier.padding(start = 14.dp, end = 14.dp, top = 10.dp, bottom = 4.dp).clearAndSetSemantics { heading() })
}

/** Regel met een vinkje dat aan en uit kan (meervoudige keuze); [lead] = icoon links. */
@Composable private fun CheckRow(label: String, checked: Boolean, tag: String? = null, lead: (@Composable () -> Unit)? = null, onClick: () -> Unit) {
    val p = LocalPal.current
    Row(Modifier.fillMaxWidth().heightIn(min = 44.dp).then(if (checked) Modifier.background(p.selTint) else Modifier)
        .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, role = Role.Checkbox, onClick = onClick)
        .semantics { this.selected = checked; stateDescription = if (checked) tr("selected_2") else "" }
        .then(if (tag != null) Modifier.testTag(tag) else Modifier)
        .padding(horizontal = 14.dp), verticalAlignment = Alignment.CenterVertically) {
        if (lead != null) Box(Modifier.width(26.dp)) { lead() }
        Text(label, color = p.ink, fontSize = 15.sp, letterSpacing = 0.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
        Box(Modifier.padding(start = 10.dp).width(20.dp)) { if (checked) SvgPaths(CHECK, 20.dp, p.green, 2.4f) }
    }
}

/** Mapicoon gevuld met de mapkleur (zonder kleur leeg). */
@Composable fun FolderIcon(color: Color?, size: Dp = 18.dp) {
    val p = LocalPal.current
    Box(Modifier.size(size)) {
        if (color != null) androidx.compose.foundation.Canvas(Modifier.matchParentSize()) {
            val s = this.size.minDimension / 24f
            withTransform({ scale(s, s, pivot = Offset.Zero) }) { FOLDER.forEach { drawPath(androidx.compose.ui.graphics.vector.PathParser().parsePathString(it).toPath(), color) } }
        }
        SvgPaths(FOLDER, size, p.ink)
    }
}

/** Het menu van [FilterButton]: binnen de mappen OF; Actief en Gepauzeerd één tegelijk (nog eens kiezen zet hem uit). */
@Composable private fun MultiFilterPopup(fit: MenuFit, maxW: Dp, withStatus: Boolean, onDismiss: () -> Unit) {
    val p = LocalPal.current; val db = AppStore.db
    var query by rememberSaveable { mutableStateOf("") }
    val q = query.trim()
    fun hit(label: String) = q.isEmpty() || label.contains(q, ignoreCase = true)
    val f = Ui.hf; val status = if (withStatus) Ui.habitStatus else ""
    val none = f.cats.isEmpty() && f.folders.isEmpty() && status == ""
    val folders = db.folders.filter { hit(it.name(db.lang)) }
    val statuses = if (withStatus) listOf("active", "paused").filter { hit(statusLabel(it)!!) } else emptyList()
    MenuPopup(fit.up, alignEnd = false, onDismiss = onDismiss) {
        SideEffect { MenuDebug.last = fit }
        Column(Modifier.widthIn(min = 180.dp, max = maxW).width(IntrinsicSize.Max).heightIn(max = fit.height).menuBox(p).testTag("filtermenu")) {
            MenuSearch(query, tr("search_folder")) { query = it }
            CheckRow(tr("all"), none, "filter-alles") { Ui.clearHabitFilter(withStatus) }
            statuses.forEach { st -> key(st) { CheckRow(statusLabel(st)!!, status == st, if (st == "active") "filter-actief" else "filter-gepauzeerd") { Ui.toggleHabitStatus(st) } } }
            MenuDivider()
            Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState())) {
                if (folders.isNotEmpty()) MenuHeading(tr("filter_folders"))
                folders.forEach { x -> key(x.id) { CheckRow(x.name(db.lang), x.id in f.folders, "filter-map", lead = { FolderIcon(pastel(x.color, p)) }) { Ui.toggleHabitFilter("folder", x.id) } } }
                if (folders.isEmpty()) Box(Modifier.fillMaxWidth().heightIn(min = MENU_ROW).padding(horizontal = 14.dp), contentAlignment = Alignment.CenterStart) {
                    Text(tr("no_folders_found"), color = p.softText, fontSize = 14.sp, letterSpacing = 0.sp, maxLines = 1)
                }
            }
        }
    }
}

/** Tekst en id van de keuze Actief of Gepauzeerd in Habits (null = geen). */
fun statusLabel(s: String): String? = when (s) { "active" -> tr("filter_active"); "paused" -> tr("filter_paused"); else -> null }

/** Klein zoekveld in een menu (38dp, zelfde hoeken). Krijgt niet vanzelf focus: dan zou het toetsenbord de helft van de ruimte innemen. */
@Composable private fun MenuSearch(value: String, placeholder: String, onValue: (String) -> Unit) {
    val p = LocalPal.current
    BasicTextField(value, { onValue(it.take(40)) }, Modifier.fillMaxWidth().padding(4.dp).height(MENU_ROW).semantics { contentDescription = placeholder },
        singleLine = true, textStyle = TextStyle(color = p.ink, fontSize = 15.sp, letterSpacing = 0.sp), cursorBrush = SolidColor(p.acc),
        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, autoCorrectEnabled = false)) { inner ->
        Row(Modifier.fillMaxSize().clip(RoundedCornerShape(12.dp)).border(0.5.dp, p.menuLine, RoundedCornerShape(12.dp)).padding(horizontal = 10.dp),
            verticalAlignment = Alignment.CenterVertically) {
            SvgPaths(SEARCH_ICON, 16.dp, p.softText)
            Box(Modifier.weight(1f).padding(start = 8.dp)) {
                if (value.isEmpty()) Text(placeholder, color = p.softText, fontSize = 15.sp, letterSpacing = 0.sp, maxLines = 1)
                inner()
            }
        }
    }
}

fun sortLabel(k: String) = when (k) { "color" -> tr("by_colour"); "az" -> tr("name_a_z"); "za" -> tr("name_z_a"); "old" -> tr("oldest"); "manual" -> tr("manual"); else -> tr("newest") }

/**
 * 5.1: sorteren als icoon (lijntjes van aflopende lengte, geen pijltjes) met een onzichtbaar aanraakvlak van 44dp.
 * Een klein groen stipje rechtsboven zolang de keuze niet de standaard ("Nieuwste") is. Het menu opent direct onder het icoon, rechts uitgelijnd.
 */
@Composable fun SortIcon(current: String, iconSize: Dp = 24.dp, options: List<String> = SORTS, default: String = "new", onPick: (String) -> Unit) {
    val p = LocalPal.current; val ctx = LocalContext.current
    var open by rememberSaveable { mutableStateOf(false) }
    var anchor by remember { mutableStateOf<Rect?>(null) }
    val fit = menuFit(anchor, MENU_ROW * options.size, MENU_MIN, allowUp = false)
    val inset = (44.dp - iconSize) / 2
    Box(Modifier.size(44.dp).trackAnchor { anchor = it }
        .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, role = Role.DropdownList) { open = true }
        .semantics { contentDescription = tr("sort") + sortLabel(current) }, contentAlignment = Alignment.Center) {
        SvgPaths(SORT, iconSize, photoText(p.ink, strong = true))
        if (current != default) Box(Modifier.align(Alignment.TopStart).offset(x = inset + iconSize - 4.dp, y = inset - 4.dp).size(8.dp).clip(CircleShape).background(p.acc).testTag("sorteer-stip"))
        if (open) MenuPopup(up = false, alignEnd = true, endInset = inset, onDismiss = { open = false }) {
            Column(Modifier.widthIn(min = 140.dp, max = 200.dp).width(IntrinsicSize.Max).heightIn(max = fit.height).menuBox(p).verticalScroll(rememberScrollState()).testTag("sorteermenu")) {
                for (k in options) MenuRow(sortLabel(k), k == current) { onPick(k); open = false; Ui.commit(ctx) }
            }
        }
    }
}

/** 5.5: taalkeuze in Instellingen, als keuzemenu in dezelfde stijl als de sortering. Elke taal staat in zijn eigen naam. */
/** Taalkeuze. 5.9 (7a): [row] = een rij die eruitziet als een keuzeveld (taalnaam links, chevron rechts) over de volle breedte. */
@Composable fun LanguageDropdown(current: String, row: Boolean = false, onPick: (String) -> Unit) {
    val p = LocalPal.current
    var open by rememberSaveable { mutableStateOf(false) }
    var anchor by remember { mutableStateOf<Rect?>(null) }
    val fit = menuFit(anchor, MENU_ROW * I18n.LANGS.size, MENU_MIN, allowUp = true)
    Box(Modifier.then(if (row) Modifier.fillMaxWidth() else Modifier).trackAnchor { anchor = it }) {
        Row(Modifier.then(if (row) Modifier.fillMaxWidth().heightIn(min = 52.dp) else Modifier.heightIn(min = 44.dp)).clip(RoundedCornerShape(if (row) 12.dp else 10.dp))
            .background(p.surface).border(1.dp, p.line, RoundedCornerShape(if (row) 12.dp else 10.dp))
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, role = Role.DropdownList) { open = true }
            .semantics { contentDescription = tr("language") + ": " + (I18n.LANGS[current] ?: current) }
            .then(if (row) Modifier.testTag("taalkeuze") else Modifier)
            .padding(horizontal = 14.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(I18n.LANGS[current] ?: current, color = p.ink, fontSize = if (row) 16.sp else 15.sp, fontWeight = if (row) FontWeight.Normal else FontWeight.SemiBold,
                modifier = if (row) Modifier.weight(1f) else Modifier)
            if (row) SvgPaths(CHEVRON_DOWN, 20.dp, p.muted) else Text(if (open) "  ▴" else "  ▾", color = p.muted, fontSize = 12.sp)
        }
        if (open) MenuPopup(fit.up, alignEnd = false, onDismiss = { open = false }) {
            Column(Modifier.widthIn(min = 160.dp, max = 220.dp).width(IntrinsicSize.Max).heightIn(max = fit.height).menuBox(p).verticalScroll(rememberScrollState()).testTag("taalmenu")) {
                for ((k, name) in I18n.LANGS) MenuRow(name, k == current) { open = false; if (k != current) onPick(k) }
            }
        }
    }
}

/** Toevoegknop (personen en habits toevoegen). 5.5: alleen een donker beige plusteken zonder cirkel (wit in de donkere modus); tikvlak 48dp, geen drukanimatie. */
@Composable fun RoundAddButton(description: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val p = LocalPal.current
    Box(modifier.size(48.dp).clip(CircleShape)
        .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, role = Role.Button, onClick = onClick)
        .semantics { contentDescription = description }, contentAlignment = Alignment.Center) {
        PlusMark(22.dp, 3.dp, p.addPlus)
    }
}

/** Uitleg die alleen de eerste keren verschijnt. De teller staat op het toestel, los van de habitgegevens (niet in back-ups of export). */
object DeviceHints {
    private const val PREFS = "device-ui"
    /** Telt deze opening mee en zegt of de uitleg nog getoond mag worden (de eerste [times] keer). */
    /** 5.12: eenmalige uitleg (gezien = komt niet meer terug) en een vaste keuze op dit toestel. */
    fun seen(ctx: Context, key: String) = ctx.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean("seen-$key", false)
    fun done(ctx: Context, key: String) = ctx.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean("seen-$key", true).apply()
    fun flag(ctx: Context, key: String) = ctx.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean("flag-$key", false)
    fun setFlag(ctx: Context, key: String, on: Boolean) = ctx.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean("flag-$key", on).apply()
    fun firstOpenings(ctx: Context, key: String, times: Int = 5): Boolean {
        val sp = ctx.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE); val n = sp.getInt(key, 0)
        if (n < times) sp.edit().putInt(key, n + 1).apply()
        return n < times
    }
    /** 5.4: zegt of de uitleg nog getoond mag worden: alleen op de eerste [days] verschillende dagen dat het scherm geopend wordt (niet het aantal keren). */
    fun firstDays(ctx: Context, key: String, days: Int = 5): Boolean {
        val sp = ctx.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val seen = sp.getStringSet(key, emptySet())!!.toMutableSet(); val today = java.time.LocalDate.now().toString()
        if (today !in seen && seen.size < days) { seen += today; sp.edit().putStringSet(key, seen).apply() }
        return today in seen
    }
}
