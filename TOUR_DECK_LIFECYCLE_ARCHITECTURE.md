# TOUR DECK lifecycle

What runs when, who owns it, and what survives. Batch 5, 29 December 2026.

## Owners

| Part | Owner | Starts | Ends |
|---|---|---|---|
| GPS | `GpsLocationService`, the only subscription | first of its users: dashboard or Self Auto | last user lets go; app swiped away |
| Trip and odometer | `Trip`, fed by that GPS | first fix | never; stored |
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
| Process ended by Android | the same, and the route: the destination is looked up again from the first GPS fix, and guidance goes on if it was running |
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
| Destination and whether guidance was running | saved state of the activity. Android keeps it; it is not written to a file of the app |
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
