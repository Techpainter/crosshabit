package app.habittracker

import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.temporal.ChronoUnit

/*
 * 5.13 (wens van Techpainter, 22 dec): afspraken uit een agendabestand (.ics, RFC 5545) alleen lezen, voor agenda's die niet in de agenda
 * van Android staan, zoals een lokale agenda in Fossify Agenda. Gelijk aan web agenda.ts: herhalingen dagelijks, wekelijks (met dagen),
 * maandelijks (dag van de maand of "2e dinsdag"), jaarlijks; met INTERVAL, COUNT, UNTIL, EXDATE en losse wijzigingen (RECURRENCE-ID).
 * Tijden met TZID of in UTC worden omgezet naar de tijdzone van het toestel; "zwevende" tijden blijven zoals ze zijn.
 */
object Ics {
    data class Rule(val f: Char, val i: Int, val c: Int? = null, val u: String? = null, val by: List<Pair<Int, Int>>? = null)
    data class Event(val uid: String, val title: String, val loc: String, val allDay: Boolean, val notes: String,
                     val date: String, val hm: String, val zone: String, val dur: Int, val rule: Rule?, val ex: MutableList<String>)
    private val DAYS = listOf("MO", "TU", "WE", "TH", "FR", "SA", "SU")
    private const val MAX_EVENTS = 3000

    private class Line(val name: String, val params: Map<String, String>, val value: String)
    private fun lines(text: String): List<Line> {
        val joined = ArrayList<String>()
        for (l in text.replace("\r\n", "\n").replace('\r', '\n').split('\n')) {
            if ((l.startsWith(" ") || l.startsWith("\t")) && joined.isNotEmpty()) joined[joined.size - 1] = joined.last() + l.substring(1) else joined += l
        }
        return joined.filter { it.isNotBlank() }.map { l ->
            val c = l.indexOf(':'); val head = if (c < 0) l else l.substring(0, c); val value = if (c < 0) "" else l.substring(c + 1)
            val parts = head.split(';'); val params = HashMap<String, String>()
            for (p in parts.drop(1)) { val e = p.indexOf('='); if (e > 0) params[p.substring(0, e).uppercase()] = p.substring(e + 1).trim('"') }
            Line(parts[0].uppercase(), params, value)
        }
    }
    private fun unescape(v: String) = v.replace(Regex("\\\\n", RegexOption.IGNORE_CASE), " ").replace(Regex("\\\\([,;\\\\])"), "$1").trim()
    private fun validZone(z: String) = runCatching { ZoneId.of(z) }.isSuccess

    private class When(val date: String, val hm: String, val zone: String, val allDay: Boolean)
    private fun whenOf(value: String, params: Map<String, String>): When? {
        val m = Regex("^(\\d{4})(\\d{2})(\\d{2})(?:T(\\d{2})(\\d{2})(\\d{2})?(Z)?)?$").find(value.trim()) ?: return null
        val g = m.groupValues; val date = "${g[1]}-${g[2]}-${g[3]}"
        if (g[4].isEmpty() || params["VALUE"] == "DATE") return When(date, "00:00", "", true)
        val hm = "${g[4]}:${g[5]}"
        if (g[7] == "Z") return When(date, hm, "UTC", false)
        val tz = params["TZID"]
        return When(date, hm, if (tz != null && validZone(tz)) tz else "", false)
    }
    private fun zoneOf(z: String, local: ZoneId) = if (z == "") local else if (z == "UTC") ZoneOffset.UTC else ZoneId.of(z)
    private fun epochOf(date: String, hm: String, zone: String, local: ZoneId) =
        LocalDateTime.of(LocalDate.parse(date), LocalTime.parse(hm)).atZone(zoneOf(zone, local)).toInstant().toEpochMilli()
    private fun dayKey(ms: Long, zone: ZoneId) = Instant.ofEpochMilli(ms).atZone(zone).toLocalDate().toString()
    private fun hmOf(ms: Long, zone: ZoneId) = Instant.ofEpochMilli(ms).atZone(zone).toLocalTime().let { "%02d:%02d".format(it.hour, it.minute) }

