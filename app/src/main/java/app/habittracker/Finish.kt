package app.habittracker

import android.content.Context
import org.json.JSONArray
import kotlin.random.Random

/*
 * Fase 5: quotes (de stemmingsknoppen zijn in 4.0 vervallen).
 * De quotes staan in een apart databestand (assets/quotes.json): alleen citaten waarvan de auteur bekend en betrouwbaar is.
 */

/** Categorie: M = motivatie & inspiratie, H = gewoontes & consistentie, D = discipline & doorzetten, P = vooruitgang & persoonlijke groei. */
class Quote(val texts: Map<String, String>, val authors: Map<String, String>, val cat: String = "") {
    val nl get() = texts["nl"] ?: ""
    val en get() = texts["en"] ?: ""
    /** 5.5: tekst in de taal van de app; ontbreekt die, dan het Engels. */
    fun text(lang: String) = texts[lang] ?: texts[I18n.FALLBACK] ?: nl
    /** Naam van de auteur zoals in die taal gebruikelijk (bijv. Laozi / Lao Tse); anders de internationale vorm. */
    fun by(lang: String) = authors[lang] ?: authors["en"] ?: ""
}

object Quotes {
    @Volatile private var list: List<Quote>? = null
    fun all(ctx: Context): List<Quote> = list ?: synchronized(this) {
        list ?: try {
            val a = JSONArray(ctx.assets.open("quotes.json").bufferedReader(Charsets.UTF_8).use { it.readText() })
            (0 until a.length()).map { i -> a.getJSONObject(i).let { o ->
                val au = o.getString("author")
                val texts = I18n.LANGS.keys.mapNotNull { l -> o.optString(l).takeIf { it.isNotEmpty() }?.let { l to it } }.toMap()
                // auteur: "author" is de internationale vorm; "authorNl", "authorDe", … alleen waar die taal een eigen vorm heeft
                val authors = I18n.LANGS.keys.associateWith { l -> o.optString("author" + l.replaceFirstChar { it.uppercase() }).ifEmpty { au } }
                Quote(texts, authors, o.optString("cat")) } }
        } catch (e: Exception) { emptyList() }.also { list = it }
    }
    /** De quote van de dag (zelfde de hele dag). */
    fun ofDay(size: Int, epochDay: Long): Int = if (size == 0) -1 else (epochDay % size).toInt()
    /** Een willekeurige andere quote: nooit dezelfde twee keer achter elkaar. */
    fun next(size: Int, current: Int, rnd: Random = Random.Default): Int = when {
        size <= 0 -> -1
        size == 1 -> 0
        else -> { val k = rnd.nextInt(size - 1); if (k >= current) k + 1 else k }
    }
}
