package app.habittracker

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 5.10: gegevens die de webversie bewaart en Android nog niet gebruikt (Leef vandaag als, achtergrondinstellingen), blijven bewaard en komen ongewijzigd terug.
 * Velden die Android wel gebruikt (once, skip, completions, doneOrder, pausedCategories) zijn gewone velden en worden in PlanningTest en LogicTest getest.
 * Het testbestand is een echte export van web 5.15 (gemaakt met de code van de webversie).
 */
class PassThroughTest {
    private fun fixture(): JSONObject = JSONObject(javaClass.classLoader!!.getResourceAsStream("web515-export.json")!!.bufferedReader(Charsets.UTF_8).use { it.readText() })

    private fun same(a: Any?, b: Any?): Boolean = when {
        a is JSONObject && b is JSONObject -> a.similar(b)
        a is JSONArray && b is JSONArray -> a.similar(b)
        a is Number && b is Number -> a.toLong() == b.toLong() && a.toDouble() == b.toDouble()
        else -> a == b
    }

    /** Alles wat [a] bevat, staat ook in [b] met dezelfde waarde (b mag meer hebben). Geeft de afwijkende paden terug. */
    private fun missing(a: Any?, b: Any?, path: String = ""): List<String> = when {
        a is JSONObject && b is JSONObject -> a.keys().asSequence().flatMap { k -> if (!b.has(k)) sequenceOf("$path/$k ontbreekt") else missing(a.get(k), b.get(k), "$path/$k").asSequence() }.toList()
        a is JSONArray && b is JSONArray -> if (a.length() != b.length()) listOf("$path: lengte ${a.length()} <> ${b.length()}") else (0 until a.length()).flatMap { missing(a.get(it), b.get(it), "$path[$it]") }
        else -> if (same(a, b)) emptyList() else listOf("$path: $a <> $b")
    }

    @Test fun rootSleutelsKomenTerug() {
        val src = fixture(); val out = Json.writeV2(Json.readV2(src)!!)
        for (k in Json.PASS_ROOT) { assertTrue("$k staat in het testbestand", src.has(k)); assertTrue("$k ongewijzigd", same(src.get(k), out.opt(k))) }
    }

    @Test fun instellingenKomenTerug() {
        val src = fixture().getJSONObject("settings"); val out = Json.writeV2(Json.readV2(fixture())!!).getJSONObject("settings")
        for (k in Json.PASS_SETTINGS) { assertTrue("$k staat in het testbestand", src.has(k)); assertTrue("$k ongewijzigd", same(src.get(k), out.opt(k))) }
    }

    @Test fun takenEnHabitsKomenTerug() {
        val src = fixture(); val out = Json.writeV2(Json.readV2(src)!!)
        fun byId(a: JSONArray) = (0 until a.length()).map { a.getJSONObject(it) }.associateBy { it.getString("id") }
        val st = byId(src.getJSONArray("tasks")); val ot = byId(out.getJSONArray("tasks"))
        var tasksWith = 0
        for ((id, t) in st) if (t.has("completions")) { tasksWith++; assertTrue("taak $id", same(t.get("completions"), ot.getValue(id).opt("completions"))) }
        assertTrue(tasksWith > 0)
        val sh = byId(src.getJSONArray("habits")); val oh = byId(out.getJSONArray("habits"))
        var habitsWith = 0
        for ((id, h) in sh) for (k in listOf("once", "skip")) if (h.has(k)) { habitsWith++; assertTrue("habit $id $k", same(h.get(k), oh.getValue(id).opt(k))) }
        assertTrue(habitsWith >= 2)
    }

    @Test fun allesWatWebSchreefKomtTerug() {
        val src = fixture(); val out = Json.writeV2(Json.readV2(src)!!)
        assertEquals(emptyList<String>(), missing(src, out))
    }

    @Test fun tweedeRondeIsStabiel() {
        val one = Json.writeV2(Json.readV2(fixture())!!)
        val two = Json.writeV2(Json.readV2(one)!!)
        assertTrue(one.similar(two))
    }

    @Test fun kopieVanHabitHoudtDoorgegevenVelden() {
        val h = Json.readV2(fixture())!!.habits.first { it.onceDates.isNotEmpty() || it.skipDates.isNotEmpty() }
        assertEquals(h.onceDates, h.copy().onceDates); assertEquals(h.skipDates, h.copy().skipDates)
    }

    @Test fun zonderNieuweSleutelsBlijftHetZoalsHetWas() {
        val out = Json.writeV2(Db.seeded("nl").also { it.addMissingDefaults() })
        for (k in Json.PASS_ROOT) assertFalse(k, out.has(k))
        for (k in Json.PASS_SETTINGS) assertFalse(k, out.getJSONObject("settings").has(k))
        val habits = out.getJSONArray("habits"); for (i in 0 until habits.length()) for (k in listOf("once", "skip")) assertFalse(k, habits.getJSONObject(i).has(k))
    }

    @Test fun teGrootWordtGenegeerd() {
        val src = fixture(); src.put("lastPerson", "x".repeat(1_100_000))
        val d = Json.readV2(src)!!
        assertFalse(Json.writeV2(d).has("lastPerson"))
        assertNotNull(Json.writeV2(d).opt("dayOverride")); assertNull(d.extraRoot?.let { JSONObject(it).opt("lastPerson") })
    }

    @Test fun onbekendeAndereSleutelsWordenGenegeerd() {
        val src = fixture(); src.put("verzonnen", 1); src.getJSONObject("settings").put("verzonnen", 2)
        val out = Json.writeV2(Json.readV2(src)!!)
        assertFalse(out.has("verzonnen")); assertFalse(out.getJSONObject("settings").has("verzonnen"))
    }
}
