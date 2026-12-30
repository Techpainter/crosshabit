package app.habittracker

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** 12-2026: inspiratiebibliotheek (brief punt 11) en doelen als motivatie: inhoud, planning, volgorde, migratie en opslag (zoals people.test.ts in de web-app). */
class PeopleTest {
    private fun words(s: String) = s.trim().split(Regex("\\s+")).size
    private val A = listOf(1, 2, 3, 4, 5, 6, 7)
    private fun nlNames(person: String) = STD_PEOPLE.first { it.key == person }.habitKeys.map { STD_HABIT_BY_KEY.getValue(it).name.nl }
    private fun roundTrip(o: JSONObject) = JSONObject(o.toString())

    /** De habitlijsten uit de brief, in volgorde (Nederlands, zonder slotpunt). */
    private val BRIEF: Map<String, List<String>> = mapOf(
"franklin" to listOf("Kies één voornemen als leidraad voor je dag", "Lees iets dat je kennis vergroot", "Houd je inkomsten en uitgaven bij", "Leg je spullen op hun plek", "Kijk 's avonds eerlijk terug op je dag", "Houd een vaste bedtijd aan"),
        "darwin" to listOf("Werk in ongestoorde blokken met volledige aandacht", "Maak een wandeling over een vertrouwde route", "Neem 's middags rust", "Speel 's avonds een spelletje met iemand"),
        "kant" to listOf("Sta op een vast tijdstip op", "Begin de ochtend rustig met een kop thee", "Maak een wandeling op een vast tijdstip"),
        "murakami" to listOf("Begin de ochtend met schrijven", "Ga hardlopen of zwemmen", "Luister aandachtig naar muziek", "Lees een paar pagina's literatuur", "Ga op een vast tijdstip naar bed"),
        "beethoven" to listOf("Bereid je ochtendkoffie met aandacht", "Begin vroeg met componeren", "Noteer muzikale ideeën zodra ze opkomen", "Speel piano en oefen je muziek", "Bestudeer een muziekpartituur", "Maak een lange wandeling met een notitieboekje", "Luister aandachtig naar een muziekstuk"),
        "vangogh" to listOf("Kijk bewust naar het licht en de kleuren buiten", "Maak buiten een schets of schilderstudie", "Draag een schetsboekje bij je", "Schilder naar directe waarneming", "Maak voorbereidende studies voor een schilderij", "Observeer bewust de kleuren om je heen", "Bestudeer kunst van andere kunstenaars", "Maak een tekening van mensen of landschappen", "Bekijk je werk en noteer verbeterpunten", "Schrijf een oprechte brief aan iemand die je dierbaar is", "Schrijf of teken wat je die dag heeft geraakt", "Bewaar een bijzonder idee voor je volgende schilderij"),
        "monet" to listOf("Verzorg je tuin en planten", "Loop door je tuin en observeer wat veranderd is", "Kijk bewust naar het veranderende ochtendlicht", "Schilder of schets buiten", "Schilder hetzelfde onderwerp onder verschillende lichtomstandigheden", "Maak studieschetsen van bloemen en landschappen", "Observeer weerspiegelingen in water", "Vergelijk meerdere schilderijen van hetzelfde onderwerp", "Werk verder aan onafgemaakte schilderijen", "Observeer hoe je tuin door de seizoenen verandert", "Bekijk je schilderijen naast elkaar", "Bedenk welk onderwerp je opnieuw wilt schilderen"),
        "davinci" to listOf("Draag een notitieboekje bij je", "Schrijf vragen op die je wilt onderzoeken", "Bestudeer iets bijzonders uit de natuur", "Maak een schets van een voorwerp of mechanisme", "Onderzoek hoe een alledaags voorwerp in elkaar zit", "Maak een anatomische schets", "Bestudeer de beweging van water, lucht of vogels", "Experimenteer met een nieuwe techniek of materiaal", "Onderzoek een technisch probleem", "Leer iets buiten je eigen vakgebied", "Maak een verzameling van interessante tekeningen en observaties", "Orden je losse aantekeningen per onderwerp", "Lees een wetenschappelijke of filosofische tekst"),
        "einstein" to listOf("Denk na over een onbeantwoorde vraag", "Stel een vanzelfsprekend idee ter discussie", "Lees iets over wetenschap of filosofie", "Werk aan een ingewikkeld vraagstuk", "Maak een gedachte-experiment", "Maak een wandeling om na te denken", "Maak tijd voor een gesprek over grote vragen", "Ga zeilen wanneer de gelegenheid zich voordoet", "Besteed tijd aan een hobby zonder prestatiedoel", "Denk na over een natuurkundig verschijnsel", "Speel viool of improviseer op de piano", "Wissel gedachten uit met vrienden of collega's", "Geef jezelf voldoende tijd om te slapen"),
        "gandhi" to listOf("Begin met een moment van stilte", "Doe iets praktisch met je handen", "Maak een rustige wandeling", "Help mee met praktische werkzaamheden in de keuken", "Neem bewust een periode van stilte", "Spin katoen met aandacht", "Maak een korte avondwandeling"),
        "tesla" to listOf("Visualiseer een ontwerp voordat je eraan begint", "Noteer technische ideeën en ingevingen", "Bedenk hoe een machine eenvoudiger kan functioneren", "Richt je aandacht op één technisch vraagstuk", "Maak een technische schets van een nieuw idee", "Onderzoek hoe een elektrisch of mechanisch systeem werkt", "Experimenteer met een klein technisch idee", "Controleer je berekeningen en technische tekeningen", "Bestudeer een nieuw technisch of wetenschappelijk onderwerp", "Voer de vogels in het park", "Maak een lange wandeling", "Denk rustig na over een onopgelost probleem", "Schrijf op waar je bij je volgende experiment verdergaat"),
        "armstrong" to listOf("Maak een checklist voor belangrijke taken", "Controleer je materiaal voordat je begint", "Bestudeer het vluchtplan en de procedures", "Doe fysieke oefeningen om fit te blijven", "Oefen het moeilijkste onderdeel opnieuw", "Oefen een vluchtscenario in de simulator", "Bestudeer de techniek achter je instrumenten", "Herhaal procedures totdat ze vertrouwd aanvoelen", "Bespreek het vluchtplan met je team", "Bespreek achteraf wat goed ging en beter kon", "Schrijf belangrijke lessen op uit je training", "Bestudeer een technisch onderwerp dat je nog niet beheerst", "Neem voldoende tijd om te herstellen"),
        "dahl" to listOf("Slijp je potloden voordat je begint met schrijven", "Werk op je eigen vaste, rustige plek", "Bescherm een ongestoord schrijfblok in de ochtend", "Schrijf een begin voor een nieuw verhaal", "Neem 's middags een korte rustpauze", "Werk opnieuw aan je verhaal na de middagpauze"),
        "dali" to listOf("Noteer beelden die je je uit je dromen herinnert", "Maak een snelle schets van een vreemd beeld", "Schrijf een vreemd of onlogisch idee op", "Bestudeer klassieke schildertechnieken", "Bekijk een alledaags voorwerp vanuit een vreemde invalshoek", "Verzamel vreemde beelden en inspiratie", "Maak een collage van onverenigbare beelden", "Schilder een landschap alsof het uit een droom komt", "Doe een kort dutje met een sleutel in je hand", "Maak een schets waarin droom en werkelijkheid samenkomen", "Maak een tekening zonder voorafgaand plan", "Bekijk je schilderijen en zoek naar verborgen details", "Bewaar een bijzondere gedachte voor een volgend kunstwerk"),
        "kafka" to listOf("Doe lichte oefeningen bij een open raam", "Maak een avondwandeling met een vriend", "Schrijf wanneer het 's avonds stil is"),
        "babbage" to listOf("Noteer een opvallende observatie uit je omgeving", "Formuleer een wiskundig of technisch vraagstuk", "Bekijk je eerdere berekeningen en aantekeningen", "Verdeel een ingewikkeld probleem in kleine stappen", "Werk aan een eigen uitvinding", "Teken een mechanisch ontwerp op papier", "Controleer berekeningen en zoek naar fouten", "Onderzoek hoe een apparaat of systeem werkt", "Test een technisch idee met een klein model", "Leg je ontwerp of berekeningen uit aan iemand anders", "Lees over een nieuwe wetenschappelijke ontwikkeling", "Werk je technische aantekeningen zorgvuldig bij", "Nodig mensen uit voor een avond met goede gesprekken", "Wissel ideeën uit met andere wetenschappers en uitvinders"),
        // 30 en 31 dec (Techpainter): dertien vrouwen, in de volgorde van hun lijst
        "ada_lovelace" to listOf("Werk een wiskundig vraagstuk uit", "Onderzoek hoe een machine of systeem werkt", "Maak heldere aantekeningen van ingewikkelde ideeën", "Vertaal of vat een moeilijke tekst samen", "Bedenk een methode in duidelijke stappen", "Bedenk nieuwe toepassingen voor bestaande middelen", "Verbind wiskunde met muziek of kunst", "Wissel ideeën uit met een nieuwsgierig iemand"),
        "marie_curie" to listOf("Bestudeer natuurkunde of scheikunde", "Onderzoek één vraag stap voor stap", "Noteer metingen en waarnemingen", "Herhaal een proef en vergelijk de uitkomsten", "Werk geduldig aan een moeilijke taak", "Leer hoe een wetenschappelijk instrument werkt", "Leg iemand een bevinding uit", "Gebruik je kennis om anderen te helpen"),
        "hedy_lamarr" to listOf("Demonteer een eenvoudig voorwerp en zet het weer in elkaar", "Bestudeer hoe alledaagse apparaten werken", "Schets een verbetering van een bestaand ontwerp", "Bestudeer vormen en structuren in de natuur", "Bouw een klein prototype van veilige materialen", "Combineer ideeën uit verschillende vakgebieden", "Bespreek een idee met iemand met wie je samenwerkt", "Werk aan een creatief optreden of project"),
        "grace_hopper" to listOf("Splits een lastig probleem op in kleinere stappen", "Schrijf duidelijke instructies voor een werkwijze", "Test een programma of werkwijze zorgvuldig", "Zoek één fout en verbeter die", "Zoek een eenvoudigere manier om een taak op te lossen", "Leer een nieuw programmeerconcept", "Leg een technisch idee uit in gewone taal", "Leer iemand een vaardigheid die je beheerst"),
        "jane_goodall" to listOf("Observeer dieren zonder ze te storen", "Noteer één waarneming in een veldboekje", "Volg het gedrag van één dier door de tijd", "Breng rustig tijd door in de natuur", "Leer over een ecosysteem", "Deel een ontdekking over wilde dieren", "Doe één praktische stap voor natuurbehoud", "Moedig iemand aan om voor de natuur te zorgen"),
        "frida_kahlo" to listOf("Schilder iets uit je eigen ervaring", "Teken een zelfportret", "Houd een geïllustreerd dagboek bij", "Schets iets wat je om je heen opvalt", "Experimenteer met kleur en symboliek", "Bestudeer een kunstwerk dat je raakt", "Maak van een moeilijk gevoel iets creatiefs", "Deel een creatieve vaardigheid met iemand"),
        "clara_schumann" to listOf("Oefen piano met volle aandacht", "Oefen een moeilijke passage langzaam", "Lees een partituur voordat je speelt", "Train je gehoor door aandachtig te luisteren", "Componeer of werk een muzikaal idee uit", "Repeteer een stuk van begin tot eind", "Speel muziek voor anderen", "Leer iemand een muzikale vaardigheid"),
        "mary_shelley" to listOf("Schrijf elke dag een beetje", "Houd een dagboek bij met gedachten en waarnemingen", "Volg een eigen leesplan", "Maak een wandeling en kijk om je heen", "Lees over wetenschap en nieuwe ideeën", "Bespreek een boek of idee met iemand", "Herschrijf een pagina tekst", "Maak van een waarneming een verhaalidee"),
        "virginia_woolf" to listOf("Schrijf 's ochtends aan een verhaal", "Schrijf vrijuit in een persoonlijk dagboek", "Lees literatuur uit verschillende tijden", "Maak aantekeningen tijdens het lezen", "Wandel en kijk goed om je heen", "Herschrijf een passage tot die goed voelt", "Beschrijf een persoon of plek tot in detail", "Wissel doordachte brieven uit met iemand"),
        "astrid_lindgren" to listOf("Schrijf een verhaalidee uit of tik het over", "Vertel iemand een fantasierijk verhaal", "Bedenk een speels verzonnen personage", "Lees een kinderboek", "Redigeer een verhaal met zorg", "Leg een idee vast voordat het verdwijnt", "Speel buiten en ga op ontdekking", "Kom op voor de rechten van kinderen"),
        "hannah_arendt" to listOf("Lees een uitdagende filosofische tekst", "Denk na over een actuele politieke kwestie", "Schrijf een moeilijke vraag op", "Bespreek een idee met iemand die het oneens is", "Bestudeer een belangrijke historische gebeurtenis", "Toets je aannames voordat je een oordeel vormt", "Leg iemand een filosofisch idee uit", "Verbind abstracte ideeën met het dagelijks leven"),
        "rosa_parks" to listOf("Leer over burgerrechten en sociale rechtvaardigheid", "Leg een voorbeeld van oneerlijke behandeling vast", "Steun een lokale buurtorganisatie", "Help mee een buurtbijeenkomst te organiseren", "Moedig een jongere aan om initiatief te nemen", "Schrijf een volksvertegenwoordiger over een kwestie", "Help iemand die oneerlijk behandeld wordt", "Help iemand praktische steun te vinden"),
        "cleopatra_vii" to listOf("Leer een andere taal dan je eigen", "Verdiep je in de gebruiken van een andere cultuur", "Bereid een belangrijk gesprek zorgvuldig voor", "Overweeg de gevolgen van een besluit op lange termijn", "Kijk hoe je met je middelen omgaat", "Leer van mensen met een andere deskundigheid", "Steun een artistiek of intellectueel project", "Denk strategisch na voordat je in actie komt")
    )

