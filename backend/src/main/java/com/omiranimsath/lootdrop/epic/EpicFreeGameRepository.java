package com.omiranimsath.lootdrop.epic;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import org.jspecify.annotations.Nullable;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/** The epic_free_game table, in plain SQL: the upsert and the queries are simpler that way than with JPA. */
@Repository
public class EpicFreeGameRepository {

    private static final String COLUMNS = """
            id, epic_key, title, offer_type, image_url, store_url, normal_price_minor, currency,
            starts_at, ends_at, announced_at""";

    private final JdbcClient jdbc;

    public EpicFreeGameRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    /**
     * Saves a promotion read from the feed, or refreshes the saved copy (Epic sometimes renames a
     * game or moves its end date). announced_at is never touched here.
     */
    public void save(EpicPromotion promotion, Instant seenAt) {
        jdbc.sql("""
                        INSERT INTO epic_free_game (epic_key, title, offer_type, image_url, store_url, normal_price_minor,
                                                    currency, starts_at, ends_at, last_seen_at)
                        VALUES (:epicKey, :title, :offerType, :imageUrl, :storeUrl, :normalPriceMinor,
                                :currency, :startsAt, :endsAt, :seenAt)
                        ON CONFLICT (epic_key, starts_at) DO UPDATE SET
                            title = EXCLUDED.title, offer_type = EXCLUDED.offer_type, image_url = EXCLUDED.image_url,
                            store_url = EXCLUDED.store_url, normal_price_minor = EXCLUDED.normal_price_minor,
                            currency = EXCLUDED.currency, ends_at = EXCLUDED.ends_at, last_seen_at = EXCLUDED.last_seen_at""")
                .param("epicKey", promotion.epicKey())
                .param("title", promotion.title())
                .param("offerType", promotion.offerType())
                .param("imageUrl", promotion.imageUrl())
                .param("storeUrl", promotion.storeUrl())
                .param("normalPriceMinor", promotion.normalPriceMinor())
                .param("currency", promotion.currency())
                .param("startsAt", utc(promotion.startsAt()))
                .param("endsAt", utc(promotion.endsAt()))
                .param("seenAt", utc(seenAt))
                .update();
    }

    /**
     * Games free right now, listed by the read at {@code seenAt}, that haven't been announced.
     * Locked (FOR UPDATE), so two workers can't announce the same game.
     */
    public List<EpicFreeGame> lockUnannounced(Instant seenAt, Instant now) {
        return jdbc.sql("SELECT " + COLUMNS + """
                         FROM epic_free_game
                        WHERE announced_at IS NULL AND last_seen_at = :seenAt
                          AND starts_at <= :now AND ends_at > :now
                        ORDER BY starts_at, id
                        FOR UPDATE""")
                .param("seenAt", utc(seenAt))
                .param("now", utc(now))
                .query(EpicFreeGameRepository::row)
                .list();
    }

    public void markAnnounced(long id, Instant now) {
        jdbc.sql("UPDATE epic_free_game SET announced_at = :now WHERE id = :id")
                .param("now", utc(now))
                .param("id", id)
                .update();
    }

    /**
     * Promotions that haven't ended, as listed by the latest read of the feed, soonest first.
     * Rows from older reads are left out: Epic replaces "mystery game" teasers with the real game.
     */
    public List<EpicFreeGame> findCurrent(Instant now) {
        return jdbc.sql("SELECT " + COLUMNS + """
                         FROM epic_free_game
                        WHERE last_seen_at = (SELECT max(last_seen_at) FROM epic_free_game)
                          AND ends_at > :now
                        ORDER BY starts_at, title""")
                .param("now", utc(now))
                .query(EpicFreeGameRepository::row)
                .list();
    }

    /** When the feed was last read successfully; null if never. */
    public @Nullable Instant lastSeenAt() {
        return jdbc.sql("SELECT max(last_seen_at) FROM epic_free_game")
                .query(OffsetDateTime.class).optional().map(OffsetDateTime::toInstant).orElse(null);
    }

    private static EpicFreeGame row(ResultSet rs, int rowNum) throws SQLException {
        long price = rs.getLong("normal_price_minor");
        return new EpicFreeGame(rs.getLong("id"), rs.getString("epic_key"), rs.getString("title"),
                rs.getString("offer_type"), rs.getString("image_url"), rs.getString("store_url"),
                rs.wasNull() ? null : price, rs.getString("currency"),
                instant(rs, "starts_at"), instant(rs, "ends_at"), nullableInstant(rs, "announced_at"));
    }

    private static Instant instant(ResultSet rs, String column) throws SQLException {
        return rs.getObject(column, OffsetDateTime.class).toInstant();
    }

    private static @Nullable Instant nullableInstant(ResultSet rs, String column) throws SQLException {
        OffsetDateTime value = rs.getObject(column, OffsetDateTime.class);
        return value == null ? null : value.toInstant();
    }

    /** PostgreSQL's driver takes OffsetDateTime for timestamptz, not Instant. */
    private static OffsetDateTime utc(Instant instant) {
        return instant.atOffset(ZoneOffset.UTC);
    }
}
