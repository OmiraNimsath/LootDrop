# Epic fixtures

`free-games-promotions-lk.json` was recorded from Epic's public free games feed on **2026-12-06** at about 15:30 UTC:

```
GET https://store-site-backend-static.ak.epicgames.com/freeGamesPromotions?locale=en-US&country=LK&allowCountries=LK
```

`EpicFeedParserTest`, `EpicStoreClientTest` (through WireMock) and `EpicFreeGamesIntegrationTest` read it. Those tests judge "free now" at the recording time, not the real time, so they don't start failing when the promotions end.

**Sanitised:** each element keeps only the fields LootDrop reads, plus a few small ones that show the shape (`status`, `effectiveDate`). Descriptions, items, tags, categories, custom attributes, seller and the gallery and video images were removed. Everything kept is exactly as Epic sent it, pretty-printed.

## What the live feed showed

| Behaviour | In the fixture | How LootDrop handles it |
|---|---|---|
| 12 elements, but only one free right now; most are ordinary sales or have no promotion at all | all | filtered: free means a promotion at `discountPercentage` 0 |
| `discountPercentage` is the percentage you **pay**, not the discount: TerraScape at `70` costs 552 of 789 | TerraScape | 0 means free; anything else is a sale |
| A free game has `discountPrice: 0` and its normal price in `originalPrice` | Strange Antiquities, free 3–10 Dec 2026 | "free now" also needs the final price 0; the normal price is shown |
| Upcoming promotions sit in `upcomingPromotionalOffers`, in the same nested shape | 5 games, 1 of them free | "coming next" is the free ones only |
| `promotions` can be `null`, and the offer lists can be empty | several | treated as "no promotion" |
| A "mystery game" teaser: `offerType` `OTHERS`, price 0, `productSlug` `"[]"`, no page mappings | Mystery Game 1 - Holiday Sale 2026 | shown as coming next with Epic's free games page as the link; never announced as free |
| `productSlug` is often `null`; the page slug is in `catalogNs.mappings[].pageSlug` (`pageType` `productHome`) | most | tried in order: catalogNs, offerMappings, productSlug (without `/home`) |
| Prices are integers in minor units, with `currencyCode` (USD for LK) | all | stored as `long` |
| Dates are ISO-8601 UTC with milliseconds (`2026-12-10T16:00:00.000Z`) | all | `Instant.parse` |

The host `store-site-backend-static-ipv4.ak.epicgames.com` returned the same offers.

## Refreshing

Fetch the URL above with an honest User-Agent, keep the same fields, and update the expected titles and dates in the tests.
