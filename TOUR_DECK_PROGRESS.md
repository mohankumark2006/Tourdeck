# TOUR DECK progress

## Batch 1: one app from two — done on the emulator, waiting for approval

29 December 2026. Batch 2 has not been started.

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

1. Approval of Batch 1.
2. Pull request, only when told.
3. Batch 2: brand, icon and boot, on a new branch from `b1/unified-app`.
