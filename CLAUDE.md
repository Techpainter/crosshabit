# CrossHabit Android: werkafspraken voor Claude

CrossHabit is een rustige habit tracker voor Android. De webversie staat in `Techpainter/crosshabit-web` en loopt voor (web 5.15, Android 5.10). Wat nog niet op Android staat, staat in `docs/open-punten.md` van de webversie.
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

- Noem na elk onderdeel wat er veranderd is en welke tests echt gedraaid zijn.
- Wijk je af van een briefing, zeg dat dan en waarom.

## Achtergrond

Alle briefings en de open punten staan in de web-repository: `docs/briefings/` en `docs/open-punten.md`.
