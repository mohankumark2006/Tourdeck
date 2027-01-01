# TOUR DECK

A phone-only dashboard for long tours. It opens as TOUR DECK OS, its own dashboard. Self Auto, one tap away, runs
Android Auto on the phone's own screen. You need no car monitor and no extra hardware.

Made by Mohan · [godzemohan.in](https://godzemohan.in)

## What it does

TOUR DECK OS

- Live map that turns with you, place search and spoken directions
- Speed and trip meter, also counted with the screen off
- Weather where you are: temperature, rain, wind and the next hours
- Player for any music app running in the background
- Contacts and dial pad

Self Auto

- Android Auto on this phone, started only when you pick it; it says what to do when it cannot connect
- Trip panel beside the map: speed, distance, driving time, average, break timer and battery
- Trip history: route, stops, distance and driving time, kept on the phone
- Fuel log: mileage, cost per km and total spent
- Speed alert: beeps and turns orange above the limit you pick
- Reconnects by itself when Android Auto stops answering
- Settings in eight groups, for the dashboard and for Android Auto, with a reset that keeps trips and odometer
- Three ways to connect: this phone, another phone by USB cable, another phone wirelessly

Needs Android 8 or newer on a 64-bit phone. It has run on one real phone (Android 13) and on Android 13 and 17 emulators; the other versions are only checked in the code and with automated tests. For Self Auto, Android Auto's "head unit
server" must be on; TOUR DECK shows how.

Maps by OpenFreeMap, data from OpenStreetMap contributors. Search by Photon, routes by OSRM. Weather by
[MET Norway](https://api.met.no) ([CC BY 4.0](https://creativecommons.org/licenses/by/4.0/)).

**How to use it: [user guide](TOUR_DECK_USER_GUIDE.md)** · [Release notes](TOUR_DECK_RELEASE_NOTES.md) · [Developer guide](TOUR_DECK_DEVELOPER_GUIDE.md) · [Making a release](TOUR_DECK_RELEASE.md)

How it is built: [TOUR_DECK_ARCHITECTURE.md](TOUR_DECK_ARCHITECTURE.md). Progress: [TOUR_DECK_PROGRESS.md](TOUR_DECK_PROGRESS.md).

## Build

Needs Java 21.

```
./gradlew assembleGithubRelease
./gradlew :app:testGithubDebugUnitTest :os:testDebugUnitTest -PtestMinSdk=23
```

The app is written to `app/build/outputs/apk/github/release/`.

## Code

| Folder | What is in it |
|---|---|
| `app/src/main/java/app/tourdeck` | The app. The home screen, trip panel and connection modes are at the top level |
| `app/src/main/java/app/tourdeck/aap` | The Android Auto connection |
| `contract` | Commands other apps can send, see [contract/README.md](contract/README.md) |

## Licence

AGPL-3.0, see [LICENSE](LICENSE). TOUR DECK is a modified version of
[Open Headunit](https://github.com/andreknieriem/open-headunit) by André Rinas and its contributors, which goes back to Headunit for Android Auto
by Michael A. Reid. All credits and copyright notices are in [NOTICE.txt](NOTICE.txt) and [licenses](licenses). Everything inside, with its licence: [TOUR_DECK_LICENCES.md](TOUR_DECK_LICENCES.md).
