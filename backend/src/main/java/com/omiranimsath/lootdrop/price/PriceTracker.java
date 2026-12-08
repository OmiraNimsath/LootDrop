package com.omiranimsath.lootdrop.price;

import com.omiranimsath.lootdrop.game.Game;
import com.omiranimsath.lootdrop.store.Price;
import jakarta.persistence.AttributeOverride;
import jakarta.persistence.Column;
import jakarta.persistence.Embedded;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.time.Instant;
import org.jspecify.annotations.Nullable;

/**
 * Schedules price checks for one game in one country. Every user watching that game in that
 * country shares this tracker, so the store is asked once, not once per user.
 */
@Entity
@Table(name = "price_tracker")
public class PriceTracker {

    public enum Status {
        /** Checked on schedule. */
        ACTIVE,
        /** Nobody is watching any more, so the scheduler skips it. */
        IDLE
    }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private @Nullable Long id;

    // LAZY: loading a tracker doesn't also load its game unless the game is used.
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(updatable = false)
    private Game game;

    @Column(updatable = false)
    private String countryCode;

    @Enumerated(EnumType.STRING)
    private Status status;

    private Instant nextCheckAt;

    private @Nullable Instant lastCheckedAt;

    @Embedded
    @AttributeOverride(name = "currency", column = @Column(name = "last_currency"))
    @AttributeOverride(name = "initialMinor", column = @Column(name = "last_initial_minor"))
    @AttributeOverride(name = "finalMinor", column = @Column(name = "last_final_minor"))
    @AttributeOverride(name = "discountPercent", column = @Column(name = "last_discount_percent"))
    private @Nullable Price lastPrice;

    private int consecutiveFailures;

    protected PriceTracker() {
    }

    /**
     * @param countryCode  two upper-case letters, for example "LK"
     * @param firstCheckAt when the scheduler should first check this game
     */
    public PriceTracker(Game game, String countryCode, Instant firstCheckAt) {
        this.game = game;
        this.countryCode = countryCode;
        this.status = Status.ACTIVE;
        this.nextCheckAt = firstCheckAt;
    }

    /** Starts checking again a tracker nobody was watching. Its schedule is set by the next recordCheck. */
    public void activate() {
        this.status = Status.ACTIVE;
    }

    /** Stops checking: nobody watches this game in this country any more. Its history is kept. */
    public void markIdle() {
        this.status = Status.IDLE;
    }

    /**
     * Records a successful check.
     *
     * @param price null if the store showed no price
     */
    public void recordCheck(@Nullable Price price, Instant checkedAt, Instant nextCheckAt) {
        this.lastPrice = price;
        this.lastCheckedAt = checkedAt;
        this.nextCheckAt = nextCheckAt;
        this.consecutiveFailures = 0;
    }

    /** Records a check that failed because the store didn't answer. */
    public void recordFailure(Instant nextCheckAt) {
        this.consecutiveFailures++;
        this.nextCheckAt = nextCheckAt;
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

    public Status getStatus() {
        return status;
    }

    public Instant getNextCheckAt() {
        return nextCheckAt;
    }

    /** Null until the first successful check. */
    public @Nullable Instant getLastCheckedAt() {
        return lastCheckedAt;
    }

    /** Null before the first check, or if the store showed no price at the last one. */
    public @Nullable Price getLastPrice() {
        return lastPrice;
    }

    public int getConsecutiveFailures() {
        return consecutiveFailures;
    }
}
