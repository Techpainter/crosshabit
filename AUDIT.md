# CrossHabit – auditrapport

Datum: 10 december 2026 · Uitgevoerd met Claude Code volgens *crosshabit-audit-instructie 10 dec 2026*.
Er is **geen productiecode gewijzigd**. Reproducerende tests staan in `audit/android/` (deze repository) en `audit/web/` (crosshabit-web), buiten de gewone testsuites.

## 1. Samenvatting

Getest: Android 5.7 (unit-tests, lint, release-build, Robolectric-reproducties) en de webversie (vitest, build, `npm audit`, vitest-reproducties, de live site in headless Chromium), plus prestaties met 5000 afvinkingen.
Beide apps bouwen en alle bestaande tests slagen (Android 267/267, web 128/128). De live site werkt ook offline, maakt geen externe verzoeken, en `gh-pages` is gelijk aan `main`.

De drie belangrijkste bevindingen:
1. **Gegevensverlies bij beschadigde of onbekende opslag** (hoog). Android crasht bij kapotte JSON (AUD-001) en overschrijft data bij een onbekende versie (AUD-002). Web overschrijft in beide gevallen stil met standaardinhoud (AUD-003).
2. **`android:allowBackup="true"`** (hoog, AUD-004). Dit staat haaks op het besluit "geen automatische back-up" en op de belofte in de README dat alles op het apparaat blijft.
3. **De versleutelde export (sectie 3a) bestaat nog niet** (hoog als eis, AUD-005). Exports zijn platte JSON met een tijdstempel. G13–G18 zijn daarom niet te controleren.

## 2. Omgeving

| Onderdeel | Versie |
|---|---|
| Besturingssysteem | Linux 6.18 (cloudcontainer), 4 × Intel Xeon 2,3 GHz |
| JDK | OpenJDK 21.0.13 |
| Gradle / AGP / Kotlin | 8.14.3 / 8.7.3 / 2.0.21 |
| Android SDK | platform 35, build-tools 34.0.0 en 35.0.0; minSdk 26, targetSdk 35 |
| Robolectric / Compose BOM | 4.14.1 / 2024.12.01 |
| Node / npm | 22.23.5 / 10.9.9 |
| Vite / Vitest / TypeScript / Preact | 6.x / 2.1.9 / 5.8 / 10.26 |
| Playwright (Chromium) | 1.63.0 |
| Commits | Android `Techpainter/crosshabit` main `4e3d1d1`; web `tkelder/crosshabit-web` main `edd77fd`, gh-pages `e463fc4` |

Afwijkingen van de instructie:
- Android is een git-repository met volledige geschiedenis, geen zip.
- Web is een volledige git-geschiedenis, niet één commit.

## 3. Versies en geschiedenis

| Bron | Versie |
|---|---|
| Android `app/build.gradle.kts` | versionName **5.7**, versionCode **42** |
| Android `CHANGELOG.md` | bovenaan "Versie 5.7 (gelijk aan de webversie)" |
| Android `README.md` | noemt geen versienummer |
| Android `ARCHITECTURE.md` | bestaat niet |
| Web `package.json` | `"version": "0.0.0"` |
| Web `README.md` r. 3, `ARCHITECTURE.md` r. 3 | "Android-versie **5.6.2**" |

De web-README en ARCHITECTURE lopen achter. De 5.7-functies zitten wel in de webcode, bijvoorbeeld de invoerbalk (`src/ui/addbar.tsx`) en de melding bij een dubbele tijd (`f863980`). Zie AUD-016.

## 4. Builds en tests

