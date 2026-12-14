package app.habittracker

import androidx.compose.ui.graphics.Color
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Locale

/** 5.10: hulpfuncties van de nieuwe Maand (percentage, weekstart, kleuren); gelijk aan monthstats.ts en de kleurhulp op web. */
class MonthStatsTest {
    @Test fun percentage_volgensDeTaal_enStreepjeZonderGeplandeDagen() {
        assertEquals("9%", formatPercent(1.0 / 11, Locale("nl", "NL"), "-"))
        assertEquals("100%", formatPercent(1.0, Locale.ENGLISH, "-"))
        assertEquals("0%", formatPercent(0.0, Locale("de", "DE"), "-").replace(" ", ""))
        assertEquals("-", formatPercent(null, Locale("nl", "NL"), "-"))
    }

    @Test fun weekstart_volgensDeTaal() {
        assertEquals(1, firstDayOfWeek(Locale("nl", "NL"))); assertEquals(1, firstDayOfWeek(Locale("de", "DE")))
        assertEquals(7, firstDayOfWeek(Locale.US))
    }

    @Test fun celkleur_witOfDonkereInkt_enMapkleurLeesbaarOpDeKaart() {
        val inkDark = Color(0xFF2B2620)
        assertEquals(inkDark, cellInk(Color(0xFFFFF3B0)))                      // heel licht: donkere cijfers
        assertEquals(Color.White, cellInk(Color(0xFF1F3A5F)))                  // donker: witte cijfers
        for (hex in PASTELS) {
            val fill = folderFill(hex)!!
            for ((surface, dark) in listOf(Color(0xFFFFFFFF) to false, Color(0xFF23272D) to true)) {
                val c = folderStrong(fill, surface, dark)
                assertTrue("$hex op ${if (dark) "donker" else "licht"}: ${contrastRatio(c, surface)}", contrastRatio(c, surface) >= 4.5)
            }
        }
    }
}
