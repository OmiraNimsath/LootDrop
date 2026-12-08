-- Alert rules fire on transitions, not on states. Each rule is "armed" while its condition does
-- not hold. When the condition starts to hold, an armed rule fires once and disarms; when the
-- condition stops holding (the sale ends, the price rises above the target), it re-arms, so the
-- next sale alerts again.
ALTER TABLE watch
    ADD COLUMN discount_armed     boolean NOT NULL DEFAULT true,
    ADD COLUMN target_armed       boolean NOT NULL DEFAULT true,
    ADD COLUMN release_armed      boolean NOT NULL DEFAULT true,
    ADD COLUMN free_to_keep_armed boolean NOT NULL DEFAULT true;

-- Existing watches: disarm rules whose condition holds right now, so they don't alert for a deal
-- that was already on when they were created (the same rule as for new watches).
UPDATE watch w SET
    discount_armed = NOT (coalesce(t.last_discount_percent, 0)
        >= CASE WHEN w.any_discount THEN 1 ELSE coalesce(w.min_discount_percent, 101) END),
    target_armed = NOT coalesce(t.last_currency = w.target_currency AND t.last_final_minor <= w.target_price_minor, false),
    release_armed = g.coming_soon,
    free_to_keep_armed = NOT coalesce(NOT g.is_free AND t.last_final_minor = 0 AND t.last_initial_minor > 0, false)
FROM price_tracker t JOIN game g ON g.id = t.game_id
WHERE t.id = w.tracker_id;

-- One row per alert per channel. The row is written in the same transaction as the price change
-- that caused it (a transactional outbox), then a relay puts it on the notifications queue, and
-- the notifier sends it. So an alert is never lost, even if the queue is down at that moment.
CREATE TABLE notification (
    id          bigint       GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    user_id     bigint       NOT NULL REFERENCES app_user (id) ON DELETE CASCADE,
    -- Kept when the watch is removed, so the alerts feed still shows past alerts. Null for Epic alerts.
    watch_id    bigint       REFERENCES watch (id) ON DELETE SET NULL,
    type        varchar(32)  NOT NULL,
    channel     varchar(16)  NOT NULL,
    -- What the message says (game, price, rule), captured when the alert fired.
    payload     jsonb        NOT NULL,
    status      varchar(16)  NOT NULL,
    attempts    integer      NOT NULL DEFAULT 0,
    last_error  text,
    -- Identifies the event that caused the alert, for example "watch:12:DISCOUNT_STARTED:check:1765000000000".
    -- The rows of one alert (one per channel) share it, so the alerts feed can show them as one.
    event_key   varchar(200) NOT NULL,
    created_at  timestamptz  NOT NULL,
    queued_at   timestamptz,
    sent_at     timestamptz,

    -- Processing the same event twice (a redelivered message) can't create a second alert.
    CONSTRAINT notification_event_channel_key UNIQUE (event_key, channel),
    CONSTRAINT notification_type_check CHECK (type IN
        ('DISCOUNT_STARTED', 'TARGET_REACHED', 'RELEASED', 'FREE_TO_KEEP', 'EPIC_FREE_GAME')),
    CONSTRAINT notification_channel_check CHECK (channel IN ('EMAIL', 'DISCORD')),
    CONSTRAINT notification_status_check CHECK (status IN ('PENDING', 'SENT', 'FAILED')),
    CONSTRAINT notification_attempts_check CHECK (attempts >= 0)
);

-- The relay's question: "which pending alerts are not on the queue yet?" A partial index stays
-- small, because almost every row is SENT.
CREATE INDEX notification_outbox_idx ON notification (created_at) WHERE status = 'PENDING';
-- The alerts feed: a user's alerts, newest first.
CREATE INDEX notification_user_idx ON notification (user_id, created_at DESC);
