package app.habittracker

import java.time.LocalDate
import kotlin.random.Random

/*
 * Datamodel 2.0: één bron van waarheid voor habits, categorieën, afvinkingen en personen.
 * Puur Kotlin (geen Android), zodat alle regels met unit-tests te controleren zijn.
 */

const val ALL = ""                 // filterwaarde "Alles"
val ALL_DAYS: Set<Int> = (1..7).toSet()   // 1 = maandag … 7 = zondag

fun newId(prefix: String = "h"): String = prefix + System.currentTimeMillis().toString(36) + Random.nextInt(0, 1_679_615).toString(36)
/** 4.9: aanmaakmoment uit een id van [newId] (habit "h…" of persoon "p…"; de eerste 8 tekens na het voorvoegsel zijn de tijd); 0 als dat niet kan. */
fun createdFromId(id: String): Long {
    if (id.firstOrNull() !in setOf('h', 'p') || id.length < 9) return 0
    val ms = id.substring(1, 9).toLongOrNull(36) ?: return 0
    return if (ms in 1_300_000_000_000L..System.currentTimeMillis() + 86_400_000L) ms else 0
}
/**
 * 5.4: sorteersleutel op achternaam: "Albert Einstein" → "Einstein", "Vincent van Gogh" → "Gogh", "Leonardo da Vinci" → "Vinci".
 * Tussenvoegsels en achtervoegsels (jr., sr., II) tellen niet mee; een naam van één woord blijft zoals hij is. De voornaam telt mee bij gelijke achternamen.
 */
private val NAME_PARTICLES = setOf("van", "de", "der", "den", "het", "'t", "te", "ten", "ter", "da", "di", "du", "do", "dos", "das", "von", "zu", "la", "le", "del", "della", "des", "al", "el", "bin", "ibn", "mac", "st.")
private val NAME_SUFFIXES = setOf("jr", "jr.", "sr", "sr.", "ii", "iii", "iv")
fun surnameKey(name: String): String {
    val w = name.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }.toMutableList()
    while (w.size > 1 && w.last().lowercase().trimEnd(',') in NAME_SUFFIXES) w.removeAt(w.size - 1)
    if (w.size <= 1) return name.trim()
    val rest = w.dropLast(1).filter { it.lowercase() !in NAME_PARTICLES }
    return (w.last() + " " + rest.joinToString(" ")).trim()
}
/** 4.9: sorteren in Habits. */
val SORTS = listOf("az", "za", "new", "old", "manual")          // 5.2: "manual" = eigen volgorde (slepen)

class Category(val id: String, val key: String?, var customName: String? = null, var emoji: String? = null) {
    /** Standaardcategorieën wisselen mee met de taal; een zelf gekozen naam blijft in beide talen. */
    fun name(lang: String): String = customName ?: STD_CATEGORIES.firstOrNull { it.first == key }?.second?.of(lang) ?: "?"
}

class Habit(
    val id: String,
    var key: String? = null,            // standaardsuggestie (vertaald) of null
    var customName: String? = null,     // eigen naam: wordt niet vertaald
    var times: List<String> = emptyList(),   // tijdstippen "HH:mm" (gesorteerd); leeg = geen melding. Elk tijdstip = eigen melding en eigen afvinkregel.
    var days: Set<Int> = ALL_DAYS,
    var categoryId: String? = null,
    var active: Boolean = false,        // actief in de planning (verschijnt in Vandaag)
    var source: String = "own",         // "standard" | "own" | "person:<id>"
    var legacyIcon: String? = null,     // icoon uit 1.x: niet meer getoond, wel bewaard
    var legacyEmoji: String? = null,
    var inLibrary: Boolean = true,      // staat in Inspiratie (habits van bekende personen pas na + in Dagritmes)
    var folderId: String? = null,       // map in Inspiratie (alleen overzicht; los van categorieën)
    var goal: String? = null,           // Doel (optioneel), klein onder de naam
    var startDate: String? = null,      // eerste dag in Vandaag ("yyyy-MM-dd"); null = onbekend (oude data), dan geen grens
    var below: Boolean = false,         // zonder tijdstip: onder het kader met tijden (anders erboven); geldt voor alle dagen
    var created: Long = 0,              // 4.9: aangemaakt (ms sinds 1970), voor sorteren op Nieuwste/Oudste; 0 = standaardhabit of onbekend
    var origin: String? = null,         // 4.9: kopie van deze habit van een bekend persoon (alleen om de boekjes-knop te tonen; geen verwijzing)
    var icon: String? = null,           // 5.4: icoon (één emoji) links van de naam in Dag; null = geen icoon
    var pickedFrom: String? = null,     // 5.4 (alleen nog om oude gegevens in te lezen; zie HabitLinks.migrate)
    var libraryHabitId: String? = null, // 5.5: habit bij een persoon: verwijst naar deze habit in de bibliotheek (alleen herkennen, nooit synchroniseren)
    /** 5.10 (gelijk aan web): eenmalig gepland op deze dagen (plus in de lijst van vandaag), los van de vaste weekdagen. Oplopend, uniek. */
    var onceDates: List<String> = emptyList(),
    /** 5.10: op deze dagen overgeslagen (min in de lijst van vandaag), terwijl de vaste weekdagen hem plannen. Oplopend, uniek. */
    var skipDates: List<String> = emptyList(),
    /** 5.11 (van web, 19 dec): dagen per tijdstip ("07:00" -> [1..5]); leeg = alle tijden op [days]. Nu alleen gelezen en bewaard. */
    var timeDays: Map<String, List<Int>> = emptyMap(),
) {
    /** Eerste tijdstip (handig voor plekken met één tijd); zetten vervangt alle tijden door deze ene. */
    var time: String?
        get() = times.firstOrNull()
        set(v) { times = listOfNotNull(v) }
    fun name(lang: String): String = customName ?: STD_HABIT_BY_KEY[key]?.name?.of(lang) ?: ""
    fun hint(lang: String): String? = if (customName == null) STD_HABIT_BY_KEY[key]?.hint?.of(lang) else null
    fun copy() = Habit(id, key, customName, times.toList(), days.toSet(), categoryId, active, source, legacyIcon, legacyEmoji, inLibrary, folderId, goal, startDate, below, created, origin, icon, pickedFrom, libraryHabitId, onceDates.toList(), skipDates.toList())
}

/** Afvinking: per datum, met momentopname van naam en categorie (blijft ook als de habit later verandert). */
/** 5.6.1: een verwijderde habit met zijn laatste instellingen en de personen waar hij bij stond ([links]: persoon-id en plek). */
class Archived(val habit: Habit, val links: List<Pair<String, Int>>, val at: Long)

class Check(val habitId: String, val date: String, val name: String, val categoryId: String?, val categoryName: String?, val time: String? = null) {
    val key get() = checkKey(date, habitId, time)
}
fun checkKey(date: String, habitId: String, time: String?) = "$date|$habitId|${time ?: ""}"
/** Eén regel in Vandaag: een habit op één tijdstip (of zonder tijdstip). */
/**
 * Eén regel in Dag. [owner] is alleen gezet bij een regel van gisteren die na middernacht valt (5.6):
 * die staat vandaag in Dag, maar afvinken en de tijd horen bij [owner].
 */
/** 5.10: Leef vandaag als: de dag, de persoon (null = eigen schema) en de tijdelijke vinkjes per persoon (los van de echte afvinkingen). */
class DayOverride(val date: String, var personId: String?, val done: MutableMap<String, MutableList<String>>)

class Slot(val habit: Habit, val time: String?, val owner: String? = null) {
    val id get() = "${habit.id}|${time ?: ""}" + (owner?.let { "|$it" } ?: "")
    fun dateOn(date: String) = owner ?: date
}
/** 5.6: tijden vóór 04:00 horen bij de nacht. */
const val NIGHT_END = 4 * 60
/**
 * 5.6 (één regel voor A2 en A3): een tijdstip dat normaal overdag of 's avonds valt (vanaf 04:00) en voor één dag
 * naar 00:00–03:59 is verschoven, ligt na middernacht en komt dus op de volgende dag te staan.
 */
fun nightCarry(std: String?, shown: String?): Boolean =
    std != null && shown != null && HM_RE.matches(std) && HM_RE.matches(shown) && toMin(std) >= NIGHT_END && toMin(shown) < NIGHT_END
/** Moment van een regel: de getoonde tijd op zijn eigen dag, of op de dag erna als hij na middernacht is verschoven. */
fun slotEpoch(date: String, std: String, shown: String, zone: java.time.ZoneId): Long =
    zonedEpoch(if (nightCarry(std, shown)) addDaysKey(date, 1) else date, shown, zone)
fun normTimes(t: Collection<String?>) = t.filterNotNull().filter { HM_RE.matches(it) }.distinct().sorted()
/**
 * 5.6: voorstel voor "+ Tijd": een uur na de laatste tijd, maar nooit een tijd die er al is.
 * Vroeger werd het voorstel na 23:59 steeds 23:59 (al aanwezig), waardoor er na een stuk of negen tijden niets meer bij kwam.
 * Is het uur erna bezet of voorbij middernacht, dan het eerstvolgende vrije hele uur (rondom), dan halve uren, dan elke minuut.
 */
fun suggestNextTime(times: Collection<String>): String? {
    if (times.isEmpty()) return null
    val used = times.map { toMin(it) }.toSet(); val last = used.max()
    fun hm(m: Int) = "%02d:%02d".format(m / 60, m % 60)
    if (last + 60 < 24 * 60 && last + 60 !in used) return hm(last + 60)
    for (step in listOf(60, 30, 15, 5, 1)) {
        val start = (last / step + 1) * step
        for (k in 0 until 24 * 60 / step) { val m = (start + k * step) % (24 * 60); if (m % step == 0 && m !in used) return hm(m) }
    }
    return null
}

class Line(val time: String, val text: String)

class Person(
    val id: String,
    var key: String? = null,                    // bekende persoon (vertaalde inhoud) of null
    var customName: String? = null,
    var customAbout: String? = null,
    var customLines: List<Line>? = null,
    val habitIds: MutableList<String> = mutableListOf(),
    var customEmoji: String? = null,
    /** 5.11 (van web, 19 dec): icoon in plaats van de avatar tonen. Nu alleen gelezen en bewaard. */
    var iconFirst: Boolean = false,
) {
    private val std get() = key?.let { STD_PERSON_BY_KEY[it] }
    fun name(lang: String) = customName ?: std?.name ?: ""
    /** 5.5: sorteersleutel op achternaam. Bekende personen (met hun eigen naam) hebben een vaste sleutel; andere namen via [surnameKey]. De zichtbare naam verandert nooit. */
    fun sortKey(lang: String): String = if (customName == null) std?.key?.let { STD_SORT_KEYS[it] } ?: surnameKey(name(lang)) else surnameKey(name(lang))
    /** 5.10: korte naam voor meldingen en de wisselknop: de achternaam bij bekende personen, anders de voornaam. */
    fun shortName(lang: String): String {
        val full = name(lang).trim()
        if (key != null) { if (customName == null) STD_SHORT_NAMES[key]?.let { return it }; return surnameKey(full).split(Regex("\\s+")).firstOrNull()?.takeIf { it.isNotEmpty() } ?: full }
        return full.split(Regex("\\s+")).firstOrNull()?.takeIf { it.isNotEmpty() } ?: full
    }
    fun about(lang: String) = customAbout ?: std?.about?.of(lang) ?: ""
    fun emoji() = customEmoji ?: std?.emoji ?: ""      // leeg = smiley met plus (nog geen icoon gekozen)
    /** Dagschema, altijd gesorteerd op tijd. Alleen weergave: maakt nooit meldingen. */
    fun lines(lang: String): List<Line> =
        (customLines ?: std?.lines?.map { Line(it.first, it.second.of(lang)) } ?: emptyList()).sortedBy { it.time }
}

