package app.habittracker

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.composed
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

/*
 * 5.13 (gelijk aan web bglayer.tsx en backgrounds.ts): achtergrondfoto's.
 * Volgorde: de persoon die je vandaag bent (bekend: de beelden uit assets/backgrounds; eigen: je eigen foto's), anders de achtergrond
 * van de app uit Instellingen, anders geen. Elke 10 minuten op de klok een ander beeld (:00, :10, ...). In de persoonskaart kun je een
 * beeld aantikken (10 minuten), nog een tik op het huidige zet het vast tot middernacht; nog een tik maakt het los.
 * De keuze en eigen foto's staan alleen op dit toestel, niet in de export (zoals op web).
 * Android toont alleen staande beelden (telefoonformaat).
 */

/** Doorzichtigheid van kaarten en balkjes (1 = dicht). Alleen kleiner dan 1 zolang er een achtergrondfoto is. */
val LocalCardA = compositionLocalOf { 1f }
/** 30 dec: het palet van het thema zelf, zonder de tekstkleuren die zich aan een te donkere of te lichte foto aanpassen */
val LocalThemePal = compositionLocalOf { LightPal }
/**
 * 30 dec (Techpainter): de tekstkleuren van het thema terug, voor vlakken met een eigen, dekkende achtergrond (menu's, onderbladen,
 * zoekvelden): daar hoort de tekst niet mee te veranderen met de foto.
 */
@Composable fun themeText(): Pal { val t = LocalThemePal.current; return LocalPal.current.copy(ink = t.ink, muted = t.muted, softText = t.softText, tabText = t.tabText, addPlus = t.addPlus) }

/** Een gekleurde habit, mapbalk of mapchip: de mapkleur met een vaste basis van 0,85, die ook de schuif "Kaarten en balkjes" volgt. */
@Composable fun colorFill(c: Color): Color = c.copy(alpha = c.alpha * .85f * LocalCardA.current)

/** Gekozen beeld (gelijk aan web BgChoice). */
data class BgChoice(val key: String, val i: Int, val until: Long, val pinned: Boolean = false)

object Backdrop {
    const val ROTATE_MIN = 10
    const val APP = "app"
    private const val PIN = "bg-pin"
    /** Telt op bij elke wijziging (keuze, eigen foto), zodat de laag en de kaarten opnieuw tekenen. */
    var version by mutableIntStateOf(0)
    var choice by mutableStateOf<BgChoice?>(null)
    private var loaded = false

    fun rotationAt(minute: Int, n: Int) = if (n > 0) (minute / ROTATE_MIN) % n else -1
    fun chosenIndex(c: BgChoice?, key: String?, n: Int, now: Long = System.currentTimeMillis()) =
        if (c != null && c.key == key && now < c.until && c.i < n) c.i else -1
    fun isPinned(c: BgChoice?, key: String?, n: Int, now: Long = System.currentTimeMillis()) = c?.pinned == true && chosenIndex(c, key, n, now) >= 0
    private fun endOfDay(now: Long, zone: ZoneId = ZoneId.systemDefault()) =
        java.time.Instant.ofEpochMilli(now).atZone(zone).toLocalDate().plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()
    fun makeChoice(key: String, i: Int, now: Long, pinned: Boolean) = BgChoice(key, i, if (pinned) endOfDay(now) else now + ROTATE_MIN * 60_000L, pinned)
    /** Een ander beeld = dat beeld 10 minuten (of vast, als er al iets vaststond); het huidige = vastzetten, of losmaken als het al vaststond. */
    fun tapChoice(c: BgChoice?, key: String, i: Int, nowI: Int, n: Int, now: Long = System.currentTimeMillis()): BgChoice? {
        val pinned = isPinned(c, key, n, now)
        if (i != nowI) return makeChoice(key, i, now, pinned)
        return if (pinned) null else makeChoice(key, i, now, true)
    }

