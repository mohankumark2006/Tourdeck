# TOUR DECK: map providers, costs and licences

Checked on 29 December 2026 on the providers' own pages. Terms can change; check again before a public release.

## Who does what

| Part | Provider | Key | Cost | Used in |
|---|---|---|---|---|
| Drawing the map | MapLibre Native for Android 13.8.1, vector map drawn on the phone | none | free, BSD 2-Clause | `MapPane.kt` |
| Map data and style | OpenFreeMap, "dark" style recoloured by TOUR DECK | none | free, no limit on views or requests | `MapPane.kt` |
| Place search and addresses (geocoding) | Photon, public server run by komoot | none | free, "please be fair", heavy use is slowed down | `MapServices.search` |
| Routes | OSRM, public demo server `router.project-osrm.org`, car profile | none | free, for light use only | `MapServices.routes` |

No provider was changed in batch 6, and no paid service or key was added. The repository contains no map key.

## What we must do

| Provider | Duty | How TOUR DECK does it |
|---|---|---|
| OpenStreetMap (ODbL) | Name it wherever its data is shown | Line on the map, on the search results, and in About |
| OpenMapTiles | Name it on the map | Line on the full map page |
| OpenFreeMap | Optional, nice to have | Line on the full map page |
| OSRM | Show the data licence and OSRM as the source of the routes; identify the app; no excessive use | "Route: OSRM" on the map while there is a route; User-Agent `TourDeck (Android)` |
| Photon | Fair use | At most one request per pause in typing, answers remembered |
| MapLibre | Keep the licence notice | `NOTICE.txt`, About |

The small map on the dashboard names OpenStreetMap and OSRM. The full list is one tap away on the map page.

## Limits that matter

- **Not ready for many users.** The OSRM server gives no guarantee and access can be withdrawn at any time. Its
  rules now point to FOSSGIS, whose own routing servers allow about 10 requests a minute *for all users of an app
  together*, and at most one a second. That is enough for personal use and testing, not for an app in a store.
- **Never sell access.** The OSRM rules forbid putting the demo server behind a payment.
- FOSSGIS also asks for a link to "fix the map" (https://www.openstreetmap.org/fixthemap). TOUR DECK has no such link on
  the map yet, because a web link on a riding screen is a distraction. Decide this before a public release.
- **Before a public release** choose one: run our own OSRM and Photon servers, or pay a provider. Both cost money and need
  approval first. Only `MapServices.kt` would change.

## Internet and privacy

- Map, search and routes need internet. The map library keeps what it has shown in its cache, so known areas can still
  appear without it. There is no offline download. OpenFreeMap would allow one (at most 3,000 tiles and 50 MB each).
- Sent to Photon: the typed words, and the position rounded to about 1 km.
- Sent to OSRM: the exact start and destination. A route is not possible without them.
- Sent to OpenFreeMap: which map tiles are needed, so roughly the area shown.
- Nothing is sent to TOUR DECK. We have no server.

## Looked at, not used: motorcycle routes

FOSSGIS runs a free Valhalla server (`valhalla1.openstreetmap.de`) that has a real motorcycle profile and alternatives. Two
requests on 29 December 2026 worked: Bengaluru to Mysore Palace gave 164 km by motorcycle and 159 km by car, 330 and 250 minutes.
OSRM gives about 2 hours for the same trip, over the expressway. The motorcycle time looks long and would need checking on real trips.
Same limits as above: about 10 requests a minute for all users together. It would be a second provider, so it needs a decision.
