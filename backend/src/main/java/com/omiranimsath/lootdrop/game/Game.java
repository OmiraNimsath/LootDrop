package com.omiranimsath.lootdrop.game;

import com.omiranimsath.lootdrop.store.GameDetails;
import com.omiranimsath.lootdrop.store.Store;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import org.jspecify.annotations.Nullable;

/**
 * A game LootDrop knows about: one row per game per store, saved when someone watches it.
 * The store and its game ID never change; everything else is refreshed from the store.
 */
@Entity
@Table(name = "game")
public class Game {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private @Nullable Long id;

    @Enumerated(EnumType.STRING)
    @Column(updatable = false)
    private Store store;

    @Column(updatable = false)
    private String storeGameId;

    private String name;

    private @Nullable String headerImageUrl;

    private String storeUrl;

    @Column(name = "is_free")
    private boolean free;

    private boolean comingSoon;

    private @Nullable String releaseDateText;

    private Instant detailsSyncedAt;

    /** For JPA, which creates the object first and then fills in its fields. */
    protected Game() {
    }

    public Game(GameDetails details, Instant syncedAt) {
        this.store = details.store();
        this.storeGameId = details.storeGameId();
        copyDetails(details, syncedAt);
    }

    /** Refreshes the stored details from a newer response for the same game. */
    public void updateDetails(GameDetails details, Instant syncedAt) {
        if (details.store() != store || !details.storeGameId().equals(storeGameId)) {
            throw new IllegalArgumentException("Details for " + details.store() + " " + details.storeGameId()
                    + " cannot update " + store + " " + storeGameId);
        }
        copyDetails(details, syncedAt);
    }

    // Private, so the constructor never calls a method a subclass (such as a Hibernate proxy) could override.
    private void copyDetails(GameDetails details, Instant syncedAt) {
        this.name = details.name();
        this.headerImageUrl = details.headerImageUrl();
        this.storeUrl = details.storeUrl();
        this.free = details.free();
        this.comingSoon = details.comingSoon();
        this.releaseDateText = details.releaseDateText();
        this.detailsSyncedAt = syncedAt;
    }

    /** Null until the game is saved. */
    public @Nullable Long getId() {
        return id;
    }

    public Store getStore() {
        return store;
    }

    public String getStoreGameId() {
        return storeGameId;
    }

    public String getName() {
        return name;
    }

    public @Nullable String getHeaderImageUrl() {
        return headerImageUrl;
    }

    public String getStoreUrl() {
        return storeUrl;
    }

    public boolean isFree() {
        return free;
    }

    public boolean isComingSoon() {
        return comingSoon;
    }

    public @Nullable String getReleaseDateText() {
        return releaseDateText;
    }

    public Instant getDetailsSyncedAt() {
        return detailsSyncedAt;
    }
}