    private fun duration(v: String): Int {
        val m = Regex("^([+-])?P(?:(\\d+)W)?(?:(\\d+)D)?(?:T(?:(\\d+)H)?(?:(\\d+)M)?(?:(\\d+)S)?)?$").find(v.trim()) ?: return 0
        fun n(i: Int) = m.groupValues[i].toIntOrNull() ?: 0
        return n(2) * 7 * 1440 + n(3) * 1440 + n(4) * 60 + n(5)
    }
    private fun rule(v: String, zone: String, local: ZoneId): Rule? {
        val p = HashMap<String, String>()
        for (part in v.split(';')) { val e = part.indexOf('='); if (e > 0) p[part.substring(0, e).uppercase()] = part.substring(e + 1).uppercase() }
        val f = when (p["FREQ"]) { "DAILY" -> 'D'; "WEEKLY" -> 'W'; "MONTHLY" -> 'M'; "YEARLY" -> 'Y'; else -> return null }
        val c = p["COUNT"]?.let { maxOf(1, it.toIntOrNull() ?: 1) }
        val u = p["UNTIL"]?.let { whenOf(it, emptyMap()) }?.let { w -> if (w.zone == "UTC" && zone != "UTC") dayKey(epochOf(w.date, w.hm, "UTC", local), zoneOf(zone, local)) else w.date }
        val by = p["BYDAY"]?.split(',')?.mapNotNull { x ->
            Regex("^([+-]?\\d)?(MO|TU|WE|TH|FR|SA|SU)$").find(x.trim())?.let { mm -> (mm.groupValues[1].toIntOrNull() ?: 0) to (DAYS.indexOf(mm.groupValues[2]) + 1) }
        }?.takeIf { it.isNotEmpty() }
        return Rule(f, maxOf(1, p["INTERVAL"]?.toIntOrNull() ?: 1), c, u, by)
    }

    /** Leest een agendabestand. Afgezegde afspraken vallen weg; losse wijzigingen vervangen die ene keer van de reeks. */
    fun parse(text: String, local: ZoneId = ZoneId.systemDefault()): List<Event> {
        val out = ArrayList<Event>(); val overrides = ArrayList<Triple<String, String, Event?>>()
        var cur: HashMap<String, MutableList<Line>>? = null
        for (l in lines(text)) {
            if (l.name == "BEGIN" && l.value.uppercase() == "VEVENT") { cur = HashMap(); continue }
            if (l.name == "END" && l.value.uppercase() == "VEVENT") {
                val c = cur ?: continue; cur = null
                fun one(k: String) = c[k]?.firstOrNull()
                val s = one("DTSTART"); val start = s?.let { whenOf(it.value, it.params) } ?: continue
                val uid = one("UID")?.value?.trim() ?: ""
                val cancelled = (one("STATUS")?.value ?: "").uppercase() == "CANCELLED"
                val end = one("DTEND")?.let { whenOf(it.value, it.params) }
                val dur = when {
                    end != null && start.allDay -> ChronoUnit.DAYS.between(LocalDate.parse(start.date), LocalDate.parse(end.date)).toInt() * 1440
                    end != null -> ((epochOf(end.date, end.hm, end.zone, local) - epochOf(start.date, start.hm, start.zone, local)) / 60000).toInt()
                    one("DURATION") != null -> duration(one("DURATION")!!.value)
                    start.allDay -> 1440
                    else -> 0
                }
                val ex = (c["EXDATE"] ?: emptyList()).flatMap { x -> x.value.split(',').mapNotNull { v ->
                    whenOf(v, x.params)?.let { w -> if (w.zone == "UTC" && start.zone != "UTC") dayKey(epochOf(w.date, w.hm, "UTC", local), zoneOf(start.zone, local)) else w.date } } }.toMutableList()
                val rr = one("RRULE")
                val ev = Event(uid, unescape(one("SUMMARY")?.value ?: ""), unescape(one("LOCATION")?.value ?: ""), start.allDay,
                    cleanNotes(unescape(one("DESCRIPTION")?.value ?: "")), start.date, start.hm, start.zone, maxOf(0, dur),
                    rr?.let { rule(it.value, start.zone, local) }, ex)
                val rid = one("RECURRENCE-ID")
                if (rid != null) {
                    whenOf(rid.value, rid.params)?.let { w ->
                        val d = if (w.zone == "UTC" && start.zone != "UTC") dayKey(epochOf(w.date, w.hm, "UTC", local), zoneOf(start.zone, local)) else w.date
                        overrides += Triple(uid, d, if (cancelled) null else ev.copy(rule = null))
                    }
                    continue
                }
                if (!cancelled) out += ev
                continue
            }
            cur?.getOrPut(l.name) { ArrayList() }?.add(l)
        }
        for ((uid, d, ev) in overrides) {
            out.firstOrNull { it.uid == uid && it.rule != null }?.let { if (d !in it.ex) it.ex += d }
            if (ev != null) out += ev
        }
        return out
    }

