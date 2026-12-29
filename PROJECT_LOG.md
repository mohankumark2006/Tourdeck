# Project log

Work done on 28 and 29 December 2026. Last updated 29 December.

## Where things stand

| Part | Branch | State |
|---|---|---|
| Tourdeck: our own dashboard with a free map | `main` | Works on the emulator |
| Tourdeck Auto: real Android Auto on the phone's screen | `android-auto` | Runs Google Maps and accepts touch on the emulator. One unexplained disconnect in an earlier run |

The goal is a phone-only car dashboard for long tours, with no car monitor or extra hardware.
We now plan to use Tourdeck Auto as the base and put our own design around Android Auto.

## What we did

### Tourdeck (`main`)
- Speed, trip distance, moving time and average speed, recorded in the background
- Live map that turns with the direction of travel
- Place search, route preview, spoken directions and rerouting
- Music card and player, contacts and dial pad

### Android Auto on the phone's own screen
- Showed that unmodified Open Headunit 4.2.3 can run Android Auto on the same phone, using "Self Mode".
  It worked on the emulator and on a Galaxy S20+ with Android 13 and Android Auto 18.2.
- Read the Open Headunit source and worked out the connection: connect to port 5277 on the phone,
  encrypted handshake, describe the screen, then exchange video, sound, touch and microphone.
- Made our own copy, gave it its own app ID (`app.tourdeck.auto`) and built it.

## Problems and fixes

| Problem | Cause | Fix |
|---|---|---|
| A library needed a newer Android SDK | Compose BOM 2026.12.00 was too new | Used 2026.09.00 |
| Tourdeck crashed on opening | Full-screen code ran before the screen existed | Moved it after `setContent` |
| Trip text cut off, blank in portrait | Layout did not fit | Locked to landscape and changed the layout |
| Map too dark, marker off the road | Map style, leftover camera padding | Changed the style and reset the padding |
| Map did not turn | GPS direction was unreliable | Worked out direction from movement |
| Route server refused requests (403) | Generic app name in the request | Sent a proper app name and added the credit |
| Emulator could not run Android Auto | It only includes a placeholder app | Used the version from the S20+ |
| Android Auto stuck on its Welcome box | Notification access was missing | Granted it and restarted both apps |
| First Tourdeck Auto build failed | Gradle download timed out | Allowed 120 seconds |
| Project's Gradle does not support Java 25 | Older Gradle version | Installed Java 21 next to it |
| Install refused: "test only" | Building for one phone type marks it that way | Install with `adb install -t` |
| Install refused: duplicate permission | Names still shared with Open Headunit | Changed them to our app ID |

## Still open

1. **Tourdeck Auto lost its connection once.** In the first run it dropped about 14 seconds after video
   started. In a later run, after restarting Android Auto and its server, it stayed connected for the whole
   check (about a minute) with Google Maps and touch working. The cause of the first drop is not known.
   A longer test is needed.
   Also seen: after the app was force-stopped during a session, Android Auto did not answer the next
   connection. Restarting Android Auto and its server fixed it.
   Video ran at only 3 to 8 frames per second on the emulator. Speed has not been checked on the S20+.
2. **The Self Mode button asks for "Display over other apps".** Starting it through the app's own
   `headunit://selfmode` link got past this without the permission.
3. **The head unit server was off after the emulator restarted.** It had to be started again in
   Android Auto's developer menu. Not checked on the S20+.
4. **Google Maps key.** Google refused it with "Permission denied". The cause was not confirmed.
   It is not needed if we use Android Auto.
5. **Pushing from the command line** does not work because GitHub is not signed in there.
   Use Git > Push in Android Studio.

## Not tested

- Tourdeck Auto on the S20+
- Tourdeck on the S20+, its music controls with a real song, whether the voice can be heard,
  and losing internet during a route

## Next

1. Test on the S20+, with a longer run, and make reconnecting reliable
2. Our name, icon and automatic start
3. Remove parts we do not need, such as CarPlay
4. Our own design, plus the trip recorder from `main`

An iPhone version would have to be a separate app with our own screens. We know of no way to show
CarPlay on the iPhone's own screen.

## Building Tourdeck Auto

Needs Java 21. On the `android-auto` branch:

```
./gradlew assembleGithubDebug -Pandroid.injected.build.abi=arm64-v8a
```

The app file is written to `app/build/intermediates/apk/github/debug/`.

## Licence

The `android-auto` branch is based on [Open Headunit](https://github.com/andreknieriem/open-headunit)
and stays under AGPL-3.0. Anyone given that app must also be offered its source.
