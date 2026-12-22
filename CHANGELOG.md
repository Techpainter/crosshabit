# Wijzigingen / Changelog

Versiegeschiedenis van CrossHabit (in het Nederlands).

## Versie 5.13 (achtergronden, lokale agenda en rustiger schermen, gelijk aan web)
- Achtergronden: bekende personen hebben hun eigen staande achtergrondfoto's (in vaste volgorde, elke 10 minuten een andere, een tik kiest er een, een tweede tik zet hem vast tot middernacht). Eigen personen kunnen vier eigen foto's hebben, en de app zelf één.
- Agenda: naast de agenda-apps op je toestel ook een lokaal .ics-bestand of een map met back-ups (bijvoorbeeld uit Fossify Agenda); CrossHabit leest steeds het nieuwste bestand. Alleen lezen, niet in de export.
- Dag:
  - afspraken met hetzelfde lettertype als je habits, tijden en teksten netjes onder elkaar; een agenda-icoon in plaats van het label Cal;
  - ingeklapte groepen en afspraken met een verloop; de nu-lijn komt nooit meer over de tekst;
  - een habit naar links vegen haalt hem van vandaag weg, met Ongedaan maken;
  - de regel "… vandaag bij Jezelf" en de knop Jezelf;
  - filteren op mappen.
- Habits: kleinere tekst en compactere kaarten; "+ Tijd" is grijs zolang de habit niet gepland staat; meldingen met Ongedaan maken.
- Inspiratie:
  - zoeken springt naar een persoon die er al staat, of voegt een nieuw rolmodel toe; één persoon tegelijk open;
  - een tik op de avatar opent Avatar of emoji: een eigen foto (rond bijgesneden) of een emoji, ook bij bekende personen;
  - in Persoon bewerken een inklapbaar vak Avatar en achtergrond; habits bij personen zijn weer te bewerken;
  - de groene ring rond de avatar komt rustig op vanaf de rand; kleinere tekst bij habits van personen.
- Voortgang: icoon bovenaan bij de naam, een lager zoekveld.
- Instellingen: Meldingen (Pauze, Geluid bij afstrepen met Geluid proberen, toestemming, exacte tijden en batterij) en een eigen groep Agenda; Dag als één kaart; een klein voorbeeld bij Transparantie en achtergrond.
- Overal: een subtieler verloop en een klein schaduwrandje onder kaarten, zoals op web.
- Een testversie (`app.crosshabit.test`, "CrossHabit test") staat naast de gewone app.
- Nieuw logo: het woord "habit" in salie met een bruine penseelstreek en blaadjes; ook als app-icoon en meldingsicoon.
- Bovenin wazig glas: de datumregel, de quote, de tabbalk en de zoekbalk blijven bij scrollen staan, met de geblurde achtergrondfoto erachter en een zachte rand. In Instellingen scrollen ze mee.
- Tabbalk: een ronde balk met vier even brede tabbladen en een groene knop die meeschuift.
- Zoekbalken met ronde hoeken, een rustig randje en dezelfde vorm tijdens het typen; zoekresultaten duwen de lijst omlaag in plaats van eroverheen te liggen. Een gevonden habit of persoon komt precies onder de zoekbalk en veert heel even op.
- De quote heeft een vaste hoogte en past zijn tekst daarin; met een donkere achtergrondfoto zijn de teksten in Dag wit. Een zachte gloed houdt "Leef als …" leesbaar.
- Achtergrondfoto's en het glas wisselen geleidelijk; Leef als loopt na middernacht door bij dezelfde persoon.

## Versie 5.12 (de volledige webversie op Android, met je agenda)
- Agenda: afspraken uit de agenda-apps op je toestel (zoals Google Agenda) staan in Dag op hun tijd tussen de geplande habits; hele dagen als smalle regel erboven. Alleen lezen, met toestemming, live bijgewerkt. Aan en uit in Instellingen onder Meldingen. Er gaat niets mee in de export.
- Habits:
  - één veld "Zoek of voeg habits toe": hoogstens 3 treffers uit je eigen habits en de standaardhabits, de stippelrij voegt de getypte tekst toe (met tijd en dagen), meer regels plakken importeert; de eerste keer een kleine uitleg over plakken;
  - een treffer die "al in je lijst" staat, springt naar die habit en laat hem even iets groter worden;
  - nieuwe habitkaart: icoonvak, naam met tijd, v-tje, schakelaar voor Dag; opengeklapt het doel, de dagknoppen als één balk, Once en het potlood;
  - mappen pauzeren met de knop in de kop, ook Ongesorteerd; Dag toont dan één regel die naar de map leidt;
  - kalenderknop: dagknoppen bij alle habits tonen of verbergen;
  - bewerken met de schakelaar Gepland, dagen per tijdstip en een samenvatting; geen categorie meer.
