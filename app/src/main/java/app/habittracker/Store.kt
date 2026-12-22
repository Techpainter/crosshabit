package app.habittracker

import android.content.Context
import android.content.SharedPreferences
import android.os.Handler
import android.os.Looper
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import org.json.JSONArray
import org.json.JSONObject
import java.time.Instant

/**
 * Opslag op het toestel: één JSON-document (habit-tracker-v2) met categorieën, habits, afvinkingen,
 * personen en instellingen, plus een kleine werkstand voor meldingen (geen logboek).
 * Bij de eerste start van 2.0 worden de gegevens van 1.x gemigreerd.
 */
object AppStore {
    private const val PREFS = "habit-tracker"
    const val KEY_V2 = "habit-tracker-v2"
    private const val KEY_RT = "habit-tracker-runtime"
    const val KEY_V1_HABITS = "gewoontes-v1"
    const val KEY_V1_NOTIF = "gewoontes-meldingen-v1"
    /** 5.11 (audit A-02): de gegevens van vóór de laatste import (één reserve, alleen tot de app opnieuw start). */
    const val KEY_IMPORT_UNDO = "habit-tracker-voor-import"
    private var prefs: SharedPreferences? = null
    private val main = Handler(Looper.getMainLooper())

    private var _db: Db = Db()
    var rt: Runtime = Runtime(); private set
    /** Compose leest dit getal (via [db]); elke wijziging tekent precies de schermdelen opnieuw die gegevens tonen. */
    var version by mutableIntStateOf(0); private set
    val db: Db get() { version; return _db }
    val dbRaw: Db get() = _db
    var migrationReport: Json.MigrationReport? = null; private set
    /** 5.5: de uitleg in Dag staat er tijdens deze opening van de app (alleen de eerste 5 openingen). */
    var introThisOpening by mutableStateOf(false)

    /** 5.8 (audit AUD-001/002/003): opgeslagen gegevens waren onleesbaar of van een nieuwere versie; de ruwe tekst staat onder [key]. */
    class Rescue(val problem: String, val raw: String, val key: String, val kept: Boolean)
    var rescue by mutableStateOf<Rescue?>(null); private set
    fun dismissRescue() { rescue = null }
    /** 5.8 (AUD-006): wordt (één keer) aangeroepen als opslaan niet lukte. */
    var onSaveFailed: (() -> Unit)? = null
    private var saveFailedShown = false
    private val writer = java.util.concurrent.Executors.newSingleThreadExecutor()
    fun rescueKey(at: Long): String = "$KEY_V2-reserve-" + Instant.ofEpochMilli(at).toString().replace(Regex("[:.]"), "-")

