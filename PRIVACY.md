# Privacy Policy for Tourdeck

**Last updated:** December 30, 2026

This Privacy Policy applies to the mobile application **Tourdeck** (package name: `app.tourdeck.auto`), developed and published by **Mohan** ("we", "our", or "us").

We are committed to protecting your privacy. This document outlines how Tourdeck handles device data and permissions.

---

## 1. Developer and Application Identification

- **Application Name:** Tourdeck
- **Package Name:** `app.tourdeck.auto`
- **Developer / Publisher:** Mohan
- **Official Website:** https://godzemohan.in

---

## 2. No Collection of Personal Data

**Tourdeck does NOT send your data to us, and does not sell it.** Only the dashboard's own map and weather use outside services, as described below. Your trips and fuel log are kept only on your phone, as described in section 5.

The dashboard's own map, search and routes come from free public services, without an account or an identifier of yours:

- **OpenFreeMap** delivers the map, so it sees which area is shown.
- **Photon** (komoot) gets the words you search for and your position rounded to about 1 km.
- **OSRM** gets the exact start and destination of a route when you ask for one, or when you leave the route. Then it also gets the direction you are moving in.
- **MET Norway** (the Norwegian Meteorological Institute) gets your position rounded to about 1 km, for the weather on the dashboard, while the dashboard is on screen. It writes down the internet address (IP) of the phone together with that position and keeps these records in Norway. Photon gets the same rounded position to name the town. An approximate location permission is enough for both.
- **A motorcycle route server**, only if whoever built the app has set one up, gets the same instead of OSRM for motorcycle routes.

For Android Auto, the application functions strictly as a display and input receiver for your Android smartphone using the Android Auto Protocol (AAP). All data displayed on that screen (such as navigation maps, music metadata, messages, and contacts) remains on your connected phone and is processed directly by the official Android Auto application installed on that phone, subject to Google's Privacy Policy.

---

## 3. Permissions and Sensitive Data Usage

Tourdeck requests specific system permissions exclusively to fulfill its core automotive projection functions:

- **Microphone (`RECORD_AUDIO`, `FOREGROUND_SERVICE_MICROPHONE`):**
  - **Purpose:** Used solely when you initiate a voice query (e.g. Google Assistant, voice commands, or in-car messaging) to capture your voice via the head unit's microphone and stream it in real-time to Android Auto on your phone.
  - **No Recording or Storage:** Voice audio is streamed directly through the local protocol connection. Tourdeck **never** saves, records to disk, analyzes, or transmits audio data to any third-party or remote server.
- **Location (`ACCESS_FINE_LOCATION`, `ACCESS_COARSE_LOCATION`):**
  - **Purpose:** If the "GPS for Navigation" setting is enabled, Tourdeck reads the vehicle/tablet hardware GPS fix and speed to pass it to Android Auto on your phone, providing more accurate navigation in tunnels or poor reception areas.
  - **Background location (`ACCESS_BACKGROUND_LOCATION`, GitHub builds only):** Declared so that you can choose "Allow all the time" in the system's permission settings. Android 10 and newer otherwise give no location to a session that starts while Tourdeck is not on screen (auto-start at boot, automation). The app never asks for it by itself, and it is used for the same purpose only: passing the GPS fix to Android Auto during a session.
  - **Trip history:** While Android Auto is running, Tourdeck saves the route, stops, distance and driving time of your trips on your phone, so you can look at them later. We never receive them. You can delete any past trip in the app.
- **Phone calls (`READ_PHONE_STATE`, `ANSWER_PHONE_CALLS`, `READ_CALL_LOG` in GitHub builds only, `READ_CONTACTS`, `CALL_PHONE`):**
  - **Purpose:** to show on the dashboard that a call comes in or is on, to answer, reject or end it when you tap the button, and to call a contact or number you choose. Each is asked for only on the Phone page.
  - **Who is calling:** Android 9 and newer give the number of a caller only together with the call log permission. Tourdeck uses it for the call that is ringing and **never reads your call history**. The name comes from your contacts.
  - **No Storage:** names and numbers are kept in memory during the call only. They are never saved, logged or sent anywhere. Tourdeck does not listen to or record calls.
- **Foreground Service (`FOREGROUND_SERVICE_CONNECTED_DEVICE`, `FOREGROUND_SERVICE_MEDIA_PLAYBACK`, `FOREGROUND_SERVICE_MICROPHONE`):**
  - Required by Android to maintain the active projection session, audio playback, and temporary microphone capture in the background while in use.
- **USB / Bluetooth / Wi-Fi (`BLUETOOTH_CONNECT`, `NEARBY_WIFI_DEVICES`, `CHANGE_NETWORK_STATE`):**
  - Used strictly to discover, pair, and maintain the local hardware connection (USB-OTG, Wi-Fi Direct, or Hotspot) between the head unit and your phone.
  - **Bluetooth on the dashboard:** shows the names of connected devices, only after you allow it. The names are not stored, not logged and not sent anywhere. The dashboard does not search for devices, and does not use Bluetooth to find out where you are.

---

## 4. Third-Party Services and Tracking

- **No Analytics:** Tourdeck contains no analytics SDKs (no Google Analytics, Firebase, or third-party telemetry).
- **No Advertising:** The application is completely ad-free and contains no advertising libraries.
- **No Data Sharing:** No device information, usage metrics, or user telemetry is ever shared with or sold to third parties.

---

## 5. Data Security and Storage

All application settings, display configurations, and user preferences are stored strictly locally on your device in private application storage (`SharedPreferences`). Trips and the fuel log are stored there too, in a database. The last weather forecast is kept there with its rounded position, and is left out of backups. Tourdeck never sends them to a server. If Android backup is turned on in your phone's settings, Android may include the app's data in your own Google backup. Uninstalling the app removes all stored configuration data immediately.

---

## 6. Changes to This Policy

We may update this Privacy Policy from time to time to reflect improvements or regulatory changes. Any updates will be published with a revised "Last updated" date.

---

## 7. Contact Us

If you have questions, feedback, or concerns regarding this Privacy Policy or the data practices of **Tourdeck**, please contact:

- **Developer:** Mohan
- **Project Repository:** https://github.com/mohankumark2007/Tourdeck
