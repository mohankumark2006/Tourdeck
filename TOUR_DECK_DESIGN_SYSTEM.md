# TOUR DECK design system

One place for how TOUR DECK looks. The look itself is the dashboard approved in batch 3; this only names its parts.
The parts to build with are in [TOUR_DECK_COMPONENT_CATALOG.md](TOUR_DECK_COMPONENT_CATALOG.md).

## Where things are

| What | File |
|---|---|
| All tokens | `os/…/design/DeckTokens.kt` |
| Panels, text, touch feedback, background | `os/…/design/DeckSurface.kt` |
| Buttons, fields, sliders, switches | `os/…/design/DeckControls.kt` |
| Badges, messages, rows, tiles, media | `os/…/design/DeckInfo.kt` |
| Dialog and bottom sheet | `os/…/design/DeckOverlays.kt` |
| The same tokens for Android views | `os/src/main/res/values/os_tokens.xml` |
| Styles for Android views | `Td…` and `DeckDialog` in `app/src/main/res/values/tourdeck.xml` |

The app has two kinds of screens. The dashboard is Compose. Self Auto, the ride panel, Settings, Trips, Fuel and About are
Android views. Both read the same values, and `DeckTokensTest` fails when they differ.

The `design` folder knows nothing about GPS, trips, music or navigation. Screens read those and hand over plain values.

## Tokens

### Colours (`Deck`)

| Token | Value | For |
|---|---|---|
| `Night` | `#010508` | first background |
| `Foot` | `#04202B` | second background, the lower edge of the screen |
| `Surface` → `SurfaceLow` | `#07131A` → `#03090D` | panels, from top to bottom |
| `Raised` | `#10222B` | elevated: buttons, fields, rows |
| `Cyan` | `#00E5FF` | first cyan: selection, progress, the one main action |
| `Edge` | `#2B7C93` | second cyan: outlines; carries white text |
| `Text`, `TextSoft` | `#FFFFFF`, `#A9BCC6` | first and second text |
| `Off` | `#4A5B64` | disabled or unknown |
| `OnCyan` | `#000000` | text on cyan |
| `Track` | `#33464F` | dividers, the part of a line not reached yet |
| `Good`, `Warning`, `Error` | `#1E8E4E`, `#FFB300`, `#FF5252` | states |
| `Selected`, `Pressed`, `Scrim` | cyan 14 %, cyan 22 %, night 80 % | states, behind dialogs |

`DeckArt` holds the colours only pictures use: gauge, sky, waves, map.

### Text (`DeckType`), in design pixels

| Token | Size | For |
|---|---|---|
| `Display` | 52 semibold | page title, temperature |
| `Heading` | 40 semibold | next turn, tile names, dialog titles |
| `Number` | 40 semibold, equal digits | distances, clock |
| `Unit` | 38 italic | unit under the speed |
| `Title` | 34 semibold | titles in cards and rows |
| `Button` | 34 bold | buttons |
| `Body` | 28 | normal text |
| `Label` | 26 soft | second line, names of values |
| `Small` | 23, equal digits | times, notes |

The speed is drawn by `SpeedDigits`, because no font on every phone has its shape.

### Space, corners, lines

- `DeckSpace`: XS 8, S 12, M 16 (between panels), MARGIN 18 (screen edge), L 20, CARD 26 (inside a card), XL 40, PAGE 60.
- `DeckRadius`: CONTROL 26 (buttons, fields), ITEM 30 (rail items), PANEL 38 (cards), RAIL 50, BAR 56.
- `DeckSize`: TOUCH 48 dp, TOUCH_PAGE 56 dp; lines of 1, 2 and 3 dp (normal, selected, focus); icon sizes.

A design pixel is one pixel of the 1672 × 941 design. `26.u` turns it into dp for the screen at hand. Touch sizes and lines are
real dp and never shrink.

### Light and motion

- `DeckGlow`: how strong the light of panels and lines is. There are no shadows: height is shown by a lighter surface and a line.
- `DeckMotion`: 180 ms for changes of state, 700 ms for the gauge.
- From page to page (`PageTurn`): the old page fades out in 90 ms, the new one fades in within 220 ms (a map gets three pictures more to take its new size unseen) and comes 28 units from the side it lies on. Never two pages at
  once, never a line of waiting movements, only drawing and no new layout. The map changes its size while it is covered by the background.
- Settings, Trips, Self Auto and the other screens do the same with `res/anim/os_deck_*`; the screen below stays still, so nothing black shows. "Reduce motion" switches all of it off.

## Rules

1. Take a component first, a token second. Never write a colour, text size or corner in a screen; a test looks for them.
2. One `Primary` button on a page.
   The exception is a ringing call: green Answer and red Reject (`DeckKind.HangUp`), each with an icon and a word. Red is for ending
   a call only.
3. Cyan means "chosen" or "the main action", not decoration.
4. Colour is never the only sign. Selected has a thicker frame, off is crossed out, warnings have an icon and words.
5. Unknown stays unknown: `--`, `Unknown`, or a `DeckMessage`. Never a made-up value.
6. A long name gets more lines or more room first. Only what still does not fit ends in dots. Numbers are not cut.

## Different screens

- `DeckLayout` places the areas; a wide and a tall arrangement; the camera hole stays free.
- On very narrow music cards the picture gives way to the name of the song. The music page still shows it.
- Tiles, buttons, rows and settings grow to a second line. Long instructions, dialogs and sheets scroll, their buttons stay.
- The Self Auto page has its four buttons in one bar over the whole width.

## Accessibility

- Text has a contrast of at least 4.5 on every surface (tested). White on the green call button has 3 or more; its label is large and bold.
  `Off` is lower on purpose and only marks what cannot be used.
- Everything that can be tapped is 48 dp or more. The slider is drawn thinner and takes touches in 48 dp.
- Text follows the phone's text size: up to 1.15 times on the dashboard, where panels have fixed places, up to 1.3 times on
  other dashboard pages, without a limit on the pages made of Android views.
- A white ring shows where a keyboard or remote is. Sliders move with the arrow keys and with a screen reader.
- Icons and buttons say what they do. Behind a dialog nothing is read or focused.
- With animations off in Android's settings, changes appear at once and the loading ring stands still.
