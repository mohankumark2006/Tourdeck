# TOUR DECK speedometer

The speed on the dial is what the phone's GPS measures. It is never averaged, guessed, raised or simulated. This page says
which readings are believed, how they reach the dial, and what happens when there are none.

## From the satellite to the dial

```
GpsLocationService ── GpsLocation (the only GPS subscription, 1 report a second)
      ├─ Trip            counts distance and time
      └─ TourDeckOs.onFix ─ Drive ─ SpeedFilter ─ Drive.speed (m/s, or null)
                                                     ├─ SpeedUnit ─ dial of the dashboard
                                                     ├─ SpeedUnit ─ panel beside Android Auto
                                                     └─ SpeedUnit ─ speed alert
```

`Drive.speed` is the one speed of the app. Before batch 9 the panel and the alert worked out their own from the raw report, without
any check, and could show something else than the dial. The number of GPS requests and their rate did not change.

The receiver's old home screen (`HomeFragment`) has code for a GPS request of its own. It needs the setting `show-home-speed`, which
is off, and which no TOUR DECK screen can switch on.

## Which readings are believed

Android's speed comes from the Doppler shift of the satellite signals. That is much better than distance over time, and the receiver
already smooths it. Averaging again would only make it late. So a good reading passes unchanged and a bad one is left out.

| Reading | What happens |
|---|---|
| Good | shown at once |
| Negative, not a number, above 396 km/h | left out |
| GPS says it may be more than 3 m/s (11 km/h) off | left out |
| Change harder than 16 m/s² (58 km/h in a second) | held back; believed if the next one agrees within 8 m/s |
| Place more than 30 m off | the place is not used; the speed only if GPS itself states that its error is 3 m/s or less |
| Place leaps farther than anyone can ride | the whole report is left out; believed if the next one agrees |
| No speed in the report | distance over time since the last sure place, if that is more than the GPS error. Else 0, once a ride above 12.6 km/h would have shown |
| Below 2.5 km/h | 0, a parked motorcycle seems to drift |
| Setting off | must be above GPS's own error, at most 5.4 km/h |
| Older than the last one, the same again, or more than 10 s on its way | left out |

## Hand and number

Both are drawn from **one** moving value, so they cannot drift apart. It runs to the measured speed in about half a second, never
past it, and keeps its pace when the next report comes on the way. Then it rests and nothing is drawn. The number is composed again
only when it is another whole number, the hand only draws its own layer.

After "unknown", a change of unit, or a return to the screen, it starts on the right speed instead of gliding through speeds nobody rode.

The screen is late by the receiver's own delay (often around a second) plus this half second. That is normal for GPS.

## When there is no speed

| State | Seen when | Dial |
|---|---|---|
| Not allowed | no location permission | `--` "Location not allowed" |
| Off | location is switched off | `--` "Location is off" |
| Searching | no good report yet | `--` "Searching for GPS" |
| Weak | reports come, but none is good enough for a place | `--` "GPS signal is weak" (or the speed, see above) |
| Live | good reports | the speed |
| Live, but the speed is old | no believable speed for 3.5 s | `--` "Waiting for the speed" |
| Lost | no good report for 5 s | `--` "GPS signal lost" |

**Why 3.5 s:** GPS reports once a second. One or two late or missing reports are common under a bridge and change nothing. With the
third the number goes, because in that time a motorcycle can brake from 100 km/h to a stop. The time counts from when the speed was
measured, not from when it arrived. **Why 5 s for the place:** the map and guidance used it before, and an arrow that is a little old does less
harm than an old speed.

In the background the trip goes on with the same subscription, and nothing is drawn. On return an old speed is not shown.

## km/h and mph

`SpeedUnit` is the only code that turns m/s into a number. Setting: Settings, Dashboard, "Speed in". km/h is the start. It changes at once: dial, panel
beside Android Auto, average speeds, trip history and the list of speed alerts.

A speed alert is kept in km/h and compared as the rider reads it: at 30 mph with the limit at 30 it stays quiet, at 31 it beeps.

Distances stay in kilometres. The number 100 mph is 160.9 km/h.

## The end of the dial

The B3 dial ends at 160 km/h, or 100 mph. That is nearly the same speed, so the hand hardly moves when the unit changes. The dial has marks but no
numbers: a long mark is 20 km/h, or 12.5 mph. Faster than that the arc stays full and **the number goes on**, up to 396 km/h. The scale never changes
while riding.

## Limits

- Everything here is tested with made-up GPS. How good a phone's receiver is on a motorcycle, nobody has measured.
- GPS speed is weak in tunnels, between high buildings and in slow, tight turns.
- Not every phone states the error of its speed. Then only the other checks work.
- A real leap of more than 58 km/h in a second would show a second late.
- The motorcycle's own speedometer usually shows more than GPS, by law it may never show less.
- Not a legal or safety instrument.