    private fun prefs(ctx: Context) = ctx.applicationContext.getSharedPreferences("device-ui", Context.MODE_PRIVATE)
    fun load(ctx: Context) {
        if (loaded) return; loaded = true
        choice = runCatching { JSONObject(prefs(ctx).getString(PIN, null) ?: return).let { o ->
            BgChoice(o.getString("key"), o.getInt("i"), o.getLong("until"), o.optBoolean("pinned")) } }.getOrNull()
            ?.takeIf { it.pinned && System.currentTimeMillis() < it.until }
    }
    fun tap(ctx: Context, key: String, i: Int, nowI: Int, n: Int) {
        val c = tapChoice(choice, key, i, nowI, n); choice = c
        prefs(ctx).edit().apply { if (c?.pinned == true) putString(PIN, JSONObject().put("key", c.key).put("i", c.i).put("until", c.until).put("pinned", true).toString()) else remove(PIN) }.apply()
        version++
    }
    /** Standaardinhoud herstellen: gekozen en vastgezette beelden terug naar wisselen op de klok. */
    fun clearChoice(ctx: Context) { choice = null; prefs(ctx).edit().remove(PIN).apply(); version++ }

    /* ---------------- eigen foto's (per persoon vier vakjes, de app één) ---------------- */

    private fun dir(ctx: Context) = File(ctx.filesDir, "backgrounds").apply { mkdirs() }
    fun ownFile(ctx: Context, owner: String, slot: Int) = File(dir(ctx), "${owner.replace(Regex("[^A-Za-z0-9_-]"), "_")}-$slot.jpg")
    fun hasOwn(ctx: Context, owner: String, slot: Int) = ownFile(ctx, owner, slot).isFile
    /** Vakjes met een foto; dezelfde foto in meer vakjes telt één keer (gelijk aan web). */
    fun ownSlots(ctx: Context, owner: String): List<Int> {
        val seen = HashSet<Long>()
        return (0..3).filter { k -> val f = ownFile(ctx, owner, k); f.isFile && seen.add(f.length() * 31 + f.readBytes().contentHashCode()) }
    }
    fun saveOwn(ctx: Context, owner: String, slot: Int, bmp: Bitmap) {
        ownFile(ctx, owner, slot).outputStream().use { bmp.compress(Bitmap.CompressFormat.JPEG, 80, it) }; Images.drop(ownFile(ctx, owner, slot).path); version++
    }
    fun removeOwn(ctx: Context, owner: String, slot: Int) { ownFile(ctx, owner, slot).delete(); Images.drop(ownFile(ctx, owner, slot).path); version++ }
    /** Opnieuw beginnen: alle eigen achtergronden weg. */
    fun removeEverything(ctx: Context) { dir(ctx).listFiles()?.forEach { it.delete() }; prefs(ctx).edit().remove(HIDDEN).apply(); Images.clear(); version++ }
    fun removeAllOwn(ctx: Context, owner: String) { for (k in 0..3) ownFile(ctx, owner, k).delete(); Images.clear(); version++ }

    /* 30 dec (Techpainter: in Persoon bewerken ontbraken de foto's van een bekend persoon): bij een bekend persoon staan de meegeleverde
       foto's in de vier vakjes. Een eigen foto in een vakje gaat voor; een meegeleverde foto weghalen bewaart dat op dit toestel. */
    private const val HIDDEN = "bg-hidden"
    private fun hidden(ctx: Context): Set<String> = prefs(ctx).getStringSet(HIDDEN, emptySet()) ?: emptySet()
    fun isHidden(ctx: Context, key: String, slot: Int) = "$key:$slot" in hidden(ctx)
    fun setHidden(ctx: Context, key: String, slot: Int, on: Boolean) {
        val now = hidden(ctx).toMutableSet(); if (on) now += "$key:$slot" else now -= "$key:$slot"
        prefs(ctx).edit().putStringSet(HIDDEN, now).apply(); version++
    }
    /** de meegeleverde foto voor vakje [slot] van een bekend persoon (ook als hij weggehaald is), of null */
    fun famousAt(p: Person, slot: Int): String? = p.key?.let { FAMOUS_BG[it] }?.getOrNull(slot)?.let { "asset:backgrounds/$it" }
    /** Beelden voor deze persoon in vaste volgorde: per vakje de eigen foto, anders (bij een bekend persoon) de meegeleverde, tenzij weggehaald. */
    fun rowFor(ctx: Context, p: Person): List<String> {
        val own = ownSlots(ctx, p.id).toSet()
        return (0..3).mapNotNull { k ->
            if (hasOwn(ctx, p.id, k)) (if (k in own) ownFile(ctx, p.id, k).path else null)
            else famousAt(p, k)?.takeIf { !isHidden(ctx, p.key!!, k) }
        }
    }
    /** Het beeld nu: persoon die je vandaag bent, anders de app-achtergrond, anders null. */
    fun current(ctx: Context, minute: Int): String? {
        load(ctx)
        val p = AppStore.db.overridePerson(today())
        if (p != null) {
            val row = rowFor(ctx, p)
            if (row.isNotEmpty()) { val key = p.key ?: p.id; val ch = chosenIndex(choice, key, row.size); return row[if (ch >= 0) ch else rotationAt(minute, row.size)] }
        }
        return if (hasOwn(ctx, APP, 0)) ownFile(ctx, APP, 0).path else null
    }
}

