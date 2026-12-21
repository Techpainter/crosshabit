package app.habittracker

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.database.ContentObserver
import android.os.Handler
import android.os.Looper
import android.provider.CalendarContract
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset

/*
 * 5.12 (wens van Techpainter): afspraken uit de agenda-apps op dit toestel (Google Agenda, Samsung Agenda, enz.) in Dag,
 * tussen de geplande habits. Alleen lezen, met toestemming (READ_CALENDAR). Op web gebeurt dit met een .ics-bestand;
 * op Android leest de app de agenda's van het toestel live: wijzigingen in de agenda-app zie je meteen.
 * Niets hiervan gaat mee in de export; aan of uit is een keuze per toestel.
 */

/** Afspraak op één dag, zoals Dag hem toont (tijden in de tijdzone van het toestel). Gelijk aan web AgItem. */
data class AgItem(val key: String, val title: String, val loc: String, val allDay: Boolean, val start: String, val end: String, val notes: String = "")

/** Ruwe rij uit CalendarContract.Instances. */
data class AgRow(val id: Long, val title: String?, val loc: String?, val allDay: Boolean, val begin: Long, val end: Long, val desc: String?)

object Agenda {
    private const val KEY = "agenda-on"
    /** Telt op bij elke wijziging in de agenda van het toestel (of aan/uit), zodat Dag opnieuw leest. */
    var version by mutableIntStateOf(0)
    /** Aan of uit op dit toestel (onthouden in de toestelvoorkeuren). */
    var on by mutableStateOf(false)
    private var loaded = false
    /** Voor tests: een eigen bron in plaats van het toestel. */
    var source: ((Long, Long) -> List<AgRow>)? = null
    private var observer: ContentObserver? = null

    fun load(ctx: Context) { if (!loaded) { loaded = true; on = DeviceHints.flag(ctx, KEY) } }
    fun set(ctx: Context, value: Boolean) { on = value; DeviceHints.setFlag(ctx, KEY, value); watch(ctx); version++ }
    fun granted(ctx: Context) = source != null ||
        ctx.checkSelfPermission(Manifest.permission.READ_CALENDAR) == PackageManager.PERMISSION_GRANTED

    /** Live meelezen: bij een wijziging in een agenda-app leest Dag opnieuw. */
    fun watch(ctx: Context) {
        load(ctx)
        val cr = ctx.applicationContext.contentResolver
        if (on && granted(ctx) && observer == null && source == null) {
            val o = object : ContentObserver(Handler(Looper.getMainLooper())) { override fun onChange(selfChange: Boolean) { version++ } }
            runCatching { cr.registerContentObserver(CalendarContract.CONTENT_URI, true, o); observer = o }
        } else if ((!on || !granted(ctx)) && observer != null) { runCatching { cr.unregisterContentObserver(observer!!) }; observer = null }
    }

    /** Afspraken op [date] (yyyy-MM-dd); leeg als het uit staat of als er geen toestemming is. */
    fun itemsOn(ctx: Context, date: String, zone: ZoneId = ZoneId.systemDefault()): List<AgItem> {
        load(ctx)
        if (!on || !granted(ctx)) return emptyList()
        val day = LocalDate.parse(date)
        // ruim genoeg om ook hele-dag-afspraken (in UTC) te vangen
        val from = day.minusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()
        val to = day.plusDays(2).atStartOfDay(zone).toInstant().toEpochMilli()
        val rows = runCatching { (source ?: { a, b -> query(ctx, a, b) })(from, to) }.getOrDefault(emptyList())
        return toItems(rows, date, zone)
    }

    private fun query(ctx: Context, from: Long, to: Long): List<AgRow> {
        val proj = arrayOf(CalendarContract.Instances.EVENT_ID, CalendarContract.Instances.TITLE, CalendarContract.Instances.EVENT_LOCATION,
            CalendarContract.Instances.ALL_DAY, CalendarContract.Instances.BEGIN, CalendarContract.Instances.END, CalendarContract.Instances.DESCRIPTION,
            CalendarContract.Instances.VISIBLE, CalendarContract.Instances.STATUS)
        val out = ArrayList<AgRow>()
        CalendarContract.Instances.query(ctx.contentResolver, proj, from, to)?.use { c ->
            while (c.moveToNext()) {
                if (c.getInt(7) == 0) continue                                                    // agenda staat verborgen in de agenda-app
                if (c.getInt(8) == CalendarContract.Instances.STATUS_CANCELED) continue
                out += AgRow(c.getLong(0), c.getString(1), c.getString(2), c.getInt(3) == 1, c.getLong(4), c.getLong(5), c.getString(6))
            }
        }
        return out
    }

    /**
     * Rijen naar de afspraken van één dag. Hele dagen staan in UTC (Android-afspraak); een afspraak met tijd telt op elke dag
     * waarop hij loopt, en begint op een volgende dag om 00:00. Gesorteerd: hele dagen eerst, dan op begintijd.
     */
    fun toItems(rows: List<AgRow>, date: String, zone: ZoneId): List<AgItem> {
        val day = LocalDate.parse(date)
        val dayStart = day.atStartOfDay(zone).toInstant().toEpochMilli(); val dayEnd = day.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()
        val out = ArrayList<AgItem>()
        for (r in rows) {
            val title = r.title?.trim().takeUnless { it.isNullOrEmpty() } ?: continue
            if (r.allDay) {
                val s = Instant.ofEpochMilli(r.begin).atZone(ZoneOffset.UTC).toLocalDate()
                val e = Instant.ofEpochMilli(maxOf(r.end, r.begin + 1)).atZone(ZoneOffset.UTC).toLocalDate()
                if (day < s || day >= e.coerceAtLeast(s.plusDays(1))) continue
                out += AgItem("${r.id}@${r.begin}", title, r.loc?.trim() ?: "", true, "", "", cleanNotes(r.desc))
            } else {
                if (r.end <= dayStart && r.end > r.begin || r.begin >= dayEnd) continue
                if (r.end == r.begin && (r.begin < dayStart || r.begin >= dayEnd)) continue
                val st = if (r.begin < dayStart) "00:00" else hm(r.begin, zone)
                val en = if (r.end <= r.begin) "" else if (r.end >= dayEnd) "24:00" else hm(r.end, zone)
                out += AgItem("${r.id}@${r.begin}", title, r.loc?.trim() ?: "", false, st, en, cleanNotes(r.desc))
            }
        }
        return out.sortedWith(compareBy({ !it.allDay }, { it.start }, { it.title }))
    }

    private fun hm(ms: Long, zone: ZoneId): String = Instant.ofEpochMilli(ms).atZone(zone).toLocalTime().let { "%02d:%02d".format(it.hour, it.minute) }

    /** Notities opgeschoond (gelijk aan web cleanNotes): zonder vergaderlinks, hoogstens twee regels. */
    fun cleanNotes(raw: String?): String {
        if (raw.isNullOrBlank()) return ""
        val noHtml = raw.replace(Regex("<[^>]+>"), " ").replace("&nbsp;", " ").replace("&amp;", "&")
        val lines = noHtml.lines().map { it.trim() }.filter { it.isNotEmpty() }
            .filter { !Regex("https?://\\S*(meet|zoom|teams|webex|whereby)", RegexOption.IGNORE_CASE).containsMatchIn(it) }
            .filter { !it.all { ch -> ch == '-' || ch == '─' || ch == '=' || ch == '_' } }
        return lines.take(2).joinToString(" ").take(160)
    }
}
