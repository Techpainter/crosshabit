package app.habittracker

/*
 * 5.10 (gelijk aan de webversie, fixes v3 punt 45): personen en gewoonten importeren door tekst te plakken.
 * Pure module: alleen tekst en lijsten, geen scherm. Dagen: 1 = maandag … 7 = zondag. Geen days = elke dag; geen time = geen vaste tijd.
 *
 * Regels voor een gewoonte (zie de briefing, regel 1 t/m 11):
 *  - elke regel is een gewoonte; ";" en een punt gevolgd door een spatie of het regeleinde splitsen ook ("7.30" blijft heel);
 *  - opsommingstekens, nummers, checkboxes en emoji aan het begin vallen weg, van vetgedrukt alleen de tekens ** en __;
 *  - alleen tijden en dagen aan het begin of einde tellen (in elke volgorde, ook meer achter elkaar); een voegwoord ervoor
 *    (at, on, every, each, op, om, elke) en haakjes of komma's eromheen vallen mee weg;
 *  - een losse "Sun"/"Sat" aan het begin telt alleen met ":", "-", "–", "," of een tijd erachter; aan het einde telt een kleine
 *    "sun"/"sat" alleen na on/every/each;
 *  - Nederlands alleen met volle dagnamen, werkdagen, weekend, dagelijks, elke dag, "t/m" en "tot"; geen afkortingen;
 *  - de tekst zelf wordt nooit herschreven of ingekort.
 *
 * Bewust zonder \p{...}-klassen en zonder "$": de patronen werken zo gelijk op de JVM (tests) en op Android (ICU).
 */

data class ParsedHabit(val text: String, val time: String? = null, val days: List<Int>? = null)
data class ParsedPerson(val name: String, val habits: List<ParsedHabit>)
data class ImportOp(val action: String, val name: String, val habits: List<ParsedHabit>) { companion object { const val CREATE = "create"; const val APPEND = "append" } }
/** Uitkomst van [HabitImport.parsePersons]: de personen, of [error] = "name_required". */
data class PersonImportResult(val persons: List<ParsedPerson> = emptyList(), val error: String? = null)
/** Wat een import heeft gemaakt, om hem in één keer terug te draaien. [touched] = bestaande personen die gewoonten kregen. */
data class ImportRecord(val persons: List<String> = emptyList(), val habits: List<String> = emptyList(), val touched: Int = 0)

object HabitImport {
    // \s in JavaScript omvat ook de harde spatie e.d.; hier hetzelfde
    private const val WC = "\\s\\u00A0\\u1680\\u2000-\\u200A\\u2028\\u2029\\u202F\\u205F\\u3000\\uFEFF"
    private const val W = "[$WC]"
    private val I = RegexOption.IGNORE_CASE

    /* ---------------- dagen ---------------- */

    private val DAY_WORDS: List<Pair<Regex, Int>> = listOf(
        Regex("^(mondays?|mon|maandag)\\z", I) to 1, Regex("^(tuesdays?|tues?|dinsdag)\\z", I) to 2, Regex("^(wednesdays?|wed|woensdag)\\z", I) to 3,
        Regex("^(thursdays?|thurs?|thu|donderdag)\\z", I) to 4, Regex("^(fridays?|fri|vrijdag)\\z", I) to 5, Regex("^(saturdays?|sat|zaterdag)\\z", I) to 6,
        Regex("^(sundays?|sun|zondag)\\z", I) to 7,
    )
    private const val DAYNAME = "(?:mondays?|mon|tuesdays?|tues?|wednesdays?|wed|thursdays?|thurs?|thu|fridays?|fri|saturdays?|sat|sundays?|sun|" +
        "maandag|dinsdag|woensdag|donderdag|vrijdag|zaterdag|zondag)"
    private const val RANGE_SEP = "(?:$W*[-–]$W*|$W+(?:to|through|t/m|tot en met|tot)$W+)"
    private const val KEYWORD = "(?:weekdays|weekends?|werkdagen|daily|everyday|every$W+day|each$W+day|dagelijks|elke$W+dag)"
    private const val DAY_ITEM = "(?:$DAYNAME$RANGE_SEP$DAYNAME|$KEYWORD|$DAYNAME)"
    private const val LIST_SEP = "(?:$W*[,/&]$W*|$W+(?:and|en)$W+)"
    private const val DAY_EXPR = "$DAY_ITEM(?:$LIST_SEP$DAY_ITEM)*"

    private val RANGE_WORD = Regex("$W+(?:t/m|tot en met|tot|to|through)$W+", I)
    private val LIST_SPLIT = Regex(LIST_SEP, I)
    private val DAY_RANGE = Regex("^($DAYNAME)$RANGE_SEP($DAYNAME)\\z", I)
    private val WS_RUN = Regex("$W+")

