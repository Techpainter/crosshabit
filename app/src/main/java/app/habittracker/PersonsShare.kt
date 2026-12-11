package app.habittracker

import org.json.JSONArray
import org.json.JSONObject
import java.text.Normalizer

/*
 * 5.9 (7b): eigen personen delen met één bestand. Exact hetzelfde formaat en dezelfde regels als de webversie
 * (src/core/persons-share.ts).
 * Exporteren: alleen personen zonder standaardsleutel, met naam, emoji, toelichting, tijden (lines) en hun habits (naam, tijd,
 * dagen en doel). Nooit afvinkingen, archief, categorieën, mappen of instellingen.
 * Importeren voegt alleen toe: bestaande personen, habits, afvinkingen en instellingen blijven ongewijzigd. Dit pad gebruikt
 * nooit Json.parseImport of AppStore.replaceDb (die vervangen de hele database).
 */
object PersonsShare {
    const val SOORT = "personen"
    const val VERSIE = 1
    private const val MAX_PERSONS = 500; private const val MAX_HABITS = 200; private const val MAX_LINES = 100; private const val MAX_TEXT = 500

    class SharedHabit(val name: String, val time: String?, val days: List<Int>, val goal: String?)
    class SharedLine(val time: String, val text: String)
    class SharedPerson(val name: String, val emoji: String, val about: String, val lines: List<SharedLine>, val habits: List<SharedHabit>, val key: String? = null)
    class PersonsFile(val exported: String, val persons: List<SharedPerson>)
    class Plan(val fresh: List<SharedPerson>, val skipped: List<SharedPerson>)
    sealed class Parsed { class Ok(val file: PersonsFile) : Parsed(); class Err(val code: String) : Parsed() }

    /** Eigen personen: zonder standaardsleutel. */
    fun ownPersons(db: Db): List<Person> = db.persons.filter { it.key == null }
    /** Telling voor de kaart: eigen personen en hun habits. */
    fun ownCounts(db: Db): Pair<Int, Int> = ownPersons(db).let { own -> own.size to own.sumOf { p -> p.habitIds.count { db.habit(it) != null } } }

    /** Het personenbestand als JSON-object. [nowIso] zonder milliseconden, bijvoorbeeld "2026-12-10T21:45:00Z". */
    fun export(db: Db, nowIso: String = java.time.Instant.now().truncatedTo(java.time.temporal.ChronoUnit.SECONDS).toString()): JSONObject {
        val lang = db.lang
        return JSONObject().put("app", "habit-tracker").put("soort", SOORT).put("versie", VERSIE).put("geexporteerd", nowIso)
            .put("persons", JSONArray().apply { ownPersons(db).forEach { p -> put(JSONObject()
                .put("name", p.name(lang)).put("emoji", p.emoji()).put("about", p.about(lang))
                .put("lines", JSONArray().apply { p.lines(lang).forEach { l -> put(JSONObject().put("time", l.time).put("text", l.text)) } })
                .put("habits", JSONArray().apply { p.habitIds.mapNotNull { db.habit(it) }.forEach { h -> put(JSONObject()
                    .put("name", h.name(lang)).put("time", h.time ?: JSONObject.NULL).put("days", JSONArray(h.days.sorted()))
                    .put("goal", h.goal ?: JSONObject.NULL)) } })) } })
    }
    fun exportText(db: Db): String = export(db).toString(2)
    fun fileName() = "crosshabit-personen-" + java.time.LocalDate.now() + ".json"

    /** Naam vergelijken: NFC, kleine letters, zonder spaties. */
    fun personNameKey(s: String): String = Normalizer.normalize(s, Normalizer.Form.NFC).lowercase().replace(Regex("\\s+"), "")
    private fun habitNameKey(s: String): String = Normalizer.normalize(s, Normalizer.Form.NFC).lowercase().trim()
    private fun validHm(s: String) = HM_RE.matches(s) && s.substring(0, 2).toInt() < 24 && s.substring(3, 5).toInt() < 60

    private fun JSONObject.strOrNull(k: String, max: Int = MAX_TEXT): String? = opt(k).let { if (it is String) it.take(max) else null }
    private class Bad : Exception()

