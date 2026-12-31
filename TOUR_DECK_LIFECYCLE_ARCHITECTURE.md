# TOUR DECK lifecycle

What runs when, who owns it, and what survives. Batch 5, 29 December 2026; background work revised in batch 18, 30 December 2026.

## Owners

| Part | Owner | Starts | Ends |
|---|---|---|---|
| GPS | `GpsLocationService`, the only subscription | first of its users: dashboard or Self Auto | last user lets go; app swiped away; trip paused, no route and no screen of the app visible |
| Trip and odometer | `Trip`, fed by that GPS | first fix | never; stored |
| Whether a recording was cut off, and the newest gap | `Recording` | recording starts | closed by the rider; next trip |
| Route and voice | `Nav`, fed by the same fixes | a place is picked | End, Cancel, Done, app swiped away |
| Song and player | `MediaHub` | dashboard visible | dashboard hidden |
| Clock, network | `SystemStatus` | dashboard visible | dashboard hidden |
| Bluetooth state | `BluetoothHub` | dashboard or Settings visible | both hidden |
| Phone calls | `CallHub` | dashboard visible | dashboard hidden; caller forgotten |
| Weather, one look a minute, a question to the service about every half hour | `WeatherHub` | dashboard visible | dashboard hidden |
| Map | `MapPane`, follows the activity | dashboard created | dashboard destroyed |
| Android Auto session | `AapService` with `CommManager` | user picks Self Auto | user stops it, or the link ends |

There are no ViewModels in the dashboard. State that belongs to the ride has to outlive the activity and lives in the owners above; state that belongs to a page is saved by Compose with the activity.

`MediaHub`, `SystemStatus`, `BluetoothHub` and `CallHub` remember which screen they run for. If a new dashboard starts before the old one stops, the old one can no longer switch the new one off.

## Events

| What happens | What the app does |
|---|---|
| Home button, other app, call | Dashboard stops its media and status listeners and stores the trip. GPS, trip and guidance go on |
| Screen off and on | the same |
| Return | GPS is asked for again, which does nothing if it runs; permissions, GPS switch, song and network are read anew |
| Activity recreated | page, search text, typed number and list positions come back |
| Process ended by Android during a recording | Android is asked to start the GPS service again. The same trip goes on; the way in between is not counted, and is reported as a gap. If Android does not do it, see "What Android does not promise" |
| Phone restarted | nothing starts by itself. If the app gets to run, a notice says that the recording was interrupted |
| Process ended, and the dashboard is opened again | page, text and list positions, and the route: the destination is looked up again from the first GPS fix, and guidance goes on if it was running |
| Crash or forced stop while guiding, and the dashboard is opened again | "Continue to …?". Only a yes works the route out again from the present place |
| App swiped away | dashboard recording and route end. A Self Auto session keeps its own GPS |
| GPS signal lost | the speed goes after 3.5 seconds, guidance says so after 5. While the dashboard is visible, the GPS service is asked for once more in case it is gone |
| Location switched off | shown at once, with a button to the switch |
| No network | map, search and route say so. The map loads by itself when the network is back; a lost route is tried again every 10 seconds |
| Speech service ends | connected again once, and the sentence is said |
| Android Auto drops | dialled again while the rider is in Self Auto, see "Self Auto comes back". On the dashboard it waits for a tap |

## What is saved

| What | How |
|---|---|
| Page, search open, search text, dialled number, list positions | saved state of the activity |
| Destination and whether guidance was running | saved state of the activity. Android keeps it, but not over a crash |
| Destination while guidance is running | a small file on this phone (`route`), without any place the rider was at. Gone with End, arrival and swiping the app away; not used after 12 hours; in no backup |
| Chosen trip in Trips | saved state |
| Pending Self Auto start during a permission question | saved state |
| Trip, odometer | database, with every 50 m, every tenth counted fix, each stop and whenever the dashboard leaves the screen; see [TOUR_DECK_ODOMETER.md](TOUR_DECK_ODOMETER.md) |
| Past trips, fuel | database |
| Settings, connection mode | the receiver's settings |
| Whether a permission question was answered | `SharedPreferences` |
| Song, speed, network, session state | not saved; read from the source |

## Permissions

- Location is asked for by itself only until there was an answer. After a no, only a tap on "Allow" asks.
- When Android shows no question any more, "Allow" opens the app's page in Android's settings.
- A question that was interrupted counts as not answered.
- Android ends the process when a permission is taken away; see "Process ended". Code that can still run into it (contacts, calls, the GPS service, media access) shows the "not allowed" state instead of crashing.

## Self Auto comes back

Self Auto talks to Android Auto's own head unit server on this phone (port 5277). `AapService` owns the only retry timer.
This holds while the rider is in Self Auto; for the dashboard see [TOUR_DECK_SELF_AUTO.md](TOUR_DECK_SELF_AUTO.md).

1. A session is lost: "Connection lost, retrying", and a new dial after 3 seconds.
2. The server refuses, because it went down with Android Auto: again every 3 seconds, 12 more times, about 40 seconds in all.
3. The server accepts but the session fails: at most 4 lost sessions in a row, as before.
4. Nothing worked: the screen closes and the Self Auto page says what to do.

