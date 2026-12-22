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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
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
    fun removeEverything(ctx: Context) { dir(ctx).listFiles()?.forEach { it.delete() }; Images.clear(); version++ }
    fun removeAllOwn(ctx: Context, owner: String) { for (k in 0..3) ownFile(ctx, owner, k).delete(); Images.clear(); version++ }

    /** Beelden voor deze persoon (bekend: asset-paden; eigen: bestanden), in vaste volgorde. */
    fun rowFor(ctx: Context, p: Person): List<String> {
        val fam = p.key?.let { FAMOUS_BG[it] }
        if (fam != null) return fam.map { "asset:backgrounds/$it" }
        return ownSlots(ctx, p.id).map { ownFile(ctx, p.id, it).path }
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
    val img by produceState<ImageBitmap?>(null, path, Backdrop.version) { value = path?.let { Images.load(ctx, it) } }
    Crossfade(img, animationSpec = tween(if (reduced) 150 else 2500), label = "achtergrond") { b ->
        if (b != null) Image(b, null, Modifier.fillMaxSize().alpha(pct / 100f).testTag("achtergrond"), contentScale = ContentScale.Crop)
        else Box(Modifier.fillMaxSize())
    }
}

/** Middernacht voorbij: een vastgezet beeld vervalt vanzelf (until); deze hulp is er voor tests. */
fun bgDay(): LocalDate = LocalDate.now()
