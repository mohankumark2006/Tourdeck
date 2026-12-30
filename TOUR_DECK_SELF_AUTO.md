# Self Auto inside TOUR DECK

Two experiences in one app, one process and one set of shared parts. TOUR DECK OS opens first. Self Auto, the Android Auto receiver,
runs only after the rider picked it. Test results are in [TOUR_DECK_PROGRESS.md](TOUR_DECK_PROGRESS.md).

## Who owns what

| Part | Owner | Used by |
|---|---|---|
| GPS | `GpsLocationService`, one request with the users DASHBOARD and SELF_AUTO | speed, map, trip, Android Auto |
| Trip and odometer | `Trip`, written from that one GPS request | both; Self Auto counts nothing of its own |
| Android Auto connection | `AapService` and `CommManager` | the Self Auto page and the Android Auto screen |
| Dialling again | `AutomaticReconnect` in `AapService`, one timer; `PhoneLink` counts | |
| What Self Auto is doing, and which side the rider is on | `SelfAuto` | the tile, the Self Auto page, the raise gate |
| Bringing Android Auto to the front | `ProjectionRaiseGate` | every automatic start |
| Music on the dashboard | `MediaHub`; reads and controls the player's own session | dashboard |
| Bluetooth on the dashboard | `BluetoothHub`; looks only | dashboard |
| Calls on the dashboard | `CallHub`; only while the dashboard is on the screen | dashboard; in Self Auto, Android Auto shows calls itself |
| Route and guidance | `Nav` | dashboard; Android Auto has its own maps |

## Switching

- A fresh start opens the dashboard with the startup film. While the app is running, the icon returns to the side that was open last,
  without the film.
- Self Auto on the Applications page connects, or goes back to the running session. Quick taps lead to the same page and session.
- Back in Android Auto asks: dashboard, picture in picture or stop. "Go to dashboard" keeps the session.
- The dashboard comes back as it was left: page, route, trip and music are not touched by switching.
- **On the dashboard a lost Android Auto is not dialled again**, because it would come up over the dashboard. The tile says that it is
  disconnected; a tap connects again. This holds for Android Auto of this phone. Another phone on a cable or on Wi-Fi comes up as
  before, because it was connected by hand.
- Tried and dropped: letting the session come back without its picture. Android Auto then opens a page of its own over the dashboard.
- Going to the dashboard in the second in which a session is being formed: Android Auto still comes up once, as it was just picked.
- An automation command that asks for the picture is a choice of the user and still brings it up.

## States

| Tile on the Applications page | Meaning | What to do |
|---|---|---|
| Android Auto on this phone | not used yet | tap to start |
| Starting Android Auto | dialling or shaking hands | |
| Running. Tap to go back | connected | tap to go back |
| Reconnecting | lost, dialling again by itself | wait, or tap and cancel |
| Disconnected. Tap to start | it ran and has ended | tap to start |
| Not connected. Tap to try again | the server is off, or the retries are over | tap; the page says which one it is |

## Dialling again

Only while "Connect again when a session breaks off" is on in Settings, which is the start. Off, a lost session waits for a tap.

The rules of batch 5 are unchanged: every 3 seconds, at most 4 lost sessions in a row and 12 refused dials, about 40 seconds, only while
TOUR DECK is on the screen. New: they run only while the rider is in Self Auto. For a minute after a lost session, picking Self Auto
keeps dialling as well, because Android Auto's server needs a moment to come back. The server is never restarted by the app; Android allows that only to the user.

Start Android Auto's head unit server by hand (Android Auto settings, ⋮, "Start head unit server"):

- after Android Auto was force-stopped or updated, or the phone was started again
- when the server accepts the connection but never answers; stop it there first

## When the connection service ends

With Android Auto of this phone, `AapService` and its notification end when the session is over, nobody is dialling and the rider is on
the dashboard. Android does not start it again without a session, also after the app was swiped away. In cable and wireless mode it keeps
waiting for the other phone, as before.

## Security

- The Android Auto screen can no longer be opened by other apps. The page, the connection service and the GPS service never could.
- Open to other apps, as before: the automation commands, shortcuts and `tourdeck://` links of the receiver. A web page's link can end or
  start a connection after a tap. Closing them would break automation, so this is left as a decision for the owner.
- No new permission, no new network use, nothing about callers or places in the new log lines.

## Limits

- The picture-in-picture window is mostly black.
- The dashboard's guidance and Android Auto's own maps are two routes. If both are running, both speak. Mute or stop one of them.
- Cable and wireless were not tested with a second phone.
