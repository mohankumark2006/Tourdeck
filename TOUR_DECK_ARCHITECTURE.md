# TOUR DECK architecture

State after Batch 3 (branch `b3/dashboard`). Test results and open work are in `TOUR_DECK_PROGRESS.md`.

## Before: two separate apps

| | Dashboard app | Android Auto receiver |
|---|---|---|
| Source | `main` | `android-auto` |
| App ID | `app.tourdeck` | `app.tourdeck.auto` |
| Size | about 1,460 lines, 8 files | about 143,000 lines |
| Screens | Compose, one activity | Views and fragments |
| Lowest Android | 13 (API 33) | 13 (its original code goes back much further) |
| Build | AGP 9.5, compileSdk 37 | AGP 8.13, compileSdk 36, native code |
| GPS | own foreground service | own service, only during a session |
| Trip | distance and time | distance, time, route, stops, breaks, history |
| Map | MapLibre with OpenFreeMap, OSRM routes, Photon search | none (Android Auto draws its own) |
| Music | controls any player through notification access | plays the audio of the session |
| Calls | contacts and dial pad | through Android Auto |

The conflicts: both had a class `app.tourdeck.Trip`, a preferences file `trip`, a GPS service and notification
number 1. The two branches share no Git history.

## Now: one app, two experiences

```
 launcher icon
      |
 :os   DashboardActivity  --- TOUR DECK OS, always first
      |        ^
      | OsHost | TourDeckOs.onFix
      v        |
 :app  TourHost -- GpsLocationService -- Trip -- TourStore
      |
      |  only when the user taps "Self Auto"
      v
       HomeActivity -> AapService -> AapProjectionActivity
```

### Modules

| Module | Holds | May use |
|---|---|---|
| `:os` | TOUR DECK OS: dashboard, map, navigation, music control, phone | nothing of ours |
| `:app` | start of the app, Self Auto, shared services, settings, storage | `:os`, `:contract` |
| `:contract` | intents shared by parts of the receiver | nothing of ours |

`:os` cannot see the receiver; the compiler enforces it. `:app` hands it one small interface, `OsHost`.

### The dashboard

`DashboardActivity` holds one Compose screen. It reads state objects that live as long as the app, the same pattern as
before; there are no view models and no second copy of any number.

```
 GpsLocationService -> TourDeckOs.onFix -> Drive (speed, GPS state, trip, odometer) -> gauge, ride bar, map
                                             `-> Nav (turn, arrival)                -> cards on the map
 music app -> MediaHub                                                              -> music card and page
 Android's broadcasts and callbacks -> SystemStatus (clock, network)                -> header
 Android's Bluetooth and sound outputs -> BluetoothHub                              -> header, Settings, Bluetooth and Music page
 Android's phone state -> CallHub                                                    -> call cards, Phone page
 MetNorway -> WeatherRepository (with WeatherFile) -> WeatherHub (WeatherSource)     -> weather card and page
