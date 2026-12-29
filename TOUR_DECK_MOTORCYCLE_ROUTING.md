# Tour Deck: motorcycle routing

Batch 7. Who was checked and why: [TOUR_DECK_ROUTING_PROVIDER_AUDIT.md](TOUR_DECK_ROUTING_PROVIDER_AUDIT.md).

## Where it stands

- The app can ask a Valhalla server for motorcycle routes. This is built and tested.
- **A normal build has no such server, so it offers car routes only**, and says so on the route page: "Car route. Some
  roads on it may be closed to motorcycles."
- With a server set, the route page shows two buttons, **Motorcycle** and **Car**. The choice is remembered.

## How it is built

```
screens, guidance (Nav)
        |  RouteRequest: from, to, profile, alternatives, direction of travel
        v
     Routing          chooses the provider, limits requests, refuses places without a road
        |
   RouteProvider      one interface
    |          |
OsrmRoutes   ValhallaRoutes
  (car)       (motorcycle)
        |
        v
      Route           line, turns, times, provider, profile, facts
```

| Part of the batch | Where |
|---|---|
| Routing request, travel profile | `RouteRequest`, `TravelProfile` in `Routing.kt` |
| Route response, geometry, ETA, distance | `Route` in `Route.kt` |
| Manoeuvre instructions | `Turn`, `TurnKind` in `Route.kt` |
| Alternatives | the list a provider returns, best first |
| Tolls and closing hours | `RouteFacts`; `null` means the provider said nothing |
| Provider errors | `MapProblem`, the same words for every provider |

A new provider is one new class and one line in `Routing.standard()`. No screen changes.

## Rules it keeps

- **No silent swap.** If the motorcycle server fails, the app says so. It does not show a car route instead. The rider can
  tap Car.
- A new route on the way is asked from the same kind of provider as the old one.
- Roads with closing hours: the app asks again for the present time and puts that route first. The others keep the note
  "Some roads close at certain hours".
- Alternatives are compared only by time, distance, main roads, tolls and closing hours, as far as the provider gives them.
- Nothing is said about safety, road quality, traffic or whether a route is legal.
- A turn without a description becomes "Follow the marked line". Nothing is worked out from the shape of the road.
- At most one request a second and six a minute from one phone. More are refused with "Service is busy".

## Limits

- Only as good as OpenStreetMap. A road closed to motorcycles but not marked there is still used.
- Tracks are possible: the profile does not avoid them by itself. There is no setting for it.
- Closing hours are those at the start of the trip, not those when the rider gets there.
- Not tried on a real motorcycle or a real road.
