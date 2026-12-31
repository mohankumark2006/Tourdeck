# TOUR DECK progress

## Batch 25: final release work and page transitions — waits for approval

31 December 2026, branch `b25/release-engineering`, made from `b24/crash-recovery-stability` at `88eb7ba`.
How to release: [TOUR_DECK_RELEASE.md](TOUR_DECK_RELEASE.md). Licences: [TOUR_DECK_LICENCES.md](TOUR_DECK_LICENCES.md). The full report is outside the repository, in the folder of the batch.

| What | |
|---|---|
| Page transitions | the old page fades out, the new one fades in with a small move. Filmed on the Android 13 emulator with route, music and GPS running: no black or white picture |
| Check for updates | asked at the project's old GitHub name, which anybody could have taken. Mended |
| Licences | About names everyone whose code is inside and shows all texts |
| Taken out | 6 code files and 20 resource files that nothing used |
| Release key | **none yet**; its owner has to make it. A guard stops a release build without it |
| Guides | for riders, for developers, for releases |

No permission, service, library or GPS request was added. Test numbers: dashboard 1,470 run, none fails, 11 skipped; receiver 7,901 run, 14 fail, the same names as before, 2 skipped. Lint: no new issue.
The final app ran on the Android 13 emulator and for a short time on Android 17. There the emulator's own location service froze and Android restarted itself; TOUR DECK showed "Searching for GPS" and did not crash.

## Batch 24: crash recovery and long use — approved and on GitHub

31 December 2026, branch `b24/crash-recovery-stability`, made from `b23/real-device-compatibility` at `b8a49e1`.
Every check, what was cut short, memory, what nobody tested: [TOUR_DECK_STABILITY.md](TOUR_DECK_STABILITY.md)

Android 13 emulator and automated tests only. The phone was not used.

**One fault found and mended:** after a crash while guiding, the route was gone. Now the app asks "Continue to …?" when it is opened again. It never starts by itself.

| Check | Result |
|---|---|
| Crashes, ended process, phone restart, location off, Android Auto ended | trip and odometer kept, one GPS service, no endless loop, nothing invented |
| Long runs | 15 and 30 minutes passed. **60 minutes cut short at 43, the first 2 hours at 11**: the emulator's Android restarted. Second try stopped by hand at 119 of 120 minutes. No crash of TOUR DECK |
| Dashboard tests | 1,462 run, none fails, 11 skipped (1,452 before) |
| Receiver tests | 7,895 run, 14 fail, the same names as before, 2 skipped (7,889 before) |
| Debug and release build | both succeed; release 41,874,530 bytes (41,874,510 before) |
| Lint | no new issue |

No permission, service, library or GPS request was added.

## Batch 23: on a real phone, at home — approved and on GitHub

31 December 2026, branch `b23/real-device-compatibility`, made from `b22/automated-testing-qa` at `917d3c0`.
Every test with its result, what was real and what was simulated, battery numbers, what nobody tested: [TOUR_DECK_REAL_DEVICE.md](TOUR_DECK_REAL_DEVICE.md)

Samsung Galaxy S20+ (SM-G985F), Android 13. No road, no real call, no contact.

| Fault found and mended | Cause |
|---|---|
| The heart did not follow Spotify | A rating that Spotify never tells counted before its own button |
| The road behind the arrow stayed bright | The map was never told how far the rider had come |
| After lost GPS it stayed bright until the next movement | The fade ends one place behind the arrow, also after a leap |
| The question for location was skipped on the very first start | Android rebuilds the first screen right after installing |

| Check | Result |
|---|---|
| Dashboard tests | 1,452 run, none fails, 11 skipped (1,430 before) |
| Receiver tests | 7,889 run, 14 fail, the same names as before, 2 skipped. Run before the last change, which touches only the dashboard's map line |
| Debug and release build | both succeed; release 41,874,510 bytes (41,857,622 before) |
| Lint | no new issue |
| Battery on the old battery of this phone | 14 % an hour standing, 20 % riding, 10 % with the screen off; short runs, no promise |
| One hour of use | no crash, no hang, memory steady; the app was closed every 12 minutes |
| 30 minutes without closing the app | **not done**: the phone became too hot (heat level 4) shortly after a restart |

No permission, service, library or GPS request was added.

## Batch 22: automated testing and quality — built and checked on the emulators, approved and on GitHub

31 December 2026, branch `b22/automated-testing-qa`, made from `b21/rendering-60fps-optimization` at `2a9dbc3`. Batch 23 has not been started.
How to run the tests, what each new one proves, the list of failures, weak spots, what nobody tested: [TOUR_DECK_TESTING.md](TOUR_DECK_TESTING.md)

**Nothing in the app itself changed.** The tests found no fault in it. New are tests, a report that compares failures by name, and a job for GitHub.

**Audit.** There were 1,354 dashboard and 7,857 receiver runs, wide on speed, trip, navigation, music, Bluetooth, calls, settings, weather, security and memory. Missing: the real
map panel with its camera, the whole dashboard screen, going to Self Auto and back many times, a comparison of failures by name, and the dashboard's tests on GitHub.

| Subject | Result |
|---|---|
| Map camera | each new place moves it once, over 1,000 ms; parked 0 times; hidden at most once in 10 s; no part of the page is composed for it. This was open since batch 19 |
| GPS and trip | one subscription and one trip through 12 visits to Self Auto; nothing lost or counted twice; the same trip after the phone was switched off and on |
| Dashboard | every part in its place of batch 3; each piece of news reaches only its own card; pages, quick taps, background and screens made anew leave nothing behind |
| Music, Bluetooth, calls | 120 rounds of changes with the same number of parts, listeners and threads; a call on each page leaves the page as it was |
| Self Auto | never opens without a tap; a lost session is not dialled again |
| Security | only one place in the code asks for GPS all the time; no permission and no library added |
| Proof | the app broken on purpose in 12 ways: each was noticed. The new tests run 6 times: no failure |

| Check | Result |
|---|---|
| Dashboard tests | 1,430 run, none fails, 11 skipped (1,354 before) |
| Receiver tests | 7,889 run, 14 fail, the same names as in the untouched original, 2 skipped (7,857 before) |
| Debug and release build | both succeed; release 41,857,622 bytes (41,857,594 before), debug 63,773,836 (the same) |
| Lint | no new issue |

| Emulators, two windows each, back to back | Android 13: batch 21 | Android 13: batch 22 | Android 17: batch 21 | Android 17: batch 22 |
|---|---|---|---|---|
| Standing, pictures drawn in 10 s | 0 / 1 | 0 / 0 | 1 / 0 | 0 / 0 |
| Standing, processor | 0.4 / 1.5 % | 0.8 / 0.6 % | 0.4 / 0.3 % | 0.4 / 0.2 % |
| Riding, processor | 24.6 / 24.4 % | 26.2 / 26.5 % | 18.3 / 19.5 % | 20.4 / 18.8 % |
| Map while riding, pictures a second | 65.0 / 64.8 | 64.6 / 63.2 | 60.6 / 63.0 | 62.7 / 59.8 |
| Speed changes, late pictures of the page | 0.9 / 0.8 % | 0.8 / 1.1 % | 1.2 / 1.1 % | 1.8 / 1.2 % |
| Speed changes, janky pictures | 3.2 / 3.3 % | 3.5 / 3.9 % | 3.3 / 3.5 % | 4.1 / 3.5 % |

The app code of both is the same, so these differences show how much the measurement itself varies.

Android 13 also: guidance with falling distance, new route after leaving the old one, location off and back, away and back, 20 returns. Ten live Self Auto sessions with
Android Auto on the same emulator: each connected, each ended, the connection service gone afterwards. In three more, one and the same GPS request of the app from
the first dashboard to the last. Closed Self Auto screens stayed in memory during the visits (up to 7 screens) and were gone 30 s and 5 returns later (2).
Dashboard made anew 5 times: 30 s later one old screen was still in memory on both Androids. On 17 it was gone at the count 60 s later, on 13 after the next returns: Android clears it a little later, it does not stay.
That answers the open question of batch 21. No crash on either.

Not tested: see the end of TOUR_DECK_TESTING.md. The new job has not run on GitHub yet. Self Auto was not run on Android 17.

## Batch 21: drawing and 60 pictures a second — built and checked on the emulator, approved and on GitHub

31 December 2026, branch `b21/rendering-60fps-optimization`, made from `b20/memory-cpu-optimization` at `5183d14`.
Method, baseline, every comparison, what the map costs, limits: [TOUR_DECK_RENDERING.md](TOUR_DECK_RENDERING.md)

