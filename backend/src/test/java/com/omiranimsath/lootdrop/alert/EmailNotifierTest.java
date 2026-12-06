package com.omiranimsath.lootdrop.alert;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.URI;
import java.time.Duration;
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
    void sendsTextAndHtmlWithTheLinkAndTheSettingsLink() {
        notifier.send("ann@example.com", new AlertMessage("Hades is 50% off", "Now USD 12.49.",
                "https://lootdrop.example/games/42", null, null));

        assertThat(to).isEqualTo("ann@example.com");
        assertThat(subject).isEqualTo("Hades is 50% off");
        assertThat(text).contains("Now USD 12.49.", "https://lootdrop.example/games/42", "https://lootdrop.example/settings");
        assertThat(html).contains("<h2>Hades is 50% off</h2>", "href=\"https://lootdrop.example/games/42\"");
    }

    @Test
    void escapesHtmlInGameNames() {
        notifier.send("ann@example.com", new AlertMessage("<script>alert(1)</script> is free to keep", "Claim it.",
                null, null, null));

        assertThat(html).doesNotContain("<script>").contains("&lt;script&gt;alert(1)&lt;/script&gt;");
    }
}
