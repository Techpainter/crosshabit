package app.habittracker

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** 5.5: de vertaalbestanden zijn compleet en consistent (zelfde sleutels, zelfde invulwaarden, alle meervoudsvormen). */
class I18nTest {
    private val ph = Regex("\\{\\d}")
    private fun holes(s: String) = ph.findAll(s).map { it.value }.toSortedSet()

    @Test fun elkeTaal_heeftAlleSleutels_enDezelfdeInvulwaarden() {
        val base = I18n.table("nl"); assertTrue("nl.json geladen", base.size > 500)
        for (lang in I18n.LANGS.keys) {
            val t = I18n.table(lang)
            val missing = base.keys - t.keys; val extra = t.keys - base.keys
            assertTrue("$lang mist: ${missing.take(20)}", missing.isEmpty())
            assertTrue("$lang heeft extra: ${extra.take(20)}", extra.isEmpty())
            for ((k, v) in base) assertEquals("$lang/$k: invulwaarden", holes(v), holes(t.getValue(k)))
            assertTrue("$lang: lege teksten ${t.filterValues { it.isBlank() }.keys}", t.values.none { it.isBlank() })
        }
    }
    @Test fun meervouden_hebbenEnkelvoudEnMeervoud() {
        val keys = I18n.table("nl").keys
        val stems = keys.filter { it.endsWith(".one") || it.endsWith(".other") }.map { it.substringBeforeLast('.') }.toSet()
        for (s in stems) { assertTrue("$s.one", "$s.one" in keys); assertTrue("$s.other", "$s.other" in keys) }
        assertEquals("1 dag", trnl("nl", "n_days", 1)); assertEquals("2 dagen", trnl("nl", "n_days", 2))
        assertEquals("plural fr: 0 = enkelvoud", "one", I18n.plural("fr", 0)); assertEquals("other", I18n.plural("de", 0))
    }
    @Test fun dagletters_zevenPerTaal() {
        for (lang in I18n.LANGS.keys) assertEquals(lang, 7, dayLetters(lang).size)
    }
    @Test fun onbekendeTaal_valtTerugOpEngels_toestelTaal() {
        assertEquals("en", I18n.deviceLang(java.util.Locale.JAPAN)); assertEquals("de", I18n.deviceLang(java.util.Locale.GERMANY))
        assertEquals("es", I18n.deviceLang(java.util.Locale.forLanguageTag("es-MX"))); assertEquals("nl", I18n.deviceLang(java.util.Locale.forLanguageTag("nl-BE")))
        assertEquals(I18n.get("en", "settings"), I18n.get("xx", "settings"))
    }
    @Test fun standaardinhoud_inElkeTaal() {
        for (lang in I18n.LANGS.keys) for (s in STD_HABITS) assertTrue("$lang ${s.key}", s.name.of(lang).isNotBlank() && !s.name.of(lang).startsWith("c_"))
    }
}
