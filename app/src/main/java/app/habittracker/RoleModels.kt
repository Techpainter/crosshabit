package app.habittracker

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import org.json.JSONArray

/**
 * 5.10: de ingebouwde lijst met bekende personen (zoekveld in Inspiratie), gelijk aan src/core/rolemodels.ts op web.
 * Puur: geen Compose en geen opslag. De lijst staat in resources/rolemodels.json (alles lokaal, geen netwerk).
 * Formaat per persoon: n (naam), b (geboren), d (overleden, null = leeft), c (categorie), nl (Nederland/Vlaanderen), a (aliassen), r (rol per taal).
 */
data class RoleModel(val n: String, val b: Int, val d: Int?, val c: String, val nl: Boolean, val a: List<String>, val r: Map<String, String>)

/** Eén treffer in de dropdown: een eigen persoon (inList) of een ingebouwde. */
data class RoleHit(val id: String, val name: String, val sub: String, val inList: Boolean, val model: RoleModel?)

object RoleModels {
    /** Aantal personen in de ingebouwde lijst (één plek om dat later te wijzigen). */
    const val COUNT = 502
    /** Zoveel treffers in de dropdown. */
    const val HITS = 5

    val list: List<RoleModel> by lazy {
        val text = RoleModels::class.java.classLoader?.getResourceAsStream("rolemodels.json")?.use { String(it.readBytes(), Charsets.UTF_8) } ?: return@lazy emptyList()
        val arr = JSONArray(text); val out = ArrayList<RoleModel>(arr.length())
        for (i in 0 until minOf(arr.length(), COUNT)) {
            val o = arr.getJSONObject(i)
            val r = o.getJSONObject("r"); val a = o.optJSONArray("a")
            out += RoleModel(o.getString("n"), o.getInt("b"), if (o.isNull("d")) null else o.getInt("d"), o.optString("c", ""), o.optBoolean("nl", false),
                (0 until (a?.length() ?: 0)).map { a!!.getString(it) }, r.keys().asSequence().associateWith { r.getString(it) })
        }
        out
    }

    /** Rol met jaartallen, zoals de standaardpersonen: "Filosoof, 1724–1804" of "Schrijver, geboren 1947". */
    fun roleLine(m: RoleModel, lang: String): String {
        val role = m.r[lang] ?: m.r["en"] ?: ""
        val years = if (m.d == null) trl(lang, "born_0", m.b.toString()) else "${m.b}–${m.d}"
        return if (role.isEmpty()) years else "$role, $years"
    }

    /** Begint [q] (genormaliseerd) een woord in [k] (genormaliseerd)? Geeft de plek, of null. "et" past op "eten", niet op "blanket". */
    fun wordStartAt(k: String, q: String): Int? {
        if (q.isEmpty()) return null
        var from = 0
        while (true) {
            val i = k.indexOf(q, from); if (i < 0) return null
            if (i == 0 || !Character.isLetterOrDigit(k.codePointBefore(i))) return i
            from = i + 1
        }
    }

    /** 0 = de naam begint met [q], 1 = een ander woord of een alias, null = geen treffer. */
    fun rank(m: RoleModel, q: String): Int? {
        val at = wordStartAt(PersonSearch.norm(m.n), q); if (at != null) return if (at == 0) 0 else 1
        return if (m.a.any { wordStartAt(PersonSearch.norm(it), q) != null }) 1 else null
    }

    class Own(val id: String, val name: String, val about: String)
    class Result(val hits: List<RoleHit>, val exact: Boolean)

