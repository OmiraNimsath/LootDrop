package com.omiranimsath.lootdrop.check;

import java.util.List;

/**
 * A queue message: "check the prices of these trackers". All are in one country, so their
 * prices come from one batched store request.
 */
public record PriceCheckMessage(String countryCode, List<Long> trackerIds) {
}
