package app.habittracker

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 5.11: velden die web sinds 19 december in de export zet (dagen per tijdstip, pauze per map, icoon in plaats van avatar, deadline).
 * Android leest ze en schrijft ze ongewijzigd terug. Het testbestand is een echte export van de webversie van 21 december.
 */
class WebFieldsTest {
    private fun fixture(): JSONObject = JSONObject(javaClass.classLoader!!.getResourceAsStream("web517-export.json")!!.bufferedReader(Charsets.UTF_8).use { it.readText() })
    private fun byId(a: JSONArray, id: String): JSONObject = (0 until a.length()).map { a.getJSONObject(it) }.first { it.optString("id") == id }

    @Test fun dagenPerTijdstipKomenTerug() {
        val src = fixture(); val d = Json.readV2(src)!!
        val h = d.habits.first { it.timeDays.isNotEmpty() }
        assertEquals(mapOf("07:00" to listOf(1, 2, 3, 4, 5), "21:00" to listOf(6, 7)), h.timeDays)
        val out = byId(Json.writeV2(d).getJSONArray("habits"), h.id).getJSONObject("timeDays")
        assertTrue(byId(src.getJSONArray("habits"), h.id).getJSONObject("timeDays").similar(out))
    }

    @Test fun pauzePerMapOokOngesorteerd() {
        val d = Json.readV2(fixture())!!
        assertTrue(d.folder(NEW_FOLDER)!!.paused); assertTrue(d.folder("folder:rest")!!.paused)
        val out = Json.writeV2(d).getJSONArray("folders")
        assertTrue(byId(out, NEW_FOLDER).optBoolean("paused")); assertTrue(byId(out, "folder:rest").optBoolean("paused"))
        assertFalse("niet gepauzeerd = geen sleutel", (0 until out.length()).map { out.getJSONObject(it) }.filter { !it.optBoolean("paused") }.any { it.has("paused") })
    }

    @Test fun iconFirstEnDeadline() {
        val d = Json.readV2(fixture())!!
        assertTrue(d.person("person:franklin")!!.iconFirst)
        val t = d.tasks.first { it.deadline != null }; assertEquals("2026-12-24", t.deadline)
        val out = Json.writeV2(d)
        assertTrue(byId(out.getJSONArray("persons"), "person:franklin").getBoolean("iconFirst"))
        assertEquals("2026-12-24", byId(out.getJSONArray("tasks"), t.id).getString("deadline"))
    }

    @Test fun ongeldigeWaardenVallenWeg() {
        val src = fixture(); val h = src.getJSONArray("habits").getJSONObject(0)
        h.put("timeDays", JSONObject().put("7:00", JSONArray(listOf(1))).put("08:00", JSONArray(listOf(0, 8, 2, 2, "x"))).put("09:00", JSONArray()))
        src.getJSONArray("tasks").getJSONObject(0).put("deadline", "morgen")
        val d = Json.readV2(src)!!
        assertEquals(mapOf("08:00" to listOf(2)), d.habit(h.getString("id"))!!.timeDays)
        assertTrue(d.tasks.all { it.deadline == null })
    }
}