    @Synchronized fun init(ctx: Context) {
        if (prefs != null) return
        val p = ctx.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE); prefs = p
        if (p.contains(KEY_IMPORT_UNDO)) p.edit().remove(KEY_IMPORT_UNDO).apply(); importUndo = null      // 5.11: de reserve van een import geldt tot de volgende start
        val v2 = p.getString(KEY_V2, null)
        val loaded = v2?.let { Json.load(it) }
        if (v2 != null && loaded?.second != null) {
            // nooit overschrijven wat niet gelezen kon worden: eerst de ruwe tekst apart bewaren (synchroon, met controle)
            val key = rescueKey(System.currentTimeMillis())
            val kept = p.edit().putString(key, v2).commit()
            rescue = Rescue(loaded.second!!, v2, key, kept)
        }
        _db = if (loaded?.first != null) loaded.first!!
        else if (v2 != null) Db.seeded(I18n.deviceLang(ctx.resources.configuration.locales[0]))
        else if (p.contains(KEY_V1_HABITS) || p.contains(KEY_V1_NOTIF)) {
            val (d, rep) = Json.migrateV1(p.getString(KEY_V1_HABITS, null), p.getString(KEY_V1_NOTIF, null))
            migrationReport = rep; d.settings.introOpens = Db.INTRO_OPENS      // 5.5: bestaande gebruiker: geen uitleg
            p.edit().remove(KEY_V1_NOTIF).apply()          // oude meldingsinstellingen + logboek: vervallen
            d
        } else Db.seeded(I18n.deviceLang(ctx.resources.configuration.locales[0]))      // 5.5: nieuwe installatie volgt de taal van het toestel (anders Engels)
        _db.addMissingDefaults()
        introThisOpening = _db.settings.introOpens < Db.INTRO_SHOW       // 5.13 (gelijk aan web): de uitleg alleen bij de eerste opening
        if (_db.settings.introOpens < Db.INTRO_OPENS) _db.settings.introOpens++
        rt = Json.readRuntime(p.getString(KEY_RT, null))
        if (_db.settings.exportNag == 0L) _db.settings.exportNag = System.currentTimeMillis()      // 5.8: telt vanaf het eerste gebruik
        save()
    }
    /**
     * Opslaan. 5.8 (AUD-006): de tekst wordt hier gemaakt, het wegschrijven (commit, met uitkomst) gebeurt op een eigen thread;
     * lukt het niet, dan krijgt de gebruiker één keer een melding met de vraag te exporteren.
     */
    @Synchronized fun save() {
        cancelSoon()
        val p = prefs ?: return
        if (rescue?.kept == false) return            // onleesbare gegevens konden niet apart bewaard worden: niets overschrijven tot de gebruiker koos
        // 5.11 (fase 4, A-06): hier alleen de JSON-boom opbouwen (een kopie, los van de gegevens); omzetten naar tekst en wegschrijven
        // gebeuren op de schrijfthread. Zo blijft de hoofdthread vrij, ook bij veel gegevens.
        val data = Json.writeV2(_db); val run = Json.writeRuntime(rt)
        writer.execute {
            val ok = runCatching { p.edit().putString(KEY_V2, data.toString()).putString(KEY_RT, run.toString()).commit() }.getOrDefault(false)
            if (!ok && !saveFailedShown) { saveFailedShown = true; main.post { onSaveFailed?.invoke() } }
        }
    }
    /**
     * 5.11 (A-06): opslaan na een tik in de app. Snel na elkaar (slepen, veel afvinken) wordt dat één opslag, kort daarna.
     * Gaat de app naar de achtergrond, dan wordt meteen opgeslagen ([flush]). Meldingen en andere achtergrondtaken gebruiken [save].
     */
    fun saveSoon() {
        if (Looper.myLooper() != Looper.getMainLooper()) { save(); return }
        if (soon != null) return
        val r = Runnable { soon = null; save() }; soon = r; main.postDelayed(r, SAVE_DELAY_MS)
    }
    private var soon: Runnable? = null
    private const val SAVE_DELAY_MS = 300L
    private fun cancelSoon() { soon?.let { main.removeCallbacks(it) }; soon = null }
    /** Wat nog klaarstaat meteen opslaan (de app gaat naar de achtergrond). */
    fun flush() { if (soon != null) save() }
    /** Alleen voor tests: wachten tot alles is weggeschreven. */
    fun flushForTests() { flush(); writer.submit {}.get() }
    /**
     * 5.6 (H1): een sleep (habit of groep) of het in- of uitklappen van een groep in Dag. Bij de tweede keer verdwijnt de uitleg
     * meteen en komt hij niet meer terug (ook niet bij een volgende opening). Telt alleen zolang de uitleg er staat.
     */
    fun introAct() {
        if (!introThisOpening) return
        val s = _db.settings
        if (++s.introActs >= Db.INTRO_ACTS) { s.introActs = Db.INTRO_ACTS; s.introOpens = Db.INTRO_OPENS; introThisOpening = false }
    }
    /**
     * 5.6 (F3): "Reset naar standaard": alles weg en opnieuw beginnen zoals bij de eerste installatie: standaardinhoud in de taal van
     * de telefoon, standaardinstellingen, geen afvinkingen of taken, en de uitleg in Dag weer vanaf het begin (dit telt als eerste opening).
     * Meldingen: de lopende planning (uitstellen, weggeklikt) wordt gewist; de aanroeper plant daarna opnieuw (zie [Ui.commit]).
     */
    @Synchronized fun resetAll() {
        _db = Db.seeded(I18n.deviceLang(android.content.res.Resources.getSystem().configuration.locales[0]))
        _db.addMissingDefaults()
        _db.settings.introOpens = 1; introThisOpening = true
        rt = Runtime(); migrationReport = null
        save()
    }
    fun replaceDb(d: Db) { _db = d; _db.addMissingDefaults() }
    private var importUndo: String? = null
    /** 5.11 (audit A-02): import met een reserve van de huidige gegevens, zodat hij ongedaan kan worden. */
    fun importDb(d: Db) {
        val prev = Json.writeV2(_db).toString(); importUndo = prev
        val p = prefs; if (p != null) writer.execute { p.edit().putString(KEY_IMPORT_UNDO, prev).commit() }      // A-06: niet op de hoofdthread
        replaceDb(d); rt.cursor = System.currentTimeMillis()
    }
    /** 5.11: de laatste import terugdraaien; false = er is niets om terug te zetten. */
    fun undoImport(): Boolean {
        val raw = importUndo ?: prefs?.getString(KEY_IMPORT_UNDO, null) ?: return false
        val d = try { Json.readV2(org.json.JSONObject(raw)) } catch (_: Exception) { null } ?: return false
        replaceDb(d); rt.cursor = System.currentTimeMillis(); importUndo = null
        prefs?.edit()?.remove(KEY_IMPORT_UNDO)?.apply(); return true
    }
    fun bump() { if (Looper.myLooper() == Looper.getMainLooper()) version++ else main.post { version++ } }
    /** Alleen voor tests. */
    @Synchronized fun resetForTests(ctx: Context) { flushForTests(); prefs = null; rescue = null; _db = Db(); rt = Runtime(); init(ctx) }
}

object Json {
    private val KEY_RE = Regex("^\\d{4}-\\d{2}-\\d{2}$")
    private val ID_RE = Regex("^[\\w:.-]{1,60}$")
    private fun JSONObject.str(k: String): String? = if (has(k) && !isNull(k)) optString(k).takeIf { it.isNotEmpty() } else null
    private fun JSONObject.long(k: String): Long? = if (has(k) && !isNull(k)) optLong(k) else null

