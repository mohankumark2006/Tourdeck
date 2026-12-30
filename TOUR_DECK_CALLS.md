# Calls

What the dashboard knows about phone calls, what it can do, and what Android keeps from it. Batch 13.

## The rule

TOUR DECK is **not** the phone app and does not ask to become it. The phone rings, chooses where the sound goes and keeps its own call
screen. TOUR DECK shows what Android tells it, and acts only when the rider taps.

```
 TelephonyCallback (Android 12+) / PhoneStateListener (8 to 11) -> AndroidCalls -> CallHub -> CallCards
 PHONE_STATE message (number), contacts (name)                  ->      ^             ^
 TelecomManager: answer, end, show the phone app                <- - - -'        a tap of the rider
 BluetoothHub (B12): name of a device connected for calls       ------------------------> CallCards
```

| File in `:os` | Work |
|---|---|
| `Calls.kt` | the states and the facts a screen may show; no Android in it |
| `CallHub.kt` | the one owner; runs while the dashboard is on screen and forgets everything when it leaves |
| `AndroidCalls.kt` | the only file that talks to Android's phone functions |
| `CallCards.kt` | incoming call, call in progress, row and explanation on the Phone page |

`CallHub` never talks to a music player, to Bluetooth, to the navigation voice or to Self Auto.

## States

| State | When | On screen |
|---|---|---|
| Unavailable | no telephone in the device | nothing |
| NotAllowed | permission missing | a row on the Phone page |
| Unknown | allowed, Android has not answered yet | nothing |
| Idle | no call | nothing |
| Incoming | it rings | card with Reject and Answer, on every page; "Second call" if one is already on |
| Outgoing | the line goes busy without ringing | "Outgoing call" |
| Active | answered, here or anywhere else, or a call was already on when the dashboard opened | "On a call" with End, in place of the weather card on Home |
| Ended, Rejected, NotAnswered | the line is free again | shown for 4 seconds |

- *Rejected* only when it was rejected here. If it stops ringing for another reason the card says "Not answered here": Android does not
  say whether the caller gave up, it was declined elsewhere, or it went to voicemail.
- After a tap the card waits for the phone. If nothing happens within 4 seconds it says so and offers the phone app.
- The card lies over music and weather. It leaves speed, map, next turn and arrival free. **Android's own message
  appears at the top centre as well and covers part of the gauge on Home** until Android takes it away. An app that is not the phone app
  cannot switch it off, so the card keeps its text low.

## Who is calling

"Unknown caller" is shown only if Android says that the number is hidden. If TOUR DECK may not know the number, or missed it because the
dashboard was opened while it already rang, the card says "Caller not shown". A name comes only from the rider's contacts, if those are
allowed. Name and number live in memory during the call. They are never stored, logged or sent, and the call history is never read.

## Permissions

None is asked for at the start. The Phone page has one row; it explains first, then Android asks. A refusal is not followed by another
question.

| Permission | For | Without it |
|---|---|---|
| `READ_PHONE_STATE` | to see that it rings, that a call is on, that it ended | no call cards |
| `ANSWER_PHONE_CALLS` | the buttons Answer, Reject, End | the card without those buttons, "Phone app" instead |
| `READ_CALL_LOG` | the caller's number on Android 9 and later | "Caller not shown" |
| `READ_CONTACTS` (since batch 3) | the name for a number | the number |

`READ_CALL_LOG` sounds like more than is done with it. Android ties the number of a ringing call to it. Google Play restricts it to phone
apps and a few approved uses, so it is declared **only in the GitHub build**. A Play build shows no names or numbers on Android 9 and later.

## Android versions

`minSdk` 26, `targetSdk` 36.

| Android | See the call | Number | Answer | Reject and End |
|---|---|---|---|---|
| 8.0, 8.1 (26, 27) | `PhoneStateListener` | with `READ_PHONE_STATE` | `acceptRingingCall` | **no public function**: not offered |
| 9 to 11 (28 to 30) | `PhoneStateListener` | with `READ_CALL_LOG` | `acceptRingingCall` | `endCall` |
| 12 to 16 (31 to 36) | `TelephonyCallback` | with `READ_CALL_LOG` | `acceptRingingCall` | `endCall` |

`acceptRingingCall` and `endCall` are marked as deprecated since Android 10. They still work in the versions tested here, and Android
offers nothing else to an app that is not the phone app. Google can take them away in a later version. A phone maker can also change them,
so **the buttons are not promised for every phone**; that is why the card waits for the phone and offers the phone app.

Where each version stands: 13 was run on an emulator. 9, 12 and 15 were simulated in tests (Robolectric). 8, 10, 11, 14 and 16 were never
run; for them the code was read and lint found no function that is too new. **This is no proof that calls work on Android 8.**

## What Android does not allow, or does not tell

- Calls in WhatsApp, Signal, Telegram and the like: not told to other apps. Their own messages still appear.
- Two calls: Android gives one state for the phone. A second call that rings is announced; which one goes on afterwards is not known, so
  no name is shown. Reject is not offered for it, because `endCall` may end the call that is on.
- Whether an outgoing call has been picked up.
- Mute, hold, swapping calls, keypad tones, loudspeaker, and hiding Android's own call message.

The last line and exact call details need the **default phone app role**. TOUR DECK would then have to replace the whole phone app,
emergency calls included. It is left out and not asked for. It would be a batch of its own, with the owner's approval.

Accessibility services and reading notifications to get around these limits are not used.

## Sound, music and Bluetooth

- Who gets the sound is up to Android. TOUR DECK takes no audio focus for calls and never changes the route.
- Android tells the music app to give way and later that it may go on. TOUR DECK sends the player nothing, before, during or after.
- The card names a device only if `BluetoothHub` says that it is connected **for calls** (HFP or an equal use). A device connected only for
  music is not named. "Connected for calls" does not say that the voice goes there.
- Buttons on a helmet or headset talk to Android directly, not to TOUR DECK. The card follows.

## Self Auto

The receiver was not changed. While Android Auto is on screen the dashboard is not, so `CallHub` is off and Android Auto shows its own
call message. Coming back, the dashboard asks Android anew: a call that is still on is shown, one that is over is not.

## Tested

**Simulated, in tests:** states, repeated and rapid news, answer and reject, a phone that does not react, permission given, refused and
taken away, second call, hidden number, headset for calls and for music only, leaving and returning, no command to the player.

**Android 13 emulator with its simulated phone line**, through Android's real phone software; the headset was a program that speaks real
Bluetooth: see batch 13 in [TOUR_DECK_PROGRESS.md](TOUR_DECK_PROGRESS.md).

**Not tested:** a real phone, SIM or caller, a real headset or helmet, sound that is really heard, two calls at once (the emulator's line
carries only one), phones with their own phone app (Samsung, Xiaomi and others), two SIM cards, Android 8.
