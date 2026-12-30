# TOUR DECK Bluetooth

TOUR DECK shows what Bluetooth is doing. It does not search, pair, connect, disconnect or switch the radio; Android's own
settings do that better and ask the rider first. A tap leads there.

## Seven things that are not the same

| Question | Where the answer comes from | Shown |
|---|---|---|
| Is the radio on? | `BluetoothAdapter` | header, Settings, Bluetooth page |
| Is a device near? | a search | not used at all |
| Is a device paired? | Android's list | not shown; paired is not connected |
| Is a device connected, and for what? | Android's profiles: music, calls, hearing aid, LE Audio, data | name and use |
| Where does music come out? | `AudioManager` from Android 13, `MediaRouter` before | Bluetooth page, Music page |
| Is Android Auto connected? | `AapService`, `CommManager` | Self Auto; not mixed in here |
| Is a music app there? | `MediaHub` | music card; not touched by Bluetooth |

## How it is built

```
Android's messages, profiles, sound outputs -> AndroidBluetooth (BluetoothRadio) -> BluetoothHub -> header, Settings, Bluetooth and Music page
```

| Part | Job |
|---|---|
| `BluetoothNow` | everything known at this moment, and the one line that describes it |
| `BluetoothHub` | the only owner in the dashboard; `now` is a `StateFlow`, so the same news twice changes nothing |
| `BluetoothRadio`, `AndroidBluetooth` | the phone behind a small interface; public Android calls only |
| `BluetoothScreen` | the page |

- **Events, no polling.** Any message is only a reason to look again. Several at once lead to one or two looks.
- Asking which devices are connected goes to another process, so it happens off the main thread.
- It works while the dashboard or Settings is on screen. Then the receiver, the callbacks and the open profiles are let go and
  everything is forgotten. **There is no watching in the background**; on the way back it is read anew.
- The receiver of Android Auto keeps its own Bluetooth code in `:app`. Nothing there was changed.

## States

| State | When | Header |
|---|---|---|
| Unavailable | the phone has no Bluetooth | crossed out |
| Off | the radio is off | crossed out |
| NotAllowed | on, but Android may not tell which devices | white |
| Unknown | Android has not answered | grey |
| NoDevice | on, and nothing is connected | white |
| Connected | at least one device, or a Bluetooth sound output | cyan with a dot on each side |

"Disconnected" is not a state of its own but a note with the time, for a device that left while TOUR DECK was looking.

## Permission

| Android | Needed |
|---|---|
| 8 to 11 | `BLUETOOTH`, given at installation |
| 12 and later | `BLUETOOTH_CONNECT` ("Nearby devices"), only for names and uses |

- Asked for only after a tap on "Show device names", never by itself. When Android shows no question any more, the button opens
  the app's page in Android's settings.
- Without it the page still knows whether the radio is on and whether a Bluetooth sound output is there, without a name.
- The dashboard needs neither `BLUETOOTH_SCAN` nor location for this. The app declares `BLUETOOTH_SCAN`, `BLUETOOTH_ADMIN` and
  `BLUETOOTH_ADVERTISE` for wireless Android Auto, as before. Self Auto asks for "Nearby devices" itself, so it may already be given.
- Names stay on the screen. Addresses are used only to tell devices apart in memory; they are never shown, stored or logged.

## Music

The hub never sends a command to a player: nothing starts when a helmet connects, and nothing is stopped when it leaves. Whether
music pauses then is up to Android and the music app. The Music page names the output beside the volume. The device's name is used only
when a single one is connected for music; with two of them Android does not say which one plays, so it reads "Bluetooth".

## Tested

| How | What |
|---|---|
| Made-up phone, automated | all states, permission given and taken back, several devices, missing names, duplicate messages, background, music untouched |
| Robolectric's simulated Android 9 and 15, once also 12 | reading profiles, refusal, letting go |
| Android 13 emulator with **virtual** devices (Google's Bumble) | see below |
| Real helmet, headset, car or phone | **not tested** |

On the emulator Android's real Bluetooth software paired and connected with a virtual headset and a virtual speaker, both for
music (A2DP). Checked: paired but not connected, connecting, losing the link, two devices, radio off and on, a device that left while the app was
in the background, permission refused, given and taken back, the end of the process, Self Auto at the same time.

## Known limits

- Calls (HFP), hearing aids, LE Audio and data-only devices such as watches were never tested with a device, virtual or real.
- No sound was sent to the virtual devices: the test player only claims to play.
- Phones differ in what they report. A phone that answers for neither music nor calls stays at "not known".
- Before Android 13 the sound output is the coarser answer of `MediaRouter`. Not tested on a running phone.
- Android 8 was only checked in the code.
