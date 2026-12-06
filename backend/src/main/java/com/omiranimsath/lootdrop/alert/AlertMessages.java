package com.omiranimsath.lootdrop.alert;

import com.omiranimsath.lootdrop.alert.AlertMessage.Detail;
import com.omiranimsath.lootdrop.store.Price;
import java.math.BigDecimal;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Currency;
import java.util.List;
import java.util.Locale;
import org.springframework.stereotype.Component;

/** Writes the words of each kind of alert. */
@Component
public class AlertMessages {

    /** In UTC, said so: one email goes to users in many time zones. */
    private static final DateTimeFormatter END_TIME =
            DateTimeFormatter.ofPattern("d MMM yyyy, HH:mm 'UTC'", Locale.ENGLISH).withZone(ZoneOffset.UTC);

    private final NotificationProperties properties;

    public AlertMessages(NotificationProperties properties) {
        this.properties = properties;
    }

    public AlertMessage write(NotificationType type, AlertPayload payload) {
        String name = payload.gameName();
        Price price = payload.price();
        String title = switch (type) {
            case DISCOUNT_STARTED -> name + " is " + (price == null ? "on sale" : price.discountPercent() + "% off");
            case TARGET_REACHED -> name + " reached your target price";
            case FREE_TO_KEEP -> name + " is free to keep";
            case RELEASED -> name + " is out now";
            case EPIC_FREE_GAME -> name + " is free on Epic Games";
        };
        boolean freeGame = type == NotificationType.FREE_TO_KEEP || type == NotificationType.EPIC_FREE_GAME;
        StringBuilder text = new StringBuilder();
        if (price != null) {
            text.append("Now ").append(price.finalMinor() == 0 ? "free" : money(price.currency(), price.finalMinor()));
            if (price.discountPercent() > 0) {
                text.append(" (was ").append(money(price.currency(), price.initialMinor())).append(")");
            }
            if (payload.countryCode() != null) {
                text.append(" in the ").append(payload.countryCode()).append(" store");
            }
            text.append('.');
        }
        if (type == NotificationType.TARGET_REACHED && payload.targetPriceMinor() != null && payload.targetCurrency() != null) {
            text.append(" Your target was ").append(money(payload.targetCurrency(), payload.targetPriceMinor())).append('.');
        }
        if (freeGame) {
            text.append(text.isEmpty() ? "" : " ").append(payload.endsAt() == null
                    ? "Claim it before the offer ends; it is yours to keep."
                    : "Free until " + END_TIME.format(payload.endsAt()) + "; claim it before then and it is yours to keep.");
        }
        String link = payload.gameId() == null ? payload.storeUrl()
                : properties.webBaseUrl().resolve("/games/" + payload.gameId()).toString();
        return new AlertMessage(title, text.toString().strip(), details(type, payload, freeGame), link,
                payload.storeUrl(), payload.imageUrl());
    }

    /** Was, Now, Discount and Lowest tracked, as the brief's Discord embed shows them, plus the target or end time. */
    private static List<Detail> details(NotificationType type, AlertPayload payload, boolean freeGame) {
        List<Detail> details = new ArrayList<>();
        Price price = payload.price();
        if (price != null) {
            if (price.discountPercent() > 0) {
                details.add(new Detail("Was", money(price.currency(), price.initialMinor())));
            }
            details.add(new Detail("Now", amount(price.currency(), price.finalMinor())));
            if (price.discountPercent() > 0) {
                details.add(new Detail("Discount", price.discountPercent() + "% off"));
            }
        } else if (freeGame) {
            details.add(new Detail("Now", "Free"));
        }
        Price lowest = payload.lowestPrice();
        if (price != null && lowest != null && lowest.currency().equals(price.currency())) {
            String value = amount(lowest.currency(), lowest.finalMinor());
            // The current price is part of the history, so it can be the lowest itself.
            details.add(new Detail("Lowest tracked", price.finalMinor() <= lowest.finalMinor() ? value + " (now)" : value));
        }
        if (type == NotificationType.TARGET_REACHED && payload.targetPriceMinor() != null && payload.targetCurrency() != null) {
            details.add(new Detail("Your target", money(payload.targetCurrency(), payload.targetPriceMinor())));
        }
        if (freeGame && payload.endsAt() != null) {
            details.add(new Detail("Free until", END_TIME.format(payload.endsAt())));
        }
        return List.copyOf(details);
    }

    /** "Free" for 0, otherwise the amount with its currency. */
    private static String amount(String currency, long minor) {
        return minor == 0 ? "Free" : money(currency, minor);
    }

    /** For example "USD 14.99", using the currency's own number of decimal places. */
    static String money(String currency, long minor) {
        int digits = fractionDigits(currency);
        return currency + " " + BigDecimal.valueOf(minor).movePointLeft(digits).toPlainString();
    }

    private static int fractionDigits(String currency) {
        try {
            return Math.max(Currency.getInstance(currency).getDefaultFractionDigits(), 0);
        } catch (IllegalArgumentException unknown) {
            return 2;
        }
    }

}