    /** Deel 1: de gedocumenteerde planning per habit (in volgorde): (tijden, dagen). */
    private fun r(vararg t: String, d: List<Int> = A) = t.toList() to d
    private val DEEL1: Map<String, List<Pair<List<String>, List<Int>>>> = mapOf(
        "franklin" to listOf(r("06:00"), r("12:00"), r("12:00"), r("18:00"), r("21:00"), r("22:00")),
        "darwin" to listOf(r("08:00"), r("12:00"), r("15:00"), r()),
        "kant" to listOf(r("05:00"), r("05:00"), r()),
        "murakami" to listOf(r("04:00"), r(), r(), r(), r("21:00")),
        "beethoven" to listOf(r(d = emptyList()), r("05:00", d = emptyList()), r(d = emptyList()), r(d = emptyList()), r(d = emptyList()), r(d = emptyList()), r(d = emptyList())),
        "gandhi" to listOf(r("04:20"), r("07:00"), r("07:00"), r("07:00"), r(d = listOf(1)), r("16:30"), r("18:30")),
        "dahl" to listOf(r(), r("10:00"), r("10:00"), r("10:00"), r(), r("16:00")),
        "kafka" to listOf(r("19:30", d = emptyList()), r("19:40", d = emptyList()), r("22:30", d = emptyList())),
    )
    private val WOMEN = listOf("ada_lovelace", "marie_curie", "hedy_lamarr", "grace_hopper", "jane_goodall", "frida_kahlo", "clara_schumann", "mary_shelley", "virginia_woolf", "astrid_lindgren", "hannah_arendt", "rosa_parks", "cleopatra_vii")

