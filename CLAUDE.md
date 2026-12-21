# CrossHabit Android: werkafspraken voor Claude

CrossHabit is een rustige habit tracker voor Android. De webversie staat in `Techpainter/crosshabit-web` en loopt voor (web 5.16, Android 5.11). Wat nog niet op Android staat, staat in `docs/open-punten.md` van de webversie.
Nieuwe functies komen eerst op web en daarna, na akkoord, op Android. Gedrag en uiterlijk volgen de webversie.

Eigenaar: Techpainter (GitHub `Techpainter`). Vraag bij twijfel of iets verstandig is eerst aan hem voordat je verdergaat. Vraag altijd voordat je pusht.

## Techniek

- Kotlin met Jetpack Compose, minSdk 26, targetSdk 35. Package `app.crosshabit`.
- Het exportformaat is hetzelfde als op web; houd dat zo.
- Teksten in vijf talen (nl, en, de, fr, es), dezelfde sleutels als op web.

## Bouwen en testen

```bash
./gradlew testDebugUnitTest
./gradlew assembleRelease
```

Een release-APK wordt ondertekend met de sleutel uit `keystore/` (`habittracker.jks` en `keystore.properties`).
Die map staat in `.gitignore` en hoort nooit in Git, in een omgeving of in een setup-script. Techpainter bewaart de sleutel in zijn wachtwoordkluis.
Zonder die sleutel kan een update niet over de geïnstalleerde app heen. Controleer na het bouwen met `apksigner verify --print-certs` dat de SHA-256 gelijk is aan:
`8c3c16957deef71b589e45ff25815d972427bcc99195f7e9236776893c369463`.

## Branches en releases

- Elke versie op een eigen branch `release-x.y`; daarna samenvoegen in `main`.
- Een release op GitHub met tag `vx.y` en de APK als bijlage. De wijzigingen staan in `CHANGELOG.md`.
- `fastlane/metadata` is klaar voor F-Droid.

## Regels

- Eén commit per onderdeel van een briefing.
- Respecteer "animaties beperken".
- Geen klikanimaties of ripples.
- Geen modelnamen of andere AI-kenmerken in commits, code of documentatie.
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

## Achtergrond

Alle briefings en de open punten staan in de web-repository: `docs/briefings/` en `docs/open-punten.md`.

## Fase 4 (Android, 21 december 2026, op release-5.11)

- Velden die web in de export zet, worden gelezen en ongewijzigd teruggeschreven: `habits[].timeDays`, `folders[].paused` (ook Ongesorteerd), `persons[].iconFirst`, `tasks[].deadline`. Android gebruikt ze nog niet; dat komt met de schermen. Test: `WebFieldsTest` met een echte webexport (`web517-export.json`).
- A-06: `AppStore.save()` bouwt alleen de JSON-boom; omzetten naar tekst en wegschrijven gebeuren op de schrijfthread. Tikken in de app gaan via `saveSoon()` (samengevoegd, 300 ms); `onPause` slaat meteen op. Meldingen en achtergrondtaken gebruiken `save()`.
- A-15: `DstTest` met dezelfde zomer- en wintertijdgevallen als web (`src/core/dst.test.ts`).
- A-05: besluit van Techpainter: zo laten. Geen Android-back-up (`allowBackup=false`) en geen automatische export; zelf exporteren met de herinnering na 30 dagen.
- Lint geeft in een cloudsessie (offline) "MainActivity must extend android.app.Activity"; dat komt door de offline omgeving, niet door de code. Op GitHub draait lint gewoon.
