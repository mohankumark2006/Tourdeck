# TOUR DECK: permissions and security

Batch 17, 30 December 2026. Part 1 was written before any code was changed.

**Checked again in batch 25, 31 December 2026:** permissions the same as after batch 17 with the later additions of batches 18 to 24, none new. No key, password or position in the code or the log.
One new finding, **medium, mended**: the check for updates and the links went to the project's old name on GitHub. After the change of name that account was free, so anybody could have taken it
and offered a false "update". They now go to the present address, and a test keeps the old one out. **Do not give the present GitHub name away without changing the app first.**
Risks that stay: Bouncy Castle 1.79 ([TOUR_DECK_LICENCES.md](TOUR_DECK_LICENCES.md)), the inherited Android Auto certificate, no permanent release key ([TOUR_DECK_RELEASE.md](TOUR_DECK_RELEASE.md)).

## 1. Initial findings (code as of B16, `551bbbd`)

Found by reading the code, both manifests and the finished B16 APK, not by a professional penetration test.

| No. | Severity | Finding |
|---|---|---|
| - | Critical | None found. |
| 1 | High | A web page (`tourdeck://connect?ip=…`) or any app (`AutomationReceiver`, `AutomationActivity`, `MainActivity`) could make Self Auto connect to an address of its choice. That side then receives what a car shares with Android Auto: position and microphone. Android Auto's link does not check who is at the other end. |
| 2 | Medium | The same doors let any app or web page start, stop or disconnect Self Auto during a ride. |
| 3 | Medium | `MainActivity`, an internal Self Auto page, was open to every app and offered itself for `geo:`, `google.navigation:` and Google Maps links, which it does not handle. Opening it asked for every missing permission at once. |
| 4 | Medium | Any app could press keys in a running session (voice, call buttons, media) or end it, through broadcasts meant for built-in car units. |
| 5 | Medium | The log held Bluetooth addresses and names, Wi-Fi names and addresses, and the spoken directions with street names, also in the release build. |
| 6 | Medium | The cloud backup took everything: every trip with its GPS route, hotspot passwords and phone addresses. The About page says trips stay on this phone. It also took the note of which permissions had been asked, so a new phone would not have asked. |
| 7 | Medium | Permissions without a reachable use: background location, reading system logs, changing system settings, shared storage, start at boot, superuser, sticky broadcasts. |
| 8 | Medium | Picking Self Auto asked for up to five things together, some not needed for that connection, and again on every pick. |
| 9 | Low | "Calls" on the Phone page also asked for contacts, and the other way round. |
| 10 | Low | Unencrypted HTTP was not used, but Android 8 did not forbid it. |
| 11 | Low | An answer from a map or weather server could be of any size. |
| 12 | Low | Every app was told when Self Auto connects and disconnects. |
| 13 | Low | Bouncy Castle 1.79 has six published vulnerabilities. See part 9. |
| 14 | Info | The Android Auto certificate and its private key are in the repository and the APK. They came with Open Headunit, are the same for all its users and protect nothing of ours. Without them Android Auto does not connect. |
| 15 | Info | Without a release key the release build is signed with this computer's debug key. |
| 16 | Info | No WebView. No trust shortcut on any internet connection. No secret of ours in the source. No call history read or stored. |

Found later, while the finished app ran on the emulator:

| No. | Severity | Finding |
|---|---|---|
| 17 | Medium | The GPS service wrote the exact last position to the log at every start, also in the release build. |

## 2. What was changed

| Finding | Change |
|---|---|
| 1, 2, 3 | `MainActivity`, `AutomationActivity` and `AutomationReceiver` are closed to other apps, and all links to them are gone. The shortcuts on the app's icon stay. |
| 4 | The receivers for wheel keys and ignition are off on phones and only turn on in a built-in car unit (a device that cannot make calls). The key receivers inside a session only listen to TOUR DECK. |
| 5 | Every log line passes a filter that hides Bluetooth and Wi-Fi addresses. Device and network names become a short mark that changes with every start. Directions and road names are not logged. |
| 6 | Only the choices of the settings page go to the cloud. |
| 17 | The line now only says whether there is a position. A test reads the source for such lines. |
| 7 | Seven permissions removed, see part 3. The boot receiver and the Wi-Fi start receiver, which no setting could turn on, are gone from the manifest. |
| 8 | Self Auto asks only for what the chosen connection uses, each thing once, after a page that says why. |
| 9 | Contacts and calls are asked separately. |
| 10 | `usesCleartextTraffic="false"` for all versions. |
| 11 | Answers above 8 million characters are refused. |
| 12 | The connection message to other apps is only sent if external control is allowed. No page can turn that on now. |