    /*
     * 5.10: doorgeefluik. De webversie (5.10 tot en met 5.15) bewaart een paar velden die Android nog niet gebruikt. Ze worden ingelezen,
     * bewaard en ongewijzigd teruggeschreven, zodat een export die via Android loopt niets verliest. Alleen deze vaste sleutels, met een
     * maximale grootte; alles wat verder onbekend is, wordt genegeerd zoals altijd. Zodra Android een veld zelf gaat gebruiken, gaat het
     * uit deze lijst en wordt het een gewoon veld.
     */
    val PASS_ROOT = emptySet<String>()
    val PASS_SETTINGS = emptySet<String>()      // 5.13: bgCards en bgImage gebruikt Android nu zelf
    private const val PASS_MAX_BIG = 1_000_000
    private const val PASS_MAX_SMALL = 100_000
    private fun pick(o: JSONObject, keys: Set<String>, max: Int): String? {
        val out = JSONObject()
        for (k in keys) if (o.has(k) && !o.isNull(k)) { val v = o.get(k); if (v.toString().length <= max) out.put(k, v) }     // te groot: alleen dat veld wordt genegeerd
        return if (out.length() == 0) null else out.toString()
    }
    private fun putExtra(target: JSONObject, extra: String?) {
        val e = runCatching { JSONObject(extra ?: return) }.getOrNull() ?: return
        e.keys().forEach { k -> target.put(k, e.get(k)) }
    }

    /* ---------------- versie 2 ---------------- */

    fun writeV2(d: Db): JSONObject = JSONObject().apply {
        put("app", "habit-tracker"); put("versie", 2)
        put("categories", JSONArray().apply { d.categories.forEach { c -> put(JSONObject().put("id", c.id).put("key", c.key ?: JSONObject.NULL).put("name", c.customName ?: JSONObject.NULL).put("emoji", c.emoji ?: JSONObject.NULL)) } })
        put("habits", JSONArray().apply { d.habits.forEach { h -> put(habitJson(h)) } })
        // 5.6.1: verwijderde habits met geschiedenis (Archief in Maand), met hun laatste instellingen en plek bij personen
        put("archive", JSONArray().apply { d.archive.forEach { a -> put(JSONObject().put("habit", habitJson(a.habit)).put("at", a.at)
            .put("links", JSONArray().apply { a.links.forEach { (pid, i) -> put(JSONObject().put("person", pid).put("index", i)) } })) } })
        put("checks", JSONArray().apply { d.checks.values.forEach { c -> put(JSONObject().put("habit", c.habitId).put("date", c.date).put("name", c.name).put("time", c.time ?: JSONObject.NULL)
            .put("category", c.categoryId ?: JSONObject.NULL).put("categoryName", c.categoryName ?: JSONObject.NULL)) } })
        put("persons", JSONArray().apply { d.persons.forEach { p -> put(JSONObject().apply {
            put("id", p.id); put("key", p.key ?: JSONObject.NULL); put("name", p.customName ?: JSONObject.NULL); put("about", p.customAbout ?: JSONObject.NULL)
            put("lines", p.customLines?.let { l -> JSONArray().apply { l.forEach { put(JSONObject().put("time", it.time).put("text", it.text)) } } } ?: JSONObject.NULL)
            put("habits", JSONArray(p.habitIds)); p.customEmoji?.let { put("emoji", it) }
            if (p.iconFirst) put("iconFirst", true)                 // 5.11: alleen als hij aan staat (gelijk aan web)
        }) } })
        put("folders", JSONArray().apply { d.folders.forEach { f -> put(JSONObject().put("id", f.id).put("name", f.name ?: JSONObject.NULL).put("expanded", f.expanded).put("key", f.key ?: JSONObject.NULL).put("color", f.color ?: JSONObject.NULL)
            .apply { if (f.paused) put("paused", true) }) } })
        put("settings", JSONObject().put("lang", d.settings.lang).put("paused", d.settings.paused).put("customOrder", d.settings.customOrder).put("sort", d.settings.sort).put("personSort", d.settings.personSort).put("foldersSeeded", d.settings.foldersSeeded).put("personCopies", d.settings.personCopies).put("theme", d.settings.theme).put("sound", d.settings.sound).put("goalsFromHints", d.settings.goalsFromHints).put("startDates", d.settings.startDates).put("todayZones", d.settings.todayZones).put("looseExpanded", d.settings.looseExpanded)
            .put("tasksOpen", d.settings.tasksOpen).put("archiveOpen", d.settings.archiveOpen).put("blocks", JSONArray(d.settings.blocks)).put("blocksSeeded", d.settings.blocksSeeded).put("taskSeq", d.settings.taskSeq)
            .put("timedOpen", d.settings.timedOpen).put("untimedOpen", d.settings.untimedOpen).put("rainbow", d.settings.rainbow).put("quotes", d.settings.quotes)
            .put("dayView", d.settings.dayView).put("dayFont", d.settings.dayFont).put("introOpens", d.settings.introOpens).put("introActs", d.settings.introActs).put("monthOrder", JSONArray(d.settings.monthOrder)).put("monthOpen", JSONArray(d.settings.monthOpen.toList())).put("migrated55", d.settings.migrated55).put("monthSort", d.settings.monthSort).put("iconsSeeded", d.settings.iconsSeeded)
            .put("pickedSeeded", d.settings.pickedSeeded).put("removedPeople", JSONArray(d.settings.removedPeople.toList())).put("pausedCategories", JSONArray(d.settings.pausedCategories.toList()))
            .put("removedHabits", JSONArray(d.settings.removedHabits.toList())).put("monthArchiveOpen", d.settings.monthArchiveOpen)
            // 12-2026: alleen als hij aan staat (zoals in de web-app), zodat een export van vóór 12-2026 ongewijzigd terugkomt
            .apply { if (d.settings.people1226) put("people1226", true); if (d.settings.famousDays1412) put("famousDays1412", true) }
            // 5.8: alleen als ze gezet zijn (gelijk aan web)
            .apply { if (d.settings.lastExport > 0) put("lastExport", d.settings.lastExport); if (d.settings.exportNag > 0) put("exportNag", d.settings.exportNag) }
            // 5.13 (gelijk aan web): alleen als ze afwijken van de standaard
            .apply { if (d.settings.bgCards != 0) put("bgCards", d.settings.bgCards); if (d.settings.bgImage != 20) put("bgImage", d.settings.bgImage) }
            .apply { putExtra(this, d.extraSettings) })
        // 4.1: tijd op één dag (de standaardtijd van de habit blijft ongewijzigd)
        put("dayTimes", JSONObject(d.dayTimes as Map<*, *>))
        // 4.0: taken (actief en archief) in één lijst; de volgorde is de volgorde van de actieve taken
        put("tasks", JSONArray().apply { d.tasks.forEach { t -> put(JSONObject().put("id", t.id).put("text", t.text).put("done", t.done).put("status", t.status).put("day", t.day).put("seq", t.seq)
            .apply { t.dueTime?.let { put("dueTime", it) }; t.doneOn?.let { put("doneOn", it) }; t.deadline?.let { put("deadline", it) } }
            // briefing 13: alle afrondingen, alleen als ze afwijken van wat uit done, doneOn en day volgt (gelijk aan web)
            .apply { if (t.completions != defaultCompletions(t)) put("completions", JSONArray(t.completions)) }) } })      // 5.8: alleen als ze gezet zijn
        // briefing 11: volgorde in Gedaan per dag (alleen als er een is)
        if (d.doneOrder.isNotEmpty()) put("doneOrder", JSONObject().apply { d.doneOrder.forEach { (k, v) -> put(k, JSONArray(v)) } })
        // 5.10: Leef vandaag als: de persoon van vandaag met zijn tijdelijke vinkjes, en de laatst gekozen persoon (voor de wisselknop)
        d.lastPersonId?.let { put("lastPerson", it) }
        d.dayOverride?.let { o -> put("dayOverride", JSONObject().put("date", o.date).put("personId", o.personId ?: JSONObject.NULL)
            .put("done", JSONObject().apply { o.done.forEach { (k, v) -> put(k, JSONArray(v)) } })) }
        putExtra(this, d.extraRoot)
    }

