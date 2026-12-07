# 0003. Store a price only when it changes

Status: Accepted (December 2026)

## Context

The worker checks every watched game's price on Steam every 6 hours, per country. Each watched
game gets a price history chart, so prices have to be kept.

Storing a row at every check is simple, but nearly all of those rows would repeat the previous
one: a Steam price changes a few times a year (sales, permanent price changes). With 1,000
watched games that is 4,000 rows a day, about 1.5 million a year, almost all duplicates.

## Decision

- `price_snapshot` gets a row **only when the price, the discount or the availability changes**
  compared with the previous check, and at the very first check. A snapshot never changes after
  it is written (`@Immutable`).
- `price_tracker` keeps the latest price seen and `last_checked_at`, so "what does it cost now,
  and how fresh is that?" is answered from one row, without reading the history.
- The chart draws the history as steps. Each snapshot starts a step, and the last step runs up to
  now.

## Consequences

- The history stays small (a few rows per game per year), so the chart query is fast without
  partitioning or clean-up jobs, and storage on the small database instance doesn't grow.
- "No row today" doesn't mean "not checked today". Freshness comes from
  `price_tracker.last_checked_at`.
- The price at a moment in the past is the latest snapshot at or before it. The history service
  also reads the price in effect when the chart's range starts, so a price unchanged for months
  still draws a line.
- A missed change can't be recovered: if a price goes down and back up between two checks, it is
  never stored. Checking every 6 hours makes that rare, because Steam discounts last days.
- A new price is compared with the tracker's last price in the same transaction that decides
  both the snapshot and the alerts, so the history and the alerts can't disagree.
