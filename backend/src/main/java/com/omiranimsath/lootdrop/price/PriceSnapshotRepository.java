package com.omiranimsath.lootdrop.price;

import com.omiranimsath.lootdrop.game.Game;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

/**
 * Spring Data writes the queries from the method names; "Price" + "FinalMinor" reaches into the
 * embedded Price. The (game_id, country_code, recorded_at) index serves the range queries.
 */
public interface PriceSnapshotRepository extends JpaRepository<PriceSnapshot, Long> {

    /** A game's price history in one country, oldest first, as the chart draws it. */
    List<PriceSnapshot> findByGameAndCountryCodeOrderByRecordedAtAsc(Game game, String countryCode);

    /** The history from a time on, oldest first. */
    List<PriceSnapshot> findByGameAndCountryCodeAndRecordedAtGreaterThanEqualOrderByRecordedAtAsc(
            Game game, String countryCode, Instant from);

    /** The last point before a time: the price in effect at that time. */
    Optional<PriceSnapshot> findFirstByGameAndCountryCodeAndRecordedAtBeforeOrderByRecordedAtDesc(
            Game game, String countryCode, Instant before);

    /** The most recent point that had a price. */
    Optional<PriceSnapshot> findFirstByGameAndCountryCodeAndPriceCurrencyNotNullOrderByRecordedAtDesc(
            Game game, String countryCode);

    /** The lowest price in one currency; the earliest if it was seen more than once. */
    Optional<PriceSnapshot> findFirstByGameAndCountryCodeAndPriceCurrencyOrderByPriceFinalMinorAscRecordedAtAsc(
            Game game, String countryCode, String currency);
}