    private fun dayNum(w: String): Int? { for ((re, n) in DAY_WORDS) if (re.containsMatchIn(w)) return n; return null }
    private val ALL = listOf(1, 2, 3, 4, 5, 6, 7)

    /** Dagen van een dagaanduiding (al herkend door DAY_EXPR). */
    private fun daysOf(expr: String): List<Int> {
        val out = sortedSetOf<Int>()
        // eerst elk bereik als "-" schrijven: "t/m" en "tot en met" bevatten anders een lijstteken ("/", " en ")
        val items = LIST_SPLIT.split(RANGE_WORD.replace(expr, "-"))
        for (raw in items) {
            val it = WS_RUN.replace(raw.trim().lowercase(), " ")
            when {
                it in setOf("daily", "everyday", "every day", "each day", "dagelijks", "elke dag") -> out.addAll(ALL)
                it == "weekdays" || it == "werkdagen" -> out.addAll(listOf(1, 2, 3, 4, 5))
                it == "weekend" || it == "weekends" -> out.addAll(listOf(6, 7))
                else -> {
                    val m = DAY_RANGE.find(it)
                    if (m != null) {
                        val a = dayNum(m.groupValues[1])!!; val b = dayNum(m.groupValues[2])!!
                        var d = a; var n = 0
                        while (n < 7) { out.add(d); if (d == b) break; d = d % 7 + 1; n++ }       // ook rond de week: vr-ma
                    } else dayNum(it)?.let { n -> out.add(n) }
                }
            }
        }
        return out.toList()
    }

    /* ---------------- tijden ---------------- */

    private const val TIME_EXPR = "\\d{1,2}(?::\\d{2})?$W*(?:am|pm)?(?:$W*(?:[-–]|to|tot)$W*\\d{1,2}(?::\\d{2})?$W*(?:am|pm)?)?"
    private val TIME_FULL = Regex("^(\\d{1,2})(?::(\\d{2}))?$W*(am|pm)?(?:$W*(?:[-–]|to|tot)$W*(\\d{1,2})(?::(\\d{2}))?$W*(am|pm)?)?\\z", I)

    /** "HH:mm" van een tijdaanduiding, of null als het geen tijd is (een kaal getal zonder ":" of am/pm is geen tijd). */
    private fun timeOf(expr: String): String? {
        val m = TIME_FULL.find(expr.trim()) ?: return null
        fun g(i: Int) = m.groups[i]?.value
        val ranged = g(4) != null
        val marked = g(2) != null || g(3) != null || (ranged && (g(5) != null || g(6) != null))
        if (!marked) return null
        var h = g(1)!!.toInt(); val min = g(2)?.toInt() ?: 0
        val ap = (g(3) ?: if (ranged) g(6) else null)?.lowercase()           // "7-8am": het begin krijgt ook am
        if (ap != null) { if (h < 1 || h > 12) return null; h = if (ap == "am") (if (h == 12) 0 else h) else (if (h == 12) 12 else h + 12) }
        if (h > 23 || min > 59) return null
        if (ranged) {                                                         // het einde moet ook een geldige tijd zijn
            val h2 = g(4)!!.toInt(); val m2 = g(5)?.toInt() ?: 0
            if (h2 > 24 || m2 > 59) return null
        }
        return h.toString().padStart(2, '0') + ":" + min.toString().padStart(2, '0')
    }

    /* ---------------- regels ---------------- */

    private val MARKER = Regex("^$W*(?:[-*•+–·▪◦‣]$W+|\\d+[.)]$W+|\\[[ xX]\\]$W*)")
    private val CONNECTOR = Regex("$W+(?:at|on|every|each|op|om|elke)\\z", I)

    /** Emoji, emoji-tekens (Extended_Pictographic, modifiers, vlagletters, variatie-, verbindings- en keycap-teken). */
    private fun isEmojiCp(c: Int): Boolean = when {
        c == 0xFE0F || c == 0x200D || c == 0x20E3 -> true
        c in 0x1F1E6..0x1F1FF -> true
        c in 0x1F000..0x1FAFF -> true
        c in 0x1FC00..0x1FFFD -> true
        c == 0x00A9 || c == 0x00AE || c == 0x203C || c == 0x2049 || c == 0x2122 || c == 0x2139 || c == 0x24C2 -> true
        c in 0x2194..0x21AA || c in 0x231A..0x23FF || c in 0x25AA..0x25FE || c in 0x2600..0x27BF -> true
        c == 0x2934 || c == 0x2935 || c in 0x2B05..0x2B55 || c == 0x3030 || c == 0x303D || c == 0x3297 || c == 0x3299 -> true
        else -> false
    }
    /** Lengte van de emoji aan het begin met de spaties erachter, of 0 als er geen emoji staat. */
    private fun emojiLead(s: String): Int {
        var i = 0
        while (i < s.length) { val c = s.codePointAt(i); if (!isEmojiCp(c)) break; i += Character.charCount(c) }
        if (i == 0) return 0
        while (i < s.length && WS_CHAR(s[i])) i++
        return i
    }
    private fun WS_CHAR(c: Char) = c.isWhitespace() || c == ' ' || c == '\uFEFF'