The map already ran at the 60 pictures a second of the emulator, in batch 20 too. The dashboard did not draw evenly while the hand of the dial moved, and
drew once a second although nothing had changed. Both are mended. The looks are the same, checked point by point for the dial.
**The map while riding costs as much processor time as before:** the price is inside the map library, and nothing the app can set lowers it without
taking names or pictures away.

| Android 13 emulator, two windows each, back to back | Batch 20 | Batch 21 |
|---|---|---|
| Dashboard standing, pictures drawn in 10 s | 14 / 11 | 0 / 0 |
| Dashboard standing, processor | 2.3 / 1.5 % | 0.6 / 0.2 % |
| Speed changes: pictures of the page that came late | 2.7 / 2.4 % | 0.6 / 0.8 % |
| Speed changes: janky pictures | 4.9 / 5.0 % | 3.1 / 3.3 % |
| Speed changes: 95 / 99 % of the pictures within | 20 / 34 ms | 20 / 22 ms |
| Speed changes: main thread | 7.8 / 8.4 % | 5.0 / 5.3 % |
| Map while riding, pictures a second | 64 / 64 | 65 / 64 |
| Riding at a steady speed, processor | 24.4 / 24.9 % | 23.8 / 24.4 % (no real change) |

Android 17 shows the same: late pictures 4.8 / 4.3 → 1.9 / 1.5 %, janky 7.0 / 6.9 → 4.1 / 4.2 %, main thread 6.0 / 5.1 → 3.9 / 3.9 %.
Memory and the time of the graphics chip per picture did not change. Graphics use in percent cannot be read on the emulator.

| Check | Result |
|---|---|
| Debug and release build | both succeed; release 41,857,594 bytes (41,857,554 before), debug 63,773,836 (the same) |
| Dashboard tests | 1,354, none fails, 11 skipped (1,349 before) |
| Receiver tests | 7,857 run, the same 14 fail by name as in the untouched original, 2 skipped (the same as before) |
| New tests | the dial against its approved drawing at ten speeds; a panel is left alone when its neighbour changes (fails without the change); a new place does not compose the panel again |
| Lint | no new issue |
| Navigation, Android 13 | straight on and turns, distance to the turn right at every step, new route after leaving the old one, location off and back, away and back, zoom and moving by hand; no crash |
| Dashboard made anew 5 times | 1 screen left, as in batch 20 |
| Android 17 | the same states, and guidance (first time there) |

Known limits: the emulator paints the whole window for each picture, phones usually do not. The camera of the map itself has no automatic test, because the map library does not
run in unit tests; it was checked on the emulators. Still open for batch 22: an automatic test for how often the map is told something.

Not tested: any real phone, 90 and 120 Hz screens, slow graphics chips, long rides with a hot phone, Self Auto on Android 17.

## Batch 20: memory and processor — approved and on GitHub

31 December 2026, branch `b20/memory-cpu-optimization`, made from `b19/battery-resource-optimization` at `0f99383`.
Method, every state before and after, heap dumps, long runs, limits: [TOUR_DECK_MEMORY.md](TOUR_DECK_MEMORY.md)

Closed screens stayed in memory: each dashboard made anew with its whole map, and the closed Self Auto screen. Each return to the dashboard also left
Bluetooth objects behind. All of that is mended and proven with heap dumps. Long answers from the internet no longer hold up the dashboard.
No new permission, no new library, no change to the looks, to GPS, to the map or to the providers.

| Android 13 emulator | Before | After |
|---|---|---|
| Dashboard made anew 5 times, screens in memory | 6 | 2, then 1 |
| The same, Java memory | 7.0 MB | 4.7 MB |
| Message objects after 45 returns | 177 | 42 |
| Longest stop of the main thread with a route of 2,038 km | 92 to 110 ms | 30 to 38 ms |
| Memory and processor in ordinary use without the cases above | see the document | no clear change |

| Check | Result |
|---|---|
| Debug and release build | both succeed; release 41,857,554 bytes (41,857,518 before), debug 63,773,836 (the same) |
| Receiver tests | 7,857 run, the same 14 fail as in the untouched original, 2 skipped (7,851 before) |
| Dashboard tests | 1,349, none fails, 11 skipped (1,318 before) |
| New tests against the old code | 25 of the 37 new runs fail there, as they should; the others check what must stay as it was |
| Lint | no new issue |
| Android 13 emulator | ten states, five runs of 30 minutes and one of batch 19, about 22 minutes mixed with the finished build, process ended by force; no crash |
| Android 17 emulator, release build | dashboard, riding, Music page, hidden recording, returns, dashboard made anew; same gain with song access on; no crash |

Not proven: that dropping map parts when Android is short of memory (new, `MapPane.kt`) saves much. For batch 22: an automatic test for how often the map is told something (open since batch 19).

Not tested: any real phone, phones with little memory, runs of several hours, real headsets and calls, USB and wireless.

## Batch 19: battery and resources — approved and on GitHub

30 December 2026, branch `b19/battery-resource-optimization`, made from `b18/background-services-lifecycle` at `0216657`.
Method, every state before and after, network, wake locks, battery estimate, limits: [TOUR_DECK_BATTERY.md](TOUR_DECK_BATTERY.md)

The map drew about 25 pictures a second while nothing moved, because each GPS place told it the same things again. It also kept gliding
under other pages. Both are mended, and a message inside the app goes out once a minute instead of every second without Self Auto.
GPS, trip, guidance, sound, calls and Bluetooth work as before. No new permission, no new library, no change to the looks.

| Processor time, percent of one core, Android 13 emulator | Before | After |
|---|---|---|
| Dashboard, standing | 14.4 / 14.3 | 1.9 / 1.4 |
| Dashboard over Self Auto | 30.5 / 25.5 | 2.6 / 2.8 |
| Music page, riding | 58.2 | 8.7 / 6.4 |
| Dashboard, riding | 43.7 / 42.7 | 42.7 / 41.4 (left alone, batch 21) |
| Guidance, riding | 52.2 / 48.8 | 49.0 / 50.9 (left alone, batch 21) |
| Hidden, recording | 0.3 / 0.4 | 0.4 |

| Check | Result |
|---|---|
| Debug and release build | both succeed; release 41,857,518 bytes, debug 63,773,836, both the same size as before (the contents differ) |
| Receiver tests | 7,851 run, the same 14 fail as in the untouched original, 2 skipped (7,845 before) |
| Dashboard tests | 1,318, none fails, 11 skipped (1,314 before) |
| Lint | no new issue |
| Android 13 emulator, release build | all states measured, distance right under a covered map and hidden, no crash |
| Android 17 emulator, release build | dashboard, Music page, hidden recording; no crash |

The first change, the rider's dot, is proven by measurement only; there is no automatic test for how often the map library draws.

Not tested: any real phone, battery life, long rides, real headsets and calls, USB and wireless, guidance and Self Auto on Android 17.

## Batch 18: background work and lifecycle — approved and on GitHub

30 December 2026, branch `b18/background-services-lifecycle`, made from `b17/permissions-security` at `c52e433`.
Audit, owners, rules of each Android version, measurements, limits: [TOUR_DECK_LIFECYCLE_ARCHITECTURE.md](TOUR_DECK_LIFECYCLE_ARCHITECTURE.md)

There was one owner per job already. Mended: a recording that Android cut off never came back and nobody was told; the notice said
"Recording" without GPS; a paused trip used GPS in the background; Self Auto could be started again without the rider.
No new permission, no new library, no change to the connection code.

| Check | Result |
|---|---|
| Debug and release build | both succeed; release 41,857,518 bytes (41,844,694 before), debug 63,773,836 (60,763,598 before) |
| Receiver tests | 7,845 run, the same 14 fail as in the untouched original, 2 skipped (7,772 before) |
| Dashboard tests | 1,314, none fails, 11 skipped (1,298 before) |
| Lint | no new issue |
| Android 13 emulator, release build | process ended while hidden, during guidance and with Self Auto; Android Auto crash; restart of the device; location, network and Bluetooth off; permission taken away; swiped away; no crash |

Not tested: any real phone, background rules of phone makers, long rides, battery life, Android versions other than 13 at run time.

## Batch 17: permissions and security — approved and on GitHub

30 December 2026, branch `b17/permissions-security`, made from `b16/android-compatibility` at `551bbbd`. Findings, changes, permissions, open doors, remaining risks: [TOUR_DECK_SECURITY.md](TOUR_DECK_SECURITY.md)

