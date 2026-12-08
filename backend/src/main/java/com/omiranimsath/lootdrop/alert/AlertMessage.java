package com.omiranimsath.lootdrop.alert;

import java.util.List;
import org.jspecify.annotations.Nullable;

/**
 * An alert ready to send: the same content for email, Discord and the alerts page.
 *
 * @param text    the alert in one or two sentences, for the alerts page and plain-text email
 * @param details the facts as label and value ("Was", "USD 24.99"), for the Discord embed's
 *                fields and the email's table
 * @param link    the LootDrop game page, or the store page when there is none
 */
public record AlertMessage(String title, String text, List<Detail> details, @Nullable String link,
        @Nullable String storeUrl, @Nullable String imageUrl) {

    public record Detail(String label, String value) {
    }
}