    /** 30 dec (Techpainter): de lijst met bekende personen staat op achternaam (tussenvoegsels tellen niet mee); de dertien vrouwen staan erin. */
    @Test fun bekendePersonen_opAchternaam_metDeAchtVrouwen() {
        val coll = java.text.Collator.getInstance(java.util.Locale("nl")).apply { strength = java.text.Collator.PRIMARY }
        val keys = STD_PEOPLE.map { STD_SORT_KEYS.getValue(it.key) }
        assertEquals(keys.sortedWith(coll), keys)
        assertEquals(29, STD_PEOPLE.size)
        for (w in WOMEN) { val p = STD_PEOPLE.single { it.key == w }; assertEquals(8, p.habitKeys.size); for (l in I18n.LANGS.keys) assertFalse("$l $w", p.about.of(l).startsWith("c_")) }
        assertEquals("Hedy Lamarr", STD_PERSON_BY_KEY.getValue("hedy_lamarr").name)
        assertEquals("Actrice en uitvindster, 1914–2000", STD_PERSON_BY_KEY.getValue("hedy_lamarr").about.nl)
    }

    private fun recOf(k: String): Pair<List<String>, List<Int>> = PERSON_REC_1226.getValue(k).let { it.first.toList() to it.second.sorted() }

    /* ---------- inspiratiebibliotheek 12-2026 ---------- */