/** Alleen voor tests: een vaste minuut van de dag. */
object TestClock { var minute by mutableStateOf<Int?>(null) }

/** Minuut van de dag, ververst op elke hele minuut. */
@Composable fun rememberMinute(): Int {
    TestClock.minute?.let { return it }
    var m by androidx.compose.runtime.remember { mutableIntStateOf(LocalTime.now().let { it.hour * 60 + it.minute }) }
    LaunchedEffect(Unit) {
        while (true) {
            val now = LocalTime.now(); delay((60 - now.second) * 1000L - now.nano / 1_000_000 + 50)
            m = LocalTime.now().let { it.hour * 60 + it.minute }
        }
    }
    return m
}

/** Kleine cache voor beelden (achtergrond en vakjes), zodat wisselen niet hapert. */
object Images {
    private val cache = object : android.util.LruCache<String, ImageBitmap>(6) {}
    fun drop(key: String) { cache.remove(key); cache.remove("$key@thumb") }
    fun clear() = cache.evictAll()
    /** [path] is "asset:..." of een bestandspad; [maxW] begrenst de breedte (voor vakjes). */
    /** 22 dec: gemiddelde helderheid (0..1) van het bovenste derde van een beeld; daar staat "Leef als …". */
    private val lumCache = HashMap<String, Float>()
    suspend fun topLuminance(ctx: Context, path: String): Float? {
        lumCache[path]?.let { return it }
        return withContext(Dispatchers.IO) {
            runCatching {
                val opts = BitmapFactory.Options().apply { inSampleSize = 16 }
                val bmp = (if (path.startsWith("asset:")) ctx.assets.open(path.removePrefix("asset:")).use { BitmapFactory.decodeStream(it, null, opts) }
                    else BitmapFactory.decodeFile(path, opts)) ?: return@runCatching null
                var sum = 0.0; var n = 0
                for (y in 0 until maxOf(1, bmp.height / 3)) for (x in 0 until bmp.width) {
                    val c = bmp.getPixel(x, y); sum += (0.2126 * ((c shr 16) and 255) + 0.7152 * ((c shr 8) and 255) + 0.0722 * (c and 255)) / 255.0; n++
                }
                (sum / maxOf(1, n)).toFloat().also { lumCache[path] = it }
            }.getOrNull()
        }
    }
    suspend fun load(ctx: Context, path: String, maxW: Int = 1080): ImageBitmap? {
        val k = if (maxW < 1080) "$path@thumb" else path
        cache.get(k)?.let { return it }
        return withContext(Dispatchers.IO) {
            runCatching {
                val opts = BitmapFactory.Options().apply { inSampleSize = if (maxW < 1080) 4 else 1 }
                val bmp = if (path.startsWith("asset:")) ctx.assets.open(path.removePrefix("asset:")).use { BitmapFactory.decodeStream(it, null, opts) }
                    else BitmapFactory.decodeFile(path, opts)
                bmp?.asImageBitmap()?.also { cache.put(k, it) }
            }.getOrNull()
        }
    }
}

