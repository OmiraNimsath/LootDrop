package com.omiranimsath.lootdrop.alert.web;

import com.omiranimsath.lootdrop.alert.AlertFeedService.AlertEvent;
import java.util.List;
import org.springframework.data.domain.Page;

/** One page of the alerts feed, in the same shape as a page of the watchlist. */
public record AlertPageResponse(List<AlertResponse> items, int page, int size, long totalItems, int totalPages) {

    static AlertPageResponse from(Page<AlertEvent> page) {
        return new AlertPageResponse(page.map(AlertResponse::from).getContent(), page.getNumber(), page.getSize(),
                page.getTotalElements(), page.getTotalPages());
    }
}
