package com.omiranimsath.lootdrop.account;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.omiranimsath.lootdrop.game.GameProperties;
import java.time.Duration;
import java.time.Instant;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

class RegionResolverTest {

    private final AppUserRepository users = mock(AppUserRepository.class);
    private final RegionResolver regions = new RegionResolver(users,
            new GameProperties("LK", Duration.ofMinutes(10), Duration.ofHours(1)));

    private static AppUser user(long id, String country) {
        AppUser user = new AppUser("ana@example.com", "{bcrypt}hash", "Ana", country, Instant.EPOCH);
        ReflectionTestUtils.setField(user, "id", id);
        return user;
    }

    @Test
    void visitorsGetTheDefaultRegion() {
        assertThat(regions.regionFor(null)).isEqualTo("LK");
    }

    @Test
    void aSignedInUserGetsTheRegionFromTheirSettings() {
        AppUser ana = user(7, "LK");
        SignedInUser signedIn = new SignedInUser(ana);
        // Changed after sign-in: the database wins over what the session remembers.
        when(users.findById(7L)).thenReturn(Optional.of(user(7, "US")));

        assertThat(regions.regionFor(signedIn)).isEqualTo("US");
    }

    @Test
    void aDeletedAccountFallsBackToTheDefault() {
        SignedInUser signedIn = new SignedInUser(user(7, "US"));
        when(users.findById(7L)).thenReturn(Optional.empty());

        assertThat(regions.regionFor(signedIn)).isEqualTo("LK");
    }
}
