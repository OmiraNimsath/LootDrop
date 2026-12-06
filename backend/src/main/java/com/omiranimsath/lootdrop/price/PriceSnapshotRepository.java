package com.omiranimsath.lootdrop.price;

import com.omiranimsath.lootdrop.game.Game;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface PriceSnapshotRepository extends JpaRepository<PriceSnapshot, Long> {

    /** A game's price history in one country, oldest first, as the chart draws it. */
    List<PriceSnapshot> findByGameAndCountryCodeOrderByRecordedAtAsc(Game game, String countryCode);
}
