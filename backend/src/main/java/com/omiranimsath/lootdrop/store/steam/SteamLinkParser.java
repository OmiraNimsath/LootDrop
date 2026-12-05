package com.omiranimsath.lootdrop.store.steam;

import java.net.URI;
import java.net.URISyntaxException;
import java.util.OptionalLong;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.jspecify.annotations.Nullable;

/**
 * Turns what a user pastes into a Steam app ID. Accepted inputs:
 * <ul>
 *   <li>a bare app ID, for example {@code 1245620};</li>
 *   <li>a store link, {@code https://store.steampowered.com/app/1245620/...}, with any trailing
 *       slug, query string or fragment.</li>
 * </ul>
 * Anything else is rejected. The URL is parsed with {@link URI} and the host compared exactly,
 * so look-alike hosts such as {@code store.steampowered.com.evil.example} do not match.
 */
public final class SteamLinkParser {

    private static final String STORE_HOST = "store.steampowered.com";

    /** Steam app IDs are unsigned 32-bit numbers. */
    private static final long MAX_APP_ID = 4_294_967_295L;

    private static final Pattern BARE_ID = Pattern.compile("\\d{1,10}");
    private static final Pattern APP_PATH = Pattern.compile("^/app/(\\d{1,10})(/.*)?$");

    private SteamLinkParser() {
    }

    public static OptionalLong parseAppId(@Nullable String input) {
        if (input == null || input.isBlank()) {
            return OptionalLong.empty();
        }
        String trimmed = input.strip();

        if (BARE_ID.matcher(trimmed).matches()) {
            return validAppId(trimmed);
        }
        return parseStoreLink(trimmed);
    }

    private static OptionalLong parseStoreLink(String text) {
        URI uri;
        try {
            uri = new URI(text);
        } catch (URISyntaxException e) {
            return OptionalLong.empty();
        }

        boolean webScheme = "https".equalsIgnoreCase(uri.getScheme()) || "http".equalsIgnoreCase(uri.getScheme());
        boolean storeHost = STORE_HOST.equalsIgnoreCase(uri.getHost());
        boolean plainAuthority = uri.getUserInfo() == null && uri.getPort() == -1;
        if (!webScheme || !storeHost || !plainAuthority || uri.getPath() == null) {
            return OptionalLong.empty();
        }

        Matcher path = APP_PATH.matcher(uri.getPath());
        return path.matches() ? validAppId(path.group(1)) : OptionalLong.empty();
    }

    private static OptionalLong validAppId(String digits) {
        long appId = Long.parseLong(digits); // safe: at most 10 digits
        return appId >= 1 && appId <= MAX_APP_ID ? OptionalLong.of(appId) : OptionalLong.empty();
    }
}