    @Test fun volgordeVanElkePersoon_isDeVolgordeUitDeBrief() {
        assertEquals(STD_PEOPLE.map { it.key }.toSet(), BRIEF.keys)
        for ((p, l) in BRIEF) assertEquals(p, l, nlNames(p))
    }
    @Test fun deel1_precieszoGepland_alsInDeBrief() {
        for ((p, l) in DEEL1) assertEquals(p, l, STD_PEOPLE.first { it.key == p }.habitKeys.map { recOf(it) })
    }
    @Test fun deel2en4_geenVerzondenDagenOfTijden() {
        for (p in listOf("vangogh", "davinci", "einstein", "tesla", "armstrong", "dali", "babbage", "monet") + WOMEN) for (k in STD_PEOPLE.first { it.key == p }.habitKeys) {
            val (t, d) = recOf(k)
            assertEquals(k, emptyList<String>(), t)
            val allowed = if (k == "p.babbage.3") listOf(6) else if (k == "p.monet.1" || k == "p.monet.2") A else emptyList()
            assertEquals(k, allowed, d)
        }
        // geen tijden in een dagschema voor wie geen betrouwbaar vast schema heeft
        for (p in listOf("vangogh", "monet", "davinci", "einstein", "tesla", "armstrong", "dali", "babbage") + WOMEN) assertEquals(p, emptyList<Pair<String, Tr>>(), STD_PEOPLE.first { it.key == p }.lines)
    }
    @Test fun elkePersoonshabit_heeftEenPlanningEnHoortBijPrecies1Persoon() {
        val personKeys = STD_PEOPLE.flatMap { it.habitKeys }
        assertEquals(personKeys.size, personKeys.toSet().size)
        assertEquals(STD_HABITS.filter { it.key.startsWith("p.") }.map { it.key }.toSet(), personKeys.toSet())
        assertEquals(personKeys.toSet(), PERSON_REC.keys)
        // alle habits die er al waren, bestaan nog (Darwins middagrust is nu een eigen habit in plaats van s06)
        for ((p, l) in OLD_PEOPLE_1226.keys) for (k in l) assertTrue("$p $k", (if (k == "s06") "p.darwin.3" else k) in personKeys)
    }
    @Test fun namenEnDoelen_kortInElkeTaal_doelInIkVorm() {
        val clock = Regex("\\d{1,2}[:.]\\d{2}"); val frSpace = Regex("[^\u00a0][?!:;]")
        for (k in STD_PEOPLE.flatMap { it.habitKeys }) {
            val h = STD_HABIT_BY_KEY.getValue(k)
            assertTrue("$k naam", words(h.name.nl) <= 10)
            assertTrue("$k doel: ${h.hint.nl}", words(h.hint.nl) <= 12)
            assertTrue(k, h.hint.nl.endsWith("."))
            for (lang in I18n.LANGS.keys) {
                assertFalse("$lang $k", h.name.of(lang).startsWith("c_") || h.hint.of(lang).startsWith("c_"))
                assertFalse("$lang $k", clock.containsMatchIn(h.name.of(lang) + h.hint.of(lang)))
            }
            // Frans: vaste spatie vóór ? ! : ;
            assertFalse("fr $k", frSpace.containsMatchIn(h.name.of("fr") + " " + h.hint.of("fr")))
        }
    }
    @Test fun standaarddoelen_motivatieZonderFrequentieOfTijd() {
        val freq = Regex("\\b(elke|iedere|dagelijks|per (dag|week))\\b|minimaal|\\d", RegexOption.IGNORE_CASE); val clock = Regex("\\d{1,2}:\\d{2}")
        for (sh in STD_HABITS.filter { !it.key.startsWith("p.") }) {
            assertTrue(sh.key, words(sh.hint.nl) <= 12)
            assertTrue(sh.key, sh.hint.nl.endsWith("."))
            assertFalse("${sh.key}: ${sh.hint.nl}", freq.containsMatchIn(sh.hint.nl))
            for (lang in I18n.LANGS.keys) assertFalse("$lang ${sh.key}", clock.containsMatchIn(sh.hint.of(lang)))
        }
    }

