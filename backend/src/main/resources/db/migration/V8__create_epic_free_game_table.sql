-- Games Epic gives away, as read from its free games feed every few hours. One row per
-- promotion: the same game free again next year is a new row.
CREATE TABLE epic_free_game (
    id                 bigint       GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    -- Epic's namespace and offer ID, "namespace:offerId".
    epic_key           varchar(200) NOT NULL,
    title              varchar(300) NOT NULL,
    -- BASE_GAME, BUNDLE, ADD_ON, ... or OTHERS for a "mystery game" teaser, which isn't announced.
    offer_type         varchar(40)  NOT NULL,
    image_url          text,
    store_url          text         NOT NULL,
    normal_price_minor bigint,
    currency           char(3),
    starts_at          timestamptz  NOT NULL,
    ends_at            timestamptz  NOT NULL,
    -- When the free-game alert went out; null until then. Set once, so each promotion alerts once.
    announced_at       timestamptz,
    -- The last time the feed listed it. The page shows only what the latest read listed, so a
    -- teaser that Epic replaced with the real game disappears.
    last_seen_at       timestamptz  NOT NULL,

    CONSTRAINT epic_free_game_key_starts_key UNIQUE (epic_key, starts_at),
    CONSTRAINT epic_free_game_dates_check CHECK (ends_at > starts_at),
    CONSTRAINT epic_free_game_price_check CHECK ((normal_price_minor IS NULL) = (currency IS NULL)
        AND (normal_price_minor IS NULL OR normal_price_minor > 0))
);

CREATE INDEX epic_free_game_last_seen_idx ON epic_free_game (last_seen_at);
