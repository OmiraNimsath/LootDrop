package com.omiranimsath.lootdrop.alert;

import com.omiranimsath.lootdrop.alert.AlertMessage.Detail;
import org.springframework.stereotype.Component;
import org.springframework.web.util.HtmlUtils;

/**
 * Turns an alert into a plain-text and an HTML email with the same facts as the Discord embed:
 * the sentence, Was, Now, Discount and Lowest tracked, and the links.
 *
 * <p>Email programs ignore stylesheets and most modern CSS, so the HTML uses inline styles and a
 * table, in LootDrop's light-theme colours.
 */
@Component
public class EmailNotifier {

    private static final String ACCENT = "#6d28d9";
    private static final String FG = "#16161d";
    private static final String MUTED = "#55556a";
    private static final String BORDER = "#e4e4ea";

    private final MailTransport transport;
    private final NotificationProperties properties;

    public EmailNotifier(MailTransport transport, NotificationProperties properties) {
        this.transport = transport;
        this.properties = properties;
    }

    public void send(String to, AlertMessage message) {
        String settings = properties.webBaseUrl().resolve("/settings").toString();
        transport.send(to, message.title(), text(message, settings), html(message, settings));
    }

    private static String text(AlertMessage message, String settings) {
        StringBuilder text = new StringBuilder(message.text());
        if (!message.details().isEmpty()) {
            text.append("\n");
            for (Detail detail : message.details()) {
                text.append("\n").append(detail.label()).append(": ").append(detail.value());
            }
        }
        if (message.link() != null && !message.link().equals(message.storeUrl())) {
            text.append("\n\nView in LootDrop: ").append(message.link());
        }
        if (message.storeUrl() != null) {
            text.append(message.link() != null && !message.link().equals(message.storeUrl()) ? "\n" : "\n\n")
                    .append("Store page: ").append(message.storeUrl());
        }
        return text.append("\n\nYou get this email because email alerts are on in your LootDrop settings: ")
                .append(settings).toString();
    }

    /** Every value is escaped: game names come from the store, not from us. */
    private static String html(AlertMessage message, String settings) {
        StringBuilder html = new StringBuilder()
                .append("<div style=\"font-family:system-ui,-apple-system,'Segoe UI',sans-serif;max-width:560px;")
                .append("margin:0 auto;color:").append(FG).append(";line-height:1.5\">")
                .append("<p style=\"margin:0 0 12px;color:").append(ACCENT)
                .append(";font-size:12px;font-weight:600;letter-spacing:.08em;text-transform:uppercase\">LootDrop alert</p>");
        if (message.imageUrl() != null) {
            html.append("<img src=\"").append(escape(message.imageUrl()))
                    .append("\" alt=\"\" width=\"560\" style=\"display:block;width:100%;height:auto;border-radius:14px\">");
        }
        html.append("<h2 style=\"margin:16px 0 8px;font-size:22px\">").append(escape(message.title())).append("</h2>");
        if (!message.text().isEmpty()) {
            html.append("<p style=\"margin:0 0 16px;color:").append(MUTED).append("\">")
                    .append(escape(message.text())).append("</p>");
        }
        if (!message.details().isEmpty()) {
            html.append("<table role=\"presentation\" style=\"width:100%;border-collapse:collapse;margin:0 0 20px\">");
            for (Detail detail : message.details()) {
                html.append("<tr><td style=\"padding:8px 0;border-bottom:1px solid ").append(BORDER).append(";color:")
                        .append(MUTED).append("\">").append(escape(detail.label())).append("</td>")
                        .append("<td style=\"padding:8px 0;border-bottom:1px solid ").append(BORDER)
                        .append(";text-align:right;font-weight:600;font-variant-numeric:tabular-nums\">")
                        .append(escape(detail.value())).append("</td></tr>");
            }
            html.append("</table>");
        }
        html.append("<p style=\"margin:0 0 24px\">");
        if (message.link() != null && !message.link().equals(message.storeUrl())) {
            html.append("<a href=\"").append(escape(message.link())).append("\" style=\"display:inline-block;background:")
                    .append(ACCENT).append(";color:#ffffff;padding:10px 18px;border-radius:10px;")
                    .append("text-decoration:none;font-weight:600;margin-right:12px\">View in LootDrop</a>");
        }
        if (message.storeUrl() != null) {
            html.append("<a href=\"").append(escape(message.storeUrl())).append("\" style=\"color:").append(ACCENT)
                    .append(";font-weight:600\">Open the store page</a>");
        }
        html.append("</p>")
                .append("<p style=\"margin:0;padding-top:16px;border-top:1px solid ").append(BORDER)
                .append(";color:").append(MUTED).append(";font-size:12px\">")
                .append("You get this email because email alerts are on in your ")
                .append("<a href=\"").append(escape(settings)).append("\" style=\"color:").append(MUTED)
                .append("\">LootDrop settings</a>. Turn them off there at any time.</p></div>");
        return html.toString();
    }

    private static String escape(String value) {
        return HtmlUtils.htmlEscape(value);
    }
}
