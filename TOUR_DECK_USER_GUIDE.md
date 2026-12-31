# TOUR DECK: user guide

Version 1.0.0, release candidate. A dashboard for long rides that runs on your phone in landscape. It needs no car monitor and no extra hardware.

**Look at the road, not at the phone. Set the destination and the music while you stand still.**

## Which phones

- Android 8.0 or newer with a 64-bit ARM processor. A 32-bit phone cannot install it.
- **Tried on a real phone:** only Android 13 (Samsung Galaxy S20+). **On an emulator:** Android 13 and, for a short time, 17.
  All other versions were checked in the code or with simulated tests. They should work, but nobody has seen them work.
- Internet for the map, search, routes and weather. Speed, trip and odometer need only GPS.

## Install

1. Copy the APK to the phone and open it. Android asks once to allow installing from that app; allow it, and take it back afterwards if you like.
2. Compare the file with `SHA256.txt` if it came over the internet.
3. Open TOUR DECK. The dashboard comes up.

An update keeps trips and settings **only if it is signed with the same key**. The test version and the later release have different keys: Android then refuses the
update, and removing the test version also removes its trips and odometer.

## What it asks for, and why

Everything is optional. After a "no" it does not ask again by itself; Settings, General leads to Android's page.

| Question | For | Without it |
|---|---|---|
| Location | speed, map, trip, weather, routes | no speed, no trip |
| Notifications (Android 13+) | the notice while a ride is recorded | recording works, no notice |
| Notification access | song title and music buttons | no song on the dashboard |
| Nearby devices (Android 12+) | the name of the connected Bluetooth device | "not allowed" on that page |
| Phone, answer calls, call log, contacts | the call card, its buttons, the caller's number and name | your phone app does it as always |
| Microphone | voice commands in Self Auto | Self Auto without voice |

Your trips, odometer and fuel log stay on the phone. Who gets which position: [PRIVACY.md](PRIVACY.md).

## Dashboard

- **Left:** Home, Navigation, Music, Apps, Settings.
- **Middle:** speed from GPS in km/h or mph. A dash means that there is no speed now.
- **Software odometer** counts all rides with this app. It is not the odometer of the motorcycle. **Trip** counts the ride since you last started a new one.
- "Has a gap" means that a part was ridden without GPS or while the app was closed. That part is not counted and not guessed.
- Recording goes on with the screen off, with a notice from Android. Swiping the app away ends it.

## Navigation

Tap **Where to?**, type at least three letters, choose a place, **Start**. **End** stops. **Mute** turns the voice off.

- The road ahead is bright, the road behind you fades.
- Without GPS it says "Guidance is paused" and goes on by itself. If you leave the route it looks for a new one.
- If the app closed while guiding, it asks "Continue to …?" the next time.
- **Routes are for cars.** They can use roads closed to motorcycles. Times know no traffic. Road signs come first.

More: [TOUR_DECK_NAVIGATION_GUIDE.md](TOUR_DECK_NAVIGATION_GUIDE.md)

## Music

Allow notification access once, then start music in your own app. Title, artist, picture and the buttons appear. The heart shows what the music app itself reports. It is grey if the
app offers no favourites. TOUR DECK plays no music itself and never starts any by itself.

Tried with Spotify on one phone. "Previous" may first go back to the start of the song. YouTube Music was not tried.

## Bluetooth

Shows which device is connected and where the sound goes. Connecting and pairing stay in Android's settings. Not tried with a real headset or helmet set.

## Calls

A normal SIM call shows a card with **Answer** and **Reject**, then **End** on Home. Android's own call message appears too. Tried only with made-up calls on an emulator.
**WhatsApp and other call apps are not supported.** They keep their own screens.

## Weather

Temperature, rain and wind where you are, from MET Norway, new at most every 30 minutes. Without internet it shows the last forecast, marked "Cached".

## Self Auto

Android Auto on this phone's own screen. It never starts by itself.

1. In Android Auto's settings, open ⋮ and tap **Start head unit server**. If it is not there, tap "Version and permission info" about ten times first. This is needed again after each phone start.
2. In TOUR DECK: Apps, **Self Auto**.
3. Back asks whether to go to the dashboard, keep a small picture or stop.

If Android Auto ends, it tries again for about 40 seconds and then tells you what to do. Tried on one real phone and the Android 13 emulator with Android Auto on the same phone.
**Another phone by cable or wireless was never tried**; the choices exist, but do not count on them.

## Settings

Display, dashboard, navigation, audio and Bluetooth, weather, Self Auto, general, about. "Reset all settings" keeps trips and odometer. Every setting: [TOUR_DECK_SETTINGS.md](TOUR_DECK_SETTINGS.md)

## Good to know

- Some phone makers close apps to save battery, also during a ride. Take TOUR DECK out of the battery saving in Android's settings.
- After several crashes in a row Android may wait up to an hour before it starts the recording again. Opening the app starts it at once.
- The phone gets warm with screen, GPS and map running. Keep it out of the sun, and charge it.
- The public route server used now is for light use and can fail or refuse at any time.
