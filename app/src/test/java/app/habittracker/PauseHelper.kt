package app.habittracker

/**
 * 5.12 (gelijk aan web): pauzeren gaat per map. Voor de oudere tests die een categorie pauzeerden:
 * zet de habits van die categorie in een map met dezelfde naam en pauzeer die map.
 */
internal fun Db.pauseCat(catId: String, on: Boolean) {
    val name = category(catId)!!.name(lang)
    val f = folders.firstOrNull { it.name(lang) == name } ?: addFolder(name)!!
    habits.filter { it.categoryId == catId && it.inLibrary }.forEach { it.folderId = f.id }
    setFolderPaused(f.id, on)
}
