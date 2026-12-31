# TOUR DECK: making a release

## Where it stands (batch 25, 31 December 2026)

- Version 1.0.0, code 1, `app.tourdeck.auto`. A **release candidate**, not published anywhere.
- **There is no permanent release key.** None was found on this Mac or in the history of the repository. Until there is one, release builds get this Mac's Android
  **debug key** (SHA-256 `1ede016d…cb3d`). That is good for tests and not for giving the app to others: every Mac makes such a key by itself and its password is public.
- The key is the identity of the app. **Only its owner makes it and sets the password.** Nobody else needs either.

## Making the key, once

In Terminal. It asks for a password twice; at least 12 characters, kept in a password manager.

```
mkdir -p ~/TOUR-DECK-KEY && chmod 700 ~/TOUR-DECK-KEY
/opt/homebrew/opt/openjdk@21/bin/keytool -genkeypair -storetype PKCS12 -keystore ~/TOUR-DECK-KEY/tourdeck-release-key.p12 -alias tourdeck -keyalg RSA -keysize 4096 -validity 10950 -dname "CN=TOUR DECK"
```

- **Whoever loses the file or the password can never update the app again** for those who have it installed. Android has no way back.
- Two copies in two places that are not this Mac, for example an encrypted USB stick and a password manager that takes files. The password separately from the file.
- Never in Git, in a chat, in an e-mail or in a cloud folder without encryption. `.gitignore` refuses `*.jks`, `*.p12`, `*.pfx`, `*.keystore`, `key.properties`, `secrets.properties`.
- Write down the SHA-256 of the certificate here once it exists. It is public. Future releases must show the same one.

## Signing

The app that was tested can be signed as it is, nothing is built again. It asks for the password.

```
JAVA_HOME=/opt/homebrew/opt/openjdk@21 ~/Library/Android/sdk/build-tools/36.0.0/apksigner sign --ks ~/TOUR-DECK-KEY/tourdeck-release-key.p12 --ks-key-alias tourdeck --out TOUR-DECK-1.0.0.apk TOUR-DECK-B25-release-candidate.apk
```

Or a fresh build with it: `TOURDECK_KEYSTORE_FILE=~/TOUR-DECK-KEY/tourdeck-release-key.p12 tools/build_release.sh`. It asks for the password and refuses to go on without a release key.

Check: `apksigner verify --print-certs FILE`. The SHA-256 must be the one of the new key, not `1ede016d…`.

**Changing from the debug key to the release key:** Android refuses it as an update. The test version has to be removed first, and its trips, odometer and settings go with it.

## Steps of a release

1. All tests and lint as in [TOUR_DECK_TESTING.md](TOUR_DECK_TESTING.md). No failure that is not in the list of the 14 known ones.
2. `versionCode` one higher, `versionName`, `CHANGELOG.md`, [TOUR_DECK_RELEASE_NOTES.md](TOUR_DECK_RELEASE_NOTES.md).
3. Commit, then build. The build carries the commit; "-dirty" in it means that something was not committed.
4. Check id, version, `minSdk`, `targetSdk`, permissions, signature. Install over the version before and start it. Write the SHA-256 of the file.
5. **Make exactly that commit public**, before or together with the APK. The AGPL asks for it.
6. Only then give out the file.

## Before anything is published

| Open | Who |
|---|---|
| Release key made and backed up twice | owner |
| Own or paid route server in place of the OSRM demonstration server | owner decides, costs money |
| MET Norway's terms read and accepted, `tourdeck.contact` set | owner |
| The points for a lawyer in [TOUR_DECK_LICENCES.md](TOUR_DECK_LICENCES.md) | owner |
| A ride on the road, a real headset, a real call | owner |
| More phones than one, above all Android 8 to 12 and 14 or newer | owner |
| For Google Play: data safety form, reasons for location, call and notification access, the `playstore` edition tested | owner and team |