- It dials only while TOUR DECK is on the screen or in picture in picture. Otherwise the picture could not come up, the
  session would be ended for that, and Android Auto's server would then accept everybody and answer nobody until the user
  stops and starts it. The turns without a dial count as well, so the waiting ends.
- "Disconnect" also calls off a dial that is still waiting.
- Android starts a crashed Android Auto again by itself, server included. After a forced stop only the user can start the server.

## Sound

Spoken directions ask Android for the sound. If that is refused, as in a call, they stay silent and the turn is on the screen; if it is taken away, they stop.

## Limits

See the batch 5 part of [TOUR_DECK_PROGRESS.md](TOUR_DECK_PROGRESS.md).

## Audit of batch 18 (code as of B17, `c52e433`)

Written before the code was changed. Read in the code, and points 1 and 2 seen on the Android 13 emulator.

One owner per job holds everywhere; no second GPS request, Bluetooth manager, media controller, call listener or trip counter was found.
No alarm, job or background worker exists. Weather, Bluetooth, music, calls and the header work only while the dashboard is on screen.

| No. | Weight | Finding |
|---|---|---|
| 1 | High | When Android ends the process in the middle of a hidden trip, the recording ends for good. The rider is told nothing, during the ride or after it. |
| 2 | Medium | With location switched off, or without a GPS signal, the notice goes on saying "Recording your trip". |
| 3 | Medium | A paused trip counts nothing, but with the app hidden GPS goes on at full rate, without a route or Self Auto that needs it. |
| 4 | Low | With another phone (USB, wireless) Android could start the Self Auto service again after the end of the process, without the rider. |
| 5 | Low | The timer that repeats old GPS places for Android Auto ran every 3 seconds without Self Auto as well. |
| 6 | Low | The connection to the speech service stayed open after the arrival. |

### What was done

1. The GPS service asks Android to start it again (`START_STICKY`), but only for the dashboard's own recording. The trip goes on
   with the same number. `Recording` keeps over the end of the process that a recording was running; the ride bar then says
   "Trip has a gap", and Trips shows from when to when. A gap is only reported if the phone moved more than 500 m in between.
2. The notice follows the facts: recording, paused, location is off, no GPS signal (after 30 seconds), interrupted.
3. A paused trip lets GPS rest while no screen of the app is visible and no route is running.
4. Self Auto is no longer started again by Android, except on built-in car units. This also mattered for 1: Android started
   Self Auto first, called the app idle and dropped the restart of the recording.
5. The repeat timer runs only during a Self Auto session.
6. The speech service is let go after the last sentence.

If the process comes back without the recording, a notice after 20 seconds says "Trip recording was interrupted".

## What Android does not promise

Recording in the background is likely, not certain.

- After the end of the process Android decides when, and whether, it starts the recording again. On the emulator that took from
  2 to 28 seconds; in one of the runs of an earlier build Android dropped it ("app idle"). The way until then is missing.
- The notice of an interruption needs the app to run again for some reason, for example its access to the music. If nothing starts
  it, the rider learns of the gap only when the dashboard is opened.
- A forced stop in Android's settings ends everything until the app is opened.
- Some makers end apps in the background on their own rules. Setting the battery use of TOUR DECK to "Unrestricted" may help.
  Not tested on a real phone.

| Android | Rule | What TOUR DECK does |
|---|---|---|
| 8 (26) | no services from the background | GPS starts from the visible dashboard as a foreground service; a refusal is caught |
| 10 (29) | location in the background only with a location service or an extra permission | foreground service of type location. The extra permission is not asked for |
| 12 (31) | no foreground service from the background | none is started from there; only Android's own restart, and if that is refused, the notice |
| 13 (33) | notices need a permission | recording works without it, but then no notice can be shown |
| 14 (34) | types and their permissions | location; Self Auto connectedDevice, mediaPlayback, microphone |
| 15 (35) | time limits for dataSync and mediaProcessing, fewer types after a restart | neither type is used; nothing starts a recording after a restart |
| 16 (36) | limits for jobs | there are no jobs |

## Measured in batch 18

Android 13 emulator, release build. Processor time of the app's process, in percent of one core. A phone will differ, and this is no
statement about battery life.

| State | Before (B17) | After |
|---|---|---|
| Hidden, recording, standing | 0.52 % and 0.50 % | 0.41 % and 0.73 %: no difference beyond the scatter |
| Hidden, trip paused | not measured; by the code GPS went on every second | 0.20 %, GPS off |
| App swiped away | not measured | 0 % |
| Dashboard visible, standing | not measured | 19.5 % |
| Self Auto visible | not measured | 10.1 % |
| Dashboard with Self Auto behind it | not measured | 29.2 % |

GPS: one request, once a second, in every state in which it runs. No wake lock while hidden, no alarm, no job.

Batch 19 found the reason for the 19.5 % and 29.2 % (the map) and mended it: [TOUR_DECK_BATTERY.md](TOUR_DECK_BATTERY.md)

Batch 20 found closed screens that Android and the settings kept in memory, and mended it: [TOUR_DECK_MEMORY.md](TOUR_DECK_MEMORY.md)
