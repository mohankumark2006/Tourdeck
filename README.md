# Tourdeck

A phone-only car dashboard for long tours. Android Auto runs on the phone's own screen, so you need no
car monitor and no extra hardware.

Made by Mohan · [godzemohan.in](https://godzemohan.in)

## What it does

- Opens straight into Android Auto on this phone, and says what to do when it cannot
- Trip panel beside the map: speed, distance, driving time, average, break timer and battery
- Trip history: route, stops, distance and driving time, kept on the phone
- Fuel log: mileage, cost per km and total spent
- Speed alert: beeps and turns orange above the limit you pick
- Reconnects by itself when Android Auto stops answering
- One short Settings page with only what Android Auto needs
- Three ways to connect: this phone, another phone by USB cable, another phone wirelessly

Needs Android 13 or newer on a 64-bit phone. Android Auto's "head unit server" must be on; Tourdeck shows how.

## Build

Needs Java 21.

```
./gradlew assembleGithubRelease
./gradlew testGithubDebugUnitTest -PtestMinSdk=16
```

The app is written to `app/build/outputs/apk/github/release/`.

## Code

| Folder | What is in it |
|---|---|
| `app/src/main/java/app/tourdeck` | The app. The home screen, trip panel and connection modes are at the top level |
| `app/src/main/java/app/tourdeck/aap` | The Android Auto connection |
| `contract` | Commands other apps can send, see [contract/README.md](contract/README.md) |

## Licence

AGPL-3.0, see [LICENSE](LICENSE). Tourdeck is built on an open-source project; its credits and copyright
notices are in [NOTICE.txt](NOTICE.txt) and [licenses](licenses).
