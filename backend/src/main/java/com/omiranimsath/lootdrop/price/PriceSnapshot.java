package com.omiranimsath.lootdrop.price;

import com.omiranimsath.lootdrop.game.Game;
import com.omiranimsath.lootdrop.store.Price;
import jakarta.persistence.Embedded;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.time.Instant;
import org.hibernate.annotations.Immutable;
import org.jspecify.annotations.Nullable;

/**
 * One point in a game's price history in one country. A snapshot is written only when the
 * price, discount or availability changes, and it never changes afterwards.
 */
@Entity
@Immutable // Hibernate never issues an UPDATE for a snapshot.
@Table(name = "price_snapshot")
public class PriceSnapshot {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private @Nullable Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    private Game game;

    private String countryCode;

    // Column names come from Price's fields: currency, initial_minor, final_minor, discount_percent.
    @Embedded
    private @Nullable Price price;

    private Instant recordedAt;

    protected PriceSnapshot() {
    }

    /**
     * @param countryCode two upper-case letters, for example "LK"
     * @param price       null if the store showed no price
     */
    public PriceSnapshot(Game game, String countryCode, @Nullable Price price, Instant recordedAt) {
        this.game = game;
        this.countryCode = countryCode;
        this.price = price;
        this.recordedAt = recordedAt;
    }

    public @Nullable Long getId() {
        return id;
    }

    public Game getGame() {
        return game;
    }

    public String getCountryCode() {
        return countryCode;
    }

    /** Null if the store showed no price: free, not released yet, or not sold in this country. */
    public @Nullable Price getPrice() {
        return price;
    }

    public boolean isAvailable() {
        return price != null;
    }

    public Instant getRecordedAt() {
        return recordedAt;
    }
}