/** De vaste laag achter alles; vervaagt rustig naar een volgend beeld (met animaties beperken: snel). */
@Composable fun BgLayer(path: String?, pct: Int) {
    val ctx = LocalContext.current; val reduced = rememberReducedMotion()
    // 22 dec (wens van Techpainter): een eenmalig sterk geblurde kopie voor het laagje bovenin en de doorzichtige kaarten.
    // 31 dec (Techpainter: het glas achter de tabs kwam later op dan de rest van de foto): de foto telt pas als ook de wazige kopieën klaar
    // zijn, zodat de scherpe foto, het glas en de kaarten op precies hetzelfde moment beginnen met invagen
    // lint ziet de toewijzing aan value hieronder niet (vals alarm)
    @Suppress("ProduceStateDoesNotAssignValue")
    val img by produceState<ImageBitmap?>(null, path, Backdrop.version) {
        val b = path?.let { Images.load(ctx, it) }
        if (b != null) Frost.swap(Frost.make(b), Frost.make(b, cards = true))
        value = b
    }
    // 22 dec (Techpainter: de wazige foto wisselde sneller dan de achtergrond zelf): de wazige kopieën vagen in dezelfde tijd over
    LaunchedEffect(img) { if (img != null && Frost.mix < 1f) androidx.compose.animation.core.Animatable(0f).animateTo(1f, tween(if (reduced) 150 else 2500)) { Frost.mix = value } }
    // 30 dec (Techpainter: de wazige foto achter de tabs liep een seconde achter op de schuifregelaar): alleen het verschijnen en verdwijnen
    // van een foto vaagt rustig; de zichtbaarheid uit Instellingen volgt de regelaar meteen, net als de foto zelf
    val present by androidx.compose.animation.core.animateFloatAsState(if (path != null && img != null) 1f else 0f,
        tween(if (reduced) 150 else 2500), label = "achtergrond-glas")
    val nowPct = present * pct / 100f; val isShown = path != null && img != null; val target = if (isShown) pct / 100f else 0f
    androidx.compose.runtime.SideEffect { Frost.pct = nowPct; Frost.setTarget(isShown, target) }      // gelezen in de compositie, zodat elke stap doorkomt
    // 31 dec (Techpainter: ook bij uitvagen liep het glas niet gelijk): de scherpe foto vaagt met dezelfde waarde als het glas (nowPct);
    // verdwijnt hij, dan blijft de laatste foto staan tot hij helemaal weg is. Overvloeien gebeurt alleen nog tussen twee foto's.
    val held = remember { arrayOfNulls<ImageBitmap>(1) }; if (img != null) held[0] = img else if (present <= .001f) held[0] = null
    // is hij helemaal weg, dan valt de laag weg (geen extra overvloei naar leeg); een nieuwe foto komt dan vanzelf op met het glas mee
    val shown = img ?: held[0]
    if (shown != null) Crossfade(shown, animationSpec = tween(if (reduced) 150 else 2500), label = "achtergrond") { b ->
        Image(b, null, Modifier.fillMaxSize().alpha(nowPct).testTag("achtergrond"), contentScale = ContentScale.Crop)
    } else Box(Modifier.fillMaxSize())
}

/** Middernacht voorbij: een vastgezet beeld vervalt vanzelf (until); deze hulp is er voor tests. */
fun bgDay(): LocalDate = LocalDate.now()


/**
 * 22 dec (wens van Techpainter): "blur" op Android. Android kan niet wazig maken wat áchter een element ligt; daarom tekenen we
 * een eenmalig sterk geblurde, kleine kopie van de achtergrondfoto precies op de plek waar die op het scherm staat. Zo lijkt het
 * bovenste blok (datum, tabs, zoekrij) van wazig glas met een lichte tint, en tonen doorzichtige kaarten de foto wazig erachter.
 * De blur wordt alleen opnieuw gemaakt als de foto wisselt.
 */