    /** Afrondingen die een to-do zonder "completions" krijgt: één op de afrondingsdag (of de geplande dag). */
    private fun defaultCompletions(t: Task): List<String> = if (t.done) listOfNotNull((t.doneOn ?: t.day).takeIf { it.isNotEmpty() }) else emptyList()

    private fun habitJson(h: Habit): JSONObject = JSONObject().apply {
            put("id", h.id); put("key", h.key ?: JSONObject.NULL); put("name", h.customName ?: JSONObject.NULL)
            put("times", JSONArray(h.times)); h.goal?.let { put("goal", it) }; h.startDate?.let { put("start", it) }; if (h.below) put("below", true); if (h.created > 0) put("created", h.created); h.origin?.let { put("origin", it) }; h.icon?.let { put("symbol", it) }; h.libraryHabitId?.let { put("libraryId", it) }; put("days", JSONArray(h.days.sorted())); put("category", h.categoryId ?: JSONObject.NULL)
            if (h.onceDates.isNotEmpty()) put("once", JSONArray(h.onceDates)); if (h.skipDates.isNotEmpty()) put("skip", JSONArray(h.skipDates))
            put("active", h.active); put("source", h.source)
            put("inLibrary", h.inLibrary); h.folderId?.let { put("folder", it) }; h.legacyIcon?.let { put("icon", it) }; h.legacyEmoji?.let { put("emoji", it) }
            // 5.11: dagen per tijdstip, alleen als er zijn (gelijk aan web)
            if (h.timeDays.isNotEmpty()) put("timeDays", JSONObject().apply { h.timeDays.forEach { (k, v) -> put(k, JSONArray(v)) } })
    }

    /** 5.11 (gelijk aan web): dagen per tijdstip; alleen "HH:mm" met dagen 1 tot en met 7, uniek en oplopend. */
    private fun timeDaysOf(o: JSONObject): Map<String, List<Int>> {
        val v = o.optJSONObject("timeDays") ?: return emptyMap()
        val out = linkedMapOf<String, List<Int>>()
        v.keys().forEach { k ->
            val a = v.optJSONArray(k) ?: return@forEach
            if (!HM_RE.matches(k)) return@forEach
            val days = (0 until a.length()).mapNotNull { i -> a.opt(i).let { x -> if (x is Number && x.toDouble() == x.toInt().toDouble()) x.toInt() else null } }.filter { it in 1..7 }.distinct().sorted()
            if (days.isNotEmpty()) out[k] = days
        }
        return out
    }

    /** Lijst van datums ("yyyy-MM-dd"), uniek en oplopend; ongeldige waarden vallen weg. */
    private fun dateList(o: JSONObject, k: String): List<String> =
        o.optJSONArray(k)?.let { a -> (0 until a.length()).map { a.optString(it) }.filter { KEY_RE.matches(it) }.distinct().sorted() } ?: emptyList()