No critical finding, one high, eight medium, five low. The high one: a web page or another app could choose whom Self Auto connects to.
Closed. Seven permissions are gone, the questions come one by one where they are needed, the log no longer holds names, addresses,
street names or positions, and trips no longer go to the cloud backup. The connection code for USB and wireless was not changed.
No new library.

| Check | Result |
|---|---|
| Debug and release build | both succeed; release 41,844,694 bytes (41,855,021 before), debug 60,763,598 |
| Receiver tests | 7,772 run, the same 14 fail as in the untouched original, 2 skipped (7,750 before) |
| Dashboard tests | 1,298, none fails, 11 skipped (1,286 before) |
| Lint | no new issue |
| Android 13 emulator, release build | outside starts, links and commands refused; Self Auto, screen-off trip, shortcut and lost permissions work; no crash |

One receiver test wanted a network name in the log text and was changed; the full run after that has only the 14 old failures. Three
more tests were changed for the same kind of reason: they had checked the open doors and the
private log lines.

Not tested: any real phone, USB, wireless, car units, a real cloud backup. This was no professional penetration test.

## Batch 16: Android 8 to the newest — approved and on GitHub

30 December 2026, branch `b16/android-compatibility`, made from `b15/settings-customization` at `87aacae`.
Every version, how it was checked, permissions, limits: [TOUR_DECK_ANDROID_COMPATIBILITY.md](TOUR_DECK_ANDROID_COMPATIBILITY.md)

Five faults were found and mended:

| Fault | Who had it |
|---|---|
| no route: the route server only speaks TLS 1.3 | Android 8, 8.1, 9 |
| no map without Vulkan, and stores would have hidden the app | some older phones |
| a refused start of the GPS service ended the app | Android 8 and newer, in rare moments |
| an old GPS message without details would have ended the app | Android 8 and 9 |
| landscape is ignored on tablets and open foldables | Android 16 |

One library was exchanged for its edition with two renderers, same version. No new permission or service. `minSdk` 26. No emulator, system
image or SDK part was downloaded.

| Check | Result |
|---|---|
| Debug and release build | both succeed; release 41,855,021 bytes (30,713,732 before: the second map renderer is 11.1 MB), debug 60,763,823 |
| Receiver tests | 7,750 run, the same 14 fail as in the untouched original, 2 skipped (7,487 before) |
| Dashboard tests | 1,286, none fails, 11 skipped because they are about other versions (684 before) |
| Of these on simulated Android 9, 10, 11, 12, 13, 14, 15 and 16 | GPS, trip, odometer, calls, Bluetooth, settings, start and return; none fails |
| Calls newer than Android 8 without a check (lint) | none in `os`; none new in the receiver |

Android 13 emulator, release build:

| Check | Result |
|---|---|
| Updated over batch 15 | odometer 37.4 km and trip 7.0 km stay |
| Route, guidance, screen off, a call, process ended, GPS off, no internet, large text | as before; without the answer permission the card offers the phone app |
| Self Auto: start, back, again, Android Auto crashes | one session, one GPS service, connected again |
| Test build forced to OpenGL and to the app's own TLS 1.3 | map, search and route came; it looks the same |
| Memory | 101 to 105 MB on Home without Self Auto |

An Android 17 emulator that was already here ran for a few minutes, read-only: start, map, weather, a planned route, recording with the
screen off, a call, Back, Settings, only approximate location. No crash.

Not tested: any real phone, Android 8 to 12 and 14 to 16 on an emulator, a tablet or foldable, 16 KB pages while running.

## Batch 15: settings and customization — approved and on GitHub

30 December 2026, branch `b15/settings-customization`, made from `b14/self-auto-integration` at `e34de9e`. Batch 16 has not been started.
Every setting, its default, what a reset does, what was left out and why: [TOUR_DECK_SETTINGS.md](TOUR_DECK_SETTINGS.md)

Before, six choices stood on one short page and three preferences were read in three places. Now `DeckSettings` keeps the 22 settings of
TOUR DECK OS and the receiver keeps its own five. The page has eight groups. The three older keys were kept, so earlier choices still count.
A new installation looks and behaves as in batch 14.

No new permission, dependency or service. USB, wireless and the Android Auto protocol were not changed. `minSdk` 26.

| Check | Result |
|---|---|
| Debug and release build | both succeed; release 30,713,732 bytes (30,679,124 before), debug 49,606,158 |
| Receiver tests | 7,487 run, the same 14 fail as in the untouched original, 1 skipped (7,482 before) |
| Dashboard tests | 684, none fails, 3 skipped (623 before) |
| Calls newer than Android 8 without a check (lint of `os`) | none |

Android 13 emulator, release build, with the real Android Auto app on it; position and calls are simulated:

| Check | Result |
|---|---|
| Updated over batch 14 | odometer 36.4 km and trip 6.1 km stay |
| mph, miles, hidden cards | on Home at once; still there after ending the process and after switching the phone off and on |
| Both cards hidden, then a call | the call card shows as before |
| Brightness, left and right | at once; Android's own brightness stays as it was |
| Keep the dashboard on | the screen is held only when chosen, never by the Settings page |
| Directions in miles, map with north on top | "In 0.3 miles, turn right", the arrow turns and the map does not |
| Off the route with new routes switched off | no question to the route service; switched on again, a new route comes |
| Settings opened during a Self Auto session | the session stays, one GPS service |
| Android Auto crashes, connecting again off / on | waits for a tap / connected again |
| Reset | asks first; settings at their defaults, odometer 37.4 km and trip 7.0 km stay |
| Location not allowed | the page says so and asks for nothing; a tap opens Android's page |
| Memory, GPS | 122 MB on Home without Self Auto; one GPS request |

Found on the emulator and mended, each with a test: brightness and direction only counted after leaving the page; with both cards hidden
the word "Odometer" was cut; with north on top the arrow stood too low.

Seen once: Android on the emulator restarted itself. Its simulated GPS driver hung in a function that TOUR DECK does not use, and all
apps ended with it. Afterwards the settings, trip and odometer were there.

Not tested: a real phone, brightness in sunlight, voice volume and pausing music by ear, a second phone on a cable or Wi-Fi, Android 8.
Processor use and battery were not measured.

## Batch 14: Self Auto integration — approved and on GitHub

30 December 2026, branch `b14/self-auto-integration`, made from `b13/calls-communication` at `09e6600`. Batch 15 has not been started.
Owners, states, dialling again, limits: [TOUR_DECK_SELF_AUTO.md](TOUR_DECK_SELF_AUTO.md)

The audit found one owner each for GPS, trip, receiver, music, Bluetooth and calls, so nothing was rebuilt. These faults were found
and mended:

| Fault | Now |
|---|---|
| Leaving Self Auto while it was reconnecting, then picking it again: "Reconnecting" for ever, nobody dialled | it connects, or says after about 40 seconds what to do |
| Android Auto crashed while the rider was on the dashboard: it came back over the dashboard by itself | the dashboard stays; the tile says "Disconnected", a tap connects |
| The connection service and its notification stayed after the end of a session | they end when the rider is on the dashboard |
| After a crash or a swipe-away Android could start that service again without a session | it ends at once |
| Any app could open the Android Auto screen | closed to other apps |
| The dashboard did not show what Android Auto is doing | the Self Auto tile does |

USB, wireless and the Android Auto protocol were not changed. No new permission or dependency. `minSdk` 26.

| Check | Result |
|---|---|
| Debug and release build | both succeed; release 30,679,124 bytes (30,678,700 before), debug 49,544,425 |
| Receiver tests | 7,482 run, the same 14 fail as in the untouched original, 1 skipped (7,468 before) |
| Dashboard tests | 623, none fails, 3 skipped (617 before) |
| Calls newer than Android 8 without a check (lint of `os`) | none |

Android 13 emulator, release build, with the real Android Auto app on it; position, calls and music player are simulated:

| Check | Result |
|---|---|
| Four taps at once on Self Auto | one session |
| Android Auto crashes while in Self Auto | connected again by itself, as in batch 5 |
| Picked again a second after a crash | "Reconnecting", then connected |
| Server gone for good | gives up after 38 seconds and says how to start it |
| Android Auto's picture after switching and after a crash | comes back |
| Ride of 1.55 km with Self Auto in the middle | trip 4.6 to 6.1 km, odometer 34.9 to 36.4 km; the route went on |
| GPS | one request of TOUR DECK |
| Music | playing went on, paused stayed paused |
| Call answered during Self Auto | the connection stays; "On a call" on Home afterwards, gone when it ends |
| Bluetooth off and on, screen off and on during Self Auto | the connection stays |
| TOUR DECK itself crashes in Self Auto | the dashboard opens, no service is left over |
| Memory | 148 MB with Self Auto connected |