object Frost {
    /** geblurde foto (klein), null zonder achtergrondfoto */
    var img by mutableStateOf<ImageBitmap?>(null)
    /** zichtbaarheid van de foto (0..1), zoals in Instellingen */
    var pct by androidx.compose.runtime.mutableFloatStateOf(0f)
    /** 31 dec: hoe ver de teksten op de foto al omgeslagen zijn naar wit (donkere foto) of bijna zwart (lichte foto); vaagt in 0,9 s mee (MainActivity) */
    var darkAnim by androidx.compose.runtime.mutableFloatStateOf(0f)
    var lightAnim by androidx.compose.runtime.mutableFloatStateOf(0f)
    /**
     * 31 dec (Techpainter: wit worden en terugkeren ging niet snel genoeg): de zichtbaarheid waar de foto naartoe gaat (0 als hij verdwijnt).
     * De teksten kiezen hun kleur hierop, dus meteen bij het begin van het wisselen en niet pas halverwege het invagen van de foto.
     */
    var tpct by androidx.compose.runtime.mutableFloatStateOf(0f)
    /** wanneer een foto voor het laatst verscheen of verdween (ms); kort daarna vagen de teksten mee, bij de schuifregelaar slaan ze meteen om */
    var shownAt = 0L
    private var shown = false
    fun setTarget(isShown: Boolean, target: Float) { if (isShown != shown) { shown = isShown; shownAt = System.currentTimeMillis() }; if (tpct != target) tpct = target }
    /** zoals [darkPage] en [lightPage], maar voor de foto zoals hij straks staat */
    fun darkTarget(p: Pal): Boolean = !p.dark && img != null && tpct > 0f && (.9f + (lum - .9f) * tpct) < DARK_PAGE
    fun lightTarget(p: Pal): Boolean = p.dark && img != null && tpct > 0f && (.15f + (lum - .15f) * tpct) > .58f
    /** schermmaat (px), voor dezelfde uitsnede als de foto zelf (ContentScale.Crop, midden) */
    var screenW = 0f; var screenH = 0f
    /** gemiddelde helderheid (0..1) van de huidige foto */
    var lum by androidx.compose.runtime.mutableFloatStateOf(1f)
    /**
     * 22 dec (wens van Techpainter): staat er in licht een foto die (met de gekozen zichtbaarheid) te donker is, dan komt tekst die los op
     * de pagina staat (To-do's, Gedaan, de uitleg onder de lijst) in wit, zodat hij leesbaar blijft.
     */
    // 30 dec (Techpainter): de grijze teksten op de foto worden eerder wit, al bij een middeldonkere foto (was onder .5)
    fun darkPage(p: Pal): Boolean = !p.dark && img != null && pct > 0f && (.9f + (lum - .9f) * pct) < DARK_PAGE
    val DARK_PAGE = .64f
    /** 30 dec (Techpainter): het omgekeerde in donker: een lichte foto, waarop lichte tekst slecht leesbaar is */
    fun lightPage(p: Pal): Boolean = p.dark && img != null && pct > 0f && (.15f + (lum - .15f) * pct) > .58f
    /** de foto botst met de tekstkleur van het thema (donkere foto in licht, lichte foto in donker) */
    fun clashes(p: Pal): Boolean = darkTarget(p) || lightTarget(p)      // 31 dec: net als de tekstkleur op de foto zoals hij straks staat
    /**
     * 30 dec (Techpainter): hoe licht een kaart oogt met [cardA] dekking: de kaartkleur gemengd met de foto die erdoor schijnt. Botst dat met de
     * tekstkleur van het thema (een donkere kaart in licht, een lichte kaart in donker), dan passen de teksten zich aan.
     */
    fun cardsClash(p: Pal, cardA: Float): Boolean {
        if (img == null || tpct <= 0f) return false      // 31 dec: op de foto zoals hij straks staat (meteen omslaan bij het wisselen)
        val base = if (p.dark) .15f else .9f; val photo = base + (lum - base) * tpct
        val surf = if (p.dark) .14f else .96f
        val eff = cardA * surf + (1f - cardA) * photo
        return if (p.dark) eff > .55f else eff < .5f
    }
    /** lichte tint over de blur: beige in licht, donker in donker */
    fun tint(p: Pal): Color = p.bg.copy(alpha = if (p.dark) .28f else .2f)      // 22 dec (Techpainter): minder dekkend