| Commando | Resultaat | Tests |
|---|---|---|
| `./gradlew :app:testDebugUnitTest` | geslaagd | 267 (AppUiTest 151, LogicTest 96, PeopleTest 13, I18nTest 5, GoalsTest 2), 0 fout |
| `./gradlew :app:lintDebug --offline` | **mislukt**: `Could not resolve androidx.collection:collection:1.4.0 … No cached version … offline mode` | – |
| `./gradlew :app:lintDebug` (online) | geslaagd: 0 fouten, 15 waarschuwingen | – |
| `./gradlew :app:assembleRelease` | geslaagd, 2,65 MB, ondertekend | – |
| `npm ci` | geslaagd | – |
| `npx tsc -b` (strict) | geslaagd | – |
| `npx vitest run` | geslaagd | 128 |
| `npm run build` | geslaagd; `dist/assets/index-DjymzkvA.js` **810,8 kB** (gzip 302,6 kB), waarschuwing "chunk > 500 kB" | – |
| `npm audit --omit=dev` | **0 kwetsbaarheden** | – |
| `npm audit` | 11: 2 kritiek (vitest, tinypool), 1 hoog (vite ≤ 6.4.3), 8 middel (esbuild, vite-node, @vitest/mocker, @preact/preset-vite, vite-prerender-plugin, node-html-parser, css-select, css-what) | – |
| Audit-tests Android (`--init-script audit/android/init.gradle`) | geslaagd | 5 |
| Audit-tests web (`--config audit/web/vitest.config.ts`) | geslaagd | 9 |

**Lint-waarschuwingen per categorie**

| Categorie | Aantal | Waarschuwingen |
|---|---|---|
| Correctness | 13 | ModifierParameter 7, GradleDependency 4, AppBundleLocaleChanges 1, RedundantLabel 1 |
| Security | 1 | UnsafeProtectedBroadcastReceiver (`Reminders.kt:122`) |
| Performance | 1 | ObsoleteSdkInt (`mipmap-anydpi-v26`) |

**Ondertekening.** Er staat geen keystore in de repository; `keystore/` staat in `.gitignore` (r. 29). In deze omgeving is de sleutel lokaal naar `keystore/` gekopieerd, zodat de release-APK ondertekend is. Het certificaat (SHA-256 `8c3c1695…3c369463`) is gelijk aan dat van eerdere releases. Zonder die map bouwt Gradle een niet-ondertekende APK, want `signingConfig` wordt dan overgeslagen.

## 5. Bevindingen

### AUD-001 – Android crasht bij beschadigde opslag
- **Ernst:** hoog · **Onderdeel:** Android · **Bestand:** `Store.kt:43`
- **Bewijs:** `Json.readV2(JSONObject(v2))` staat niet in een try-blok. De test `AuditStoreTest.hA1_kapotteJson_crashtInit` geeft `org.json.JSONException: Unterminated array at character 44`. De crash zit in `AppStore.init`, die bij elke start en bij elke wekker (`Reminders.deliver`) wordt aangeroepen, dus de app blijft crashen.
- **Status:** bevestigd
- **Oplossing:** parsen in `try`; bij een fout de ruwe tekst bewaren onder een eigen sleutel (bijvoorbeeld `habit-tracker-v2-kapot-<datum>`), niet `save()`en en de gebruiker een melding met export-/herstelkeuze tonen.

### AUD-002 – Android overschrijft data bij een onbekende versie
- **Ernst:** hoog · **Onderdeel:** Android · **Bestand:** `Store.kt:43, 54, 146`
- **Bewijs:** `readV2` geeft `null` bij `versie != 2` (r. 146). Daarna volgt `?: Db.seeded()` en aan het eind van `init` een `save()`. In de test `hA2_onbekendeVersie_overschrijftData` staat na de init `versie=2` met 193 standaardhabits; de eigen habit is nergens meer te vinden in SharedPreferences (sleutels: `habit-tracker-v2`, `habit-tracker-runtime`).
- **Status:** bevestigd
- **Oplossing:** zoals AUD-001: de oude waarde nooit overschrijven zolang die niet gelezen is; melden "gemaakt met een nieuwere versie".

