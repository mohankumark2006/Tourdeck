# TOUR DECK: licences of everything inside

Batch 25, 31 December 2026, for the GitHub release build 1.0.0. This is a technical list, **not legal advice**. Licences were read from the libraries' own files and from the projects'
pages on that day.

## Whose code this is

| Part | Holder | Licence |
|---|---|---|
| Dashboard (`os`), trip, odometer, fuel, Self Auto page, design, name and logo | Mohan (code: AGPL-3.0; name and logo are not given away by it) | AGPL-3.0 |
| Android Auto receiver and most of `app` | Michael A. Reid 2011 to 2015; Andre Rinas and the Open Headunit contributors 2025 to 2026; **changed** by TOUR DECK since 29 December 2026 | AGPL-3.0 |
| CarPlay parts of the receiver (`connection/carplaynative`), ported by Open Headunit | LIVI, xcertplay, DiPlay: GPL-3.0. coorlay, followed in `carplay_usbfs.c`: GPL-3.0. CarLink: AGPL-3.0 | GPL-3.0 may be combined with AGPL-3.0 (section 13 of both); those parts stay GPL-3.0 |
| Driver for MS912x USB displays and network output (`secondscreen`), ported or adapted by Open Headunit | moriceh/open-headunit | AGPL-3.0 |
| Some dashboard icons (`os/src/main/res/drawable`), partly changed | Google, Material icons | Apache-2.0 |
| `utils/TwilightCalculator.java` | The Android Open Source Project | Apache-2.0 |
| `utils/SystemProperties.java` | Jared Rummler, from Stack Overflow | Apache-2.0 in the file, CC BY-SA 3.0 as published there |

**TOUR DECK as a whole is a changed version of Open Headunit under AGPL-3.0. Nobody can claim it as theirs alone**, and the notices of the others have to stay.

## Native libraries checked in as files

| Library | Version | Licence | In the app | Changed | Duty |
|---|---|---|---|---|---|
| FFmpeg (`libavcodec`, `libavutil`, `libswscale`) | 9.0.2 | LGPL-2.1 or later | yes, separate `.so` files | no; only the H.264 and HEVC decoders built. Recipe and checksum: `app/src/main/cpp/ffmpeg/README.md` | licence text, notice, source, the user can replace the file |
| libusb | 1.0.27 (read from the file) | LGPL-2.1 or later | yes, a separate `.so` file | not known: Open Headunit gives no recipe. `libusb.h` beside it is a header of their own | the same. **The exact source of this file is not documented** |

The app is open source, so anyone can put in another version of these files and build again. That is what the LGPL asks for.

## Services, not inside the app

| Service | Terms | Attribution | Commercial use |
|---|---|---|---|
| OpenFreeMap (map tiles) | MIT for the project, no limit on use | OpenStreetMap and OpenMapTiles are named on the map | allowed; no guarantee |
| Dark Matter (map style, loaded from OpenFreeMap, colours changed by TOUR DECK) | design CC BY 4.0, derived from CartoDB Basemaps, CC BY 3.0 | MapTiler.com, OpenMapTiles contributors, CartoDB Inc., Stamen and Paul Norman are named in About | allowed with the names |
| OpenStreetMap (data) | ODbL 1.0 | named on the map, results, About | allowed with the name |
| Photon by komoot (search) | public server, "please be fair"; the program is Apache-2.0 | named in About | for light use; own server for many users |
| OSRM demo server (routes) | light use, no guarantee; must not be sold; the program is BSD-2-Clause | "Route: OSRM" on the map | **not suitable for a public or paid release** |
| MET Norway (weather) | CC BY 4.0 for the data, terms of service for the server | named with a link | allowed; the publisher must accept the terms and give a contact address |

Details: [TOUR_DECK_MAP_PROVIDER_AND_LICENSES.md](TOUR_DECK_MAP_PROVIDER_AND_LICENSES.md), [TOUR_DECK_WEATHER.md](TOUR_DECK_WEATHER.md)

## What each licence asks for, and where it is done

| Licence | Asks for | Done |
|---|---|---|
| AGPL-3.0, GPL-3.0 | the full source of exactly the version given out, the licence text, all notices, a note that it was changed and when, no extra limits for the receiver | `LICENSE`, `NOTICE.txt`, both in the app; source on GitHub. **With every APK given out, the commit it was built from must be public.** The build is marked with its commit |
| AGPL-3.0, section 13 (use over a network) | the source for people who use a changed version over a network | TOUR DECK is no server that others use, so this probably does not apply. Review |
| LGPL-2.1 | see above | `licenses/third-party/LGPL-2.1.txt`, in the app |
| Apache-2.0 | licence text, notices kept | in the app |
| MIT, BSD | copyright line and text | in the app |
| Android SDK License (Google Play services) | Google's terms; notices of its parts | notices in the app; see the first point below |