    /** 22 dec (Techpainter): minder wazige kopie voor de kaarten (habits), en de vorige kopieën voor een rustige overgang */
    var cardImg by mutableStateOf<ImageBitmap?>(null)
    var prevImg: ImageBitmap? = null; var prevCard: ImageBitmap? = null
    /** 0..1: hoe ver de overgang van de vorige naar de huidige foto is (gelijk met het vervagen van de achtergrond zelf) */
    var mix by androidx.compose.runtime.mutableFloatStateOf(1f)
    /** Nieuwe foto: de huidige wordt de vorige, en de overgang begint opnieuw. */
    fun swap(top: ImageBitmap, card: ImageBitmap) { prevImg = img; prevCard = cardImg; img = top; cardImg = card; mix = if (prevImg == null) 1f else 0f }

    suspend fun make(src: ImageBitmap, @Suppress("UNUSED_PARAMETER") cards: Boolean = false): ImageBitmap = withContext(Dispatchers.Default) {
        var b = src.asAndroidBitmap()
        if (b.config == Bitmap.Config.HARDWARE || b.config == null) b = b.copy(Bitmap.Config.ARGB_8888, false)
        // 22 dec (Techpainter): minder zware blur, de foto blijft beter herkenbaar.
        // 31 dec (Techpainter: liever iets meer blurry dan dat details van de foto leesbaar zijn, maar niet al te blurry): kaarten en pil
        // even wazig als het glas onder de tabs
        val w = 120; val h = maxOf(1, Math.round(b.height * w.toFloat() / b.width))
        val mid = Bitmap.createScaledBitmap(b, w * 3, h * 3, true); val small = Bitmap.createScaledBitmap(mid, w, h, true)
        val px = IntArray(w * h); small.getPixels(px, 0, w, 0, 0, w, h)
        repeat(2) { boxBlur(px, w, h, 2) }
        // 22 dec: gemiddelde helderheid van de foto, voor witte tekst op een donkere achtergrond
        var sum = 0.0; for (c in px) sum += (.2126 * ((c shr 16) and 255) + .7152 * ((c shr 8) and 255) + .0722 * (c and 255)) / 255.0
        lum = (sum / px.size).toFloat()
        Bitmap.createBitmap(px, w, h, Bitmap.Config.ARGB_8888).asImageBitmap()
    }

    /** Snelle vierkante blur (horizontaal en verticaal), randen herhaald. */
    private fun boxBlur(px: IntArray, w: Int, h: Int, r: Int) {
        val tmp = IntArray(px.size); val n = 2 * r + 1
        fun pass(src: IntArray, dst: IntArray, len: Int, lines: Int, step: Int, lineStep: Int) {
            for (l in 0 until lines) {
                val base = l * lineStep
                for (i in 0 until len) {
                    var a = 0; var rr = 0; var g = 0; var bb = 0
                    for (k in -r..r) { val c = src[base + (i + k).coerceIn(0, len - 1) * step]; a += c ushr 24; rr += (c shr 16) and 255; g += (c shr 8) and 255; bb += c and 255 }
                    dst[base + i * step] = ((a / n) shl 24) or ((rr / n) shl 16) or ((g / n) shl 8) or (bb / n)
                }
            }
        }
        pass(px, tmp, w, h, 1, w)          // rijen
        pass(tmp, px, h, w, w, 1)          // kolommen
    }
}

/**
 * Tekent het "glas": de achtergrondkleur en de geblurde foto op zijn schermplek (30 dec, wens van Techpainter: zonder lichte of donkere
 * tint, alleen wazig), van [top] tot [bottom] (lokaal),
 * met onderaan een uitloop van [fade] px. [origin] = schermplek van de linkerbovenhoek van dit element. Over de hele schermbreedte.
 */