Tried and dropped: letting a lost session come back without its picture. Android Auto then put a page of its own over the dashboard.

Seen once: 90 seconds after the emulator had started, Android closed TOUR DECK as not responding during a switch. The emulator was out of
memory and swapping, and the app was still drawing. Afterwards 20 switches in a row went right, without a freeze. To be watched on a real phone.

Not tested: a second phone on a cable or on Wi-Fi, a real phone, a real headset, two voices at once (dashboard guidance and Google Maps),
Android 8. Processor use and battery were not measured.

## Batch 13: calls and communication — approved and on GitHub

30 December 2026, branch `b13/calls-communication`, made from `b12/bluetooth-connectivity` at `f46903c`. Batch 14 has not been started.
States, permissions, Android versions, limits: [TOUR_DECK_CALLS.md](TOUR_DECK_CALLS.md)

New: the dashboard shows an incoming call on every page, with Answer and Reject, and a call in progress with End. Permissions are asked
for on the Phone page after an explanation. Names and numbers are not stored or logged. No new dependency, nothing in the background.
The receiver's code was not changed; the GitHub build's manifest has one more permission. `minSdk` 26.

| Check | Result |
|---|---|
| Debug and release build | both succeed; release 30,678,700 bytes (30,661,472 before), debug 49,543,997 |
| Receiver tests | 7,468 run, the same 14 fail as in the untouched original, 1 skipped |
| Dashboard tests, simulated calls | 617, none fails, 3 skipped (495 before) |
| Calls newer than Android 8 without a check (lint of `os`) | none |

The first full run of the dashboard tests ended early: the test process ran out of its 512 MB. It now gets 1 GB, as the receiver's
tests already do, and the whole set was run again.

Android 13 emulator, release build, calls from its **simulated phone line** through Android's real phone software:

| Check | Result |
|---|---|
| Permission not given, refused, given | nothing shown and no crash; no second question; then it works |
| No right to the number, number, contact | "Caller not shown", the number, the name |
| Answer, Reject, End; outgoing call | the phone did it each time |
| Caller gives up; answered with a headset key | "Not answered here"; "On a call" |
| Five calls within seconds | no card left over, no crash |
| Dashboard left and opened again, during and after a call | the call that is on is shown, an old one is not |
| Music that gives way by Android's sound rules | paused and went on by itself; paused by the rider, it stayed paused. TOUR DECK sent nothing |
| Virtual headset for calls | named on the card; answered and hung up from it. Sound route the same with our button as with Android's |
| Headset lost during a call | the call stays, the card stays |
| Guided ride | turn, arrival and route stay visible; guidance goes on |
| Self Auto | Android Auto shows the call itself, no second card; the connection stays; nothing old after coming back |
| Our lines in the log | no name, no number |

Found and mended: a call that already rang when the dashboard opened was called "Unknown caller"; now "Caller not shown", because the
number was missed and not hidden. The card's text lay under Android's own call message.

Guided ride, processor in % of a core: 44, 51, 51 (batch 12: 43, 47, 58), memory 136 MB (140). No clear difference. One GPS request.
Start, six each in turn: batch 12 0.8 to 5.3 s, batch 13 0.9 to 2.0 s; too noisy to compare. Battery use was not measured.

Known: Android's own call message covers part of the gauge on Home; only the phone app could prevent that.

Not tested: a real phone, SIM or caller, a real headset or helmet, two calls at once, phone apps of Samsung and others, Android 8.

## Batch 12: Bluetooth connectivity — approved and on GitHub

30 December 2026, branch `b12/bluetooth-connectivity`, made from `b11/live-weather` at `cc81859`. Batch 13 has not been started.
States, permission, limits: [TOUR_DECK_BLUETOOTH.md](TOUR_DECK_BLUETOOTH.md)

New: one owner for the Bluetooth state. The header shows whether a device is connected and opens a page with its name and use; Settings
has a Bluetooth row; the Music page names the output. TOUR DECK looks only: it does not search, pair or connect. No new dependency, no
polling, nothing in the background. The Bluetooth code of Android Auto was not changed. `minSdk` 26.

| Check | Result |
|---|---|
| Debug and release build | both succeed; release 30,661,472 bytes (30,660,588 before), debug 52,029,303 |
| Receiver tests | 7,467 run: the same 14 fail as in the untouched original, 1 skipped, and the Settings test, which expected one row less. It was corrected and a test for the new row added; both pass |
| Dashboard tests, simulated Bluetooth | 495, none fails, 3 skipped (419 before) |
| Calls newer than Android 8 without a check (lint of `os`) | none |

Android 13 emulator, release build, with a **virtual** headset and speaker that paired with Android's real Bluetooth software:

| Check | Result |
|---|---|
| Paired but not connected | "No device connected" |
| Connect, lose the link, connect again | name, dots and output follow; the time of the loss is shown |
| Two devices, one leaves | "2 devices connected", then the name of the other |
| Radio off and on, in the dashboard and in Settings | shown at once |
| Permission refused, given, taken back | no names without it, no crash, no question by itself |
| Device leaves while the app is in the background, process ended | read anew, nothing old is shown |
| Music when the headset leaves | the session stays; the output changes to "Phone speaker" |
| Self Auto with a headset connected | connects, stays, and is still there after a visit to the dashboard |
| Guided ride with music | speed, trip, odometer, route, weather and music work; one GPS request |

Found and mended on the emulator: with nothing connected the state stayed "not known", because this Android offers hearing aids and LE
Audio and never answers for them.

Guided ride, processor in % of a core: batch 11 54, 64, 25; batch 12 43, 47, 58. Memory 130 and 140 MB, start 2.4 and 1.8 s. Too noisy
to show a difference. Battery use was not measured. The emulator's own Android restarted twice in one long run; its GPS driver had
hung, as it did three times the day before this batch.

Not tested: a real Bluetooth device or phone, calls, hearing aids, LE Audio, watches, sound that really arrives, Android 8.

## Batch 11: live weather — approved and on GitHub

30 December 2026, branch `b11/live-weather`, made from `b10/odometer-trip-meter` at `548f975`. Batch 12 has not been started.
Providers and their terms, rules for asking and keeping, limits: [TOUR_DECK_WEATHER.md](TOUR_DECK_WEATHER.md)

New: real weather on the dashboard card and on a page of its own with the next 48 hours, from MET Norway. No key, no cost, no new
permission, no new dependency, no second GPS request. The card keeps its place and size. `minSdk` 26.

| Check | Result |
|---|---|
| Debug and release build | both succeed; release 30,660,588 bytes (30,625,787 before), debug 52,028,459 |
| Receiver tests | 7,466 run, the same 14 fail as in the untouched original, 1 skipped |
| Dashboard tests, with made-up answers | 419 run, all pass (326 before) |
| Calls newer than Android 8 without a check (lint of `os`) | none |

With the **real service**, Android 13 emulator, release build, places set by hand:

| Check | Result |
|---|---|
| Bengaluru | 21 °C, 81 % humidity, 14 km/h from the east, no rain: the service said 21.3, 80.9, 3.9 m/s from 86°, 0.0 mm |
| Chennai | its own weather, named "Chennai District" because the map data has no town there |
| Restart of the app | the kept forecast, no new question |
| Internet off and on | "Cached" with its time, then live again without a new question |
| 300 km away without internet | the old city's weather is not shown |
| Location off, not allowed, allowed again | "Cached" and the reason; "Allow location" on the page |
| Only approximate location | live weather, no GPS request |
| Guided ride with music, Self Auto | speed, trip, odometer, route, music and Android Auto work; one GPS request; no crash |

The emulator found four faults, all mended: GPS had a place but the weather waited 15 seconds for the network's; the page offered "Try
again" where only a permission helps; humidity was cut and not rounded; Chennai had no name.

Batch 10 and 11 in turn, the same guided ride: processor 39, 57, 56 against 60, 55, 55 % of a core; memory 134 against 141 MB; start 2.5
against 2.2 s. No clear difference beyond the noise. Battery use was not measured.

Not tested: a real phone, real rain on the real service, a real refusal (429) or slow answer of the service (made-up answers only),
Android 8. Open before a release: a contact address for the service, and a person who accepts its terms.

## Batch 10: software odometer and trip meter — approved and on GitHub

29 December 2026, branch `b10/odometer-trip-meter`, made from `b9/gps-speedometer` at `45abb20`. Batch 11 has not been started.
Rules for distance, states of a trip, storage, limits: [TOUR_DECK_ODOMETER.md](TOUR_DECK_ODOMETER.md)

