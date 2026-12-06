package com.omiranimsath.lootdrop.account;

import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Tells Spring Security how to find an account at sign-in. Spring then checks the password
 * against the stored hash. If no account has that email, Spring answers "bad credentials",
 * exactly as for a wrong password, and still spends the time of a hash check, so the response
 * doesn't reveal which emails are registered.
 */
@Service
class AppUserDetailsService implements UserDetailsService {

    private final AppUserRepository users;

    AppUserDetailsService(AppUserRepository users) {
        this.users = users;
    }

    @Override
    @Transactional(readOnly = true)
    public UserDetails loadUserByUsername(String email) {
        return users.findByEmail(AppUser.normalizeEmail(email))
                .map(SignedInUser::new)
                .orElseThrow(() -> new UsernameNotFoundException("No account with that email"));
    }
}
