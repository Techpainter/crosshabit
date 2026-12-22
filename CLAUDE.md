# CrossHabit Android: werkafspraken voor Claude

CrossHabit is een rustige habit tracker voor Android. De webversie staat in `Techpainter/crosshabit-web` en loopt voor. Android 5.12 staat op `main` (21 december 2026); 5.13 staat klaar op `release-5.13` (22 december 2026); wat nog niet op Android staat, staat in `docs/open-punten.md`.
Nieuwe functies komen eerst op web en daarna, na akkoord, op Android. Gedrag en uiterlijk volgen de webversie.

Eigenaar: Techpainter (GitHub `Techpainter`). Vraag bij twijfel of iets verstandig is eerst aan hem voordat je verdergaat. Vraag altijd voordat je pusht.

## Techniek

- Kotlin met Jetpack Compose, minSdk 26, targetSdk 35. Package `app.crosshabit`.
- Het exportformaat is hetzelfde als op web; houd dat zo.
- Teksten in vijf talen (nl, en, de, fr, es), dezelfde sleutels als op web.

## Bouwen en testen

```bash
./gradlew testDebugUnitTest lintDebug
./gradlew assembleRelease
```

- Draai voor elke commit de unit- en UI-tests (Robolectric) en lint. GitHub draait hetzelfde bij elke push (`.github/workflows/ci.yml`).
- Geeft Maven Central op GitHub een 429-fout, start de job dan opnieuw. Gebeurt dat vaak, wijs de build dan naar Google's kopie van Maven Central.
- In een cloudsessie werken de Robolectric-tests als `maven-central.storage-download.googleapis.com` bereikbaar is (ook als `robolectric.dependency.repo.url`).

Een release-APK wordt ondertekend met de sleutel uit `keystore/` (`habittracker.jks` en `keystore.properties`).
Die map staat in `.gitignore` en hoort nooit in Git, in een omgeving of in een setup-script. Techpainter bewaart de sleutel in zijn wachtwoordkluis.
Zonder die sleutel kan een update niet over de geïnstalleerde app heen. Controleer na het bouwen met `apksigner verify --print-certs` dat de SHA-256 gelijk is aan:
`8c3c16957deef71b589e45ff25815d972427bcc99195f7e9236776893c369463`.

## Branches en releases

- Elke versie op een eigen branch `release-x.y`; daarna samenvoegen in `main`. Samenvoegen en uitbrengen alleen na akkoord.
- Een release op GitHub met tag `vx.y` en de APK als bijlage. De wijzigingen staan in `CHANGELOG.md`, de korte teksten in `fastlane/metadata/android/*/changelogs/`.
- `fastlane/metadata` is klaar voor F-Droid.
- Planning: 5.11 = gegevens veiliger, filter Actief en Gepauzeerd, avatars (samen met web 5.16). 5.12 = de schermen zoals web en afspraken uit de agenda van het toestel. 5.13 = alles van web sinds 16 december, met de achtergrondfoto's van bekende personen (staand, ongeveer 14 MB; geen apart licentiebestand nodig) en een lokale agenda (.ics).

## Afbeeldingen en licenties

- Avatars: 502 rolmodellen in `app/src/main/assets/avatars/`, 192 px, vierkant (de cirkel komt van het knippen in de app). De koppeling op naam staat in `app/src/main/resources/avatars.json`; web gebruikt dezelfde bestanden en namen. Een nieuwe of vervangen avatar komt in beide apps tegelijk.
- Maak zelf geen nieuwe avatars of portretten; gebruik alleen wat Techpainter aanlevert. Laat hem eerst een contactsheet zien.
- Licentie van de avatars: CC0, gemaakt met Google Gemini, verwijderen op verzoek (`AVATARS-LICENSE.md`, op `release-5.11`).
- Geen logo's, merken, emblemen, beschermde figuren of kopieën van kunstwerken in avatars en achtergronden. Een lijst met avatars die daarom opnieuw gemaakt worden, staat klaar; de nieuwe vervangen de oude onder dezelfde bestandsnaam.
- Achtergrondfoto's van bekende personen staan sinds 5.13 in de app (`app/src/main/assets/backgrounds/`, alleen staand; liggend alleen op web). Haruki Murakami is de enige levende persoon met een achtergrond.

## Regels

- Eén commit per onderdeel van een briefing.
- Respecteer "animaties beperken".
- Geen klikanimaties of ripples.
- Geen modelnamen of andere AI-kenmerken in commits, code of documentatie.
- Commits en publicaties altijd op naam van de eigenaar: `git -c user.name=Techpainter -c user.email=Techpainter@users.noreply.github.com commit ...`. Geen andere auteur en geen `Co-Authored-By`- of sessieregels in de commitboodschap.
- Teksten in de app: kort en duidelijk, zonder gedachtestreepjes.

## Werkwijze en verslag

- Teksten in vijf talen: bewerk de JSON-bestanden in `app/src/main/resources/i18n/` met de hand. Er zijn geen hulpscripts in de repository.
- Er is geen vaste set testgegevens in de repository; maak die zelf.
- Stuur geen persoonlijke gegevens van de eigenaar naar externe diensten.
- Geen concept-pull-requests.

- Noem na elk onderdeel wat er veranderd is en welke tests echt gedraaid zijn.
- Wijk je af van een briefing, zeg dat dan en waarom.