fun androidx.compose.ui.graphics.drawscope.DrawScope.drawFrost(p: Pal, origin: androidx.compose.ui.geometry.Offset, top: Float, bottom: Float,
                                                              fade: Float = 0f, alpha: Float = 1f, tint: Boolean = false, fullWidth: Boolean = true, w: Float = -1f, card: Boolean = false) {
    if (alpha <= 0f || bottom + fade <= top) return
    val left = if (fullWidth) -origin.x else 0f; val w = if (fullWidth && Frost.screenW > 0f) Frost.screenW else if (w > 0f) w else size.width
    val rect = androidx.compose.ui.geometry.Rect(left, top, left + w, bottom + fade)
    val layer = alpha < 1f || fade > 0f
    val cv = drawContext.canvas
    if (layer) cv.saveLayer(rect, androidx.compose.ui.graphics.Paint().also { it.alpha = alpha })
    // 22 dec (Techpainter: soms bleef een kaart dicht): bij kaarten geen dichte ondergrond; lukt de wazige foto even niet, dan blijft de kaart doorzichtig
    val cur = if (card) Frost.cardImg ?: Frost.img else Frost.img; val prev = if (card) Frost.prevCard ?: Frost.prevImg else Frost.prevImg
    // 31 dec (Techpainter: de blur moet bij 50 % hetzelfde zijn als bij 100 %): ook onder kaarten een dichte ondergrond in de achtergrondkleur,
    // zodra de wazige foto getekend kan worden; anders scheen bij een lagere zichtbaarheid de scherpe foto door de kaart heen
    if (!card || (cur != null && Frost.pct > 0f && Frost.screenW > 0f)) drawRect(p.bg.copy(alpha = 1f), rect.topLeft, rect.size)
    if (cur != null && Frost.pct > 0f && Frost.screenW > 0f) {
        clipRect(rect.left, rect.top, rect.right, rect.bottom) {
            // 22 dec (Techpainter: dunne lijntjes bij scrollen): op de subpixel nauwkeurig, zodat de delen naadloos op elkaar aansluiten
            fun one(im: ImageBitmap, a: Float) {
                if (a <= 0f) return
                val sw = Frost.screenW; val sh = Frost.screenH; val sc = maxOf(sw / im.width, sh / im.height)
                val dx = (sw - im.width * sc) / 2f - origin.x; val dy = (sh - im.height * sc) / 2f - origin.y
                withTransform({ translate(dx, dy); scale(sc, sc, androidx.compose.ui.geometry.Offset.Zero) }) { drawImage(im, alpha = a) }
            }
            // net als de achtergrond zelf: de oude foto vaagt weg terwijl de nieuwe opkomt
            val m = Frost.mix
            if (prev != null && m < 1f) { one(prev, Frost.pct * (1f - m)); one(cur, Frost.pct * m) } else one(cur, Frost.pct)
        }
    }
    if (tint) drawRect(Frost.tint(p), rect.topLeft, rect.size)
    // 30 dec (Techpainter: een flinterdun lijntje waar het verloop ophield): geen rechte overgang maar een zachte S-curve, die aan beide
    // kanten vlak in- en uitloopt, zodat er geen zichtbare knik (en dus geen lijntje) aan het eind van het verloop ontstaat
    if (fade > 0f) drawRect(androidx.compose.ui.graphics.Brush.verticalGradient(*FADE_STOPS, startY = bottom, endY = bottom + fade),
        rect.topLeft, rect.size, blendMode = androidx.compose.ui.graphics.BlendMode.DstIn)
    if (layer) cv.restore()
}

/** stappen van de zachte S-curve (smoothstep) voor de uitloop onderaan het glas */
private val FADE_STOPS: Array<Pair<Float, Color>> = Array(9) { i -> val x = i / 8f; val e = x * x * (3f - 2f * x); x to Color.Black.copy(alpha = 1f - e) }

