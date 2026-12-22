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

    /* ---------------- 5.13: lokale agenda als .ics-bestand (bijvoorbeeld Fossify Agenda) ---------------- */

    private const val ICS_URI = "agenda-ics-uri"; private const val ICS_TREE = "agenda-ics-tree"
    /** Voor tests: tekst van het bestand in plaats van een echt bestand. */
    var icsSource: (() -> String?)? = null
    private var icsCache: Triple<String, Long, List<Ics.Event>>? = null
    private fun prefs(ctx: Context) = ctx.applicationContext.getSharedPreferences("device-ui", Context.MODE_PRIVATE)
    fun icsFile(ctx: Context): String? = prefs(ctx).getString(ICS_URI, null)
    fun icsFolder(ctx: Context): String? = prefs(ctx).getString(ICS_TREE, null)
    fun hasIcs(ctx: Context) = icsSource != null || icsFile(ctx) != null || icsFolder(ctx) != null
    /** Een bestand of een map kiezen (een map: telkens het nieuwste .ics-bestand erin, zoals de automatische back-ups van Fossify). */
    fun setIcs(ctx: Context, uri: android.net.Uri, folder: Boolean) {
        runCatching { ctx.contentResolver.takePersistableUriPermission(uri, android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION) }
        prefs(ctx).edit().apply { if (folder) { putString(ICS_TREE, uri.toString()); remove(ICS_URI) } else { putString(ICS_URI, uri.toString()); remove(ICS_TREE) } }.apply()
        icsCache = null; version++
    }
    fun clearIcs(ctx: Context) {
        listOfNotNull(icsFile(ctx), icsFolder(ctx)).forEach { u -> runCatching { ctx.contentResolver.releasePersistableUriPermission(android.net.Uri.parse(u), android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION) } }
        prefs(ctx).edit().remove(ICS_URI).remove(ICS_TREE).apply(); icsCache = null; version++
    }
    /** Het bestand dat nu gelezen wordt (bij een map het nieuwste .ics), met naam en tijdstip van wijzigen. */
    data class IcsDoc(val uri: android.net.Uri, val name: String, val modified: Long)
    fun icsDoc(ctx: Context): IcsDoc? {
        icsFile(ctx)?.let { u -> val uri = android.net.Uri.parse(u)
            return runCatching { ctx.contentResolver.query(uri, arrayOf(android.provider.DocumentsContract.Document.COLUMN_DISPLAY_NAME, android.provider.DocumentsContract.Document.COLUMN_LAST_MODIFIED), null, null, null)?.use { c ->
                if (c.moveToFirst()) IcsDoc(uri, c.getString(0) ?: "", if (c.isNull(1)) 0L else c.getLong(1)) else null } }.getOrNull() ?: IcsDoc(uri, uri.lastPathSegment ?: "", 0L) }
        val tree = icsFolder(ctx)?.let { android.net.Uri.parse(it) } ?: return null
        return runCatching {
            val kids = android.provider.DocumentsContract.buildChildDocumentsUriUsingTree(tree, android.provider.DocumentsContract.getTreeDocumentId(tree))
            var best: IcsDoc? = null
            ctx.contentResolver.query(kids, arrayOf(android.provider.DocumentsContract.Document.COLUMN_DOCUMENT_ID, android.provider.DocumentsContract.Document.COLUMN_DISPLAY_NAME,
                android.provider.DocumentsContract.Document.COLUMN_LAST_MODIFIED), null, null, null)?.use { c ->
                while (c.moveToNext()) {
                    val name = c.getString(1) ?: continue; if (!name.lowercase().endsWith(".ics")) continue
                    val mod = if (c.isNull(2)) 0L else c.getLong(2)
                    if (best == null || mod > best!!.modified) best = IcsDoc(android.provider.DocumentsContract.buildDocumentUriUsingTree(tree, c.getString(0)), name, mod)
                }
            }
            best
        }.getOrNull()
    }
    /** De afspraken uit het bestand (gelezen bij elke wijziging van het bestand; anders uit het geheugen). */
    fun icsEvents(ctx: Context): List<Ics.Event> {
        icsSource?.let { src -> return src()?.let { Ics.parse(it) } ?: emptyList() }
        val doc = icsDoc(ctx) ?: return emptyList()
        icsCache?.let { (u, m, ev) -> if (u == doc.uri.toString() && m == doc.modified && m != 0L) return ev }
        val text = runCatching { ctx.contentResolver.openInputStream(doc.uri)?.use { it.readBytes().take(20 * 1024 * 1024).toByteArray().toString(Charsets.UTF_8) } }.getOrNull() ?: return emptyList()
        val ev = Ics.keepRelevant(Ics.parse(text), today())
        icsCache = Triple(doc.uri.toString(), doc.modified, ev)
        return ev
    }

    /** Afspraken op [date] (yyyy-MM-dd): uit de agenda's van Android (met toestemming) en uit het .ics-bestand; dubbele één keer. */
    fun itemsOn(ctx: Context, date: String, zone: ZoneId = ZoneId.systemDefault()): List<AgItem> {
        load(ctx)
        val fromIcs = if (hasIcs(ctx)) runCatching { Ics.itemsOn(icsEvents(ctx), date, zone) }.getOrDefault(emptyList()) else emptyList()
        val fromPhone = phoneItemsOn(ctx, date, zone)
        val seen = fromPhone.map { it.title.lowercase() + "|" + it.start + "|" + it.allDay }.toHashSet()
        return (fromPhone + fromIcs.filter { seen.add(it.title.lowercase() + "|" + it.start + "|" + it.allDay) })
            .sortedWith(compareBy({ !it.allDay }, { it.start }, { it.title }))
    }

    private fun phoneItemsOn(ctx: Context, date: String, zone: ZoneId): List<AgItem> {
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

    /** Notities opgeschoond (gelijk aan web cleanNotes). */
    fun cleanNotes(raw: String?): String = Ics.cleanNotes((raw ?: "").replace(Regex("<[^>]+>"), "\n").replace("&nbsp;", " ").replace("&amp;", "&"))
}
