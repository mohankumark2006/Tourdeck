# Android 8 to the newest: what works where, and how we know

`minSdk` 26 (Android 8.0), `targetSdk` and `compileSdk` 36 (Android 16), 64-bit ARM phones only.

**TOUR DECK has run on one real phone (Samsung Galaxy S20+, Android 13, batch 23), and on emulators with Android 13 and, for a short time, 17.** All other
versions were checked in the code and, where marked, with automated tests on a simulated Android. That finds many faults, but it is no
proof that the app works on such a phone.

## How each version was checked

**R = ran on a real phone** (one Galaxy S20+, batch 23, at home). 1 = ran on an emulator. 2 = automated tests on a simulated Android. 3 = code read, and lint for functions that are too new. 4 = not tested.

| Android | API | App as a whole | GPS, trip, odometer, calls, Bluetooth, settings, start and return | Map drawing, real sound, real Bluetooth, real calls |
|---|---|---|---|---|
| 8.0 | 26 | 3 | 3 | 4 |
| 8.1 | 27 | 3 | 3 | 4 |
| 9 | 28 | 3 | 2 | 4 |
| 10 | 29 | 3 | 2 | 4 |
| 11 | 30 | 3 | 2 | 4 |
| 12 | 31 | 3 | 2 | 4 |
| 12L | 32 | 3 | 3 | 4 |
| 13 | 33 | **R**, **1** | **R** with made-up places and calls, **1** and 2 | map R and 1; music from Spotify R; Bluetooth 1 with simulated devices; real calls and headsets 4 |
| 14 | 34 | 3 | 2 | 4 |
| 15 | 35 | 3 | 2 | 4 |
| 16 | 36 | 3 | 2 | 4 |
| 17 | 37 | 1, short: see below | 1 in part | map 1, the rest 4 |

The simulated Android is Robolectric. It has no version for 26, 27 and 32 on this computer, and nothing was downloaded for it.
Android 17 was on this computer already and is newer than the app's `targetSdk`. Seen there: start, map, weather, speed, a planned route,
recording with the screen off and its notice, a call shown and answered, Back, Settings, only approximate location. Not seen there:
guidance, a restart, Self Auto, Bluetooth.
Seen since then, in batch 25: guidance, all pages one after the other, a crash and the start after it with the trip kept. Self Auto and Bluetooth have still not run there.

The two ways for old phones, OpenGL and the app's own TLS 1.3, ran on Android 13 in a test build that was forced to use them: map, search,
weather and route came. On Android 8 or 9 itself they have not run.

Self Auto needs Google's Android Auto app, so its connection is only known from Android 13 (1); its rules are tested without a version (2).

## Found and mended in batch 16

| Fault | Who had it | Now |
|---|---|---|
| **No route at all.** The route server only speaks TLS 1.3; Android has it since version 10 | Android 8, 8.1, 9 | the dashboard's questions use the TLS part (Conscrypt) that the app already contains for Android Auto. Android's own certificates still decide whom to trust |
| **No map.** The map library could only draw with Vulkan, and stores would have hidden the app from phones without it | older phones without Vulkan 1.0 | the same library in the edition with both renderers: Vulkan as before, OpenGL ES 3 where there is no Vulkan |
| A refused start of the GPS service ended the app | Android 8 and newer (Self Auto), 12 and newer (dashboard), if the app goes to the background in that very moment | no crash; the dashboard asks again when it is next on screen |
| An old GPS message without details would have ended the app | Android 8 and 9 | accepted |
| The fixed landscape direction is ignored on tablets and open foldables | Android 16 | the app asks Android to keep it. Google ends this way out with `targetSdk` 37 |

## Permissions by version

| Permission | Android | For | Without it |
|---|---|---|---|
| Location | all; from 12 the rider can choose "approximate" | speed, map, trips | no speed and no trip; approximate is enough for weather only |
| Notifications | 13+ | the notice that a ride is recorded | recording works, the notice is not shown |
| Nearby devices (`BLUETOOTH_CONNECT`) | 12+; before, nothing is asked | which device is connected | "not allowed" on the Bluetooth page |
| Phone (`READ_PHONE_STATE`) | all | a call on the dashboard | no call card |
| Answer calls (`ANSWER_PHONE_CALLS`) | 8+; ending a call exists since 9 | the two buttons | the phone app does it |
| Call log | 9+, only in the GitHub edition | the number of a caller; before 9 the phone permission is enough | "Incoming call" without a number |
| Contacts | all | names | numbers only |
| Notification access | all | song and music buttons | no song |

Batch 16 added no permission. Batch 17 removed seven: [TOUR_DECK_SECURITY.md](TOUR_DECK_SECURITY.md).

## What Android does differently

| Subject | Since | What TOUR DECK does |
|---|---|---|
| Starts from the background are refused | 8, stricter in 12 | GPS starts while the dashboard is on screen; a refusal is caught |
| Foreground services need a type | 10, a permission for it in 14 | location for GPS; connected device and media for Self Auto; the microphone type only while it records |
| After a phone start, no service with the media type may start | 15 | such starts of the receiver are off by default. If switched on, Android 15 can refuse them: this is logged, and Self Auto starts from the dashboard |
| Time limit for foreground services | 15 | only for types that TOUR DECK does not use |
| Receivers must say whether other apps may send to them | 14 | all go through AndroidX, which says it |
| Pending intents must be fixed or changeable | 12 | all say it |
| Content goes under the system bars | 15 | the dashboard hides the bars and keeps its distance from the camera hole (9+) |
| Back is a gesture that apps are told about | 16 | all Back actions use the AndroidX way. A real Back **button** assigned to Android Auto in the receiver's key settings may no longer arrive; not tested |
| Calls are watched in another way | 12 | `TelephonyCallback`, before it `PhoneStateListener` |
| Sound output is told exactly | 13 | before, `MediaRouter`, which is coarser |
| Memory pages of 16 KB | 15, some phones | all native parts are built for it |

Android can still end the app to save battery, on some brands even while a ride is recorded. TOUR DECK cannot forbid that. The trip
is on the disk at every step and goes on after the next start.

## Internet services on old Android

| Service | TLS | Root certificate | On Android 8 |
|---|---|---|---|
| OpenFreeMap (map) | 1.2 and 1.3 | GlobalSign R1 | known |
| Photon (search) | 1.2 and 1.3 | ISRG X1 | known |
| OSRM demo (routes) | **1.3 only** | ISRG X1 | known; TLS from the app |
| MET Norway (weather) | 1.2 and 1.3 | HARICA 2015 | known |

Checked on 30 December 2026 with the servers themselves and the certificate list in the source of Android 8.0. Servers change; a phone
that no longer gets updates can lose a service at any time.

## Libraries

None needs more than Android 7 (API 24). Only one was exchanged: `org.maplibre.gl:android-sdk`
for `android-sdk-vulkan-opengl`, same version 13.8.1, same licence. Newer versions of others exist; none was needed for this batch. Newer
Compose needs `compileSdk` 37.

## Limits that code cannot remove

- 32-bit phones are not supported.
- Google decides on which Android versions its Android Auto app runs and is updated.
- Calls: some brands use their own phone app. Answer and End are asked for through Android and may do nothing there.
- The map without Vulkan needs OpenGL ES 3.0.

## Next, with real phones

Android 8 or 9 (map, a route, a ride with the screen off, a call), Android 12 (first start, approximate location), Android 15 or 16 (Back,
a ride with the screen off), a tablet or foldable on 16.