    /**
     * Bestand herkennen aan app, soort en versie. Een ander bestand (zoals een volledige back-up) = "persons_not_file";
     * een beschadigd of onbekend personenbestand = "persons_bad_file".
     */
    fun parse(text: String): Parsed {
        val r = try { JSONObject(text) } catch (e: Exception) { return Parsed.Err("persons_bad_file") }
        if (r.opt("app") != "habit-tracker" || r.opt("soort") != SOORT) return Parsed.Err("persons_not_file")
        val versie = r.opt("versie"); val arr = r.opt("persons")
        if (!(versie is Number && versie.toDouble() == VERSIE.toDouble()) || arr !is JSONArray || arr.length() > MAX_PERSONS) return Parsed.Err("persons_bad_file")
        return try {
            val persons = (0 until arr.length()).map { i ->
                val p = arr.opt(i) as? JSONObject ?: throw Bad()
                val name = p.strOrNull("name", 80)?.trim().orEmpty(); if (name.isEmpty()) throw Bad()
                val lines = mutableListOf<SharedLine>()
                if (!p.isNull("lines") && p.has("lines")) {
                    val la = p.opt("lines") as? JSONArray ?: throw Bad()
                    for (j in 0 until minOf(la.length(), MAX_LINES)) {
                        val l = la.opt(j) as? JSONObject ?: throw Bad()
                        val t = l.strOrNull("time", 6); val tx = l.strOrNull("text")
                        if (t == null || !validHm(t) || tx == null) throw Bad()
                        if (tx.isNotBlank()) lines += SharedLine(t, tx.trim())
                    }
                }
                val habits = mutableListOf<SharedHabit>()
                if (!p.isNull("habits") && p.has("habits")) {
                    val ha = p.opt("habits") as? JSONArray ?: throw Bad()
                    for (j in 0 until minOf(ha.length(), MAX_HABITS)) {
                        val h = ha.opt(j) as? JSONObject ?: throw Bad()
                        val hn = h.strOrNull("name", 80)?.trim().orEmpty(); if (hn.isEmpty()) throw Bad()
                        val time = if (h.isNull("time")) null else h.strOrNull("time", 6) ?: throw Bad()
                        if (time != null && !validHm(time)) throw Bad()
                        val days = if (h.isNull("days")) emptyList() else (h.opt("days") as? JSONArray ?: throw Bad()).let { da ->
                            (0 until da.length()).map { k -> val d = da.opt(k)
                                if (d !is Number || d.toDouble() != Math.floor(d.toDouble()) || d.toDouble() !in 1.0..7.0) throw Bad(); d.toInt() } }
                        val goal = if (h.isNull("goal")) null else h.strOrNull("goal")
                        habits += SharedHabit(hn, time, days.distinct().sorted(), goal?.trim()?.takeIf { it.isNotEmpty() })
                    }
                }
                SharedPerson(name, p.strOrNull("emoji", 16).orEmpty(), p.strOrNull("about").orEmpty().trim(), lines, habits, p.strOrNull("key", 80))
            }
            Parsed.Ok(PersonsFile(r.strOrNull("geexporteerd", 40).orEmpty(), persons))
        } catch (e: Bad) { Parsed.Err("persons_bad_file") }
    }

    /**
     * Wat een import zou doen, zonder iets te veranderen: een persoon wordt overgeslagen als er al een persoon is met dezelfde
     * naam (zie [personNameKey]; ook een standaardpersoon) of dezelfde sleutel, of als hij eerder in hetzelfde bestand staat.
     */
    fun plan(db: Db, file: PersonsFile): Plan {
        val names = db.persons.map { personNameKey(it.name(db.lang)) }.toMutableSet()
        val keys = db.persons.mapNotNull { it.key }.toSet()
        val fresh = mutableListOf<SharedPerson>(); val skipped = mutableListOf<SharedPerson>()
        for (p in file.persons) {
            val n = personNameKey(p.name)
            if (n in names || (p.key != null && p.key in keys)) { skipped += p; continue }
            names += n; fresh += p
        }
        return Plan(fresh, skipped)
    }

    /**
     * Voert de import uit: alleen toevoegen. Een nieuwe persoon komt achteraan. Een habit met een naam die al in de bibliotheek
     * staat, wordt gekoppeld (eigen kopie bij de persoon, de bibliotheekhabit blijft ongewijzigd); anders wordt het een nieuwe
     * habit van die persoon (niet in Habits). Geeft het aantal toegevoegde personen terug (0 = niets veranderd).
     */
    fun apply(db: Db, file: PersonsFile): Int {
        val fresh = plan(db, file).fresh
        for (sp in fresh) {
            val p = Person(newId("p"), customName = sp.name, customAbout = sp.about.ifEmpty { null },
                customLines = sp.lines.sortedBy { it.time }.map { Line(it.time, it.text) }, customEmoji = sp.emoji.ifEmpty { null })
            db.persons.add(p)
            val seen = mutableSetOf<String>()
            for (sh in sp.habits) {
                val k = habitNameKey(sh.name); if (!seen.add(k)) continue
                val lib = db.library().firstOrNull { habitNameKey(it.name(db.lang)) == k }
                if (lib != null) { HabitLinks.addToPerson(db, p.id, lib.id); continue }
                val h = Habit(newId(), customName = sh.name, times = listOfNotNull(sh.time), days = sh.days.toSet(), active = false,
                    source = "person:${p.id}", inLibrary = false, folderId = NEW_FOLDER, goal = sh.goal, created = System.currentTimeMillis())
                db.habits.add(h); p.habitIds.add(h.id)
            }
        }
        return fresh.size
    }
}
