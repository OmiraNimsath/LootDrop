package com.omiranimsath.lootdrop.watch;

import com.omiranimsath.lootdrop.price.PriceTracker;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.time.Instant;
import org.jspecify.annotations.Nullable;

/** A user's watch on one game in one region, through that region's price tracker. */
@Entity
@Table(name = "watch")
public class Watch {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private @Nullable Long id;

    // A plain ID, not a link to AppUser: nothing here needs the user's details.
    @Column(updatable = false)
    private long userId;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(updatable = false)
    private PriceTracker tracker;

    private boolean anyDiscount;

    private @Nullable Integer minDiscountPercent;

    private @Nullable Long targetPriceMinor;

    private @Nullable String targetCurrency;

    private boolean onRelease;

    private boolean freeToKeep;

    private boolean paused;

    @Column(updatable = false)
    private Instant createdAt;

    protected Watch() {
    }

    /** @param targetCurrency the currency of the target price; null when there is no target */
    public Watch(long userId, PriceTracker tracker, WatchRules rules, @Nullable String targetCurrency,
            Instant createdAt) {
        this.userId = userId;
        this.tracker = tracker;
        this.createdAt = createdAt;
        applyRules(rules, targetCurrency);
    }

    /** Replaces all rules. */
    public void changeRules(WatchRules rules, @Nullable String targetCurrency) {
        applyRules(rules, targetCurrency);
    }

    private void applyRules(WatchRules rules, @Nullable String targetCurrency) {
        if ((rules.targetPriceMinor() == null) != (targetCurrency == null)) {
            throw new IllegalArgumentException("A target price needs a currency, and only a target price has one");
        }
        this.anyDiscount = rules.anyDiscount();
        this.minDiscountPercent = rules.minDiscountPercent();
        this.targetPriceMinor = rules.targetPriceMinor();
        this.targetCurrency = targetCurrency;
        this.onRelease = rules.onRelease();
        this.freeToKeep = rules.freeToKeep();
    }

    public void setPaused(boolean paused) {
        this.paused = paused;
    }

    public @Nullable Long getId() {
        return id;
    }

    public long getUserId() {
        return userId;
    }

    public PriceTracker getTracker() {
        return tracker;
    }

    public WatchRules getRules() {
        return new WatchRules(anyDiscount, minDiscountPercent, targetPriceMinor, onRelease, freeToKeep);
    }

    public @Nullable String getTargetCurrency() {
        return targetCurrency;
    }

    public boolean isPaused() {
        return paused;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}
