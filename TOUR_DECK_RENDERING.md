# TOUR DECK drawing and frame rate

Batch 21, 31 December 2026. How smoothly the app draws, what a picture costs, what was mended, what is proven and what is not.

## How it was measured

- Android 13 emulator (Pixel_7, 4 cores) and Android 17 emulator, on an 8 GB M1 Mac, 60 Hz, drawing with the graphics chip of the Mac. Release builds.
  GPS places were made up, one a second.
- Pictures and the time between two of them: `dumpsys SurfaceFlinger --timestats`, separately for the map and for the page around it. This is what
  reaches the screen. "Late" is a picture that came more than 25 ms after the one before, so a vsync was missed.
- Work per picture of the page, janky pictures, graphics time: `dumpsys gfxinfo` (what FrameMetrics reports).
- Processor: time of every thread from `/proc`, in percent of **one core**. "Main" is the main thread, "render" Android's drawing thread, "map" the
  thread of the map library. Where the time goes: `simpleperf`, and the counters of the map library itself.
- The whole baseline, on both Androids, was taken with the unchanged release build of batch 20 before any code was changed. At the end both builds ran
  once more back to back: old, new, new, old.

Limits: windows of 8 to 17 seconds; an emulator, not a phone. The rate over a window can read a little above 60 because the counting stops a moment
after the clock. A page that draws once a second always counts as janky in `gfxinfo`, because the emulator wakes up for it; only the pages that move
all the time say something about smoothness. The emulator has no counters for the use of the graphics chip, only the time per picture.

## Baseline, batch 20, Android 13

| State | CPU | Map pictures/s | Map ms p50 / p95 / p99 | Map late | Page pictures in the window |
|---|---|---|---|---|---|
| Dashboard, standing (**) | 3.0 % | 0 | | | 36 in 16 s |
| Dashboard, riding | 25.7 / 31.4 % | 63 / 64 | 16 / 19 / 20 | 0.4 / 0.2 % | 35 / 37 in 16 s |
| Dashboard, speed changes every second | 48.3 / 53.8 % | 63 / 64 | 16 / 18 / 19 | 0.2 / 0.1 % | 634 / 629 in 15 s |
| Music playing, standing | 2.5 % | 0 | | | 32 in 16 s |
| Dashboard with music, riding | 33.2 % | 63 | 16 / 18 / 20 | 0.5 % | 36 in 16 s |
| Music page, riding | 6.6 % | 7 | 16 / 18 / 19 | 0 | 18 in 16 s |
| Changing pages, riding | 41.2 % | 55 | 16 / 18 / 20 | 0.3 % | 273 in 17 s |
| Moving the map by hand | 46.5 % | 56 | 16 / 18 / 19 | 0.3 % | 12 in 11 s |
| Zooming while riding | 38.6 % | 58 | 16 / 18 / 20 | 0 | 23 in 15 s |
| Guidance, riding, turns | 35.1 / 36.0 / 33.9 % | 64 / 63 / 64 | 16 / 18 / 20 | 0.2 / 0.3 / 0 % | 18 / 17 / 16 |
| Self Auto on the screen | 7.1 % | none | | | 71 in 16 s |
| Dashboard over Self Auto, riding | 28.4 % | 61 | 16 / 21 / 27 | 1.6 % | 19 in 15 s |

(**) The test player was still playing, which draws the time of the song once a second. Without music it was 11 to 14 pictures in 10 seconds.

So the map already ran at the 60 pictures a second of the screen. What was wrong was the cost, not the rate.

## Batch 20 and 21 back to back

Two windows each.

| Android 13 | Batch 20 | Batch 21 |
|---|---|---|
| Standing: CPU | 2.3 / 1.5 % | 0.6 / 0.2 % |
| Standing: page pictures in 10 s | 14 / 11 | 0 / 0 |
| Riding at a steady speed: page pictures in 12 s | 14 / 12 | 2 / 3 |
| Riding at a steady speed: CPU | 24.4 / 24.9 % | 23.8 / 24.4 % |
| Speed changes every second: CPU | 47.8 / 49.5 % | 43.8 / 45.0 % |
| the same, main thread | 7.8 / 8.4 % | 5.0 / 5.3 % |
| the same, render thread | 10.5 / 11.0 % | 11.2 / 11.4 % |
| the same, page ms p50 / p95 / p99 | 16 / 20 / 34 and 33 | 16 / 19 and 20 / 21 and 22 |
| the same, page pictures that came late | 2.7 / 2.4 % | 0.6 / 0.8 % |
| the same, janky | 4.9 / 5.0 % | 3.1 / 3.3 % |
| Map pictures/s, riding | 64 / 64 | 65 / 64 |
| Map ms p95 / p99, riding | 20 / 22, 19 / 22 | 19 / 21, 20 / 23 |