New: pause, resume, start, finish and reset of a trip; total time and highest speed; honest states of the odometer; odometer,
open trip and history in one database with a second copy. The dashboard looks as in B3; the word "Trip" has a second line with the
moving time or why nothing is counted. No new GPS request, permission, dependency or cost. `minSdk` 26.

Found and mended: a tunnel or any gap added a straight line nobody measured; after a long stop one wrong place kilometres away
was counted; phones without a GPS speed counted nothing; finishing a trip was two steps that could come apart; a damaged
database was deleted by Android without a word; the Self Auto page showed the trip as it was when it opened.

| Check | Result |
|---|---|
| Debug and release build | both succeed; release 30,625,787 bytes (30,615,075 before), debug 52,027,815 |
| Receiver tests | 7,466 run, the same 14 fail as in the untouched original, 1 skipped |
| Dashboard tests | 326 run, all pass (322 before) |
| Calls newer than Android 8 without a check (lint of `os`) | none |

One older test was changed on purpose: a minute in a tunnel counted as a straight line and now adds nothing.

Android 13 emulator, release build, made-up GPS at 72 km/h. What the route says and what the app counted, to 0.1 km:

| Check | Result |
|---|---|
| Update from batch 9 | 24.1 km and 18.6 km came along |
| Ride of 400 m; app killed during 200 m; 200 m a kilometre further on | right each time, the hole is not counted |
| Location off and on 2 km away; one jump; 200 m in the background | only what was ridden |
| Phone restarted during a ride | nothing missing, no jump (a first version accepted 820 m here and lost 160 m; both mended) |
| Permission taken away during a ride | trip and odometer kept |
| Paused 120 m, also with Self Auto open; resumed | nothing, then right |
| Finish, reset, delete | odometer unchanged |
| Dashboard, panel beside Android Auto, Trips, Self Auto page | the same numbers |
| Guidance, music, dial, one GPS request | work; no crash |

Batch 9 and 10 in turn, the same guided ride: processor 48, 45, 52 and 44, 46, 53 against 44, 44, 51 % of a core; memory 141 and
145 against 142 MB. No difference beyond the noise. Battery use was not measured.

Not tested: a real phone, a real ride, how exact the distance is on the road, Android 8.

## Batch 9: GPS speedometer — approved and on GitHub

29 December 2026, branch `b9/gps-speedometer`, made from `b8/music-media-system` at `8f666b0`.
How the speed is calculated, every state, units, limits: [TOUR_DECK_SPEEDOMETER.md](TOUR_DECK_SPEEDOMETER.md)

The B3 dial looks as before. New is what is behind it, a choice of km/h or mph, and that the panel beside Android Auto and the
speed alert use the same checked speed as the dial. No new GPS request, permission, dependency or cost. `minSdk` 26.

Found and mended: a receiver that sent broken speeds kept the last good one on the dial for ever; two different wild speeds in a
row were believed; without a speed from GPS a ride of up to about 36 km/h could be shown as 0.

| Check | Result |
|---|---|
| Debug and release build | both succeed; release 30,615,075 bytes (30,614,627 before), debug 52,017,215 |
| Receiver tests | 7,431 run, the same 14 fail as in the untouched original, 1 skipped |
| Dashboard tests | 322 run, all pass (291 before) |
| Calls newer than Android 8 without a check (lint of `os`) | none |

One older test was changed on purpose: without a speed from GPS, standing is now shown after three quiet reports in place of two.

Android 13 emulator, release build, made-up GPS:

| Check | Result |
|---|---|
| Ride 0 to 72, hard braking to 0, up to 188, down to 60 km/h, filmed | number and hand agree in every one of 86 pictures |
| Nothing arrives; rough place; rough place with a sure speed; negative speeds | lost; weak; speed shown; waiting for the speed |
| Location switched off and on | said at once, back with the next report |
| mph: dial, panel, average, alert, after a restart | right, all together |
| Home screen and back; guidance, trip, odometer, music, Self Auto | work |
| GPS requests of the app; crashes | one; none |

Batch 8 and 9, the same guided ride with a new speed every second, once each: processor 43, 49, 53 and 44, 50, 53 % of a core; memory
131 and 140 MB; start 2.1 and 2.2 s. No difference beyond the noise. Battery use was not measured.

Not tested: a real phone, a real ride, how exact the speed is on the road, Android 8.

## Batch 8: music and media — done on the emulator, approved

29 December 2026, branch `b8/music-media-system`, made from `b7/route-guidance` at `103e4ab`.
How it works, what each button needs, access, every check: [TOUR_DECK_MEDIA_ARCHITECTURE.md](TOUR_DECK_MEDIA_ARCHITECTURE.md)

**Spotify and YouTube Music are not tested with a song.** Both want a login on the emulator. Only their signed-out sessions
were seen. No new dependency, permission, key or cost. `minSdk` 26.

| Check | Result |
|---|---|
| Debug and release build | both succeed; release 30,614,627 bytes (30,598,195 before), debug 52,564,788 |
| Receiver tests | 7,428 run, the same 14 fail as in the untouched original, 1 skipped. Run before a last helper for tests in `MediaHub` |
| Dashboard tests | 291 run, all pass (237 before) |
| Calls newer than Android 8 without a check (lint of `os`) | none |
| Emulator, Android 13, made-up players | songs, buttons, switching, call, killed player, access on and off, return; no crash |
| Guidance, trip, Self Auto on the emulator | work as before; one GPS request |

Batch 7 and 8 on the same guided ride, twice each: processor 49 to 52 and 33 to 34 % of a core before, 30 to 32 and 34 to 37 % now
(the first run of batch 7 was on a freshly started emulator and does not count); memory 131 and 143 MB before, 142 and 140 MB
now. No difference beyond the noise. No player was open in at least part of these runs, so the cost of music alone was not measured.

Not tested: real music apps with an account, Bluetooth headphones, any real phone, Android 8.

## Batch 7: route guidance and motorcycle routing — done on the emulator, approved

29 December 2026, branch `b7/route-guidance`, made from `b6/maps-navigation` at `32fc657`.

- Provider check, terms, costs: [TOUR_DECK_ROUTING_PROVIDER_AUDIT.md](TOUR_DECK_ROUTING_PROVIDER_AUDIT.md)
- Motorcycle routes and how providers are built in: [TOUR_DECK_MOTORCYCLE_ROUTING.md](TOUR_DECK_MOTORCYCLE_ROUTING.md)
- Leaving the route, new routes, turns, voice: [TOUR_DECK_ROUTE_GUIDANCE.md](TOUR_DECK_ROUTE_GUIDANCE.md)

**A normal build still offers car routes only.** Motorcycle routes are built and tested, but need a route server that may
be used for this product. The free one may not. No new dependency, permission, key or cost. `minSdk` 26.

### Tests

| Check | Result |
|---|---|
| Debug and release build | both succeed |
| Receiver tests | 7,428 run, the same 14 fail as in the untouched original, 1 skipped. Run before two last changes in `os` (map frame, one picture) |
| Dashboard tests | 237 run, all pass (175 before) |
| Calls newer than Android 8 without a check (lint of `os`) | none |

Simulated GPS in automated tests, not a real road:

| | Result |
|---|---|
| False "off the route" in 1,000 rides of ten minutes, on the line, GPS error about 15 m with leaps of 120 m | 1 ride |
| A real turn away at 43 km/h, 500 times | seen after 8.8 s on average, 12 s at most |
| Work per GPS fix | 5 microseconds on the Mac |

Android 13 emulator (Pixel 7), release build, real answers of the servers, simulated GPS:

| Check | Result |
|---|---|
| Motorcycle route to Mysore Palace (test build with the FOSSGIS server) | 164 km, 5 h 18 min, not on the expressway, 3 choices, 4.4 s for two questions |
| Car route to the same place | 141 km, 1 h 57 min, on the expressway, 1.2 s, with the note about motorcycles |
| City ride with a roundabout | each turn said once ahead and once at the turn |
| Leaving the route | new route in the direction of travel; the server answered in 0.2 to 0.6 s |
| Leaving it without internet | no question asked; new route 1 s after the network was back |
| Riding back on the same road | new route after about 150 m |
| Mute | silent, screen goes on |
| Location off and on; process ended | paused and back; guidance back by itself |
| GPS requests of the app; crashes | one; none |

Batch 6 and 7 on the same guided ride, twice each: processor 38, 34, 38, 35 % of a core before, 30, 34, 30, 35 % now; memory 140 and
149 MB before, 145 and 142 MB now; start 1.19 and 0.99 s before, 1.18 and 0.98 s now. No difference beyond the noise. The frame
counter saw only about one frame a second, because it does not count the map, so nothing is claimed about the map's frame rate.

