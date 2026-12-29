# TOUR DECK: how navigation works

For riders and for the team. The technical side is in `TOUR_DECK_MAP_ARCHITECTURE.md`.

## A trip

1. Tap **Where to?** on the dashboard map or on the map page.
2. Type at least three letters. Suggestions come after a short pause. The Search key asks at once.
3. Each result says what it is, how far away it is in a straight line, and its address. Tap one.
4. The preview shows the whole route, the distance, the time and the arrival. On the map page, **Route 1 of 2** shows
   another route, if the route service has one, and the small text says what is different about it. **Start** begins, **Cancel** goes back.
5. Riding: the top card shows the next turn and the distance to it. The bottom card shows the arrival, the time and distance
   left, and on the map page the destination. A voice says each turn twice; **Mute** on the map page
   switches it off, and the choice is remembered.
6. **End** stops the guidance at any time.

The dashboard and the map page show the same guidance. Changing the page changes nothing about it.

## What the cards say

| Card | Meaning |
|---|---|
| Waiting for GPS | The place is chosen. The route follows by itself once the position is known |
| Finding a route | The route service was asked |
| 220 m, To the start of the route | You start away from the road, for example on a car park |
| No GPS signal, Guidance is paused | No position for 5 seconds. Arrival shows `--:--`. Goes on by itself |
| Off the route, Finding a new route | You left the line. A new route was asked for |
| No internet. Head back to the marked line. | No new route is possible now. The old line stays on the map |
| No connection / Service is busy / No route / No road there | Why there is no route, with Retry |
| End of the route | The road ends here. The place is still some way from it |

On the map: the arrow is you, the ring with the flag is the destination. When you move the map, you become a blue dot, and a
button brings the map back to you. Grey means an old position.

## Honest limits

- Times are for **cars** and know **no live traffic**. Motorcycle routes need a server that a normal build does not have
  (`TOUR_DECK_MOTORCYCLE_ROUTING.md`). With one, the map page offers **Motorcycle** and **Car**.
  **A car route can use roads that are closed to motorcycles**, such as the main lanes of the Bengaluru-Mysuru Expressway.
  Road signs always come first.
- Distances in the search list are straight lines. Only the route knows the length of the road.
- Nothing is estimated when it is missing: no position, no arrival time.

## Safety

Choose the destination before you ride. Above 5 km/h the keyboard does not open by itself and the search page asks you
to stop first. Nothing in the guidance needs a tap while riding.
