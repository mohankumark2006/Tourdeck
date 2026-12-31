# TOUR DECK 1.0.0, release candidate

31 December 2026. Version code 1. The first version. For tests by its owner, not published.

## What it can do

- **Dashboard** in landscape: speed from GPS, software odometer, trip, weather, music, calls, status of Bluetooth, internet and GPS
- **Navigation:** live map, search, routes, spoken directions, arrival time, a new route after leaving the old one, the road behind you fades
- **Trips:** recorded with the screen off too, history, fuel log. Parts without GPS are marked and never guessed
- **Music:** song, picture, play, pause, next, previous and heart for the music app that is playing
- **Calls:** answer, reject and end a SIM call from the dashboard
- **Self Auto:** Android Auto on the phone's own screen, only after a tap
- After a crash or a restart, trip and odometer are still there, and a cut-off route is offered again
- No advertising, no account, no data to us

## New look of page changes

The old page fades out, the new one fades in and comes a little from its side, in about a third of a second. "Reduce motion" switches it off.

## Last important corrections

- After a crash while guiding, the route was lost. Now the app asks "Continue to …?"
- The heart follows what the music app says
- The road behind the arrow fades, also after lost GPS
- The question for location comes on the very first start
- The check for updates went to the project's old address on GitHub, which somebody else could have taken over
- The About page names everyone whose code is inside and shows all licence texts

## Compatibility

Android 8.0 (API 26) or newer, 64-bit ARM only. Ran on one real phone with Android 13 and on emulators with Android 13 and 17. Other versions only checked in the code and with simulated tests.

## Known limits

- Never used on a real ride. Real calls, Bluetooth headsets, YouTube Music, and Self Auto with a second phone by cable or wireless were not tried
- WhatsApp and other call apps are not supported
- Routes are for cars and know no traffic. The route server is a public demonstration and can refuse
- On an old phone with a faulty display the map ran at 48 to 51 pictures a second; 60 or more only on the emulator
- Very long rides: the longest run without a stop was 119 minutes, on an emulator
- On the first start after installing, the start animation is cut short
- Signed with a test key until the owner has made the release key. A later release cannot update this version