    private fun readHabit(h: JSONObject, d: Db): Habit? {
            val id = h.str("id")?.takeIf { ID_RE.matches(it) && d.habit(it) == null && d.archive.none { a -> a.habit.id == it } } ?: return null
            // 12-2026: een lege lijst betekent "geen dagen gekozen" (inspiratiehabits zonder vaste planning); geen lijst of alleen ongeldige waarden: elke dag
            val days = h.optJSONArray("days")?.let { da -> (0 until da.length()).map { da.optInt(it) }.filter { it in 1..7 }.toSet().takeIf { it.isNotEmpty() || da.length() == 0 } } ?: ALL_DAYS
            // tijdstippen: vanaf 3.1 een lijst; oudere data had één "time"
            val times = normTimes(h.optJSONArray("times")?.let { ta -> (0 until ta.length()).map { ta.optString(it) } } ?: listOf(h.str("time")))
            return Habit(id, h.str("key")?.takeIf { it in STD_HABIT_BY_KEY }, h.str("name"), times, days,
                h.str("category")?.takeIf { d.category(it) != null }, h.optBoolean("active"), h.str("source") ?: "own", h.str("icon"), h.str("emoji"),
                // 2.0 had geen "inLibrary": habits van bekende personen staan pas in Inspiratie als ze gepland zijn
                inLibrary = if (h.has("inLibrary")) h.optBoolean("inLibrary") else !(h.str("key")?.startsWith("p.") == true && !h.optBoolean("active")),
                goal = h.str("goal"), startDate = h.str("start")?.takeIf { KEY_RE.matches(it) }, below = h.optBoolean("below"),
                created = if (h.has("created")) h.optLong("created") else createdFromId(id), origin = h.str("origin"),
                icon = h.str("symbol"), pickedFrom = h.str("picked"), libraryHabitId = h.str("libraryId"),
                onceDates = dateList(h, "once"), skipDates = dateList(h, "skip"), timeDays = timeDaysOf(h))
    }

    /**
     * 5.8 (AUD-001/002/003): opgeslagen tekst lezen met de reden als het niet lukt: "corrupt" (geen geldige JSON of geen v2)
     * of "newer" (gemaakt met een nieuwere versie). Nooit een uitzondering.
     */
    fun load(raw: String): Pair<Db?, String?> {
        val o = runCatching { JSONObject(raw) }.getOrNull() ?: return null to "corrupt"
        if (o.optInt("versie") > 2) return null to "newer"
        val d = runCatching { readV2(o) }.getOrNull() ?: return null to "corrupt"
        return d to null
    }

