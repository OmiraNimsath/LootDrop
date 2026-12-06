-- Games, price tracking and price history.
--
-- Conventions for every LootDrop table:
--   * money is an integer number of minor units (cents for USD) plus a currency code, never a float;
--   * times are timestamptz, which PostgreSQL stores in UTC;
--   * short codes are varchar with a CHECK on their format (char(n) pads with spaces);
--   * constraints are named, so errors and tests can refer to them.
--
-- The price CHECKs below rely on SQL's three-valued logic: a CHECK fails only when it is FALSE.
-- For an all-null price the format tests are NULL, so the row passes; a partly filled price
-- fails num_nulls(...) IN (0, 4), and FALSE AND anything is FALSE.

-- One row per game per store. Saved when a user watches a game, and refreshed from the store.
CREATE TABLE game (
    id                bigint      GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    store             varchar(16) NOT NULL,
    store_game_id     varchar(64) NOT NULL,
    name              text        NOT NULL,
    header_image_url  text,
    store_url         text        NOT NULL,
    is_free           boolean     NOT NULL,
    coming_soon       boolean     NOT NULL,
    release_date_text text,
    details_synced_at timestamptz NOT NULL,

    CONSTRAINT game_store_check CHECK (store IN ('STEAM')),
    CONSTRAINT game_store_game_id_check CHECK (store_game_id <> ''),
    CONSTRAINT game_store_game_id_key UNIQUE (store, store_game_id)
);

-- The unit of scheduled price checking: one row per (game, country), so a game is checked
-- once per country however many users watch it.
CREATE TABLE price_tracker (
    id                    bigint      GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    game_id               bigint      NOT NULL REFERENCES game (id),
    country_code          varchar(2)  NOT NULL,
    status                varchar(16) NOT NULL,
    next_check_at         timestamptz NOT NULL,
    last_checked_at       timestamptz,
    -- The price seen at the last successful check. All four are null before the first check,
    -- or when the store shows no price (free, not released yet, or not sold in this country).
    last_currency         varchar(3),
    last_initial_minor    bigint,
    last_final_minor      bigint,
    last_discount_percent integer,
    consecutive_failures  integer     NOT NULL DEFAULT 0,

    CONSTRAINT price_tracker_game_country_key UNIQUE (game_id, country_code),
    CONSTRAINT price_tracker_country_code_check CHECK (country_code ~ '^[A-Z]{2}$'),
    CONSTRAINT price_tracker_status_check CHECK (status IN ('ACTIVE', 'IDLE')),
    CONSTRAINT price_tracker_last_price_check CHECK (
        num_nulls(last_currency, last_initial_minor, last_final_minor, last_discount_percent) IN (0, 4)
        AND last_currency ~ '^[A-Z]{3}$'
        AND last_initial_minor >= 0
        AND last_final_minor >= 0
        AND last_discount_percent BETWEEN 0 AND 100
    ),
    CONSTRAINT price_tracker_consecutive_failures_check CHECK (consecutive_failures >= 0)
);

-- The scheduler's question: "which ACTIVE trackers are due?" Equality column first, range second.
CREATE INDEX price_tracker_due_idx ON price_tracker (status, next_check_at);

-- Price history. A row is written only when the price, discount or availability changes,
-- so each row starts a new step in the price chart and the table stays small.
CREATE TABLE price_snapshot (
    id               bigint      GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    game_id          bigint      NOT NULL REFERENCES game (id),
    country_code     varchar(2)  NOT NULL,
    -- All four are null when the store showed no price (the game was unavailable).
    currency         varchar(3),
    initial_minor    bigint,
    final_minor      bigint,
    discount_percent integer,
    recorded_at      timestamptz NOT NULL,

    CONSTRAINT price_snapshot_country_code_check CHECK (country_code ~ '^[A-Z]{2}$'),
    CONSTRAINT price_snapshot_price_check CHECK (
        num_nulls(currency, initial_minor, final_minor, discount_percent) IN (0, 4)
        AND currency ~ '^[A-Z]{3}$'
        AND initial_minor >= 0
        AND final_minor >= 0
        AND discount_percent BETWEEN 0 AND 100
    )
);

-- A game's history in one country, oldest first, for the chart.
CREATE INDEX price_snapshot_history_idx ON price_snapshot (game_id, country_code, recorded_at);