class Settings(var lang: String = "nl", var paused: Boolean = false,
               /** 5.13 (gelijk aan web): doorzichtigheid van kaarten en balkjes (0-60 %) en zichtbaarheid van de achtergrondfoto (0-100 %), stappen van 5. */
               var bgCards: Int = 0, var bgImage: Int = 20,
               /** false = Vandaag staat op tijdstip; true = na de eerste keer slepen in Vandaag geldt de eigen volgorde. */
               var customOrder: Boolean = false,
               /** 4.9: sortering in Habits: "az", "za", "new" (nieuwste eerst, standaard) of "old". */
               var sort: String = "new",
               /** 4.9: sortering in Inspiratie (personen), dezelfde keuzes als [sort]. */
               var personSort: String = "new",
               /** Startmappen voor de standaardsuggesties zijn eenmalig aangemaakt (komen na verwijderen niet terug). */
               var foldersSeeded: Boolean = false,
               /** 4.9: habits van personen zijn eenmalig losgemaakt van die in Habits (zelfstandige kopieën). */
               var personCopies: Boolean = false,
               /** Weergave: "auto" (volgt Android: donkere modus of zuinige stand = donker), "light" (beige) of "dark". */
               var theme: String = "auto",
               /** Niet meer gebruikt sinds 3.4 (er is geen losse lijst meer); blijft voor oude exports. */
               var looseExpanded: Boolean = true,
               /** Geluid bij afvinken (standaard aan). */
               var sound: Boolean = true,
               /** 3.7: de korte tekst bij standaardhabits is eenmalig het Doel geworden. */
               var goalsFromHints: Boolean = false,
               /** 3.7: actieve habits hebben eenmalig een startdatum gekregen. */
               var startDates: Boolean = false,
               /** 3.8: habits zonder tijdstip hebben eenmalig een plek boven of onder het kader gekregen. */
               var todayZones: Boolean = false,
               /** 4.0: Taken opengeklapt (standaard open) en Archief opengeklapt (standaard dicht). */
               var tasksOpen: Boolean = true, var archiveOpen: Boolean = false,
               /** 4.0: volgorde van de drie blokken in Te doen: "timed" (met tijd), "untimed" (zonder tijd), "tasks" (Taken). */
               val blocks: MutableList<String> = BLOCKS.toMutableList(),
               /** 4.0: de blokvolgorde is eenmalig afgeleid van waar habits zonder tijd stonden (boven of onder het kader). */
               var blocksSeeded: Boolean = false,
               /** Teller voor de archiefvolgorde (nieuwste bovenaan). */
               var taskSeq: Long = 0,
               /** 4.3: groepen in Te doen opengeklapt (habits met tijd = "Gepland", zonder tijd = "Ongepland"). */
               var timedOpen: Boolean = true, var untimedOpen: Boolean = true,
               /** 4.3: verstopt extraatje: regenboogkleurige voortgangsbalk (3 seconden indrukken = aan/uit). */
               var rainbow: Boolean = false,
               var quotes: Boolean = false,          // 4.5: quote-blok alleen na tik op de aanhalingstekens bovenaan
               /** 5.5: weergave dagplanning: "compact" (standaard bij een nieuwe installatie) of "large" (vervangt Icoongrootte en Tekstgrootte uit 5.4). */
               var dayView: String = "compact",
               /** Lettertype van de dagplanning: "hand" (handgeschreven) of "standard" (5.13: de standaard) (5.6: het lettertype van de rest van de app; vervangt Noto Serif). */
               var dayFont: String = "hand",           // 30 dec (wens van Techpainter): bij de eerste keer het handschrift (op web nog Standaard)
               /** 5.5: aantal keer dat de app is geopend, voor de uitleg in Dag (alleen de eerste 5 openingen). */
               var introOpens: Int = 0,
               /** 5.6: hoe vaak je in Dag een habit of groep hebt gesleept of een groep hebt in- of uitgeklapt terwijl de uitleg er stond. Bij 2 verdwijnt de uitleg definitief. */
               var introActs: Int = 0,
               /** 5.5: eigen volgorde in Maand bij "Handmatig" (habit-id's). */
               val monthOrder: MutableList<String> = mutableListOf(),
               /** 5.6: welke kalenders in Maand zelf zijn uitgeklapt (blijft bewaard na sluiten van de app). Standaard alles ingeklapt. */
               val monthOpen: MutableSet<String> = linkedSetOf(),
               /** 5.5: eenmalige omzetting (koppelingen met Habits, iconen) is gedaan. */
               var migrated55: Boolean = false,
               /** 5.4: sortering in Maand: "color" (op mapkleur, standaard) of een van [SORTS]. */
               var monthSort: String = "color",
               /** 5.4: standaardhabits hebben eenmalig hun icoon gekregen. */
               var iconsSeeded: Boolean = false,
               /** 5.4: habits die al vóór 5.4 bij een persoon uit Habits waren gekozen, hebben eenmalig hun bron gekregen. */
               var pickedSeeded: Boolean = false,
               /** 5.4: verwijderde standaardpersonen (sleutels); die komen pas terug met "Herstel standaardinhoud". */
               val removedPeople: MutableSet<String> = mutableSetOf(),
               /** 5.10 (briefing 7, gelijk aan web): gepauzeerde categorieën (id's). Hun habits staan niet in Dag en sturen geen meldingen. */
               val pausedCategories: MutableSet<String> = linkedSetOf(),
               /** 5.6.1: verwijderde standaardhabits (sleutels): die komen niet vanzelf terug bij het opnieuw openen van de app. */
               val removedHabits: MutableSet<String> = mutableSetOf(),
               /** 5.6.1: de groep "Archief" onderaan Maand is uitgeklapt (standaard dicht). */
               var monthArchiveOpen: Boolean = false,
               /** 12-2026: de inspiratiebibliotheek is eenmalig bijgewerkt (zie [Db.migratePeople1226]). */
               var people1226: Boolean = false,
               /** 5.10: de dagen van de habits van bekende personen zijn eenmalig bijgewerkt uit famous-days.json (zie [Db.migrateFamousDays]). */
               var famousDays1412: Boolean = false,
               /** 5.8: tijdstip (ms) van de laatste geslaagde export; 0 = nog nooit. */
               var lastExport: Long = 0,
               /** 5.8: tijdstip (ms) waarop de export-herinnering het laatst is weggetikt (of het eerste gebruik); 0 = nog niet gezet. */
               var exportNag: Long = 0)

/** 5.4: sorteerkeuzes in Maand: eerst "op kleur", dan dezelfde als in de andere tabbladen. */
val MONTH_SORTS = listOf("color") + SORTS

val BLOCKS = listOf("timed", "untimed", "tasks", "done")      // 5.8: "done" = Gedaan, standaard onderaan
/** 4.3: pastelkleuren voor mappen (hex, zonder #). */
/** 5.6: 19 tinten in regenboogvolgorde (vier nieuwe: EBD8C8, DCEBC5, C6E5DA, DCD8E6). Bestaande keuzes blijven geldig. */
/** 5.11 (gelijk aan web, 20 dec): frissere tinten. De oude tinten ([OLD_PASTELS]) blijven geldig en worden frisser getoond ([FRESH]). */
val PASTELS = listOf("FFCBC0", "FFD9B8", "ECDDCF", "F8E6BC", "FFF0A8", "DCEBC4", "E4F7A8", "D6F2BC", "C6F2D5", "B9EDDC",
                     "BDF2EA", "C4E4FF", "C9D4FF", "D9CEFF", "DAD6EE", "E6D3FF", "FAD2F0", "FFD3DF", "E6E3DE")
val OLD_PASTELS = listOf("F6D6DC", "F8D0C8", "FADCC6", "F3E3C3", "F7EBB5", "E6F0B8", "E3E7CC", "D3ECD9", "C9ECE6", "CFE4F4", "CDD6F4", "D8D2F4",
                         "E0D6F2", "F2D9EC", "E4E1DC", "EBD8C8", "DCEBC5", "C6E5DA", "DCD8E6")
/** Oude tint naar zijn frissere opvolger (alleen bij het tonen; de opgeslagen kleur blijft gelijk). */
val FRESH = mapOf("F6D6DC" to "FFD3DF", "F8D0C8" to "FFCBC0", "FADCC6" to "FFD9B8", "F3E3C3" to "F8E6BC", "F7EBB5" to "FFF0A8", "E6F0B8" to "E4F7A8",
    "E3E7CC" to "DCEBC4", "D3ECD9" to "C6F2D5", "C9ECE6" to "BDF2EA", "CFE4F4" to "C4E4FF", "CDD6F4" to "C9D4FF", "D8D2F4" to "D9CEFF", "E0D6F2" to "E6D3FF",
    "F2D9EC" to "FAD2F0", "E4E1DC" to "E6E3DE", "EBD8C8" to "ECDDCF", "DCEBC5" to "D6F2BC", "C6E5DA" to "B9EDDC", "DCD8E6" to "DAD6EE")
fun freshHex(hex: String): String { val k = hex.removePrefix("#").uppercase(); return FRESH[k] ?: k }
fun validPastel(hex: String?): Boolean = hex != null && (hex in PASTELS || hex in OLD_PASTELS)
const val TASK_MAX = 100
/** 5.10: zo veel dagen bewaart Dag de volgorde in Gedaan en de overslagen en eenmalige planningen van habits. */
const val DONE_ORDER_DAYS = 62
/** Sleutel in de volgorde van Gedaan: een habit-regel ("h:id|tijd"). To-do's zijn "t:id". */
fun doneKeyHabit(habitId: String, time: String?) = "h:$habitId|${time ?: ""}"
fun doneKeyTask(taskId: String) = "t:$taskId"

/**
 * Taak (4.0): eenmalig, alleen in Te doen. Eén record dat van "active" naar "archived" gaat en terug (nooit gekopieerd).
 * [day] = de dag waarop hij actief is; [seq] = archiefvolgorde (hoger = later gearchiveerd = bovenaan).
 * De volgorde van de actieve taken is de volgorde in [Db.tasks].
 */
class Task(val id: String, var text: String, var done: Boolean = false, var status: String = "active", var day: String, var seq: Long = 0,
           /** 5.8: optionele tijd "HH:mm" (eenmalig, geen herinnering); null = zonder tijd. */
           var dueTime: String? = null,
           /** 5.8: dag waarop de taak is afgerond (voor opschonen); null = niet afgerond of van vóór 5.8. */
           var doneOn: String? = null,
           /** Elke afronding als datum (oplopend, uniek); null = afleiden uit done, doneOn en day (oudere taken). */
           completionDays: List<String>? = null,
           /** 5.11 (van web, 19 dec): deadline "yyyy-MM-dd" of null. Nu alleen gelezen en bewaard. */
           var deadline: String? = null) {
    val active get() = status == "active"
    /** 5.10 (gelijk aan web, briefing 13): alle dagen waarop de to-do is afgerond, zoals afvinkingen bij habits. Terugzetten voegt er een toe. */
    var completions: List<String> = completionDays?.distinct()?.sorted() ?: if (done) listOfNotNull((doneOn ?: day).takeIf { it.isNotEmpty() }) else emptyList()
    /** Dag die telt bij opschonen: de afrondingsdag, of (oude taken zonder) de geplande dag. */
    val finishedDay get() = doneOn ?: day
}

/**
 * Map in Inspiratie: alleen om overzicht te houden. Geen koppeling met categorieën,
 * geen invloed op Vandaag, Maand of meldingen. "Ongesorteerd" is de vaste standaardmap: altijd bovenaan, niet te verwijderen.
 */
const val NEW_FOLDER = "folder:new"
class Folder(val id: String, var name: String? = null, var expanded: Boolean = true, val key: String? = null,
             /** 4.3: pastelkleur van de map (hex "RRGGBB", zie [PASTELS]) of null = geen kleur. Kleurt de map en haar habits, ook in Te doen. */
             var color: String? = null,
             /** 5.11 (van web, 19 dec): map gepauzeerd (ook Ongesorteerd). Nu alleen gelezen en bewaard. */
             var paused: Boolean = false) {
    val system get() = id == NEW_FOLDER
    /** Startmappen vertalen mee; een zelf gekozen of hernoemde naam niet. */
    fun name(lang: String) = if (system) trl(lang, "unsorted") else name ?: STD_FOLDERS.firstOrNull { it.key == key }?.name?.of(lang) ?: ""
}
/** Startmappen voor de standaardsuggesties (de groepen uit de oorspronkelijke app). Bewust andere namen dan de categorieën. */
class StdFolder(val key: String, val name: Tr, val habitKeys: List<String>)
private fun keys(prefix: String, from: Int, to: Int) = (from..to).map { "$prefix%02d".format(it) }
val STD_FOLDERS = listOf(
    StdFolder("rest", Tr("rest"), keys("s", 1, 10)), StdFolder("kind", Tr("kindness"), keys("s", 11, 14)),
    StdFolder("home", Tr("home"), keys("s", 15, 17)), StdFolder("food", Tr("food"), keys("s", 18, 20)),
    StdFolder("body", Tr("body"), keys("s", 21, 23)), StdFolder("mind", Tr("mind"), keys("s", 24, 26)),
    StdFolder("fun", Tr("fun"), keys("s", 27, 34)), StdFolder("creative", Tr("creative"), keys("s", 35, 37)),
    StdFolder("workideas", Tr("work_ideas"), keys("w", 1, 6)), StdFolder("holidayideas", Tr("holiday_ideas"), keys("v", 1, 6)))