What no longer works because of this: starting or steering Self Auto from Tasker, MacroDroid, `adb` or a `tourdeck://` link.

## 3. Permissions

Removed: `ACCESS_BACKGROUND_LOCATION` (GitHub edition), `READ_LOGS`, `WRITE_SETTINGS`, `WRITE_EXTERNAL_STORAGE`,
`RECEIVE_BOOT_COMPLETED`, `ACCESS_SUPERUSER`, `BROADCAST_STICKY`. `BLUETOOTH` and `BLUETOOTH_ADMIN` now end with Android 11.

What the rider is asked:

| Permission | For | When | Android | Without it |
|---|---|---|---|---|
| Location | speed, map, trips, weather; Android Auto's directions | dashboard start; Self Auto start | all | no speed and no trips; the rest works |
| Notifications | the notice while a ride is recorded or Self Auto runs | together with location | 13+ | recording works, the notice is hidden |
| Microphone | voice commands in Self Auto | Self Auto start | all | Self Auto without voice |
| Nearby devices | which Bluetooth device is connected; finding the other phone in wireless mode | tap on the Bluetooth page; wireless mode | 12+ (Wi-Fi 13+) | "not allowed" there |
| Contacts | names and the contact list | tap on the Phone page | all | numbers only |
| Phone state, answer calls, call | the call card, its buttons, calling a chosen number | tap on the Phone page | all | the phone app does it |
| Call log (GitHub edition only) | the number of a ringing caller; the history is never read | tap on the Phone page | 9+ | "Incoming call" |
| Notification access | song title and music buttons | tap, on Android's own page | all | no song |
| Show over other apps | bringing Self Auto to the front | only if the rider turns it on in Android | all | a notice instead |

All of them are optional. After a refusal the app does not ask again by itself; the settings page leads to Android's page.

Granted by Android without a question: internet and network state, Wi-Fi state and change, foreground services (location, connected
device, media, microphone), audio settings, wake lock, turn screen on, full-screen notice. `moe.shizuku…API_V23` belongs to an optional
tool of the inherited receiver and does nothing unless the owner has installed and allowed Shizuku.

## 4. Where the position goes

| Who | What | Why |
|---|---|---|
| OSRM (public demonstration server) | exact start and destination, direction of travel | a route needs them; only when a route is asked for or left |
| Photon | position rounded to about 1 km, the search words | results nearby; the name of the town |
| MET Norway | position rounded to about 1 km | weather, while the dashboard is on screen |
| OpenFreeMap | the map area on screen | map tiles |
| Android Auto on the phone at the other end of Self Auto | exact position | its directions, as in a car |

All of them also see the internet address of the phone, as every server does. The GitHub update check sends no position. Trips and
the odometer stay on the phone. The position is not logged. Recording with the screen off goes on under Android's notice, and
needs no "all the time" permission because it is started on screen.

## 5. Bluetooth and calls

- Names of connected devices are shown, not stored by the dashboard. The receiver keeps the phone chosen for wireless mode, because it
  has to find it again. That stays out of the cloud backup.
- Caller name and number are kept in memory during the call and forgotten seconds after it, or on leaving the dashboard. They are not
  stored, logged or sent. TOUR DECK is not the default dialer and uses no accessibility service.

## 6. Doors open to other apps

| Component | Why | Protection |
|---|---|---|
| `DashboardActivity` | the app's icon | unknown page names open Home |
| `UsbAttachedActivity` | Android reports a USB device | acts only on a real USB device |
| `CarLauncherAlias` | icon for car launchers | off |
| `AutoStartReceiver` | a Bluetooth device connects | only Android can send this; off unless the owner turned it on |
| `ScreenOffAdminReceiver` | screen off as device admin | `BIND_DEVICE_ADMIN` |
| `RemoteControlReceiver`, `CarKeyBroadcastReceiver` | wheel keys of car units | off on phones |
| `MediaButtonReceiver` (AndroidX) | media keys | passes keys to the media session only |
| `ShizukuProvider` | see part 3 | a permission only the system and `adb` hold |
| `WakeUpService` (Google Nearby), `ProfileInstallReceiver` (AndroidX) | from the libraries | their own signature or shell permission |

