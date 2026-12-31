# TOUR DECK: how the app is tested

Batch 22, 31 December 2026. What runs by itself, what it proves, and what nobody has tested yet.

## Run it

```
./gradlew :os:testDebugUnitTest :app:testGithubDebugUnitTest -PtestMinSdk=23 --continue
python3 .github/scripts/test-report.py
```

`-PtestMinSdk=23` belongs to unit tests only, never to a build or to lint: some receiver tests simulate Androids older than TOUR DECK supports.

The report gives the numbers of both modules, every skipped test, the slowest ones, and every failure with "known" or "NEW" before it. It compares **names**, not
the number of failures, so a new failure cannot hide behind one that went away. It ends with an error for a new failure, for a known one that was not run, and
when a module has no results. The known ones are in `.github/scripts/known-test-failures.txt`.

## What there is

| Where | What | Runs |
|---|---|---|
| `os/src/test` | dashboard: speed, map, navigation, cards, calls, Bluetooth, weather, settings, looks | 1,462 |
| `app/src/test` | trip, odometer, GPS service, Self Auto rules, security, and all of the receiver | 7,895 |
| `app/src/test/host-connection/run.py` | order of connecting and closing in the receiver | only on GitHub |
| Emulators | Android 13 and 17: scripts with places sent in by hand | by hand |

Android is simulated by Robolectric, on several versions from 9 to 16 for each subject. That is not a phone: no graphics chip, no Bluetooth, no satellites.
Android 8 is supported but simulated nowhere; there the versions are only checked by lint and by reading.

## New in batch 22

Before it, two important parts never ran in a test: the real map panel, because the map library is native code, and the real dashboard with everything on it.

**`FakeMapLibrary.kt`** stands in for the inside of the map library and writes down what the panel tells it. The panel itself is the real one. It answers a
moment later, as the real one does. **`Composed.kt`** counts which parts of the page Compose works out again. Counting is exact and the same on every computer,
unlike pictures a second, so none of these tests depends on how fast the computer is.

| Test | What it proves |
|---|---|
| `MapCameraTest` (17) | Every new place moves the camera once, over one second, and does nothing else: no part composed, no line drawn again. Parked: nothing. Hidden: at most once in 10 seconds, and right at once on return. Turning, north on top, less motion, finger and way back, zoom and its limits, GPS lost and back, preview with other routes, zoom of the guidance, a new route on the way, a map that did not load, another size, short of memory, every closed map let go |
| `DashboardTest` (21) | The real start screen. Every part in its place of batch 3; dial, number and spoken words agree, in km/h and mph. Standing 15 s: nothing composed, nothing told to the map. A new speed reaches the dial only, a new song the music card only, more metres the ride bar only when its text changes. All pages 16 times, quick taps, 120 rounds of changes: same parts, listeners and threads, one map. A call on every page; after it the page is as before. Hidden 10 times: nothing listens. Made anew 8 times: one map open. A route survives. Nothing opens without a tap, above all not Self Auto. The location is asked for once |
| `SwitchingTest` (5) | The real GPS service and trip between dashboard and Self Auto: 12 visits with one subscription and one trip, no metre lost or counted twice; 12 lost sessions without a dial; the dashboard starts nothing but GPS; GPS rests when nobody needs it; the same trip after the phone was switched off and on |
| `SecurityTest` (1 more) | Only one place in the code asks for GPS all the time |

### Do they notice anything?

The app was broken on purpose in twelve ways, one at a time, and mended again. Each time at least one new test failed:
map panel composed with every place, parked bike moves the camera, hidden map follows every place, finger does not stop the following, closed map kept,
trip text worked out every second, calls heard in the background, Self Auto opens by itself, leaving Self Auto ends the recording, a second GPS subscription,
the dashboard dials Self Auto again, the hidden GPS setting switched on.

### Do they always say the same?

The new tests ran six times in a row on the finished code: no failure. While they were written, some failed because of mistakes in the tests, never because of the app:
the stand-in map answered at once, a screen came back without Android's "restart", and time went on without GPS.

## Known failures

Fourteen receiver tests fail here and in the untouched original TOUR DECK was built from: seven of `FrameworkRestartWatchTest`, five of `LockdownClientTest`, one each of
`CarPlayNativeManagerTest` and `ConscryptInitializerTest`. None is about the dashboard. They stay visible as failures.

Skipped on purpose: 11 dashboard runs (a rule about Bluetooth permissions that exists only on newer, or only on older Android) and 2 of the receiver, which decide by themselves that they cannot run on this computer.

## Weak spots

- `FakeMaps.settle` and two tests (`BootViewTest`, `MediaHubTest`) wait a few real milliseconds for work in the background. They have not failed, but a very busy computer could make them.
- `OffRouteTest.thinkingTakesNoTime` only prints a time, and `CardsTest.longDistancesFitTheRideBar` only draws. They prove that nothing crashes.
- The counters of the dashboard say how often a part is worked out, not how long that takes. Time is measured on the emulator, see TOUR_DECK_RENDERING.md.
- No test can prove that there is no memory leak at all. These look at screens, maps, listeners, threads and parts.

## On GitHub

Until batch 22 only the receiver's tests ran there. Now there is also a job "Dashboard tests", and both jobs print the report. **This has not run on GitHub yet**: it starts with
a pull request or a push to `main`. Because of the fourteen known failures the receiver's job is expected to be red.

## Nobody has tested

(As of batch 22. What a real phone has shown since is in [TOUR_DECK_REAL_DEVICE.md](TOUR_DECK_REAL_DEVICE.md).) Any real phone; the road, rain, gloves and helmet; real satellites and tunnels; real helmets and headsets, real calls (WhatsApp calls are not visible to TOUR DECK at all); Spotify and YouTube
Music signed in; USB and wireless with another phone; screens of 90 and 120 Hz; rides of many hours; Android 8 to 12, 14, 15 and 16 on an emulator. Most of it belongs to batch 23.
