# Tour Deck: route guidance

Batch 7: leaving the route, new routes, turns and voice. The map itself: [TOUR_DECK_MAP_ARCHITECTURE.md](TOUR_DECK_MAP_ARCHITECTURE.md).

Tour Deck helps to find the way. It does not replace looking at the road, the signs, or the rider's own judgement.

## Has the rider left the route?

`OffRoute.kt` decides from several GPS fixes, never from one. All numbers are in `OffRouteRules`.

| Rule | Value | Why |
|---|---|---|
| Distance from the line | more than 50 m + the error GPS admits | wide roads, poor reception |
| Fixes in a row | 3 | one wrong fix changes nothing |
| Really moved since the first of them | 25 m | a standing motorcycle, wandering GPS |
| Moving the same way as the road (within 30 degrees), less than twice the distance away | 10 fixes | service roads, reception between houses |
| Riding back on the line (135 degrees or more) | 150 m | a missed turn or a U-turn |
| Pause without a fix | 10 s, then counting starts again | tunnels |

Before that, `Drive.kt` drops fixes with an error above 30 m, old ones, and impossible leaps (batch 6). The direction of
travel counts only from 7 km/h. While it is unclear, the card keeps the last turn and nothing is said.

Where a route uses the same road there and back, the direction of travel tells the two apart.

## A new route

Only while "Find a new route by itself" is on in Settings, which is the start. Off, the card says so and guidance waits on the marked line.

1. The card says "Off the route. Finding a new route".
2. The question carries the present position, **the same destination**, the same kind of route and the direction of
   travel, so that the answer does not begin with a U-turn if there is another way.
3. The old line stays on the map until the answer is there. If the rider returns to it first, the answer is not used.
4. Distance and arrival come from the new answer. Until then they show "--:--".

Waiting times between questions: 10, 10, 20, 40, then 60 seconds. They start again only after 500 m on a route, so a map that is
wrong at one place cannot make the app ask for ever. Without a network it asks nothing, and asks at the next fix after the
network returns.

## Turns

- Picture, distance and the provider's own words, with road names, signs, exits and roundabout exits where supplied.
- Roundabouts and U-turns have their own pictures.
- Arrival: less than 30 m of route left. If the place is more than 200 m from the last road, the card says "End of the route".

## Voice

`Announcer.kt` decides what is said and when. Android's own speech service says it; no new service was added.

| | When |
|---|---|
| "In 300 metres, turn right onto ..." | once, from 250 m, or 30 seconds ahead at higher speed |
| "Turn right onto ..." | once, from 40 m, or 5 seconds ahead |
| "..., then turn left onto ..." | when the next turn follows within 80 m or 6 seconds |
| "You have arrived" | once |

- GPS that wanders back does not repeat a turn. A new route does not repeat a turn that was said less than a minute ago.
- **Mute** is on the navigation page during guidance. It is remembered.
- Music gets quieter while a turn is spoken. During a call Android gives no sound to the app; the turn is then only on the
  screen. A call that comes in stops the sentence.

## When something goes wrong

| | What happens |
|---|---|
| GPS lost | "No GPS signal. Guidance is paused." Goes on with the next good fix |
| Network lost | Guidance goes on; only a new route needs the network |
| Route service fails | A reason and "Retry", or "Head back to the marked line" while riding |
| Another app in front, screen off | Guidance and voice go on |
| Android ends the app | Destination and guidance come back, with a new route from the present position |
| Another destination | Ends the old guidance; the rider starts the new one |

There is one GPS request in the whole app, as before.
