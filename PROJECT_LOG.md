# Project log

Work done on 28 and 29 December 2026. Last updated 29 December.

## Where things stand

| Part | Branch | State |
|---|---|---|
| Tourdeck: our own dashboard with a free map | `main` | Works on the emulator |
| Tourdeck Auto: real Android Auto on the phone's screen | `android-auto` | Own home screen and trip panel, reconnects by itself. Tested on the emulator only |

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

### Tourdeck Auto: our own version
- Home screen that starts Android Auto by itself and explains what to do when it cannot
- Trip panel beside Android Auto: speed, distance, driving time, average, break timer, battery. It can be hidden
- Three modes: this phone, USB cable, wireless. Only the chosen one runs
- Dark theme, our name, colours and icon
- Optimised build: 26 MB, against 58 MB for the test build
- Tests: 8 new ones pass. The full suite has 7,664. 14 fail, and the same 14 fail on the untouched original on this Mac.
  After the last small margin fix only the related tests were run again

### Tourdeck 1.0.0: made our own
- Every old name, logo, link and donation page replaced. Code packages are now `app.tourdeck`
- Settings, About, USB and wireless screens use the same dark green look as the home screen
- Removed the old rename pop-up and the previous developer's app-registration file
- The licence stays AGPL-3.0. The original copyright notices are kept in `NOTICE.txt`, `licenses/` and the
  end of the About page, because the licence requires it
- Tests: 7,659, with the same 14 failures as the untouched original

### Trip history, fuel log and speed alert
- Trips: route, stops over 5 minutes, distance, driving time and average. "New trip" saves the current one
- Fuel log: odometer, litres and total. Mileage is worked out between two full tanks
- Speed alert: tap the speed to pick a limit. It beeps on crossing it, then once a minute, and turns orange
- Everything is saved only on the phone (`TourStore.kt`); the privacy policy says so
- Tests: 8 new ones, all pass. Full run: 7,667 tests, no new failures in the original code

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
| Stuck after a session was cut off | Android Auto holds the old session about 10 seconds and the app tried only once | Tries again for about a minute, then says so |
| Picture sometimes sized for a narrow strip | Screen was measured upright while turning to landscape | Always measured in landscape |
| Map stretched when the panel was hidden | Picture was stretched to fit | Keeps its proportions |
| Trip distance jumped | GPS correcting itself | Moves no car could make are ignored |
| Many original tests failed | They simulate Android versions older than 13 | Run them with `-PtestMinSdk=16` |
| Protocol files broke a simple rename | The old name is stored inside them with its length | Rebuilt that data with a script |
| Renamed code did not compile | A variable called `app` hid the new package name | Used imports in those files |
| Install refused: duplicate permission | Names still shared with Open Headunit | Changed them to our app ID |

## Still open

1. **One early disconnect is unexplained.** The first version dropped once after about 14 seconds. The new version
   stayed connected for over 6 minutes of a simulated drive with no drops.
2. **The emulator restarted itself twice** while Tourdeck Auto was on it. The cause is not proven. It did not happen
   again after a clean start.
3. **Speed.** 9 to 27 frames per second on the emulator, usually 19. Not measured on a real phone.
4. **The head unit server must be started in Android Auto's developer menu.** Tourdeck explains how, but cannot do it.
5. **Pushing from the command line** does not work because GitHub is not signed in there. Use Git > Push in Android Studio.

## Not tested

- The new version on the S20+
- A real USB or wireless connection. That needs a second phone. The screens open, and wireless mode starts waiting
- Sound, microphone and music playing
- Tourdeck (`main`) on the S20+

## Next

1. Test on the S20+
2. The owner's own design and extra touring features
3. Remove parts we do not need, such as CarPlay

An iPhone version would have to be a separate app with our own screens. We know of no way to show
CarPlay on the iPhone's own screen.

## Building Tourdeck Auto

Needs Java 21. On the `android-auto` branch:

```
./gradlew assembleGithubRelease
```

The app file is written to `app/build/outputs/apk/github/release/`.

## Licence

The `android-auto` branch is based on [Open Headunit](https://github.com/andreknieriem/open-headunit)
and stays under AGPL-3.0. Anyone given that app must also be offered its source.