New in batch 25: the notices for xcertplay, DiPlay, CarLink, FFmpeg, libusb, Bouncy Castle and all other libraries were missing in the app. They are in `NOTICE.txt` now, and all texts open
on the About page under "Licence texts".

## For a lawyer, before any public or paid release

1. **Google Play services Nearby Connections together with AGPL and GPL code.** It is not free software. The GPL normally wants everything linked into the app under a compatible licence, and
   only the holders of the inherited code could allow an exception. It serves one inherited way of connecting that TOUR DECK's pages do not offer. Taking it out would end the question.
2. **The Android Auto certificate and private key** in `app/src/main/res/raw`. They came with Open Headunit and were made by Google for its own reference unit. Without them Android Auto does not connect.
   Whether they may be given out is not settled. Android Auto on a phone screen is not a product licensed by Google.
3. **Patents on H.264 and HEVC.** The LGPL gives none. FFmpeg's decoders are in the app; Android's own decoder is normally used.
4. **Names.** "Android Auto", "Google" and "CarPlay" belong to others. Do not use them as if TOUR DECK were theirs or approved by them.
5. **Selling.** The AGPL allows it, but every buyer gets the source and may pass it on for free.
6. **App stores.** Whether their terms go together with the GPL and AGPL is disputed.
7. `SystemProperties.java`: which of its two licences counts.
8. The source of the bundled libusb file.

## Security of the libraries

Every library below was looked up in the public OSV database on 31 December 2026. **Only Bouncy Castle 1.79 has entries, six of them:** CVE-2025-14813, CVE-2026-8763, CVE-2026-0636, CVE-2026-12860,
CVE-2026-5598, CVE-2026-13506. They concern GOST encryption, certificate name rules, LDAP, RSA signatures, a timing leak and nested ASN.1 data. The app uses none of these directly: only SHA-512, HKDF, ChaCha20-Poly1305,
X25519 and Ed25519, in the CarPlay code that TOUR DECK's pages do not open. All six are mended in 1.85. **Recommended for the next version**, with a full run of the receiver's tests.
FFmpeg and libusb are not covered by this look-up.

## All libraries in the release build

166 entries, direct and through others, none changed. "In the app" means before the build drops unused code.

