package app.habittracker

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** 5.10: ingebouwde lijst met personen (zoeken, toevoegen) en de aangeleverde avatars; gelijk aan rolemodels.test.ts op web. */
class RoleModelsTest {
    private val list = RoleModels.list
    private fun hits(q: String, own: List<RoleModels.Own> = emptyList(), lang: String = "nl") = RoleModels.hits(list, own, q, lang)

    @Test fun lijst_heeftDeJuisteOmvang_enAlleTalen() {
        assertEquals(RoleModels.COUNT, list.size)
        assertEquals(list.size, list.map { PersonSearch.norm(it.n) }.toSet().size)           // geen dubbele namen
        for (m in list) for (l in listOf("nl", "en", "de", "fr", "es")) assertTrue("${m.n} mist $l", !m.r[l].isNullOrBlank())
        assertTrue(list.any { it.n == "Theodore Roosevelt" } && list.any { it.n == "Pieter Zeeman" })
    }

    @Test fun roleLine_metJaartallen_ofGeboren() {
        val newton = list.first { it.n == "Isaac Newton" }
        assertEquals("Natuurkundige, 1643–1727", RoleModels.roleLine(newton, "nl")); assertEquals("Physicist, 1643–1727", RoleModels.roleLine(newton, "en"))
        val levend = list.first { it.d == null }
        assertTrue(RoleModels.roleLine(levend, "nl").endsWith("geboren ${levend.b}")); assertTrue(RoleModels.roleLine(levend, "en").endsWith("born ${levend.b}"))
    }

    @Test fun zoeken_opWoordbegin_naamEnAlias_zonderAccentenOfHoofdletters() {
        assertTrue(hits("einst").hits.any { it.name == "Albert Einstein" })
        assertTrue(hits("EINSTEIN").hits.first().name == "Albert Einstein")                       // naam begint met: eerst
        assertTrue(hits("dali").hits.any { it.name == "Salvador Dalí" })
        assertTrue(hits("teddy").hits.any { it.name == "Theodore Roosevelt" })                    // alias
        assertTrue(hits("zzzz").hits.isEmpty())
        assertEquals(null, RoleModels.wordStartAt("blanket", "et")); assertEquals(0, RoleModels.wordStartAt("eten", "et")); assertEquals(3, RoleModels.wordStartAt("de et", "et"))
        assertTrue(hits("a").hits.size <= RoleModels.HITS)
    }

    @Test fun zoeken_eigenPersonenEerst_enDubbeleNaamTeltEenKeer() {
        val own = listOf(RoleModels.Own("p1", "Albert Einstein", "Natuurkundige, 1879–1955"))
        val r = hits("einstein", own)
        assertEquals("p1", r.hits.first().id); assertTrue(r.hits.first().inList); assertEquals(1, r.hits.count { it.name == "Albert Einstein" })
        assertFalse(r.exact)                                                                          // "einstein" is nog niet de hele naam: de stippellijn mag
        assertTrue(hits("Albert Einstein", own).exact)
        assertTrue(hits("Albert Einstein").exact)                                                     // ook exact in de ingebouwde lijst
    }

    @Test fun avatars_bestandenBestaan_enElkeNaamStaatInDeLijst() {
        val dir = File("src/main/assets/avatars"); assertTrue("map ontbreekt: ${dir.absolutePath}", dir.isDirectory)
        assertEquals(502, Avatars.files.size)
        for (f in Avatars.files) assertTrue("$f ontbreekt", File(dir, f).isFile)
        assertEquals(Avatars.files.toSet(), dir.list()!!.toSet())                                      // geen losse bestanden
        val names = list.map { PersonSearch.norm(it.n) }.toSet()
        for (n in Avatars.names) assertTrue("$n staat niet in de lijst", n in names)
        assertEquals("iedereen uit de lijst heeft een avatar", names, Avatars.names)                    // 5.11
    }

    @Test fun avatars_bekendePersonenKrijgenDeGoede_opNaam() {
        for (sp in STD_PEOPLE) assertNotNull("${sp.name} mist een avatar", Avatars.fileFor(sp.name))
        assertEquals("einstein.webp", Avatars.fileFor("Albert Einstein")); assertEquals("dali.webp", Avatars.fileFor("salvador dali"))
        assertEquals("pablo-picasso.webp", Avatars.fileFor("Pablo Picasso")); assertEquals("richard-feynman.webp", Avatars.fileFor("Richard Feynman"))
        assertEquals("pieter-zeeman.webp", Avatars.fileFor("Pieter Zeeman")); assertEquals("theodore-roosevelt.webp", Avatars.fileFor("Theodore Roosevelt"))
        assertEquals("isaac-newton.webp", Avatars.fileFor("Isaac Newton")); assertEquals("nicolaus-copernicus.webp", Avatars.fileFor("Nicolaus Copernicus"))
        assertNull(Avatars.fileFor("Mijn Buurman"))                                                    // eigen persoon: geen avatar
        assertNull(Avatars.fileFor(""))
    }

    @Test fun toevoegen_uitDeLijst_bovenaan_metRol_enZonderIcoon() {
        val db = Db.seeded("nl"); val before = db.persons.size
        val m = list.first { it.n == "Isaac Newton" }
        val p = db.addRoleModel(m.n, RoleModels.roleLine(m, "nl"))!!
        assertEquals(before + 1, db.persons.size); assertEquals(p.id, db.persons.first().id)
        assertEquals("Isaac Newton", p.name("nl")); assertEquals("Natuurkundige, 1643–1727", p.about("nl")); assertEquals("", p.emoji())
        assertNull(db.addRoleModel("isaac newton", ""))                                                 // al in je lijst: nooit een tweede
        assertNull(db.addRoleModel("  ", "x"))
        assertEquals("", db.addRoleModel("Eigen Naam", "")!!.about("nl"))
    }

    @Test fun toevoegen_bekendePersoonDieJeVerwijderdeKomtTerugMetHabits() {
        val db = Db.seeded("nl"); val ein = db.persons.first { it.key == "einstein" }; val n = ein.habitIds.size
        assertTrue(n > 0); db.deletePerson(ein.id)
        assertTrue(db.persons.none { it.key == "einstein" })
        val back = db.addRoleModel("Albert Einstein", "")!!
        assertEquals("einstein", back.key); assertEquals(db.persons.first().id, back.id); assertTrue(back.habitIds.isNotEmpty())
        assertFalse("einstein" in db.settings.removedPeople)
    }
}
