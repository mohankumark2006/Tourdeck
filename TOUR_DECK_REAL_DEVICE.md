# TOUR DECK on a real phone

Batch 23, 31 December 2026, branch `b23/real-device-compatibility`, made from batch 22 at `917d3c0`. Everything was done at a desk; nobody rode or drove.

**Phone:** Samsung Galaxy S20+ (SM-G985F, Exynos 990), Android 13 (API 33), One UI 5.1, 8 GB, 1080 x 2400 in use, 60 Hz (it can do 120), brightness 120 of 255,
power saving **on**, text size 1.1 with a Samsung font. Its owner says that the display has a fault that heats the phone: it reached Android's "severe" with TOUR DECK closed too.
A screen mirroring program (scrcpy) was running over the cable during the measurements with cable.

**How to read this.** *Real* = the phone's own hardware. *Simulated GPS* = made-up places on the phone through Android's test command, on a public city-centre route.
*Emulator* = Android 13 on the Mac. *Test* = automated test. Simulated movement proves nothing about GPS on a road.

## Faults found and mended

### 1. The heart did not follow the music app (severity: medium)

- Seen on the phone: Spotify offered "Remove from collection", TOUR DECK showed an empty heart, "Add to favourites".
- Cause: Spotify says that it takes ratings, but never tells one. `MediaHub.findLike` trusted a rating before the app's own button, so the state was wrong and a tap sent a rating that Spotify does not use.
- Mended in `MediaHub.kt` (the app's own button counts first) and `Cards.kt` (a grey heart if an app offers no favourites). The heart changes only when the app reports it.

| Made-up player, emulator | Batch 22: shown, tap reached, then shown | Batch 23 |
|---|---|---|
| Song saved, app like Spotify | empty, rating, still empty | filled, "remove", empty |
| Song not saved, app like Spotify | empty, rating, still empty | empty, "add", filled |
| The app refuses | empty, rating, empty | empty, "add", **stays empty** |
| App with ordinary hearts | works | works |
| App without favourites | no heart | grey heart, a tap does nothing |

On the phone the new version showed the same as Spotify on Home and Music. **The heart was not tapped in the owner's Spotify**, that would change their library.

### 2. The road behind the arrow stayed bright (severity: medium)

- Cause: the map got the whole route once, as one bright line, and was never told how far the rider had come.
- Mended in `RouteTrail.kt` (new), `MapPane.kt`, `Nav.kt`, `Route.kt`, `DeckTokens.kt`: behind the arrow the line fades to dark blue within 35 m, ahead it stays bright.
  No new GPS request, no new service. Seen on the phone while riding, standing, without GPS and on a new route.
- Found while checking: after lost GPS and a leap the road stayed bright until the next movement. Mended, with a test, and seen right on the phone.

| Same simulated ride on the phone, one run each of 12 s | Batch 22 | Batch 23 |
|---|---|---|
| Map pictures a second, Home / Navigation | 50.9 / 50.0 | 48.4 / 49.3 |
| Map pictures dropped | 0 | 0 |
| Processor, % of one core, Home / Navigation | 36 / 29 | 33 / 27 |
| Memory | 190 MB | 197 MB |

An earlier build of the same fix gave 51.1 / 48.3, 39 / 29 % and 192 MB, so these differences are the scatter of single short runs.

### 3. The question for location was skipped on the first start (severity: medium)

Right after installing, Android rebuilds the first screen. The question was lost with it. Mended in `DashboardActivity.kt`, proven by a test that fails without it.
**Not repeated on the phone:** that needs a fresh installation, which would also remove the notification access given by hand. The start animation is still cut short on that one start.

New tests: 13, which make 22 runs, because nine of them run on two Android versions. The tests for the heart, the location question and the leap were seen failing without the mend.

## Results

| # | Test | Where | Result | What was seen |
|---|---|---|---|---|
| 1 | Installation, update, start | Real | PASS | First start 3.2 s, later 0.3 to 1.3 s. Update from batch 22 kept the data |
| 2 | Questions for access | Real, Test | PARTIAL | Location, notifications asked; fault 3; microphone refused on purpose |
| 3 | Dashboard and all pages | Real | PASS | All drawn right, large text and own font too |
| 4 | Changing pages quickly | Real | PASS | 7.5 % of pictures janky, half of them in 12 ms or less; later on a hotter phone 15 % |
| 5 | 60 pictures a second | Real | PARTIAL | Map 48 to 51 a second with power saving on. **60 was not reached.** 120 Hz not tested |
| 6 | GPS indoors | Real | PASS | 10 of 13 satellites used, one GPS service |
| 7 | Speed, trip, odometer | Simulated GPS | PASS | A false leap of 45 km ignored, double and rough places too; standing adds nothing |
| 8 | Lost GPS and return | Simulated GPS | PASS | "No GPS signal", guidance paused, then goes on |
| 9 | Recording in the background, after a forced stop | Simulated GPS | PASS | Distance went on and was kept; the route ends with a forced stop, as designed |
| 10 | Search, route, guidance, new route | Simulated GPS | PASS | Two routes in 1.1 s; a new route after leaving the old one |
| 11 | Choosing the other route, arriving | Test | PARTIAL | Only in the automated tests, not on the phone |
| 12 | Spotify: play, pause, next | Real | PASS | State right on Home and Music, music went on during page changes; allowed by the owner, no names noted |
| 13 | Spotify: previous | Real | PARTIAL | No error, but the song stayed. Many players first go back to the start of a song |
| 14 | Heart | Real, Emulator | PASS | See fault 1 |
| 15 | YouTube Music | | NOT TESTED | No test account |
| 16 | Bluetooth headset | | NOT TESTED | None was connected |
| 17 | Calls: ring, answer, reject, end, caller hangs up | Emulator | PASS | Fictional number only; guidance and page stayed; the number was not in the log |
| 18 | Music during a call | Emulator | PARTIAL | The made-up player does not react to calls. The call card with "End" shows on Home only, as built in batch 13 |
| 19 | Real calls, WhatsApp calls | | NOT TESTED | On purpose, privacy |
| 20 | Self Auto on the phone itself | Real | PASS | 5 sessions connected within 3 s; 4 ended by hand closed cleanly; it never opened by itself |
| 21 | Self Auto by USB and wireless with a second phone | | NOT TESTED | No second phone |
| 22 | Voice in Self Auto | | NOT TESTED | Microphone refused, privacy |
| 23 | Memory | Real | PASS | 162 MB at first, 203 after 40 page changes, 173 after 8 returns, one screen in memory |
| 24 | Crashes and hangs | Real | PASS | None |
| 25 | Battery and temperature, five parts | Real, Simulated GPS | PASS | Measured, see below |
| 26 | Recording with the screen off | Real | PARTIAL | The GPS service ran all 12 minutes; the phone lay still, so no distance could be checked |
| 27 | One hour of use | Real, Simulated GPS | PASS | See below |
| 28 | 30 minutes without closing the app | Real, Simulated GPS | PARTIAL | Stopped by itself after about 2 minutes: phone too hot. Not repeated, by the wish of its owner |
| 29 | Phone restarted | Real | PASS | Trip and odometer 57.3 km before and after (simulated rides). No screen, no GPS and no Self Auto started by itself; Android starts only the part that reads song names |
| 30 | Android 8 to 12 and 14 or newer on a phone | | NOT TESTED | One phone with Android 13 says nothing about the others |
| 31 | Road, rain, gloves, sunlight, vibration, a motorcycle | | NOT TESTED | For a later test on the road |

## Battery and temperature

31 December 2026, 13:40 to 14:40, **cable out**, looked at over Wi-Fi. Brightness 120 of 255, 60 Hz, power saving on, Wi-Fi on. Used charge comes from the phone's own counter,
which moves in steps of 4 mAh. Percent is whole numbers only, so percent per hour is rough.

| Part | Minutes | Battery | Percent per hour | Used per hour | Processor, % of one core | Memory at the end | Temperature, start, end (highest) | Heat level, highest |
|---|---|---|---|---|---|---|---|---|
| A Dashboard, standing, real GPS | 8.7 | 48 to 46 % | 14 | 509 mAh | 3 with the start, 1 after | 161 MB | 35.8, 34.7 (36.0) °C | 1 light |
| B Speedometer, simulated ride | 12.0 | 46 to 42 % | 20 | 795 mAh | 30 | 177 MB | 34.8, 36.6 (36.6) °C | 1 light |
| C Navigation, simulated ride | 12.0 | 41 to 37 % | 20 | 917 mAh | 32 | 189 MB | 36.7, 39.1 (39.1) °C | 3 severe |
| D Navigation and Spotify, phone speaker | 12.0 | 36 to 32 % | 20 | 899 mAh | 36 | 202 MB | 38.8, 38.5 (39.5) °C | 3 severe |
| E Recording, screen off, real GPS | 12.0 | 32 to 30 % | 10 | 346 mAh | 1 | 172 MB | 38.5, 32.0 (38.5) °C | 2 moderate, from before |

What limits these numbers:

- The battery is old: the phone reports 2,297 charge cycles. Percent falls faster than on a new battery. The display adds heat of its own.
- **One short run each. This is no promise of hours of battery life.** Differences as small as between C and D mean nothing.
- Part A was stopped after 9 minutes, and the phone's hotspot was on during it, but not in B to E.
- B to D: the places come from a script on the phone. That costs power itself, and the GPS chip rests. A real ride differs.
- E: the screen was on for a moment about two minutes in. From then on, 9 minutes with the screen off: 295 mAh per hour.
- D is without Bluetooth: no headset was connected.
- The logging itself asks Android once a minute.

What it says: standing still and screen off the app needs hardly any processor. While riding it needs about a third of one core. That is the part worth improving.

## Long run

One hour, phone charging: 68 rounds of opening four pages, coming back, leaving to the home screen and returning, with guidance on a simulated ride.
No crash, no hang. Memory 197 MB on average in the first ten minutes and 202 in the last, 238 at most. Always one screen, one GPS service; 67 to 76 threads.
Battery up to 37.6 °C, heat level at most 1 (light). **Limit:** the script closed the app every 12 minutes to start a new ride, so these are five runs one after the other.

**Without closing the app: not done.** The run began about a minute after the phone was unlocked following its restart, while Android was still busy and the phone was charging. After about two minutes
Android reported heat level 4 (critical) and the battery had 44.1 °C, 44.5 at most later on, so the safety stop ended it and fake GPS was taken away. A minute after that it had not cooled with the dashboard
closed. The reason is not proven: the restart, charging and the faulty display are likely, but the app was drawing a ride too. In the hour before, the same work stayed below 38 °C.
So it is **open whether memory grows over many hours** in one go on a phone. The longest stretch without closing was 12 minutes. The emulator runs of batch 20 found no such growth.

Beside the emulator (batches 20 and 21): there too the number of screens and GPS services stayed at one. Memory and processor of an emulator cannot be compared
with a phone. The emulator drew 60 to 65 map pictures a second, this phone 48 to 51 with power saving on.

## Privacy

No real call, message, contact, number or call history was used or read. The microphone was refused. Calls used an invented number on the emulator. In the owner's Spotify only play,
pause, next and previous were used, with their consent, and no names were written down. Pictures show a public route in the city centre with made-up places. A few first pictures showed the
real surroundings; they were deleted at once. The numbers taken from the phone hold no places.

## What to do next

1. Lower the processor's work while riding. It is about a third of one core.
2. Measure again with power saving off, at 60 and 120 Hz, and on a phone with a healthy battery and display.
3. Bluetooth headset, a second phone for Self Auto by USB and wireless, YouTube Music with a test account.
4. Consider showing "End" for a running call on every page. That changes the design and needs a decision.
5. The 30 minutes without closing the app, better one or two hours, on a cool phone.
6. A ride on the road, with a passenger or standing at stops to look at the phone.
