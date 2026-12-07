package app.habittracker

import org.json.JSONObject
import java.util.Locale

/*
 * 5.5: meertaligheid. Alle zichtbare teksten staan in centrale vertaalbestanden: src/main/resources/i18n/<taal>.json
 * (sleutel → tekst, invulwaarden als {0}, {1}). Een zesde taal = één extra bestand plus één regel in [LANGS].
 * Meervouden: sleutel.one en sleutel.other (zie [plural]). Ontbreekt een tekst, dan het Engels; ontbreekt die ook, de sleutel.
 */
object I18n {
    /** Ondersteunde talen, met hun eigen naam (voor de taalkeuze). */
    val LANGS = linkedMapOf("nl" to "Nederlands", "en" to "English", "de" to "Deutsch", "fr" to "Français", "es" to "Español")
    const val FALLBACK = "en"
    private val cache = HashMap<String, Map<String, String>>()

    @Synchronized fun table(lang: String): Map<String, String> = cache.getOrPut(lang) {
        val stream = I18n::class.java.classLoader?.getResourceAsStream("i18n/$lang.json") ?: return@getOrPut emptyMap()
        val o = JSONObject(stream.bufferedReader(Charsets.UTF_8).use { it.readText() })
        o.keys().asSequence().associateWith { o.getString(it) }
    }
    fun has(lang: String, key: String) = table(lang).containsKey(key)
    fun get(lang: String, key: String): String = table(lang)[key] ?: table(FALLBACK)[key] ?: key
    fun fmt(lang: String, key: String, args: Array<out Any?>): String {
        var s = get(lang, key)
        args.forEachIndexed { i, a -> s = s.replace("{$i}", a.toString()) }
        return s
    }
    /** Meervoudsvorm: Frans telt 0 en 1 als enkelvoud, de andere talen alleen 1. */
    fun plural(lang: String, n: Int): String = if (n == 1 || (lang == "fr" && n == 0)) "one" else "other"
    /** Taal voor een nieuwe installatie: de taal van het toestel als die ondersteund wordt, anders Engels. */
    fun deviceLang(locale: Locale = Locale.getDefault()): String = locale.language.lowercase().let { if (it in LANGS) it else FALLBACK }
    fun locale(lang: String): Locale = when (lang) {
        "en" -> Locale.forLanguageTag("en-GB"); "de" -> Locale.GERMANY; "fr" -> Locale.FRANCE; "es" -> Locale.forLanguageTag("es-ES"); else -> Locale.forLanguageTag("nl-NL")
    }
}

/** Tekst in de taal van de app (leest de taal via [AppStore.db], dus schermen tekenen opnieuw bij een taalwissel). */
fun tr(key: String, vararg args: Any?): String = I18n.fmt(AppStore.db.lang, key, args)
/** Tekst in een opgegeven taal (achtergrondtaken, meldingen, spraak). */
fun trl(lang: String, key: String, vararg args: Any?): String = I18n.fmt(lang, key, args)
/** Meervoud: [key].one of [key].other; {0} is het aantal. */
fun trn(key: String, n: Int, vararg args: Any?): String = AppStore.db.lang.let { l -> I18n.fmt(l, "$key.${I18n.plural(l, n)}", arrayOf<Any?>(n, *args)) }
fun trnl(lang: String, key: String, n: Int, vararg args: Any?): String = I18n.fmt(lang, "$key.${I18n.plural(lang, n)}", arrayOf<Any?>(n, *args))

/** Vertaalbare standaardinhoud (namen, Doel-teksten, categorieën, mappen): een sleutel in de vertaalbestanden. */
class Tr(val key: String) {
    fun of(lang: String) = I18n.get(lang, key)
    /** Alle vertalingen (om een tekst te herkennen, ongeacht de taal waarin hij is opgeslagen). */
    fun all(): List<String> = I18n.LANGS.keys.map { of(it) }
    val nl get() = of("nl")
    val en get() = of("en")
}
