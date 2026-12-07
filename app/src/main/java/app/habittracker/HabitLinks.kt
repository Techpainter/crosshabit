package app.habittracker

/*
 * 5.5: alle koppelingen tussen habits bij personen (Inspiratie) en habits in de Habits-bibliotheek, op één plek.
 * Schermen roepen alleen deze functies aan.
 *
 * Regels:
 * - Herkennen gaat uitsluitend op id ([Habit.libraryHabitId] van de habit bij de persoon), nooit op naam of inhoud.
 * - Een koppeling dient alleen om te herkennen, nooit om te synchroniseren: bewerken aan de ene kant verandert de andere nooit.
 * - Een bestaande habit in de bibliotheek wordt nooit overschreven, ook niet gedeeltelijk.
 * - Toevoegen vanuit een persoon zet niets in de dagplanning.
 * - Verwijder je de habit in de bibliotheek, dan is de koppeling verlopen: het plusje komt terug. Opnieuw toevoegen maakt een
 *   nieuwe habit (nieuw id) met de huidige gegevens van de persoon.
 */
object HabitLinks {
    enum class LibraryStatus { IN_LIBRARY, NOT_IN_LIBRARY }

    /** De habit in de bibliotheek waar deze habit van een persoon naar verwijst, als die nu bestaat. */
    fun libraryHabitOf(db: Db, personHabitId: String): Habit? =
        db.habit(db.habit(personHabitId)?.libraryHabitId)?.takeIf { it.inLibrary }

    /** Vinkje (staat in de bibliotheek) of plusje (nog niet, of de koppeling is verlopen). */
    fun getLibraryStatus(db: Db, personHabitId: String): LibraryStatus =
        if (libraryHabitOf(db, personHabitId) != null) LibraryStatus.IN_LIBRARY else LibraryStatus.NOT_IN_LIBRARY

    /**
     * Boekjesknop (plusje) bij een habit van een persoon. Staat hij al in de bibliotheek: niets doen, die habit teruggeven.
     * Anders: een nieuwe habit in de bibliotheek als momentopname van de habit bij de persoon (nieuw id, niet in de planning,
     * bovenaan "Ongesorteerd"); het nieuwe id wordt bij de persoon onthouden.
     */
    fun addToLibrary(db: Db, personHabitId: String): Habit? {
        val src = db.habit(personHabitId)?.takeIf { !it.inLibrary } ?: return null
        libraryHabitOf(db, personHabitId)?.let { return it }
        return db.snapshotToLibrary(src).also { src.libraryHabitId = it.id }
    }

    /** Staat deze habit uit de bibliotheek al bij deze persoon? (op id) */
    fun isAtPerson(db: Db, personId: String, libraryHabitId: String): Boolean =
        db.person(personId)?.habitIds?.any { db.habit(it)?.libraryHabitId == libraryHabitId } == true

    /**
     * "Habit toevoegen" bij een persoon met een habit uit de bibliotheek: de persoon krijgt een eigen kopie die naar de
     * bibliotheekhabit verwijst (dus meteen het vinkje). Staat hij er al (op id), dan gebeurt er niets (null).
     */
    fun addToPerson(db: Db, personId: String, libraryHabitId: String): Habit? {
        val lib = db.habit(libraryHabitId)?.takeIf { it.inLibrary } ?: return null
        if (db.person(personId) == null || isAtPerson(db, personId, lib.id)) return null
        return db.copyToPerson(personId, lib).also { it.libraryHabitId = lib.id }
    }

    /**
     * Eenmalige, herhaalbare migratie naar 5.5 (veilig om vaker te draaien): de koppelingen uit 5.2–5.4 worden één verwijzing.
     * Volgorde: de al bestaande koppeling (libraryId), dan de kopie die met de boekjesknop is gemaakt (origin), dan de bron
     * waaruit de habit is gekozen (pickedFrom; in 5.5 betekent dat: staat al in de bibliotheek). Niets wordt verwijderd.
     */
    fun migrate(db: Db) {
        for (ph in db.habits.filter { !it.inLibrary }) {
            if (ph.libraryHabitId != null) continue
            val viaCopy = db.habits.firstOrNull { it.inLibrary && it.origin == ph.id }
            ph.libraryHabitId = viaCopy?.id ?: ph.pickedFrom
        }
        db.habits.forEach { it.pickedFrom = null }
    }
}
