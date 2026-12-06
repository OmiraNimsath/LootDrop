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
import java.util.Optional;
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

    // Armed: the rule's condition did not hold at the last evaluation, so it may fire when it does.
    private boolean discountArmed = true;

    private boolean targetArmed = true;

    private boolean releaseArmed = true;

    private boolean freeToKeepArmed = true;

    @Column(updatable = false)
    private Instant createdAt;

    protected Watch() {
    }

    /**
     * A new watch. Its rules are armed against the current state, so a deal that is already on
     * shows as active but doesn't send an alert; only later changes do.
     *
     * @param targetCurrency the currency of the target price; null when there is no target
     */
    public Watch(long userId, PriceTracker tracker, WatchRules rules, @Nullable String targetCurrency,
            Instant createdAt) {
        this.userId = userId;
        this.tracker = tracker;
        this.createdAt = createdAt;
        applyRules(rules, targetCurrency);
        arm(MarketState.of(tracker));
    }

    /** Replaces all rules, and arms them against the current state like a new watch. */
    public void changeRules(WatchRules rules, @Nullable String targetCurrency, MarketState now) {
        applyRules(rules, targetCurrency);
        arm(now);
    }

    /**
     * Evaluates the rules against a new state: a rule whose condition starts to hold while armed
     * fires and disarms; a rule whose condition no longer holds re-arms. A paused watch updates
     * its rules the same way but fires nothing, so resuming it doesn't alert for a deal that
     * started during the pause.
     *
     * @return the alert to send, if any: at most one per evaluation, the first in {@link WatchAlert} order
     */
    public Optional<WatchAlert> evaluate(MarketState state) {
        WatchRules rules = getRules();
        boolean freeToKeep = AlertConditions.freeToKeep(rules, state);
        boolean released = AlertConditions.released(rules, state);
        boolean target = AlertConditions.target(rules, targetCurrency, state);
        boolean discount = AlertConditions.discount(rules, state);

        WatchAlert fired = null;
        if (freeToKeep && freeToKeepArmed) {
            fired = WatchAlert.FREE_TO_KEEP;
        } else if (released && releaseArmed) {
            fired = WatchAlert.RELEASED;
        } else if (target && targetArmed) {
            fired = WatchAlert.TARGET_REACHED;
        } else if (discount && discountArmed) {
            fired = WatchAlert.DISCOUNT_STARTED;
        }
        // Every rule whose condition holds disarms, including ones outranked this time, so a
        // 100%-off promotion sends one alert, not three.
        setArmed(freeToKeep, released, target, discount);
        return paused ? Optional.empty() : Optional.ofNullable(fired);
    }

    /** Shown as "Deal active" in the watchlist: a rule's condition holds right now. */
    public boolean isDealActive(MarketState state) {
        WatchRules rules = getRules();
        return AlertConditions.freeToKeep(rules, state) || AlertConditions.target(rules, targetCurrency, state)
                || AlertConditions.discount(rules, state);
    }

    private void arm(MarketState state) {
        WatchRules rules = getRules();
        setArmed(AlertConditions.freeToKeep(rules, state), AlertConditions.released(rules, state),
                AlertConditions.target(rules, targetCurrency, state), AlertConditions.discount(rules, state));
    }

    private void setArmed(boolean freeToKeepHolds, boolean releasedHolds, boolean targetHolds, boolean discountHolds) {
        this.freeToKeepArmed = !freeToKeepHolds;
        this.releaseArmed = !releasedHolds;
        this.targetArmed = !targetHolds;
        this.discountArmed = !discountHolds;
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
