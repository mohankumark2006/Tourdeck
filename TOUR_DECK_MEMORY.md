# TOUR DECK memory and processor

Batch 20, 31 December 2026. What the app keeps in memory, what it kept for no reason, what was mended, what is proven and what is not.

## How it was measured

- Android 13 emulator (Pixel_7, 4 cores) on an 8 GB M1 Mac. GPS places were made up, one a second. Release builds, except heap dumps, which need a debug build.
- Memory: `dumpsys meminfo`. "Total" is PSS; "Java" and "native" are the parts in use. Counts of screens and message objects are Android's own.
- Who holds what: heap dumps after a forced collection, read back to the root that holds the object. The app itself never asks for a collection.
- Processor: time of every thread from `/proc`, in percent of **one core**.
- Allocation and collections: system trace of the Dalvik heap. The rate counts growth of the heap, so it is a lower limit.
- Main thread: the longest stretch without a pause, from the system trace.
- The baseline is the unchanged release build of batch 19. The first eight rows were taken before any code was changed. The paused trip,
  the release build with screens made anew and the 30-minute run of batch 19 were added later with the same old APK.

Limits: windows of 16 to 27 seconds; an emulator, not a phone. Total memory moves by 20 to 30 MB with what was opened before and with what Android
gives away meanwhile, so **a lower total alone is not counted as a success here**. Processor time while riding varies between 24 and 45 % with the
place on the map and with how busy the Mac is.

## States, before and after

| State | CPU | Total MB | Java MB | Native MB | Threads | Allocation KB/s |
|---|---|---|---|---|---|---|
| Dashboard, standing | 2.0 → 3.4 % (*) | 83 → 102 | 4.6 → 4.2 | 60 → 73 | 61 → 51 | 8 → 28 |
| Dashboard, riding | 45.2 → 43.3 % | 109 → 115 | 4.6 → 4.3 | 67 → 74 | 56 → 51 | 54 → 66 |
| Music playing, standing | 3.3 → 3.1 % | 103 → 113 | 4.7 → 4.3 | 67 → 73 | 57 → 51 | 30 → 28 |
| Music page, riding | 9.9 → 10.6 % | 114 → 126 | 4.6 → 4.2 | 76 → 79 | 57 → 51 | 31 → 37 |
| Navigation page with a route, riding | 43.9 → 43.5 % | 118 → 142 | 5.0 → 4.7 | 98 → 101 | 59 → 57 | 85 → 64 |
| Self Auto on the screen | 10.3 → 9.9 % | 123 → 139 | 14.0 → 13.7 | 98 → 106 | 77 → 74 | 83 → 123 |
| Dashboard over Self Auto | 2.7 → 2.8 % | 161 → 168 | 13.5 → 13.6 | 97 → 100 | 75 → 74 | 28 → 84 |
| Hidden, recording | 0.1 → 0.3 % | 108 → 115 | 4.5 → 4.2 | 76 → 78 | 57 → 51 | 3 → 16 |
| Trip paused, visible (**) | 1.3 → 0.7 % | 109 → 140 | 4.2 → 8.9 | 67 → 92 | 51 → 69 | 10 → 4 |
| Trip paused, hidden (**) | 0.5 → 0.2 % | 106 → 130 | 4.2 → 8.4 | 67 → 88 | 52 → 71 | 7 → 4 |

(*) Repeated side by side, old 3.0 / 3.3 %, new 3.2 / 2.9 %, 109 / 112 and 127 / 133 MB. (**) The new row was taken after Self Auto had run, the old one was not.

**These states did not get cheaper, and nothing here claims that.** The totals of the new build were a little higher in this run and in the repeat. In the long runs
below they were about equal (124 and 123 MB after 30 minutes), and Java memory was slightly lower. No reason for the higher short values was found.

The "after" rows were measured before the Bluetooth change (point 3 below) was added. The final build was checked again, see "The final build".

Riding was compared once more, old, new, new, old, three rides of 53 seconds each on the same places: old 38.5 / 36.9 / 25.6 and 38.4 / 36.4 / 24.2 %, new
32.9 / 31.4 / 23.4 and 31.8 / 30.8 / 24.5 %, all with 58 to 61 map pictures a second. The difference is in the thread that draws the map, which this batch did not
touch. It shows that the new build is not slower, not that it is faster.

