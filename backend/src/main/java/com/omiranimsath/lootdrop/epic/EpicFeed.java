package com.omiranimsath.lootdrop.epic;

import java.util.List;

/** The useful part of Epic's feed: what is free now, and what will be free next. */
public record EpicFeed(List<EpicPromotion> freeNow, List<EpicPromotion> comingNext) {
}
