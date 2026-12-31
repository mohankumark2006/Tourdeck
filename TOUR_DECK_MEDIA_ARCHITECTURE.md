# TOUR DECK music and media

TOUR DECK plays no music. It shows and controls the music app that is already on the phone, through Android's own media
sessions. No account, key, cost or new permission.

## How it is built

```
music apps -> Android's list of media sessions -> MediaHub -> music card (Home) and Music page
```

| Part | Job |
|---|---|
| `MediaHub` | the only owner: finds players, chooses one, holds what is on screen, sends the rider's taps |
| `Player`, `SystemPlayer` | one media session behind a small interface, so that tests can bring made-up players |
| `SongArt` | the picture: shrinks large ones to 640 pixels and reads files off the main thread, keeps the last six files |
| `MediaAccessService` | the notification access itself; tells `MediaHub` when it is given or taken back |

- Everything comes by callback. A player is read once when it appears; after that only what it reports counts.
- The line of the song moves once a second, only while it plays and the page is visible. Volume follows the phone's setting
  and connected devices; it used to be asked once a second.
- When the dashboard is hidden, or Self Auto covers it, all listeners are removed and the song is forgotten.

## Which player is shown

1. The one the rider picked on the Music page, until another one starts to play
2. The one that started to play last
3. When none plays: the one that was on screen

Self Auto repeats the song of the music app in a session of its own, so it counts only when there is no other player.
Sessions without a song that do not play, like those of Bluetooth and calls, are left out. Choosing a player starts and stops nothing.

## What the rider sees

| Case | Shown |
|---|---|
| No player | "Nothing playing", "Play starts your last player" |
| No access | "Song info is off", "Tap to allow"; the Music page says why |
| No title or artist from the app | "Unknown song", "Unknown artist" |
| No picture | the TOUR DECK music picture, never the one of the song before |
| No length | "-:--" and an empty line |
| Long names | end in "…" |

## Buttons

| Button | Works when |
|---|---|
| Play, pause | always; as a clear "play" or "pause" if the app takes these, else as the media key |
| Previous, next | the app offers them, or says nothing at all about its buttons; else grey |
| Moving in the song | only if the app offers it |
| Like | the app has a like button of its own, or takes a heart or a thumb; else the heart is grey |

The app's own like button counts before a rating. Spotify says that it takes ratings but never tells one, so before batch 23 the heart stayed empty for a
saved song and a tap reached nothing. The heart always shows what the app reports, never what was tapped: if the app refuses, nothing changes.

Without any player, or without access, the buttons send Android's media key, and Android decides which app gets it.

## Access

Android shares songs only with apps that have **notification access** (Settings, Notifications, Notification access,
"TOUR DECK song info"). TOUR DECK reads no notification. It never opens that page by itself, only after a tap. Given or taken
back while the dashboard is open, the card changes at once.

The manifest also asks to see apps that offer a music service (`queries`), only to show their names. An app that is still hidden
is called "Music app".

## Calls, other sounds, headphones, Bluetooth

These belong to the music app: Android tells it to pause, and it decides whether to go on. TOUR DECK takes no audio focus for
music and never sends a command by itself, so it cannot start music after an interruption. It shows what the app reports.
If the music app goes on by itself after a call, that is its own choice. `CallHub` shows calls and never talks to a player; see
`TOUR_DECK_CALLS.md`.

The Music page names the output in use. That comes from `BluetoothHub`, which never talks to a player; see `TOUR_DECK_BLUETOOTH.md`.

## Tested

Kept apart on purpose. **A test player is not Spotify.**

### Real apps: Android 13 emulator (Pixel 7)

| App | Found | Song, picture, buttons |
|---|---|---|
| Spotify 9.2.10.3040 | its session is seen; it says "Please login to use Spotify" | **not tested**, needs an account |
| YouTube Music 5.04.51 | its session is seen; it says "Please sign in to YouTube Music" | **not tested**, needs an account |
| YouTube | asks for an update before it plays | **not tested** |

So no music app can be called supported yet. With the two signed out, the card rightly says "Nothing playing".

### Made-up players on the same emulator

| Check | Result |
|---|---|
| Song, artist, picture, position | shown |
| Pause, next, previous, play, like | each arrived once, and the right one |
| Moving in the song | only in automated tests |
| No name | "Unknown song", without the old picture |
| Player closed, and player killed | "Nothing playing" |
| Second player starts | takes over; the Music page can go back to the first |
| Call rings, player gives way by audio focus | it stopped and went on by itself; TOUR DECK sent nothing |
| Access taken back and given on screen | noticed both times, no question by itself |
| To the home screen and back | right song, no command sent |
| Self Auto opened and left | works; dashboard, guidance, trip go on, one GPS request |
| Crashes | none |

### Automated, on simulated Android 9 and 15

`MediaHubTest`, `MediaAccessTest`, `MusicScreensTest`: finding, choosing and picking players, new songs, missing picture and
names, play and pause, previous and next, seeking offered or not, likes, closed player, access denied and taken back,
interruption, headset unplugged, background and return, long names, no player, 500 quick song changes.
Interruption and headset are only half a test: they show that TOUR DECK stays quiet, not what a real music app does.

## Android versions

| Version | State |
|---|---|
| 8 | lint finds no call that is too new. **Never run** |
| 9, 15 | automated tests on simulated Android |
| 13 | emulator |
| Real phone | not tested |

## Known limits

- Spotify, YouTube Music, Bluetooth headphones and a real phone are open, see above.
- Pictures that an app only gives as a web address are not downloaded; the TOUR DECK picture is shown.
- While music plays on another device (cast), the volume line still belongs to the phone.
- A like button of an app's own is recognised by its English name.