/**
 * Doorzichtige kaart op een foto: eerst de geblurde foto op de plek van de kaart, dan de kaartkleur erover.
 * Leest de scrollstand bij het tekenen, zodat de foto stil blijft staan terwijl de kaart erover schuift.
 */
fun Modifier.frostBehind(p: Pal): Modifier = this.then(Modifier.composed {
    val me = androidx.compose.runtime.remember { arrayOfNulls<androidx.compose.ui.layout.LayoutCoordinates>(1) }
    // 22 dec (Techpainter: de foto in de kaarten stond soms niet gelijk met de achtergrond): de plek wordt bij het tekenen opgevraagd
    // (niet onthouden), ook met de schaal van een kaart die even veert, zodat de foto erachter altijd precies op de achtergrond aansluit
    Modifier.onGloballyPositioned { me[0] = it }
        .drawBehind {
            Ui.scroll?.value; Frost.pct; Frost.mix
            val c = me[0]?.takeIf { it.isAttached } ?: return@drawBehind
            // 22 dec (Techpainter: soms bleef een kaart dicht): alleen als de foto echt getekend kan worden; anders niets, zodat de kaart
            // gewoon doorzichtig blijft in plaats van een dichte achtergrond te krijgen
            if (Frost.img == null || Frost.screenW <= 0f || Frost.screenH <= 0f || Frost.pct <= 0.01f) return@drawBehind
            val tl = c.localToRoot(androidx.compose.ui.geometry.Offset.Zero)
            val br = c.localToRoot(androidx.compose.ui.geometry.Offset(size.width, size.height))
            val sx = if (size.width > 0f) (br.x - tl.x) / size.width else 1f; val sy = if (size.height > 0f) (br.y - tl.y) / size.height else 1f
            if (kotlin.math.abs(sx - 1f) < .002f && kotlin.math.abs(sy - 1f) < .002f) drawFrost(p, tl, 0f, size.height, tint = false, fullWidth = false, card = true)
            else scale(1f / sx, 1f / sy, androidx.compose.ui.geometry.Offset.Zero) {
                // in een geschaalde kaart: tekenen in schermmaat, dan terugschalen
                drawFrost(p, tl, 0f, size.height * sy, tint = false, fullWidth = false, w = size.width * sx, card = true)
            }
        }
})

/**
 * 30 dec (wens van Techpainter): tekst en kleine icoontjes die direct op de achtergrondfoto staan, volgen de helderheid van de foto: wit op een
 * donkere foto, bijna zwart op een lichte foto (met een zachte schaduw). Zonder botsing de gewone kleur [normal].
 */
@Composable fun photoText(normal: Color, strong: Boolean = false): Color {
    // 31 dec (Techpainter: in één klap wit bij Leef als): vloeiend van de gewone kleur naar wit of bijna zwart
    val p = LocalPal.current; val d = if (p.dark) 0f else Frost.darkAnim; val l = if (p.dark) Frost.lightAnim else 0f
    var c = normal
    if (l > 0f) c = androidx.compose.ui.graphics.lerp(c, Color(0xFF1B1814).copy(alpha = if (strong) 1f else .86f), l)
    if (d > 0f) c = androidx.compose.ui.graphics.lerp(c, Color.White.copy(alpha = if (strong) 1f else .9f), d)
    return c
}
@Composable fun photoShadow(): androidx.compose.ui.text.TextStyle {
    val p = LocalPal.current; val d = if (p.dark) 0f else Frost.darkAnim; val l = if (p.dark) Frost.lightAnim else 0f
    return when {
        d > 0f -> androidx.compose.ui.text.TextStyle(shadow = androidx.compose.ui.graphics.Shadow(Color(0x66000000).copy(alpha = .4f * d), androidx.compose.ui.geometry.Offset(0f, 1.5f), 4f))
        l > 0f -> androidx.compose.ui.text.TextStyle(shadow = androidx.compose.ui.graphics.Shadow(Color(0x80FFFFFF).copy(alpha = .5f * l), androidx.compose.ui.geometry.Offset(0f, 1.5f), 4f))
        else -> androidx.compose.ui.text.TextStyle.Default
    }
}
