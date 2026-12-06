package com.omiranimsath.lootdrop.price;

import com.omiranimsath.lootdrop.game.Game;
import jakarta.persistence.LockModeType;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

public interface PriceTrackerRepository extends JpaRepository<PriceTracker, Long> {

    Optional<PriceTracker> findByGameAndCountryCode(Game game, String countryCode);

    /** Trackers with their games, in one query. */
    @Query("SELECT t FROM PriceTracker t JOIN FETCH t.game WHERE t.id IN :ids")
    List<PriceTracker> findAllWithGameByIdIn(Collection<Long> ids);

    /**
     * The tracker, with its row locked (SELECT ... FOR UPDATE) until the transaction ends, so
     * two transactions can't record prices on it at the same time.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<PriceTracker> findWithLockByGameAndCountryCode(Game game, String countryCode);

    /** The tracker, with its row locked until the transaction ends. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<PriceTracker> findWithLockById(long id);

    /**
     * A game's trackers in every region, locked in ID order. A fixed order means two
     * transactions locking the same trackers can't each hold one the other needs.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    List<PriceTracker> findWithLockByGameAndStatusOrderById(Game game, PriceTracker.Status status);

    /**
     * Creates an active tracker unless one exists for this game and country. If another
     * transaction is creating the same tracker, this waits for it and then does nothing.
     *
     * @return 1 if a tracker was created, 0 if one already existed
     */
    @Modifying
    @Query(value = """
            INSERT INTO price_tracker (game_id, country_code, status, next_check_at)
            VALUES (:gameId, :countryCode, 'ACTIVE', :nextCheckAt)
            ON CONFLICT (game_id, country_code) DO NOTHING""", nativeQuery = true)
    int insertIfAbsent(long gameId, String countryCode, Instant nextCheckAt);
}
