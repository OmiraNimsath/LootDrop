package com.omiranimsath.lootdrop.watch.web;

import com.omiranimsath.lootdrop.watch.Watch;
import java.util.List;
import org.springframework.data.domain.Page;

/**
 * One page of the watchlist. Our own type rather than Spring's Page, so the JSON stays the same
 * if Spring changes how it writes pages.
 *
 * @param page the page number, starting at 0
 */
public record WatchPageResponse(List<WatchResponse> items, int page, int size, long totalItems, int totalPages) {

    static WatchPageResponse from(Page<Watch> page) {
        return new WatchPageResponse(page.map(WatchResponse::from).getContent(), page.getNumber(), page.getSize(),
                page.getTotalElements(), page.getTotalPages());
    }
}