    /* ---------- opslag en weergave zonder dagen ---------- */

    private fun habitJson(o: JSONObject, id: String): JSONObject { val a = o.getJSONArray("habits"); return (0 until a.length()).map { a.getJSONObject(it) }.first { it.optString("id") == id } }

    @Test fun legeDagen_blijvenLeegNaExportEnImport() {
        val d = Db.seeded(); val h = d.createHabit("Zomaar", null, ALL_DAYS, null); h.days = emptySet(); h.times = listOf("07:00")
        val json = roundTrip(Json.writeV2(d))
        assertEquals(0, habitJson(json, h.id).getJSONArray("days").length())
        val back = Json.readV2(roundTrip(json))!!; assertEquals(emptySet<Int>(), back.habit(h.id)!!.days); assertEquals(listOf("07:00"), back.habit(h.id)!!.times)
        val again = Json.parseImport(Json.exportText(back))!!; assertEquals(emptySet<Int>(), again.habit(h.id)!!.days)
        // persoonshabits zonder planning blijven zonder planning (5.10: alleen Dalí's p.dali.1)
        val dali = again.persons.first { it.key == "dali" }; assertTrue(again.habit(dali.habitIds.first { again.habit(it)!!.key == "p.dali.1" })!!.days.isEmpty())
        // oude data: geen "days" of alleen ongeldige waarden = elke dag
        val old = roundTrip(json); val oh = habitJson(old, h.id)
        oh.remove("days"); assertEquals(ALL_DAYS, Json.readV2(roundTrip(old))!!.habit(h.id)!!.days)
        oh.put("days", JSONArray(listOf(0, 9))); assertEquals(ALL_DAYS, Json.readV2(roundTrip(old))!!.habit(h.id)!!.days)
    }
    @Test fun planLabel_zonderDagen_alleenDeTijdOfNiets() {
        val h = Habit("x", days = emptySet(), times = listOf("05:00"))
        assertEquals("05:00", planLabel(h, "nl")); h.times = emptyList(); assertEquals("", planLabel(h, "nl"))
        h.days = setOf(1); assertEquals("ma", planLabel(h, "nl"))
    }
    @Test fun overnemenNaarHabits_alleenIngevuldeDagenEnTijd_doelVolledig() {
        // 5.10: Dalí's p.dali.1 is de enige persoonshabit zonder dagen (alle andere krijgen dagen uit famous-days.json)
        val d = Db.seeded(); val p = d.persons.first { it.key == "dali" }
        val src = d.habit(p.habitIds.first { d.habit(it)!!.key == "p.dali.1" })!!; val c = HabitLinks.addToLibrary(d, src.id)!!
        assertEquals(emptySet<Int>(), c.days); assertEquals(emptyList<String>(), c.times); assertEquals(STD_HABIT_BY_KEY.getValue("p.dali.1").hint.nl, c.goal)
    }

