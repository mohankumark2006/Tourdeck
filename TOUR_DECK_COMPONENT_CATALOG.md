# TOUR DECK component catalog

What to build screens with. Tokens and rules: [TOUR_DECK_DESIGN_SYSTEM.md](TOUR_DECK_DESIGN_SYSTEM.md).
The tests draw all of these into `os/build/cards/` (`…-catalog-….png`) and `app/build/screens/`.

## Compose, for the dashboard (`app.tourdeck.os.design`)

| Component | What it is | States | Used in |
|---|---|---|---|
| `DeckTheme`, `DeckTextScale` | around every screen: scale and text size | | everywhere |
| `DeckText` | the only text | | everywhere |
| `deckPanel`, `DeckCard` | the dark glass; a card can be one button | pressed, focused | all pages |
| `DeckRailItem` | one place of the rail | selected, pressed, focused | rail |
| `DeckStatusIcon` | a state of the phone in the header | on, connected, warning, off | header |
| `DeckButton` | `Primary`, `Secondary`, `Call` | pressed, focused, disabled, loading | navigation, search, phone |
| `DeckIconButton` | `Plain`, `Ring`, `Raised` | pressed, focused, disabled | player, heart, map |
| `DeckToggle` | on and off | on, off, disabled | Settings |
| `DeckChoices` | one of a few, side by side | chosen (tick and thicker frame), not chosen, disabled | Settings |
| `DeckSlider` | a line from 0 to 1 | known, unknown, fixed, focused | song, volume, Settings |
| `DeckTextField`, `DeckSearchField` | text; search with glass and cross | focused, disabled, error | search |
| `DeckDialog` | one question, two answers | | Settings, before the reset |
| `DeckSheet` | more about something, from below | | **nowhere yet** |
| `DeckSpinner` | something is going on | | search, contacts, map |
| `DeckMessage` | loading, empty or failed, with a way out | `DeckTone` | search, contacts, map |
| `DeckBadge` | a short state in a capsule | `DeckTone` | map without internet, field errors |
| `DeckSectionHeader` | the name of a group | | contacts |
| `DeckInfoRow` | name and value | | odometer, trip |
| `DeckListRow` | a line of a list | pressed, focused | results, contacts |
| `DeckNumber`, `SpeedDigits` | numbers that change | | clock, speed |
| `DeckTile` | a big square to go somewhere | pressed, focused | applications |
| `DeckArtwork`, `DeckPlayerButtons` | media | with and without a picture; playing, paused, disabled, previous and next each on their own | music |

`WeatherCard`, `MusicCard`, `RideBar` and `Speedometer` are whole panels made of these. They stay with their data, outside `design`.

The three "nowhere yet" were asked for in batch 4 and no dashboard page needs one today. They are tested, and left out of the
release build by the shrinker until something uses them.

```kotlin
DeckButton("Start", kind = DeckKind.Primary) { … }
DeckMessage("Nothing found", detail = "Try another name.", icon = R.drawable.os_ic_search)
Box {
    Page(Modifier.deckBehind(asking))
    if (asking) DeckDialog("Start a new trip?", "…", yes = "New trip", no = "Cancel", onNo = { … }) { … }
}
```

Tap areas of your own: `Modifier.deckTap(shape) { … }`, never `clickable`, so that press and focus look the same.

## Android views (`app/src/main/res`)

| Style or drawable | For |
|---|---|
| `TdPage`, `TdBar`, `TdTitle` | a page, its upper bar, its title |
| `TdButton`, `TdButton.Primary`, `TdBarButton`, `TdPanelButton` | buttons; `td_button`, `td_primary` with pressed, focused, disabled |
| `TdMode` | one of a few choices; `td_mode` with selected |
| `TdField` | a text field; the error is Android's own |
| `TdLabel`, `TdValue`, `TdStat`, `TdDetail` | names, values, big numbers, second lines |
| `td_check` | the tick box |
| `DeckDialog` | every dialog of TOUR DECK, also the speed limit list and the exit menu. Its parent has to stay `ThemeOverlay.Material3.MaterialAlertDialog`; with a full theme as parent dialogs crash |

## A new component

Only when no component above can do it. Put it in `design`, take plain values and callbacks, use tokens only, and add it here
and to `DeckComponentsTest`.
