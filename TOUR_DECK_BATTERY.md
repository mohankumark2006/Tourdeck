# TOUR DECK battery and resources

Batch 19, 30 December 2026. What the app uses, what was mended, what is proven and what is not.

## How it was measured

- Android 13 emulator (Pixel_7, 4 cores) on an 8 GB M1 Mac, graphics by the Mac, release build. GPS places were made up, one a second.
- Processor time of every thread of the app from `/proc`, in percent of **one core**, over windows of 10 to 17 seconds. "a / b" are two windows.
- Pictures: `dumpsys SurfaceFlinger --timestats`. GPS: requests and places from `dumpsys location`. Network: `dumpsys netstats`.
  Memory: PSS from `dumpsys meminfo`. Wake locks: `dumpsys power`. Notices: the event log.
- The baseline was taken with the unchanged release build of batch 18, before any code was changed.

Limits: windows are short, an emulator draws with the graphics chip of a Mac, and nothing here is a real phone. Small differences (about 1 %)
are scatter. One window gave an impossible −6.4 % because threads ended between the two counts; it was thrown away and repeated.
In one run Self Auto had not connected; those numbers were thrown away too.

## Results

| State | CPU before | CPU after | Map pictures a second, before → after | Memory before → after |
|---|---|---|---|---|
| Dashboard, standing | 14.4 / 14.3 % | 1.9 / 1.4 % | 27 → 0 | 109 → 107 / 95 MB |
| Dashboard, riding 40 km/h | 43.7 / 42.7 % | 42.7 / 41.4 % | 65 → 65 | 111 → 113 MB |
| Music playing, standing | 14.2 / 15.3 % | 2.8 % | 26 → 0 | 113 → 112 MB |
| Guidance, riding 40 km/h | 52.2 / 48.8 % | 49.0 / 50.9 % | 64 → 69 | 136 → 141 / 146 MB |
| Music page, riding 40 km/h | 58.2 % | 8.7 / 6.4 % | 66 → 7 / 4 | 172 → 115 MB |
| Music page, standing | 26.2 % | not measured | 30 → not measured | 141 MB |
| Apps page, standing | 23.8 % | 0.6 % | 28 → 0 | 144 → 116 MB |
| Dashboard, trip paused | 12.5 % | 0.7 % | 23 → 0 | 165 → 158 MB |
| Dashboard over Self Auto | 30.5 / 25.5 % | 2.6 / 2.8 % | 25 → 0 | 169 / 144 → 134 / 143 MB |
| Self Auto on the screen | 11.9 / 2.7 % | 8.0 % | none | 129 / 135 → 137 MB |
| Hidden, Self Auto connected | not measured | 1.4 / 1.1 % | none | 140 MB |
| Hidden, recording | 0.3 / 0.4 % | 0.4 % | none | 110 → 172 MB |
| Hidden, trip paused | 0.2 % | 0.3 % | none | 139 → 152 MB |
| No active trip | see below | see below | | |

Memory depends on what was opened before (map places, Self Auto) and shows no clear change in either direction.

"No active trip": the app always has a trip. Without recording it is either paused (rows above) or the app was swiped away, and then it has no
process work, no GPS and no notice (0 % in batch 18; that code was not changed).

The same in every state, before and after: at most one GPS request, once a second; no GPS while paused and hidden; no notice sent again
while nothing changes; no wake lock while hidden; while visible only the one that keeps the screen on.

Android 17 emulator, after only (no baseline there): dashboard standing 0.8 % and no map pictures; home page riding 18.6 / 15.6 % with 52 / 44
pictures; Music page riding 4.5 % with 5 pictures; hidden and recording 0.4 %; 0.3 km recorded for 300 m under a covered map; no crash. The only
wake lock with the app's name while hidden is Android's own `*location*`, for a fraction of a second while it hands over a place.
Guidance and Self Auto were not run on Android 17.

## What the 19.5 % and 29.2 % of batch 18 were

The map. Every GPS place, once a second, told the map the colour and the place of the rider's dot again, also when both were the same or no
dot was shown. Each time the map drew about 25 pictures. Self Auto behind the dashboard was not the reason: its own threads used
less than 1.5 %. After the change the standing map went from 27 pictures a second to none. The three changes below were built and measured
together; on the home page, where nothing covers the map, only the first of them concerns the map.

## What was changed

