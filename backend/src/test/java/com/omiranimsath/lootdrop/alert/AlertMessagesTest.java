package com.omiranimsath.lootdrop.alert;

import static org.assertj.core.api.Assertions.assertThat;

import com.omiranimsath.lootdrop.store.Price;
import java.net.URI;
import java.time.Duration;
import org.junit.jupiter.api.Test;

class AlertMessagesTest {

    private final AlertMessages messages = new AlertMessages(new NotificationProperties(5, 100, Duration.ofMinutes(30),
            URI.create("https://lootdrop.example"), URI.create("https://discord.com"), Duration.ofMinutes(1),
            new NotificationProperties.Mail("smtp", "alerts@lootdrop.example")));

    private static AlertPayload payload(Price price) {
        return new AlertPayload(42L, "Hades", "https://store.steampowered.com/app/1145360/",
                "https://cdn.example/hades.jpg", "LK", price, 1500L, "USD", null);
    }

    @Test
    void aDiscountAlertSaysTheNewAndTheOldPrice() {
        AlertMessage message = messages.write(NotificationType.DISCOUNT_STARTED, payload(new Price("USD", 2499, 1249, 50)));

        assertThat(message.title()).isEqualTo("Hades is 50% off");
        assertThat(message.text()).isEqualTo("Now USD 12.49 (was USD 24.99) in the LK store.");
        assertThat(message.link()).isEqualTo("https://lootdrop.example/games/42");
        assertThat(message.storeUrl()).isEqualTo("https://store.steampowered.com/app/1145360/");
    }

    @Test
    void aTargetAlertMentionsTheTarget() {
        AlertMessage message = messages.write(NotificationType.TARGET_REACHED, payload(new Price("USD", 2499, 1499, 40)));

        assertThat(message.title()).isEqualTo("Hades reached your target price");
        assertThat(message.text()).endsWith("Your target was USD 15.00.");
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
                new AlertPayload(42L, "Hades II", null, null, "LK", null, null, null, null));

        assertThat(message.title()).isEqualTo("Hades II is out now");
        assertThat(message.text()).isEmpty();
    }

    @Test
    void moneyUsesEachCurrencysOwnDecimals() {
        assertThat(AlertMessages.money("USD", 1499)).isEqualTo("USD 14.99");
        assertThat(AlertMessages.money("JPY", 1500)).isEqualTo("JPY 1500");
        assertThat(AlertMessages.money("KWD", 1500)).isEqualTo("KWD 1.500");
        assertThat(AlertMessages.money("XYZ", 1500)).isEqualTo("XYZ 15.00");
    }
}