| Android 17 | Batch 20 | Batch 21 |
|---|---|---|
| Standing: CPU | 1.1 / 1.1 % | 0.3 / 0.4 % |
| Standing: page pictures in 10 s | 10 / 10 | 0 / 0 |
| Riding at a steady speed: CPU | 14.9 (*) / 20.4 % | 19.8 / 20.1 % |
| Speed changes every second: CPU | 29.7 / 27.3 % | 27.5 / 27.4 % |
| the same, main thread | 6.0 / 5.1 % | 3.9 / 3.9 % |
| the same, page pictures that came late | 4.8 / 4.3 % | 1.9 / 1.5 % |
| the same, janky | 7.0 / 6.9 % | 4.1 / 4.2 % |
| Map pictures/s, riding | 60 / 61 | 63 / 65 |

(*) The first window after the start of the emulator; its map thread was low for no known reason.

Guidance on Android 17, 40 km/h with turns, in turn on one emulator: late map pictures 0.3 / 0.8 / 0 / 0.4 % in batch 21 and 0.3 / 0.3 / 0.4 / 0.5 % in batch 20,
processor 25.6 to 28.3 % and 26.7 to 30.3 %. No difference. Right after the emulator had started, batch 21 had windows with 3.1, 0.6 and 5.1 % late; batch 20 was
not measured at that moment, so nothing can be said about which of the two starts better.

Graphics time per page picture did not change (13 → 14 ms p50, 16 → 16 and 17 ms p95). Memory did not change beyond its usual scatter
(86 to 124 MB in batch 20, 113 to 137 MB in batch 21, depending on what ran before).

## What was found, and what was changed

1. **The hand of the dial had no layer of its own.** Each of its up to 60 pictures a second made Android record the whole dashboard again. The hand,
   the number and every panel are layers now (`Speedometer.kt`, `deckPanel` in `DeckSurface.kt`).
2. **The hand was drawn in 42 steps,** with its colours worked out anew each time. The colours and the ends of the ticks are worked out once per size and
   drawn in five groups. It looks as before: a test compares it with the drawing approved in batch 3 at ten speeds.
3. **Each GPS place composed the map panel again** and with it drew the page, also on a parked motorcycle. Only the camera of the map follows the
   places now (`MapPane.kt`). The camera gets each place as before.

## The map: what it costs, and why it stays

The map thread uses about 20 % of a core at 60 pictures a second, about 3.4 ms per picture. Two thirds of that is inside the map library.
Each of these was tried in a test build, on the same stretch of road:

| Tried | Map thread |
|---|---|
| As it is | 20.0 to 21.7 % |
| Without buildings, small roads, main roads, railways or road edges, one at a time | 20.5 to 22.0 % |
| Without the arrows of one-way roads | 19.9 % |
| Without road names | 17.0 % |
| Without any name or arrow | 13.0 % |
| With no visible layer at all | 11.4 % |
| All layers removed | 11.1 % |
| No loading of rougher map parts ahead, no store of map parts, unused layers removed | 20.2 to 21.1 % |
| 30 pictures a second instead of 60 | 14.2 % (whole app 25.5 → 17.0 %) |

More than half is the fixed price of a picture in the library, and most of the rest are the names, which the rider needs. The map is drawn with only 14
drawing commands. Nothing the app can set makes a picture cheaper without taking something away, so **the map while riding costs what it cost in
batch 20**. Fewer pictures would save about a third, and are visible: the time between two of them doubles. That is a decision about the
product and was not taken here.

Also tried and thrown away: letting the map glide 1.1 or 1.2 seconds instead of one, so that it never waits for the next GPS place. It drew no more evenly
and would have been behind the rider.

## Looked at and left alone

- **The render thread while the hand moves (11 %).** This emulator cannot keep parts of the last picture (`EGL_EXT_buffer_age` is missing), so it paints the whole
  window each time. Phones that can do it paint only the dial. That was not measured.
- **The background, the corners of the map and the dial** are finished layers already.
- **Song pictures** are at most 640 points wide and at most six are kept (batch 20). No new store of pictures or layers was added.
- **Once a second while music plays or a route is guided** the page draws the new time or distance. That is wanted.
- **The first pictures of a page** (up to 100 ms on the emulator when pages change) are the building of that page.

## Navigation after the change, Android 13

Checked with made-up GPS places: 400 m of guidance with the distance to the turn read every 100 m (520, 420, 320, 210 m); a new route after leaving the old
one; location switched off ("No GPS signal", last position) and on again; the app hidden while riding and back with the right distance; zoom; moving the map
by hand and back to the rider. In each case the text and the place were right, without a crash. With the dashboard made anew five times and 20 returns one screen stays in memory
(Android 17: 2 of 6 after 30 seconds, no later count).

## Automatic tests

`DialTest` (looks as approved; a panel is left alone), `CoveredMapTest` (a new place does not compose the panel again; the older ones still hold for how
often a covered map moves on). Changing pages, images, background and foreground, and GPS are covered by the tests of batches 18 to 20, which all pass.
The first check of the panels fails when its change is taken out. The camera itself is not covered: the map library does not run in unit tests.

## Not tested

Any real phone, 90 and 120 Hz screens, slow graphics chips, a hot phone after hours, Self Auto on Android 17.