    fun readV2(o: JSONObject): Db? {
        if (o.optInt("versie") != 2) return null
        val d = Db()
        d.extraRoot = pick(o, PASS_ROOT, PASS_MAX_BIG)
        o.optJSONArray("categories")?.let { a -> for (i in 0 until a.length()) a.optJSONObject(i)?.let { c ->
            val id = c.str("id") ?: return@let
            if (d.category(id) == null) d.categories += Category(id, c.str("key"), c.str("name"), c.str("emoji"))
        } }
        o.optJSONArray("habits")?.let { a -> for (i in 0 until a.length()) a.optJSONObject(i)?.let { h -> readHabit(h, d)?.let { d.habits += it } } }
        // mappen (vanaf v3). Oudere data heeft er geen: habits die vanuit Dagritmes zijn gemaakt en nog nergens staan, komen in de standaardmap (nu "Ongesorteerd").
        val hasFolders = o.has("folders")
        o.optJSONArray("folders")?.let { a -> for (i in 0 until a.length()) a.optJSONObject(i)?.let { f ->
            val id = f.str("id") ?: return@let; if (d.folder(id) == null) d.folders += Folder(id, f.str("name"), f.optBoolean("expanded", true), f.str("key")?.takeIf { k -> STD_FOLDERS.any { it.key == k } },
                f.str("color")?.uppercase()?.takeIf { validPastel(it) })
            d.folder(id)?.paused = f.optBoolean("paused")              // 5.11: pauze per map (ook Ongesorteerd)
        } }
        if (d.folders.none { it.system }) d.folders.add(0, Folder(NEW_FOLDER)) else { val n = d.folders.first { it.system }; d.folders.remove(n); d.folders.add(0, n) }   // "Ongesorteerd" altijd bovenaan
        a@ for (i in 0 until (o.optJSONArray("habits")?.length() ?: 0)) {
            val hj = o.optJSONArray("habits")!!.optJSONObject(i) ?: continue@a; val h = d.habit(hj.str("id")) ?: continue@a
            h.folderId = if (hasFolders) hj.str("folder")?.takeIf { d.folder(it) != null }
                         else if (h.source.startsWith("person:") && h.categoryId == null && !h.active) NEW_FOLDER else null
        }
        // 5.6.1: Archief (na de mappen, zodat de map van een verwijderde habit bewaard blijft)
        o.optJSONArray("archive")?.let { a -> for (i in 0 until a.length()) a.optJSONObject(i)?.let { e ->
            val hj = e.optJSONObject("habit") ?: return@let; val h = readHabit(hj, d) ?: return@let
            h.folderId = hj.str("folder")?.takeIf { d.folder(it) != null }
            val links = e.optJSONArray("links")?.let { la -> (0 until la.length()).mapNotNull { la.optJSONObject(it) }.mapNotNull { l -> l.str("person")?.let { it to l.optInt("index") } } } ?: emptyList()
            d.archive += Archived(h, links, e.optLong("at"))
        } }
        o.optJSONArray("checks")?.let { a -> for (i in 0 until a.length()) a.optJSONObject(i)?.let { c ->
            val hid = c.str("habit") ?: return@let; val date = c.str("date")?.takeIf { KEY_RE.matches(it) } ?: return@let
            // oude afvinkingen hadden geen tijdstip: die horen bij het (eerste) tijdstip van de habit
            val time = if (c.has("time")) c.str("time") else d.habit(hid)?.time
            Check(hid, date, c.str("name") ?: "", c.str("category"), c.str("categoryName"), time).let { ck -> d.checks[ck.key] = ck }
        } }
        o.optJSONArray("persons")?.let { a -> for (i in 0 until a.length()) a.optJSONObject(i)?.let { p ->
            val id = p.str("id") ?: return@let
            val lines = p.optJSONArray("lines")?.let { la -> (0 until la.length()).mapNotNull { la.optJSONObject(it) }.mapNotNull { l ->
                l.str("time")?.takeIf { HM_RE.matches(it) }?.let { t -> Line(t, l.optString("text")) } } }
            val hids = p.optJSONArray("habits")?.let { ha -> (0 until ha.length()).map { ha.optString(it) }.filter { d.habit(it) != null } } ?: emptyList()
            d.persons += Person(id, p.str("key")?.takeIf { it in STD_PERSON_BY_KEY }, p.str("name"), p.str("about"), lines, hids.toMutableList(), if (p.has("emoji") && !p.isNull("emoji")) p.optString("emoji") else null)   // "" = bewust geen icoon
            d.persons.last().iconFirst = p.optBoolean("iconFirst")       // 5.11: icoon in plaats van de avatar (gelijk aan web)
        } }
        o.optJSONObject("settings")?.let { s ->
            d.extraSettings = pick(s, PASS_SETTINGS, PASS_MAX_BIG)
            fun pct(k: String, def: Int, hi: Int) = (s.optInt(k, def) / 5 * 5).coerceIn(0, hi)
            d.settings.bgCards = pct("bgCards", 0, 60); d.settings.bgImage = pct("bgImage", 20, 100)
            d.settings.lang = s.optString("lang").takeIf { it in I18n.LANGS } ?: "nl"; d.settings.paused = s.optBoolean("paused"); d.settings.customOrder = s.optBoolean("customOrder"); d.settings.sort = s.optString("sort", "new").takeIf { it in SORTS } ?: "new"; d.settings.personSort = s.optString("personSort", "new").takeIf { it in SORTS } ?: "new"; d.settings.foldersSeeded = s.optBoolean("foldersSeeded"); d.settings.personCopies = s.optBoolean("personCopies")
            d.settings.theme = s.optString("theme", "auto").takeIf { it in setOf("auto", "light", "dark") } ?: "auto"; d.settings.sound = s.optBoolean("sound", true); d.settings.goalsFromHints = s.optBoolean("goalsFromHints"); d.settings.startDates = s.optBoolean("startDates"); d.settings.todayZones = s.optBoolean("todayZones"); d.settings.looseExpanded = s.optBoolean("looseExpanded", true)
            // "energy" (stemming, tot en met 3.10) wordt niet meer gelezen en verdwijnt bij de volgende keer opslaan
            d.settings.tasksOpen = s.optBoolean("tasksOpen", true); d.settings.archiveOpen = s.optBoolean("archiveOpen", false)
            d.settings.timedOpen = s.optBoolean("timedOpen", true); d.settings.untimedOpen = s.optBoolean("untimedOpen", true); d.settings.rainbow = s.optBoolean("rainbow", false); d.settings.quotes = s.optBoolean("quotes", false)
            d.settings.blocksSeeded = s.optBoolean("blocksSeeded"); d.settings.taskSeq = s.optLong("taskSeq")
            // 5.4: iconen, tekstgrootte in Dag, sortering in Maand en verwijderde standaardpersonen
            // 5.5: één keuze "Weergave dagplanning". Uit 5.4: Tekstgrootte Klein werd Compact, Groot blijft Groot (wie al een keuze had, houdt die)
            d.settings.dayView = when (s.optString("dayView")) { "compact" -> "compact"; "large" -> "large"; else -> if (s.optString("dayText") == "small") "compact" else "large" }
            d.settings.dayFont = DayFonts.migrate(s.optString("dayFont"))
            d.settings.migrated55 = s.optBoolean("migrated55")
            // bestaande gebruikers (van vóór 5.5) zien de uitleg niet meer
            d.settings.introOpens = if (s.has("introOpens")) s.optInt("introOpens").coerceIn(0, Db.INTRO_OPENS) else Db.INTRO_OPENS
            d.settings.introActs = s.optInt("introActs").coerceIn(0, Db.INTRO_ACTS)
            s.optJSONArray("monthOpen")?.let { a -> for (i in 0 until a.length()) a.optString(i).takeIf { ID_RE.matches(it) }?.let { d.settings.monthOpen += it } }
            s.optJSONArray("monthOrder")?.let { a -> for (i in 0 until a.length()) a.optString(i).takeIf { ID_RE.matches(it) }?.let { d.settings.monthOrder += it } }
            d.settings.monthSort = s.optString("monthSort", "color").takeIf { it in MONTH_SORTS } ?: "color"
            d.settings.iconsSeeded = s.optBoolean("iconsSeeded"); d.settings.pickedSeeded = s.optBoolean("pickedSeeded")
            s.optJSONArray("removedHabits")?.let { a -> for (i in 0 until a.length()) a.optString(i).takeIf { it in STD_HABIT_BY_KEY }?.let { d.settings.removedHabits += it } }
            d.settings.monthArchiveOpen = s.optBoolean("monthArchiveOpen"); d.settings.people1226 = s.optBoolean("people1226"); d.settings.famousDays1412 = s.optBoolean("famousDays1412")
            d.settings.lastExport = s.optLong("lastExport").coerceAtLeast(0); d.settings.exportNag = s.optLong("exportNag").coerceAtLeast(0)
            s.optJSONArray("removedPeople")?.let { a -> for (i in 0 until a.length()) a.optString(i).takeIf { it in STD_PERSON_BY_KEY }?.let { d.settings.removedPeople += it } }
            s.optJSONArray("pausedCategories")?.let { a -> for (i in 0 until a.length()) a.optString(i).takeIf { ID_RE.matches(it) }?.let { d.settings.pausedCategories += it } }
            s.optJSONArray("blocks")?.let { b -> d.setBlocks((0 until b.length()).map { b.optString(it) }) }
        }
        o.optJSONArray("tasks")?.let { a -> for (i in 0 until a.length()) a.optJSONObject(i)?.let { t ->
            val id = t.str("id")?.takeIf { ID_RE.matches(it) && d.task(it) == null } ?: return@let
            // 5.10 (G1, gelijk aan web): het to-do-archief bestaat niet meer; gearchiveerde to-do's worden bij het laden verwijderd
            if (t.optString("status") == "archived") return@let
            val text = d.cleanTask(t.optString("text")).take(TASK_MAX).ifEmpty { return@let }
            val day = t.str("day")?.takeIf { KEY_RE.matches(it) } ?: return@let
            val done = t.optBoolean("done")
            val comp = t.optJSONArray("completions")?.let { a -> (0 until a.length()).map { a.optString(it) }.filter { KEY_RE.matches(it) }.take(5000) }
            d.tasks += Task(id, text, done, "active", day, t.optLong("seq"),
                dueTime = t.str("dueTime")?.takeIf { validHm(it) }, doneOn = t.str("doneOn")?.takeIf { done && KEY_RE.matches(it) }, completionDays = comp,
                deadline = t.str("deadline")?.takeIf { KEY_RE.matches(it) })
        } }
        o.optJSONObject("dayTimes")?.let { m -> m.keys().forEach { k ->
            val v = m.optString(k); val parts = k.split('|')
            if (validHm(v) && parts.size == 3 && KEY_RE.matches(parts[0]) && HM_RE.matches(parts[2]) && d.habit(parts[1]) != null) d.dayTimes[k] = v
        } }
        d.settings.taskSeq = maxOf(d.settings.taskSeq, d.tasks.maxOfOrNull { it.seq } ?: 0)
        // briefing 11: volgorde in Gedaan per dag (alleen de laatste DONE_ORDER_DAYS dagen, geldige sleutels)
        o.optJSONObject("doneOrder")?.let { m ->
            val sleutel = Regex("^(h:[^|]{1,80}\\|(\\d{2}:\\d{2})?|t:.{1,80})$")
            for (k in m.keys().asSequence().filter { KEY_RE.matches(it) }.sorted().toList().takeLast(DONE_ORDER_DAYS)) {
                val a = m.optJSONArray(k) ?: continue
                val list = (0 until a.length()).map { a.optString(it) }.filter { sleutel.matches(it) }.take(500).distinct()
                if (list.isNotEmpty()) d.doneOrder[k] = list.toMutableList()
            }
        }
        // 5.10: Leef vandaag als; kapot of onbekend = negeren (zoals web)
        o.optJSONObject("dayOverride")?.let { ov ->
            val date = ov.optString("date", ""); val pid: String? = if (ov.isNull("personId")) null else ov.optString("personId", "").takeIf { it.isNotEmpty() }
            val okPerson = ov.has("personId") && (ov.isNull("personId") || (pid != null && d.person(pid) != null))
            if (KEY_RE.matches(date) && okPerson) {
                val done = linkedMapOf<String, MutableList<String>>()
                ov.optJSONObject("done")?.let { m -> for (k in m.keys()) {
                    val a = m.optJSONArray(k) ?: continue
                    val ids = (0 until a.length()).mapNotNull { a.opt(it) as? String }.filter { it.isNotEmpty() && it.length <= 120 }.distinct().take(200)
                    if (ids.isNotEmpty()) done[k] = ids.toMutableList()
                } }
                d.dayOverride = DayOverride(date, pid, done)
            }
        }
        o.optString("lastPerson", "").takeIf { it.isNotEmpty() && d.person(it) != null }?.let { d.lastPersonId = it }
        // habits met een persoon als bron worden koppelingen (oude exports)
        d.habits.forEach { h -> if (h.source.startsWith("person:")) d.person(h.source.removePrefix("person:"))?.let { p -> if (h.id !in p.habitIds) p.habitIds += h.id } }
        return d
    }

