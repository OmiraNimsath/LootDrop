package com.omiranimsath.lootdrop.check;

import java.time.Duration;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Finds which trackers are due for a price check. */
@Service
public class PriceCheckPlanner {

    private final JdbcClient jdbc;

    public PriceCheckPlanner(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    /**
     * Claims up to {@code limit} due trackers, oldest first, by moving their next check to
     * {@code now + lease}. One statement finds and claims them, so a tracker can't be claimed
     * twice. FOR UPDATE SKIP LOCKED passes over rows another transaction is changing (for
     * example a check being recorded) instead of waiting for them.
     */
    @Transactional
    public List<DueTracker> claimDue(Instant now, int limit, Duration lease) {
        return jdbc.sql("""
                        UPDATE price_tracker SET next_check_at = :leaseUntil
                        WHERE id IN (
                            SELECT id FROM price_tracker
                            WHERE status = 'ACTIVE' AND next_check_at <= :now
                            ORDER BY next_check_at
                            LIMIT :limit
                            FOR UPDATE SKIP LOCKED)
                        RETURNING id, country_code""")
                .param("now", OffsetDateTime.ofInstant(now, ZoneOffset.UTC))
                .param("leaseUntil", OffsetDateTime.ofInstant(now.plus(lease), ZoneOffset.UTC))
                .param("limit", limit)
                .query((row, number) -> new DueTracker(row.getLong("id"), row.getString("country_code")))
                .list();
    }
}