### Not tested

- Any real phone, real GPS, a real ride, a real phone call during a spoken turn
- Whether the travel times of either server are right
- Android 8: only lint, and automated tests on simulated Android 9 and 15

### Known limits

- Car routes can use roads closed to motorcycles. The app says so before the start, not at the road.
- Riding back without internet, the card says "Head back to the marked line" although the rider is on it.
- During one check the emulator lost its connection for a moment: "No connection", and Retry worked.
- Everything else from batch 6 stays, also Self Auto's mostly black picture-in-picture window.

## Batch 6: maps and navigation — done on the emulator, approved

29 December 2026, branch `b6/maps-navigation`, made from `b5/navigation-lifecycle` at `6daec20`.

- What was found and changed, tests, measurements: [TOUR_DECK_MAP_ARCHITECTURE.md](TOUR_DECK_MAP_ARCHITECTURE.md)
- For riders: [TOUR_DECK_NAVIGATION_GUIDE.md](TOUR_DECK_NAVIGATION_GUIDE.md)
- Providers, costs, licences: [TOUR_DECK_MAP_PROVIDER_AND_LICENSES.md](TOUR_DECK_MAP_PROVIDER_AND_LICENSES.md)

Same providers, same look, same page navigation, same single GPS request. No new dependency, permission, key or cost. `minSdk` 26.
`PRIVACY.md` said that nothing is sent to anyone; it now names what the map, search and route services get.

### Tests

| Check | Result |
|---|---|
| Debug and release build | both succeed |
| Receiver tests | 7,428 run, the same 14 fail as in the untouched original, 1 skipped |
| Dashboard tests | 175 run, all pass (99 before) |
| Calls newer than Android 8 without a check (lint of `os`) | none |

On the Android 13 emulator (Pixel 7), release build, with real answers of the services:

| Check | Result |
|---|---|
| Suggestions while typing; results with kind, distance, address | works |
| Route to Mysore Palace; city route with two choices | works |
| Ride: pages back and forth, home and return, screen off and on | same guidance, one GPS request |
| Process ended by Android during guidance | route and guidance come back |
| Location off and on while riding | paused, then goes on; 3 of 3 back within a few seconds |
| Off the route without internet, then internet back | said so; then a new route by itself |
| Search without internet, then internet back | said so; then searched by itself |
| Heard Island, which no road reaches | "No route. No road leads from here to this place." |
| Moving the map, zoom buttons, back to the rider | works |
| Crashes | none |

### Not tested

- Any real phone, real GPS, a real ride
- Android 8: only lint, and automated tests on simulated Android 9 and 15. No Android 8 emulator was used.
- The route service being overloaded, and a map that fails to load while online: automated tests only

### Known limits

- Car routes and car times, without live traffic. They can use roads closed to motorcycles.
- The free route server is for light use only. A public release needs another one.
- No offline maps.
- Self Auto's picture-in-picture window is mostly black, as in batch 4 and 5.

## Batch 5: navigation and lifecycle — done on the emulator, approved

29 December 2026, branch `b5/navigation-lifecycle`, made from `b4/design-system` at `a876511`. Batch 6 has not been started.

How it works: [TOUR_DECK_NAVIGATION_ARCHITECTURE.md](TOUR_DECK_NAVIGATION_ARCHITECTURE.md) and
[TOUR_DECK_LIFECYCLE_ARCHITECTURE.md](TOUR_DECK_LIFECYCLE_ARCHITECTURE.md).

### What was wrong and is fixed

- Opening Self Auto a second time destroyed the dashboard behind it, with its map and open page. Both stay now.
- When Android ended the process, the route and the typed search were gone. Both come back, and guidance goes on.
- Quick taps could open a screen twice, and a quick double Back could leave the app.
- An old dashboard that closed late could switch off the music and status listeners of the new one.
- Location was asked for again on every start after a refusal, and "Allow" did nothing once Android showed no question any more.
- Taking away a permission could make the phone page or the GPS service crash.
- Spoken directions went on although the sound had been refused or taken by another app.
- Which button opens which screen was written in several files. It is one table now.

No change of the look, no new dependency, no new permission. `minSdk` is still 26.

### Tests

| Check | Result |
|---|---|
| Debug and release build | both succeed |
| Receiver tests | 7,428 run, the same 14 fail as in the untouched original, 1 skipped; 10 more than in batch 4 |
| Dashboard tests | 99 run, all pass (71 before) |
| Calls newer than Android 8 without a check (lint of `os`) | none |

New tests: every destination, nested pages, Back, quick taps, unknown pages, saved state, recreation, permission answers, lost
GPS, refused sound, one owner for listeners. No old test was removed or made weaker; two had to follow changed signatures.

On the Android 13 emulator (Pixel 7), release build:

| Check | Result |
|---|---|
| Dashboard and Self Auto, back and forth | the same two screens every time, one of each |
| Self Auto: home button and return, screen off and on, stop, connect again | works, one GPS subscription |
| Android Auto ended from outside | first it did not come back; fixed, see "Self Auto did not reconnect" |
| Picture in picture and back | works, but see known problems |
| Process ended by Android during search, and during guidance | page, text, route and guidance come back |
| Screen recreated three times by Android | the page stays |
| Three taps at once on Trips; two quick Backs | one Trips page; the app stays open |
| Location switched off, no network, incoming call | shown, and recovers by itself |
| Location refused for good | said on the map and gauge, no question; "Allow" opens the app's page in Android's settings |
| Crashes | none |

### Self Auto did not reconnect

Found in the check above, looked into and fixed after the first commit of this batch.

- **Cause, in the receiver:** after a lost session it dialled once, 3 seconds later. Android Auto's server was still down, the
  dial was refused, and nothing was tried again, while the screen went on saying "Retrying". The server was back about
  8 seconds after the crash. Transport, service ownership and the emulator were not the cause.
- **Also found:** "Disconnect" between two dials did not call off the next one (seen in the code, not reproduced before the fix).
- **Fix:** see "Self Auto comes back" in the lifecycle document. No change of the layout.

| Case (Android 13 emulator, Android Auto 18.2, release build) | Before | After |
|---|---|---|
| Android Auto's session process crashes | never came back (watched 20 s) | 3 of 3 came back; picture 5, 11 and 14 s after the loss |
| Forced stop, server turned on by hand during the retries | no dial | connects on return to the app, picture 2 s later |
| Forced stop, server stays off | "Retrying" without end | 13 dials in 40 s, then the page that says what to do |
| "Disconnect" between two dials | not tried | no further dial in 12 s |

One of each screen, one `AapService` and one GPS subscription throughout. The version before the last change dialled while
Android Auto's settings were in front and made its server go silent; that is why it waits for the screen now.
In one run the emulator's Android restarted itself, blocked in its own GPS service; the run was repeated.
A real phone was not tried.

### Measurements (emulator, same ride, one after the other)

| | Batch 4 | Batch 5 |
|---|---|---|
| Frames in 12 s | 518 | 516 |
| Late | 5.02 % | 5.04 % |
| Half / 99 % within | 17 / 25 ms | 17 / 29 ms |

One run each. Memory of batch 5: 110 MB, inside the 98 to 118 MB measured for batch 4. Nothing is faster; nothing measurably slower.
From "Go to dashboard" until Self Auto was put away: 1.1 to 1.3 s, and 2.7 to 3.1 s while Android Auto and Maps were still
starting on the same emulator. This was not measured for batch 4.

### Known problems

- The picture-in-picture window of Self Auto is mostly black: the picture is not made smaller with the window. Batch 4 does the same.
- After swiping the app away, or a forced stop, it starts on Home without the route. That is intended.
- A route comes back only with GPS and network, because it is planned again.
- After a forced stop of Android Auto, or when its server has stopped answering, the user has to start the server by hand.
  No app can do that. Other projects report the same of Android Auto 18.2.
- After "Disconnect" during the retries the Self Auto page says "Couldn't start Android Auto", not that it was stopped.
- A real call with sound, and sound taken away by another app, are covered by tests only.
- Not tested: any real phone, Android 8 itself. The lint check finds no call newer than Android 8 in `os`.

### Next

1. Batch 6, only when told.

## Batch 4: the design system — done on the emulator, approved

29 December 2026, branch `b4/design-system`, made from `b3/dashboard` at `bd3cee5`. Batch 5 has not been started.

What it is: [TOUR_DECK_DESIGN_SYSTEM.md](TOUR_DECK_DESIGN_SYSTEM.md). What to build with: [TOUR_DECK_COMPONENT_CATALOG.md](TOUR_DECK_COMPONENT_CATALOG.md).

