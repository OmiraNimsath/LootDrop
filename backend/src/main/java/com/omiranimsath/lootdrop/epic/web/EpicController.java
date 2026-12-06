package com.omiranimsath.lootdrop.epic.web;

import com.omiranimsath.lootdrop.epic.EpicFreeGame;
import com.omiranimsath.lootdrop.epic.EpicSyncService;
import java.time.Clock;
import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Epic's free games, as the worker last read them. Public: the landing page shows them to
 * visitors who aren't signed in. Served from the database, so visitors never wait for Epic.
 */
@RestController
class EpicController {

    private final EpicSyncService epic;
    private final Clock clock;

    /** @param clock the time "free now" is judged at; tests fix it to the moment a recorded feed was read */
    EpicController(EpicSyncService epic, ObjectProvider<Clock> clock) {
        this.epic = epic;
        this.clock = clock.getIfAvailable(Clock::systemUTC);
    }

    @GetMapping("/epic/free-games")
    EpicFreeGamesResponse freeGames() {
        Instant now = clock.instant();
        List<EpicFreeGame> current = epic.current(now);
        List<EpicFreeGamesResponse.Game> freeNow = current.stream()
                .filter(game -> !game.startsAt().isAfter(now))
                .sorted(Comparator.comparing(EpicFreeGame::endsAt))
                .map(EpicFreeGamesResponse.Game::from)
                .toList();
        List<EpicFreeGamesResponse.Game> comingNext = current.stream()
                .filter(game -> game.startsAt().isAfter(now))
                .map(EpicFreeGamesResponse.Game::from)
                .toList();
        return new EpicFreeGamesResponse(freeNow, comingNext, epic.lastRead());
    }
}