### AUD-003 – Web vervangt onleesbare of onbekende opslag stil door standaardinhoud
- **Ernst:** hoog · **Onderdeel:** web · **Bestand:** `src/state.ts:44, 49`; `src/core/store.ts:361-364`
- **Bewijs:** `store.audit.ts` → H-W1. Kapotte JSON levert "overschreven = true, eigen habit nog aanwezig = false". Versie 3 levert "na init versie = 2, eigen habit nog aanwezig = false". Er komt geen melding.
- **Status:** bevestigd
- **Oplossing:** als AUD-001: de oorspronkelijke waarde onder een reservesleutel bewaren en een melding tonen.

### AUD-004 – Automatische back-up staat aan
- **Ernst:** hoog · **Onderdeel:** Android · **Bestand:** `AndroidManifest.xml:12`
- **Bewijs:** `android:allowBackup="true"`, zonder `fullBackupContent` of `dataExtractionRules`. De Kotlin-code bevat geen `BackupAgent`. Android maakt daardoor de standaard Google-back-up van SharedPreferences. De README (r. 31/83) belooft "All data stays on the device".
- **Status:** bevestigd (statisch; de back-up zelf is handmatig te testen, sectie 10)
- **Oplossing:** `android:allowBackup="false"`.

### AUD-005 – Versleutelde export ontbreekt (sectie 3a)
- **Ernst:** hoog (afgesproken eis) · **Onderdeel:** beide · **Bestand:** `Store.kt:292`, `src/core/store.ts:303`
- **Bewijs:**
  - Er is geen `Cipher`, `PBKDF2` of `SecretKeyFactory` in Android en geen `crypto.subtle` in web (grep, 0 treffers).
  - `exportText` schrijft platte JSON.
  - Een envelop volgens 3a wordt op beide platforms geweigerd: `parseImport` geeft `null` (`AuditStoreTest.hE_…`, `store.audit.ts`).
- **Status:** bevestigd. H-E1 t/m H-E5 en de testvectoren zijn **niet te verifiëren**, omdat er geen implementatie is.
- **Oplossing:** 3a bouwen.
  - Meting ter voorbereiding: PBKDF2-SHA256 met 600.000 iteraties duurt via Web Crypto in deze container **93 ms** (`audit/web/pbkdf2-tijd.mjs`).
  - Op een oude telefoon is de tijd niet gemeten.

### AUD-006 – Volle of geblokkeerde localStorage blijft onopgemerkt
- **Ernst:** middel · **Onderdeel:** web · **Bestand:** `src/core/store.ts:41` (en `366`)
- **Bewijs:** `store.audit.ts` → H-W2. `setItem` gooit `QuotaExceededError` en de app vangt die op. localStorage blijft ongewijzigd en `Ui.fb` en de toast blijven leeg. Na herladen is de nieuwe habit weg.
- **Status:** bevestigd
- **Oplossing:** de fout doorgeven (`set` geeft `false`), eenmalig een melding "Opslaan lukt niet – exporteer je gegevens", en `navigator.storage.persist()` aanvragen.

### AUD-007 – Agenda-herinneringen negeren pauze en afvinken, zonder uitleg
- **Ernst:** middel · **Onderdeel:** web · **Bestand:** `src/core/calendar.ts:18-25`
- **Bewijs:** `store.audit.ts` → H-W3. Met pauze aan blijft het aantal herinneringen 1 (gelijk aan zonder pauze). Na afvinken bevat de .ics geen `EXDATE`. De README (r. 11) en `cal_intro` zeggen niets over pauze of afvinken.
- **Status:** bevestigd
- **Oplossing:**
  - Een zin bij de agenda-uitleg: "Afvinken of pauzeren verandert je agenda niet."
  - Bij pauze: melden dat het bestand opnieuw moet, of het bestand leeg laten.

### AUD-008 – Geen export-herinnering en geen datum van de laatste export
- **Ernst:** middel · **Onderdeel:** beide
- **Bewijs:** geen treffers voor `lastExport`, `last_export` of "laatste export" in beide codebases.
- **Status:** bevestigd (ontbreekt)
- **Oplossing:** de datum van de laatste export bewaren en tonen; na 30 dagen een rustige herinnering in Dag of Instellingen.

