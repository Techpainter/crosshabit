package app.habittracker

import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import kotlin.math.floor

/*
 * Meldingen 2.0: volledig afgeleid van de planning.
 * Een habit krijgt een melding als hij die dag gepland is (weekdag, eenmalig of niet overgeslagen), niet in een gepauzeerde categorie staat en een tijdstip heeft.
 * Er wordt niets aan meldingsinstellingen bewaard. Alleen een kleine "werkstand" (Runtime):
 * tot welk moment al gemeld is (geen dubbele/inhaalmeldingen), uitstel en de open kaartjes van vandaag.
 */

const val MIN = 60_000L
const val HOUR = 60 * MIN
const val GRACE = 30 * MIN      // Android kan een wekker iets uitstellen; later dan dit = niet meer tonen (geen inhaal)
const val SNOOZE = HOUR         // "Over 1 uur" (4.0; was 30 minuten)

private val KEY_FMT: DateTimeFormatter = DateTimeFormatter.ISO_LOCAL_DATE
private val HM_FMT: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm")
val HM_RE = Regex("^\\d{2}:\\d{2}$")
/** Echte kloktijd (HH:mm, 00:00–23:59). */
fun validHm(s: String) = HM_RE.matches(s) && runCatching { java.time.LocalTime.parse(s) }.isSuccess

fun dayKey(ts: Long, zone: ZoneId): String = Instant.ofEpochMilli(ts).atZone(zone).toLocalDate().format(KEY_FMT)
fun hmOf(ts: Long, zone: ZoneId): String = Instant.ofEpochMilli(ts).atZone(zone).toLocalTime().format(HM_FMT)
fun zonedEpoch(key: String, hm: String, zone: ZoneId): Long =
    ZonedDateTime.of(LocalDate.parse(key, KEY_FMT), LocalTime.parse(hm, HM_FMT), zone).toInstant().toEpochMilli()
fun addDaysKey(key: String, n: Long): String = LocalDate.parse(key, KEY_FMT).plusDays(n).format(KEY_FMT)
fun toMin(hm: String): Int { val (h, m) = hm.split(":").map { it.toInt() }; return h * 60 + m }
fun hash01(str: String): Double {
    var h = 2166136261L.toInt()
    for (ch in str) { h = h xor ch.code; h *= 16777619 }
    return (h.toLong() and 0xffffffffL).toDouble() / 4294967296.0
}

/** Een herinnering die nu getoond moet worden (één habit op één tijdstip). */
class Due(val habitId: String, val date: String, val title: String, val body: String, val kind: String, val time: String? = null)
/** Melding die nu in de meldingenbalk staat (alleen intern, om hem weg te halen als hij niet meer geldt). */
class Shown(val habitId: String, val date: String, val title: String, val body: String, val time: String? = null)
/** Werkstand van de meldingen. Geen instellingen, geen logboek. Uitstel per regel: "habitId|tijd". */
class Runtime(
    var cursor: Long = 0,                                        // tot hier is al gemeld
    val snoozes: MutableList<Pair<String, Long>> = mutableListOf(),
    val shown: MutableList<Shown> = mutableListOf(),
    /** Tijdelijk verschoven tijd in Te doen na "Over 1 uur": "datum|habitId|tijd" -> "HH:mm". Alleen voor die dag. */
    val moved: MutableMap<String, String> = mutableMapOf(),
    /** "Annuleer": de rest van de herinneringen van deze habit op deze dag vervalt. "datum|habitId". De standaardtijden blijven. */
    val cancelled: MutableSet<String> = mutableSetOf(),
)
fun cancelKey(date: String, habitId: String) = "$date|$habitId"
fun movedKey(date: String, habitId: String, time: String?) = "$date|$habitId|${time ?: ""}"
private fun slotOf(db: Db, key: String): Pair<String, String?> =
    if ('|' in key) key.substringBefore('|') to key.substringAfter('|').ifEmpty { null } else key to db.habit(key)?.time

