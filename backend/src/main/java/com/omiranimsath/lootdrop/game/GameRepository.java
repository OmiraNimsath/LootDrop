package com.omiranimsath.lootdrop.game;

import com.omiranimsath.lootdrop.store.Store;
import jakarta.persistence.LockModeType;
import java.time.Instant;
import java.util.Optional;
import org.jspecify.annotations.Nullable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

/** Spring Data writes the implementation; the query comes from the method name. */
public interface GameRepository extends JpaRepository<Game, Long> {

    Optional<Game> findByStoreAndStoreGameId(Store store, String storeGameId);

    /** The game, with its row locked until the transaction ends. Lock a game before its trackers. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<Game> findWithLockById(long id);

    /**
     * Saves a game unless it is already saved. If another transaction is saving the same game,
     * this waits for it and then does nothing, instead of failing on the unique constraint.
     * The casts tell PostgreSQL the type of a parameter that may be null.
     *
     * @return 1 if the game was saved, 0 if it already existed
     */
    @Modifying
    @Query(value = """
            INSERT INTO game (store, store_game_id, name, header_image_url, store_url, is_free, coming_soon,
                              release_date_text, details_synced_at)
            VALUES (:store, :storeGameId, :name, CAST(:headerImageUrl AS text), :storeUrl, :free, :comingSoon,
                    CAST(:releaseDateText AS text), :syncedAt)
            ON CONFLICT (store, store_game_id) DO NOTHING""", nativeQuery = true)
    int insertIfAbsent(String store, String storeGameId, String name, @Nullable String headerImageUrl,
            String storeUrl, boolean free, boolean comingSoon, @Nullable String releaseDateText, Instant syncedAt);
}
