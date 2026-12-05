package com.omiranimsath.lootdrop.game;

import java.time.Duration;
import java.util.Objects;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Settings for looking up games, bound from {@code lootdrop.games.*}.
 *
 * @param defaultCountry  region used for prices until users can choose their own (ISO 3166, e.g. "LK")
 * @param previewCacheTtl how long a game preview (details and price) is reused before asking the store again
 * @param searchCacheTtl  how long search results are reused
 */
@ConfigurationProperties("lootdrop.games")
public record GameProperties(String defaultCountry, Duration previewCacheTtl, Duration searchCacheTtl) {

    public GameProperties {
        Objects.requireNonNull(defaultCountry, "lootdrop.games.default-country");
        Objects.requireNonNull(previewCacheTtl, "lootdrop.games.preview-cache-ttl");
        Objects.requireNonNull(searchCacheTtl, "lootdrop.games.search-cache-ttl");
    }
}