All services of TOUR DECK are closed. A test fails if another door opens.

## 7. Network

HTTPS only, checked by Android's own certificate check. On Android 8 and 9 the TLS 1.3 help from B16 uses the same check. Two local
links do not check certificates, because nobody could issue one for them: the Android Auto link and the wireless set-up between two
phones. They never lead to the internet, and web pages and apps can no longer choose their address. Someone in the same Wi-Fi during
wireless mode remains a risk. Listening ports exist only in the wireless modes.

## 8. Storage and backup

Everything is in the app's private folder. Nothing is encrypted by the app: Android already encrypts the storage, and there is no
key worth a Keystore entry. A damaged trip database is set aside and a new one begins; a setting that cannot be read falls back
to its default. Cloud: the settings page only. Straight from phone to phone (Android 9+): also trips, odometer and fuel, but not
the answers to permission questions.

## 9. Libraries

About 319 name and version pairs from the build were checked against osv.dev.

| Library | Finding | Decision |
|---|---|---|
| Bouncy Castle 1.79 | CVE-2025-14813, CVE-2026-8763, CVE-2026-0636, CVE-2026-12860, CVE-2026-5598, CVE-2026-13506; mended in 1.85 | kept. Only the CarPlay code uses it, for ChaCha20-Poly1305, Ed25519, X25519, HKDF and SHA-512, which these reports are not about. Worth an upgrade together with a CarPlay test. |
| FFmpeg 9.0.2 and libusb | built files that came with Open Headunit 4.2.3; osv.dev cannot judge them | unresolved: their exact build is not known |
| All others | nothing known | - |

## 10. Build and signing

Release builds are not debuggable. No key or password is in the repository. Without a release key the build is signed with this
computer's debug key: fine for testing, not for publishing. Nothing about signing was changed.

## 11. Self Auto

Its screens and services are closed to other apps. Its connection to Android Auto, USB and wireless code are unchanged. Android Auto
itself still starts it the way it did. Without the microphone it runs without voice.

## 12. Checks

Reading the code and automated tests are not a penetration test. What was done:

| Kind | What |
|---|---|
| Automated | `SecurityTest` and `PrivacyTest`: open doors, links, removed permissions, HTTP ban, car unit receivers, what is asked and that a no counts, hidden names and positions in the log, backup rules, broken and endless answers, caller texts, strange launches. The numbers are in [TOUR_DECK_PROGRESS.md](TOUR_DECK_PROGRESS.md). |
| Android 13 emulator, release build | from outside: 4 activities, 2 services and 6 broadcasts refused by Android; 5 links find no TOUR DECK; faked ignition and key broadcasts change nothing in a running session; a strange launch opens Home |
| | Self Auto starts with the microphone refused and does not ask again; it also starts from the icon's shortcut |
| | a trip records with the screen off without the "all the time" permission; without location the dashboard says so and keeps trip and odometer |
| Only read in the code | USB, wireless, car units, real calls, backup to a real Google account, Android 8 to 12 and 14 to 16 |

## 13. Remaining risks

- The Android Auto link cannot check who is at the other end. In wireless mode somebody in the same Wi-Fi could try to take part.
- The Android Auto key is public (finding 14). Google could stop accepting it.
- Bouncy Castle 1.79 and the FFmpeg and libusb files of unknown build (part 9).
- OSRM's demonstration server gets exact places and makes no promises. An own server would mend that.
- Whoever holds the unlocked phone, or a rooted one, can read the trips.
- The app has no release key yet.

## 14. Google Play

Not a decision, only what Google would ask about:

- The call log permission is only in the GitHub edition, because Play allows it to few apps.
- Play wants reasons for the foreground service types (location, connected device, media, microphone), for the full-screen notice and
  for showing over other apps.
- Play needs the data safety form: position goes to the services in part 4.
- Self Auto uses Android Auto in a way Google does not offer officially. Play may refuse it.