class Db(
    val categories: MutableList<Category> = mutableListOf(),
    val habits: MutableList<Habit> = mutableListOf(),
    val checks: MutableMap<String, Check> = linkedMapOf(),     // sleutel "datum|habitId"
    val persons: MutableList<Person> = mutableListOf(),
    val settings: Settings = Settings(),
    val folders: MutableList<Folder> = mutableListOf(),         // [0] is altijd "Ongesorteerd"
    val tasks: MutableList<Task> = mutableListOf(),
    /**
     * Tijd op één dag (scheduled time), gezet vanuit Te doen: "datum|habitId|standaardtijd" -> "HH:mm".
     * De standaardtijd van de habit (Inspiratie) verandert nooit; een andere dag gebruikt weer de standaardtijd.
     */
    val dayTimes: MutableMap<String, String> = linkedMapOf(),
    /** 5.6.1: verwijderde habits met afvinkgeschiedenis (nieuwste eerst): zichtbaar in de groep Archief in Maand, te herstellen of definitief te verwijderen. */
    val archive: MutableList<Archived> = mutableListOf(),
) {
    /** 5.10: gegevens van de webversie die Android nog niet gebruikt, als JSON-tekst bewaard en ongewijzigd teruggeschreven (zie [Json.PASS_ROOT] en [Json.PASS_SETTINGS]). */
    var extraRoot: String? = null
    var extraSettings: String? = null
    fun folder(id: String?) = folders.firstOrNull { it.id == id }
    val lang get() = settings.lang
    fun habit(id: String?) = habits.firstOrNull { it.id == id }
    fun category(id: String?) = categories.firstOrNull { it.id == id }
    fun person(id: String?) = persons.firstOrNull { it.id == id }
    fun categoryName(id: String?) = category(id)?.name(lang)

    /* ---------------- standaardinhoud ---------------- */

    companion object {
        fun stdHabitId(key: String) = "std:$key"
        fun stdCategoryId(key: String) = "cat:$key"
        fun stdPersonId(key: String) = "person:$key"

        /** Nieuwe, lege database met standaardcategorieën, -suggesties (inactief) en bekende personen. */
        fun seeded(lang: String = "nl"): Db = Db().apply { settings.lang = lang; addMissingDefaults() }
        /** 5.5: aantal app-openingen waarin de uitleg in Dag nog staat. */
        const val INTRO_ACTS = 2
        /** 5.8: na zoveel dagen zonder export verschijnt de herinnering. */
        const val EXPORT_DAYS = 30
        /**
         * 5.8: eerste dag die bewaard blijft bij "ouder dan een maand": de eerste dag van de vorige kalendermaand.
         * Voorbeeld: 10 december -> 1 november; 1 januari -> 1 december van het jaar ervoor.
         */
        fun keepFrom(today: String): String = LocalDate.parse(today).withDayOfMonth(1).minusMonths(1).toString()
        /** 5.13 (gelijk aan web): de uitleg over slepen staat er alleen bij de eerste opening (daarna in Instellingen). */
        const val INTRO_SHOW = 1
        const val INTRO_OPENS = 5      // 5.5: nieuwe installatie in de taal van het toestel
    }
    fun addMissingDefaults() {
        if (folders.none { it.system }) folders.add(0, Folder(NEW_FOLDER))
        // 5.6: startmappen waarvan de vertaalde naam per ongeluk als eigen naam is bewaard, vertalen weer mee (zelf hernoemde blijven)
        folders.forEach { f -> if (f.name != null && isStdFolderName(f, f.name)) f.name = null }
        habits.forEach { h -> if (h.folderId != null && folder(h.folderId) == null) h.folderId = null }
        for ((key, _) in STD_CATEGORIES) if (categories.none { it.key == key }) categories += Category(stdCategoryId(key), key)
        // 5.6.1: een verwijderde standaardhabit komt niet terug (vroeger wel, met hetzelfde id: dan hingen ook zijn oude afvinkingen er weer aan)
        archive.removeAll { a -> habits.any { it.id == a.habit.id } }
        for (s in STD_HABITS) if (!s.key.startsWith("p.") && s.key !in settings.removedHabits && habits.none { it.key == s.key } && archive.none { it.habit.key == s.key }) habits += Habit(stdHabitId(s.key), key = s.key,
            categoryId = categories.firstOrNull { it.key == s.categoryKey }?.id, source = "standard", inLibrary = !s.key.startsWith("p."), goal = s.hint.of(lang),
            icon = if (settings.iconsSeeded) s.emoji else null)
        if (!settings.goalsFromHints) {          // 3.7: de kleine tekst bij standaardhabits wordt een echt Doel (zichtbaar en te bewerken)
            settings.goalsFromHints = true
            habits.forEach { h -> if (h.goal == null && h.customName == null) h.goal = STD_HABIT_BY_KEY[h.key]?.hint?.of(lang) }
        }
        // 12-2026: een Doel dat nog letterlijk een oude standaardtekst is (vaak een moment), wordt het nieuwe doel; ook na import van de web-app.
        // Niet bij een kopie van een persoonshabit in Habits: wat de gebruiker heeft overgenomen, wordt nooit overschreven.
        fun newGoal(h: Habit) {
            val k = h.key ?: return
            if (h.customName != null || (h.inLibrary && k.startsWith("p."))) return
            val old = OLD_GOALS[k] ?: return
            if (h.goal != null && h.goal in old) h.goal = STD_HABIT_BY_KEY[k]?.hint?.of(lang) ?: h.goal
        }
        habits.forEach { newGoal(it) }; archive.forEach { newGoal(it.habit) }
        if (!settings.todayZones) {              // 3.8: zonder tijdstip boven of onder het kader, zoals ze eerder ongeveer stonden
            settings.todayZones = true; var timedSeen = false
            habits.forEach { h -> if (h.active) { if (h.times.isNotEmpty()) timedSeen = true else h.below = timedSeen } }
        }
        if (!settings.startDates) {              // 3.7: bestaande actieve habits beginnen op de eerste dag dat er iets is afgevinkt
            settings.startDates = true
            val first = checks.values.minOfOrNull { it.date }
            habits.forEach { h -> if (h.active && h.startDate == null) h.startDate = first }
        }
        if (!settings.blocksSeeded) {            // 4.0: één blok zonder tijd; staat waar de meeste habits zonder tijd stonden
            settings.blocksSeeded = true
            val loose = habits.filter { it.active && it.times.isEmpty() }
            if (loose.isNotEmpty() && loose.count { !it.below } >= loose.count { it.below }) setBlocks(listOf("untimed", "timed", "tasks"))
        }
        settings.blocks.retainAll(BLOCKS); BLOCKS.forEach { if (it !in settings.blocks) settings.blocks += it }
        settings.blocks.distinct().let { if (it.size != settings.blocks.size) { settings.blocks.clear(); settings.blocks.addAll(it) } }
        if (!settings.personCopies) splitPersonHabits()      // 4.9: eenmalig: habits van personen worden zelfstandige kopieën
        // 4.9: de habits van een bekend persoon horen alleen bij die persoon (niet in Habits), met aanbevolen dagen en tijden
        // 5.4: een verwijderde standaardpersoon blijft weg (tot "Herstel standaardinhoud")
        for (sp in STD_PEOPLE) if (persons.none { it.key == sp.key } && sp.key !in settings.removedPeople) addStdPerson(sp)
        if (!settings.people1226) migratePeople1226()
        if (!settings.famousDays1412) migrateFamousDays()
        if (!settings.foldersSeeded) {          // eenmalig: standaardsuggesties ingeklapt in startmappen, eigen habits blijven erbuiten
            settings.foldersSeeded = true
            for (sf in STD_FOLDERS) if (folders.none { it.key == sf.key }) {
                val f = Folder("folder:${sf.key}", expanded = false, key = sf.key); folders += f
                habits.filter { it.key in sf.habitKeys && it.folderId == null && it.customName == null }.forEach { it.folderId = f.id }
            }
        }
        if (!settings.iconsSeeded) {            // 5.4: eenmalig: elke standaardhabit krijgt zijn eigen, passende icoon (ook bij personen en kopieën)
            settings.iconsSeeded = true
            habits.forEach { h -> if (h.icon == null) STD_HABIT_BY_KEY[h.key]?.let { h.icon = it.emoji } }
        }
        if (!settings.pickedSeeded) seedPickedFrom()
        if (!settings.migrated55) {             // 5.5: eenmalig: vaste koppelingen tussen habits bij personen en Habits; oude standaardiconen bijwerken
            settings.migrated55 = true
            HabitLinks.migrate(this)
            migrateIcons55()
        }
        // 3.4: geen losse lijst meer. Alles wat nog in geen map staat (ook oude "Overige habits") gaat naar "Ongesorteerd", die altijd bovenaan staat.
        habits.forEach { if (it.folderId == null) it.folderId = NEW_FOLDER }
        folders.firstOrNull { it.system }?.let { if (folders.indexOf(it) != 0) { folders.remove(it); folders.add(0, it) } }
    }

    /** Standaardhabit (nieuw record) voor een bekend persoon: met icoon, Doel en de aanbevolen dagen en tijden. */
    private fun newStdPersonHabit(k: String, personKey: String): Habit? = STD_HABIT_BY_KEY[k]?.let { s ->
        Habit(if (habit(stdHabitId(k)) == null) stdHabitId(k) else newId(), key = k, categoryId = categories.firstOrNull { it.key == s.categoryKey }?.id,
            source = "standard", inLibrary = false, goal = s.hint.of(lang), folderId = NEW_FOLDER, icon = s.emoji).also { recommend(it, personKey); habits += it }
    }
    private fun addStdPerson(sp: StdPerson): Person {
        val ids = sp.habitKeys.mapNotNull { k ->
            habits.firstOrNull { it.key == k && !it.inLibrary && persons.none { p -> it.id in p.habitIds } }?.id ?: newStdPersonHabit(k, sp.key)?.id
        }
        val pid = if (person(stdPersonId(sp.key)) == null) stdPersonId(sp.key) else newId("p")
        return Person(pid, key = sp.key, habitIds = ids.toMutableList()).also { persons += it }
    }
    /**
     * 5.4: Herstel standaardinhoud. De bekende personen en hun standaardhabits komen terug zoals bij de oplevering (naam, rol, icoon,
     * Doel, categorie, dagen en tijden), ook als je ze had verwijderd. Eigen personen, eigen habits (ook die je bij een bekend persoon
     * hebt toegevoegd), Habits, planning, afvinkingen, categorieën, mappen en instellingen blijven zoals ze zijn.
     * Geeft het aantal herstelde personen terug.
     */
    fun restoreDefaults(): Int {
        settings.removedPeople.clear()
        for (sp in STD_PEOPLE) {
            val p = persons.firstOrNull { it.key == sp.key } ?: addStdPerson(sp)
            p.customName = null; p.customAbout = null; p.customLines = null; p.customEmoji = null; p.iconFirst = false     // 5.13: ook de avatar weer
            sp.habitKeys.forEachIndexed { i, k ->
                val s = STD_HABIT_BY_KEY[k] ?: return@forEachIndexed
                val h = p.habitIds.mapNotNull { habit(it) }.firstOrNull { it.key == k }
                if (h == null) newStdPersonHabit(k, sp.key)?.let { p.habitIds.add(i.coerceAtMost(p.habitIds.size), it.id) }
                else {
                    h.customName = null; h.goal = s.hint.of(lang); h.icon = s.emoji; h.categoryId = categories.firstOrNull { it.key == s.categoryKey }?.id
                    h.times = emptyList(); h.days = NO_DAYS; recommend(h, sp.key)      // 12-2026: zonder aanbeveling geen dagen
                }
            }
            // 5.13 (gelijk aan web): helemaal terug; habits die je zelf bij een bekend persoon zette, gaan weg (een kopie in Habits blijft)
            val std = sp.habitKeys.mapNotNull { k -> p.habitIds.firstOrNull { habit(it)?.key == k } }
            val rest = p.habitIds.filter { it !in std }
            habits.removeAll { it.id in rest && !it.inLibrary && persons.none { o -> o !== p && it.id in o.habitIds } }
            p.habitIds.clear(); p.habitIds.addAll(std)
        }
        return STD_PEOPLE.size
    }
    /**
     * 12-2026, eenmalig ([Settings.people1226]; herhaalbaar zonder schade): de bekende personen krijgen de gecorrigeerde inspiratiebibliotheek.
     * - Een habit in Habits (ook een kopie van een persoonshabit) wordt nooit aangepast. Is de standaardnaam van zo'n kopie veranderd,
     *   dan houdt hij zijn oude naam (als eigen naam, in de huidige taal).
     * - Een persoonshabit krijgt de nieuwe dagen en tijden alleen als hij geen eigen naam heeft en nog de oude standaardplanning had
     *   (of nog helemaal ongepland was: geen tijd, elke dag). Het Doel gaat via [OLD_GOALS] (alleen als het nog een oude standaardtekst is).
     * - Alleen habits die in 12-2026 nieuw zijn komen erbij; een standaardhabit die de gebruiker bij een persoon had weggehaald, komt niet terug.
     * - De standaardhabits komen in de nieuwe volgorde bovenaan; eigen habits van de gebruiker eronder, in hun eigen volgorde.
     * - Darwins middagrust was de gedeelde standaardhabit s06 ("Doe een powernap"); een niet-aangepaste kopie bij Darwin wordt p.darwin.3.
     */
    private fun migratePeople1226() {
        settings.people1226 = true
        val o = OLD_PEOPLE_1226
        fun isOldPlan(h: Habit, r: Pair<List<String>, Set<Int>>?) =
            (h.times.isEmpty() && h.days == ALL_DAYS) || (r != null && h.times == normTimes(r.first) && h.days == r.second)
        fun freeze(h: Habit) {
            val k = h.key
            if (!h.inLibrary || h.customName != null || k == null || k !in o.names) return
            val was = o.names.getValue(k).getOrNull(OLD_NAME_LANGS.indexOf(lang).coerceAtLeast(0))
            if (was != null && was != h.name(lang)) h.customName = was
        }
        habits.forEach { freeze(it) }; archive.forEach { freeze(it.habit) }
        for (sp in STD_PEOPLE) for (p in persons.filter { it.key == sp.key }) {
            val oldKeys = o.keys[sp.key] ?: emptyList()
            fun mine() = p.habitIds.mapNotNull { habit(it) }.filter { !it.inLibrary }
            fun slot(h: Habit) = if (sp.key == "darwin" && h.key == "s06") "p.darwin.3" else h.key
            if (sp.key == "darwin" && mine().none { it.key == "p.darwin.3" }) {
                val nap = mine().firstOrNull { it.key == "s06" }; val s06 = STD_HABIT_BY_KEY["s06"]; val d3 = STD_HABIT_BY_KEY["p.darwin.3"]
                if (nap != null && s06 != null && d3 != null && nap.customName == null && isOldPlan(nap, o.rec["s06@darwin"])) {
                    val stdGoal = nap.goal == null || nap.goal in (OLD_GOALS["s06"] ?: emptyList()) || nap.goal in s06.hint.all()
                    nap.key = d3.key
                    if (stdGoal) nap.goal = d3.hint.of(lang)
                    if (nap.icon == s06.emoji) nap.icon = d3.emoji
                    val r = PERSON_REC.getValue(d3.key); nap.times = normTimes(r.first); nap.days = r.second
                    nap.categoryId = categories.firstOrNull { it.key == d3.categoryKey }?.id ?: nap.categoryId
                }
            }
            for (h in mine()) {
                val k = h.key
                if (k == null || h.customName != null || k !in sp.habitKeys) continue
                val r = PERSON_REC[k]
                if (r != null && isOldPlan(h, o.rec[k])) { h.times = normTimes(r.first); h.days = r.second }
                val oi = o.icons[k]; if (oi != null && h.icon == oi) h.icon = STD_HABIT_BY_KEY[k]?.emoji ?: h.icon
            }
            val present = mine().map { slot(it) }.toSet()
            fun wasThere(k: String) = k in oldKeys || (k == "p.darwin.3" && "s06" in oldKeys)
            for (k in sp.habitKeys) if (k !in present && !wasThere(k)) newStdPersonHabit(k, sp.key)?.let { p.habitIds += it.id }
            val ordered = mutableListOf<String>()
            for (k in sp.habitKeys) {
                val id = p.habitIds.firstOrNull { x -> x !in ordered && habit(x)?.let { h -> !h.inLibrary && slot(h) == k } == true }
                if (id != null) ordered += id
            }
            val rest = p.habitIds.filter { it !in ordered }
            p.habitIds.clear(); p.habitIds.addAll(ordered + rest)
        }
    }
    /**
     * 5.10, eenmalig: persoonshabits van een bekend persoon die nog precies de planning van 12-2026 hebben (zelfde tijden en dagen),
     * krijgen de dagen uit famous-days.json. Wat de gebruiker zelf heeft aangepast, blijft staan.
     */
    private fun migrateFamousDays() {
        settings.famousDays1412 = true
        for (p in persons) {
            if (p.key == null || p.key !in STD_PERSON_BY_KEY) continue
            for (id in p.habitIds) {
                val h = habit(id) ?: continue
                val k = h.key ?: continue
                if (h.inLibrary) continue
                val old = PERSON_REC_1226[k] ?: continue
                val f = famousDays(k) ?: continue
                if (h.times == normTimes(old.first) && h.days == old.second) h.days = f.days.toSet()
            }
        }
    }
    /** 5.10: staan bij deze persoonshabit nog de ingeschatte dagen (zekerheid likely of estimate)? Na zelf aanpassen niet meer; in Habits ook niet. */
    fun isEstimatedDays(h: Habit): Boolean {
        if (h.inLibrary) return false
        val f = famousDays(h.key) ?: return false
        return f.certainty != "documented" && h.days == f.days.toSet()
    }
    /**
     * 5.4, eenmalig: vóór 5.4 werd niet bewaard uit welke habit in Habits een habit bij een persoon was gekozen.
     * Een habit bij een persoon die nog nergens aan gekoppeld is, krijgt als bron de habit in Habits met dezelfde naam én dezelfde categorie
     * én hetzelfde Doel (zo was hij bij het kiezen gekopieerd), maar alleen als er precies één zo'n habit is die zelf niet van een persoon komt.
     */
    /** 5.5: standaardhabits waarvan het icoon nog het oude 5.4-icoon is, krijgen hun nieuwe, unieke icoon. Zelf gekozen iconen blijven staan. */
    private fun migrateIcons55() {
        habits.forEach { h -> val s = STD_HABIT_BY_KEY[h.key] ?: return@forEach; if (h.icon != null && h.icon == OLD_ICONS_54[h.key]) h.icon = s.emoji }
    }
    private fun seedPickedFrom() {
        settings.pickedSeeded = true
        for (p in persons) for (id in p.habitIds) {
            val h = habit(id) ?: continue
            // alleen habits die uit Habits zijn gekozen (bron "person:…"); de standaardhabits van bekende personen niet
            if (h.inLibrary || !h.source.startsWith("person:") || h.pickedFrom != null || h.libraryHabitId != null || habits.any { it.inLibrary && it.origin == h.id }) continue
            val same = library().filter { it.origin == null && it.name(lang).trim().equals(h.name(lang).trim(), ignoreCase = true) && it.categoryId == h.categoryId && it.goal == h.goal }
            if (same.size == 1) h.libraryHabitId = same[0].id          // 5.5: direct als koppeling (een eenduidige match); anders niet koppelen
        }
    }

    /* ---------------- Vandaag ---------------- */

    /** Afgevinkt op deze dag en dit tijdstip (zonder tijdstip: het eerste tijdstip van de habit, of geen). */
    fun isChecked(habitId: String, date: String, time: String? = habit(habitId)?.time): Boolean {
        val p = overridePerson(date)
        if (p != null && habitId in p.habitIds) return overrideKey(habitId, time) in (dayOverride!!.done[p.id] ?: emptyList<String>())      // 5.10: Leef vandaag als: tijdelijk vinkje
        return checks.containsKey(checkKey(date, habitId, time))
    }
    /** De echte afvinking (nooit het tijdelijke vinkje van Leef vandaag als); voor meldingen en Planner. */
    fun hasCheck(habitId: String, date: String, time: String? = habit(habitId)?.time) = checks.containsKey(checkKey(date, habitId, time))

    /* ---------------- 5.10: Leef vandaag als ---------------- */

    /** De persoon die op [date] wordt uitgeprobeerd (met minstens één habit), of null. Alleen op de dag waarop hij is gekozen. */
    fun overridePerson(date: String): Person? {
        val o = dayOverride ?: return null
        if (o.personId == null || o.date != date) return null
        return person(o.personId)?.takeIf { personHabits(it).isNotEmpty() }
    }
    /** De persoon voor de wisselknop in Dag (bestaat nog en heeft habits), of null. Blijft bewaard ook als je Leef vandaag als uitzet. */
    fun lastPerson(): Person? = person(lastPersonId)?.takeIf { personHabits(it).isNotEmpty() }
    fun personHabits(p: Person): List<Habit> = p.habitIds.mapNotNull { habit(it) }
    /** Vinkje-sleutel: de habit-id; bij meer tijdstippen per tijdstip ("id@07:00"). */
    private fun overrideKey(habitId: String, time: String?): String {
        val h = habit(habitId); return if (h != null && h.times.size > 1 && time != null) "$habitId@$time" else habitId
    }
    /** Probeer [personId] vandaag. Geeft de vorige stand terug (voor Ongedaan maken). */
    fun startOverride(personId: String, today: String): DayOverride? {
        val prev = copyOverride(); val o = dayOverride; lastPersonId = personId
        dayOverride = if (o != null && o.date == today) DayOverride(today, personId, o.done) else DayOverride(today, personId, linkedMapOf())
        return prev
    }
    /** Terug naar het eigen schema; de tijdelijke vinkjes van vandaag blijven bewaard. */
    fun endOverride(clearLast: Boolean = false): DayOverride? {
        val prev = copyOverride(); dayOverride?.personId = null
        if (clearLast) lastPersonId = null                    // 5.11: uitgezet bij de persoon = ook de wisselknop in Dag weg; "Mezelf" in Dag houdt hem
        return prev
    }
    fun restoreOverride(prev: DayOverride?) { dayOverride = prev?.let { DayOverride(it.date, it.personId, it.done.mapValuesTo(linkedMapOf()) { e -> e.value.toMutableList() }) } }
    private fun copyOverride(): DayOverride? = dayOverride?.let { DayOverride(it.date, it.personId, it.done.mapValuesTo(linkedMapOf()) { e -> e.value.toMutableList() }) }
    /** Na middernacht of als de persoon weg is: stil wissen. Geeft true als er iets veranderde. */
    fun expireOverride(today: String): Boolean {
        val o = dayOverride
        if (o == null) { val lp = lastPerson() ?: return false; dayOverride = DayOverride(today, lp.id, linkedMapOf()); return true }
        if (o.personId != null && person(o.personId) == null) { dayOverride = null; return true }
        // 22 dec (gelijk aan web, 19 dec, wens van Techpainter): Leef als blijft aan zolang de schakelaar bij de persoon aan staat: elke nieuwe
        // dag begint weer als die persoon (met lege vinkjes), ook als je gisteren via Mezelf even je eigen dag bekeek. Zo zijn ook de
        // achtergronden van die persoon er meteen bij het opstarten.
        if (o.date != today) { val lp = lastPerson(); dayOverride = lp?.let { DayOverride(today, it.id, linkedMapOf()) }; return true }
        return false
    }
    var dayOverride: DayOverride? = null
    var lastPersonId: String? = null
    /**
     * Regels van Te doen (één per tijdstip) in twee habitblokken: met tijd (altijd op tijd) en zonder tijd (eigen volgorde).
     * Welk blok bovenaan staat, bepaalt [Settings.blocks].
     */
    class TodayParts(val untimed: List<Slot>, val timed: List<Slot>) { val all get() = untimed + timed }
    fun todayParts(date: String, filter: Any = ALL): TodayParts {
        // 5.10: Leef vandaag als: alle habits van de persoon, ongeacht weekdag; zonder tijd = ongepland
        overridePerson(date)?.let { op ->
            val slots = personHabits(op).filter { catPass(filter, it.categoryId) }.flatMap { h -> h.times.ifEmpty { listOf(null) }.map { Slot(h, it) } }
            return TodayParts(slots.filter { it.time == null }, slots.filter { it.time != null }.sortedBy { it.time })
        }
        val base = planned(date, filter).flatMap { h ->
            val scheduled = scheduledOn(h, date)
            val ts = if (scheduled) h.times.ifEmpty { listOf(null) }
                     else checks.values.filter { it.habitId == h.id && it.date == date }.map { it.time }.distinct().sortedBy { it ?: "" }
            ts.map { Slot(h, it) }
        }.filter { !nightCarry(it.time, dayTime(date, it.habit.id, it.time)) }      // 5.6: na middernacht verschoven = morgen
        // 5.6: regels van gisteren die na middernacht zijn verschoven, staan vandaag (afvinken telt voor gisteren)
        val prev = addDaysKey(date, -1)
        val carried = planned(prev, filter).flatMap { h -> h.times.map { Slot(h, it, prev) } }
            .filter { h0 -> scheduledOn(h0.habit, prev) && nightCarry(h0.time, dayTime(prev, h0.habit.id, h0.time)) }
        return TodayParts(base.filter { it.time == null }, (base.filter { it.time != null } + carried).sortedBy { dayTime(it.dateOn(date), it.habit.id, it.time) })
    }
    fun todaySlots(date: String, filter: Any = ALL): List<Slot> = todayParts(date, filter).all
    /** Geplande habits op deze dag in de eigen volgorde. */
    private fun planned(date: String, filter: Any): List<Habit> =
        habits.filter { catPass(filter, it.categoryId) && folderPass(filter, it.folderId) && !isPausedHabit(it) && (scheduledOn(it, date) || hasCheckOn(it.id, date)) }
    /** Vaste weekplanning: actief, met die weekdag, en op of na de startdag. */
    fun weeklyOn(h: Habit, date: String) = h.active && weekday(date) in h.days && (h.startDate == null || date >= h.startDate!!)
    /** Lijst van een dag: vaste weekdag of eenmalig (plus), behalve als die dag is overgeslagen (min). */
    fun scheduledOn(h: Habit, date: String): Boolean = date !in h.skipDates && (date in h.onceDates || weeklyOn(h, date))
    /** Zo lang (in dagen) blijven overslagen en eenmalige planningen bewaard; ook de bewaartijd van de volgorde in Gedaan. */
    private fun pruneDates(xs: List<String>, date: String) = xs.filter { it >= addDaysKey(date, -DONE_ORDER_DAYS.toLong()) }
    /** Vorige stand van [setInToday], voor Ongedaan maken. */
    class TodayState(val once: List<String>, val skip: List<String>)
    /**
     * Plus: [id] vandaag in de lijst. Een overslag van vandaag gaat weg; anders een eenmalige planning. Weekdagen en tijden blijven.
     * Min: [id] vandaag uit de lijst. Een eenmalige planning gaat weg; anders een overslag. Geeft de vorige stand terug (voor Ongedaan).
     */
    fun setInToday(id: String, on: Boolean, date: String): TodayState? {
        val h = habit(id) ?: return null
        val before = TodayState(h.onceDates.toList(), h.skipDates.toList())
        if (on) {
            h.skipDates = h.skipDates.filter { it != date }
            if (!weeklyOn(h, date) && date !in h.onceDates) h.onceDates = pruneDates(h.onceDates + date, date).sorted()
            h.inLibrary = true
        } else {
            h.onceDates = h.onceDates.filter { it != date }
            if (weeklyOn(h, date) && date !in h.skipDates) h.skipDates = pruneDates(h.skipDates + date, date).sorted()
        }
        return before
    }
    /** Ongedaan van [setInToday]. */
    /** 5.13 (gelijk aan web): momentopname van de planning van een habit, voor Ongedaan. */
    class SchedSnap(val active: Boolean, val days: Set<Int>, val start: String?, val once: List<String>, val skip: List<String>)
    fun schedSnap(id: String): SchedSnap? = habit(id)?.let { SchedSnap(it.active, it.days.toSet(), it.startDate, it.onceDates.toList(), it.skipDates.toList()) }
    fun schedRestore(id: String, s: SchedSnap) { habit(id)?.let { it.active = s.active; it.days = s.days; it.startDate = s.start; it.onceDates = s.once; it.skipDates = s.skip } }
    fun restoreToday(id: String, before: TodayState) { habit(id)?.let { it.onceDates = before.once.toList(); it.skipDates = before.skip.toList() } }

    /* ---------------- 5.12 (gelijk aan web, versie 25-27): dagknoppen en Once op de habitkaart ---------------- */

    /** Schema aan: actief met minstens één dag. */
    fun schedOn(h: Habit) = h.active && h.days.isNotEmpty()
    /** Eenmalig toegevoegd op [date] (en die dag is geen vaste dag). */
    fun onceAdded(h: Habit, date: String) = date in h.onceDates && !weeklyOn(h, date)
    /** In de agenda: schema aan of eenmalig toegevoegd (groene rand). */
    fun inAgenda(h: Habit, date: String) = schedOn(h) || onceAdded(h, date)
    /** Dagen zoals de dagknoppen ze tonen: bij een habit die ooit gepland was (ook uit = onthouden dagen). */
    fun formDays(h: Habit): Set<Int> = if (h.active || h.startDate != null) h.days else emptySet()
    /** Schema aan of uit, met [days] (leeg = dagen houden). Aan zonder dagen = elke dag. */
    fun setSchedule(id: String, on: Boolean, days: Set<Int>, from: String) {
        val h = habit(id) ?: return
        if (days.isNotEmpty()) h.days = days.toSet()
        if (on) {
            if (h.days.isEmpty()) h.days = ALL_DAYS
            if (!h.active) { h.startDate = h.startDate?.takeIf { it <= from } ?: from; h.active = true }
            h.inLibrary = true
        } else h.active = false
    }
    /**
     * Dagknop: een gekozen dag eraf, een andere erbij. Eén of meer dagen = meteen actief; geen dagen = niet actief.
     * Staat de schakelaar uit met onthouden dagen, dan verandert een tik alleen die dagen.
     */
    fun toggleDay(id: String, day: Int, date: String) {
        val h = habit(id) ?: return
        val before = formDays(h)
        val days = before.toMutableSet().apply { if (!remove(day)) add(day) }
        if (days.isEmpty()) { h.days = days; h.active = false; if (h.startDate == null) h.startDate = date; return }
        if (!schedOn(h) && before.isNotEmpty()) { h.days = days; if (h.startDate == null) h.startDate = date; return }
        setSchedule(id, true, days, date)
        if (weekday(date) in days) h.skipDates = h.skipDates.filter { it != date }
    }
    /** Once: vandaag eenmalig in Dag (of weer weg). */
    fun setOnce(id: String, on: Boolean, date: String) { setInToday(id, on, date) }
    /** Geldt tijd [t] op weekdag [wd]? Zonder eigen dagen per tijd: ja. */
    fun timeOnDay(h: Habit, t: String, wd: Int): Boolean { val d = h.timeDays[t]; return d.isNullOrEmpty() || wd in d }
    /** De tijden die op [date] gelden. */
    fun timesOn(h: Habit, date: String): List<String> { val wd = weekday(date); return h.times.filter { timeOnDay(h, it, wd) } }

    /* ---------------- 5.10 (briefing 7): categorie pauzeren ---------------- */

    /** Staat deze categorie op pauze? Habits zonder categorie vallen nooit onder een pauze. */
    fun isCategoryPaused(id: String?) = id != null && id in settings.pausedCategories
    /** 5.12 (gelijk aan web): pauzeren gaat per map, ook Ongesorteerd (alle habits zonder map). Categorieën doen niet meer mee. */
    fun isPausedHabit(h: Habit) = h.inLibrary && folder(h.folderId ?: NEW_FOLDER)?.paused == true
    fun setFolderPaused(id: String, on: Boolean) { folder(id)?.paused = on }
    /** Habits-filter: "" = alles, "active" = ingepland en niet gepauzeerd, "paused" = in een gepauzeerde categorie. */
    fun statusPass(h: Habit, s: String): Boolean = when (s) { "paused" -> isPausedHabit(h); "active" -> h.active && !isPausedHabit(h); else -> true }
    fun setCategoryPaused(id: String, on: Boolean) {
        if (category(id) == null) return
        if (on) settings.pausedCategories += id else settings.pausedCategories -= id
    }
    /** Regel bovenaan Dag: de gepauzeerde categorieën die vandaag iets verbergen en hoeveel habits er verborgen zijn (ook al afgevinkte). */
    class PausedToday(val names: List<String>, val hidden: Int)
    fun pausedToday(date: String): PausedToday? {
        if (folders.none { it.paused }) return null
        val ids = LinkedHashSet<String>(); var hidden = 0
        for (h in habits) {
            if (!isPausedHabit(h)) continue
            if (!(scheduledOn(h, date) || hasCheckOn(h.id, date))) continue
            hidden++; ids += h.folderId ?: NEW_FOLDER
        }
        if (hidden == 0) return null
        return PausedToday(ids.mapNotNull { folder(it)?.name(lang) }, hidden)
    }
    /** Ook een habit die nu niet (meer) gepland is, blijft zichtbaar op een dag waarop hij is afgevinkt. */
    private fun hasCheckOn(habitId: String, date: String) = checks.values.any { it.habitId == habitId && it.date == date }

    fun weekday(date: String) = LocalDate.parse(date).dayOfWeek.value

    /**
     * Actieve habits op deze dag (weekdag). Zolang je in Vandaag nog niets hebt versleept: op tijdstip,
     * zonder tijdstip daaronder. Daarna: de eigen volgorde (prioriteit), dezelfde als in Inspiratie.
     */
    fun todayHabits(date: String, filter: Any = ALL): List<Habit> = todaySlots(date, filter).map { it.habit }.distinctBy { it.id }
    /**
     * Slepen in Te doen (alleen zonder tijdstip): binnen het blok zonder tijd, vóór [beforeId] of na [afterId].
     * De plek geldt voor alle dagen. Verandert verder niets aan de habit.
     */
    fun placeToday(id: String, beforeId: String?, afterId: String?) {
        val h = habit(id) ?: return
        val at = habits.indexOf(h); habits.removeAt(at)
        val i = when {
            beforeId != null && habit(beforeId) != null -> habits.indexOfFirst { it.id == beforeId }
            afterId != null && habit(afterId) != null -> habits.indexOfFirst { it.id == afterId } + 1
            else -> at.coerceAtMost(habits.size)
        }
        habits.add(i, h)
    }
    /** Blokvolgorde vastleggen (alleen bekende blokken, elk één keer). */
    fun setBlocks(order: List<String>) {
        val clean = order.filter { it in BLOCKS }.distinct(); settings.blocks.clear(); settings.blocks.addAll(clean + BLOCKS.filter { it !in clean })
    }
    /**
     * Blokken slepen: [visible] = de blokken die nu op het scherm staan, in hun nieuwe volgorde.
     * Blokken die nu niet zichtbaar zijn (bijv. leeg) houden hun plek.
     */
    fun moveBlocks(visible: List<String>) {
        val v = visible.filter { it in BLOCKS }.distinct(); val it = v.iterator()
        setBlocks(settings.blocks.map { b -> if (b in v && it.hasNext()) it.next() else b })
    }

    /* ---------------- Taken (4.0) ---------------- */

    fun activeTasks(): List<Task> = tasks.filter { it.active }
    /**
     * 5.8: de to-do's van één dag, zoals Dag ze toont: eerst die met een tijd (oplopend), daarna die zonder tijd in hun eigen volgorde.
     */
    fun tasksOn(date: String): List<Task> {
        val list = tasks.filter { it.active && it.day == date }
        return list.filter { it.dueTime != null }.sortedBy { it.dueTime } + list.filter { it.dueTime == null }
    }
    fun task(id: String?) = tasks.firstOrNull { it.id == id }
    /** Nette tekst: geen regeleinden of stuurtekens, enkele spaties, getrimd. */
    fun cleanTask(text: String): String = text.replace(Regex("[\\p{Cntrl}\\s]+"), " ").trim()
    /** null = goed; anders "empty", "long" of "dup" (5.8: dubbel = dezelfde tekst op dezelfde dag, niet hoofdlettergevoelig). */
    fun taskProblem(text: String, exceptId: String? = null, day: String? = null): String? {
        val t = cleanTask(text)
        val on = day ?: task(exceptId)?.day
        return when {
            t.isEmpty() -> "empty"
            t.length > TASK_MAX -> "long"
            activeTasks().any { it.id != exceptId && (on == null || it.day == on) && it.text.equals(t, ignoreCase = true) } -> "dup"
            else -> null
        }
    }
    /** Nieuwe taak onderaan de actieve lijst van [day] (vandaag of later), met een optionele tijd. */
    fun addTask(text: String, day: String, dueTime: String? = null): Task? {
        if (taskProblem(text, null, day) != null) return null
        return Task(newId("t"), cleanTask(text), day = day, dueTime = dueTime?.takeIf { validHm(it) }).also { tasks += it }
    }
    /** 5.8: tijd zetten of wissen (null). Alleen geldige "HH:mm". */
    fun setTaskTime(id: String, time: String?): Boolean {
        val t = task(id) ?: return false
        if (time != null && !validHm(time)) return false
        t.dueTime = time; return true
    }
    /** 5.8: andere dag plannen (vandaag of later; niet voor gearchiveerde taken). Dubbel op die dag = false. */
    fun setTaskDay(id: String, day: String, today: String): Boolean {
        val t = task(id)?.takeIf { it.active } ?: return false
        if (day < today) return false
        if (activeTasks().any { it.id != id && it.day == day && it.text.equals(t.text, ignoreCase = true) }) return false
        if (t.day != day) { t.day = day; tasks.remove(t); tasks.add(t) }
        return true
    }
    fun editTask(id: String, text: String): Boolean {
        val t = task(id) ?: return false; if (taskProblem(text, id) != null) return false
        t.text = cleanTask(text); return true
    }
    class RemovedTask(val index: Int, val task: Task)
    fun deleteTask(id: String): RemovedTask? { val i = tasks.indexOfFirst { it.id == id }; return if (i < 0) null else RemovedTask(i, tasks.removeAt(i)) }
    fun undoDeleteTask(r: RemovedTask) { if (task(r.task.id) == null) tasks.add(r.index.coerceAtMost(tasks.size), r.task) }
    /** Afvinken of terugdraaien (alleen actieve taken). [today]: de afrondingsdag. Geeft de nieuwe stand terug. */
    fun toggleTask(id: String, today: String = today()): Boolean {
        val t = task(id)?.takeIf { it.active } ?: return false
        t.done = !t.done; t.doneOn = if (t.done) today else null
        // briefing 13: afronden voegt een afronding voor vandaag toe; terugdraaien haalt alleen die van vandaag weg
        t.completions = if (t.done) (if (today in t.completions) t.completions else (t.completions + today).sorted()) else t.completions.filter { it != today }
        noteDone(today, doneKeyTask(t.id), t.done)
        return t.done
    }
    /** Briefing 11/13: to-do's met een afronding op [date]. */
    fun completedOn(date: String): List<Task> = tasks.filter { date in it.completions }
    /** Actieve taak naar plek [to] (5.8: index binnen de taken zonder tijd van dezelfde dag). */
    fun moveTask(id: String, to: Int) {
        val t = task(id)?.takeIf { it.active } ?: return
        val act = activeTasks().filter { it.id != id && it.day == t.day && it.dueTime == null }; tasks.remove(t)
        val target = to.coerceIn(0, act.size)
        val idx = when { act.isEmpty() -> tasks.size; target >= act.size -> tasks.indexOf(act.last()) + 1; else -> tasks.indexOf(act[target]) }
        tasks.add(idx, t)
    }
    /**
     * 5.10 (gelijk aan web, G1): nieuwe dag (rond middernacht): open to-do's van eerdere dagen schuiven door naar [today] en houden hun tijd.
     * Afgevinkte blijven op hun dag (in Gedaan van die dag). Er is geen archief meer; verwijderen doe je zelf. Idempotent.
     */
    fun rollTasks(today: String): Int {
        val old = activeTasks().filter { !it.done && it.day.isNotEmpty() && it.day < today }
        old.forEach { it.day = today }
        return old.size
    }
    /**
     * Briefing 17: terugzetten = de to-do staat weer open in de lijst van [today], zonder tijd. Een afronding van vandaag verdwijnt;
     * eerdere afrondingen blijven ("Terug naar To-do's" in Gedaan).
     */
    fun reopenTask(id: String, today: String = today()): Boolean {
        val t = task(id) ?: return false
        t.completions = t.completions.filter { it != today }
        t.status = "active"; t.done = false; t.doneOn = null; t.day = today; t.dueTime = null; t.seq = 0
        tasks.remove(t); tasks.add(t)
        noteDone(today, doneKeyTask(t.id), false)
        return true
    }

    /* ---------------- 5.8: Gegevensbeheer (opschonen) ---------------- */

    /** Alle afvinkingen van habits wissen (de habits, planning en to-do's blijven). Geeft het aantal. */
    fun clearAllChecks(): Int { val n = checks.size; checks.clear(); return n }
    /** Afvinkingen van vóór de vorige kalendermaand wissen. */
    fun clearChecksBefore(today: String): Int {
        val from = keepFrom(today); val old = checks.filterValues { it.date < from }.keys
        old.forEach { checks.remove(it) }; return old.size
    }
    /** Alle afgeronde to-do's wissen (actief en archief); niet-afgeronde blijven. */
    fun clearDoneTasks(): Int { val n = tasks.size; tasks.removeAll { it.done }; return n - tasks.size }
    /** Afgeronde to-do's met een afrondingsdag van vóór de vorige kalendermaand wissen. */
    fun clearDoneTasksBefore(today: String): Int {
        val from = keepFrom(today); val n = tasks.size
        tasks.removeAll { it.done && it.finishedDay < from }; return n - tasks.size
    }

    /* ---------------- 5.8: export-herinnering ---------------- */

    /** Export gemaakt: datum bewaren (zichtbaar in Instellingen) en de herinnering wegnemen. */
    fun markExported(now: Long) { settings.lastExport = now; settings.exportNag = now }
    /** Herinnering weggetikt: over [EXPORT_DAYS] dagen opnieuw. */
    fun snoozeExport(now: Long) { settings.exportNag = now }
    /** Alleen als er eigen gegevens zijn (afvinkingen of to-do's) en de laatste export (of het wegtikken) > [EXPORT_DAYS] dagen geleden is. */
    fun exportDue(now: Long): Boolean {
        val s = settings
        if (s.exportNag == 0L) return false
        if (checks.isEmpty() && tasks.isEmpty()) return false
        return now - maxOf(s.lastExport, s.exportNag) > EXPORT_DAYS * 86_400_000L
    }

    /** Geplande tijd op [date] voor het tijdstip [time] (standaardtijd) van deze habit: de dagtijd als die er is, anders de standaardtijd. */
    fun dayTime(date: String, habitId: String, time: String?): String? = time?.let { dayTimes[checkKey(date, habitId, it)] ?: it }
    /** Tijd alleen voor deze dag aanpassen (tik op de tijd in Te doen). Terug naar de standaardtijd = de aanpassing vervalt. */
    fun setDayTime(date: String, habitId: String, time: String, newTime: String) {
        if (!validHm(newTime) || habit(habitId) == null) return
        val k = checkKey(date, habitId, time)
        if (newTime == time) dayTimes.remove(k) else dayTimes[k] = newTime
    }

    /** Tijdstip toevoegen vanuit Vandaag (klokje met plus). */
    fun addTime(id: String, time: String) { habit(id)?.let { it.times = normTimes(it.times + time) } }
    fun progress(date: String, filter: Any = ALL): Pair<Int, Int> {
        val l = todaySlots(date, filter); return l.count { isChecked(it.habit.id, it.dateOn(date), it.time) } to l.size
    }
    /** Afvinken of terugdraaien, per tijdstip. Wijzigt nooit de habit zelf. */
    fun toggleCheck(habitId: String, date: String, time: String? = habit(habitId)?.time, real: Boolean = false): Boolean {
        // 5.10: Leef vandaag als: alleen het tijdelijke vinkje (geen check, geen Gedaan-volgorde)
        val op = if (real) null else overridePerson(date)
        if (op != null && habitId in op.habitIds) {
            val o = dayOverride!!; val key = overrideKey(habitId, time); val l = o.done.getOrPut(op.id) { mutableListOf() }
            return if (key in l) { l.remove(key); if (l.isEmpty()) o.done.remove(op.id); false } else { l += key; true }
        }
        val k = checkKey(date, habitId, time)
        if (checks.remove(k) != null) { noteDone(date, doneKeyHabit(habitId, time), false); return false }
        val h = habit(habitId) ?: return false
        checks[k] = Check(habitId, date, h.name(lang), h.categoryId, categoryName(h.categoryId), time)
        noteDone(date, doneKeyHabit(habitId, time), true)
        return true
    }

    /* ---------------- 5.10 (briefing 11): volgorde van Gedaan ---------------- */

    /**
     * Volgorde in Gedaan per dag: datum -> sleutels ([doneKeyHabit] of [doneKeyTask]), bovenaan eerst. Een nieuwe afvinking komt bovenaan
     * (een to-do onderaan); slepen binnen Gedaan verandert de volgorde. Alleen de laatste [DONE_ORDER_DAYS] dagen worden bewaard.
     */
    val doneOrder: MutableMap<String, MutableList<String>> = linkedMapOf()
    /** Afgevinkt ([on]): habit bovenaan, to-do onderaan de volgorde van [date]; uitgevinkt: eruit. */
    fun noteDone(date: String, key: String, on: Boolean) {
        val list = (doneOrder[date] ?: mutableListOf()).filter { it != key }.toMutableList()
        if (on) { if (key.startsWith("t:")) list.add(key) else list.add(0, key) }       // to-do's sluiten onderaan Gedaan aan
        if (list.isNotEmpty()) doneOrder[date] = list else doneOrder.remove(date)
        if (doneOrder.size > DONE_ORDER_DAYS) doneOrder.keys.sorted().take(doneOrder.size - DONE_ORDER_DAYS).forEach { doneOrder.remove(it) }
    }
    /** Plek in de volgorde van [date] (kleiner = hoger); niet bekend = onderaan. */
    fun doneRank(date: String, key: String): Int = doneOrder[date]?.indexOf(key)?.takeIf { it >= 0 } ?: Int.MAX_VALUE
    /** Slepen binnen Gedaan: [keys] is de nieuwe volgorde van één soort (habits of to-do's); de andere soort houdt haar volgorde. */
    fun setDoneOrder(date: String, keys: List<String>) {
        val set = keys.toSet(); val rest = (doneOrder[date] ?: emptyList<String>()).filter { it !in set }
        val list = (keys + rest).distinct().toMutableList()
        if (list.isNotEmpty()) doneOrder[date] = list else doneOrder.remove(date)
    }

    /* ---------------- categorieën (alleen via Instellingen) ---------------- */

    /** Geen dubbele namen, niet hoofdlettergevoelig; ook niet gelijk aan een standaardnaam in een van beide talen. */
    fun nameTaken(name: String, exceptId: String? = null): Boolean {
        val n = name.trim().lowercase()
        return categories.any { c -> c.id != exceptId && I18n.LANGS.keys.any { l -> c.name(l).lowercase() == n } }
    }
    fun addCategory(name: String): Category? {
        val n = name.trim(); if (n.isEmpty() || nameTaken(n)) return null
        return Category(newId("c"), null, n).also { categories += it }
    }
    fun renameCategory(id: String, name: String): Boolean {
        val c = category(id) ?: return false; val n = name.trim()
        if (n.isEmpty() || nameTaken(n, id)) return false
        c.customName = if (c.key != null && STD_CATEGORIES.any { it.first == c.key && n in it.second.all() }) null else n
        return true
    }
    fun categoryUsage(id: String) = habits.count { it.categoryId == id }
    /** Verwijderen: habits naar een andere categorie of alleen de koppeling weg. Momentopnamen blijven ongewijzigd. */
    fun deleteCategory(id: String, moveTo: String?): RemovedCategory? {
        val i = categories.indexOfFirst { it.id == id }; if (i < 0) return null
        settings.pausedCategories -= id
        val users = habits.filter { it.categoryId == id }.map { it.id }
        habits.filter { it.categoryId == id }.forEach { it.categoryId = moveTo?.takeIf { m -> m != id && category(m) != null } }
        return RemovedCategory(i, categories.removeAt(i), users)
    }
    class RemovedCategory(val index: Int, val category: Category, val habitIds: List<String>)
    /** Ongedaan maken: categorie terug op zijn plek, en de habits die hem hadden krijgen hem weer. */
    fun undoDeleteCategory(r: RemovedCategory) {
        categories.add(r.index.coerceAtMost(categories.size), r.category)
        r.habitIds.forEach { habit(it)?.categoryId = r.category.id }
    }

    /* ---------------- habits (alleen via Inspiratie) ---------------- */

    fun createHabit(name: String, time: String?, days: Set<Int>, categoryId: String?, source: String = "own"): Habit {
        val h = Habit(newId(), customName = name.trim(), times = normTimes(listOf(time)), days = days, categoryId = categoryId, active = false, source = source, inLibrary = true,
            folderId = NEW_FOLDER, created = System.currentTimeMillis())                    // elke nieuwe habit komt in "Ongesorteerd"
        habits.add(h); return h                    // een nieuwe habit komt onderaan
    }
    /** Bewerken met alle tijden en het Doel (fase 4). */
    fun editHabit(id: String, name: String, times: List<String>, days: Set<Int>, categoryId: String?, goal: String?) {
        editHabit(id, name, null, days, categoryId)
        habit(id)?.let { it.times = normTimes(times); it.goal = goal?.trim()?.takeIf { g -> g.isNotEmpty() } }
    }
    fun editHabit(id: String, name: String, time: String?, days: Set<Int>, categoryId: String?) {
        val h = habit(id) ?: return; val n = name.trim()
        val std = STD_HABIT_BY_KEY[h.key]
        h.customName = if (std != null && n in std.name.all()) null else n
        // één tijd uit het formulier: vervangt het eerste tijdstip, extra tijdstippen blijven staan
        h.times = normTimes(listOf(time) + h.times.drop(1)).let { if (time == null) h.times.drop(1) else it }
        h.days = days                    // AUD-013: lege set = geen dagen (het formulier eist er minstens één)
        h.categoryId = categoryId?.takeIf { category(it) != null }     // categorie wijzigen verandert niets aan volgorde of map
    }
    /** 5.4: icoon van een habit (één emoji) of null = geen icoon. */
    fun setHabitIcon(id: String, icon: String?) { habit(id)?.icon = icon?.takeIf { it.isNotBlank() } }
    /** Aan/uit in de planning. [from] = de dag van aanzetten: de habit verschijnt in Vandaag vanaf die dag. */
    fun setActive(id: String, on: Boolean, from: String? = null) { habit(id)?.let {
        if (on && !it.active && from != null) it.startDate = from
        it.active = on; if (on) it.inLibrary = true } }
    /** Taal wisselen: een Doel dat nog de standaardtekst is, gaat mee naar de nieuwe taal. */
    fun setLang(newLang: String) {
        val old = lang; if (old == newLang) return
        habits.forEach { h -> STD_HABIT_BY_KEY[h.key]?.hint?.let { hint -> if (h.goal != null && h.goal in hint.all()) h.goal = hint.of(newLang) } }      // 5.5: herkent de standaardtekst in elke taal
        settings.lang = newLang
    }

    /* ---------------- bibliotheek (Inspiratie), sorteren en categoriseren ---------------- */

    fun library() = habits.filter { it.inLibrary }
    /** 4.9: personen in Inspiratie in de gekozen volgorde ([Settings.personSort]). Bekende personen hebben geen aanmaaktijd: onderling op achternaam. */
    fun sortedPersons(list: List<Person> = persons): List<Person> {
        val coll = java.text.Collator.getInstance(I18n.locale(lang)).apply { strength = java.text.Collator.PRIMARY }
        return when (settings.personSort) {
            "az" -> list.sortedWith { a, b -> coll.compare(a.sortKey(lang), b.sortKey(lang)) }        // 5.4: op achternaam
            "za" -> list.sortedWith { a, b -> coll.compare(b.sortKey(lang), a.sortKey(lang)) }
            // 30 dec (Techpainter): bekende personen hebben geen aanmaaktijd; onderling staan ze op achternaam
            "old" -> list.sortedWith(compareBy<Person> { createdFromId(it.id) }.thenComparator { a, b -> coll.compare(a.sortKey(lang), b.sortKey(lang)) })
            "manual" -> list                                                   // 5.2: eigen volgorde (zoals gesleept)
            else -> list.sortedWith(compareByDescending<Person> { createdFromId(it.id) }.thenComparator { a, b -> coll.compare(a.sortKey(lang), b.sortKey(lang)) })
        }
    }
    /** 5.4: sorteren in Maand. "color" = habits met dezelfde mapkleur bij elkaar; de andere keuzes zoals in Habits. Verwijderde habits: achteraan bij Handmatig. */
    fun sortMonth(rows: List<MonthRow>): List<MonthRow> {
        val coll = java.text.Collator.getInstance(I18n.locale(lang)).apply { strength = java.text.Collator.PRIMARY }
        fun created(r: MonthRow) = habit(r.habitId)?.created ?: 0L
        return when (settings.monthSort) {
            "az" -> rows.sortedWith { a, b -> coll.compare(a.name, b.name) }
            "za" -> rows.sortedWith { a, b -> coll.compare(b.name, a.name) }
            "new" -> rows.sortedByDescending { created(it) }
            "old" -> rows.sortedBy { created(it) }
            // 5.5: eigen volgorde van Maand (slepen); wat daar (nog) niet in staat, volgt de volgorde in Habits
            "manual" -> rows.sortedWith(compareBy<MonthRow>({ r -> settings.monthOrder.indexOf(r.habitId).let { if (it < 0) Int.MAX_VALUE else it } },
                { r -> habits.indexOfFirst { it.id == r.habitId }.let { if (it < 0) Int.MAX_VALUE else it } }))
            else -> rows.groupBy { r -> habit(r.habitId)?.let { habitColor(it) } }.values.flatten()
        }
    }
    fun setMonthSort(k: String) { if (k in MONTH_SORTS) settings.monthSort = k }
    /** 5.5: handmatig slepen in Maand: [shown] = de zichtbare volgorde; die komt vooraan in de bewaarde volgorde, de rest blijft erachter staan. */
    fun moveInMonth(shown: List<String>, from: Int, to: Int) {
        if (from !in shown.indices || to !in shown.indices) return
        val order = shown.toMutableList(); order.add(to, order.removeAt(from))
        val rest = settings.monthOrder.filter { it !in order }
        settings.monthOrder.clear(); settings.monthOrder.addAll(order + rest)
    }
    /** 4.9: habits in de gekozen volgorde ([Settings.sort]). Gelijke aanmaaktijd (standaardhabits): de bestaande volgorde blijft. */
    fun sortHabits(list: List<Habit>): List<Habit> {
        val coll = java.text.Collator.getInstance(I18n.locale(lang)).apply { strength = java.text.Collator.PRIMARY }
        return when (settings.sort) {
            "az" -> list.sortedWith { a, b -> coll.compare(a.name(lang), b.name(lang)) }
            "za" -> list.sortedWith { a, b -> coll.compare(b.name(lang), a.name(lang)) }
            "old" -> list.sortedBy { it.created }
            "manual" -> list                                                   // 5.2: eigen volgorde (zoals gesleept)
            else -> list.sortedByDescending { it.created }
        }
    }
    /**
     * Sortering in Habits kiezen. 5.3: de handmatige volgorde is de volgorde van de lijst zelf en wordt los van de gekozen sortering bewaard:
     * een andere sortering verandert alleen wat je ziet, en terug naar "Handmatig" laat de laatst gesleepte volgorde weer zien.
     */
    fun setHabitSort(k: String) { if (k in SORTS) settings.sort = k }
    /** Sortering in Inspiratie kiezen; ook hier blijft de handmatige volgorde (de lijst van personen) altijd bewaard. */
    fun setPersonSort(k: String) { if (k in SORTS) settings.personSort = k }
    /** Habits van één sectie in Inspiratie, in hun eigen (prioriteits)volgorde. null = zonder categorie. */
    fun section(categoryId: String?) = library().filter { it.categoryId == categoryId }
    /** Sorteren: volgorde binnen een deelverzameling (sectie of Vandaag) aanpassen; de rest blijft op zijn plek. */
    fun moveWithin(subset: List<String>, from: Int, to: Int) {
        if (from !in subset.indices || to !in subset.indices || from == to) return
        moveWithin(subset.toMutableList().apply { add(to, removeAt(from)) }, ids = true)
    }
    /** Zet deze habits in deze volgorde op hun eigen plekken in de lijst (de rest blijft staan). */
    private fun moveWithin(order: List<String>, ids: Boolean) {
        val slots = order.map { id -> habits.indexOfFirst { it.id == id } }.filter { it >= 0 }.sorted()
        if (slots.size != order.size) return
        val byId = habits.associateBy { it.id }
        slots.forEachIndexed { k, slot -> habits[slot] = byId[order[k]]!! }
    }
    /** Categoriseren: habit naar een andere categorie (komt onderaan die categorie). */
    fun setHabitCategory(id: String, categoryId: String?) {
        val h = habit(id) ?: return
        if (h.categoryId == categoryId) return
        h.categoryId = categoryId?.takeIf { category(it) != null }
        val last = habits.indexOfLast { it.id != id && it.inLibrary && it.categoryId == h.categoryId }
        if (last >= 0) { habits.remove(h); habits.add(habits.indexOfLast { it.id != id && it.inLibrary && it.categoryId == h.categoryId } + 1, h) }
    }
    fun moveCategory(from: Int, to: Int) { if (from in categories.indices && to in categories.indices) categories.add(to, categories.removeAt(from)) }
    /** Dubbele namen bestaan? (niet hoofdlettergevoelig) */
    fun findByName(name: String, exceptId: String? = null) = habits.firstOrNull { it.id != exceptId && it.name(lang).trim().equals(name.trim(), ignoreCase = true) }
    /**
     * 5.0: bestaat deze naam al bij een ándere habit in dezelfde lijst? Voor een habit in Habits: de andere habits in Habits
     * (niet de habit zelf en niet de habit bij een persoon waar hij vandaan komt). Voor een habit bij een persoon: de andere habits van die persoon.
     */
    fun nameTakenFor(h: Habit, name: String): Boolean {
        fun same(x: Habit) = x.id != h.id && x.name(lang).trim().equals(name.trim(), ignoreCase = true)
        return if (h.inLibrary) library().any { same(it) && it.id != h.origin }
               else persons.filter { h.id in it.habitIds }.any { p -> p.habitIds.mapNotNull { habit(it) }.any { same(it) } }
    }
    /** Groepen habits met dezelfde naam (niet samengevoegd, alleen gemeld). */
    fun duplicateNames(): List<String> = habits.groupBy { it.name(lang).trim().lowercase() }.filter { it.value.size > 1 }.map { it.value.first().name(lang) }

    /* ---------------- mappen (alleen overzicht in Inspiratie) ---------------- */

    fun userFolders() = folders.filter { !it.system }
    /** Habits in een map (null = gewone lijst), met het categoriefilter; volgorde = prioriteit. */
    fun folderHabits(folderId: String?, filter: Any = ALL): List<Habit> {
        val id = folderId ?: NEW_FOLDER                  // geen map = "Ongesorteerd"
        return library().filter { (it.folderId ?: NEW_FOLDER) == id && catPass(filter, it.categoryId) && folderPass(filter, it.folderId) }
    }
    fun folderNameTaken(name: String, exceptId: String? = null): Boolean {
        val n = name.trim().lowercase()
        return n == "nieuw toegevoegd" || n == "newly added" || folders.any { !it.system && it.id != exceptId && I18n.LANGS.keys.any { l -> it.name(l).trim().lowercase() == n } }
    }
    fun addFolder(name: String): Folder? {
        if (name.isBlank() || folderNameTaken(name)) return null
        return Folder(newId("f"), name.trim()).also { folders += it }
    }
    fun renameFolder(id: String, name: String): Boolean {
        val f = folder(id) ?: return false; if (f.system || name.isBlank() || folderNameTaken(name, id)) return false
        // 5.6 (taalfout sinds 5.4): alleen de kleur wijzigen bewaarde de vertaalde naam van een startmap als eigen naam,
        // waardoor hij niet meer meevertaalde. Een startmap met (in welke taal ook) zijn eigen standaardnaam houdt dus de vertaalde naam.
        f.name = if (isStdFolderName(f, name)) null else name.trim(); return true
    }
    /** Is dit de standaardnaam (in een van de talen) van deze startmap? */
    private fun isStdFolderName(f: Folder, name: String?): Boolean {
        val std = STD_FOLDERS.firstOrNull { it.key == f.key } ?: return false
        val n = name?.trim()?.lowercase() ?: return false
        return I18n.LANGS.keys.any { l -> std.name.of(l).trim().lowercase() == n }
    }
    /** Pastelkleur van een map (null = geen). Alleen kleuren uit [PASTELS]; "Ongesorteerd" krijgt geen kleur. */
    /** 31 dec (Techpainter): ook Ongesorteerd krijgt een kleur (alleen de naam ligt vast). */
    fun setFolderColor(id: String, color: String?) {
        val f = folder(id) ?: return
        f.color = color?.uppercase()?.takeIf { validPastel(it) }
    }
    /** Kleur van een habit = kleur van zijn map. */
    fun habitColor(h: Habit): String? = folder(h.folderId)?.color
    /** Map verwijderen: de habits gaan terug naar de gewone lijst. Habits worden nooit verwijderd. */
    fun deleteFolder(id: String) {
        val f = folder(id) ?: return; if (f.system) return
        habits.filter { it.folderId == id }.forEach { it.folderId = NEW_FOLDER }; folders.remove(f)     // habits terug naar "Ongesorteerd"
    }
    /** Mappen herordenen ("Ongesorteerd" blijft bovenaan). Indices binnen userFolders(). */
    fun moveFolder(from: Int, to: Int) {
        val u = userFolders(); if (from !in u.indices || to !in u.indices) return
        val f = u[from]; folders.remove(f); val target = u[to]
        val ti = folders.indexOf(target); folders.add(if (to > from) ti + 1 else ti, f)
    }
    /** Nieuwe habit vanuit Inspiratie: bovenaan in "Ongesorteerd" (nieuwste bovenaan). */
    fun createInInspiration(name: String, time: String?, days: Set<Int>, categoryId: String?): Habit =
        createHabit(name, time, days, categoryId).also { toTopOfUnsorted(it) }
    /* ---------------- 5.10: plakken van meerdere regels (gelijk aan de webversie) ---------------- */

    /**
     * Habits: nieuwe gewoonten bovenaan in "Ongesorteerd" in de volgorde van de tekst (de eerste regel bovenaan en de nieuwste).
     * Een naam die al in Habits staat (hoofdletterongevoelig) wordt geen tweede keer gemaakt, net als bij één habit toevoegen.
     * Zonder dagen: elke dag; zonder tijd: geen vaste tijd. Geeft het record voor Ongedaan maken.
     */
    fun importHabits(items: List<ParsedHabit>): ImportRecord {
        val seen = library().map { it.name(lang).trim().lowercase() }.toMutableSet()
        val keep = items.filter { val k = it.text.trim().lowercase(); if (k == "" || k in seen) false else { seen += k; true } }
        val now = System.currentTimeMillis(); val ids = ArrayList<String>()
        for (i in keep.indices.reversed()) {                                   // achterstevoren naar boven: de eerste eindigt bovenaan
            val it = keep[i]
            val h = createHabit(it.text, it.time, it.days?.toSet() ?: ALL_DAYS, null)
            h.created = now + (keep.size - 1 - i)                              // Nieuwste: de eerste regel is de nieuwste
            // 5.13 (gelijk aan web, 19 dec): met dagen of een tijd staat hij meteen in Dag (alleen een tijd = elke dag); zonder beide alleen in de bibliotheek
            if (!it.days.isNullOrEmpty() || it.time != null) { h.active = true; h.startDate = today() }
            toTopOfUnsorted(h); ids += h.id
        }
        return ImportRecord(habits = ids.reversed())
    }
    /**
     * Inspiratie: nieuwe personen bovenaan in de volgorde van de tekst, bestaande personen (P7) krijgen de gewoonten achteraan.
     * De gewoonten staan alleen bij de persoon (niet in Habits of Dag), precies zoals een habit die je bij een persoon typt.
     */
    fun importPersons(ops: List<ImportOp>): ImportRecord {
        val newPersons = ArrayList<String>(); val newHabits = ArrayList<String>(); var touched = 0
        val now = System.currentTimeMillis(); val fresh = ArrayList<Person>()
        ops.forEachIndexed { i, op ->
            var p = if (op.action == ImportOp.APPEND) persons.firstOrNull { it.name(lang).trim().lowercase() == op.name.trim().lowercase() } else null
            if (p == null) {
                // id met een aflopend tijdstip: bij sorteren op Nieuwste staat de eerste persoon uit de tekst bovenaan
                val id = "p" + (now + ops.size - i).toString(36) + Random.nextInt(0, 1_679_615).toString(36)
                p = Person(id, customName = op.name.trim(), customLines = emptyList()); fresh += p; newPersons += p.id
            }
            val person: Person = p
            val added = op.habits.filter { it.text.trim() != "" && person.habitIds.none { x -> habit(x)?.name(lang)?.trim()?.lowercase() == it.text.trim().lowercase() } }
            for (it in added) {
                val h = createHabit(it.text, it.time, it.days?.toSet() ?: ALL_DAYS, null, "person:${person.id}"); h.inLibrary = false
                person.habitIds += h.id; newHabits += h.id
            }
            if (op.action == ImportOp.APPEND && person !in fresh && added.isNotEmpty()) touched++
        }
        persons.addAll(0, fresh)
        return ImportRecord(newPersons, newHabits, touched)
    }
    /** Draait een import in één keer terug: nieuwe personen weg, toegevoegde gewoonten weg (ook bij bestaande personen). */
    fun undoImport(rec: ImportRecord) {
        val hs = rec.habits.toSet(); val ps = rec.persons.toSet()
        persons.removeAll { it.id in ps }
        persons.forEach { p -> p.habitIds.removeAll { it in hs } }
        habits.removeAll { it.id in hs }
        checks.values.removeAll { it.habitId in hs }                            // heb je er binnen die paar seconden iets mee afgevinkt, dan gaat dat ook weg
    }

    /* ---------------- 4.9: habits van personen en hun zelfstandige kopieën in Habits ---------------- */

    /** Nieuwe, losse habit met dezelfde gegevens (naam, Doel, categorie, dagen en tijden). Gedeeld wordt er niets. */
    private fun cloneHabit(src: Habit, inLibrary: Boolean, source: String) = Habit(newId(), key = src.key, customName = src.customName, times = src.times.toList(), days = src.days.toSet(),
        categoryId = src.categoryId, active = false, source = source, inLibrary = inLibrary, folderId = NEW_FOLDER, goal = src.goal, created = System.currentTimeMillis(), icon = src.icon)
    /** 5.5: nieuwe habit in de bibliotheek als momentopname van een habit bij een persoon (alleen via [HabitLinks.addToLibrary]). */
    internal fun snapshotToLibrary(src: Habit): Habit =
        cloneHabit(src, inLibrary = true, source = "own").also { it.origin = src.id; habits += it; toTopOfUnsorted(it) }
    /** 5.5: eigen kopie van een habit uit de bibliotheek voor een persoon (alleen via [HabitLinks.addToPerson]); de bibliotheek blijft zoals hij is. */
    internal fun copyToPerson(personId: String, src: Habit): Habit =
        cloneHabit(src, inLibrary = false, source = "person:$personId").also { c -> habits += c; person(personId)!!.habitIds += c.id }
    /** Staat er bij deze persoon al een habit met deze naam? */
    fun personHasName(personId: String, name: String) = person(personId)?.habitIds?.any { habit(it)?.name(lang)?.trim().equals(name.trim(), ignoreCase = true) } == true
    /** Aanbevolen dagen en tijden van een bekend persoon (zie [PERSON_REC]). */
    private fun recommend(h: Habit, personKey: String?) {
        val r = PERSON_REC[h.key] ?: PERSON_REC["${h.key}@$personKey"] ?: return
        h.times = normTimes(r.first); h.days = r.second
    }
    /**
     * 4.9, eenmalig: tot en met 4.8 waren de habit bij een persoon en die in Inspiratie hetzelfde object.
     * Nu krijgt de persoon een eigen kopie; de habit in Habits blijft (met planning en afvinkingen) en houdt alleen bij van wie hij komt.
     * Onaangeraakte habits van bekende personen krijgen de aanbevolen dagen en tijden.
     */
    private fun splitPersonHabits() {
        settings.personCopies = true
        for (p in persons) p.habitIds.toList().forEachIndexed { i, id ->
            val h = habit(id) ?: return@forEachIndexed
            if (h.inLibrary) {
                val c = cloneHabit(h, inLibrary = false, source = "person:${p.id}").also { it.created = h.created }
                if (h.times.isEmpty() && h.customName == null && h.days == ALL_DAYS) recommend(c, p.key)
                habits += c; p.habitIds[i] = c.id
                if (h.origin == null) h.origin = c.id
            } else if (h.times.isEmpty() && h.customName == null && h.days == ALL_DAYS) recommend(h, p.key)
        }
        // een habit in Habits is nooit meer aan een persoon gekoppeld (anders koppelt het laden hem opnieuw)
        habits.forEach { if (it.inLibrary && it.source.startsWith("person:")) it.source = "own" }
    }
    /** 5.12 (gelijk aan web): een standaardhabit uit de zoeklijst in Habits; bovenaan Ongesorteerd, niet gepland. Null als hij er al is. */
    fun addStdToLibrary(stdKey: String): Habit? {
        val s = STD_HABIT_BY_KEY[stdKey] ?: return null
        val n = s.name.of(lang)
        if (library().any { it.name(lang).trim().equals(n, ignoreCase = true) }) return null
        val h = Habit(if (habit(stdHabitId(s.key)) == null) stdHabitId(s.key) else newId(), key = s.key, categoryId = categories.firstOrNull { it.key == s.categoryKey }?.id,
            source = "standard", inLibrary = true, goal = s.hint.of(lang), folderId = NEW_FOLDER, icon = s.emoji, active = false, days = emptySet(), created = System.currentTimeMillis())
        habits += h; settings.removedHabits -= s.key; toTopOfUnsorted(h)
        return h
    }
    private fun toTopOfUnsorted(h: Habit) {
        h.folderId = NEW_FOLDER; habits.remove(h)
        val top = habits.indexOfFirst { it.inLibrary && (it.folderId ?: NEW_FOLDER) == NEW_FOLDER }
        habits.add(if (top < 0) habits.size else top, h)
        folder(NEW_FOLDER)?.expanded = true
    }
    /** Indelen: in welke map een habit staat. Verandert nooit categorie of volgorde. */
    fun setHabitFolder(id: String, folderId: String?) { habit(id)?.folderId = folderId?.takeIf { folder(it) != null } ?: NEW_FOLDER }   // eruit halen = "Ongesorteerd"

    /** [linkedFrom]: habits bij personen die op het moment van verwijderen naar deze habit in de bibliotheek verwezen. */
    class Removed(val index: Int, val habit: Habit, val links: List<Pair<String, Int>>, val linkedFrom: List<String> = emptyList())
    fun deleteHabit(id: String): Removed? {
        val i = habits.indexOfFirst { it.id == id }; if (i < 0) return null
        val h = habits.removeAt(i)
        val links = persons.mapNotNull { p -> p.habitIds.indexOf(id).takeIf { it >= 0 }?.let { p.id to it } }
        persons.forEach { it.habitIds.remove(id) }
        // 5.6.1: met afvinkgeschiedenis: bewaren voor het Archief in Maand (herstellen kan, met de laatste instellingen)
        archive.removeAll { it.habit.id == id }
        if (checks.values.any { it.habitId == id }) archive.add(0, Archived(h, links, System.currentTimeMillis()))
        if (h.key != null && STD_HABITS.any { it.key == h.key && !it.key.startsWith("p.") } && habits.none { it.key == h.key }) settings.removedHabits += h.key!!
        // 5.5: de verwijzing bij de persoon blijft staan maar is "verlopen" (de habit bestaat niet meer): het plusje komt terug
        return Removed(i, h, links, habits.filter { !it.inLibrary && it.libraryHabitId == id }.map { it.id })          // afvinkgeschiedenis blijft staan
    }
    /** 5.2: Ongedaan maken mag geen tweede exemplaar maken: niet als de habit er al is, of als er intussen een nieuwe kopie in Habits staat. */
    fun canUndoDelete(r: Removed): Boolean = habit(r.habit.id) == null && !(r.habit.inLibrary &&
        r.linkedFrom.any { phId -> habit(phId)?.libraryHabitId.let { it != null && it != r.habit.id && habit(it) != null } })
    fun undoDelete(r: Removed) {
        archive.removeAll { it.habit.id == r.habit.id }; r.habit.key?.let { settings.removedHabits -= it }
        habits.add(r.index.coerceAtMost(habits.size), r.habit)
        r.links.forEach { (pid, idx) -> person(pid)?.habitIds?.let { if (r.habit.id !in it) it.add(idx.coerceAtMost(it.size), r.habit.id) } }
    }

    /* ---------------- 5.6.1: Archief (verwijderde habits met geschiedenis) ---------------- */

    /**
     * Verwijderde habits met afvinkgeschiedenis, nieuwste eerst. Ook afvinkingen van habits die vóór 5.6.1 zijn verwijderd (alleen de
     * afvinkingen bestaan nog) tellen mee. Nooit habits die (weer) in de bibliotheek, Dag of planning staan.
     */
    fun archivedIds(): List<String> {
        val withChecks = checks.values.mapTo(HashSet()) { it.habitId }
        val out = LinkedHashSet<String>()
        archive.forEach { if (habit(it.habit.id) == null && it.habit.id in withChecks) out += it.habit.id }
        checks.values.sortedByDescending { it.date }.forEach { if (habit(it.habitId) == null) out += it.habitId }
        return out.toList()
    }
    fun archived(id: String) = archive.firstOrNull { it.habit.id == id }
    fun archivedName(id: String): String = archived(id)?.habit?.name(lang) ?: checks.values.filter { it.habitId == id }.maxByOrNull { it.date }?.name ?: ""
    fun archivedCategory(id: String): String? = archived(id)?.habit?.categoryId ?: checks.values.filter { it.habitId == id }.maxByOrNull { it.date }?.categoryId

    /**
     * Herstellen vanuit het Archief: de habit staat weer in de bibliotheek met zijn volledige geschiedenis en laatste instellingen
     * (ook zijn plek bij personen). Een habit die alleen nog als afvinkingen bestond, krijgt de naam en categorie van zijn laatste afvinking.
     */
    fun restoreArchived(id: String): Habit? {
        if (habit(id) != null || checks.values.none { it.habitId == id }) return null
        val a = archived(id)
        val h = a?.habit ?: Habit(id, customName = archivedName(id), categoryId = archivedCategory(id), folderId = NEW_FOLDER, inLibrary = true, created = System.currentTimeMillis())
        if (h.categoryId != null && category(h.categoryId) == null) h.categoryId = null
        if (h.folderId != null && folder(h.folderId) == null) h.folderId = NEW_FOLDER
        archive.removeAll { it.habit.id == id }; h.key?.let { settings.removedHabits -= it }
        habits.add(h)
        a?.links?.forEach { (pid, idx) -> person(pid)?.habitIds?.let { if (id !in it) it.add(idx.coerceAtMost(it.size), id) } }
        return h
    }
    /** Definitief verwijderen uit het Archief: de habit en al zijn afvinkingen zijn weg (pas na het verlopen van "Ongedaan maken"). */
    fun purgeArchived(id: String) {
        if (habit(id) != null) return                       // intussen hersteld
        archive.removeAll { it.habit.id == id }
        checks.entries.removeAll { it.value.habitId == id }
        dayTimes.keys.removeAll { it.split('|').getOrNull(1) == id }
        settings.monthOrder.remove(id); settings.monthOpen.remove(id)
    }
    /** 5.6.1: alleen de naam wijzigen (vegen in Maand). Dagen, tijden, categorie en map blijven zoals ze zijn. */
    fun renameHabit(id: String, name: String): Boolean {
        val h = habit(id) ?: return false; val n = name.trim(); if (n.isEmpty()) return false
        val std = STD_HABIT_BY_KEY[h.key]
        h.customName = if (std != null && n in std.name.all()) null else n
        return true
    }

    /* ---------------- Dagritmes ---------------- */

    fun addPerson(name: String, lines: List<Line>): Person =
        Person(newId("p"), customName = name.trim(), customLines = lines.filter { it.text.isNotBlank() }.sortedBy { it.time }).also { persons.add(0, it) }
    /**
     * 5.10: een rolmodel uit de zoeklijst of een getypte naam toevoegen, bovenaan. Staat de naam al in je lijst, dan gebeurt er niets (null).
     * Een bekende persoon (met standaardhabits) komt terug zoals hij was; anders een eigen persoon met [about] als rol (mag leeg) en zonder icoon.
     */
    fun addRoleModel(name: String, about: String): Person? {
        val n = name.trim(); if (n.isEmpty()) return null
        if (persons.any { it.name(lang).trim().equals(n, ignoreCase = true) }) return null
        val sp = STD_PEOPLE.firstOrNull { it.name.equals(n, ignoreCase = true) }
        if (sp != null && persons.none { it.key == sp.key }) { settings.removedPeople -= sp.key; return addStdPerson(sp).also { persons.remove(it); persons.add(0, it) } }
        val p = Person(newId("p"), customName = n, customLines = emptyList(), customEmoji = "")
        about.trim().takeIf { it.isNotEmpty() }?.let { p.customAbout = it }
        persons.add(0, p); return p
    }
    /** Dagschema van een persoon aanpassen (bijv. één regel via vegen). Alleen weergave: raakt meldingen en Vandaag niet. */
    /** Alleen naam en rol (inline bewerken). Standaardteksten van een bekende persoon blijven vertaalbaar. */
    fun setPersonNameAndRole(id: String, name: String, about: String) {
        val p = person(id) ?: return; if (name.isBlank()) return
        editPerson(id, name, p.lines(lang))
        val std = STD_PERSON_BY_KEY[p.key]?.about
        p.customAbout = about.trim().takeIf { it.isNotEmpty() && !(std != null && it.trim() in std.all()) }
    }
    /** Icoon van een persoon; null = "Geen icoon" (dan toont de knop de smiley met plusje). */
    fun setPersonEmoji(id: String, emoji: String?) { person(id)?.let { p -> p.customEmoji = when { emoji == null -> ""; emoji == STD_PERSON_BY_KEY[p.key]?.emoji -> null; else -> emoji }
        p.iconFirst = emoji != null } }                         // 5.13 (gelijk aan web): een gekozen icoon gaat voor de avatar; geen icoon = de avatar weer
    fun setPersonIconFirst(id: String, on: Boolean) { person(id)?.let { it.iconFirst = on && it.emoji().isNotEmpty() } }
    fun setPersonLines(id: String, lines: List<Line>) { person(id)?.let { editPerson(id, it.name(lang), lines) } }
    fun editPerson(id: String, name: String, lines: List<Line>) {
        val p = person(id) ?: return
        val std = p.key?.let { STD_PERSON_BY_KEY[it] }
        p.customName = if (std != null && std.name == name.trim()) null else name.trim()
        val clean = lines.filter { it.text.isNotBlank() }.sortedBy { it.time }
        val stdLines = std?.lines?.map { it.first to it.second }
        val unchanged = stdLines != null && clean.size == stdLines.size && clean.zip(stdLines.sortedBy { it.first }).all { (a, b) -> a.time == b.first && a.text in b.second.all() }
        p.customLines = if (unchanged) null else clean
    }
    /** 5.11 (audit A-11): [wasActive]/[wasLast] = Leef vandaag als stond op deze persoon; ongedaan maken zet dat terug. */
    class RemovedPerson(val index: Int, val person: Person, val wasActive: Boolean = false, val wasLast: Boolean = false)
    fun deletePerson(id: String): RemovedPerson? {
        val i = persons.indexOfFirst { it.id == id }; if (i < 0) return null
        val wasActive = dayOverride?.personId == id; val wasLast = lastPersonId == id
        persons[i].key?.let { settings.removedPeople += it }          // 5.4: een standaardpersoon blijft weg (tot Herstel standaardinhoud)
        if (dayOverride?.personId == id) dayOverride?.personId = null            // 5.10: Leef vandaag als stopt stil
        if (lastPersonId == id) lastPersonId = null                              // en de wisselknop verdwijnt
        return RemovedPerson(i, persons.removeAt(i), wasActive, wasLast)      // habits blijven in de bibliotheek
    }
    fun undoDeletePerson(r: RemovedPerson) {
        if (person(r.person.id) != null) return
        if (r.person.key != null && persons.any { it.key == r.person.key }) return          // intussen hersteld
        persons.add(r.index.coerceAtMost(persons.size), r.person); r.person.key?.let { settings.removedPeople -= it }
        if (r.wasLast) lastPersonId = r.person.id
        if (r.wasActive && dayOverride != null && dayOverride?.personId == null) dayOverride?.personId = r.person.id     // zelfde dag (verloopt anders vanzelf)
    }
    fun movePerson(from: Int, to: Int) { if (from in persons.indices && to in persons.indices) persons.add(to, persons.removeAt(from)) }
    fun movePersonHabit(personId: String, from: Int, to: Int) {
        val l = person(personId)?.habitIds ?: return
        if (from in l.indices && to in l.indices) l.add(to, l.removeAt(from))
    }
    /** Nieuwe habit vanuit Dagritmes: direct in de bibliotheek, inactief, elke dag, geen tijdstip, bij de persoon vermeld. */
    /** Bestaande habit bij een persoon zetten. Een habit uit Habits wordt een eigen kopie (4.9). */
    fun linkHabit(personId: String, habitId: String): Boolean {
        val p = person(personId) ?: return false; val h = habit(habitId) ?: return false; if (habitId in p.habitIds) return false
        if (h.inLibrary) return HabitLinks.addToPerson(this, personId, habitId) != null
        p.habitIds += habitId; return true
    }
    fun unlinkHabit(personId: String, habitId: String) { person(personId)?.habitIds?.remove(habitId) }
    /** Persoon opslaan (nieuw of bewerkt): naam, icoon, dagschema, gekoppelde habits en nieuwe habits. */
    fun savePerson(id: String?, name: String, emoji: String?, lines: List<Line>, linked: List<String>, newHabits: List<String>, about: String? = null,
                   newHabitCategories: Map<String, String?> = emptyMap()): Person {
        val p = if (id == null) addPerson(name, lines) else person(id)!!.also { editPerson(it.id, name, lines) }
        p.customEmoji = emoji?.takeIf { it != STD_PERSON_BY_KEY[p.key]?.emoji }
        if (about != null) {        // rol, bijv. "Componist". Standaardtekst van een bekende persoon blijft vertaalbaar.
            val std = STD_PERSON_BY_KEY[p.key]?.about
            p.customAbout = about.trim().takeIf { it.isNotEmpty() && !(std != null && it in std.all()) }
        }
        val keep = linked.distinct().filter { habit(it) != null }
        p.habitIds.retainAll(keep.toSet()); keep.forEach { if (it !in p.habitIds) linkHabit(p.id, it) }
        newHabits.map { it.trim() }.filter { it.isNotEmpty() }.forEach { n -> if (!personHasName(p.id, n)) addHabitForPerson(p.id, n, newHabitCategories[n]) }
        return p
    }
    fun addHabitForPerson(personId: String, name: String, categoryId: String?): Habit? {
        val p = person(personId) ?: return null
        if (name.isBlank()) return null
        val h = createHabit(name, null, ALL_DAYS, categoryId, source = "person:$personId").also { it.inLibrary = false }   // 4.9: alleen bij de persoon
        p.habitIds += h.id; return h
    }

    /* ---------------- Maand ---------------- */

    /** days = helemaal gedaan (alle tijdstippen), partial = een deel van de tijdstippen afgevinkt. */
    /** [checks] = aantal keer afgevinkt (elk tijdstip telt); [credit] = per dag het deel dat af is (1 = alle tijdstippen van die dag). Web 22 dec. */
    class MonthRow(val habitId: String, val name: String, val days: Set<Int>, val partial: Set<Int> = emptySet(), val archived: Boolean = false,
                   val checks: Int = days.size, val credit: Map<Int, Double> = days.associateWith { 1.0 })
    /** 31 dec: de habits die ooit (ook deels) zijn afgevinkt, voor Voortgang */
    fun everTicked(): Set<String> = checks.values.mapTo(HashSet()) { it.habitId }
    /** Per habit de afgevinkte dagen in deze maand. Gebaseerd op de afvinkingen (historie), dus ook voor verwijderde habits. */
    fun month(first: LocalDate, filter: Any = ALL, keep: Collection<String> = emptyList()): List<MonthRow> {
        val prefix = first.toString().substring(0, 8)          // "2026-12-"
        // 5.13 (gelijk aan web): ook op map; een verwijderde habit houdt zijn map in het Archief
        fun fOf(id: String) = habit(id)?.folderId ?: archived(id)?.habit?.folderId
        val inMonth = checks.values.filter { it.date.startsWith(prefix) && catPass(filter, it.categoryId) && folderPass(filter, fOf(it.habitId)) }
        val ids = LinkedHashSet<String>()
        fun ok(h: Habit) = catPass(filter, h.categoryId) && folderPass(filter, h.folderId)
        habits.filter { it.active && ok(it) }.forEach { ids += it.id }
        inMonth.forEach { if (habit(it.habitId) != null) ids += it.habitId }
        keep.forEach { k -> habit(k)?.takeIf { ok(it) }?.let { ids += k } }
        // 5.6.1: verwijderde habits met geschiedenis staan in het Archief (onderaan), ook zonder afvinking in deze maand
        val gone = archivedIds().filter { filterOff(filter) || (catPass(filter, archivedCategory(it)) && folderPass(filter, fOf(it))) || inMonth.any { c -> c.habitId == it } }
        // 5.13 (gelijk aan web, 22 dec): een dag is helemaal af als alle tijdstippen van díe dag zijn afgevinkt (tijden per dag tellen mee);
        // "× afgevinkt" telt elk afgevinkt tijdstip, ook op een dag die nog maar deels af is
        fun needOn(h: Habit?, d: Int): Int = if (h == null || h.times.isEmpty()) 1 else maxOf(1, timesOn(h, prefix + "%02d".format(d)).size.takeIf { it > 0 } ?: h.times.size)
        fun row(id: String, name: String, h: Habit?, archived: Boolean): MonthRow {
            val perDay = inMonth.filter { it.habitId == id }.groupBy { it.date.substring(8).toInt() }.mapValues { it.value.size }
            val full = perDay.filter { (d, n) -> n >= needOn(h, d) }.keys; val part = perDay.keys - full
            return MonthRow(id, name, full, part, archived, perDay.values.sum(), perDay.mapValues { (d, n) -> minOf(1.0, n.toDouble() / needOn(h, d)) })
        }
        return ids.map { id -> row(id, habit(id)?.name(lang) ?: inMonth.filter { it.habitId == id }.maxByOrNull { it.date }?.name ?: "", habit(id), false) } +
            gone.map { id -> row(id, archivedName(id), archived(id)?.habit, true) }
    }
}


/**
 * 5.13 (gelijk aan web, E 11 dec): gecombineerd filter in Dag, Habits en Voortgang. Binnen categorieën OF, binnen mappen OF, ertussen EN. Leeg = alles.
 * Een filter is een categorie-id (of [ALL]) of een [HabitFilter].
 */
data class HabitFilter(val cats: List<String> = emptyList(), val folders: List<String> = emptyList())
fun catPass(f: Any, categoryId: String?): Boolean =
    if (f is HabitFilter) f.cats.isEmpty() || (categoryId != null && categoryId in f.cats) else f == ALL || categoryId == f
fun folderPass(f: Any, folderId: String?): Boolean = f !is HabitFilter || f.folders.isEmpty() || (folderId ?: NEW_FOLDER) in f.folders
fun filterOff(f: Any): Boolean = if (f is HabitFilter) f.cats.isEmpty() && f.folders.isEmpty() else f == ALL
