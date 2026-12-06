package com.omiranimsath.lootdrop.account;

import com.omiranimsath.lootdrop.game.GameProperties;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/** Which country's prices to show: the signed-in user's region, or the default for visitors. */
@Component
public class RegionResolver {

    private final AppUserRepository users;
    private final String defaultCountry;

    public RegionResolver(AppUserRepository users, GameProperties games) {
        this.users = users;
        this.defaultCountry = games.defaultCountry();
    }

    /**
     * Read from the database each time, not from the session, so a change in settings applies at
     * once. It is a lookup by primary key, so it is cheap.
     */
    @Transactional(readOnly = true)
    public String regionFor(@Nullable SignedInUser user) {
        if (user == null) {
            return defaultCountry;
        }
        return users.findById(user.getUserId()).map(AppUser::getCountryCode).orElse(defaultCountry);
    }
}
