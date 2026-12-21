### English

# CrossHabit

**Cross out habits. Cross your limits.**

CrossHabit is a calm, flexible habit tracker for Android. Schedule habits with or without a set time, check them off in a handwritten-style daily list, add one-off to-dos, and receive gentle reminders. You can also discover and add habits from profiles of 16 well-known people. Everything stays on your phone — no account, ads, trackers, or internet connection required.

<p>
  <img src="docs/screenshots/today-light.png" width="200" alt="Day">
  <img src="docs/screenshots/quotes.png" width="200" alt="Quotes">
  <img src="docs/screenshots/habits-light.png" width="200" alt="Habits">
  <img src="docs/screenshots/inspiration.png" width="200" alt="Inspiration">
  <img src="docs/screenshots/month-overview.png" width="200" alt="Month">
  <img src="docs/screenshots/settings.png" width="200" alt="Settings">
  <img src="docs/screenshots/schedule-dark.png" width="200" alt="Schedule in dark mode">
  <img src="docs/screenshots/habits-dark.png" width="200" alt="Habits in dark mode">
</p>

## Features
- **Day:** today's habits in "Scheduled" and "Unscheduled" groups plus one-off to-do's; drag to reorder, tap to cross out.
- **Habits:** your habit library, organised in folders with pastel colours and sorted by name, newest or oldest.
- **Inspiration:** habits of well-known people (with recommended days and times) and your own people, sorted by surname, newest or oldest.
- **Month:** overview of what you did per day. Also check off habits here.
- **Languages:** 5 languages: Nederlands, English, Deutsch, Français, Español.
- **Reminders:** work when the app is closed and after a reboot; "Done", "In 1 hour" and "Cancel" right in the notification.
- **Dark mode:** when you prefer a dark instead of light interface.
- Quotes, voice input, restore preset settings, change font and size of schedule overview, encrypted versleutelde export/import (JSON).

## Privacy
CrossHabit has no internet permission. All data stays on the device (export/import is a file you choose).

Voice input (the microphone in a text field) uses Android's built-in speech recognition. CrossHabit itself sends nothing and keeps no audio, but the speech service on your phone (usually Google) probably processes the recording, possibly online. If you don't want that, type instead, or choose offline speech recognition in your phone's settings.

Calendar (optional, from 5.12): if you turn on "Show appointments in Day" in Settings, CrossHabit asks for permission to read the calendars on your phone and shows your appointments in Day. It only reads them, never changes them, and nothing goes into the export. Turn it off in Settings or take the permission away in Android's settings.

There is no automatic backup (Android backup is turned off). Export your data to keep it: exports are password-encrypted by default (PBKDF2-SHA256, 600,000 iterations, AES-256-GCM); an unencrypted export is only possible after a warning. The app reminds you after 30 days without an export.

## Building
Requirements: JDK 17 or newer, Android SDK 35.

```bash
./gradlew :app:assembleRelease
```

Without a signing key the release APK is built unsigned. Tests (logic and Robolectric UI tests):

```bash
./gradlew :app:testDebugUnitTest
```

## License
- Code: GNU General Public License v3.0, see [LICENSE](LICENSE).
- Font Caveat: SIL Open Font License 1.1, see [app/src/main/assets/caveat-OFL.txt](app/src/main/assets/caveat-OFL.txt).
- Avatars: CC0 1.0, removed on request, see [AVATARS-LICENSE.md](AVATARS-LICENSE.md).
- CrossHabit is an unofficial inspiration tool and has no ties to the people depicted, their heirs, foundations or companies.
- Version history (in Dutch): [CHANGELOG.md](CHANGELOG.md).

---

### Nederlands

# CrossHabit

**Streep gewoontes door. Overschrijd je grenzen.**

CrossHabit is een rustige, flexibele habit tracker voor Android. Plan gewoontes met of zonder vast tijdstip, vink ze af in een dagelijkse lijst in handschrift-stijl, voeg losse taken toe en ontvang zachte herinneringen. Je kunt ook habits ontdekken en toevoegen uit de profielen van bekende mensen. Alles blijft op je telefoon — geen account, advertenties, trackers of internetverbinding nodig.

