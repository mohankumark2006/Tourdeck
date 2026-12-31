# Crash recovery and long use

Batch 24, 31 December 2026, branch `b24/crash-recovery-stability`, made from batch 23 at `b8a49e104abc2ee65a52651e85998979221ad4f4`.

**Everything here was done on the Android 13 emulator (API 33) with made-up GPS, made-up calls and a made-up music player, or in automated tests.
The phone was not used in this batch.** Nothing here proves anything about a real ride, a real phone or another version of Android.

## What was found and changed

**After a crash while guiding, the route was gone.** Trip and odometer came back, the dashboard said "No active route".
Android keeps what a screen had saved when it ends an app itself, but not after a crash.

Now the app notes the destination, and only that, while guidance runs. After a crash it asks "Continue to …?".

- Nothing starts by itself. "Continue" works the route out again from the present place, "Not now" drops it.
- It asks once. The note goes with End, on arrival, and when the app is swiped away. After 12 hours it is no longer used.
- The note stays on the phone: in no backup and not in the transfer to a new phone. It holds no place where the rider was.

No permission, service, library, GPS request or exported part was added.

## Crash recovery

| Check | Result | What was seen |
|---|---|---|
| Crash while guiding, app opened again | PASS | dashboard, trip and odometer back; "Continue to …?"; both answers work; not asked again |
| Three crashes in a row, app hidden | PASS | recording came back after the first and the second. After the third, Android put the next start off by about an hour: no endless loop |
| Process ended three times while recording, app hidden | PASS | the same trip, one GPS service each time. 0.53 km ridden, 0.2 km counted: the missing part is not made up |
| Phone restarted during a trip | PASS | nothing starts by itself, neither GPS nor Self Auto; the trip is kept, the route is offered when the app is opened |
| Location switched off and on | PASS | "Guidance is paused", "Not recording: location is off", then it goes on |
| Android Auto ended during Self Auto | PASS | tries for about 40 seconds, then a page with instructions; a start by hand works; nothing is left after the stop |
| 20 ends of the process in a row | PASS | automated test: one trip, nothing lost that was saved, nothing invented |

**What nobody can promise.** Android decides whether and when a crashed app may start again. After several quick crashes that can take an hour, unless the rider opens the app.
Some manufacturers do not start apps again at all. The way in between is missing from the trip, and the app says so.

## Long runs

Made-up ride of 40 km/h, one place a second, screen on.

| Run | Planned | Done | Crash or hang of TOUR DECK | Result |
|---|---|---|---|---|
| Pages, Settings, home and back | 15 min | 15 min | 0 | **PASS**: 10.0 km ridden, 10.0 km counted |
| Route, GPS and music | 30 min | 30 min | 0 | **PASS**: 20.1 km ridden, 19.9 km counted. The route ended after some minutes with "You have arrived" |
| Everything mixed | 60 min | **43 min** | 0 | **Not passed: cut short.** Android itself restarted on the emulator |
| Everything mixed, first try | 120 min | **11 min** | 0 | **Not passed: cut short** in the same way |
| Everything mixed, second try | 120 min | **119 min** | 0 | **Not a full 2 hours**: stopped by hand about a minute before the end, at the owner's word |

In the 119 minutes: 25 made-up calls, 12 Self Auto sessions, 25 times Bluetooth off and on twice, music, pages, Settings, and new routes.
All 25 calls showed their card, left nothing behind and returned to the dashboard. All 12 sessions connected and left nothing running. One GPS service throughout. About 78 km ridden, 77.5 km counted.

**Why Android restarted.** Android's own watchdog ended the system: the emulator's GPS driver and Android waited for each other, while the request for raw GPS measurements was being ended.
The app that asks for them during Android Auto is Google Maps on the emulator. TOUR DECK never asks for them.
For the second try, Google Maps on the emulator had no access to location. Nothing in TOUR DECK was changed for it. The same freeze was in the emulator's records of 29 December.

## Memory

Total memory of the app (PSS) in MB, from the first round to the last.

| Run | Start | Second half | Java part | Threads |
|---|---|---|---|---|
| 15 min, pages | 125 | about 157, peak 173 | 4.3 to 4.8 | 53 to 62 |
| 30 min, route and music | 126 | 147 to 150 | 4.7 to 4.9 | 59 to 71, mostly 64 |
| 119 min, mixed | 129 | 134 to 181, on average 156 in both halves of it | 4.9, then 8.6 to 10.3 | 57 to 84, mostly 76 to 79 |

- **Growth at the start is loading:** map tiles, fonts, and the Self Auto part after its first session. Then it stays level.
- **No clear sign of a leak:** after each Self Auto session the screens (activities) went back to 2 and the views to 50; Java memory crept up a little, on average 9.2, 9.4 and 9.5 MB in the second, third and fourth half hour. That is too small to call a leak or to rule one out; a longer run would show it.
- This does not prove that there is no leak at all, only that none showed in this time.

## GPS and trip

One GPS service and one trip in every check. Distance is kept over crashes, process ends and a restart. Gaps are reported and never filled.

## Drawing and navigation against batch 23

Release builds, one after the other on the same emulator. The S20+ numbers of batch 23 are not used here.

| Two windows each | Batch 23 | Batch 24 |
|---|---|---|
| Standing, pictures of the page in 10 s | 0 / 0 | 1 / 0 |
| Standing, processor | 0.8 / 0.4 % | 0.4 / 0.4 % |
| Riding, map pictures a second | 65.9 / 64.0 | 64.9 / 63.9 |
| Riding, longest time between two pictures | 22 / 20 ms | 21 / 29 ms |
| Riding, dropped | 0 / 0 | 0 / 0 |
| Riding, processor | 24.8 / 23.5 % | 24.4 / 23.2 % |
| Riding, memory | 112 / 133 MB | 119 / 127 MB |

The same within the scatter of short runs. Also seen on the emulator with batch 24: the road ahead stays bright and the road behind the arrow is dimmed, "Guidance is paused" without
location and guidance again afterwards, and a new route after leaving the old one.

No drawing code was changed in this batch.

## Tests

| Check | Result |
|---|---|
| Dashboard tests | 1,462 run, 1,451 passed, none fails, 11 skipped (1,452 run before) |
| Receiver tests | 7,895 run, 7,879 passed, 14 fail, all known by name, none new, 2 skipped (7,889 run before) |
| Critical tests, three more times | 242 runs each time, none fails |
| Lint | no new issue |
| Release build | 41,874,530 bytes (41,874,510 before) |
| Debug build | 63,773,836 bytes (63,773,836 before) |

New: five tests for the route after a crash and one for 20 process ends in a row, 16 runs in all.
Skipped tests are the ones skipped in batch 23.

The 14 known failures: 7 `FrameworkRestartWatchTest`, 5 `LockdownClientTest`, 1 `CarPlayNativeManagerTest`, 1 `ConscryptInitializerTest`.

## Open

- No full 60 minutes and no full 120 minutes without a stop; the longest is 119.
- Not tested: a real phone, a real ride, real Bluetooth devices, real calls, Android versions other than 13 in this batch, manufacturers that end apps on their own.
- Pausing music for a call: the made-up player ignores calls, so this could not be shown here.
- The notice after a restart ("recording was interrupted") was not waited for on the emulator.
- Android's delay after several quick crashes cannot be avoided by an app.