## Ontwerpkeuzes die nergens in een briefing staan

- Er is geen label "Inschatting" meer (21 december); de ingeschatte dagen staan alleen in `famous-days.json` en de documentatie.
- Plakken in Habits: een habit met een naam die al bestaat, wordt niet nog eens toegevoegd.
- Plakken herkent alleen uitgeschreven dagen, geen afkortingen als "ma-vr" ("do" zou botsen met het Engelse woord).
- De balk van Leef vandaag als verdwijnt in Dag als je een andere dag bekijkt.
- Zet je bij een persoon de schakelaar Leef vandaag als uit, dan verdwijnt ook de knop "Leef als [naam]" in Dag.
- De kopjes Gepland, Ongepland, Gedaan en To-do's hebben geen balkje erachter.
- Schakelaars in Instellingen zijn 44 bij 26 en hebben de accentkleur.
- In het Nederlands heet de knop ook "Reset app", net als in het Engels.
- Habits-filter: onder "Alles" staan "Actief" (ingepland met de plus en niet in een gepauzeerde categorie) en "Gepauzeerd" (in een gepauzeerde categorie, ook als hij ingepland is). Eén van de twee tegelijk; nog eens kiezen zet hem uit. Werkt samen met de categorie, krijgt een chip met ✕, en "Alles" wist ook deze keuze. Alleen in Habits, niet in Maand of Dag.
- Avatar van een persoon: eigen foto gaat voor, dan de aangeleverde avatar bij de naam, dan het icoon, dan de initialen. Ook in de zoeklijst van rolmodellen en in de balk van Leef vandaag als.
- De avatar in de balk van Leef vandaag als is op web 64 (was 58). Groter niet: de bestanden zijn 192 px. Android volgt dit nog.
- Importeren is ongedaan te maken (de vorige gegevens worden apart bewaard tot de volgende start); bestanden groter dan 20 MB worden geweigerd.

## Achtergrond

Alle briefings en de open punten staan in de web-repository: `docs/briefings/` en `docs/open-punten.md`.

## Fase 4 (Android, 21 december 2026, op release-5.11)

- Velden die web in de export zet, worden gelezen en ongewijzigd teruggeschreven: `habits[].timeDays`, `folders[].paused` (ook Ongesorteerd), `persons[].iconFirst`, `tasks[].deadline`. Android gebruikt ze nog niet; dat komt met de schermen. Test: `WebFieldsTest` met een echte webexport (`web517-export.json`).
- A-06: `AppStore.save()` bouwt alleen de JSON-boom; omzetten naar tekst en wegschrijven gebeuren op de schrijfthread. Tikken in de app gaan via `saveSoon()` (samengevoegd, 300 ms); `onPause` slaat meteen op. Meldingen en achtergrondtaken gebruiken `save()`.
- A-15: `DstTest` met dezelfde zomer- en wintertijdgevallen als web (`src/core/dst.test.ts`).
- A-05: besluit van Techpainter: zo laten. Geen Android-back-up (`allowBackup=false`) en geen automatische export; zelf exporteren met de herinnering na 30 dagen.
- Lint geeft in een cloudsessie (offline) "MainActivity must extend android.app.Activity"; dat komt door de offline omgeving, niet door de code. Op GitHub draait lint gewoon.

## 5.12 (Android, 21 december 2026)

- Agenda: `Agenda.kt` leest CalendarContract.Instances (READ_CALENDAR), alleen lezen, live via een ContentObserver. Aan of uit per toestel (`device-ui`, sleutel `flag-agenda-on`), niet in de export. Op web gebeurt dit met een .ics-bestand.
- Pauzeren gaat per map (`folders[].paused`), ook Ongesorteerd; `isPausedHabit` kijkt niet meer naar categorieën. Categorieën staan niet meer in Instellingen.
- Habits: `HabitSearch.kt` (één zoek- en toevoegveld), `HabitCard.kt` (de nieuwe kaart). Instellingen: groepen die je openklapt (`SettingsGroups`); in de tests staan ze allemaal open (`allOpen`).
- Teksten die op web anders zijn, zijn overgenomen (o.a. Voortgang, To-do's). Alleen-Android: `agenda_android_*`.

## 5.13 (Android, 22 december 2026, op release-5.13)

- Alles van web sinds 16 december, scherm voor scherm vergeleken met screenshots naast elkaar; de lijst staat in `docs/pariteit.md`.
- Testversie: de debugbouw heet `app.crosshabit.test` ("CrossHabit test") en staat naast de gewone app.
- Agenda: ook een lokaal .ics-bestand of een map (`Agenda.icsSource`), naast CalendarContract.
- Achtergronden: `Backdrop.kt` en `FamousBg.kt` (staande reeks, dezelfde bestanden als web), klok op de minuut gedeeld met de persoonskaart.
- Kaarten: `glassCard` tekent een strak schaduwrandje (`cardShadow`, gelijk aan web 0 2px 3px -1px); het verloop (`sheenHi`, `sheenLo`, `plainLo`) is subtieler.
- Instellingen: groepen Meldingen en Agenda apart; `InfoPanel` voor de vlakken in Meldingen; `BgPreview` bij Transparantie.
- Screenshots naast web: `ParityShots.kt` schrijft naar `app/build/parity/`.