<p>
  <img src="docs/screenshots/today-light.png" width="200" alt="Dag">
  <img src="docs/screenshots/quotes.png" width="200" alt="Citaten">
  <img src="docs/screenshots/habits-light.png" width="200" alt="Habits">
  <img src="docs/screenshots/inspiration.png" width="200" alt="Inspiratie">
  <img src="docs/screenshots/month-overview.png" width="200" alt="Maand">
  <img src="docs/screenshots/settings.png" width="200" alt="Instellingen">
  <img src="docs/screenshots/schedule-dark.png" width="200" alt="Planning in donkere modus">
  <img src="docs/screenshots/habits-dark.png" width="200" alt="Habits in donkere modus">
</p>

## Functies
- **Dag:** de gewoontes van vandaag in de groepen "Gepland" en "Ongepland", plus losse taken; sleep om te herschikken, tik om ze door te strepen.
- **Habits:** je bibliotheek met gewoontes, georganiseerd in mappen met pastelkleuren en gesorteerd op naam, nieuwste of oudste of eigen volgorde.
- **Inspiratie:** gewoontes van 16 bekende mensen (met aanbevolen dagen en tijden) en je eigen personen, o.a. gesorteerd op achternaam.
- **Maand:** overzicht van wat je per dag hebt gedaan en ook hier afvinkbaar.
- **Talen:** 5 talen: Nederlands, English, Deutsch, Français, Español.
- **Herinneringen:** werken als de app gesloten is en na een herstart; "Klaar", "Over 1 uur" en "Annuleren" direct in de melding.
- **Donkere modus:** voor als je liever een donkere dan een lichte interface hebt.
- Citaten, spraakinvoer, vooraf ingestelde instellingen herstellen, verander font en grootte van het dag overzicht, export/import (JSON).

## Privacy
CrossHabit heeft geen internetrechten. Alle gegevens blijven op het apparaat (export/import is een bestand dat je zelf kiest).

Spraakinvoer (de microfoon in een invoerveld) gebruikt de ingebouwde spraakherkenning van Android. CrossHabit stuurt zelf niets en bewaart geen geluid, maar de spraakdienst op je telefoon (meestal Google) verwerkt de opname waarschijnlijk, mogelijk online. Wil je dat niet, typ dan, of kies offline spraakherkenning in de instellingen van je telefoon.

Agenda (optioneel, vanaf 5.12): zet je in Instellingen "Afspraken tonen in Dag" aan, dan vraagt CrossHabit toestemming om de agenda's op je telefoon te lezen en staan je afspraken in Dag. De app leest ze alleen, wijzigt niets, en er gaat niets mee in de export. Zet het uit in Instellingen of trek de toestemming in bij de instellingen van Android.

Er is geen automatische back-up (de Android-back-up staat uit). Exporteer je gegevens om ze te bewaren: een export is standaard versleuteld met een wachtwoord (PBKDF2-SHA256, 600.000 iteraties, AES-256-GCM); onversleuteld exporteren kan alleen na een waarschuwing. Na 30 dagen zonder export krijg je een herinnering.

## Bouwen
Vereisten: JDK 17 of nieuwer, Android SDK 35.

```bash
./gradlew :app:assembleRelease
```

Zonder ondertekeningssleutel wordt de release-APK ongetekend gebouwd. Tests (logica en Robolectric UI-tests):

```bash
./gradlew :app:testDebugUnitTest
```

## Licentie
- Code: GNU General Public License v3.0, zie [LICENSE](LICENSE).
- Lettertype Caveat: SIL Open Font License 1.1, zie [app/src/main/assets/caveat-OFL.txt](app/src/main/assets/caveat-OFL.txt).
- Avatars: CC0 1.0, verwijderen op verzoek, zie [AVATARS-LICENSE.md](AVATARS-LICENSE.md).
- CrossHabit is een onofficiële inspiratietool, zonder banden met de afgebeelde personen, hun nabestaanden, stichtingen of bedrijven.
- Versiegeschiedenis (in het Nederlands): [CHANGELOG.md](CHANGELOG.md).

