-- A user's watch on a game in one region, with the rules that decide when to send an alert.
--
-- It points at the region's price_tracker instead of holding game_id and country_code itself.
-- A tracker is unique per (game, country), so this is the same information, and it guarantees
-- that every watched game has a tracker for the scheduler to check.
CREATE TABLE watch (
    id                   bigint      GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    -- Deleting an account deletes its watches.
    user_id              bigint      NOT NULL REFERENCES app_user (id) ON DELETE CASCADE,
    tracker_id           bigint      NOT NULL REFERENCES price_tracker (id),

    -- The rules. A watch has at least one.
    any_discount         boolean     NOT NULL,
    min_discount_percent integer,
    -- The target is kept with its currency: Steam has moved whole regions to another currency
    -- before, and a target in the old currency must not be compared with prices in the new one.
    target_price_minor   bigint,
    target_currency      varchar(3),
    on_release           boolean     NOT NULL,
    free_to_keep         boolean     NOT NULL,

    -- A paused watch sends no alerts; its price history is still recorded.
    paused               boolean     NOT NULL DEFAULT false,
    created_at           timestamptz NOT NULL,

    -- One watch per game and region for each user. Its index, led by user_id, also serves
    -- "list this user's watches".
    CONSTRAINT watch_user_tracker_key UNIQUE (user_id, tracker_id),
    CONSTRAINT watch_min_discount_percent_check CHECK (min_discount_percent BETWEEN 1 AND 100),
    -- Same three-valued logic as the price CHECKs in V1: both null passes, one null fails.
    CONSTRAINT watch_target_price_check CHECK (
        num_nulls(target_price_minor, target_currency) IN (0, 2)
        AND target_price_minor >= 0
        AND target_currency ~ '^[A-Z]{3}$'
    ),
    -- "Any discount" and "at least X%" would contradict each other; choose one.
    CONSTRAINT watch_discount_rule_check CHECK (NOT (any_discount AND min_discount_percent IS NOT NULL)),
    CONSTRAINT watch_has_rule_check CHECK (
        any_discount OR min_discount_percent IS NOT NULL OR target_price_minor IS NOT NULL
        OR on_release OR free_to_keep
    )
);

-- "Who watches this tracker?": for deciding whether a tracker is still needed, and for alerts.
CREATE INDEX watch_tracker_idx ON watch (tracker_id);
