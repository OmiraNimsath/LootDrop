package com.omiranimsath.lootdrop.alert;

import org.springframework.stereotype.Component;
import org.springframework.web.util.HtmlUtils;

/** Turns an alert into a plain-text and an HTML email. */
@Component
public class EmailNotifier {

    private final MailTransport transport;
    private final NotificationProperties properties;

    public EmailNotifier(MailTransport transport, NotificationProperties properties) {
        this.transport = transport;
        this.properties = properties;
    }

    public void send(String to, AlertMessage message) {
        StringBuilder text = new StringBuilder(message.text());
        if (message.link() != null) {
            text.append("\n\n").append(message.link());
        }
        text.append("\n\nYou get this email because email alerts are on in your LootDrop settings: ")
                .append(properties.webBaseUrl().resolve("/settings"));

        // Every value is escaped: game names come from the store, not from us.
        StringBuilder html = new StringBuilder()
                .append("<div style=\"font-family:system-ui,sans-serif;max-width:560px\">");
        if (message.imageUrl() != null) {
            html.append("<img src=\"").append(HtmlUtils.htmlEscape(message.imageUrl()))
                    .append("\" alt=\"\" style=\"width:100%;border-radius:8px\">");
        }
        html.append("<h2>").append(HtmlUtils.htmlEscape(message.title())).append("</h2>")
                .append("<p>").append(HtmlUtils.htmlEscape(message.text())).append("</p>");
        if (message.link() != null) {
            html.append("<p><a href=\"").append(HtmlUtils.htmlEscape(message.link())).append("\">View in LootDrop</a></p>");
        }
        html.append("<p style=\"color:#666;font-size:12px\">You get this email because email alerts are on in your ")
                .append("<a href=\"").append(HtmlUtils.htmlEscape(properties.webBaseUrl().resolve("/settings").toString()))
                .append("\">LootDrop settings</a>.</p></div>");

        transport.send(to, message.title(), text.toString(), html.toString());
    }
}
