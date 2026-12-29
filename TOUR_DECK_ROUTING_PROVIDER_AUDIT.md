# Tour Deck: routing provider audit

Checked on 29 December 2026 against the live servers and their published terms. Batch 7.

## Result

| | OSRM demo server (in use) | Valhalla engine | FOSSGIS Valhalla server (tested in batch 6) |
|---|---|---|---|
| Address | `router.project-osrm.org` | any server of our own | `valhalla1.openstreetmap.de` |
| Motorcycle routes | No, cars only | Yes, marked BETA by its makers | Yes, same engine |
| Licence | Engine BSD 2-clause, data ODbL | MIT, data ODbL | Terms of FOSSGIS e.V. |
| Fit for a product that is sold | No | **Yes** | **No** |
| Decision | Stays, as the car baseline | **Integrated as an option** | **Not built in** |

The engine passed. The free public server did not, so its address is not in the app. Motorcycle routes appear when the
build is given a server that may be used for this.

## Why the free server failed

From the FOSSGIS terms of use (<https://www.fossgis.de/arbeitsgruppen/osm-server/nutzungsbedingungen/>), in our words:

- Commercial use is allowed only where the service is not a substantial part of the product. Navigation is a substantial
  part of Tour Deck.
- At most 10 requests a minute on average, **for all users of an app together**. A few dozen riders would pass that.
- One single server, no promise that it works, and permission can end at any time without a reason.
- They recommend that apps do not hardcode the address.
- They ask for a user agent that names the app, credit to OpenStreetMap, and a link to report map errors.

It also failed once in practice: one of our connections on 29 December timed out before any answer.

## Does the motorcycle profile really work?

Nine trips were asked for as motorcycle and as car. Then every road on two of them was looked up in OpenStreetMap.

| Trip | Motorcycle km closed to motorcycles | Car km closed to motorcycles |
|---|---|---|
| Bengaluru to Mysuru | **0 of 165** | 97.6 of 146 (the expressway) |
| Mumbai to Pune | **0 of 147** | 90.6 of 141 (the expressway) |

"Closed" means tagged `motorcycle=no` in OpenStreetMap. So the profile does separate motorcycle access from car access.

| Trip | Motorcycle | Car (Valhalla) | OSRM (car) |
|---|---|---|---|
| Bengaluru to Mysuru | 165 km, 320 min | 146 km, 231 min | 141 km, 117 min |
| Bengaluru to Coorg | 312 km, 497 min | 261 km, 386 min | 254 km, 202 min |
| Bengaluru to Chikmagalur | 252 km, 373 min | 252 km, 366 min | 236 km, 188 min |
| Bengaluru to Hampi | 341 km, 509 min | 341 km, 503 min | 338 km, 255 min |
| Mumbai to Pune | 147 km, 291 min | 141 km, 195 min | 145 km, 121 min |
| Chennai to Pondicherry | 153 km, 275 min | 153 km, 277 min | 165 km, 143 min |
| Manali to Leh | 422 km, 678 min | 422 km, 678 min | 421 km, 328 min |
| Guwahati to Tawang | 443 km, 858 min | 443 km, 858 min | 427 km, 366 min |
| 8 km inside Bengaluru | 29 min | 29 min | 12 min |

**Times differ by a factor of about two, and neither server was checked against a real ride.** Neither knows traffic.
OSRM's times look too short for Indian roads and Valhalla's look long. This is a judgement, not a measurement.

## The questions of the batch

| Question | Answer |
|---|---|
| Avoids motorcycle-restricted roads? | Yes where OpenStreetMap has the tag. Checked on two trips. |
| Understands access restrictions? | Yes, also hours. 12.7 km near Mysuru are closed to motorcycles from 22:00 to 05:00: asked for 23:30 it gave another route, for 11:00 it did not. |
| Without a time in the question? | It ignores the hours and only says that there are some. The app then asks again for "now". |
| Alternatives? | Up to two more, but not together with a time. |
| Tolls? | Yes or no for the whole route, no prices. OSRM says nothing. |
| Karnataka and India? | All nine trips answered, across six states, Puducherry and Ladakh. The quality is that of OpenStreetMap there. |
| Roundabouts? | Yes, with the number of the exit. |
| Road quality, traffic, safety? | **Not supplied.** The app says nothing about them. |

A road that is closed in reality but not tagged will still be used. No route is called safe or legal.

## Ways to run it, and what they cost

| Way | Cost | Remarks |
|---|---|---|
| Own server | Rent of one computer. Not priced here: the memory needed for India has to be tried first. | India as map data is small enough for one machine (Southern Zone alone: 537 MB to download). Needs updates and care. |
| Stadia Maps, hosted | Free plan forbids commercial use. From 20 USD a month with 1,000,000 credits, then 0.03 USD per 1,000 (price page, 29 December 2026). | Needs an account and a key. Which plan includes motorcycle routing was **not confirmed**. The app would need a small change for the key. |

Nothing was bought and no account was made. Either way needs a decision by the owner.

## Switching it on

One line in `local.properties`, which is not in Git, then a new build:

```
tourdeck.motorcycle.server=https://routes.example.org
```

Only `https` addresses count. Without the line the app offers car routes and says that some roads may be closed to
motorcycles.

## Known risks

- OSRM's demo server has no guarantee either and is meant for light use. It must be replaced before a public release.
- OSRM leads riders onto expressways that are closed to them. The app warns; it cannot see which road it is.
- Valhalla's motorcycle profile is BETA.
- A server learns the start and the destination of a trip. See [PRIVACY.md](PRIVACY.md).