    /* ---------- migratie 12-2026 ---------- */

    /** Zet de bekende personen terug naar de inhoud van vóór 12-2026 (zoals een bestaande gebruiker ze heeft). */
    private fun toOld(d: Db) {
        val o = OLD_PEOPLE_1226
        for (p in d.persons) {
            val pk = p.key ?: continue
            val keep = mutableListOf<String>()
            val old = o.keys[pk] ?: continue          // 30 dec: personen die er toen nog niet waren, blijven zoals ze zijn
            for (k in old) {
                val id = p.habitIds.first { d.habit(it)!!.key == (if (k == "s06") "p.darwin.3" else k) }
                val h = d.habit(id)!!
                if (k == "s06") { h.key = "s06"; h.icon = STD_HABIT_BY_KEY.getValue("s06").emoji }
                val r = o.rec[if (k == "s06") "s06@darwin" else k]
                h.times = r?.first?.toList() ?: emptyList(); h.days = r?.second?.toSet() ?: ALL_DAYS
                h.goal = OLD_GOALS.getValue(h.key!!)[0]
                o.icons[k]?.let { h.icon = it }
                keep += id
            }
            val drop = p.habitIds.filter { it !in keep }
            d.habits.removeAll { it.id in drop }
            p.habitIds.clear(); p.habitIds.addAll(keep)
        }
        d.settings.people1226 = false
    }
    private fun view(d: Db) = d.persons.filter { it.key != null }.map { p -> p.key to p.habitIds.map { id ->
        val h = d.habit(id)!!; listOf(h.key, h.customName, h.times, h.days.sorted(), h.goal, h.icon)
    } }

