# Settings

One place keeps the settings of TOUR DECK OS: `DeckSettings` in `:os`. What Android Auto is told stays with the receiver.

## Who keeps what

| Kept | Where | Reset by "Reset all settings" |
|---|---|---|
| 22 settings of TOUR DECK OS | `DeckSettings`, in the preference files `tourdeck` and `navigation` | yes |
| Five choices for Android Auto: text size, look, picture quality, smoothness, driver side | the receiver's `utils/Settings`, shown through `ReceiverChoice` | yes, only these five |
| Connection type (this phone, cable, Wi-Fi), ride panel shown, speed warning | file `tourdeck`, chosen on the Self Auto screens | no |
| Trip, odometer, saved trips, fuel | `TourStore` and file `trip` | no |
| Last forecast, permission questions already answered | their own files | no |

Three keys are older than this page and were not moved: `speedUnit`, `muted`, `profile`. Choices made in earlier versions count.

## How it works

```
 tap -> Setting.choose -> value (Compose state) -> every screen that reads it is drawn again
                      `-> preference file
 start of the app, dashboard opens -> DeckSettings.load
```

- A `Setting` has a key, a default, its allowed values and the only copy of its value. `SpeedUnit.current`, `Nav.muted` and
  `Nav.profile` read from there.
- A missing value, an unknown name, a number outside its limits or another kind of value gives the default. Nothing crashes, and the
  next choice repairs the file.
- Nothing polls. A slider changes the screen while the finger moves and writes once, when it lets go.
- Nothing about settings is logged or sent.
- While the phone has not been unlocked since it was switched on, the defaults hold.

The page is drawn by `SettingsScreen` in `:os`. `SettingsActivity` in `:app` is still the screen around it: the receiver asks it whether
Settings is open, and does not come up over it.

## Settings and defaults

A new installation behaves as before this page existed.

| Page | Setting | Default | Choices |
|---|---|---|---|
| Display | Use a brightness of its own | off | on, off |
| | Brightness | 80% | 20 to 100% |
| | Keep the dashboard on | Always | Always, With a route, As the phone |
| | Top of the phone points | Either way | Either way, Left, Right |
| | Text size | As the phone | As the phone, Large, Largest |
| | Reduce motion | off | on, off |
| Dashboard | Speed in | km/h | km/h, mph |
| | Music card, Weather card, "Where to?" card | on | on, off |
| Navigation | Spoken directions | on | on, off |
| | Voice volume | 100% | 20 to 100% of the phone's music volume |
| | Distances in | Kilometres | Kilometres, Miles |
| | The map shows on top | Where you ride | Where you ride, North |
| | Find a new route by itself | on | on, off |
| | Routes for | the first one offered | only shown when the route service offers more than one |
| Audio & Bluetooth | Music while a direction is spoken | Lower it | Lower it, Pause it |
| | Album picture on the music card | on | on, off |
| | Names of Bluetooth devices | on | on, off |
| Weather | Weather card | on | the same setting as under Dashboard |
| | Temperature in | °C | °C, °F |
| | New forecast at most every | 30 minutes | 30, 60 minutes |
| Self Auto | Connect again when a session breaks off | on | on, off |
| | Text and button size | Normal | Small, Normal, Large |
| | Day or night look | Auto | Auto, Day, Night |
| | Picture quality | Auto | Auto, 720p, 1080p |
| | Smoothness | 60 fps | 30, 60 fps |
| | Driver sits on the | Left | Left, Right |
| General | permissions, reset | | |
| About | version, privacy, licences | | |

## Rules

- **Brightness** counts only for the windows of TOUR DECK OS. Android's own brightness is never written, and Self Auto keeps the
  phone's. Automatic brightness is Android's; the page leads to its switch.
- **Turning** is always landscape, as the design needs. "Left" and "Right" hold it one way round. Self Auto keeps turning both ways.
- **Hidden cards**: the other card takes the room. Without both, the map gets wider, as far as the ride bar can spare it, and the
  gauge moves to the middle. The speed, the
  map, the odometer and trip, and the card of a running route cannot be hidden. A call still shows its card.
- **Hidden weather card**: the weather service is not asked until the Weather page is opened.
- **No new route by itself**: off the route the card says so, and guidance waits until the rider is back on the line.
- **Miles** count on the dashboard, in Trips, on the ride panel and for the voice. Metres are what is stored. The fuel log stays in
  kilometres and km per litre.
- **Pausing music** is a wish to Android. The music app decides, and goes on by itself. TOUR DECK never presses play for it.
- **Not connecting again** is for Android Auto of this phone. Cable and Wi-Fi keep the receiver's own rules.
- **Permissions** are only shown. No settings page asks for one; a tap opens Android's page.
- **Reset** asks first.

## Left out, and why

| Asked for | Why not |
|---|---|
| Moving or resizing the dashboard's panels | the places come from the approved design; a free layout could cover the speed |
| Other accent colours, a light theme | the cyan is written into the map, the drawn gauge and the XML screens; half of them changed would look broken |
| Avoiding tolls or motorways | the public route server does not offer it |
| Weather more often than every 30 minutes | the terms of the weather service |
| Hiding the connection state or the notification of Self Auto | the tile is the only place that tells of a lost session; Android demands the notification |
| Choosing or connecting Bluetooth devices | Android does that; the page leads there |

## Android versions

`minSdk` 26. Newer parts are behind a check: notification permission (13), nearby devices (12), the page for one app's notification
access (11). Everything else on these pages exists since Android 8.

## Tests

`DeckSettingsTest`, `SettingsScreenTest`, `UnitsTest`, `DeckLayoutTest`, `NavTest` and `WeatherRepositoryTest` in `:os`;
`SettingsActivityTest`, `OdometerTest` and `SelfAutoTest` in `:app`.