### AUD-009 – Geen tekst "geen automatische back-up" in README en Instellingen
- **Ernst:** middel · **Onderdeel:** beide
- **Bewijs:**
  - Android-Instellingen toont `your_data_stays_on_this_device` ("Je gegevens staan alleen op dit apparaat …") en `includes_habits_…`.
  - Nergens staat "geen automatische back-up".
  - De web-README (r. 12) zegt wel "Exporteer af en toe een reservekopie".
- **Status:** bevestigd
- **Oplossing:** de vastgestelde zin toevoegen bij Exporteren/Importeren en in beide README's.

### AUD-010 – Geen uitleg over batterijoptimalisatie
- **Ernst:** laag · **Onderdeel:** Android
- **Bewijs:** geen `ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS` in de code.
- **Status:** bevestigd (ontbreekt)
- **Oplossing:** een korte uitleg in Instellingen → Meldingen met een knop naar die systeempagina.

### AUD-011 – Exacte alarmen: waarschuwing bestaat, maar zonder onderscheid per versie
- **Ernst:** laag · **Onderdeel:** Android · **Bestand:** `ScreenSettings.kt:198-202`, `Reminders.kt:56, 74`
- **Bewijs:**
  - Bij `SDK_INT >= 31 && !canExact()` toont de app de tekst `reminders_may_now_arrive_a_few` en een knop naar `ACTION_REQUEST_SCHEDULE_EXACT_ALARM`.
  - Bij geen exacte toestemming valt de planning terug op `setAndAllowWhileIdle`.
  - Op Android 12 werkt dit zoals G8 vraagt.
  - Op 13+ verschijnt dezelfde knop. Of `USE_EXACT_ALARM` daar door de gebruiker in te trekken is, is niet op een toestel getest.
- **Status:** gedeeltelijk bevestigd; het gedrag op 13+ is niet te verifiëren zonder toestel
- **Oplossing:** testen volgens sectie 10; op 13+ een link naar de app-instellingen in plaats van de API 31-intent.

### AUD-012 – Ontvanger controleert de actie niet
- **Ernst:** laag · **Onderdeel:** Android · **Bestand:** `Reminders.kt:122`
- **Bewijs:** lint UnsafeProtectedBroadcastReceiver: `override fun onReceive(ctx, intent) = Reminders.deliver(ctx)`. De ontvanger is `exported="true"` (manifest r. 33).
  - Gevolg: een andere app kan hem aanroepen.
  - Effect: alleen opnieuw plannen en tonen wat al aan de beurt is; er lekt geen data.
- **Status:** bevestigd
- **Oplossing:** `intent.action` controleren tegen de vijf acties uit het manifest.

### AUD-013 – Lege dagen worden in Android "alle dagen"
- **Ernst:** middel · **Onderdeel:** Android · **Bestand:** `Model.kt:645, 660`
- **Bewijs:**
  - `days.ifEmpty { ALL_DAYS }` in `createHabit` en `editHabit`.
  - In 5.7 betekent een lege set elders "geen dagen" (`Store.kt` readHabit, `NO_DAYS`, `restoreDefaults`).
  - De UI-test `p57_…` moest `h.days` daarom direct leegmaken.
- **Status:** bevestigd
- **Oplossing:** de omzetting weghalen; het formulier eist al minstens één dag.

### AUD-014 – Prestaties: hele database bij elke wijziging; `hasCheckOn` loopt alle afvinkingen langs
- **Ernst:** middel · **Onderdeel:** beide · **Bestand:** `Model.kt:495`, `src/core/model.ts:645`; 77 aanroepen van `AppStore.save()` of `Ui.commit(` in Android
- **Bewijs:** `AuditPerfTest` en `perf.audit.ts`, met 203 habits en 5000 afvinkingen over 3 jaar:

