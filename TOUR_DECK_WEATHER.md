# TOUR DECK: weather

Since batch 11. Terms read on 30 December 2026 on the providers' own pages. Check them again before a public release.

## Which service, and why

| Service | Key | Commercial use without paying | Rain chance for India | Verdict |
|---|---|---|---|---|
| **MET Norway**, Locationforecast 2.0 | none | **yes**, also in paid apps and with advertising (FAQ, CC BY 4.0) | no, only the amount | **chosen** |
| Open-Meteo, free service | none | **no**: "only for non-commercial purposes" | yes | excluded; the paid plan would do |
| WeatherAPI.com, free plan | needed, with an account | yes, 100,000 questions a month; one key for one app | yes | possible later, needs approval |
| OpenWeather, free plan | needed, with an account | yes, with credit | yes in some products | possible later, needs approval |

A key inside a public app can be read by anybody, so a service with a key would also need a small server of our own.

**The price of this choice: MET Norway gives the chance of rain only for northern Europe.** In India the app shows the amount of
rain for each hour and says "Not supplied here" for the chance. It never works one out from the other.

### Rules of MET Norway and how they are kept

| Rule | In the app |
|---|---|
| Credit, link to the licence | "MET Norway, CC BY 4.0" on the weather page; links in About |
| No name or logo that looks like theirs or "Yr" | own icons and words |
| Say who you are in every question, with a way to reach you | `TourDeck (Android)` and, **once set**, `tourdeck.contact`. See below |
| Not before the `Expires` time; `If-Modified-Since` after it | both |
| Keep answers | allowed and wanted; one file |
| At most 4 decimals of a position | 2 decimals |
| No questions while the app is not in use, none for a few metres | only with the dashboard on screen, only after 10 km |
| Not everybody at the same minute | up to 5 minutes at random |
| Stop on 429 | pause of 30 minutes or what the service asks for, also after a restart |
| Under 20 questions a second for all users of the app together | far below for a small number of users; for many, they want a server of ours in between, or an agreement |
| No guarantee of delivery | the app has words for every failure |
| **A person has to read and accept the terms** | https://api.met.no/doc/TermsOfService, before publishing the app |

**Open before a release:** put a public page or address that is not personal into `local.properties`:

```
tourdeck.contact=https://example.org/tourdeck
```

Without it the service answers today, but may block the app without a warning. It is not set in the repository, because it
goes out with every question.

## What is shown

| | Source | |
|---|---|---|
| Temperature, feels like, condition, icon, humidity, wind and direction | MET Norway | each one only if supplied |
| Rain this hour, in mm | MET Norway | **forecast**, not a measurement |
| Chance of rain | MET Norway | only where supplied, otherwise the app says so |
| Next 48 hours: hourly, farther ahead in steps of 6 hours | MET Norway | no longer forecast is shown |
| Town | Photon, OpenStreetMap | its data lacks a few towns, even Chennai: then the taluk or state. "Near you" where there is nothing |

No free service without a key measures the weather at the rider's place; everything is a forecast for the running hour, on
squares of about 9 km. The page says "Forecast, not measured here".

**Rain warning:** the first of the next six hours with at least 0.2 mm or thunder. From 7.6 mm an hour it is called heavy. It speaks
of the forecast only, never of the road, and changes no route. There are no gusts, because the service has none for India.

## How it is built

```
 MetNorway : WeatherProvider     asks and reads one service, knows its format
   Http                          one question to a server, shared with map search and routes
 WeatherFile : WeatherStore      the last answer, in our own format
 Nearby                          a place that is good enough, without turning on GPS
 WeatherRepository               when to ask, what to keep, what may be shown. No Android in it
 WeatherHub : WeatherSource      runs it while the dashboard is on screen
 WeatherCard, WeatherScreen      read WeatherSource and nothing else
```

Another service is one new `WeatherProvider` and one changed line in `WeatherHub`.

### The place

From the dashboard's own GPS (`Drive`), if it knew one in the last 30 minutes. Otherwise what Android remembers. If there is
nothing, Android is asked once, at most every 5 minutes, for a rough place **from the network**, and
the screen does not wait for it. The weather never asks for GPS.
Approximate permission is enough. The weather asks for no permission by itself; its page has a button for it.

### When it asks

| Rule | Value | Why |
|---|---|---|
| Refresh | 30 min, or 60 if the rider chose that in Settings; longer if `Expires` says so (at most 60), plus 0–5 min | MET Norway's answers were valid for 4 to 30 minutes when checked, but the model behind them is new only a few times a day |
| After moving | 10 km, not more often than every 10 min | the forecast's squares are 9 km |
| After a failure | 1, 2, 5, 15, then every 30 min; at once when the internet returns | |
| By hand | "Try again", when the forecast is not live | the service forbids questions it would answer the same |
| Live | the service confirmed it in the last 70 min and nothing stands in the way | |
| Cached | the last answer, up to 6 hours old and up to 30 km away, with its time | after that it is not shown |

One answer is about 5 KB on the way and 64 KB unpacked, so an hour is roughly 10 to 30 KB. Two questions never run at the same time.

### What the screen says when there is no weather

Loading, location not allowed, location off, waiting for location, no internet, too slow, service unavailable, service busy, no usable
answer. If there is still a kept forecast, that is shown as "Cached" with its time and the reason on the page.

## Privacy

MET Norway gets the position rounded to two decimals (about 1 km) and, like every server, the IP address of the phone. It keeps both
in its records in Norway. Photon gets the same rounded position. No place is written into the log. The kept forecast is not in backups.

## Tested

Automatic tests use made-up answers and never the internet: `MetNorwayTest`, `WeatherRepositoryTest`, `WeatherScreensTest`,
`NearbyTest`. What was seen with the real service is in `TOUR_DECK_PROGRESS.md`.
