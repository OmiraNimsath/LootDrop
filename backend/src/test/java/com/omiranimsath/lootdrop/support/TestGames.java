package com.omiranimsath.lootdrop.support;

import com.omiranimsath.lootdrop.store.GameDetails;
import com.omiranimsath.lootdrop.store.Price;
import com.omiranimsath.lootdrop.store.Store;

/** Sample store responses for tests that need a game but don't care which one. */
public final class TestGames {

    public static final GameDetails ELDEN_RING = new GameDetails(Store.STEAM, "1245620", "ELDEN RING", "game",
            "https://cdn.example/1245620/header.jpg", "https://store.steampowered.com/app/1245620/",
            false, false, "24 Feb, 2022", new Price("USD", 5999, 5999, 0));

    /** Free to play: no price and, in this sample, no header image. */
    public static final GameDetails COUNTER_STRIKE_2 = new GameDetails(Store.STEAM, "730", "Counter-Strike 2", "game",
            null, "https://store.steampowered.com/app/730/", true, false, "21 Aug, 2012", null);

    /** A copy of {@code game} under another app ID, name and price, for tests that need several games. */
    public static GameDetails withAppId(GameDetails game, String appId, Price price) {
        return new GameDetails(game.store(), appId, game.name() + " " + appId, game.type(), game.headerImageUrl(),
                "https://store.steampowered.com/app/" + appId + "/", game.free(), game.comingSoon(),
                game.releaseDateText(), price);
    }

    private TestGames() {
    }
}