    private class Lead(val text: String, val marked: Boolean)
    /** Haalt opsommingstekens, nummers, checkboxes en emoji aan het begin weg; [marked] = er stond een opsommingsteken of nummer. */
    private fun stripLead(line: String): Lead {
        var s = line; var marked = false
        for (i in 0 until 6) {
            val m = MARKER.find(s); if (m != null) { s = s.substring(m.value.length); marked = true; continue }
            val e = emojiLead(s); if (e > 0) { s = s.substring(e); continue }
            break
        }
        return Lead(s.trim(), marked)
    }
    private fun unbold(s: String) = s.replace("**", "").replace("__", "")

    private class Tagged(val text: String, val time: String?, val days: List<Int>?, val tagged: Boolean)

    private val END_TIME = Regex("(^|[$WC,(])($TIME_EXPR)[$WC,.)]*\\z", I)
    private val END_DAY = Regex("(^|[$WC,(])($DAY_EXPR)[$WC,.)]*\\z", I)
    private val TAIL_JUNK = Regex("[$WC,(]+\\z")
    private val AFTER_CONNECTOR = Regex("(?:^|$W)(?:on|every|each)$W*\\z", I)
    private val START_TIME = Regex("^($TIME_EXPR)(?:$W*[:\\-–,]$W*|$W+|\\z)", I)
    private val START_DAY = Regex("^($DAY_EXPR)($W*[:\\-–,]$W*|$W+(?=$TIME_EXPR(?:$W|\\z|[:\\-–,])))", I)
    private val END_PUNCT = Regex("[$WC,;:\\-–(]+\\z")
    private val START_PUNCT = Regex("^[$WC,;:\\-–)]+")

    /** Tijd en dagen aan het begin en einde van één gewoonte (regel 3 t/m 7 en 10). */
    private fun tagLine(input: String): Tagged {
        var s = input.trim(); var time: String? = null; var days: List<Int>? = null; var tagged = false; var cutEnd = false; var cutStart = false
        fun addDays(d: List<Int>) { days = ((days ?: emptyList()) + d).toSortedSet().toList() }
        // einde: herhaal zolang er een tijd of dag achteraan staat
        for (guard in 0 until 8) {
            val t = END_TIME.find(s)
            if (t != null && timeOf(t.groupValues[2]) != null) {
                time = timeOf(t.groupValues[2])!!; s = s.substring(0, t.range.first + t.groupValues[1].length); tagged = true; cutEnd = true
                s = TAIL_JUNK.replace(s, ""); s = CONNECTOR.replaceFirst(s, ""); continue
            }
            val d = END_DAY.find(s)
            if (d != null) {
                val before = s.substring(0, d.range.first + d.groupValues[1].length)
                val word = d.groupValues[2]
                if ((word == "sun" || word == "sat") && !AFTER_CONNECTOR.containsMatchIn(before)) break        // "Walk in the sun"
                addDays(daysOf(word)); s = TAIL_JUNK.replace(before, ""); s = CONNECTOR.replaceFirst(s, ""); tagged = true; cutEnd = true; continue
            }
            break
        }
        // begin: een tijd gevolgd door een scheidingsteken of spatie; dagen alleen met ":", "-", "–", "," of een tijd erachter
        for (guard in 0 until 8) {
            val t = START_TIME.find(s)
            if (t != null && timeOf(t.groupValues[1]) != null) { time = time ?: timeOf(t.groupValues[1])!!; s = s.substring(t.value.length); tagged = true; cutStart = true; continue }
            val d = START_DAY.find(s)
            if (d != null) { addDays(daysOf(d.groupValues[1])); s = s.substring(d.value.length); tagged = true; cutStart = true; continue }
            break
        }
        // haakjes, komma's en streepjes vallen alleen weg aan de kant waar een tijd of dag is weggehaald ("Morning routine:" blijft zo)
        var text = s.trim()
        if (cutEnd) text = END_PUNCT.replace(text, "")
        if (cutStart) text = START_PUNCT.replace(text, "")
        text = text.trim()
        if (text == "") return Tagged(input.trim(), null, null, false)     // nooit een gewoonte weglaten (regel 8)
        val dd = days
        return Tagged(text, time, if (dd == null || dd.size == 7) null else dd, tagged)
    }

    private val SENTENCE_SPLIT = Regex(";|\\.(?=$W|\\z)")
    /** Splitst een regel in zinnen: ";" en een punt gevolgd door een spatie of het einde (regel 1). */
    private fun sentences(s: String): List<String> = SENTENCE_SPLIT.split(s).map { it.trim() }.filter { it != "" }