| Library | Version | Licence | Why it is there | In the app |
|---|---|---|---|---|
| `androidx.activity:activity-compose` | 1.11.0 | Apache-2.0 | direct | yes |
| `androidx.activity:activity-ktx` | 1.11.0 | Apache-2.0 | direct | yes |
| `androidx.activity:activity` | 1.11.0 | Apache-2.0 | through another | yes |
| `androidx.annotation:annotation-experimental` | 1.4.1 | Apache-2.0 | through another | yes |
| `androidx.annotation:annotation-jvm` | 1.9.1 | Apache-2.0 | through another | yes |
| `androidx.annotation:annotation` | 1.9.1 | Apache-2.0 | through another | no, only a list of versions |
| `androidx.appcompat:appcompat-resources` | 1.6.1 | Apache-2.0 | through another | no, only a list of versions |
| `androidx.appcompat:appcompat` | 1.6.1 | Apache-2.0 | direct | yes |
| `androidx.arch.core:core-common` | 2.2.0 | Apache-2.0 | through another | yes |
| `androidx.arch.core:core-runtime` | 2.2.0 | Apache-2.0 | through another | yes |
| `androidx.autofill:autofill` | 1.0.0 | Apache-2.0 | through another | yes |
| `androidx.cardview:cardview` | 1.0.0 | Apache-2.0 | through another | yes |
| `androidx.collection:collection-jvm` | 1.5.0 | Apache-2.0 | through another | yes |
| `androidx.collection:collection-ktx` | 1.5.0 | Apache-2.0 | through another | yes |
| `androidx.collection:collection` | 1.5.0 | Apache-2.0 | through another | no, only a list of versions |
| `androidx.compose.animation:animation-android` | 1.10.0 | Apache-2.0 | through another | yes |
| `androidx.compose.animation:animation-core-android` | 1.10.0 | Apache-2.0 | through another | yes |
| `androidx.compose.animation:animation-core` | 1.10.0 | Apache-2.0 | through another | no, only a list of versions |
| `androidx.compose.animation:animation` | 1.10.0 | Apache-2.0 | through another | no, only a list of versions |
| `androidx.compose.foundation:foundation-android` | 1.10.0 | Apache-2.0 | through another | yes |
| `androidx.compose.foundation:foundation-layout-android` | 1.10.0 | Apache-2.0 | through another | yes |
| `androidx.compose.foundation:foundation-layout` | 1.10.0 | Apache-2.0 | through another | no, only a list of versions |
| `androidx.compose.foundation:foundation` | 1.10.0 | Apache-2.0 | through another | no, only a list of versions |
| `androidx.compose.material3:material3-android` | 1.4.0 | Apache-2.0 | through another | yes |
| `androidx.compose.material3:material3` | 1.4.0 | Apache-2.0 | direct | no, only a list of versions |
| `androidx.compose.material:material-ripple-android` | 1.10.0 | Apache-2.0 | through another | yes |
| `androidx.compose.material:material-ripple` | 1.10.0 | Apache-2.0 | through another | no, only a list of versions |
| `androidx.compose.runtime:runtime-android` | 1.10.0 | Apache-2.0 | through another | yes |
| `androidx.compose.runtime:runtime-annotation-android` | 1.10.0 | Apache-2.0 | through another | yes |
| `androidx.compose.runtime:runtime-annotation` | 1.10.0 | Apache-2.0 | through another | no, only a list of versions |
| `androidx.compose.runtime:runtime-retain-android` | 1.10.0 | Apache-2.0 | through another | yes |
| `androidx.compose.runtime:runtime-retain` | 1.10.0 | Apache-2.0 | through another | no, only a list of versions |
| `androidx.compose.runtime:runtime-saveable-android` | 1.10.0 | Apache-2.0 | through another | yes |
| `androidx.compose.runtime:runtime-saveable` | 1.10.0 | Apache-2.0 | through another | no, only a list of versions |
| `androidx.compose.runtime:runtime` | 1.10.0 | Apache-2.0 | through another | no, only a list of versions |
| `androidx.compose.ui:ui-android` | 1.10.0 | Apache-2.0 | through another | yes |
| `androidx.compose.ui:ui-geometry-android` | 1.10.0 | Apache-2.0 | through another | yes |
| `androidx.compose.ui:ui-geometry` | 1.10.0 | Apache-2.0 | through another | no, only a list of versions |
| `androidx.compose.ui:ui-graphics-android` | 1.10.0 | Apache-2.0 | through another | yes |
| `androidx.compose.ui:ui-graphics` | 1.10.0 | Apache-2.0 | through another | no, only a list of versions |
| `androidx.compose.ui:ui-text-android` | 1.10.0 | Apache-2.0 | through another | yes |
| `androidx.compose.ui:ui-text` | 1.10.0 | Apache-2.0 | through another | no, only a list of versions |
| `androidx.compose.ui:ui-unit-android` | 1.10.0 | Apache-2.0 | through another | yes |
| `androidx.compose.ui:ui-unit` | 1.10.0 | Apache-2.0 | through another | no, only a list of versions |
| `androidx.compose.ui:ui-util-android` | 1.10.0 | Apache-2.0 | through another | yes |
| `androidx.compose.ui:ui-util` | 1.10.0 | Apache-2.0 | through another | no, only a list of versions |
| `androidx.compose.ui:ui` | 1.10.0 | Apache-2.0 | through another | no, only a list of versions |
| `androidx.compose:compose-bom` | 2025.12.00 | Apache-2.0 | direct | no, only a list of versions |
| `androidx.concurrent:concurrent-futures` | 1.1.0 | Apache-2.0 | through another | yes |
| `androidx.constraintlayout:constraintlayout-solver` | 2.0.1 | Apache-2.0 | through another | yes |
| `androidx.constraintlayout:constraintlayout` | 2.0.1 | Apache-2.0 | through another | yes |
| `androidx.coordinatorlayout:coordinatorlayout` | 1.1.0 | Apache-2.0 | through another | yes |
| `androidx.core:core-ktx` | 1.16.0 | Apache-2.0 | direct | yes |
| `androidx.core:core-viewtree` | 1.0.0 | Apache-2.0 | through another | yes |
| `androidx.core:core` | 1.16.0 | Apache-2.0 | through another | yes |
| `androidx.cursoradapter:cursoradapter` | 1.0.0 | Apache-2.0 | through another | yes |
| `androidx.customview:customview-poolingcontainer` | 1.0.0 | Apache-2.0 | through another | yes |
| `androidx.customview:customview` | 1.1.0 | Apache-2.0 | through another | yes |
| `androidx.documentfile:documentfile` | 1.0.0 | Apache-2.0 | through another | yes |
| `androidx.drawerlayout:drawerlayout` | 1.1.1 | Apache-2.0 | through another | yes |
| `androidx.dynamicanimation:dynamicanimation` | 1.0.0 | Apache-2.0 | through another | yes |
| `androidx.emoji2:emoji2-views-helper` | 1.4.0 | Apache-2.0 | through another | yes |
| `androidx.emoji2:emoji2` | 1.4.0 | Apache-2.0 | through another | yes |
| `androidx.exifinterface:exifinterface` | 1.3.6 | Apache-2.0 | through another | yes |
| `androidx.fragment:fragment-ktx` | 1.8.9 | Apache-2.0 | direct | yes |
| `androidx.fragment:fragment` | 1.8.9 | Apache-2.0 | through another | yes |
| `androidx.graphics:graphics-path` | 1.0.1 | Apache-2.0 | through another | yes |
| `androidx.interpolator:interpolator` | 1.0.0 | Apache-2.0 | through another | yes |
| `androidx.legacy:legacy-support-core-utils` | 1.0.0 | Apache-2.0 | through another | yes |
| `androidx.lifecycle:lifecycle-common-java8` | 2.9.4 | Apache-2.0 | through another | yes |
| `androidx.lifecycle:lifecycle-common-jvm` | 2.9.4 | Apache-2.0 | through another | yes |
| `androidx.lifecycle:lifecycle-common` | 2.9.4 | Apache-2.0 | through another | no, only a list of versions |
| `androidx.lifecycle:lifecycle-extensions` | 2.2.0 | Apache-2.0 | direct | yes |
| `androidx.lifecycle:lifecycle-livedata-core-ktx` | 2.9.4 | Apache-2.0 | through another | yes |
| `androidx.lifecycle:lifecycle-livedata-core` | 2.9.4 | Apache-2.0 | through another | yes |
| `androidx.lifecycle:lifecycle-livedata` | 2.9.4 | Apache-2.0 | through another | yes |
| `androidx.lifecycle:lifecycle-process` | 2.9.4 | Apache-2.0 | through another | yes |
| `androidx.lifecycle:lifecycle-runtime-android` | 2.9.4 | Apache-2.0 | through another | yes |
| `androidx.lifecycle:lifecycle-runtime-compose-android` | 2.9.4 | Apache-2.0 | through another | yes |
| `androidx.lifecycle:lifecycle-runtime-compose` | 2.9.4 | Apache-2.0 | through another | no, only a list of versions |
| `androidx.lifecycle:lifecycle-runtime-ktx-android` | 2.9.4 | Apache-2.0 | through another | yes |
| `androidx.lifecycle:lifecycle-runtime-ktx` | 2.9.4 | Apache-2.0 | through another | no, only a list of versions |
| `androidx.lifecycle:lifecycle-runtime` | 2.9.4 | Apache-2.0 | through another | yes |
| `androidx.lifecycle:lifecycle-service` | 2.9.4 | Apache-2.0 | through another | yes |
| `androidx.lifecycle:lifecycle-viewmodel-android` | 2.9.4 | Apache-2.0 | through another | yes |
| `androidx.lifecycle:lifecycle-viewmodel-ktx` | 2.9.4 | Apache-2.0 | direct | yes |
| `androidx.lifecycle:lifecycle-viewmodel-savedstate-android` | 2.9.4 | Apache-2.0 | through another | yes |
| `androidx.lifecycle:lifecycle-viewmodel-savedstate` | 2.9.4 | Apache-2.0 | through another | no, only a list of versions |
| `androidx.lifecycle:lifecycle-viewmodel` | 2.9.4 | Apache-2.0 | through another | yes |
| `androidx.loader:loader` | 1.0.0 | Apache-2.0 | through another | yes |
| `androidx.localbroadcastmanager:localbroadcastmanager` | 1.0.0 | Apache-2.0 | through another | yes |
| `androidx.media:media` | 1.6.0 | Apache-2.0 | direct | yes |
| `androidx.multidex:multidex` | 2.0.1 | Apache-2.0 | direct | yes |
| `androidx.navigation:navigation-common-ktx` | 2.3.5 | Apache-2.0 | through another | yes |
| `androidx.navigation:navigation-common` | 2.3.5 | Apache-2.0 | through another | yes |
| `androidx.navigation:navigation-fragment-ktx` | 2.3.5 | Apache-2.0 | direct | yes |
| `androidx.navigation:navigation-fragment` | 2.3.5 | Apache-2.0 | through another | yes |
| `androidx.navigation:navigation-runtime-ktx` | 2.3.5 | Apache-2.0 | through another | yes |
| `androidx.navigation:navigation-runtime` | 2.3.5 | Apache-2.0 | through another | yes |
| `androidx.navigation:navigation-ui-ktx` | 2.3.5 | Apache-2.0 | direct | yes |
| `androidx.navigation:navigation-ui` | 2.3.5 | Apache-2.0 | through another | yes |
| `androidx.print:print` | 1.0.0 | Apache-2.0 | through another | yes |
| `androidx.profileinstaller:profileinstaller` | 1.4.0 | Apache-2.0 | through another | yes |
| `androidx.recyclerview:recyclerview` | 1.3.2 | Apache-2.0 | direct | yes |
| `androidx.resourceinspection:resourceinspection-annotation` | 1.0.1 | Apache-2.0 | through another | yes |
| `androidx.savedstate:savedstate-android` | 1.3.2 | Apache-2.0 | through another | yes |
| `androidx.savedstate:savedstate-compose-android` | 1.3.2 | Apache-2.0 | through another | yes |
| `androidx.savedstate:savedstate-compose` | 1.3.2 | Apache-2.0 | through another | no, only a list of versions |
| `androidx.savedstate:savedstate-ktx` | 1.3.2 | Apache-2.0 | through another | yes |
| `androidx.savedstate:savedstate` | 1.3.2 | Apache-2.0 | through another | no, only a list of versions |
| `androidx.startup:startup-runtime` | 1.1.1 | Apache-2.0 | direct | yes |
| `androidx.tracing:tracing` | 1.2.0 | Apache-2.0 | through another | yes |
| `androidx.transition:transition` | 1.6.0 | Apache-2.0 | through another | yes |
| `androidx.vectordrawable:vectordrawable-animated` | 1.1.0 | Apache-2.0 | through another | yes |
| `androidx.vectordrawable:vectordrawable` | 1.1.0 | Apache-2.0 | through another | yes |
| `androidx.versionedparcelable:versionedparcelable` | 1.1.1 | Apache-2.0 | through another | yes |
| `androidx.viewpager2:viewpager2` | 1.1.0-beta02 | Apache-2.0 | through another | yes |
| `androidx.viewpager:viewpager` | 1.0.0 | Apache-2.0 | through another | yes |
| `androidx.window:window-core-android` | 1.5.0 | Apache-2.0 | through another | yes |
| `androidx.window:window-core` | 1.5.0 | Apache-2.0 | through another | no, only a list of versions |
| `androidx.window:window` | 1.5.0 | Apache-2.0 | through another | yes |
| `com.github.bumptech.glide:annotations` | 4.16.0 | BSD, MIT, Apache-2.0 | through another | yes |
| `com.github.bumptech.glide:disklrucache` | 4.16.0 | BSD, MIT, Apache-2.0 | through another | yes |
| `com.github.bumptech.glide:gifdecoder` | 4.16.0 | BSD, MIT, Apache-2.0 | through another | yes |
| `com.github.bumptech.glide:glide` | 4.16.0 | BSD, MIT, Apache-2.0 | direct | yes |
| `com.github.topjohnwu.libsu:core` | 6.0.0 | Apache-2.0 | direct | yes |
| `com.google.android.gms:play-services-base` | 18.5.0 | **Android SDK License**, not free software | through another | yes |
| `com.google.android.gms:play-services-basement` | 18.4.0 | **Android SDK License**, not free software | through another | yes |
| `com.google.android.gms:play-services-nearby` | 19.3.0 | **Android SDK License**, not free software | direct | yes |
| `com.google.android.gms:play-services-tasks` | 18.2.0 | **Android SDK License**, not free software | through another | yes |
| `com.google.android.material:material` | 1.10.0 | Apache-2.0 | direct | yes |
| `com.google.code.gson:gson` | 2.10.1 | Apache-2.0 | through another | yes |
| `com.google.errorprone:error_prone_annotations` | 2.15.0 | Apache-2.0 | through another | yes |
| `com.google.guava:listenablefuture` | 1.0 | Apache-2.0 | through another | yes |
| `com.google.protobuf:protobuf-java` | 3.25.5 | BSD-3-Clause | direct | yes |
| `com.google.zxing:core` | 3.5.3 | Apache-2.0 | direct | yes |
| `com.jakewharton.android.repackaged:dalvik-dx` | 9.0.0_r3 | Apache-2.0 | through another | yes |
| `com.jakewharton.timber:timber` | 5.0.1 | Apache-2.0 | through another | yes |
| `com.linkedin.dexmaker:dexmaker` | 2.28.3 | Apache-2.0 | direct | yes |
| `com.squareup.okhttp3:okhttp` | 4.12.0 | Apache-2.0 | through another | yes |
| `com.squareup.okio:okio-jvm` | 3.6.0 | Apache-2.0 | through another | yes |
| `com.squareup.okio:okio` | 3.6.0 | Apache-2.0 | through another | no, only a list of versions |
| `dev.rikka.shizuku:aidl` | 13.1.5 | MIT | through another | yes |
| `dev.rikka.shizuku:api` | 13.1.5 | MIT | direct | yes |
| `dev.rikka.shizuku:provider` | 13.1.5 | MIT | direct | yes |
| `dev.rikka.shizuku:shared` | 13.1.5 | MIT | through another | yes |
| `org.bouncycastle:bcprov-jdk18on` | 1.79 | MIT | direct | yes |
| `org.conscrypt:conscrypt-android` | 2.5.3 | Apache-2.0 | direct | yes |
| `org.jetbrains.kotlin:kotlin-bom` | 1.8.22 | Apache-2.0 | through another | no, only a list of versions |
| `org.jetbrains.kotlin:kotlin-stdlib-common` | 2.4.20 | Apache-2.0 | through another | no, only a list of versions |
| `org.jetbrains.kotlin:kotlin-stdlib-jdk7` | 1.9.10 | Apache-2.0 | through another | yes |
| `org.jetbrains.kotlin:kotlin-stdlib-jdk8` | 1.9.10 | Apache-2.0 | through another | yes |
| `org.jetbrains.kotlin:kotlin-stdlib` | 2.4.20 | Apache-2.0 | through another | yes |
| `org.jetbrains.kotlinx:kotlinx-coroutines-android` | 1.10.2 | Apache-2.0 | through another | yes |
| `org.jetbrains.kotlinx:kotlinx-coroutines-bom` | 1.10.2 | Apache-2.0 | through another | no, only a list of versions |
| `org.jetbrains.kotlinx:kotlinx-coroutines-core-jvm` | 1.10.2 | Apache-2.0 | through another | yes |
| `org.jetbrains.kotlinx:kotlinx-coroutines-core` | 1.10.2 | Apache-2.0 | through another | no, only a list of versions |
| `org.jetbrains.kotlinx:kotlinx-serialization-bom` | 1.7.3 | Apache-2.0 | through another | no, only a list of versions |
| `org.jetbrains.kotlinx:kotlinx-serialization-core-jvm` | 1.7.3 | Apache-2.0 | through another | yes |
| `org.jetbrains.kotlinx:kotlinx-serialization-core` | 1.7.3 | Apache-2.0 | through another | no, only a list of versions |
| `org.jetbrains:annotations` | 23.0.0 | Apache-2.0 | through another | yes |
| `org.jspecify:jspecify` | 1.0.0 | Apache-2.0 | through another | yes |
| `org.maplibre.gl:android-sdk-geojson` | 6.0.1 | Apache-2.0 | through another | yes |
| `org.maplibre.gl:android-sdk-turf` | 6.0.1 | Apache-2.0 | through another | yes |
| `org.maplibre.gl:android-sdk-vulkan-opengl` | 13.8.1 | BSD-2-Clause | direct | yes |
| `org.maplibre.gl:maplibre-android-gestures` | 0.0.4 | BSD-2-Clause | through another | yes |

Used only while building or testing, not in the app: Android Gradle plugin, Kotlin compiler, R8, JUnit (EPL-1.0), Mockito (MIT), Robolectric (MIT). `desugar_jdk_libs` (GPL-2.0 with Classpath Exception) can put small helper classes into the app.