- Dag: een nu-lijn in Gepland, een deadline met vlaggetje bij to-do's (rood als hij voorbij is), de balk Leef vandaag als met een avatar van 72 en een knop met verloop.
- Inspiratie: personen als kaarten met theatericoon en v-tje, een groene puls zolang je als die persoon leeft; geen plusknop meer (toevoegen via het zoekveld); habits bij een persoon zonder dagen of bewerken, de tijd klein achter de naam.
- Voortgang (was Maand): kopbalk in de mapkleur met v-tje; geen mapknoppen meer, filteren via het filtericoon.
- Instellingen: groepen met een rond icoon en een korte samenvatting die je openklapt, één tegelijk; geen categorieën meer.
- Lichte zoekvelden en teksten gelijk aan web (onder andere Voortgang en To-do's).
- Nog niet op Android: de achtergrondfoto's van bekende personen (wachten op het licentiebestand).

## Versie 5.11 (gegevens veiliger, filter en avatars, samen met web 5.16)
- Importeren is ongedaan te maken: na het importeren staat "Ongedaan maken" in beeld en komen je vorige gegevens terug.
- Importbestanden groter dan 20 MB worden geweigerd.
- Exporteren kapt het bestand af en leest het terug; overschrijf je een oudere back-up, dan blijft er niets van over.
- Leef vandaag als: zet je de schakelaar bij de persoon uit, dan verdwijnt ook de knop "Leef als [naam]" in Dag. "Mezelf" in Dag houdt de knop.
- Een verwijderde persoon terugzetten met "Ongedaan maken" zet ook Leef vandaag als terug.
- Habits: in het filter onder "Alles" ook "Actief" (ingepland en niet gepauzeerd) en "Gepauzeerd" (in een gepauzeerde categorie); werkt samen met een categorie.
- Avatars voor alle 502 rolmodellen uit de lijst, in waterverf; de 35 bestaande zijn vervangen.
- Alle tests draaien automatisch bij elke wijziging op GitHub.
- Nieuwe stijl zoals op web: salie tabbladen en schakelaars, kaarten met een zacht verloop, een licht randje bovenin en een korte schaduw; geen streepjes tussen de tabbladen; geen vlak achter de datum.
- Frissere mapkleuren (de oude blijven geldig); donkere modus in grijsblauw, met de achtergrond iets lichter dan de kaarten.
- Tik op "CrossHabit 5.11" onderaan Instellingen voor wat er nieuw is, in vijf talen.
- Geen label "Inschatting" meer bij de habits van bekende personen.
- Opslaan gebeurt op de achtergrond; snel na elkaar tikken wordt één opslag.
- Velden uit de webversie (dagen per tijdstip, pauze per map, icoon in plaats van avatar, deadline) blijven bewaard bij export en import.
- Tests voor zomertijd en wintertijd.

## Versie 5.10 (selectie uit de webversie 5.15, alleen wat voor Android telt)
- Dagen van beroemde personen met het label "Inschatting" waar de datum niet vaststaat.
- Meerdere regels tegelijk plakken in de invoerbalk en bij importeren, ook bij één regel; gegevens uit de webversie blijven bij export en import behouden.
- Planning en to-do's:
  - een gedane to-do staat in Gedaan en gaat met een tik op de naam terug naar Taken; de laatst afgevinkte staat bovenaan;
  - pauze per categorie; eenmalige en overgeslagen dagen per habit;
  - het to-do-archief is verwijderd, zonder reservekopie (zoals op web).
- Personen zoeken in een lijst van 500 rolmodellen (plus voegt toe bovenaan, "Zoek of typ een rolmodel"); de 35 aangeleverde avatars staan bij zoekresultaat en persoonskaart, een avatar wint altijd van het icoon.
- Maand: kaarten met mapkleur links, mapnaam en percentage over geplande dagen, statussen voor afgevinkt, deels, gemist en komend, mappen als knoppen met uitleg (ⓘ), lege habits verborgen met een knop om ze te tonen, weekstart volgens taal.
- Instellingen: kaarten in groepen met kopjes en een herinnering om een back-up te bewaren na exporteren.
- Leef vandaag als: schakelaar op de persoonskaart, balk met avatar en "Mezelf" in Dag, tijdelijke vinkjes los van je echte checks, verloopt na middernacht. Na uitzetten blijft "Leef als [naam]" in Dag staan om terug te wisselen.
- Niet in deze versie: achtergronden en transparantiekaart, deadline (dueDate) voor to-do's, Einstein-foto, gecombineerd filter in Habits, Dag-uitleg kaart.

## Versie 5.9 (gelijk aan de webversie)
- Afvinken (Dag): de rij pulseert kort en vervaagt, de rijen eronder veren omhoog, de habit verschijnt zacht in "Gedaan" (1.1).
- Personen en mappen klappen soepel in en uit, net als Maand (1.3).
- Plusknop in Habits: na het vinkje komt de plus terug met dezelfde veer en streepjes (1.4).
- Geen vaste beige balk meer bovenaan (2.1).
- Zoekvelden in Habits, Inspiratie en Maand blijven bij scrollen net onder de statusbalk en camera staan (2.2); het zoekveld in Habits heet "Habits zoeken" (2.3).
- Zoekresultaten bij een persoon tonen de map uit de bibliotheek in plaats van de categorie (3.1).
- Categoriekiezer even breed als de mapkiezer; lange tekst eindigt op "..", zonder inkrimpanimatie (3.2).
- Plus en vinkje overal even groot en dik, en gecentreerd in de groene knop (4.1, 4.2).
- Knop "Persoon toevoegen" in de groene kleur van de andere plusknoppen (5).
- Taken met een tijd zijn eenmalig (6).
- Instellingen volgens de mockup (7, 7a):
  - volgorde Categorieën, Weergave (Licht/Donker/Auto met icoontjes), Dagweergave, Lettertype, Taal, meldingen, gegevens, Personen, Standaardinhoud, Opruimen, Opnieuw beginnen;
  - categorie hernoemen, icoon kiezen en verwijderen via het menu ⋯;
  - "Gedane habits opruimen" en "Afgeronde taken opruimen" in een onderblad met keuze ouder dan 30 dagen, ouder dan 90 dagen of alles, met aantallen (7.2);
  - opnieuw beginnen vraagt om RESET te typen en biedt eerst exporteren aan (7.3).
- Personen delen: eigen personen exporteren naar één bestand (met doel per habit) en importeren met een overzicht van nieuwe en overgeslagen personen (7b).
- Exporteren met wachtwoord in een onderblad: vaste volgorde, één korte uitleg, oogknop, vaste foutregel, knop pas actief als alles klopt; zonder wachtwoord via een link met waarschuwing. Ook het wachtwoord bij importeren staat in een onderblad.
- Bij "Animaties beperken" springen alle nieuwe animaties direct naar het eind.

## Versie 5.8 (gelijk aan de webversie; met de besluiten uit de audit van 10 december 2026)
- Inspiratie, zoekbalk bij een persoon (vervangt de knop "Habit toevoegen" met het zoekscherm):
  - typen toont hoogstens 3 habits uit Habits en van de persoon, met de getypte letters vet; accenten en hoofdletters tellen niet mee;
  - daaronder de rij 'Habit toevoegen: "…"' met een stippelrand (weg bij een exacte naam);
  - "al bij {naam} ✓" voor habits die de persoon al heeft;
  - Klaar op het toetsenbord: bestaat hij al bij de persoon, dan knippert die rij; staat hij in Habits, dan wordt hij toegevoegd; anders een nieuwe habit met de getypte tekst;
  - het toetsenbord blijft open en het paneel past zich aan kleine schermen aan; terug sluit eerst het toetsenbord, dan het paneel.
- Dag:
  - afgevinkte habits gaan na een korte pauze naar de groep "Gedaan" (onderaan, te verslepen, weg als hij leeg is);
  - to-do's kunnen een tijd en een latere datum krijgen; afgeronde to-do's gaan naar het archief.
- Instellingen:
  - "Herstel en reset" heet nu "Gegevensbeheer", met vier knoppen om gedane habits of afgeronde to-do's (alles, of ouder dan vorige maand) te wissen, elk met een eigen vraag;
  - exporteren gaat standaard met een wachtwoord (versleuteld); zonder wachtwoord alleen na een waarschuwing; een versleutelde export openen vraagt het wachtwoord;
  - de datum van de laatste export staat erbij, met de tekst "Er is geen automatische back-up. Exporteer je gegevens om ze te bewaren.";
  - Meldingen: uitleg over precieze tijden (Android 12), een waarschuwing als ze uit staan (Android 13+) en uitleg over batterijbesparing.
- Na 30 dagen zonder export: een rustige herinnering bovenin Dag ("Later" of "Exporteren").
- Kunnen de opgeslagen gegevens niet gelezen worden (beschadigd, of van een nieuwere versie), dan wordt er eerst een reservekopie bewaard en verschijnt er een melding; lukt opslaan niet, dan volgt een melding met de vraag om te exporteren.
- Habits en Inspiratie: knop om alles in of uit te klappen.
- Knop "Persoon toevoegen" lichtgroen; Naam en Rol op een lichte achtergrond.
- Quotes: de oude fadet eerst uit, dan pas komt de nieuwe.
- Geen vaste strook meer bovenaan: de inhoud loopt onder de statusbalk door.
- Techniek: Android-back-up uit (allowBackup=false); opslaan op de achtergrond; systeemmeldingen alleen voor de verwachte acties; een lege dagenselectie wordt niet meer stil "alle dagen".

## Versie 5.7 (gelijk aan de webversie)
- Habits:
  - invoerbalk "Nieuwe habit" in plaats van het toevoegscherm; Enter of de groene plus voegt toe en het veld blijft open;
  - bij toevoegen wordt de plus kort een vinkje met lichtgroene streepjes.
- Habitkaart:
  - omlijnde daglijstknop (groene plus / rode min), even groot, zonder tekst;
  - zonder gekozen dagen opent eerst het bewerkscherm; na opslaan met dagen staat de habit op de daglijst;
  - naam en doel altijd volledig; het icoontje linksonder is groter.
- Inhoud: doelen herschreven als motivatie ("Waarom wil je dit volhouden?"), personen gecorrigeerd en uitgebreid; oude standaarddoelen worden bijgewerkt, eigen teksten blijven.
- Inspiratie:
  - knop met persoon-plus; het formulier blijft open voor de volgende persoon;
  - Enter in Naam gaat naar Rol, Enter in Rol bevestigt; Bevestigen kleurt blauw zolang een veld geselecteerd is;
  - bij zoeken staan gevonden personen open;
  - beige streepjes rond het vinkje bij toevoegen van een habit.
- Habit bewerken: een tijd die er al staat geeft nu de melding "08:00 staat er al." in plaats van stil niets te doen.
- Quote wisselt rustiger.

## Versie 5.6.2 (UI-aanpassingen en bugfixes)
- Maand: tijdens zoeken blijven maand en zoekbalk bovenaan bij een andere categorie, ook bij "Nog niets om te tellen"; de zoekopdracht blijft staan.
- Dag:
  - een taak is precies even breed en hoog als een habitblokje, in Compact en Groot;
  - de veegknoppen van een taak zijn precies zo hoog als het blokje.
- Iconen in Dag en Maand: staat er in een lijst minstens één icoon, dan krijgt elke regel een even breed icoonvak en beginnen alle namen op dezelfde plek; zonder iconen begint de naam helemaal links.
- Habits: "· In dag" op de inforegel van habits in je planning, bijvoorbeeld "15:00 · elke dag · In dag".

## Versie 5.6.1 (Archief in Maand, fontkaarten, tijd en dagen in Inspiratie, animatie)
- Verwijderen:
  - een verwijderde standaardhabit komt niet meer terug na opnieuw openen;
  - verwijderde habits met afvinkingen staan in Maand onderaan in "Archief (n)", standaard dicht.
- Vegen in Maand:
  - actief: rechts alleen de naam wijzigen, links niets;
  - Archief: rechts "Herstellen", links "Verwijderen", met ongedaan maken voordat de geschiedenis wordt gewist.
- Fontkaarten in Instellingen: even groot met een vaste hoogte, voorbeeldwoord en naam exact uitgelijnd; bij Groot wordt alleen het woord groter.
- Inspiratie:
  - tijd en dagen blijven staan, met "• In Habits" als de habit in Habits staat;
  - nieuwe animatie van plusje naar vinkje bij toevoegen.

## Versie 5.6 (laatste puntjes: Maand, middernacht, lettertype, reset, meldingen)
- Dag en Habit bewerken:
  - onbeperkt tijden per habit;
  - een tijd tussen 00:00 en 03:59 en een uur uitstellen na middernacht gaan naar de volgende dag;
  - de uitleg verdwijnt bij de 5e opening of de 2e keer slepen of in-/uitklappen.
- Maand:
  - kalenders standaard ingeklapt, eigen stand bewaard;
  - zoeken klapt de gevonden habits tijdelijk open;
  - knop om alles in of uit te klappen;
  - terug naar boven bij zoeken of categorie;
  - icoon voor de naam.
- Inspiratie:
  - meerdere personen tegelijk open;
  - handgeschreven vinkje zonder cirkel en een groter plusje;
  - standaardmappen volgen weer de taal.
- Lettertype "Standaard" (Roboto, het lettertype van de app) vervangt Noto Serif, even groot als het handschrift; Taken volgen Compact/Groot.
- Blauw plusje bij Taken zonder cirkel, ook als Taken ingeklapt is.
- Instellingen:
  - 19 mapkleuren;
  - kop "Herstel en reset";
  - nieuwe knop "Reset naar standaard" met waarschuwing (Annuleren, Eerst exporteren, Resetten).
- Meldingen:
  - fade in en uit, met een veereffect;
  - 3 seconden, de regenboogmelding 2 seconden;
  - rondere hoekjes onderin.

## Versie 5.5 (vijf talen, koppeling op id, Compact/Groot, afvinken in Maand, nieuwe kleuren)
- Vijf talen: Nederlands, Engels, Duits, Frans en Spaans, ook de quotes. Een nieuwe installatie volgt de taal van de telefoon (anders Engels); de taal kies je in Instellingen met een keuzemenu.
- Habits en personen:
  - de koppeling tussen een habit bij een persoon en Habits gaat op id, niet op naam;
  - kies je bij een persoon een habit uit Habits, dan staat meteen het groene vinkje;
  - elke standaardhabit heeft een eigen icoon; zelf gekozen iconen blijven staan.
- Dag:
  - "Weergave dagplanning" Compact of Groot vervangt Icoongrootte en Tekstgrootte;
  - lettertype Handgeschreven of Boekstijl (Noto Serif);
  - naam en icoon staan verticaal in het midden;
  - de uitleg verschijnt alleen de eerste 5 keer dat je de app opent.
- Habits: klein icoontje linksonder in elke habit.
- Habit bewerken: zonder titel, soepele menu's, map voorgeselecteerd bij een persoon, groen plusje in de icoonkiezer.
- Maand:
  - afvinken door op een dag te tikken, met een menu bij meer tijden;
  - handmatig sorteren met slepen;
  - bij zoeken blijven de kalenders ingeklapt.
- Inspiratie: vaste achternaamvolgorde voor de bekende personen.
- Kleuren en animaties:
  - Hindeloopen blauw (#7895AC), knoppen met witte tekst #55738A;
  - groen (#2e7b46) bij personen, keuzemenu's en de icoonkiezer;
  - toevoegknoppen als donker beige plusteken zonder cirkel;
  - geen indruk-, ripple- of schaalanimaties;
  - een handgetekende groene cirkel om "Dag" of "Habits" bij toevoegen;
  - het streepje in het app-icoon is Hindeloopen blauw.

## Versie 5.4 (iconen, groottes in Dag, Herstel standaardinhoud, boekjesknop met vinkje)
- Instellingen: "Herstel standaardinhoud" helemaal onderaan, met een bevestiging. De bekende personen en hun standaardhabits komen terug, ook als je ze had verwijderd. Eigen personen, eigen habits, voortgang en instellingen blijven bewaard.
- Iconen bij habits:
  - kies een icoon links van de naam in Habit bewerken, of kies "Geen icoon";
  - de habits van de bekende personen hebben een passend icoon;
  - in Dag staat het icoon links van de naam, zonder rondje. Zonder icoon is er geen lege ruimte.
- Instellingen: "Icoongrootte" en "Tekstgrootte dagplanning" (Klein/Groot), alleen voor het tabblad Dag. Icoon en tekst schalen samen.
- Boekjesknop bij een persoon:
  - het turquoise plusje zet de habit in Habits, maar alleen als hij daar nog niet staat;
  - een bestaande habit in Habits wordt nooit overschreven;
  - een vinkje betekent "staat al in je Habits-bibliotheek" en is niet aan te tikken;
  - verwijder je de habit in Habits, dan komt het plusje terug;
  - de koppeling gaat op id, niet op naam.
- Habits: "Habits toevoegen" met de plus rechts, net als de andere toevoegknoppen. De tabnaam Dag licht kort op als je een habit in de planning zet.
- Habit bewerken:
  - onbeperkt aantal tijden;
  - de regel "Zonder tijdstip: geen melding" is weg;
  - categorie- en mapknop zijn kleiner en altijd in beeld boven Opslaan;
  - de menu's openen en sluiten vloeiender.
- Mappen: de kleurkeuze staat links van de mapnaam, ook bij een nieuwe map.
- Maand:
  - het filter staat links in het zoekveld;
  - er is een sorteerknop zoals in de andere tabbladen (standaard "Op kleur");
  - geen klikanimatie op de kalenders;
  - vandaag zonder vinkje is iets donkerder beige.
- Inspiratie:
  - personen op achternaam bij Naam (A–Z/Z–A);
  - geen sprong in de lijst na zoeken en toevoegen.
- Dag: de uitleg "Tik op een kop…" verdwijnt na de eerste vijf gebruiksdagen.

## Versie 5.3 (Handmatig blijft bewaard, gelijke keuzemenu's, nieuwe Maand)
- Handmatig sorteren: je eigen volgorde blijft bewaard, ook als je tussendoor op een andere manier sorteert. Kies je weer "Handmatig", dan staat je laatste eigen volgorde terug.
- Keuzemenu's: categorie (Habit bewerken) en filter (trechter) gebruiken hetzelfde menu als de mapkeuze.
  - De categorie staat altijd boven de map, nooit ernaast.
  - Een map met een kleur heeft die kleur in het menu, ook als hij niet gekozen is.
  - De gekozen keuze is lichtgrijs (of in de mapkleur) met een iets groter vinkje. Geen klikanimatie op de knoppen.
- Bestaande habit via "Habit toevoegen" bij een persoon: staat niet meteen als "in Habits". Pas als je op de boekjesknop tikt, wordt hij aan de bestaande habit in Habits gekoppeld (zonder tweede exemplaar).
- Habits: een habit die in je planning (Dag) staat, heeft een dikkere groene rand.
- Maand:
  - alleen habits waar deze maand iets is afgevinkt;
  - gegroepeerd op mapkleur;
  - elke habit is een gekleurde balk die je uitklapt voor de kalender;
  - de kalender is alleen gekleurd op afgevinkte dagen;
  - een zoekbalk zoals bij Personen: het zoekveld schuift omhoog, maand en jaar blijven zichtbaar, en alleen passende kalenders blijven staan.

## Versie 5.2 (reparaties habits van personen, Handmatig sorteren, kleurbalk in Maand)
- Habit bewerken: Opslaan werkt altijd als je alleen dagen, tijden, Doel, categorie of map aanpast. De controle op een dubbele naam
  geldt alleen als je de naam verandert, en die melding staat nu in het venster zelf.
- Geen dubbele habits meer in Habits via de boekjesknop:
  - kies je bij een persoon een habit die al in Habits staat, dan hoort die habit in Habits bij de kopie van de persoon (de knop toont "uit Habits halen");
  - staat er al een habit met dezelfde naam in Habits, dan maakt de boekjesknop geen tweede exemplaar;
  - Ongedaan maken zet nooit een tweede exemplaar terug.
  Bewerken past altijd de bestaande habit aan (zelfde id); de habit bij de persoon en die in Habits blijven onafhankelijk.
- Sorteren: nieuwe keuze "Handmatig" in Habits en Inspiratie. De volgorde die je zag blijft staan; daarna versleep je zelf
  (habits binnen hun map, personen in de lijst).
- Maand: een balk in de kleur van de map achter de naam van de habit, over de hele breedte. De dagen zelf krijgen die kleur alleen als ze afgevinkt zijn.

## Versie 5.1 (compacte menu's en kopregels)
- Habit bewerken, mapkeuze: een klein menu direct onder de knop "Map:" in plaats van een bijna schermvullende lijst.
  - Geen gekleurde balken en geen rondjes meer; de gekozen map heeft een lichte groene tint en een vinkje, de tekst blijft normaal.
  - "Ongesorteerd" staat altijd bovenaan, in lichtere tekst, met een dun lijntje eronder, en blijft staan als je door de mappen scrolt.
  - Hoogstens 6,5 rij hoog; meer mappen scrollen binnen het menu. Is er onder de knop te weinig ruimte, dan opent het menu naar boven of wordt het kleiner.
  - Meer dan 10 mappen: een klein zoekveld "Zoek map" bovenaan. Een heel lange mapnaam wordt afgekapt met "…".
- Habits: sorteren is een icoon tussen de zoekbalk en "Nieuwe map". De aparte rij met "Nieuwste" is weg.
  Een groen stipje op het icoon laat zien dat er niet op "Nieuwste" gesorteerd wordt.
- Inspiratie: zoekbalk, sorteericoon en een ronde groene plusknop in één kopregel. De grote kaart "Persoon toevoegen" en de rij "Nieuwste" zijn weg.
  Zonder personen staat er alleen: "Nog geen personen. Tik op de plus om er een toe te voegen."
- De uitleg onder de kopregel (in Habits en in Inspiratie) verschijnt alleen de eerste 5 keer dat je het scherm opent. De tellers staan op het toestel, niet in je habitgegevens.

## Versie 5.0 (nieuw uiterlijk tabbladen en datumbalk, reparaties)
- Tabbladen: onderstreepte stijl zonder vlak. Onder het gekozen tabblad staat een groen balkje (28×3 dp) dat bij wisselen meeschuift.
  Onder de hele rij loopt een dunne lijn; tussen de tabbladen staan korte streepjes. Inspiratie is iets breder (1,3×). Volgorde, namen en werking zijn ongewijzigd.
- Mijn dag: de datumknop is een pil (zoals de mapetiketten) met de vertrouwde beige kleur. De pijltjes zijn de dunne tekens ‹ en ›, zonder tikanimatie.
- Habit bewerken: opslaan van een habit bij een persoon gaf ten onrechte "Er bestaat al een habit met die naam". Opslaan werkt nu, met en zonder
  wijzigingen, en maakt geen kopie. De controle op dubbele namen kijkt alleen binnen dezelfde lijst (Habits of de habits van die persoon).
- Habit bewerken: het mapmenu is compact, zonder rondjes; de gekozen map heeft een vinkje.
- Taken: geen drukanimatie meer op de plusknop.
- Slepen in Dag, Habits en Inspiratie: geen schaduw en geen beige vlak meer, de habit schuift gewoon mee.
- Teksten van de personen in beide talen nagelopen: de omschrijving bij Murakami en Gandhi is verduidelijkt.

## Versie 4.9.1 (aanvullingen op 4.9)
- Inspiratie: bij een habit die in Habits staat en ingepland is, staat nu "Op je planning" ("On your schedule").
- Tabbladen: Dag, Habits, Inspiratie en Maand zijn even breed en vullen samen de hele breedte. Het gekozen tabje loopt over het hele tabblad.
  Op een smal scherm met grote letters worden tussenruimte en letters iets kleiner, zodat de namen volledig leesbaar blijven.
- Mijn dag: de datumnavigatie gebruikt nu de teksttekens < en > (geen pijlen).
- Taken: verwijderen (vegen of prullenbak) gaat direct, zonder melding of Ongedaan maken.
- Instellingen: de testregel "Habits met dezelfde naam (niet samengevoegd)" is weg.
- Sorteren: in Habits én Inspiratie een compacte knop helemaal rechts boven de lijst (zonder label "Sorteren op"), met
  Naam (A–Z), Naam (Z–A), Nieuwste en Oudste. In Inspiratie zet Nieuwste (standaard) je eigen personen bovenaan, daarna de
  bekende personen in de vaste volgorde; die keuze wordt apart onthouden. Personen slepen om te ordenen is daardoor vervallen.
- Ongesorteerd: de kop en het mapicoon zijn half doorzichtig (de map is niet te bewerken of te verslepen); naam, aantal en habits blijven normaal.
- Nieuwe bekende persoon: Charles Babbage, met drie habits en aanbevolen dagen en tijden.

## Versie 4.9 (nieuwe tabnamen, sorteren, zelfstandige kopieën)
- Tabbladen: "Te doen" heet nu "Dag" ("Day"), "Inspiratie" heet nu "Habits" en "Dagritmes" heet nu "Inspiratie" ("Inspiration").
- Dag: datumnavigatie ← [Vandaag] →. De datumknop opent de datumkiezer, de pijltjes gaan een dag terug of vooruit; vegen blijft werken.
  De knop terug naar vandaag is compact: alleen ↻ (de schermlezer zegt "Terug naar vandaag").
- Dag: taken (to-do's) bewerk en verwijder je nu ook door te vegen: → bewerken, ← verwijderen (met Ongedaan maken).
- Habits: "Sorteren op" met een compacte keuzeknop: Naam (A–Z), Naam (Z–A), Nieuwste en Oudste. De keuze geldt meteen en wordt
  onthouden. "Handmatig" is vervallen; lang indrukken en slepen dient alleen nog om een habit in een andere map te zetten.
- Habits: de map "Ongesorteerd" heeft geen rand meer.
- Maand: de vakjes hebben de kleur van de map van de habit, en er is meer ruimte tussen de naam en de telling.
- Inspiratie (bekende personen): onder naam en rol staan alleen nog de habits, niet meer het dagschema met tijden (dat blijft wel bewaard).
  De habits hebben aanbevolen dagen en tijden, zodat ze na toevoegen meteen klaar zijn om in te plannen.
- Inspiratie: met het boekjesicoon met + zet je een zelfstandige kopie in Habits. Wijzigen of verwijderen van de kopie raakt de habit
  bij de persoon niet, en andersom. Een habit uit Habits kiezen bij een persoon geeft die persoon ook een eigen kopie.
  Bestaande gedeelde habits worden bij de eerste start eenmalig gesplitst; planning en afvinkgeschiedenis blijven bij de habit in Habits.
- Inspiratie: habits bij een persoon bewerk en verwijder je door te vegen (→ bewerken, ← verwijderen, met Ongedaan maken).
- Inspiratie: de zoekbalk schuift bij het zoeken naar boven en blijft daar staan, ook als er weinig treffers zijn.
- Geen tikanimaties meer op de quoteknop, het tandwiel en in de tabbladen Habits en Inspiratie.
- Het quotevak is iets minder hoog, en onderaan het scherm staat geen vaste beige strook meer: de inhoud loopt door tot onder de navigatiebalk.

## Versie 4.8 (Dagritmes, spraak, Dalí en Kafka)
- Dagritmes: een habit die je bij een persoon kiest via "Habit toevoegen" (de + in de lijst) komt bovenaan "Ongesorteerd" in Inspiratie.
- Dagritmes: een opengeklapte persoon blijft open als je naar een ander tabblad gaat en terugkomt.
- Inspiratie: verwijder je een habit die bij een persoon hoort, dan gaat hij alleen uit Inspiratie (en uit de planning). Bij de persoon
  blijft hij staan, weer met het boekjesicoon met +. Ongedaan maken kan. Habits zonder persoon worden zoals altijd echt verwijderd.
- Spraak: opnieuw op de microfoon drukken laat het vorige ingesproken resultaat verdwijnen; zelf getypte tekst blijft staan.
- "Neem een middagrust" heet nu "Doe een powernap" ("Take a power nap").
- Nieuwe bekende personen: Salvador Dalí en Franz Kafka, met dagschema (met bron) en drie habits elk.
- Engels: "put it on Today" is "put it in your schedule" geworden, en "on Today" is "in your schedule".

## Versie 4.7 (365 quotes, vast quotevak, tabbladstreepjes)
- 365 quotes in vier categorieën: Motivatie & inspiratie (105), Gewoontes & consistentie (90), Discipline & doorzetten (75)
  en Vooruitgang & persoonlijke groei (95). Alle bestaande quotes zijn behouden; de eigen verzameling van Techpainter is erin opgenomen.
  Nieuwe quotes alleen met controleerbare bron (veld `source`); twijfelachtige toeschrijvingen zijn weggelaten of verbeterd.
- Het quotevak heeft een vaste maat: altijd zo hoog als de langste quote (met auteur) op deze schermbreedte, in deze taal en
  lettergrootte. Wisselen van quote laat niets meer verspringen.
- Tabbladen: het gekozen tabje is weer precies zo breed als zijn tabblad. Het streepje zit in de bestaande ruimte van 1dp tussen
  de tabbladen, midden tussen de teksten en verticaal op de tekstregel, in de kleur van het tabje; naast het gekozen tabje
  wordt het niet getekend. Maten en tussenruimtes zijn ongewijzigd.
- Dagritmes: het boekjesicoon (+/−) is groter (40dp binnen hetzelfde aanraakvlak van 48dp).

## Versie 4.6 (thema, tabbladen, bibliotheekknop)
- Weergave "Auto" volgt nu de donkere modus van Android (en blijft donker bij de zuinige stand); eerder alleen de zuinige stand.
- De streepjes tussen de tabbladen hebben de kleur van het tabje; het gekozen tabje is iets breder en loopt eroverheen, zodat ze erin oplossen.
- Dagritmes: de grote +/− bij habits van personen is vervangen door een boekjesicoon met daaronder een klein + of −
  (in Inspiratie zetten of eruit halen), zodat het niet lijkt alsof de habit al op je dagschema komt.
- De oude webversie (`web/`) is verwijderd.

## Versie 4.5 (schoonheidsfoutjes en quoteknop)
- Te doen: groepskoppen (Gepland, Ongepland, Taken, Archief) en tabbladen klappen of wisselen zonder tikanimatie.
- Habits die je in Dagritmes met + in Inspiratie zet, komen bovenaan in "Ongesorteerd", net als nieuwe habits.
- Slepen in Ongepland en Taken: het neerzetlijntje staat bij de vinger, ook als regels half buiten beeld vallen (eerder werden afgeknipte schermvakken gebruikt).
- Subtiel streepje tussen de tabbladnamen.
- De voortgangsbalk staat tussen de filtertrechter en de cijfers, op één regel.
- Nieuwe quoteknop (dikke aanhalingstekens) links van het tandwiel: klapt het quoteblok open met een veereffect, nog eens tikken klapt het dicht. Standaard dicht; de stand wordt bewaard.
- Tik op de quote: de oude vervaagt en de nieuwe komt er in 250 ms zacht voor in de plaats.

## Versie 4.4 (laatste puntjes)
- Habit bewerken: Doel is altijd meteen een invulveld (geen "+ Doel" meer). Het venster is nu een laag in de app zelf (geen apart
  Android-venster): met het toetsenbord open staat het bovenaan, het actieve veld schuift omhoog en Opslaan blijft zichtbaar.
- Het plusje bij Taken staat precies boven/onder de vinkrondjes.
- Nieuwe personen hebben standaard het icoon "smiley met plus" (tik = icoon kiezen).
- Mapkleuren: 15 pasteltinten; in donker dezelfde tint, duidelijk zichtbaar en met genoeg contrast voor de tekst.
- De mapkeuze in Habit bewerken toont elke map in zijn eigen kleur.

## Versie 4.3 (puntjes op de i)
- Te doen: de groepen Gepland (met tijd) en Ongepland (zonder tijd) zijn inklapbaar zoals Taken, met voortgang ("1/3") rechts van de naam.
  Lang indrukken op een kop versleept de hele groep. Taken toont nu ook "gedaan/totaal".
- Voortgang als kleine cijfers rechtsboven de voortgangsbalk (in plaats van "5 van 8 vandaag gedaan").
- Extraatje: 3 seconden de voortgangsbalk ingedrukt houden zet de regenboogmodus aan (blijft aan); nog eens 3 seconden zet hem uit.
- Tabbladen: het gekozen tabblad heeft een tabje (iets donkerder in licht, iets lichter in donker).
- Weergave: Licht / Donker / Auto als drie knoppen met icoon, met "Geselecteerd: …" eronder.
- Habit bewerken: "+ Doel" zet de cursor meteen in het veld; het venster krimpt boven het toetsenbord zodat Opslaan zichtbaar blijft.
- Inspiratie: het zoekveld schuift bij aantikken naar boven; "Nieuwe habits"; map bewerken heeft een pastelkleurkeuze
  (kleurt de map en haar habits, ook in Te doen; ook in export/import).
- Dagritmes: zoekbalk voor personen (naam en omschrijving) onder "Persoon toevoegen".

## Versie 4.2 (afwerking)
- Nieuwe map: het veld heet "Map naam".
- Inspreken: een punt aan het eind van de herkende tekst valt weg.
- Taken: het plusje staat rechts naast de kop "Taken"; Opslaan blijft bij een nieuwe taak boven het toetsenbord
  (opnieuw in beeld gebracht bij elke stap van het opschuivende toetsenbord).
- Archief: icoon (archiefdoos) in plaats van het woord; terugzetten met een klein archiefdoosje met pijl omhoog.
- De vier tabbladen staan vast (niet meer horizontaal scrollbaar); past het niet, dan worden tussenruimte en tekst iets kleiner.

## Versie 4.1 (verbeteringen en bugfixes)
- Te doen: tik op de tijd van een habit om hem voor die dag te wijzigen (vandaag of later). De standaardtijd in Inspiratie blijft gelijk;
  de volgende dag geldt weer de standaardtijd. Meldingen volgen de tijd van die dag. Bewaard als `dayTimes` (ook in export/import).
- Meldingen tonen alleen de naam van de habit (geen extra zin meer).
- Toetsenbord: het scrollgebied eindigt nu boven het toetsenbord en elk invoerveld (met de knoppen eronder) schuift volledig in beeld.
- Taken: het plusje is alleen een icoon en verdwijnt als Taken is ingeklapt. Taken hebben dezelfde achtergrond als habits.
- Slepen: de lijst scrolt rustig mee bij de boven- en onderrand (habits zonder tijd, taken, hele blokken). Het lijntje en de
  neerzetplek komen uit één berekening en kloppen ook tijdens meescrollen.
- App-ID `app.crosshabit` (zie Installeren voor het overzetten van gegevens); exportbestand heet nu `crosshabit-….json`.

## Versie 4.0 (CrossHabit: Taken, spraak, afwerking)
- Appnaam CrossHabit overal (launcher, meldingen), nieuw app-icoon (adaptief, met monochroom icoon voor themed icons).
- Taken / To-do's in Te doen: eenmalige taken, toevoegen op de plek onder de laatste taak, tik op tekst = bewerken
  (met prullenbak in het veld), tik op rondje = afvinken, lang indrukken = slepen. In- en uitklapbaar, met Archief.
  Elke nieuwe dag gaan de taken van eerdere dagen naar het Archief; terugzetten kan per taak.
- Te doen bestaat uit drie blokken (met tijd, zonder tijd, Taken) die je als geheel versleept.
- Bovenbalk: stemmingssmileys en hun meldingen weg; tandwiel rechtsboven opent Instellingen.
- Geen meldingskaartjes meer in de app; Over 1 uur in plaats van 30 min; Annuleer geldt voor de rest van de dag.
- Habits in het huidige uur staan vetgedrukt (alleen vandaag, niet als ze gedaan zijn).
- Emoji-kiezer volgt het thema van de app (koppen en iconen wit in donker, zwart in beige).
- Microfoon in alle tekstvelden (Android-spraakherkenning, Nederlands of Engels); de tekst komt erachter en wordt niet vanzelf opgeslagen.
- Opslaan bij Habit bewerken blijft in beeld, ook bij grote letters (Annuleren schuift dan naar een eigen regel).

## Versie 3.10 (bugfixes)
- Icoonkiezer: schermvullend venster in plaats van een uitschuifblad, zodat de lijst zelf scrolt en ook de onderste emoji's te kiezen zijn. Sluiten met ✕ of de terugknop.
- Habit bewerken: het venster krimpt boven het toetsenbord; alleen de velden scrollen, Opslaan en Annuleren blijven altijd zichtbaar.

## Versie 3.9 (laatste puntjes)
- Het tabblad "Vandaag" heet nu "Te doen".
- "Over 30 min": in Te doen staat de regel die dag tijdelijk op de nieuwe tijd (en schuift in het kader mee). De melding komt ook echt: exacte wekker via USE_EXACT_ALARM (Android 13+), en anders een wekker die ook in diepe slaap afgaat.
- Icoonkiezer (Instellingen en Dagritmes): blad met vaste hoogte, ruimte voor de navigatiebalk en scrollen in de kiezer gaat voor slepen van het blad, zodat ook de onderste emoji's helemaal te zien zijn.
- Dagritmes: "Geen icoon" kiezen kan nu ook; dan toont de knop de smiley met plusje.
- De datum bovenaan heeft een achtergrondje (iets donkerder in beige, iets lichter in donker), afgeronde hoeken en geen rand.

## Versie 3.8 (Vandaag: kader met tijden)
- Habits met een tijdstip staan samen in één kader (hoeken 16dp, lijn 1,5dp in de accentkleur op 40% dekking, dun lijntje tussen de rijen), op tijd gesorteerd. Niet versleepbaar; lang indrukken doet niets. Het kader verschijnt alleen als er habits met tijd zijn.
- Habits zonder tijdstip staan boven of onder het kader (20dp ruimte). Lang indrukken tilt de rij op; slepen kan naar boven of onder het kader, nooit ertussen. Een lijntje toont de neerzetplek, bij neerzetten volgt een lichte trilling. Plek (boven/onder) en volgorde gelden voor alle dagen. Bestaande habits zonder tijdstip komen onder het kader als er in de lijst een habit met tijd vóór stond, anders erboven.
- Op de plek van het tijdstip staat bij habits zonder tijdstip een klokje met een plusje (20dp, raakvlak 48dp, "Tijd toevoegen"); een tik opent de tijdkiezer.

## Versie 3.7 (datum en dagkeuze)
- Bovenbalk: links de gekozen dag op één regel ("Vandaag", "Gisteren", "Morgen", anders "wo 2 dec", met jaartal buiten dit jaar). Tik = datumkiezer (snel naar maand of jaar), vegen over de balk = vorige of volgende dag.
- Chip "↻ Vandaag" (Terug naar vandaag) direct rechts van de datum, alleen als je een andere dag bekijkt; op een smal scherm of met grote letters op een eigen rij.
- Vandaag volgt de gekozen dag. Afvinken per habit, per tijdstip en per datum (bestaande afvinkingen blijven). Een habit verschijnt vanaf de dag dat hij op Vandaag is gezet; bestaande habits vanaf de eerste afvinking. Wat op een dag is afgevinkt, blijft op die dag zichtbaar.
- Verleden: afvinken mag, met de hint "Je bewerkt 30 november". Toekomst: alleen kijken, afvinken is uitgeschakeld. De stemming hoort bij de gekozen dag.
- Vandaag toont alleen de handgeschreven namen, geen Doel meer.
- Standaardhabits: de korte tekst onder de naam is nu een echt Doel, te zien en te bewerken in het bewerkscherm. Bij taalwissel gaat een ongewijzigd Doel mee.

## Versie 3.6 (fase 5: afwerking)
- Bovenbalk zonder titel: de datum en de stemmingsknoppen (48dp) staan bovenaan.
- Stemmingsmelding na het kiezen van een stemming: 😔 begint met 🥰 (extra liefdevol), 😐 met 🧘 (rustig), 😊 met 🔥 (enthousiast). Minstens tien varianten per stemming, nooit dezelfde twee keer achter elkaar.
- Geluid bij "Gedaan": kort, zacht doorstreepgeluid (290 ms), volgt volume en stille modus. Uit te zetten in Instellingen › Meldingen (standaard aan). De doorstreepanimatie duurt ook 300 ms.
- Quote van de dag: 115 quotes met bekende auteur in `app/src/main/assets/quotes.json`, tussen aanhalingstekens, auteur rechtsonder. Een tik toont meteen een andere quote, nooit dezelfde twee keer achter elkaar.
- Knop Opslaan: tekstkleur uit het thema, contrast minstens 4,5:1 in beide thema's, ook uitgeschakeld en ingedrukt (nu ook getest). Afvinkrondje 48dp.

## Versie 3.5 (fase 4, aanpassingen)
- Emoji-kiezer: alleen kiezen door te tikken, geen zoekveld en geen toetsenbord meer.
- Instellingen › Categorieën: een leeg icoon toont een smiley met een plusje rechtsonder.
- Eén standaardmap "Ongesorteerd" vervangt "Overige habits" en "Nieuw toegevoegd". Nieuwe habits (uit Dagritmes en Inspiratie) komen er bovenaan in; een habit uit een map halen zet hem terug in Ongesorteerd. De map staat altijd bovenaan en is niet te verwijderen. Bestaande habits zonder map worden automatisch verplaatst.
- Vandaag en Maand: de categoriekeuze is een filtericoon (trechter) op dezelfde plek, met een chip om het filter te wissen.

## Versie 3.4 (fase 4: personen, dagritmes en bewerken)
- Habit bewerken (compact): tijden als chips (tik = wijzigen, ✕ = weg), "+ Tijd" voor meer meldingen per dag, "+ Doel" opent pas een veld als je het nodig hebt.
- Elke tijd = eigen melding en eigen regel in Vandaag, apart af te vinken. Doel klein onder de naam.
- Vandaag: tijden altijd chronologisch; habits zonder tijdstip sleep je naar elke plek en ze houden die plek. Tijdstip rechts, vinkje helemaal rechts.
- Dagritmes: veeg rechts op naam + rol = alleen naam en rol inline bewerken (✓ Bevestigen / Annuleren). Persoon toevoegen met dezelfde compacte rij; activiteiten ("+ Activiteit") en habits (Spotlight-zoeker) in de kaart zelf. Dun lijntje onder de kop.
- Iconen: één gedeelde emoji-kiezer van Android (`Emoji.kt`, EmojiPickerView in een bottom sheet) voor personen en categorieën; precies één emoji; zoeken via het emojipaneel van het toetsenbord.
- Nieuwe habit in Inspiratie: schermvullend toevoegscherm zoals de Spotlight-zoeker, zonder zoeken; komt in "Nieuw toegevoegd".

## Versie 3.3 (fase 3: mappen en habitlijst)
- Bovenaan Inspiratie één vaste rij: zoekbalk (volle breedte, filter-icoon aan het eind) en rechts het icoon "Nieuwe map".
- Categoriefilter als chip met ✕ onder de balk, alleen zolang er een filter actief is.
- Zoeken: mappen met een treffer bovenaan en open, de rest ingeklapt; mapnaam bij elke treffer. Volgorde bevroren tijdens slepen. Na wissen staat alles weer zoals het was.
- "Nieuw toegevoegd" is sleepbaar en een doel; nieuwe habits uit Inspiratie komen daarin. "Overige habits" is inklapbaar en een doel (eruit halen).
- Drop-feedback: tint, rand en lichte vergroting, ook bij ingeklapte en lege mappen.
- Habit bewerken: mapkeuze onderaan.
- Dagritmes: habits bij een persoon met vegen (→ bewerken, ← weghalen bij de persoon, met Ongedaan maken).

## Versie 3.2 (fase 2: Spotlight-zoeker)
- Habit toevoegen aan een persoon (ook bij een nieuwe persoon) opent een schermvullende zoeker (`Spotlight.kt`).
- Zoekveld en ✓ onderaan boven het toetsenbord; beste treffer vlak boven het veld, onderste rij = nieuwe habit.
- Woord voor woord, hoofdletter- en accentongevoelig; begin van de naam > begin van een woord > ergens. Treffers in de accentkleur.
- Zonder invoer: de hele bibliotheek van Inspiratie (ook habits in mappen). Na toevoegen blijft het scherm open.
- Een nieuwe habit vanuit Dagritmes komt bovenaan "Overige habits".

## Versie 3.1 (fase 1: fundament)
- Habit heeft een optioneel Doel en kan meerdere tijden per dag hebben; elk tijdstip wordt apart afgevinkt en krijgt een eigen melding.
- Oude data blijft werken: het oude tijdstip wordt de eerste tijd, oude afvinkingen horen bij die tijd.
- Maand: een dag is vol als alle tijden zijn afgevinkt, deels afgevinkt is lichter.
- Instellingen › Weergave: Automatisch (beige, donker in de zuinige stand, wisselt direct), Licht of Donker.
- Instellingen begint met Categorieën: veeg rechts = hernoemen, veeg links = verwijderen (habits krijgen Geen categorie, met Ongedaan maken).
- Gedeelde habitrij (`Components.kt`) met Doel, zonder categoriechip; alle kleuren komen uit het thema (contrast ≥ 4,5:1).

## Versie 2.0
- Habits beheer je in Inspiratie (tijdstip, weekdagen, categorie); Vandaag is een afvinklijst in handschrift.
- Meldingen volgen uit de planning: actief + tijdstip, op de weekdagen. Eén functie: `Reminders.herplanMeldingen()`.
- Categorieën, taal, pauze, test geluid en export/import staan in Instellingen.
- Lettertype Caveat (SIL Open Font License, zie `app/src/main/assets/caveat-OFL.txt`); potloodgeluid is zelf gemaakt.
