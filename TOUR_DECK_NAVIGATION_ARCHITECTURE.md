# TOUR DECK navigation

How a user gets from one place to another, and back. Batch 5, 29 December 2026.

## The parts

| Part | Where | Job |
|---|---|---|
| `Destination` | `os/.../Destination.kt` | The only list of places. Name, icon, whether the dashboard draws it, and its parent |
| `DeckNavigator` | `os/.../DeckNavigator.kt` | Which page is open, the search over it, Back, and protection against quick taps |
| `OsHost.open` | `os/.../OsHost.kt` | The dashboard asks the app for a screen it does not draw itself |
| `Routes` | `app/.../Routes.kt` | The only table from a destination to an Android screen |

No navigation library was added. The dashboard has five pages that share one map; a library would bring its own back stack and take the map apart on every change.

## The graph

```
Launcher ──> Home (dashboard)
              ├── Navigation        page     Back: Home
              ├── Music             page     Back: Home
              ├── Apps              page     Back: Home
              │    ├── Phone        page     Back: Apps
              │    ├── Trips        screen   Back: the screen that opened it
              │    ├── Fuel         screen   Back: the screen that opened it
              │    └── Self Auto    screen   Back: Home
              ├── Settings          screen   Back: the screen that opened it
              │    └── About        screen   Back: Settings
              └── Search            layer over Home and Navigation, Back closes it
```

| Destination | Drawn by | Opened from |
|---|---|---|
| Home, Navigation, Music, Apps, Phone | `DashboardActivity` | rail, map card, Apps page |
| Settings | `SettingsActivity` | rail, Self Auto page |
| About | `AboutActivity` | Settings |
| Trips | `TripsActivity` | Apps page, ride bar, Self Auto page |
| Fuel | `FuelActivity` | Apps page, Self Auto page, ride panel |
| Self Auto | `HomeActivity` connects, `AapProjectionActivity` shows the session | Apps page only |

## Back

| Where | Back |
|---|---|
| A dialog is open | closes the dialog |
| Search | closes the search, the page under it stays |
| Phone | Apps |
| Navigation, Music, Apps | Home |
| Settings, Trips, Fuel, About | closes the screen; the one that opened it is as it was |
| Self Auto page that connects | the dashboard; an unfinished connection is ended |
| Running Android Auto | asks: stop, picture in picture, or go to the dashboard |
| Home | puts the app in the background, it is not closed. Music, trip and guidance go on |

A page knows its parent, so there is no history that could grow or run in circles: Home is never more than two steps away.

The first Back within 0.7 seconds of reaching Home is ignored. A quick double press that closes a page, or a screen above the dashboard, does not also leave the app.

## Quick and repeated taps

- After a screen was asked for, further taps are ignored until the dashboard is in front again, or for two seconds if the screen never comes.
- Every screen is also started with `SINGLE_TOP`, so it cannot lie on itself.
- An unknown page name, for example from an older version, opens Home. A screen that cannot be opened changes nothing.

## Dashboard and Self Auto

Both stay alive and change places inside one task (`REORDER_TO_FRONT`). Until batch 4 `AapProjectionActivity` was `singleTask`; Android then destroyed the dashboard above it whenever Self Auto was opened again, and with it the map and the open page. It is `singleTop` now. All starts go through `AapProjectionActivity.intent()`, and a start past it closes the older instance.

There is also one `HomeActivity` only. A second one could stop the connection of the first when it closed.

Nothing opens Self Auto by itself at a normal start.

## Adding a destination

1. Add it to `Destination`, with a parent if it is a nested page.
2. A page: draw it in `Dashboard`. A screen: add it to `Routes`.
3. The compiler and `everyDestinationHasAScreen` point out what is missing.
