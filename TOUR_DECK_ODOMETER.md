# TOUR DECK odometer, trip meter and trip history

Three different things:

| | What it is | Goes back to 0 |
|---|---|---|
| Software odometer | every metre any trip counted | never; there is no button for it |
| Trip meter | the open trip | when it is finished or reset |
| Trip history | finished trips, with route and stops | one by one, by hand |

The software odometer is **not** the odometer of the motorcycle. It knows only what this app measured with GPS.

## Who counts

```
GpsLocation (the only GPS subscription, once a second)
  -> Trip.onLocation -> RideDistance: which way was really ridden?
       -> Trip: odometer and open trip, one value (Ride)
            -> TourStore (database), RideCopy (second copy)
            -> dashboard bar, panel beside Android Auto, Trips, Self Auto page
```

`Trip` is the only owner. Screens read it and never count. Up to batch 9 it was also the only owner, but the open trip lay in a
preferences file and the history in a database, so finishing a trip was two separate steps.

## How distance is measured

`Location.distanceTo` of Android between two accepted places: the shortest way on the WGS84 ellipsoid. Speed times time is
never used. The speed only answers "does the rider move?" and "is this move possible?".

| Rule | Limit | Why |
|---|---|---|
| Place exists | finite, in range, not 0/0 | some receivers send 0/0 without a fix |
| Accuracy | known and at most 30 m | rougher places wander further than a slow ride |
| Age | at most 10 s, and newer than the last one | late and repeated reports would count twice |
| Same place while GPS says "moving" | left out | the way is caught up with the next place, once |
| Moving | 3.5 km/h; up to 5.4 km/h if GPS is unsure of its speed | drift of a parked bike |
| No speed from GPS | the move must be bigger than both errors together | the only way to tell a ride from drift |
| Leap | further than the higher of both speeds, hard acceleration in between (4 m/s²) and 16 m allow; never above 396 km/h | a jump of the GPS |
| Gap without GPS | bridged up to 10 s, not beyond | see below |

A leap is dropped once. If the next place is near it, the rider really is there: counting goes on from there and the leap is not
counted. After one wrong place the way stays whole.

**Changed in batch 10:** after more than 10 s without GPS nothing is added. Before, the straight line was added, so 1 km
in a tunnel counted. Now it does not, because nobody measured it. The odometer therefore reads low after tunnels, never high.
While standing, the start of the next distance goes along with the drift, so setting off adds no leap.

## States of a trip

| State | Meaning | Counts |
|---|---|---|
| Ready | no trip is open; the next one begins with the first move, or with Start trip | from the first move |
| Riding | open | yes |
| Riding, no GPS | open, but nothing can be measured now (tunnel, location off, not allowed) | goes on by itself |
| Paused | the rider pressed Pause; stays so, also after a restart, until Resume | neither trip nor odometer |
| Completed | finished and in the history | no |

Finish saves the trip. Trips under 0.5 km are not kept in the history, and the question says so. Reset throws the trip away after a
question. Neither touches the odometer. If saving fails, the trip stays open and the rider is told.
Nothing but the rider finishes a trip: not the background, not a swipe, not a restart.

| Number | Definition |
|---|---|
| Moving time | time between places that added distance |
| Total time | first move (or Start trip) to last move, with stops and pauses |
| Average | distance by moving time |
| Fastest | highest speed the dial showed while the trip counted; "not recorded" for trips from before batch 10 |

## Storage

Database `tourdeck.db`, version 2. One row holds odometer and open trip, and changes together with the route or not at all.

- **When:** with every route point (each 50 m), every tenth counted fix, at each stop, on pause, and when a screen goes away.
  A parked phone writes nothing. Each change waits for the disk, so a power cut costs no more than a killed app.
- **Finish** moves the trip to the history and empties the open one in one transaction, and waits until that is on the disk.
- **Second copy:** the preferences file `trip`, which was the only place before. If it is ahead, as after a power cut, it counts.
- **Update from batch 9:** odometer, open trip and history come along. Going back to batch 9 afterwards is not supported.

| What went wrong | What the rider sees |
|---|---|
| App killed or phone restarted | the same trip, at most the last 50 m or 10 s missing |
| Database damaged | odometer from the copy; the damaged file is kept, and Trips says that older trips can't be shown |
| Database and copy both gone | counts from 0 and says "restarted", for good |
| Storage can't be read now | `--` and "unreadable"; new distance is added once it can be read |
| Phone full | "not saved"; counting goes on in memory |

A route takes about 20 points per kilometre. Nothing is deleted by itself.

## What is certain and what depends on Android

Certain: nothing is counted twice, no leap after a gap, a stored trip survives the end of the app.

Depends on Android: recording in the background needs the foreground service with its notification. Some makers stop it anyway to
save battery. Taking away the location permission ends the app. After a kill or a restart recording goes on only when
TOUR DECK is opened again, since Android does not let an app start GPS from the background. The way until then is not counted.

## Limits

- Checked with made-up routes only. They prove the rules; they say nothing about how exact a phone is on a real road.
- GPS cuts corners between two reports and adds noise at walking pace. Slow creeping under 3.5 km/h is not counted.
- Only a comparison over a known distance on a real ride can show the real error.
