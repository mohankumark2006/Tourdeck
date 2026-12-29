# TOUR DECK progress

## Batch 2: brand, icon and boot screen — done on the emulators, waiting for approval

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

1. Approval of Batch 2.
2. Pull request, only when told.
3. Batch 3: the dashboard design, on a new branch from `b2/brand-and-boot`.
