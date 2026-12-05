package com.omiranimsath.lootdrop.game.web;

import com.omiranimsath.lootdrop.game.web.GamePreviewResponse.PriceResponse;
import com.omiranimsath.lootdrop.store.SearchHit;
import java.util.List;
import org.jspecify.annotations.Nullable;

/**
 * Body of {@code GET /api/games/search}. Wrapped in an object rather than a bare array, so fields
 * such as paging can be added later without breaking clients.
 */
public record SearchResponse(List<Item> items) {

    static SearchResponse from(List<SearchHit> hits) {
        return new SearchResponse(hits.stream().map(Item::from).toList());
    }

    public record Item(String store, String storeGameId, String name, @Nullable String imageUrl, @Nullable PriceResponse price) {

        static Item from(SearchHit hit) {
            return new Item(hit.store().name(), hit.storeGameId(), hit.name(), hit.imageUrl(), PriceResponse.from(hit.price()));
        }
    }
}
