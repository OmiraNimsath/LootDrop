package com.omiranimsath.lootdrop.alert;

import static org.assertj.core.api.Assertions.assertThat;

import com.omiranimsath.lootdrop.alert.AlertMessage.Detail;
import java.net.URI;
import java.time.Duration;
import java.util.List;
import org.junit.jupiter.api.Test;

class EmailNotifierTest {

    private String to;
    private String subject;
    private String text;
    private String html;

    private final EmailNotifier notifier = new EmailNotifier((to, subject, text, html) -> {
        this.to = to;
        this.subject = subject;
        this.text = text;
        this.html = html;
    }, new NotificationProperties(5, 100, Duration.ofMinutes(30), URI.create("https://lootdrop.example"),
            URI.create("https://discord.com"), Duration.ofMinutes(1),
            new NotificationProperties.Mail("smtp", "alerts@lootdrop.example")));

    @Test
    void sendsTheSameFactsAsTheDiscordEmbedInTextAndHtml() {
        notifier.send("ann@example.com", new AlertMessage("Hades is 50% off", "Now USD 12.49 (was USD 24.99).",
                List.of(new Detail("Was", "USD 24.99"), new Detail("Now", "USD 12.49"), new Detail("Discount", "50% off"),
                        new Detail("Lowest tracked", "USD 9.99")),
                "https://lootdrop.example/games/42", "https://store.steampowered.com/app/1145360/", null));

        assertThat(to).isEqualTo("ann@example.com");
        assertThat(subject).isEqualTo("Hades is 50% off");
        assertThat(text).contains("Now USD 12.49 (was USD 24.99).", "Was: USD 24.99", "Lowest tracked: USD 9.99",
                "View in LootDrop: https://lootdrop.example/games/42",
                "Store page: https://store.steampowered.com/app/1145360/",
                "https://lootdrop.example/settings");
        assertThat(html).contains(">Hades is 50% off</h2>", ">Lowest tracked</td>", ">USD 9.99</td>",
                "href=\"https://lootdrop.example/games/42\"", "href=\"https://store.steampowered.com/app/1145360/\"",
                "href=\"https://lootdrop.example/settings\"");
    }

    @Test
    void anEpicAlertLinksOnlyToTheStore() {
        String store = "https://store.epicgames.com/en-US/p/strange-antiquities-e37660";
        notifier.send("ann@example.com", new AlertMessage("Strange Antiquities is free on Epic Games", "Now free.",
                List.of(new Detail("Now", "Free")), store, store, null));

        assertThat(text).contains("Store page: " + store).doesNotContain("View in LootDrop");
        assertThat(html).doesNotContain("View in LootDrop");
    }

    @Test
    void escapesHtmlInGameNames() {
        notifier.send("ann@example.com", new AlertMessage("<script>alert(1)</script> is free to keep", "Claim it.",
                List.of(new Detail("Now", "<b>Free</b>")), null, null, null));

        assertThat(html).doesNotContain("<script>", "<b>")
                .contains("&lt;script&gt;alert(1)&lt;/script&gt;", "&lt;b&gt;Free&lt;/b&gt;");
    }
}
