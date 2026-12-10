package app.habittracker.audit

import android.app.Application
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import app.habittracker.*
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Audit (niet in de gewone testsuite): gedrag van AppStore bij beschadigde of onbekende opslag, en de inhoud van opslag en export. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class AuditStoreTest {
    private val app: Application = ApplicationProvider.getApplicationContext()
    private val prefs get() = app.getSharedPreferences("habit-tracker", Context.MODE_PRIVATE)

    /** H-A1: kapotte JSON in SharedPreferences. */
    @Test fun hA1_kapotteJson_crashtInit() {
        prefs.edit().putString(AppStore.KEY_V2, "{\"app\":\"habit-tracker\",\"versie\":2,\"habits\":[").commit()
        val e = runCatching { AppStore.resetForTests(app) }.exceptionOrNull()
        println("AUDIT H-A1: uitzondering = ${e?.javaClass?.name}: ${e?.message}")
        assertNotNull("H-A1: init gooit een uitzondering bij kapotte JSON", e)
        assertTrue(e is org.json.JSONException)
    }

    /** H-A2: onbekende dataversie → standaardinhoud, en save() overschrijft de oude waarde. */
    @Test fun hA2_onbekendeVersie_overschrijftData() {
        val oud = JSONObject().put("app", "habit-tracker").put("versie", 3).put("habits", org.json.JSONArray().put(JSONObject().put("id", "x1").put("name", "MIJN EIGEN HABIT")))
            .toString()
        prefs.edit().putString(AppStore.KEY_V2, oud).commit()
        AppStore.resetForTests(app)
        val na = prefs.getString(AppStore.KEY_V2, null)!!
        println("AUDIT H-A2: na init versie=${JSONObject(na).optInt("versie")}, bevat eigen habit=${na.contains("MIJN EIGEN HABIT")}, habits=${AppStore.dbRaw.habits.size}")
        val bewaard = prefs.all.values.any { it is String && it.contains("MIJN EIGEN HABIT") }
        println("AUDIT H-A2: oude waarde nog ergens in SharedPreferences = $bewaard; sleutels = ${prefs.all.keys}")
        assertFalse("H-A2: oude data is overschreven", bewaard)
    }

    /** H-A4: wat staat er in de opslag, en wat zit er in de export? */
    @Test fun hA4_opslagVersusExport() {
        prefs.edit().clear().commit(); AppStore.resetForTests(app)
        val db = AppStore.dbRaw
        val h = db.createHabit("Audit", "08:00", ALL_DAYS, null); db.toggleCheck(h.id, today()); db.addTask("Brood", today())
        AppStore.save()
        val opgeslagen = prefs.all
        println("AUDIT H-A4: SharedPreferences-sleutels (habit-tracker) = ${opgeslagen.keys.sorted()}")
        val v2 = JSONObject(opgeslagen[AppStore.KEY_V2] as String)
        val exp = JSONObject(Json.exportText(db))
        val inOpslag = v2.keys().asSequence().toSortedSet(); val inExport = exp.keys().asSequence().toSortedSet()
        println("AUDIT H-A4: velden opslag = $inOpslag")
        println("AUDIT H-A4: alleen in export = ${inExport - inOpslag}; alleen in opslag = ${inOpslag - inExport}")
        println("AUDIT H-A4: export bevat habits=${exp.getJSONArray("habits").length()} checks=${exp.getJSONArray("checks").length()} persons=${exp.getJSONArray("persons").length()} tasks=${exp.optJSONArray("tasks")?.length()} archive=${exp.optJSONArray("archive")?.length()} settings=${exp.has("settings")} geexporteerd=${exp.optString("geexporteerd")}")
        val other = app.getSharedPreferences("device-ui", Context.MODE_PRIVATE).all.keys
        println("AUDIT H-A4: andere opslag device-ui = $other")
        // terug importeren geeft dezelfde inhoud
        val back = Json.parseImport(exp.toString())!!
        assertEquals(Json.writeV2(db).toString(), Json.writeV2(back).toString())
        assertTrue(inExport.containsAll(inOpslag))
    }

    /** H-E: een versleutelde envelop (sectie 3a) wordt nu niet herkend. */
    @Test fun hE_envelopWordtGeweigerd() {
        val env = JSONObject().put("app", "habit-tracker").put("formaat", 1).put("versleuteld", true).put("kdf", "PBKDF2-SHA256")
            .put("iteraties", 600000).put("zout", "AAAAAAAAAAAAAAAAAAAAAA==").put("iv", "AAAAAAAAAAAAAAAA").put("data", "AAAA")
        assertNull("H-E: parseImport kent het versleutelde formaat niet", Json.parseImport(env.toString()))
    }
}
