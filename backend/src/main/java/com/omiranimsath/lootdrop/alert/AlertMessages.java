package com.omiranimsath.lootdrop.alert;

import com.omiranimsath.lootdrop.store.Price;
import java.math.BigDecimal;
import java.util.Currency;
import org.springframework.stereotype.Component;

/** Writes the words of each kind of alert. */
@Component
public class AlertMessages {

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
        StringBuilder text = new StringBuilder();
        if (price != null) {
            text.append("Now ").append(money(price.currency(), price.finalMinor()));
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
        if (type == NotificationType.FREE_TO_KEEP || type == NotificationType.EPIC_FREE_GAME) {
            text.append(text.isEmpty() ? "" : " ").append("Claim it before the offer ends; it is yours to keep.");
        }
        String link = payload.gameId() == null ? payload.storeUrl()
                : properties.webBaseUrl().resolve("/games/" + payload.gameId()).toString();
        return new AlertMessage(title, text.toString().strip(), link, payload.storeUrl(), payload.imageUrl());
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