    fun writeRuntime(r: Runtime) = JSONObject().apply {
        put("cursor", r.cursor)
        put("snoozes", JSONArray().apply { r.snoozes.forEach { put(JSONObject().put("habit", it.first).put("at", it.second)) } })
        put("moved", JSONObject(r.moved as Map<*, *>)); put("cancelled", JSONArray(r.cancelled.toList()))
        put("shown", JSONArray().apply { r.shown.forEach { put(JSONObject().put("habit", it.habitId).put("date", it.date).put("title", it.title).put("body", it.body).put("time", it.time ?: JSONObject.NULL)) } })
    }
    fun readRuntime(raw: String?): Runtime {
        val r = Runtime(); if (raw.isNullOrBlank()) return r
        try {
            val o = JSONObject(raw); r.cursor = o.optLong("cursor")
            o.optJSONArray("snoozes")?.let { a -> for (i in 0 until a.length()) a.optJSONObject(i)?.let { r.snoozes += it.optString("habit") to it.optLong("at") } }
            o.optJSONObject("moved")?.let { m -> m.keys().forEach { k -> m.optString(k).takeIf { HM_RE.matches(it) }?.let { r.moved[k] = it } } }
            o.optJSONArray("cancelled")?.let { a -> for (i in 0 until a.length()) a.optString(i).takeIf { '|' in it }?.let { r.cancelled += it } }
            o.optJSONArray("shown")?.let { a -> for (i in 0 until a.length()) a.optJSONObject(i)?.let { r.shown += Shown(it.optString("habit"), it.optString("date"), it.optString("title"), it.optString("body"), it.str("time")) } }
        } catch (e: Exception) { }
        return r
    }

