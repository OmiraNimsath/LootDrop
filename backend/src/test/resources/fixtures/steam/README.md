# Steam API fixtures

Responses recorded from Steam's **unofficial, undocumented** store API on **2026-12-05**, with `cc=lk` (Sri Lanka, where Steam prices in USD). `SteamStoreClientTest` replays them through WireMock.

| File | Request |
|---|---|
| `appdetails-1245620-paid.json` | `/api/appdetails?appids=1245620&cc=lk&l=english` (ELDEN RING, full price) |
| `appdetails-1174180-discounted.json` | `/api/appdetails?appids=1174180&cc=lk&l=english` (Red Dead Redemption 2, 75% off) |
| `appdetails-730-free.json` | `/api/appdetails?appids=730&cc=lk&l=english` (Counter-Strike 2, free to play) |
| `appdetails-5532670-coming-soon.json` | `/api/appdetails?appids=5532670&cc=lk&l=english` (unreleased, no price) |
| `appdetails-1-not-found.json` | `/api/appdetails?appids=1&cc=lk&l=english` (no such app) |
| `prices-batch-mixed.json` | `/api/appdetails?appids=1245620,1174180,730,1,5532670,1145350&cc=lk&filters=price_overview` |
| `storesearch-hades.json` | `/api/storesearch/?term=hades&cc=lk&l=english` |

**Sanitised:** the `appdetails` files keep only the fields LootDrop reads, plus a few small ones that show the shape. Long HTML descriptions, screenshots, movies, system requirements, packages and similar fields were removed. Everything kept is exactly as Steam sent it. The batch and search files are unchanged, only pretty-printed.

## What the live API does

| Behaviour | Seen when | How LootDrop handles it |
|---|---|---|
| Prices are integers in minor units (`5999` = $59.99) | always | stored as `long`, never as a float |
| An unknown app ID returns HTTP 200 with `{"<id>": {"success": false}}` | app 1 | `NotFound`, not an error |
| No `price_overview` for free or unreleased games | apps 730 and 5532670 | price is `null` / `Unpriced` |
| With `filters=price_overview`, an app without a price has `"data": []` (an **array**, not an object) | batch file | the parser accepts both |
| Several `appids` **without** `filters` returns HTTP 400 with body `null` | manual test | batch calls always send `filters=price_overview` |
| Batches of 20, 50 and 100 app IDs all returned one entry per ID | manual test | default batch size is 50 (configurable, max 100) |
| Search results have `initial` and `final` but no `discount_percent` | search file | the discount is worked out from the two prices |
| Regional pricing: Hades II is USD 10.49 with `cc=lk` | search and batch files | every request sends the user's country |

## Refreshing

1. Run the live contract test, which checks that the shapes still match: `./mvnw test -Dtest=SteamLiveContractTest -Dsteam.live=true`
2. If Steam has changed, re-record the affected request with an honest `User-Agent`, at most one request every two seconds, and trim it as described above.
3. Update this file's date and the tests that depend on the changed values.