    @Test fun bestaandeGebruiker_krijgtNieuweInhoud_zoalsEenNieuweInstallatie() {
        val fresh = Db.seeded(); val d = Db.seeded(); toOld(d)
        assertEquals(listOf("p.darwin.1", "p.darwin.2", "s06", "p.darwin.4"), d.persons.first { it.key == "darwin" }.habitIds.map { d.habit(it)!!.key })
        val back = Json.readV2(roundTrip(Json.writeV2(d)))!!; assertFalse(back.settings.people1226)
        back.addMissingDefaults()
        assertTrue(back.settings.people1226)
        assertEquals(view(fresh), view(back))
        // eenmalig en herhaalbaar: nog eens draaien verandert niets
        val once = Json.writeV2(back).toString(); back.settings.people1226 = false; back.addMissingDefaults()
        assertEquals(once, Json.writeV2(back).toString())
        val again = Json.parseImport(once)!!; assertEquals(once, Json.writeV2(again).toString())
    }
    @Test fun eigenAanpassingenEnHabitsInDeBibliotheek_blijvenOnaangeroerd() {
        val d = Db.seeded(); toOld(d)
        fun of(person: String, key: String) = d.persons.first { it.key == person }.habitIds.map { d.habit(it)!! }.first { it.key == key }
        val kant = d.persons.first { it.key == "kant" }
        val walk = of("kant", "p.kant.3"); walk.times = listOf("16:00")                     // zelf gepland
        val tea = of("kant", "p.kant.2"); kant.habitIds.remove(tea.id)                     // zelf weggehaald
        val bed = of("franklin", "p.franklin.4"); val oldBedName = OLD_PEOPLE_1226.names.getValue("p.franklin.4")[0]
        val lib = HabitLinks.addToLibrary(d, bed.id)!!; lib.goal = OLD_GOALS.getValue("p.franklin.4")[0]   // kopie in Habits met de oude standaardtekst
        val ownGoal = of("franklin", "p.franklin.1"); ownGoal.goal = "Mijn eigen voornemen."
        val renamed = of("gandhi", "p.gandhi.4"); renamed.customName = "Ochtendrondje"
        val franklin = d.persons.first { it.key == "franklin" }; val own = d.addHabitForPerson(franklin.id, "Brieven schrijven", null)!!
        d.settings.people1226 = false; d.addMissingDefaults()

        assertEquals(listOf("16:00"), walk.times); assertEquals(STD_HABIT_BY_KEY.getValue("p.kant.3").hint.nl, walk.goal)
        assertFalse(kant.habitIds.any { d.habit(it)!!.key == "p.kant.2" })
        assertEquals(oldBedName, lib.name("nl")); assertEquals(OLD_GOALS.getValue("p.franklin.4")[0], lib.goal); assertEquals(listOf("22:00"), lib.times)
        assertEquals("Houd een vaste bedtijd aan", bed.name("nl")); assertEquals(lib.id, HabitLinks.libraryHabitOf(d, bed.id)!!.id)
        assertEquals("Mijn eigen voornemen.", ownGoal.goal)
        assertEquals("Ochtendrondje", renamed.customName); assertEquals("oude standaardplanning bleef, want eigen naam", listOf("07:00"), renamed.times)
        // nieuwe habits erbij, in de volgorde van de brief; eigen habit onderaan
        assertEquals(listOf("p.franklin.1", "p.franklin.5", "p.franklin.6", "p.franklin.3", "p.franklin.2", "p.franklin.4", own.customName),
            franklin.habitIds.map { d.habit(it)!!.key ?: d.habit(it)!!.customName })
        assertEquals(listOf("06:00", "12:00", "12:00", "18:00", "21:00", "22:00", null), franklin.habitIds.map { d.habit(it)!!.times.firstOrNull() })
    }
    @Test fun darwin_aangepastePowernap_blijftEnKomtNietDubbel() {
        val d = Db.seeded(); toOld(d)
        val darwin = d.persons.first { it.key == "darwin" }; val nap = darwin.habitIds.map { d.habit(it)!! }.first { it.key == "s06" }
        nap.times = listOf("14:00")
        d.addMissingDefaults()
        assertEquals("s06", nap.key); assertEquals(listOf("14:00"), nap.times)
        assertEquals(listOf("p.darwin.1", "p.darwin.2", "s06", "p.darwin.4"), darwin.habitIds.map { d.habit(it)!!.key })
    }
    @Test fun oudeStandaarddoelen_beideVersies_wordenNieuw_eigenDoelBlijft() {
        for (k in listOf("w01", "s19", "p.kafka.2")) {
            val versions = OLD_GOALS.getValue(k)
            assertTrue("$k: origineel en tussenversie, vijf talen", versions.size >= 10)
            for (old in versions) {
                val d = Db.seeded(); val h = d.habits.first { it.key == k && !it.inLibrary == k.startsWith("p.") }
                h.goal = old; d.addMissingDefaults(); assertEquals(old, STD_HABIT_BY_KEY.getValue(k).hint.nl, h.goal)
            }
        }
        val d = Db.seeded(); val h = d.habits.first { it.key == "s19" }; h.goal = "Meer groente eten, voor mezelf."
        d.addMissingDefaults(); assertEquals("Meer groente eten, voor mezelf.", h.goal)
    }

