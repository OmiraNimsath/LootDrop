package com.omiranimsath.lootdrop.alert;

import static org.assertj.core.api.Assertions.assertThat;

import com.omiranimsath.lootdrop.alert.AlertMessage.Detail;
import com.omiranimsath.lootdrop.store.Price;
import java.net.URI;
import java.time.Duration;
import java.time.Instant;
import org.junit.jupiter.api.Test;

class AlertMessagesTest {

    private final AlertMessages messages = new AlertMessages(new NotificationProperties(5, 100, Duration.ofMinutes(30),
            URI.create("https://lootdrop.example"), URI.create("https://discord.com"), Duration.ofMinutes(1),
            new NotificationProperties.Mail("smtp", "alerts@lootdrop.example")));

    private static AlertPayload payload(Price price) {
        return new AlertPayload(42L, "Hades", "https://store.steampowered.com/app/1145360/",
                "https://cdn.example/hades.jpg", "LK", price, new Price("USD", 2499, 999, 60), 1500L, "USD", null);
    }

    @Test
    void aDiscountAlertSaysTheNewAndTheOldPrice() {
        AlertMessage message = messages.write(NotificationType.DISCOUNT_STARTED, payload(new Price("USD", 2499, 1249, 50)));

        assertThat(message.title()).isEqualTo("Hades is 50% off");
        assertThat(message.text()).isEqualTo("Now USD 12.49 (was USD 24.99) in the LK store.");
        assertThat(message.link()).isEqualTo("https://lootdrop.example/games/42");
        assertThat(message.storeUrl()).isEqualTo("https://store.steampowered.com/app/1145360/");
        // The brief's Discord fields: Was, Now, Discount, Lowest tracked.
        assertThat(message.details()).containsExactly(new Detail("Was", "USD 24.99"), new Detail("Now", "USD 12.49"),
                new Detail("Discount", "50% off"), new Detail("Lowest tracked", "USD 9.99"));
    }

    @Test
    void aTargetAlertMentionsTheTarget() {
        AlertMessage message = messages.write(NotificationType.TARGET_REACHED, payload(new Price("USD", 2499, 1499, 40)));

        assertThat(message.title()).isEqualTo("Hades reached your target price");
        assertThat(message.text()).endsWith("Your target was USD 15.00.");
        assertThat(message.details()).contains(new Detail("Your target", "USD 15.00"));
    }

    @Test
    void aPriceAtTheLowestEverSaysSo() {
        AlertMessage message = messages.write(NotificationType.DISCOUNT_STARTED, payload(new Price("USD", 2499, 999, 60)));

        assertThat(message.details()).contains(new Detail("Lowest tracked", "USD 9.99 (now)"));
    }

    @Test
    void theLowestPriceIsLeftOutWhenTheCurrencyChanged() {
        AlertMessage message = messages.write(NotificationType.DISCOUNT_STARTED, new AlertPayload(42L, "Hades", null,
                null, "LK", new Price("EUR", 2499, 1249, 50), new Price("USD", 2499, 999, 60), null, null, null));

        assertThat(message.details()).extracting(Detail::label).containsExactly("Was", "Now", "Discount");
    }

    @Test
    void aFreeToKeepAlertSaysToClaimIt() {
        AlertMessage message = messages.write(NotificationType.FREE_TO_KEEP, payload(new Price("USD", 2499, 0, 100)));

        assertThat(message.title()).isEqualTo("Hades is free to keep");
        assertThat(message.text()).contains("Claim it before the offer ends");
    }

    @Test
    void aReleaseWithoutAPriceStillReads() {
        AlertMessage message = messages.write(NotificationType.RELEASED,
                new AlertPayload(42L, "Hades II", null, null, "LK", null, null, null, null, null));

        assertThat(message.title()).isEqualTo("Hades II is out now");
        assertThat(message.text()).isEmpty();
        assertThat(message.details()).isEmpty();
    }

    @Test
    void anEpicAlertSaysWhenTheOfferEndsInUtc() {
        AlertMessage message = messages.write(NotificationType.EPIC_FREE_GAME, new AlertPayload(null,
                "Strange Antiquities", "https://store.epicgames.com/en-US/p/strange-antiquities-e37660", null, "LK",
                new Price("USD", 839, 0, 100), null, null, null, Instant.parse("2026-12-10T16:00:00Z")));

        assertThat(message.title()).isEqualTo("Strange Antiquities is free on Epic Games");
        assertThat(message.text()).isEqualTo("Now free (was USD 8.39) in the LK store. "
                + "Free until 10 Dec 2026, 16:00 UTC; claim it before then and it is yours to keep.");
        // No LootDrop game page for Epic games: the link goes to the store.
        assertThat(message.link()).isEqualTo("https://store.epicgames.com/en-US/p/strange-antiquities-e37660");
        assertThat(message.details()).containsExactly(new Detail("Was", "USD 8.39"), new Detail("Now", "Free"),
                new Detail("Discount", "100% off"), new Detail("Free until", "10 Dec 2026, 16:00 UTC"));
    }

    @Test
    void moneyUsesEachCurrencysOwnDecimals() {
        assertThat(AlertMessages.money("USD", 1499)).isEqualTo("USD 14.99");
        assertThat(AlertMessages.money("JPY", 1500)).isEqualTo("JPY 1500");
        assertThat(AlertMessages.money("KWD", 1500)).isEqualTo("KWD 1.500");
        assertThat(AlertMessages.money("XYZ", 1500)).isEqualTo("XYZ 15.00");
    }
}
