package app.habittracker

/*
 * 5.9 (7.1, 7.2): opruimen van gedane habits (afvinkregistraties) en afgeronde to-do's, per leeftijd.
 * "Ouder dan 30 dagen" = datum (afvinkdag of afrondingsdag) vóór vandaag min 30 dagen. Open to-do's en habits blijven altijd staan.
 * Gelijk aan de webversie (src/core/cleanup.ts).
 */
object Cleanup {
    enum class Kind { CHECKS, TASKS }
    enum class Choice(val days: Long?) { D30(30), D90(90), ALL(null) }
    /** Standaard geselecteerd in het opruimvenster. */
    val DEFAULT = Choice.D90

    class Stats(val total: Int, val oldest: String?, val counts: Map<Choice, Int>)

    private fun dates(db: Db, kind: Kind): List<String> =
        if (kind == Kind.CHECKS) db.checks.values.map { it.date } else db.tasks.filter { it.done }.map { it.finishedDay }

    /** Grens voor een keuze: alles met een datum vóór deze dag gaat weg (null = alles). */
    fun cutoff(choice: Choice, today: String): String? = choice.days?.let { addDaysKey(today, -it) }

    fun stats(db: Db, kind: Kind, today: String): Stats {
        val ds = dates(db, kind)
        return Stats(ds.size, ds.minOrNull(), Choice.entries.associateWith { c -> cutoff(c, today)?.let { cut -> ds.count { it < cut } } ?: ds.size })
    }

    /** Voert de keuze uit; geeft het aantal verwijderde items terug. Niets anders verandert. */
    fun run(db: Db, kind: Kind, choice: Choice, today: String): Int {
        val cut = cutoff(choice, today)
        if (kind == Kind.CHECKS) {
            val old = db.checks.filterValues { cut == null || it.date < cut }.keys.toList()
            old.forEach { db.checks.remove(it) }; return old.size
        }
        val n = db.tasks.size
        db.tasks.removeAll { it.done && (cut == null || it.finishedDay < cut) }
        return n - db.tasks.size
    }
}
