package com.omiranimsath.lootdrop.game;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.omiranimsath.lootdrop.store.GameDetails;
import com.omiranimsath.lootdrop.store.GameStoreClient;
import com.omiranimsath.lootdrop.store.GameStoreUnavailableException;
import com.omiranimsath.lootdrop.store.Price;
import com.omiranimsath.lootdrop.store.SearchHit;
import com.omiranimsath.lootdrop.store.Store;
import java.time.Duration;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class GameLookupServiceTest {

    private static final String LINK = "https://store.steampowered.com/app/1245620/ELDEN_RING/";
    private static final GameDetails ELDEN_RING = new GameDetails(Store.STEAM, "1245620", "ELDEN RING", "game",
            null, "https://store.steampowered.com/app/1245620/", false, false, "24 Feb, 2022",
            new Price("USD", 5999, 5999, 0));

    private final GameStoreClient steam = mock(GameStoreClient.class);
    private GameLookupService service;

    @BeforeEach
    void setUp() {
        when(steam.store()).thenReturn(Store.STEAM);
        when(steam.resolveGameId(anyString())).thenReturn(Optional.empty());
        when(steam.resolveGameId(LINK)).thenReturn(Optional.of("1245620"));
        when(steam.resolveGameId("1245620")).thenReturn(Optional.of("1245620"));
        service = new GameLookupService(List.of(steam),
                new GameProperties("LK", Duration.ofMinutes(10), Duration.ofHours(1)));
    }

    @Test
    void previewReturnsTheStoresDetails() {
        when(steam.fetchDetails("1245620", "LK")).thenReturn(Optional.of(ELDEN_RING));

        assertThat(service.preview(LINK, "LK")).isEqualTo(ELDEN_RING);
    }

    @Test
    void differentInputsForTheSameGameShareOneCachedLookup() {
        when(steam.fetchDetails("1245620", "LK")).thenReturn(Optional.of(ELDEN_RING));

        service.preview(LINK, "LK");
        service.preview("1245620", "LK");
        service.preview(LINK, "LK");

        verify(steam, times(1)).fetchDetails("1245620", "LK");
    }

    @Test
    void eachCountryIsCachedSeparately() {
        when(steam.fetchDetails(anyString(), anyString())).thenReturn(Optional.of(ELDEN_RING));

        service.preview(LINK, "LK");
        service.preview(LINK, "US");

        verify(steam).fetchDetails("1245620", "LK");
        verify(steam).fetchDetails("1245620", "US");
    }

    @Test
    void unrecognisedInputIsRejectedWithoutCallingTheStore() {
        assertThatThrownBy(() -> service.preview("https://example.com/game", "LK"))
                .isInstanceOf(InvalidGameLinkException.class);

        verify(steam, never()).fetchDetails(any(), any());
    }

    @Test
    void unknownGameIsNotFound() {
        when(steam.fetchDetails("1245620", "LK")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.preview(LINK, "LK")).isInstanceOf(GameNotFoundException.class);
    }

    @Test
    void storeFailuresAreNotCached() {
        when(steam.fetchDetails("1245620", "LK"))
                .thenThrow(new GameStoreUnavailableException("down", null, true))
                .thenReturn(Optional.of(ELDEN_RING));

        assertThatThrownBy(() -> service.preview(LINK, "LK")).isInstanceOf(GameStoreUnavailableException.class);
        assertThat(service.preview(LINK, "LK")).isEqualTo(ELDEN_RING);

        verify(steam, times(2)).fetchDetails("1245620", "LK");
    }

    @Test
    void searchIsCachedIgnoringCaseAndSurroundingSpaces() {
        List<SearchHit> hits = List.of(new SearchHit(Store.STEAM, "1145350", "Hades II", null, null));
        when(steam.search("hades", "LK")).thenReturn(hits);

        assertThat(service.search("Hades", "LK")).isEqualTo(hits);
        assertThat(service.search("  hades ", "LK")).isEqualTo(hits);

        verify(steam, times(1)).search("hades", "LK");
    }
}
