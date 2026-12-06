package com.omiranimsath.lootdrop.epic.web;

import com.omiranimsath.lootdrop.epic.EpicFreeGame;
import java.time.Instant;
import java.util.List;
import org.jspecify.annotations.Nullable;

/**
 * Body of {@code GET /api/epic/free-games}.
 *
 * @param freeNow    games free right now, ending soonest first
 * @param comingNext games that will be free, starting soonest first
 * @param checkedAt  when LootDrop last read Epic's feed; null if it never has
 */
public record EpicFreeGamesResponse(List<Game> freeNow, List<Game> comingNext, @Nullable Instant checkedAt) {

    /**
     * @param normalPrice what it costs outside the promotion; null if Epic didn't say
     * @param teaser      true for Epic's "mystery game" placeholders, whose real title is still secret
     */
    public record Game(String title, @Nullable String imageUrl, String storeUrl, @Nullable Money normalPrice,
            Instant startsAt, Instant endsAt, boolean teaser) {

        static Game from(EpicFreeGame game) {
            return new Game(game.title(), game.imageUrl(), game.storeUrl(),
                    game.normalPriceMinor() == null || game.currency() == null ? null
                            : new Money(game.currency(), game.normalPriceMinor()),
                    game.startsAt(), game.endsAt(), game.isTeaser());
        }
    }

    /** @param amountMinor in minor units, for example cents */
    public record Money(String currency, long amountMinor) {
    }
}