    /* ---------- 5.10: dagen van beroemde personen (zoals people.test.ts, fixes v3 (37)) ---------- */

    private fun ownOf(d: Db, k: String) = d.habits.first { it.key == k && !it.inLibrary }

    @Test fun famousDays_bestand_143Gewoonten_28_21_94_documentedHeeftSourceUrl() {
        val personKeys = STD_PEOPLE.flatMap { it.habitKeys }.toSet()
        val keys = famousDaysKeys(); assertEquals(143, keys.size)
        val all = keys.associateWith { famousDays(it)!! }
        assertEquals(28, all.values.count { it.certainty == "documented" })
        assertEquals(21, all.values.count { it.certainty == "likely" })
        assertEquals(94, all.values.count { it.certainty == "estimate" })
        for ((k, x) in all) {
            if (x.certainty == "documented") assertTrue("$k sourceUrl", x.sourceUrl?.startsWith("https://") == true)
            assertTrue(k, x.days.isNotEmpty() && x.days.all { it in 1..7 }); assertTrue(k, k in personKeys)
        }
        assertEquals(null, famousDays("p.dali.1"))
    }
    @Test fun famousDays_nieuweGebruiker_alleDagenGezaaid_daliZonderDagen_tijdenBlijven() {
        val d = Db.seeded()
        for (p in d.persons) for (id in p.habitIds) {
            val h = d.habit(id)!!; val k = h.key ?: continue
            famousDays(k)?.let { assertEquals(k, it.days.sorted(), h.days.sorted()) }
            assertEquals(k, PERSON_REC_1226.getValue(k).first, h.times)
        }
        assertEquals(0, ownOf(d, "p.dali.1").days.size)
    }
    @Test fun famousDays_label_alleenBijLikelyEnEstimate_verdwijntNaAanpassen() {
        val d = Db.seeded()
        assertFalse(d.isEstimatedDays(ownOf(d, "p.franklin.1")))     // documented
        assertTrue(d.isEstimatedDays(ownOf(d, "p.murakami.3")))      // likely
        assertTrue(d.isEstimatedDays(ownOf(d, "p.vangogh.2")))       // estimate
        assertFalse(d.isEstimatedDays(ownOf(d, "p.dali.1")))         // geen dagen
        val h = ownOf(d, "p.vangogh.2"); h.days = setOf(1, 7); assertFalse(d.isEstimatedDays(h))
        val c = HabitLinks.addToLibrary(d, ownOf(d, "p.tesla.1").id)!!; assertFalse(d.isEstimatedDays(c))     // in Habits geen label
    }
    @Test fun famousDays_bestaandeGebruiker_oudePlanningKrijgtNieuweDagen_eigenAanpassingBlijft() {
        val d = Db.seeded()
        // terug naar de stand van 12-2026, één habit zelf aangepast
        for (p in d.persons) for (id in p.habitIds) { val h = d.habit(id)!!; PERSON_REC_1226[h.key]?.let { h.days = it.second } }
        ownOf(d, "p.tesla.2").days = setOf(3); d.settings.famousDays1412 = false
        val written = roundTrip(Json.writeV2(d)); assertFalse(written.getJSONObject("settings").has("famousDays1412"))
        val back = Json.readV2(written)!!; back.addMissingDefaults()
        assertEquals(setOf(7), ownOf(back, "p.vangogh.2").days); assertEquals(setOf(1, 2, 3, 4, 5), ownOf(back, "p.beethoven.6").days)
        assertEquals(setOf(3), ownOf(back, "p.tesla.2").days); assertEquals(emptySet<Int>(), ownOf(back, "p.dali.1").days)
        assertTrue(back.settings.famousDays1412)
        assertTrue(roundTrip(Json.writeV2(back)).getJSONObject("settings").getBoolean("famousDays1412"))
        // tweede keer laden verandert niets meer
        ownOf(back, "p.vangogh.2").days = emptySet()
        val again = Json.readV2(roundTrip(Json.writeV2(back)))!!; again.addMissingDefaults()
        assertEquals(emptySet<Int>(), ownOf(again, "p.vangogh.2").days)
    }
}
