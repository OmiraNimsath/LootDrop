package com.omiranimsath.lootdrop.game;

import com.omiranimsath.lootdrop.store.GameDetails;
import java.time.Instant;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/** The games LootDrop has saved. A game is saved the first time someone watches it. */
@Service
public class GameCatalog {

    private final GameRepository games;

    public GameCatalog(GameRepository games) {
        this.games = games;
    }

    /**
     * Saves the game, or refreshes the saved copy with these newer details. Safe when two
     * users add the same new game at the same moment (see {@link GameRepository#insertIfAbsent}).
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public Game save(GameDetails details, Instant syncedAt) {
        games.insertIfAbsent(details.store().name(), details.storeGameId(), details.name(), details.headerImageUrl(),
                details.storeUrl(), details.free(), details.comingSoon(), details.releaseDateText(), syncedAt);
        Game game = games.findByStoreAndStoreGameId(details.store(), details.storeGameId()).orElseThrow();
        game.updateDetails(details, syncedAt); // no UPDATE is sent if nothing changed
        return game;
    }
}
