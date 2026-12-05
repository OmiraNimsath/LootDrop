package com.omiranimsath.lootdrop.store;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Reads game data from one online store. Each store (Steam today, perhaps GOG later) has its own
 * implementation, so the rest of the app works with this interface and never with a specific
 * store's API. This is the strategy pattern.
 *
 * <p>Methods that call the store throw {@link GameStoreUnavailableException} when the store
 * cannot answer.
 */
public interface GameStoreClient {

    Store store();

    /**
     * Extracts this store's game ID from what a user pasted (a store link or a bare ID).
     * Returns empty if the input is not a valid link or ID for this store.
     */
    Optional<String> resolveGameId(String linkOrId);

    /** Full details and the current price of one game, or empty if the store has no such game. */
    Optional<GameDetails> fetchDetails(String gameId, String countryCode);

    /**
     * Current prices of many games, keyed by game ID. Every requested ID gets an entry.
     * Implementations batch the IDs into as few requests as the store allows.
     */
    Map<String, PriceLookup> fetchPrices(Collection<String> gameIds, String countryCode);

    /** Searches the store by game name. */
    List<SearchHit> search(String query, String countryCode);
}