```

| File in `:os` | Holds |
|---|---|
| `DeckLayout` | where every panel goes, for any window size; plain arithmetic with tests |
| `design/` | the design system: tokens and reusable components, see `TOUR_DECK_DESIGN_SYSTEM.md` |
| `HomeScreen` | header and navigation rail |
| `Destination`, `DeckNavigator` | every place in the app, the open page, Back; see `TOUR_DECK_NAVIGATION_ARCHITECTURE.md` |
| `DeckSettings`, `SettingsScreen` | every setting with its default, and the page for them |
| `DeckDisplay` | brightness, direction and screen-on of the app's windows |
| `Units` | kilometres or miles, °C or °F, shown and spoken |
| `Access` | whether a permission question was answered, and the way to Android's settings |
| `Speedometer` | gauge and its drawn digits |
| `Cards` | music, weather and ride bar |
| `MapPane`, `NavScreens` | map, rider arrow, turn and arrival cards, search |
| `MoreScreens` | music page and the Apps page: Self Auto, Phone, Trips, Fuel, New trip |
| `SpeedFilter` | drops impossible GPS speeds |

There is one map. Home shows it small and Navigation large; behind Music, Apps, Phone, Weather and Bluetooth it stays loaded.

The weather has its own document: `TOUR_DECK_WEATHER.md`. Screens only know `WeatherSource`; another service is one new
`WeatherProvider`.

### Who owns what

| Thing | Owner | Used by |
|---|---|---|
| GPS subscription | `GpsLocationService` | dashboard, navigation, trip, Self Auto |
| Trip meter and software odometer | `Trip` with `RideDistance`, stored by `TourStore`; see `TOUR_DECK_ODOMETER.md` | dashboard, panel beside Android Auto, trip history |
| Speed, everywhere in the app | `Drive` with `SpeedFilter`, unit from `SpeedUnit`; see `TOUR_DECK_SPEEDOMETER.md` | gauge, map, panel beside Android Auto, speed alert |
| Clock and network state | `SystemStatus` in `:os` | header, weather |
| What the phone's Bluetooth is doing | `BluetoothHub` in `:os`; see `TOUR_DECK_BLUETOOTH.md` | header, Settings, Bluetooth and Music page |
| Phone calls | `CallHub` in `:os`; see `TOUR_DECK_CALLS.md` | call cards, Phone page |
| Weather | `WeatherHub` in `:os` | weather card and page |
| Trips and fuel database | `TourStore` | Trips and Fuel pages |
| Music control | `MediaHub` in `:os`; see `TOUR_DECK_MEDIA_ARCHITECTURE.md` | dashboard |
| Session audio, its media session | `AapService` | Self Auto |
| Spoken directions | `Nav` in `:os` | dashboard |
| Android Auto connection, USB, Wi-Fi, Bluetooth | `AapService`, `CommManager` | Self Auto |
| Receiver settings | `utils/Settings` | Self Auto; five of them on the Settings page |
| Settings of TOUR DECK OS | `DeckSettings` in `:os`; see `TOUR_DECK_SETTINGS.md` | every screen |
| Choices made on the Self Auto screens | preferences `tourdeck` | connection mode, panel, speed alert |
| Permissions | `DashboardActivity` asks for location and notifications, and for nearby devices after a tap; `PhoneScreen` for contacts and calls; `HomeActivity` for the rest | |
| Logs | `AppLog` | `:app` |

### GPS

There is one subscription, at one fix a second. The service counts its users: `DASHBOARD` and `SELF_AUTO`. It
starts with the first and stops with the last. For the dashboard it runs in the foreground, so a trip is still
counted with the screen off. Swiping the app away ends that, as it did in the first app.

### Lifecycle

1. The icon opens `DashboardActivity`. The boot screen plays once, on a fresh start only.
2. Android Auto is not started. `ConnectMode.prepare` also sets the receiver to the chosen connection only, before
   Self Auto was ever opened.
3. "Self Auto" opens `HomeActivity`, which connects. In USB and wireless mode it opens the connection screen.
4. In Android Auto, Exit offers "Go to dashboard", which keeps the session and its music running, and "Stop
   Connection", which ends it and shows the page under it: the dashboard, or `HomeActivity` if the dashboard was not
   visited since. Back or "Dashboard" on `HomeActivity` leads to the dashboard. "Self Auto"
   on the dashboard goes straight back into a running session.
5. Back on the dashboard sends the app to the background.

What survives which event: `TOUR_DECK_LIFECYCLE_ARCHITECTURE.md`.

If the user chose USB mode, plugging in a phone can still open Self Auto. That is the receiver's behaviour for that
choice and was kept.

## Decisions

- **The dashboard moved into the receiver's project**, not the other way round: it is a hundredth of the size.
- **No dependency injection framework.** One interface with one implementation needs none.
- **Compose 1.10 instead of the newest.** Newer Compose needs AGP 9.1 and compileSdk 37. Moving the receiver's native
  build there is separate work with its own risk.
- **The app ID stays `app.tourdeck.auto`**, so existing trips, fuel and settings survive an update. Numbers in the old
  dashboard app (`app.tourdeck`) are not carried over; Android keeps apps' data apart.
- **Sizes come from the design, not from the font size setting.** `DeckLayout` turns the 1672 × 941 picture into one
  unit. Text follows it, or large system text would push numbers out of their panels.
- **The map is a surface behind the window**, which is the fastest kind. It cannot be clipped, so its round corners are
  painted over it.
- **The software odometer lives in `Trip`**, at the line that already counts the trip, so both always agree.
- **Both interface kinds stay.** Rewriting the receiver's screens would risk it for no gain.

## Android versions

`minSdk` is 26 (Android 8.0), was 33. `targetSdk` is 36.

| Feature | Below which Android it differs | What happens there |
|---|---|---|
| Full screen | 11 | handled by AndroidX |
| Location foreground service type | 10 | started without a type |
| Notification permission | 13 | not asked for, not needed |
| Song access page | 11 | opens the list of apps instead of our own entry |
| Bluetooth permissions | 12 | the older ones are used |
| Reject and end a call | 9 | not offered; the phone app does it |
| Caller's number | 9 | the phone permission is enough, no call log permission |
| Nearby Wi-Fi permission | 13 | location permission is used |

Limits that code cannot remove:

- **Android Auto on the same phone** needs Google's Android Auto app. Google decides which Android versions it still
  updates and supports. If it refuses an older phone, the dashboard still works and Self Auto can take another phone.
- **32-bit phones are not supported.** The app contains 64-bit native code only, and some Android 8 phones run a 32-bit
  system. Adding `armeabi-v7a` is possible but makes the download larger and needs a real 32-bit phone to test.
- **Wireless Android Auto** depends on the phone's Wi-Fi hardware, more so on older phones.
- **Current song** needs notification access on every version. Android has no other way.

Since batch 16 the full list is in [TOUR_DECK_ANDROID_COMPATIBILITY.md](TOUR_DECK_ANDROID_COMPATIBILITY.md).

Plan: (1) minSdk 26 and version checks, done here; (2) an Android 8 emulator run, left out for now on
Mohan's decision; (3) a real Android 8 phone; (4) decide on 32-bit from the phones people actually have.

## Security and permissions

- New in the unified app: contacts, calls, notification access (for the song), location foreground service. Each is asked
  for on the screen that needs it.
- `HomeActivity` can no longer be opened by other apps. The dashboard can, because it is the launcher.
- Since batch 17 other apps and links cannot open or steer Self Auto. The whole list: [TOUR_DECK_SECURITY.md](TOUR_DECK_SECURITY.md).
- Map, search and route requests go to OpenFreeMap, Photon and OSRM. Search sends the position rounded to about 1 km;
  a route needs the exact start.
- No key or password of ours is in the repository. The public Android Auto certificate of Open Headunit is.

## Performance

- One GPS subscription in place of two.
- While Android Auto covers the dashboard, its map, media listeners and header listeners are stopped.
- The background and the still parts of the gauge are drawn once and kept. A new speed redraws only the arc.
- A parked bike does not move the map camera, so nothing is drawn for it.
- The map stays loaded behind the other dashboard pages, so returning is instant; that costs memory.
- 60 frames a second is the aim, not a promise. Measurements are in the progress file.

## Known limitations

- The free OSRM and Photon servers suit personal use, not an app with many users. Terms and costs:
  `TOUR_DECK_MAP_PROVIDER_AND_LICENSES.md`. How the map works: `TOUR_DECK_MAP_ARCHITECTURE.md`. Routing and guidance:
  `TOUR_DECK_MOTORCYCLE_ROUTING.md`, `TOUR_DECK_ROUTE_GUIDANCE.md`.
- The map needs internet. There are no offline maps.
- The dashboard's texts are in English in the code, not yet in string files.
- The day/night look is for Android Auto only. The dashboard is always dark.
- Starting directions more than 50 m from a road shows "0 m" until the driver reaches the road.
- GPS keeps running in the background while a trip is recorded, also when parked, until the app is swiped away.