    private fun toHabit(t: Tagged) = ParsedHabit(t.text, t.time, t.days)

    /** Eén regel als gewoonte(n), zonder kopjes over te slaan (het veld in Habits bij één regel). */
    fun parseLine(line: String): List<ParsedHabit> = sentences(unbold(stripLead(line).text)).map { toHabit(tagLine(it)) }

    /* ---------------- kopjes (P1) ---------------- */

    private class Line(val text: String, val marked: Boolean, val edge: Boolean) { var heading = false; var name = "" }

    private val HASH_LEAD = Regex("^#+$W*")
    private val ENDS_COLON = Regex(":$W*\\z")
    private val ALL_BOLD = Regex("^(\\*\\*|__)(.+)\\1\\z")
    private val NAME_COLON = Regex("$W*:$W*\\z")

    private fun analyse(lines: List<String>): List<Line> {
        val rows = lines.map { raw ->
            val lead = stripLead(raw); val t = lead.text
            val plain = unbold(t).trim()
            val edge = plain != "" && tagLine(plain.removeSuffix(":")).tagged
            Line(t, lead.marked, edge)
        }.filter { it.text != "" }
        rows.forEachIndexed { i, r ->
            val t = r.text; val next = rows.getOrNull(i + 1)
            val hash = t.startsWith("#")
            val colon = ENDS_COLON.containsMatchIn(t)
            val bm = ALL_BOLD.find(t)
            val bold = !r.marked && bm != null && !(bm.groupValues[2].contains("**") || bm.groupValues[2].contains("__"))   // helemaal vetgedrukt, niet "**Wake up** 06:30"
            val before = !r.marked && !r.edge && !hash && !colon && next != null && next.marked
            r.heading = hash || colon || bold || before
            if (r.heading) r.name = NAME_COLON.replace(unbold(HASH_LEAD.replace(t, "")), "").trim()
        }
        return rows
    }

    /** Gewoonten uit een tekst (Habits): kopjes worden overgeslagen en geteld. */
    fun scanHabits(text: String): Pair<List<ParsedHabit>, Int> {
        val rows = analyse(text.split(Regex("\\r?\\n")))
        val habits = ArrayList<ParsedHabit>(); var skipped = 0
        for (r in rows) {
            if (r.heading) { skipped++; continue }
            habits += sentences(unbold(r.text)).map { toHabit(tagLine(it)) }
        }
        return habits to skipped
    }
    fun parseHabits(text: String): List<ParsedHabit> = scanHabits(text).first

    /* ---------------- personen (P1 t/m P7) ---------------- */

    private fun key(s: String) = s.trim().lowercase()

    fun parsePersons(text: String): PersonImportResult {
        val rows = analyse(text.split(Regex("\\r?\\n")))
        if (rows.isEmpty()) return PersonImportResult()
        class P(val name: String, val habits: MutableList<ParsedHabit> = ArrayList())
        val out = ArrayList<P>()
        fun habitsOf(r: Line) = sentences(unbold(r.text)).map { toHabit(tagLine(it)) }
        var i = 0
        // P4: regels vóór het eerste kopje; de eerste is de naam als hij geen opsommingsteken, tijd of dag heeft
        if (!rows[0].heading) {
            val first = rows[0]
            if (first.marked || first.edge) return PersonImportResult(error = "name_required")
            val p = P(NAME_COLON.replace(unbold(first.text), "").trim())
            i = 1
            while (i < rows.size && !rows[i].heading) { p.habits += habitsOf(rows[i]); i++ }
            out += p
        }
        while (i < rows.size) {
            val r = rows[i]
            if (r.heading) out += P(r.name) else out.last().habits += habitsOf(r)
            i++
        }
        // P7: dezelfde naam twee keer in de tekst: samen op de plek van de eerste
        val merged = ArrayList<P>()
        for (p in out) {
            val same = merged.find { key(it.name) == key(p.name) }
            if (same != null) same.habits += p.habits else merged += P(p.name, p.habits.toMutableList())
        }
        return PersonImportResult(merged.filter { it.name != "" }.map { ParsedPerson(it.name, it.habits.toList()) })
    }

    /** P7: per persoon nieuw (create) of bij een bestaande persoon (append, met de bestaande naam). */
    fun plan(existingNames: List<String>, persons: List<ParsedPerson>): List<ImportOp> = persons.map { p ->
        val hit = existingNames.find { key(it) == key(p.name) }
        if (hit != null) ImportOp(ImportOp.APPEND, hit, p.habits) else ImportOp(ImportOp.CREATE, p.name, p.habits)
    }

    /** Meer dan één regel = import (P5); één regel = gewoon zoeken en toevoegen. */
    fun isMultiLine(text: String): Boolean = text.contains('\n')
}