| | Android (JVM, Robolectric) | Web (Node) |
|---|---|---|
| `todayParts()` | 8,1 ms | 6,7 ms |
| één `save()` | 16,2 ms | 2,7 ms |
| opgeslagen JSON | 601 kB | 602 kB |
| export | – | 915 kB |

  Dit zijn metingen op een server, niet op een telefoon. Op een trage telefoon is het een veelvoud.
- **Status:** bevestigd (gemeten); de impact op een toestel is niet geverifieerd
- **Oplossing:** een index habit → datums met afvinkingen; opslaan bundelen (debounce van ±300 ms).

### AUD-015 – Twee vertaalsystemen in web; enkele ongebruikte teksten
- **Ernst:** laag · **Onderdeel:** web
- **Bewijs:** `i18n.audit.ts`:
  - Web-JSON: 788 sleutels in alle 5 talen; geen ontbrekende of lege.
  - Gelijk aan Engels (merendeels terecht, zoals "Pauze"/"Habits"): nl 14, de 14, fr 7, es 4.
  - Android: 798 sleutels. De 10 Android-only sleutels (`add_new_habit_to_habits`, `added_to_habits`, `choose_days_first`, `goal_placeholder`, `new_habit`, `new_person`, `put_on_daylist`, `take_off_daylist`, `taken_off_daylist`, `time_exists`) staan alle 10 in `webtext.ts`.
  - Gedeelde sleutels: 0 tekstverschillen.
  - `webtext.ts`: 35 sleutels. Ongebruikt: `put_on_daylist_done`, `person_added`. `put_on_daylist`, `take_off_daylist`, `cal_changed` en `cal_removed` worden wel gebruikt, via een ternary.
  - `sort` staat dubbel (in `webtext.ts` en de gedeelde JSON).
- **Status:** bevestigd
- **Oplossing:** de 10 sleutels naar `src/i18n/*.json` verplaatsen (ze bestaan in Android al met dezelfde tekst) en `webtext.ts` beperken tot echt web-eigen teksten.

### AUD-016 – Documentatie loopt achter
- **Ernst:** laag · **Onderdeel:** web
- **Bewijs:** README r. 3 en ARCHITECTURE r. 3 noemen 5.6.2; `package.json` heeft versie 0.0.0.
- **Status:** bevestigd
- **Oplossing:** bijwerken naar 5.7; de versie in `package.json` zetten.

### AUD-017 – Ontwikkeltools met bekende kwetsbaarheden
- **Ernst:** laag · **Onderdeel:** web
- **Bewijs:**
  - `npm audit`: 2 kritiek (vitest ≤ 4.1.10, tinypool) en 1 hoog (vite ≤ 6.4.3).
  - `--omit=dev`: 0.
  - Het raakt de gepubliceerde site niet (alleen `dist/` gaat online).
- **Status:** bevestigd
- **Oplossing:** vitest en vite bijwerken, met een test-run, want het is een breaking change.

### AUD-018 – Grote bundel
- **Ernst:** laag · **Onderdeel:** web
- **Bewijs:** 810,8 kB JS (302,6 kB gzip), door de inhoud (habits, personen, citaten, oude doelteksten) in de bundel.
- **Status:** bevestigd
- **Oplossing:** inhoud en oude doelteksten (alleen nodig voor de migratie) lazy laden.

### AUD-019 – Export bevat tijdstempel en alle instellingen
- **Ernst:** laag · **Onderdeel:** beide
- **Bewijs:** de export bevat de velden `app, versie, categories, habits, archive, checks, persons, folders, settings, dayTimes, tasks, geexporteerd`. `geexporteerd` is een ISO-tijd tot op de milliseconde (Android: nanoseconde). Er staat geen app-versie of toestelnaam in.
- **Status:** bevestigd
- **Oplossing:** vooral een aandachtspunt zolang de export onversleuteld is (AUD-005). `geexporteerd` kan op de dag worden afgerond.

