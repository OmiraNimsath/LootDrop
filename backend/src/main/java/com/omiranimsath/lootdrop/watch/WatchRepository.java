package com.omiranimsath.lootdrop.watch;

import com.omiranimsath.lootdrop.price.PriceTracker;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface WatchRepository extends JpaRepository<Watch, Long> {

    /**
     * A watch only if it belongs to this user. Loads its tracker and game in the same query,
     * since every response shows them.
     */
    @EntityGraph(attributePaths = {"tracker", "tracker.game"})
    Optional<Watch> findByIdAndUserId(long id, long userId);

    /** The tracker of a watch, only if the watch belongs to this user. Doesn't load the watch. */
    @Query("SELECT w.tracker.id FROM Watch w WHERE w.id = :id AND w.userId = :userId")
    Optional<Long> findTrackerIdByIdAndUserId(long id, long userId);

    boolean existsByUserIdAndTracker(long userId, PriceTracker tracker);

    boolean existsByTracker(PriceTracker tracker);

    /** Everyone watching this tracker, for evaluating their rules after a check. */
    List<Watch> findByTracker(PriceTracker tracker);

    long countByUserId(long userId);

    /** Newest first. */
    @Query(value = """
            SELECT w FROM Watch w JOIN FETCH w.tracker t JOIN FETCH t.game
            WHERE w.userId = :userId
            ORDER BY w.createdAt DESC, w.id DESC""",
            countQuery = "SELECT count(w) FROM Watch w WHERE w.userId = :userId")
    Page<Watch> findNewestFirst(long userId, Pageable page);

    /**
     * Biggest current discount first. Games without a price sort last: PostgreSQL puts nulls
     * first in descending order, so they count as -1 here.
     */
    @Query(value = """
            SELECT w FROM Watch w JOIN FETCH w.tracker t JOIN FETCH t.game
            WHERE w.userId = :userId
            ORDER BY coalesce(t.lastPrice.discountPercent, -1) DESC, w.createdAt DESC, w.id DESC""",
            countQuery = "SELECT count(w) FROM Watch w WHERE w.userId = :userId")
    Page<Watch> findBiggestDiscountFirst(long userId, Pageable page);

    /**
     * The user's watches of one game, newest first: the game page uses it to find the watch. Usually
     * one; more only if the user watched the game again after changing region.
     */
    @Query(value = """
            SELECT w FROM Watch w JOIN FETCH w.tracker t JOIN FETCH t.game g
            WHERE w.userId = :userId AND g.id = :gameId
            ORDER BY w.createdAt DESC, w.id DESC""",
            countQuery = "SELECT count(w) FROM Watch w WHERE w.userId = :userId AND w.tracker.game.id = :gameId")
    Page<Watch> findByGame(long userId, long gameId, Pageable page);
}
