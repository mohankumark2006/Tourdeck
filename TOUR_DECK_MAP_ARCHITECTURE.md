# TOUR DECK: map and navigation architecture

Batch 6, 29 December 2026. Providers and licences: `TOUR_DECK_MAP_PROVIDER_AND_LICENSES.md`. For riders:
`TOUR_DECK_NAVIGATION_GUIDE.md`. Pages and lifecycle: the two documents of batch 5.

## Parts

| File (`os/src/main/java/app/tourdeck/os/`) | Task |
|---|---|
| `Drive.kt` | The one position for all screens, fed by the app's one GPS request. Drops bad fixes |
| `MapPane.kt` | The one map view, its camera, its marks and its notes |
| `MapServices.kt` | The only file that talks to the search and route servers. Turns every failure into a `MapProblem` |
| `PlaceSearch.kt` | Typed words, suggestions, results. Outlives the search page |
| `Route.kt` | A route: its line, turns, times, and where on it the rider is |
| `Nav.kt` | The one guidance: phase, route, next turn, what is left, voice |
| `NavScreens.kt` | Search page and the cards over the map. They only read `Nav`, `PlaceSearch` and `Drive` |

```
GpsLocation (service, one request) -> Drive -> Nav -> cards on dashboard and map page
                                        |       |
                                        |       +-> route, destination  -> MapPane
                                        +-> position ------------------> MapPane
PlaceSearch -> MapServices <- Nav
```

## What batch 6 found and changed

| Found in the old code | Now |
|---|---|
| A place without any road near it got a "route" to a road up to thousands of kilometres away, because the service takes the nearest road without a word | More than 5 km from a road: "No road there". More than 200 m: the distance is told, and the end is not called an arrival |
| Every failure said "check your internet" | Five reasons, each in its own words |
| Time and distance of the trip before could show when a trip began away from the road | Set from the new route at every start |
| A start on a car park asked for a new route every 10 seconds, for ever | "220 m, To the start of the route". New route only when the rider moves off another way |
| Off the route without internet: a question every 10 seconds | Waits grow to 60 seconds |
| Off the route the old arrival time stayed | `--:--` until there is a route from here |
| Without GPS the route question failed and had to be repeated by hand | Waits, and goes on by itself |
| A trip could begin from a position of long ago | Only from one of the last two minutes |
| No mark for the destination; the rider vanished when the map was moved | Ring with flag, blue dot |
| Zoom buttons did nothing after the map was moved | They zoom where you look |
| A map that failed to load stayed empty without a word | "The map could not load", Try again |
| Search only on a button, results lost with the page | Suggestions, results kept, repeated by itself when internet returns |
| Results had no kind and no distance | "Fuel station, 3.2 km direct, address" |
| One wrong GPS fix moved the rider | A leap faster than 110 m/s needs a second fix that agrees |

Kept as they were: providers, map colours, card design, page navigation, the one map view for both sizes, the GPS service.

## Position

- One owner: `GpsLocation` in the app. `Drive.onFix` gets every fix. Nothing in the map or guidance asks Android for one.
- Dropped: accuracy worse than 30 m, a fix more than 10 s old, a single leap.
- States: `NotAllowed`, `Off`, `Searching`, `Weak` (reports too rough), `Lost` (nothing for 5 s), `Live`.
- Speedometer, trip and odometer were not changed. The trip counter in the app reads the same fixes with its own filter.

## Search

A pause of 400 ms and three letters start a request. A new letter cancels it and closes the connection, so there is never more
than one, and an old answer cannot replace a newer one. The last 20 answers are kept in memory until a trip starts.

## Route and guidance

`Idle -> Loading -> Preview -> Driving -> Arrived`. A new place cancels the request for the old one. OSRM offers up to two
alternatives; often there are none, and then no button shows. Since batch 7 providers sit behind
one interface ([TOUR_DECK_MOTORCYCLE_ROUTING.md](TOUR_DECK_MOTORCYCLE_ROUTING.md)), and leaving the route, new routes and voice
have a document of their own ([TOUR_DECK_ROUTE_GUIDANCE.md](TOUR_DECK_ROUTE_GUIDANCE.md)).

Android keeps the destination while it ends the process; the route is then asked for again from the current position.

## Map

- Created once, stays behind the other pages. Changing a page never reloads it.
- Following: heading up, tilted, rider at 62 % of the height. Zoom 16.5, from 50 km/h 15.75, from 90 km/h 15.0, with 10 km/h
  between out and in so that it does not pump. A parked bike causes no camera work.
- The road behind the rider fades to a dark blue within 35 m, the road ahead stays bright (`RouteTrail`, batch 23). Only the stretch around the rider,
  about 3 km, carries the fade. A new place changes its colours and never its shape. What lies before and after it is given to the map again about every
  1.4 km, far out of view. `Nav.passed` says how far the rider is: not while standing, not without GPS, not beside the route, back only by more than 60 m,
  and from zero on a new route. While the camera glides, the fade ends one place behind the arrow. Under another page it rests.
- One note at a time, chosen by `mapNote`: position, signal lost, no internet, failed, loading.

## Tests

`FakeMaps.kt` holds made-up answers, clearly named as test data. The tests below do not use the internet.

| File | Covers |
|---|---|
| `MapServicesTest` | Reading places and routes, alternatives, no road, every kind of failure, incomplete answers |
| `PlaceSearchTest` | Suggestions, cancelling, late answers, no internet, repeated words |
| `NavTest` | Preview, choice, start, progress, arrival, off the route, lost GPS, end of the process, pages |
| `MapNoteTest` | Loading, failing, offline, position, zoom steps |
| `DriveTest` | Plus: wild fixes and late fixes |

The map library itself needs a device; drawing was checked on the emulator.

## Measurements

Android 13 emulator (Pixel 7), release builds, same simulated ride, one after the other. A phone will differ.

| | Batch 5 | Batch 6 |
|---|---|---|
| Frames drawn in 12 s, and late ones | 514, 5.06 % | 516, 4.65 % |
| 99th percentile of a frame | 22 ms | 20 ms |
| Processor, riding at 45 km/h, two runs of 12 s | 23.6 %, 23.6 % of one core | 23.8 %, 23.5 % |
| Memory (PSS) after start | 150 MB | 149 MB |
| Cold start to first picture, three starts | 1.27, 0.72, 0.58 s | 0.96, 0.56, 0.57 s |
| Start to dashboard ready, with boot film and map set up | 2.6, 2.0, 1.9 s | 2.3, 1.9, 1.9 s |

The frame counter sees the app's own drawing, not that of the map library. So this is no claim of 60 frames a second for the map.
The differences are within what one run differs from the next. How long the map tiles take depends on the internet and was not measured.

Requests: one per pause in typing, one per route, one per new route off the line, none for changing pages.
