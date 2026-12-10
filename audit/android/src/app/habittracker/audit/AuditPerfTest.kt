package app.habittracker.audit

import android.app.Application
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import app.habittracker.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.LocalDate

/** Audit stap 6: 10 habits, 5000 afvinkingen over ±3 jaar. Tijden zijn JVM-metingen onder Robolectric (geen toestel). */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class AuditPerfTest {
    private val app: Application = ApplicationProvider.getApplicationContext()

    @Test fun prestaties5000Afvinkingen() {
        app.getSharedPreferences("habit-tracker", Context.MODE_PRIVATE).edit().clear().commit()
        AppStore.resetForTests(app)
        val db = AppStore.dbRaw
        val hs = (1..10).map { db.createHabit("Perf $it", if (it % 2 == 0) "%02d:00".format(6 + it) else null, ALL_DAYS, null) }
        val start = LocalDate.now().minusDays(1095); var n = 0; var i = 0
        while (n < 5000) { val h = hs[i % 10]; val d = start.plusDays((i * 7L / 10) % 1095).toString(); if (!db.isChecked(h.id, d)) { db.toggleCheck(h.id, d); n++ }; i++ }
        val dag = today()
        repeat(20) { db.todayParts(dag) }                      // opwarmen
        val t0 = System.nanoTime(); repeat(100) { db.todayParts(dag) }; val tp = (System.nanoTime() - t0) / 100 / 1e6
        val t1 = System.nanoTime(); repeat(5) { AppStore.save() }; val ts = (System.nanoTime() - t1) / 5 / 1e6
        val json = Json.writeV2(db).toString()
        println("AUDIT PERF Android: habits=${db.habits.size} checks=${db.checks.size} todayParts=%.3f ms save=%.2f ms json=%d bytes (%.0f kB)".format(tp, ts, json.length, json.toByteArray().size / 1024.0))
    }
}
