package com.omiranimsath.lootdrop.price;

import com.omiranimsath.lootdrop.game.Game;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface PriceTrackerRepository extends JpaRepository<PriceTracker, Long> {

    Optional<PriceTracker> findByGameAndCountryCode(Game game, String countryCode);
}