### What changed

- All colours, text sizes, gaps, corners, glow and motion are in one file, with the same values for the screens made of Android views.
- The dashboard, navigation, search, music, applications and phone pages are built from the shared components.
- Self Auto, its ride panel, Settings, Trips, Fuel, About and their dialogs were still green. They now wear the dashboard's look.
- The receiver's own connection screens only got the new accent colours, not new layouts.
- No new feature, dependency or permission. `minSdk` is still 26. GPS, trips and media were not touched.

### Problems of batch 3 that are fixed

- The square corners on the Applications page: the page now stands on the same picture as the background.
- Names cut off on small screens: they take a second line or more room. On narrow music cards the picture gives way to the song's name.

### Visible differences from batch 3

- Text and icons of some cards moved by a pixel or two, because gaps were rounded to one scale. The gauge is pixel for pixel the same.
- "--°C" is a little smaller. The search field has a cross to empty it, and searching shows a turning ring.
- On the Self Auto page the four buttons moved into one bar beside the logo; in a small window their names broke in the middle.

### Tests

| Check | Result |
|---|---|
| Debug and release build | both succeed |
| Receiver tests | 7,418 run, the same 14 fail as in the untouched original, 1 skipped; 5 are new |
| Dashboard tests | 71 run, all pass (46 before) |
| Calls newer than Android 8 without a check (lint of `os`) | none |

New tests: both kinds of screen have the same tokens; contrast; no style written in a screen; every component drawn, really tapped and
in its states; long names; page corners; pages and dialogs of the Android views. No old test was removed. `CardsTest` shares its
drawing code with the new ones now.

On the Android 13 emulator (Pixel 7), release build: all pages above, search, route, guidance, a real Self Auto session with
its dialogs and back, 640×360 dp with normal and 1.3 times larger text, 1280×800 dp. This found a crash of the new dialogs, which was fixed and
has a test. No crash after that.

### Measurements (emulator, same ride, one after the other)

| | Batch 3 | Batch 4 | Batch 3 again |
|---|---|---|---|
| Frames in 12 s | 516 | 517 | 511 |
| Late | 4.65 % | 4.45 % | 5.28 % |
| Half / 99 % within | 17 / 21 ms | 17 / 30 ms | 17 / 32 ms |

A measurement right after the emulator had started was much worse (20 % late); it was not repeated for batch 3 in the same state.
Size of the app: 30.6 MB, as before.

### Known problems

- `DeckToggle`, `DeckDialog` and `DeckSheet` exist and are tested, but no dashboard page needs them yet.
- The dashboard's words are only in English. The components have room for longer words, but there are no translations to show.
- The error bubble on the Fuel page is Android's own, white one.
- The receiver's connection screens (USB, wireless) were not looked at on the emulator in this batch.
- TalkBack and a real keyboard or handlebar remote were not tried, only the information they use.
- Not tested: any real phone, Android 8 itself.
- Still open from batch 3: no weather, no miles, a road label under the route line is hard to read.

### Next

1. Batch 5, only when told.

## Batch 3: the dashboard — done on the emulator, approved

29 December 2026, branch `b3/dashboard`, made from `b2/brand-and-boot` at `94491ea`. Batch 4 has not been started.

### Components and where their data comes from

| Area | File in `os/` | Data |
|---|---|---|
| Header, left rail | `HomeScreen.kt` | Bluetooth, network and location state of the phone, system clock (`SystemStatus.kt`) |
| Map, next turn, arrival | `MapPane.kt`, `NavScreens.kt` | OpenFreeMap, the existing search and route service, the one GPS request in `Drive.kt` |
| Speedometer | `Speedometer.kt`, `SpeedFilter.kt` | GPS speed, smoothed; dashes when there is none |
| Music card and page | `Cards.kt`, `MoreScreens.kt`, `MediaHub.kt` | the phone's media sessions; heart and seeking only when the player offers them |
| Weather card | `Cards.kt`, `Weather.kt` | interface only, no provider yet, so it says "Weather unavailable" |
| Odometer and trip | `Cards.kt` | the existing trip service (`Trip.kt` in `app/`) |
| Applications page | `MoreScreens.kt` | Self Auto, Phone, Trips, Fuel, New trip (asks for a second tap) |

Colours, text and panels are in `DeckTheme.kt`, the places of all areas in `DeckLayout.kt`.

### Design decisions

- Everything is drawn in code. The reference picture is not used as a background; only the TD mark in the header was cut
  from it, and the name from the official logo. The files in `~/Desktop/TD` are unchanged (checksums compared).
- One scale unit from the screen size, a wide and a tall arrangement, touch areas of 48 dp or more, camera hole kept free.
- State is held in the existing single objects (`Drive`, `Nav`, `MediaHub`, `SystemStatus`). No new dependency. `minSdk` is still 26.
- "Software Odometer" counts by GPS in this app. It starts from the trips already saved and is not the vehicle's odometer.

### Differences from the reference

- Phones are wider than the picture: panels reach further down and the empty strip with waves below them is mostly gone.
- The scale ends at 160 km/h, so 78 fills about half; in the picture it fills about two thirds.
- Weather shows no numbers. The label says "Software Odometer". The map credit is required by the map's licence.
- The map shows real streets, so it looks busier or emptier than the drawing, and glows less.
- Note and gear icons differ slightly in shape; the glow of the lines is weaker.

### Tests

| Check | Result |
|---|---|
| Debug and release build | both succeed |
| Receiver tests | 7,413 run, the same 14 fail as in the untouched original, 1 skipped |
| Dashboard tests | 46 run, all pass; include 12 screen sizes, and cards really drawn on simulated Android 9 and 15 |
| Calls newer than Android 8 without a check (lint of `os`) | none |

On the Android 13 emulator (Pixel 7), release build, with a simulated ride:

- all rail pages; search, route, start, live turns, arrival time, full map page
- speed follows the ride; trip and odometer count in step; New trip clears only the trip; odometer survives a restart
- no GPS signal while guiding, and back again; search without internet
- pause, play, next, previous, heart and seeking reach the player; a player without a title; no player
- Trips, Fuel, Settings and Phone open; a real Self Auto session and back to the dashboard; exactly one GPS request of the app
- Home and return; recreation after a change of text size; five other screen sizes from 800×480 to 2048×1536
- no crash of the app

The music test used a small test player with a real media session. The last text changes (arrival time without GPS, weather
text in two lines) came after the music, screen size and performance checks and were followed by a new build and all automated tests.

### Measurements (emulator, release build; a phone will differ)

| | Result |
|---|---|
| Map while riding with changing speed | 60 frames a second over the last 127 frames, slowest 21.5 ms |
| Rest of the dashboard, same ride | 645 frames in 15 s, half within 17 ms, 99 % within 21 ms, 4.7 % late |
| Steady speed | only 100 frames in 30 s, because little changes; 57 of them counted as late, 99 % within 101 ms |
| Processor while navigating | about half of one core |
| Memory | about 125 MB plus 52 MB swapped, without graphics memory |
| Start | 5.4 s for the first, then 1.0 s and 0.9 s. Android had already restarted the process, so these are not cold starts and cannot be compared with Batch 2 |
| Size of the app | 30.6 MB (Batch 2: 30.5 MB) |

### Known problems

- YouTube Music's preview player gave no title, so the card says "Unknown song". Spotify and others were not tested here.
- The Applications page has small square black corners at its lower edge. (Fixed in batch 4.)
- In tall or small layouts long song names and road names are cut off. A road label under the route line is hard to read.
- km/h only; the app has no setting for miles.
- The weather loading state was only seen in the drawn test, because nothing loads weather yet.
- Not tested: any real phone, Android 8 itself, long rides, battery use, real Bluetooth music.

### Files

- New in `os/`: the files named above, `os_mark.webp`, `os_wordmark.webp`, icons `os_ic_*`, tests `CardsTest`, `DeckLayoutTest`, `SpeedFilterTest`
- Changed: `DashboardActivity.kt`, `Drive.kt`, `MapPane.kt`, `MediaHub.kt`, `Nav.kt`, `NavScreens.kt`, `OsHost.kt`, `PhoneScreen.kt`,
  `DriveTest.kt`; in `app/`: `Trip.kt`, `TourHost.kt`, `TripTest.kt`

Screenshots are kept outside the project until they have been reviewed.

### Git

`git log b2/brand-and-boot..b3/dashboard` lists the commits. Pushed on 29 December 2026, after approval.

## Batch 2: brand, icon and boot screen — done on the emulators