## What was kept for no reason

| What | Proof, old build | New build |
|---|---|---|
| Each dashboard made anew stayed, with its whole map | heap dump: 3 closed dashboards and 3 maps after 3 rounds; 9 rounds: 11 screens, 254 MB, still there after 2 minutes | heap dump: 1 dashboard, 1 map, no closed screen |
| The same in the release build, 5 rounds | 6 screens, 78 views, Java 7.0 MB | 2 screens, later 1; Java 4.7 MB |
| The closed Self Auto screen | heap dump: held by the settings | none |
| The same screen for up to 20 seconds more | heap dump: held by a waiting timer | none |
| One set of Bluetooth LE Audio objects for each return to the dashboard | heap dump: 46 sets after 45 returns, not freed by a collection nor in 3 minutes | heap dump: 1 set after 45 returns |

Android makes a dashboard anew when, for example, the language, the font size or the window size changes, or when the app is closed and opened while its process lives.

## What was changed

1. `MediaHub.kt`: the listener for music is registered with the app and not with the screen. Android keeps the asking screen even after the listener is gone.
2. `Settings.kt`: keeps the app and not the screen that asked. `AapProjectionActivity.kt`: a closed screen ends its waiting timer. The decoder is already released there.
3. `AndroidBluetooth.kt`: some phones, and this emulator, say yes to LE Audio or hearing aids and then never open them, so there was nothing to give back, and the next
   visit asked again. Now there is at most one open question for each kind in the whole app, and the next screen takes it over. Also given back now: what was open
   when the radio went off. Which devices are shown, and when, is as before.
4. `MapServices.kt`, `MetNorway.kt`: answers about routes, places and weather are taken apart beside the main thread. A route of 2,038 km
   held up the dashboard for 92 to 110 ms before and for 30 to 38 ms after (three routes each).
   Nothing new runs at the same time: the caller still waits for the answer, and leaving still ends it.
5. `MapPane.kt`: when Android says that memory is short, the map drops what is not in view. The library offers this and nobody called it. It is not done just because the app was hidden.
   **The gain is not proven:** with the pressure made by hand, native memory went from 75.9 to 74.9 MB in the old build, and the new build showed no clear drop either.
   It is kept because it is the documented way to help Android under pressure and costs nothing otherwise.

## Collections

Few in every state: none or one in each window. The longest took 44 ms (old) and 103 ms (new, with Self Auto), beside the running app. It stopped the app only for the pauses in it, at
most 0.12 ms and 0.07 ms. No pool of objects was added and `System.gc()` is not called: there is nothing to win.

## Processor

| Where | Share | Done |
|---|---|---|
| Drawing the map while riding | 20 to 40 % of one core, about nine tenths of the whole | left alone, batch 21 |
| Main thread on the dashboard | 1 to 2 % | nothing to mend |
| Self Auto: decoder, sound, picture | 10 % in all | nothing to mend |
| Hidden, recording | 0.1 to 0.5 % | nothing to mend |
| Long answers on the main thread | about 100 ms once per long route | mended, point 4 |

The map of batch 19 still rests: its numbers for standing and for the Music page did not go up.

## Threads

51 to 63 with the dashboard, 70 to 77 with Self Auto. They level off and do not grow with time (30-minute runs below). Every thread and every task of the app has an owner that ends it; none
runs for the whole app without one (no `GlobalScope`). Trips are written by one thread only. No thread was added.

## Map and pictures

- One map exists at a time, also after screens are made anew. Its native memory levels off: 78 to 82 MB on the dashboard, 109 MB with a route.
- The map store on disk is about 10 MB; the library limits it. Everything else of the app is under 300 KB.
- Song pictures: at most 6, at most 640 pixels, the oldest goes first.
- Map quality and provider are unchanged.

## Long runs, 30 minutes each, riding at 40 km/h

