package com.omiranimsath.lootdrop.game;

import com.omiranimsath.lootdrop.store.Store;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

/** Spring Data writes the implementation; the query comes from the method name. */
public interface GameRepository extends JpaRepository<Game, Long> {

    Optional<Game> findByStoreAndStoreGameId(Store store, String storeGameId);
}
