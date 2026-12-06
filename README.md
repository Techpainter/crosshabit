# CrossHabit

**Cross out habits. Cross your limits.**

CrossHabit is a calm, flexible habit tracker for Android. Plan habits with or without a time,
tick them off in a handwritten daily list, add one-off to-do's, and get gentle reminders —
all on your phone, without an account, ads, trackers or internet access.

<p>
  <img src="docs/screenshots/today-light.png" width="200" alt="Today">
  <img src="docs/screenshots/inspiration.png" width="200" alt="Inspiration">
  <img src="docs/screenshots/people.png" width="200" alt="Inspiration">
  <img src="docs/screenshots/month-overview.png" width="200" alt="Month">
</p>

## Features
- **Day:** today's habits in "Scheduled" and "Unscheduled" groups plus one-off to-do's; drag to reorder, tap to tick off.
- **Habits:** your habit library, organised in folders with pastel colours and sorted by name, newest or oldest.
- **Inspiration:** habits of well-known people (with recommended days and times) and your own people, sorted by name, newest or oldest.
- **Month:** overview of what you did per day.
- **Reminders:** work when the app is closed and after a reboot; "Done", "In 1 hour" and "Cancel" right in the notification.
- Quotes, dark mode, Dutch and English, voice input, export/import (JSON).

## Privacy
CrossHabit has no internet permission. All data stays on the device (export/import is a file you choose).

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
- Version history (in Dutch): [CHANGELOG.md](CHANGELOG.md).

---

### Nederlands
CrossHabit is een rustige, flexibele habit tracker voor Android: habits plannen met of zonder tijdstip, afvinken in een
handgeschreven dagoverzicht, losse taken en zachte herinneringen. Geen account, geen advertenties, geen trackers en geen internet.