29 December 2026, branch `b2/brand-and-boot`, made from `b1/unified-app` at `0e8fd93`. Batch 3 has not been started.

### Official artwork used

The files in `~/Desktop/TD` were only read; their checksums are unchanged. None of them has transparency.

| File | Size | Used for |
|---|---|---|
| `Neon Tour Deck OS Icon.png` | 1254 × 1254 | TD mark for the launcher icon and the panel tab; whole logo for the store picture |
| `Neon Cyan Motorcycle Infotainment Logo.png` | 1536 × 1024 | the boot screen |
| `Tour Deck OS Motorcycle Dashboard.png` | 1672 × 941 | not used, kept for Batch 3 |

### Brand

- The app is called TOUR DECK in the launcher, notifications, permission questions and all 26 languages.
- Launcher icon: letters and two bars cut from the logo, on black with a little cyan light. Five densities, any launcher
  shape, and a one-colour version for Android 13's themed icons. The arcs, text and road were left out; they cannot be
  read at that size.
- The earlier developer's store picture and an old green mark were still in the project and are gone.
- Technical names stay, because other things depend on them: app ID, log folder, repository, and the name sent to
  phones and cars.

### Boot screen

| Time | What |
|---|---|
| start | black, until the first smooth frame, 0.5 s at most |
| 0 – 0.55 s | the two corner arcs draw in |
| 0.08 – 0.64 s | a thin cyan light crosses the screen and leaves the TD logo behind it |
| 0.48 – 0.97 s | the name fades in, then tagline and credit |
| from 0.3 s | the loading line |
| 1.0 s | when everything is ready: 0.22 s fade to the dashboard |

The loading line stands for three real steps: the dashboard is drawn, the map engine is ready, the main thread is quiet.
It never runs ahead of them and shows no percentage. It does not wait for the internet. Nothing waits for the
animation: the dashboard gets ready underneath. After 3 s the dashboard opens in any case, with the line where it really
is. A tap skips the boot screen. With animations turned off on the phone, the finished picture stands still for 0.6 s.

It plays only for a start from the launcher, not after a recreation, Home, Back or Self Auto. The location question now
comes after it.

### Files

- New: `os/…/BootView.kt`, `BootTimeline.kt`, `BootViewTest.kt`, `BootTimelineTest.kt`, `res/values/os_theme.xml`,
  `res/drawable-nodpi/os_boot_*.webp`; `app/…/td_launcher_background.xml`, `td_launcher_monochrome.webp`, `td_mark.webp`
- Changed: `DashboardActivity.kt`, `OsHost.kt`, `MapPane.kt` (only reports when it is ready), `TourHost.kt`,
  `AapService.kt` (one title), icon files, texts, `LaunchTest.kt`, `DriveTest.kt`
- Removed: `StartupView.kt` and its pictures, `td_logo.xml`, `ic_launcher_background.xml`

No new dependency. `minSdk` is still 26. The architecture document still holds.

### Tests

| Check | Result |
|---|---|
| Debug and release build | both succeed |
| Receiver tests | 7,412 run, the same 14 fail as in the untouched original, 1 skipped |
| Dashboard and boot tests | 22 run, all pass; the boot screen is really drawn on simulated Android 9 and 15 |
| Calls newer than Android 8 without a check (lint) | none new |
| Android 13 emulator, release build | icon, name, boot, Home and return, recreation, Back, leaving during boot, no internet, animations off, quick repeated starts, first use, Self Auto in and out: all right, no crash |
| Android 17 emulator | starts, and the return cases never replay the boot screen; boot not recorded as a picture there |

The boot logo and name are stored without any loss. The two arcs are compressed, with no visible difference.

### Measurements (emulator, release build; a phone will differ)

| | Batch 1 | Batch 2 |
|---|---|---|
| Cold start to first picture, middle of 10 | 0.71 s | 0.66 s, the same within the noise |
| Boot screen | 2.8 s by its code | about 1.25 s |
| Late frames during boot | not measured | 1 of 60 |
| Size of the app | 31.1 MB | 30.5 MB |

The very first start after installing takes longer, 1.1 to 1.4 s to the first picture in both.
On the Android 17 emulator, which is slow in everything, the first picture took 2.1 to 3.6 s and the boot screen 1.3 to 2.0 s.

### Android 8

Checked by code inspection, lint and the Android 9 simulation. It has not run on Android 8 itself. The launch screen of
Android 12 and newer, themed icons and the camera hole setting are ignored by older versions.

### Known problems

- On Android 12 and newer the system shows the status bar over the black for a moment before the app draws. An app
  cannot hide it there.
- The Android 17 emulator's own GPS service hung and restarted that Android several times. Its log shows the hang inside
  the simulated GPS hardware. The boot screen was therefore timed there with location off.
- No real phone was tested. The open points of Batch 1 below still stand.

### Git

`git log b1/unified-app..b2/brand-and-boot` lists the commits. The branch is pushed after each step, on Mohan's wish.

## Batch 1: one app from two — done on the emulator, approved

29 December 2026.

### Git

| What | Where | Commit |
|---|---|---|
| Dashboard app, untouched | `main` | `91d2403` |
| Receiver, untouched | `android-auto` (called `main` in the TourdeckAuto folder) | `6526a36` |
| Work that was not committed before Batch 1 | first Batch 1 commit on `b1/unified-app` | `c590a63` |
| Batch 1 | `b1/unified-app` | see `git log` |

- On GitHub: `main`, `android-auto` and `b1/unified-app`. Batch 1 was pushed on 29 December 2026.
- The commit messages of `android-auto` and `b1/unified-app` were cleaned up that day, so their commit numbers changed.
  The code did not. `main` was left as it is.
- Backups of both repositories as they were: `~/AndroidStudioProjects/backups/*.bundle`, on the same Mac.
- `main` and `android-auto` share no history, so GitHub cannot open a pull request from this branch to `main`.
  It can to `android-auto`, which this branch continues.

### What was joined

- The dashboard became the module `:os`: map, search, directions, speed, trip, music control, contacts and dial pad.
- The app opens as TOUR DECK OS. Self Auto starts only from its button.
- One GPS service and one trip meter for both. The dashboard's own were dropped.
- "Go to dashboard" in Android Auto's exit menu, replacing "Move to Background".
- Lowest Android version 8.0 instead of 13.
- The startup artwork moved from the Self Auto screen to the dashboard, unchanged.

Why: two GPS services would have used the battery twice and counted two different trips.

Not there yet, and not part of Batch 1: odometer, weather, second-phone connection, dashboard customisation.

### Tests

| Check | Before | After |
|---|---|---|
| Dashboard app builds | yes | now part of the one app |
| Receiver tests | 7,398 run, 14 fail | 7,410 run, the same 14 fail |
| Dashboard tests | none | 10 run, all pass |
| Release build | yes | yes |
| Calls newer than Android 8 without a check (lint) | not checked | none new; the one real call in the old ignore list is guarded |

The 14 failures also happen in the untouched original project.

On the Android 13 emulator (Pixel 7), all worked:

- installing over the earlier app; the location question; opening on the dashboard
- Self Auto on this phone, back to the dashboard with the session running, into it again, stop, connect again
- exactly one GPS request in every one of those states
- the USB and wireless screens open and close (this emulator has no USB, so nothing could connect)
- the trip counts with the screen off; swiping the app away stops GPS and keeps the trip
- search, route and spoken directions on a simulated drive; music, phone and settings pages
- no crash

### Measurements (emulator, release build; a phone will differ)

| | Result |
|---|---|
| Size of the app | 31.1 MB; receiver alone 21.1 MB, old dashboard build 75.4 MB, not shrunk and for all processor types |
| Cold start to first picture | 1.2 s, 0.6 s, 0.6 s; 2.9 s right after installing |
| Memory with the dashboard open | about 105 MB, without graphics memory, which the emulator does not report |
| Smoothness | not measured: the tool does not see the map's own drawing, and caught 6 other frames |

### Not tested

- Any real phone, including the Galaxy S20+
- Android 8 to 12, and Android 14 or newer. Some new automated tests simulate Android 9 and 15.
- A real USB or wireless connection
- Microphone, calls, song information with access granted, loudness
- Battery use and long drives

### Known problems and risks

- Starting directions more than 50 m from a road shows "0 m" until the road is reached. Same as in the old app.
- "Allow song info" is cut off on the small music card. Same as in the old app; the card is redesigned in Batch 3.
- 32-bit phones cannot install the app.
- Trip numbers from the old dashboard app are not carried over.
- The automation commands of the receiver let other apps start a session, as before.

### Next

1. Batch 4, only when told.