    /**
     * Treffers voor [query]: eerst je eigen personen, daarna de ingebouwde lijst; binnen elke groep eerst namen die met de tekst beginnen.
     * Een ingebouwde persoon met dezelfde naam als een eigen persoon telt één keer ("al in je lijst"). [Result.exact]: staat precies deze naam al in je lijst of in de ingebouwde lijst?
     */
    fun hits(list: List<RoleModel>, own: List<Own>, query: String, lang: String, max: Int = HITS): Result {
        val q = PersonSearch.norm(query); if (q.isEmpty()) return Result(emptyList(), false)
        val ownNames = own.map { PersonSearch.norm(it.name) }.toSet()
        val found = ArrayList<Pair<RoleHit, Int>>()
        for (p in own) { val at = wordStartAt(PersonSearch.norm(p.name), q); if (at != null) found += RoleHit(p.id, p.name, p.about, true, null) to (if (at == 0) 0 else 1) }
        for (m in list) {
            // 31 dec: ook als je eigen persoon een andere naam uit de lijst draagt (Cleopatra VII = Cleopatra), telt hij één keer
            if (PersonSearch.norm(m.n) in ownNames || m.a.any { PersonSearch.norm(it) in ownNames }) continue
            val r = rank(m, q); if (r != null) found += RoleHit("rm:" + m.n, m.n, roleLine(m, lang), false, m) to (2 + r)
        }
        val sorted = found.sortedBy { it.second }          // stabiel: binnen een rang blijft de volgorde van de lijst
        // een treffer met precies deze naam (eigen of ingebouwd): geen stippellijn, anders ontstaat er een losse kopie
        return Result(sorted.take(max).map { it.first }, q in ownNames || sorted.any { PersonSearch.norm(it.first.name) == q })
    }
}

/**
 * 5.10: de aangeleverde avatars (assets/avatars) voor personen uit de lijst. 5.11: voor alle 502 personen, 192 px, vierkant (de cirkel
 * komt van het knippen in de app). Een eigen persoon zonder avatar houdt zijn icoon. De koppeling gaat op naam (zonder letterkast en accenten), dus ook een bekende persoon of een
 * persoon die je uit de zoeklijst toevoegt krijgt de goede. Een avatar gaat altijd voor het icoon (dat blijft bewaard).
 */
object Avatars {
    private val byName: Map<String, String> by lazy {
        val text = Avatars::class.java.classLoader?.getResourceAsStream("avatars.json")?.use { String(it.readBytes(), Charsets.UTF_8) } ?: return@lazy emptyMap()
        val arr = JSONArray(text)
        (0 until arr.length()).associate { val o = arr.getJSONObject(it); PersonSearch.norm(o.getString("name")) to o.getString("file") }
    }
    /** Alle bestandsnamen (voor tests). */
    val files: Collection<String> get() = byName.values
    val names: Set<String> get() = byName.keys

    /** Bestandsnaam van de avatar voor een persoon met deze naam, of null. */
    fun fileFor(name: String): String? = PersonSearch.norm(name).let { n -> byName[n] ?: byAlias[n]?.let { byName[it] } }
    /** 31 dec: een andere naam uit de lijst (alias, zoals "Cleopatra VII" voor Cleopatra) wijst naar de avatar van die persoon */
    private val byAlias: Map<String, String> by lazy {
        RoleModels.list.flatMap { m -> m.a.map { PersonSearch.norm(it) to PersonSearch.norm(m.n) } }.toMap()
    }

    private val cache = HashMap<String, ImageBitmap?>()
    fun bitmap(ctx: android.content.Context, file: String): ImageBitmap? = synchronized(cache) {
        cache.getOrPut(file) { runCatching { ctx.assets.open("avatars/$file").use { android.graphics.BitmapFactory.decodeStream(it)?.asImageBitmap() } }.getOrNull() }
    }
}

/** Rond avatarplaatje voor [name], of niets als er geen is (kies met [Avatars.fileFor] of er een is). */
@Composable fun AvatarImage(name: String, size: Dp, modifier: Modifier = Modifier) {
    val ctx = LocalContext.current
    val bmp = remember(name) { Avatars.fileFor(name)?.let { Avatars.bitmap(ctx, it) } } ?: return
    Image(bmp, null, modifier.size(size).clip(CircleShape), contentScale = ContentScale.Crop)       // decoratief: de naam staat ernaast
}
