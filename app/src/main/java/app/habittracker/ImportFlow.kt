package app.habittracker

import android.content.Context
import kotlinx.coroutines.launch

/**
 * 5.10 (gelijk aan de webversie): meerregelig plakken in Habits en Inspiratie. Eén regel = gewoon toevoegen of zoeken, meer regels = importeren.
 * Daarna: veld leeg en een melding met Ongedaan maken (minstens 10 s) die alles in één keer terugdraait. Geen voorbeeldweergave.
 */
object ImportFlow {
    /** Zo lang staat de melding met Ongedaan maken. */
    const val UNDO_MS = 10_000L
    /** Er past veel meer in dan een gewone naam (60 tekens): lijsten van meerdere personen zijn lang. */
    const val MAX_CHARS = 20_000

    private fun offerUndo(ctx: Context, text: String, rec: ImportRecord) {
        Ui.scope?.launch { if (Ui.toast(text, tr("undo"), UNDO_MS)) { AppStore.dbRaw.undoImport(rec); Ui.commit(ctx) } }
    }

    /**
     * Eén getypte regel in Habits: tijd en dagen aan het begin of einde worden herkend en een regel met ";" of een punt wordt gesplitst (nooit overgeslagen).
     * Altijd een melding met Ongedaan maken (5.13, gelijk aan web). Geeft null bij succes, anders de melding.
     */
    fun habitLine(ctx: Context, line: String): String? {
        val db = AppStore.dbRaw
        val items = HabitImport.parseLine(line)
        if (items.isEmpty()) return tr("already_in_list")
        if (items.size == 1) db.findByName(items[0].text)?.let { return tr("0_already_exists", items[0].text) }
        val rec = db.importHabits(items)
        if (rec.habits.isEmpty()) return tr("already_in_list")
        Ui.commit(ctx)
        // 5.13 (gelijk aan web): ook bij één gewoonte een melding "… toegevoegd" met Ongedaan maken
        offerUndo(ctx, if (rec.habits.size == 1) tr("0_added", db.habit(rec.habits[0])?.name(db.lang) ?: "") else tr("import_done_habits", rec.habits.size), rec)
        return null
    }

    /** Meerregelige tekst als gewoonten bovenaan in Ongesorteerd. Geeft null bij succes (veld leegmaken), anders de melding (tekst blijft staan). */
    fun habits(ctx: Context, text: String): String? {
        val db = AppStore.dbRaw
        val (items, skipped) = HabitImport.scanHabits(text)
        if (items.isEmpty()) return tr("import_nothing_found")
        val rec = db.importHabits(items)
        if (rec.habits.isEmpty()) return tr("already_in_list")
        Ui.commit(ctx)
        val msg = if (rec.habits.size == 1 && skipped == 0) tr("0_added", db.habit(rec.habits[0])?.name(db.lang) ?: "")
            else tr("import_done_habits", rec.habits.size) + if (skipped > 0) " " + tr("import_skipped_headings", skipped) else ""
        offerUndo(ctx, msg, rec)
        return null
    }

    /** Meerregelige tekst als personen met gewoonten bovenaan in Inspiratie. Geeft null bij succes, anders de melding. */
    fun persons(ctx: Context, text: String): String? {
        val db = AppStore.dbRaw
        val parsed = HabitImport.parsePersons(text)
        if (parsed.error != null) return tr("import_name_required")
        val rec = db.importPersons(HabitImport.plan(db.persons.map { it.name(db.lang) }, parsed.persons))
        if (rec.persons.isEmpty() && rec.habits.isEmpty()) return tr("already_in_list")
        Ui.commit(ctx)
        offerUndo(ctx, tr("import_done", rec.persons.size + rec.touched, rec.habits.size), rec)
        return null
    }
}
