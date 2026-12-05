package com.omiranimsath.lootdrop.store.steam;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

class SteamLinkParserTest {

    @ParameterizedTest(name = "[{index}] {0}")
    @CsvSource(delimiter = '|', textBlock = """
            1245620                                                                    | 1245620
            '  1245620  '                                                              | 1245620
            0730                                                                       | 730
            4294967295                                                                 | 4294967295
            https://store.steampowered.com/app/1245620/ELDEN_RING/                     | 1245620
            https://store.steampowered.com/app/1245620                                 | 1245620
            https://store.steampowered.com/app/1245620/                                | 1245620
            https://store.steampowered.com/app/1245620/ELDEN_RING/?snr=1_5_9__205      | 1245620
            https://store.steampowered.com/app/1174180/Red_Dead_Redemption_2/#app_reviews_hash | 1174180
            http://store.steampowered.com/app/730/                                     | 730
            HTTPS://STORE.STEAMPOWERED.COM/app/730                                     | 730
            """)
    void acceptsAppIdsAndStoreLinks(String input, long expectedAppId) {
        assertThat(SteamLinkParser.parseAppId(input)).hasValue(expectedAppId);
    }

    @ParameterizedTest(name = "[{index}] \"{0}\"")
    @NullAndEmptySource
    @ValueSource(strings = {
            "   ",
            "abc",
            "12ab",
            "-5",
            "0",
            "1.5",
            "4294967296",                                          // above the unsigned 32-bit range
            "99999999999",                                         // 11 digits
            "https://store.steampowered.com/sub/12345/",           // a package, not an app
            "https://store.steampowered.com/bundle/232/",          // a bundle
            "https://store.steampowered.com/app/",                 // no ID
            "https://store.steampowered.com/app/abc/",
            "https://store.steampowered.com/apps/1245620",
            "https://steamcommunity.com/app/1245620",              // a different Steam site
            "https://store.steampowered.com.evil.example/app/1245620", // look-alike host
            "https://evil.example/store.steampowered.com/app/1245620",
            "https://user@store.steampowered.com/app/1245620",     // credentials in the URL
            "https://store.steampowered.com:8443/app/1245620",     // unexpected port
            "ftp://store.steampowered.com/app/1245620",
            "store.steampowered.com/app/1245620",                  // no scheme
            "https://store.steampowered.com/app/1245620 extra words",
            "javascript:alert(1)"
    })
    void rejectsEverythingElse(String input) {
        assertThat(SteamLinkParser.parseAppId(input)).isEmpty();
    }

    @Test
    void doesNotThrowOnUnparseableText() {
        assertThat(SteamLinkParser.parseAppId("https://store.steampowered.com/app/%%%")).isEmpty();
    }
}
