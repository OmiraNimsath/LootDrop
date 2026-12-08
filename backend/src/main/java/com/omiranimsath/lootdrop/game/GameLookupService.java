package com.omiranimsath.lootdrop.game;

import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import com.omiranimsath.lootdrop.store.GameDetails;
import com.omiranimsath.lootdrop.store.GameStoreClient;
import com.omiranimsath.lootdrop.store.SearchHit;
import com.omiranimsath.lootdrop.store.Store;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import org.springframework.stereotype.Service;

/**
 * Finds games for the "paste a link" box and the search box, before anything is saved.
 *
 * <p>Results are cached in memory (Caffeine) for a short time, so pasting the same game again,
 * or typing a search that was just made, does not cost another store request. If several
 * requests ask for the same uncached game at once, Caffeine makes one store call and they all
 * share the result.
 */
@Service
public class GameLookupService {

    private final List<GameStoreClient> stores;
    private final Cache<PreviewKey, Optional<GameDetails>> previews;
    private final Cache<SearchKey, List<SearchHit>> searches;

    public GameLookupService(List<GameStoreClient> stores, GameProperties properties) {
        this.stores = List.copyOf(stores);
        this.previews = Caffeine.newBuilder()
                .expireAfterWrite(properties.previewCacheTtl())
                .maximumSize(2_000)
                .build();
        this.searches = Caffeine.newBuilder()
                .expireAfterWrite(properties.searchCacheTtl())
                .maximumSize(2_000)
                .build();
    }

    /**
     * Details and current price of the game a user pasted.
     *
     * @throws InvalidGameLinkException if no store recognises the input
     * @throws GameNotFoundException    if the store has no such game
     * @throws com.omiranimsath.lootdrop.store.GameStoreUnavailableException if the store cannot answer
     */
    public GameDetails preview(String linkOrId, String countryCode) {
        for (GameStoreClient store : stores) {
            Optional<String> gameId = store.resolveGameId(linkOrId);
            if (gameId.isPresent()) {
                return preview(store, gameId.get(), countryCode);
            }
        }
        throw new InvalidGameLinkException();
    }

    /** Searches every store by name and returns the results one store after another. */
    public List<SearchHit> search(String query, String countryCode) {
        // Lower-case and trim, so "Hades" and " hades " share one cache entry.
        String normalised = query.strip().toLowerCase(Locale.ROOT);
        List<SearchHit> results = new ArrayList<>();
        for (GameStoreClient store : stores) {
            results.addAll(searches.get(new SearchKey(store.store(), normalised, countryCode),
                    key -> store.search(normalised, countryCode)));
        }
        return results;
    }

    private GameDetails preview(GameStoreClient store, String gameId, String countryCode) {
        // A failed store call throws, so nothing is cached and the next request tries again.
        Optional<GameDetails> details = previews.get(new PreviewKey(store.store(), gameId, countryCode),
                key -> store.fetchDetails(gameId, countryCode));
        return details.orElseThrow(() -> new GameNotFoundException(store.store(), gameId));
    }

    private record PreviewKey(Store store, String gameId, String countryCode) {
    }

    private record SearchKey(Store store, String query, String countryCode) {
    }
}