    /* ---------------- migratie van 1.x ---------------- */

    class MigrationReport(val habits: Int, val checks: Int, val withTime: Int, val linkedToSuggestion: Int, val looseReminders: Int, val logDropped: Boolean)

    /** Tijdstip uit de oude meldingsinstelling, zodat geen enkele melding verloren gaat. */
    fun timeFromV1(n: JSONObject?): String? {
        n ?: return null
        val mode = n.optString("mode", "off")
        return when (mode) {
            "daily" -> n.optString("dailyTime").takeIf { HM_RE.matches(it) } ?: "10:00"
            "window" -> n.optString("winStart").takeIf { HM_RE.matches(it) } ?: "09:00"
            "flexible" -> when (n.optString("pref")) { "morning" -> "09:00"; "afternoon" -> "13:00"; "evening" -> "18:00"; else -> "10:00" }
            else -> null       // "off" en het oude "manual": er kwamen ook geen automatische meldingen
        }
    }

    /** Oude gewoontes + afvinkingen + meldingstijden naar 2.0. Logboek en oude meldingsstatus vervallen. */
    fun migrateV1(habitsRaw: String?, notifRaw: String?): Pair<Db, MigrationReport> {
        val d = Db.seeded()
        var n = 0; var checks = 0; var withTime = 0; var linked = 0
        val arr = try { habitsRaw?.trim()?.let { if (it.startsWith("[")) JSONArray(it) else JSONObject(it).optJSONArray("habits") } } catch (e: Exception) { null }
        val newOrder = mutableListOf<Habit>()
        if (arr != null) for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            val name = o.optString("name").trim().take(40); if (name.isEmpty()) continue
            var id = o.optString("id"); if (!ID_RE.matches(id) || d.habit(id) != null || newOrder.any { it.id == id }) id = newId()
            val time = timeFromV1(o.optJSONObject("notif")); if (time != null) withTime++
            // Niets samenvoegen: ook een gewoonte met de naam van een standaardsuggestie blijft een eigen habit (dubbele namen worden gemeld)
            val h = Habit(id, customName = name, times = normTimes(listOf(time)), days = ALL_DAYS, active = true, source = "own", legacyIcon = o.str("icon"), legacyEmoji = o.str("emoji"))
            newOrder += h; n++
            o.optJSONObject("done")?.let { done -> done.keys().forEach { k ->
                if (KEY_RE.matches(k) && done.opt(k).let { it != null && it != false && it != 0 }) { Check(id, k, name, h.categoryId, d.categoryName(h.categoryId), time).let { ck -> d.checks[ck.key] = ck }; checks++ }
            } }
        }
        d.habits.addAll(0, newOrder)                  // eigen (actieve) gewoontes bovenaan, in de oude volgorde
        // Oude meldingsstand: pauze of "alles uit" wordt de nieuwe pauzeschakelaar (de oude stemming vervalt)
        var logDropped = false
        try { notifRaw?.let { JSONObject(it) }?.let { s ->
            logDropped = s.has("log") || s.has("sent")
            val p = s.optJSONObject("pause")
            val pauseOn = p != null && p.optBoolean("active") && (p.isNull("until") || !p.has("until") || p.optLong("until") > System.currentTimeMillis() || p.optString("resume") == "ask")
            val off = s.optJSONObject("settings")?.optBoolean("enabled", true) == false
            d.settings.paused = pauseOn || off
        } } catch (e: Exception) { }
        return d to MigrationReport(n, checks, withTime, linked, looseReminders = 0, logDropped = logDropped)
    }

    /* ---------------- export / import ---------------- */

    fun exportText(d: Db): String = writeV2(d).put("geexporteerd", Instant.now().toString()).toString(2)
    /** Import: 2.0-export, of een oude export (lijst of {habits}) van vóór 2.0. Logboekgegevens worden genegeerd. */
    fun parseImport(text: String): Db? = try {
        val t = text.trim()
        if (t.startsWith("[")) migrateV1(t, null).first.takeIf { it.habits.any { h -> h.active } }
        else {
            val o = JSONObject(t)
            if (o.optInt("versie") == 2) readV2(o)?.also { it.addMissingDefaults() }
            else if (o.has("habits")) migrateV1(o.optJSONArray("habits")?.toString(), null).first.takeIf { it.habits.any { h -> h.active } }
            else null
        }
    } catch (e: Exception) { null }
}