| Run | CPU | Java MB | Native MB | Total MB | Threads | Screens |
|---|---|---|---|---|---|---|
| Dashboard with music | 34 % | 4.3 → 4.6 | 78 → 82 | 150 → 124 | 51 → 52 | 1 |
| Guidance with music | 43 % | 4.9 → 4.8 | 99 → 109, flat from minute 6 | 147 → 143 | 56 → 63 | 1 |
| Music page | 4 % | 4.3 → 4.3 | 78 → 84, flat from minute 6 | 154 → 122 | 51 → 53 | 1 |
| Self Auto on the screen | 7 % | 13.1 → 14.5 | 90 → 90 | 131 → 135 | 70 → 73 | 3 |
| Hidden, recording | 0.4 % | 9.8 → 8.7 | 91 → 80 | 156 → 130 | 70 → 65 | 2 |
| Batch 19: dashboard with music | 26 % | 4.3 → 4.6 | 76 → 78 | 147 → 123 | 51 → 55 | 1 |

No crash and no "app does not respond" in any of them. The 34 and 26 % were hours apart; side by side the two builds are equal (see above).
The new runs were made before the Bluetooth change was added. Nobody left the dashboard during a run, so that change plays no part in them.

Rounds in the same process: 80 page changes, 15 times home and back, 3 times Self Auto, 5 routes, location off and on: 159 MB, 2 screens, no crash. When the process was ended by force, the
recording service came back by itself, and the distance was the same before and after (64.0 / 69.5 km), nothing lost and nothing counted twice.

## The final build

The Bluetooth change came last, so the finished build was run again on Android 13:

| Check | Result |
|---|---|
| 45 returns to the dashboard, release builds, 45 seconds later | message objects of the app: old 41 → 177, new 43 → 42 |
| The same in the debug build, after a collection | old 231, and 176 three minutes later; new 41 |
| Bluetooth switched off and on | the dashboard says "Bluetooth is off", then "No device connected" |
| Self Auto, 3 rounds, then the dashboard made anew 5 times | connected each time; 7 screens at first, 1 a little later without any help |
| About 22 minutes mixed: riding, music, 240 page changes, 90 returns | Java 4.5 → 5.3 MB, native 86 → 84 MB, threads 65 → 67, no crash |
| Processor, short windows | standing 0.9 %, riding 23.1 %, Music page riding 8.8 % |

In the mixed run Self Auto was opened twice but could not connect, because the head unit server of Android Auto was off after the emulator had been restarted; the app said so on the screen.
With the server on it connected (row above). The message objects reached 177 again in that run. The same mix in the debug build went 105, 42, 67, 81 without any help and showed 5 Bluetooth
objects of each kind instead of one more for each return, so those are the ones Android cleans up itself.

## Android 17

Release builds of batch 19 and 20, one after the other, the same steps:

| | Batch 19 | Batch 20 |
|---|---|---|
| Dashboard, standing | 1.1 %, 105 MB, Java 4.4 | 1.3 %, 103 MB, Java 4.0 |
| Dashboard, riding | 18.7 %, 107 MB | 18.5 %, 104 MB |
| Music page, riding | 6.9 %, 120 MB | 6.6 %, 113 MB |
| Hidden, recording | 0.2 %, 116 MB | 0.5 %, 109 MB |
| Dashboard made anew 5 times, song access on | 7 screens, Java 7.5 MB, still so later | 3 screens, then 1; Java 4.4 MB |
| The same, song access off | 2 screens, then 1 | 3 screens, then 1 |
| Longest pause of a collection | 1.02 ms | 0.84 ms |
| Crashes | 0 | 0 |

Without song access the listener of point 1 does not run, so there was nothing to keep.
The Bluetooth objects of point 3 do not gather on this Android: its hearing aids and most others answer. Message objects moved between 134 and 236 over 90 more returns without a trend, and those
of Bluetooth fell from 66 to 21; Android's own processes clean them up. Guidance and Self Auto were not run on Android 17.

## What was left alone, and why

- **Counts of message objects that rise and fall.** Android's own system holds many of them until it cleans up itself. After 45 returns 55 of them went by themselves within 30 seconds. Only those that stayed
  and could be traced to the app were mended.
- **Self Auto keeps about 5 MB of Java memory after it ends.** Its shared parts stay for the next start. It does not add up over rounds.
- **The map's drawing rate.** Batch 21.

## Not tested

Any real phone, real memory pressure, phones with little memory, runs of several hours, real headsets, calls, USB and wireless.
Music alone for 30 minutes without riding was not run on its own; it ran together with the dashboard, the guidance and the Music page.
That the map still glides only when needed has no automatic test (open since batch 19, to be looked at in batch 22).