object Planner {
    /** Alle geplande meldingsmomenten vanaf "from" (exclusief): per habit per tijdstip, op zijn weekdagen. */
    fun upcoming(db: Db, from: Long, zone: ZoneId, days: Int = 8, rt: Runtime = Runtime()): List<Pair<String, Long>> {
        if (db.settings.paused) return emptyList()
        val out = mutableListOf<Pair<String, Long>>()
        val start = dayKey(from, zone)
        for (d in -1 until days) {                                       // 5.6: gisteren telt mee voor tijden die na middernacht zijn verschoven
            val date = addDaysKey(start, d.toLong())
            for (h in db.habits) {
                if (!db.scheduledOn(h, date) || db.isPausedHabit(h)) continue                  // 5.10: ook eenmalig of overgeslagen, en categorie op pauze
                if (cancelKey(date, h.id) in rt.cancelled) continue
                for (t in h.times) {
                    if (db.hasCheck(h.id, date, t)) continue
                    val at = slotEpoch(date, t, db.dayTime(date, h.id, t)!!, zone)     // tijd van die dag (of de standaardtijd); na middernacht: de dag erna
                    if (at > from) out += h.id to at
                }
            }
        }
        return out.sortedBy { it.second }
    }
    /** Eerstvolgende moment waarop er iets te melden is, of null (bijv. tijdens pauze). */
    fun nextAt(db: Db, rt: Runtime, now: Long, zone: ZoneId): Long? {
        if (db.settings.paused) return null
        val from = maxOf(now, rt.cursor)
        val planned = upcoming(db, from, zone, rt = rt).firstOrNull()?.second
        val snooze = rt.snoozes.map { it.second }.filter { it > now }.minOrNull()
        return listOfNotNull(planned, snooze).minOrNull()
    }
    /**
     * Wat moet er nu gemeld worden? Alleen momenten na de cursor en niet te laat (geen inhaal).
     * Tijdens pauze: niets, en de cursor schuift mee zodat er na de pauze niets wordt ingehaald.
     */
    fun due(db: Db, rt: Runtime, now: Long, zone: ZoneId): List<Due> {
        val today = dayKey(now, zone)
        rt.shown.removeAll { it.date != today || db.habit(it.habitId) == null || db.hasCheck(it.habitId, it.date, it.time ?: db.habit(it.habitId)?.time) }
        if (rt.cursor == 0L) rt.cursor = now                       // eerste keer: niets inhalen
        if (db.settings.paused) { rt.cursor = now; rt.snoozes.removeAll { it.second <= now }; return emptyList() }
        val out = mutableListOf<Due>()
        for (date in listOf(addDaysKey(today, -1), today)) {
            for (h in db.habits) {
                if (!db.scheduledOn(h, date) || db.isPausedHabit(h) || cancelKey(date, h.id) in rt.cancelled) continue
                for (t in h.times) {
                    if (db.hasCheck(h.id, date, t)) continue
                    val at = slotEpoch(date, t, db.dayTime(date, h.id, t)!!, zone)
                    if (at > rt.cursor && at <= now && now - at <= GRACE) out += make(db, h, date, "planned", t)
                }
            }
        }
        val dueSnoozes = rt.snoozes.filter { it.second <= now }
        rt.snoozes.removeAll { it.second <= now }
        for ((key, at) in dueSnoozes) {
            val (id, t) = slotOf(db, key)
            val h = db.habit(id) ?: continue
            if (now - at > GRACE || db.hasCheck(id, today, t) || cancelKey(today, id) in rt.cancelled) continue
            out += make(db, h, today, "snooze", t)
        }
        rt.cursor = now
        rt.moved.keys.removeAll { !it.startsWith("$today|") && !it.startsWith("${addDaysKey(today, 1)}|") }   // oude verschuivingen weg
        rt.cancelled.removeAll { it < "$today|" && !it.startsWith("${addDaysKey(today, -1)}|") }             // oude "Annuleer" weg (gisteren blijft voor de nacht)
        for (d in out) { rt.shown.removeAll { it.habitId == d.habitId && it.time == d.time }; rt.shown += Shown(d.habitId, d.date, d.title, d.body, d.time) }
        return out
    }
    /** Een melding is alleen de naam van de habit: geen extra tekst. */
    private fun make(db: Db, h: Habit, date: String, kind: String, time: String?): Due = Due(h.id, date, h.name(db.lang), "", kind, time)
    /** Uitstellen van één regel (habit + tijdstip; zonder tijdstip: het eerste tijdstip). */
    fun snooze(rt: Runtime, habitId: String, at: Long, time: String? = null, zone: ZoneId = ZoneId.systemDefault(), date: String = dayKey(System.currentTimeMillis(), zone)) {
        val key = if (time != null) "$habitId|$time" else habitId          // zonder tijdstip: het eerste tijdstip van de habit
        rt.moved[movedKey(date, habitId, time)] = hmOf(at, zone)            // in Te doen staat tijdelijk de nieuwe tijd
        rt.shown.removeAll { it.habitId == habitId && (time == null || it.time == time) }
        rt.snoozes.removeAll { it.first == key }; rt.snoozes += key to at
    }
    /**
     * 5.6: "Over 1 uur" vanuit een melding van [date]. Valt het nieuwe moment na middernacht (00:00–03:59 de dag erna),
     * dan wordt het de tijd van die regel voor [date], die daardoor op de volgende dag staat (zelfde regel als zelf een tijd kiezen in Dag).
     * Anders gewoon uitstellen, zoals altijd.
     */
    fun snoozeFrom(db: Db, rt: Runtime, habitId: String, at: Long, time: String?, zone: ZoneId, date: String, today: String = date) {
        val t = time ?: db.habit(habitId)?.time
        val hm = hmOf(at, zone)
        if (t != null && dayKey(at, zone) == addDaysKey(date, 1) && nightCarry(t, hm)) {
            db.setDayTime(date, habitId, t, hm); clearSlot(rt, habitId, t, date); dismiss(rt, habitId, t)
        } else snooze(rt, habitId, at, time, zone, today)
    }
    /** Wegvegen of Gedaan: deze melding is weg (zonder tijdstip: alle meldingen van die habit). */
    fun dismiss(rt: Runtime, habitId: String, time: String? = null) { rt.shown.removeAll { it.habitId == habitId && (time == null || it.time == time) } }
    /**
     * "Annuleer" in de melding: geen herinneringen meer voor deze habit op [date] (ook geen uitgestelde).
     * Raakt nooit de standaardtijden: morgen gaat alles weer gewoon volgens de planning.
     */
    fun cancelDay(rt: Runtime, habitId: String, date: String) {
        rt.cancelled += cancelKey(date, habitId)
        rt.shown.removeAll { it.habitId == habitId }
        rt.snoozes.removeAll { it.first == habitId || it.first.startsWith("$habitId|") }
    }
    /** Tijd zoals Te doen hem toont: verschoven na uitstellen, anders de tijd van die dag, anders de standaardtijd. */
    fun shownTime(rt: Runtime, date: String, habitId: String, time: String?, db: Db? = null): String? =
        time?.let { rt.moved[movedKey(date, habitId, it)] ?: db?.dayTime(date, habitId, it) ?: it }
    /** Na zelf een tijd kiezen voor die dag: een eerder "Over 1 uur" voor die regel vervalt. */
    fun clearSlot(rt: Runtime, habitId: String, time: String, date: String) {
        rt.moved.remove(movedKey(date, habitId, time)); rt.snoozes.removeAll { it.first == "$habitId|$time" }
    }
    /** Pauze uit: gewoon verder volgens de planning, zonder iets van de pauzeperiode in te halen. */
    fun setPaused(db: Db, rt: Runtime, on: Boolean, now: Long) {
        db.settings.paused = on
        rt.cursor = now; rt.snoozes.clear(); rt.moved.clear(); rt.cancelled.clear(); if (on) rt.shown.clear()
    }
}
