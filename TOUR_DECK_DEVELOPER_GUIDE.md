# TOUR DECK: developer guide

## Parts

| Module | What | Whose |
|---|---|---|
| `os` | the dashboard: map, guidance, music, calls, Bluetooth, weather, settings, design. Knows nothing about Android Auto | TOUR DECK's own code |
| `app`, top level and `location` | start, GPS service, trip, odometer, fuel, Self Auto page | mostly own, on top of Open Headunit |
| `app/aap`, `connection`, `decoder`, `input`, `cpp`, … | the Android Auto receiver, also CarPlay and car-unit code | Open Headunit, changed; some parts from LIVI, xcertplay, DiPlay, CarLink |
| `contract` | names of messages to other apps | Open Headunit |

The whole picture: [TOUR_DECK_ARCHITECTURE.md](TOUR_DECK_ARCHITECTURE.md). What lives how long: [TOUR_DECK_LIFECYCLE_ARCHITECTURE.md](TOUR_DECK_LIFECYCLE_ARCHITECTURE.md).

Rules that must hold: one GPS owner (`GpsLocationService`), one trip (`Trip`), Self Auto starts only by a tap, nothing is drawn while nothing changes, no missing distance is made up.

## Build

Java 21, Android SDK 36, NDK 29.0.14206865, CMake 3.22.1. No key or password is needed.

```
./gradlew :app:assembleGithubDebug
./gradlew :app:assembleGithubRelease
```

Android Gradle plugin 8.13.2, Gradle 8.14.4, Kotlin 2.4.20, R8 9.1.57. Two editions: `github` (with the call log permission) and `playstore` (without). Only `github` was tested.
Optional in `local.properties`, which is not in Git: `tourdeck.motorcycle.server`, `tourdeck.contact`.

## Test

```
./gradlew :os:testDebugUnitTest :app:testGithubDebugUnitTest -PtestMinSdk=23 --continue
python3 .github/scripts/test-report.py
./gradlew :app:lintGithubDebug -PlintGate
```

`-PtestMinSdk=23` is for unit tests only, never for lint or a build. The report compares failures by name; 14 old ones of the receiver are known. More: [TOUR_DECK_TESTING.md](TOUR_DECK_TESTING.md)

## Release

[TOUR_DECK_RELEASE.md](TOUR_DECK_RELEASE.md): signing, version, steps, open duties.

## Permissions and security

[TOUR_DECK_SECURITY.md](TOUR_DECK_SECURITY.md): every permission with its reason, open components, where the position goes.

## Libraries and licences

[TOUR_DECK_LICENCES.md](TOUR_DECK_LICENCES.md). The app is AGPL-3.0. Notices come with the app: `NOTICE.txt` and `licenses/third-party`, shown on the About page.

## Known technical debt

| What | Why it stays for now |
|---|---|
| Large inherited receiver with CarPlay, car-unit and wireless code that no page of TOUR DECK opens | It belongs to working, tested code. Taking it out is a project of its own. It would also free the app of several libraries |
| Tests of the receiver: 14 old failures | They fail in the untouched original too |
| About 150 texts, some colours and sizes of the receiver without a use, in many languages | Release builds drop them; removing them changes hundreds of files for nothing a rider sees |
| `TlsUnwrapLoop`, `LinkSigner`, `ChipSigner`, `MfiChipLocationPolicy`, `AnnexBAccessUnits`, `DeckSheet` | Used by tests only. Release builds drop them |
| Comments and rules about Android 4 (`minSdk` 16), `multidex`, desugaring | Harmless with `minSdk` 26 |
| Old library versions in `app` (Navigation 2.3.5, Material 1.10, Bouncy Castle 1.79) | Newer ones need tests of the whole receiver; see the security part of the licence page |
| `targetSdk` 36: the way to stay in landscape on Android 16 tablets ends with 37 | Decide when `targetSdk` changes |
| Lint checks of AndroidX fragments are off | They do not finish on this code |