### Weerlegd of in orde

| Hypothese | Uitkomst | Bewijs |
|---|---|---|
| H-A4: export onvolledig | **Weerlegd.** De export bevat alles uit de opslag plus `geexporteerd`. Alleen de runtime-sleutel (`habit-tracker-runtime`: meldingsstatus) gaat niet mee, en dat is terecht. Terugimporteren geeft dezelfde `writeV2`. | `AuditStoreTest.hA4_…` |
| `INTERNET`-permissie | **Niet aanwezig.** De APK heeft alleen POST_NOTIFICATIONS, RECEIVE_BOOT_COMPLETED, SCHEDULE_EXACT_ALARM (maxSdk 32), USE_EXACT_ALARM en de AndroidX-interne DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION. | `aapt2 dump permissions` |
| Logging | Geen `Log.*` of `println` in Android, geen `console.*` in web-`src`. | grep |
| Externe verzoeken web | Geen. De live site laadt alleen van `tkelder.github.io` (27 verzoeken). `index.html` heeft geen externe scripts en de lettertypen zijn lokaal. | `audit/web/live/live.cjs` |
| Google-account-optie (G12) | Niet aanwezig. "Google" komt alleen voor in de agenda-uitleg (`webtext.ts:50-54`, Google Agenda). | grep |

## 6. Gewenste eindsituatie

| Nr | Controle | Status |
|---|---|---|
| G1 | `allowBackup="false"`, geen Google-backup-code | ❌ `allowBackup="true"` (AUD-004); geen backup-code |
| G2 | README: geen automatische back-up + exporteren | ❌ Android: niet; web: alleen "exporteer af en toe" (AUD-009) |
| G3 | Tekst bij Exporteren/Importeren (Android) | ❌ alleen "staat alleen op dit apparaat" (AUD-009) |
| G4 | Export-herinnering Android | ❌ (AUD-008) |
| G5 | Export-herinnering web | ❌ (AUD-008) |
| G6 | Onversleuteld alleen na bewuste keuze | ❌ alleen onversleuteld (AUD-005) |
| G7 | Waarschuwing Android 13+ als `canExact()` false | ⚠️ algemene waarschuwing aanwezig, niet op een toestel getest (AUD-011) |
| G8 | Android 12: uitleg + knop naar `ACTION_REQUEST_SCHEDULE_EXACT_ALARM` | ✅ `ScreenSettings.kt:198-202` |
| G9 | Batterij-uitleg met link | ❌ (AUD-010) |
| G10 | Web: afvinken/pauze niet in agenda uitgelegd | ❌ (AUD-007) |
| G11 | Web: gegevens gebonden aan het adres | ⚠️ staat in `docs/verhuizen-naar-techpainter.md` en README r. 12 (browsergegevens wissen); niet in de app zelf |
| G12 | Geen Google-account-optie | ✅ |
| G13–G18 | Versleutelde export | ❌ niet geïmplementeerd (AUD-005); niet te testen |

## 7. Beoordeling per onderdeel

| Onderdeel | Web | Android | Toelichting |
|---|---|---|---|
| Privacy | 9 | 7 | Geen server, geen tracking, geen INTERNET; Android verliest punten op `allowBackup="true"`. |
| Gegevensveiligheid | 4 | 4 | Stil overschrijven en een crash bij beschadigde opslag; geen versleutelde export. |
| Herinneringen | 5 | 7 | Web is beperkt tot .ics en legt pauze/afvinken niet uit; Android is exact, met fallback en uitleg. |
| Tests | 8 | 8 | 128 en 267 groen, met goede UI-dekking; geen tests voor beschadigde opslag. |
| Vertalingen | 7 | 9 | Volledig in 5 talen; web heeft twee systemen en 2 ongebruikte teksten. |
| Prestaties | 7 | 7 | Acceptabel bij 5000 afvinkingen op een server; een volledige herschrijving per wijziging en lineair zoeken schalen slecht. |
| Onderhoudbaarheid | 7 | 6 | Duidelijke opzet en commentaar; Model.kt telt 1028 regels, met globale singletons en 4 lege catch-blokken. |
| Documentatie | 6 | 6 | Goede README's met privacyhoofdstuk; versie en back-up-tekst kloppen niet. |