    private fun daysBetween(a: String, b: String) = ChronoUnit.DAYS.between(LocalDate.parse(a), LocalDate.parse(b)).toInt()
    private fun monthsBetween(a: String, b: String) = (b.substring(0, 4).toInt() - a.substring(0, 4).toInt()) * 12 + (b.substring(5, 7).toInt() - a.substring(5, 7).toInt())
    private fun weekday(k: String) = LocalDate.parse(k).dayOfWeek.value
    private fun addDays(k: String, n: Int) = LocalDate.parse(k).plusDays(n.toLong()).toString()

    private fun matches(ev: Event, r: Rule, k: String): Boolean {
        val diff = daysBetween(ev.date, k); if (diff < 0) return false
        val wd = weekday(k)
        return when (r.f) {
            'D' -> diff % r.i == 0
            'W' -> {
                val days = r.by?.map { it.second } ?: listOf(weekday(ev.date))
                if (wd !in days) false else (daysBetween(addDays(ev.date, -(weekday(ev.date) - 1)), k) / 7) % r.i == 0
            }
            'M' -> {
                if (monthsBetween(ev.date, k) % r.i != 0) false
                else if (r.by != null && r.by.any { it.first != 0 }) {
                    val dom = k.substring(8).toInt(); val dim = LocalDate.parse(k).lengthOfMonth()
                    r.by.any { (n, d) -> d == wd && (if (n > 0) (dom + 6) / 7 == n else if (n < 0) (dim - dom + 7) / 7 == -n else true) }
                } else k.substring(8) == ev.date.substring(8)
            }
            else -> k.substring(5) == ev.date.substring(5) && (k.substring(0, 4).toInt() - ev.date.substring(0, 4).toInt()) % r.i == 0
        }
    }
    /** Begint de afspraak op datum [k] (in zijn eigen tijdzone)? */
    fun occursOn(ev: Event, k: String): Boolean {
        val r = ev.rule ?: return k == ev.date
        if (k < ev.date || (r.u != null && k > r.u) || k in ev.ex || !matches(ev, r, k)) return false
        if (r.c != null) {
            var n = 0; var d = ev.date; var guard = 0
            while (guard++ < 40000 && d <= k) { if (matches(ev, r, d)) { n++; if (n > r.c) return false }; d = addDays(d, 1) }
        }
        return true
    }

    /** De afspraken van één dag in de tijdzone van het toestel: eerst de hele dagen, daarna op begintijd (gelijk aan web itemsOn). */
    fun itemsOn(events: List<Event>, date: String, zone: ZoneId = ZoneId.systemDefault()): List<AgItem> {
        val all = ArrayList<AgItem>(); val timed = ArrayList<AgItem>()
        for (ev in events) {
            if (ev.allDay) {
                val span = maxOf(1, Math.round(ev.dur / 1440.0).toInt())
                for (back in 0 until minOf(span, 60)) if (occursOn(ev, addDays(date, -back))) { all += AgItem("${ev.uid}|$date|d", ev.title, ev.loc, true, "", "", ev.notes); break }
                continue
            }
            for (k in listOf(addDays(date, -1), date, addDays(date, 1))) {
                if (!occursOn(ev, k)) continue
                val s = epochOf(k, ev.hm, ev.zone, zone); if (dayKey(s, zone) != date) continue
                val e = s + ev.dur * 60000L
                timed += AgItem("${ev.uid}|$k|${ev.hm}", ev.title, ev.loc, false, hmOf(s, zone), if (ev.dur > 0 && dayKey(e, zone) == date) hmOf(e, zone) else "", ev.notes)
            }
        }
        return all + timed.sortedBy { it.start }
    }

    /** Houdt alleen wat nog kan voorkomen (niets dat al langer dan 60 dagen voorbij is), hoogstens 3000. */
    fun keepRelevant(events: List<Event>, today: String): List<Event> {
        val from = addDays(today, -60)
        return events.filter { ev -> if (ev.rule == null) addDays(ev.date, Math.ceil(ev.dur / 1440.0).toInt()) >= from else ev.rule.u == null || ev.rule.u >= from }.take(MAX_EVENTS)
    }

    /** Notities voor de melding (gelijk aan web cleanNotes): zonder links en vergaderteksten, hoogstens twee regels en 160 tekens. */
    fun cleanNotes(raw: String): String {
        val junk = Regex("(https?://|www\\.|teams\\.microsoft|zoom\\.us|meet\\.google|microsoft teams|join (the )?meeting|deelnemen aan|meeting id|vergadering-id|passcode|wachtwoord:|dial[- ]in|inbellen|^[-_=*~]{3,}$)", RegexOption.IGNORE_CASE)
        val out = raw.split(Regex("\\r?\\n")).map { it.trim() }.filter { it.isNotEmpty() && !junk.containsMatchIn(it) }.take(2).joinToString("\n")
        return if (out.length > 160) out.substring(0, 159).trimEnd() + "…" else out
    }
}