1. `MapPane.kt`: the dot's colour and place are only given to the map when they change.
2. `MapPane.kt`: under another page or the search, where nobody sees it, the map moves on every 10 seconds instead of gliding all the time.
   Back in view it is at the newest place at once. The places around the rider stay loaded, as before.
3. `GpsLocation.kt`: without Self Auto, the message about a new place that Android carries around the app is sent once a minute instead of every
   second. Without Self Auto only the night colours and the stored last place (which only the night colours need) listen to it; that place may now be a
   minute old. With Self Auto it goes out with every place, as before. Trip, dial, guidance, speed alert and speed volume never used that
   message. The gain of this one alone was not measured.

The recorded distance after the change: 617 m driven under a covered map gave 0.6 km, 517 m hidden gave 0.5 km.

## What was left alone, and why

- **The map while riding (about 42 %, with guidance 50 %).** It glides at the full rate of the screen. Half the rate would save a lot and be visible.
  That is a decision for batch 21.
- **GPS once a second.** The trip, the dial and the guidance need it.
- **GPS while the dashboard is visible and the trip is paused.** The map and the dial show it.
- **The video of Self Auto behind the dashboard.** The receiver ends its decoder 20 seconds after it is covered. Short covers keep it, or the way back would show a black screen.

## Network

| Who | When | Kept from asking twice by |
|---|---|---|
| Weather (MET Norway) | every 30 or 60 minutes as set, or 10 km farther on; only while the dashboard is visible | one question at a time, 10 s between any two, waits of 1 to 30 minutes after a failure, kept answer of batch 11 |
| Map (OpenFreeMap) | when places are missing | the store of the map library |
| Search | 400 ms after the last letter, from 3 letters | a new letter ends the old question; the last 20 answers are kept |
| Route | by the rider, or off the route | one a second and six a minute at most |
| Name of the town | with new weather, if more than 2 km away | the kept name |
| Pictures of songs | never from the network by the app | |
| Is there internet | Android tells it | no polling |

Measured: 0 bytes in every window without a new area; 4.4 kB in and 0.4 kB out in the window with a new route, 0.1 kB in the next two.
No waste was found, so nothing was changed. The effect of point 2 on map downloads over a long ride was not measured.

## Wake locks

| Lock | Owner, purpose | Start | End | Longest |
|---|---|---|---|---|
| Screen on (window flag) | dashboard, setting "Keep screen on" or guidance | visible | hidden or setting off | while visible |
| Screen on (window flag) | Self Auto and CarPlay screens | visible | hidden | while visible |
| `BootAutoStart`, processor | `AapService`: start with the car on car units | start after boot, screen-on start or USB check | end of the service | 10 minutes |
| `ExternalPowerDisconnect`, processor | `AapService`: counts the delay after power is lost | power lost, only with that setting | end of the delay | the delay + 30 s |
| `ExternalPowerWake`, screen | `ScreenPower` | the receiver has to light a dark screen (command, power back, after its own lock) | by itself | 2 s |
| Join, screen | `JoinScreenWake`: a phone joins over Wi-Fi | join begins | join ends | 45 s |
| Wi-Fi, high power and low delay | `AapService`: wireless picture and sound | wireless session begins | session ends | the session |
| Multicast | `CarPlayWirelessManager`: finds the phone | start of wireless CarPlay | its stop | as long as that runs |

All are needed and all end, so none was changed. Only the first two were seen in the measurements; the others belong to USB, car units and wireless and
were read in the code, not run. No lock is used to keep the recording alive.

## Bluetooth, media, calls

All three wait for messages from Android. There is no timer and no search for devices. They listen while the dashboard is visible and stop when it is hidden.
The song's bar moves once a second only while a song plays and is visible. Nothing to mend was found, nothing was changed. Real headsets and calls were not tested.

## Battery

`dumpsys batterystats`, 30 seconds, dashboard standing, power supply pulled in the emulator:

| | Before | After |
|---|---|---|
| Processor time counted for the app | 21.1 s | 6.3 s |
| Android's estimate, processor | 0.000098 mAh | 0.000010 mAh |
| Android's estimate, GPS | 0.00084 mAh | 0.00084 mAh |

The first row is measured, by Android's own count, which includes more than the threads above. The other rows are Android's estimates with made-up power
values for an emulator that has no battery; they also leave out the screen and the graphics chip.
**So nothing is said here about hours of battery life or percent saved on a phone.** That needs a real phone and a real ride (batch 23).