## 8. Prioriteitenlijst

1. AUD-001/002/003: nooit stil overschrijven; de ruwe data bewaren en melden.
2. AUD-004: `allowBackup="false"`.
3. AUD-005: versleutelde export volgens 3a, met de testvectoren in `audit/vectoren/`.
4. AUD-006: melding bij een mislukte opslag (web).
5. AUD-008/009: export-herinnering met datum, en de tekst "geen automatische back-up".
6. AUD-007: uitleg bij de agendaherinneringen (pauze/afvinken).
7. AUD-013: lege dagen niet meer omzetten naar alle dagen.
8. AUD-014: afvinkingen indexeren en opslaan bundelen.
9. AUD-010/011/012: batterij-uitleg, versie-afhankelijke alarmuitleg en controle van de actie.
10. AUD-015–019: vertalingen samenvoegen, documentatie, dev-afhankelijkheden, bundelgrootte, tijdstempel.

## 9. Niet geverifieerde aannames

- **Back-up via Google of fabrikant:** niet getest; vereist een toestel en een account (sectie 10).
- **Exacte timing en Doze:** niet getest. Robolectric simuleert geen echte AlarmManager-vertraging.
- **Intrekken van `USE_EXACT_ALARM` op Android 13+:** of de gebruiker dit kan, en wat `canScheduleExactAlarms()` dan geeft, is niet op een toestel getest.
- **Prestaties op een telefoon:** gemeten op een Xeon-server (JVM/Node). De PBKDF2-tijd (93 ms) geldt voor Node in deze container, niet voor een oude telefoon.
- **Live site:** getest in headless Chromium (Pixel 7-emulatie), niet in Safari/iOS of Firefox. De service worker werkte offline in Chromium.
- **Lint offline** faalde door een ontbrekende cache, niet door de code. De lint-resultaten komen uit een online run.
- **De `export-crypto-werkmap.zip`** uit de instructie was niet beschikbaar. De daarin genoemde testresultaten (12/12, 11/11) zijn niet nagelopen.

## 10. Handmatige testen (eigenaar)

- [ ] **Back-up:** habit + afvinking, telefoonback-up of overzetting naar een ander toestel; verwacht na AUD-004: geen gegevens. Ook Samsung Smart Switch proberen.
- [ ] **Exacte timing:** herinnering over 2 minuten, telefoon vergrendeld; noteer het moment op Android 12, 13, 14 en 15.
- [ ] `adb shell dumpsys alarm | grep -A3 app.crosshabit`
- [ ] **Doze:** `adb shell dumpsys deviceidle force-idle`, wachten, dan `adb shell dumpsys deviceidle unforce`.
- [ ] **Permissie intrekken:** "Wekkers en herinneringen" uit; verschijnt de waarschuwing in Instellingen?
- [ ] **Merken:** test op een Samsung- en een Xiaomi-toestel.
- [ ] **Web .ics:** habit met tijd, agendabestand importeren, de afspraak controleren; afvinken en kijken of de herinnering toch komt (verwacht: ja, AUD-007).
- [ ] **iOS Safari:** de webapp als beginschermapp: toevoegen vanuit een persoon, export en import.

## Opnieuw uitvoeren

```bash
# Android (vanuit crosshabit/)
./gradlew :app:testDebugUnitTest --init-script audit/android/init.gradle --tests 'app.habittracker.audit.*' -i | grep AUDIT
# Web (vanuit crosshabit-web/)
npx vitest run --config audit/web/vitest.config.ts
node audit/web/pbkdf2-tijd.mjs
node audit/web/live/live.cjs https://tkelder.github.io/crosshabit-web/
```
