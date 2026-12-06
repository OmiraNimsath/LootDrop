package com.omiranimsath.lootdrop.alert;

import org.jspecify.annotations.Nullable;

/**
 * An alert ready to send: the same content for email and Discord.
 *
 * @param link the LootDrop game page, or the store page when there is none
 */
public record AlertMessage(String title, String text, @Nullable String link, @Nullable String storeUrl,
        @Nullable String imageUrl) {
}
