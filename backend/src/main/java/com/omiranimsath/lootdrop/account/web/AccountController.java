package com.omiranimsath.lootdrop.account.web;

import com.omiranimsath.lootdrop.account.AccountService;
import com.omiranimsath.lootdrop.account.SignedInUser;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.InsufficientAuthenticationException;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * Registration and the signed-in user's profile. Signing in and out are handled by Spring
 * Security itself ({@code POST /api/auth/login} and {@code /api/auth/logout}); see SecurityConfig.
 */
@RestController
class AccountController {

    private final AccountService accounts;

    AccountController(AccountService accounts) {
        this.accounts = accounts;
    }

    /** Creates an account. The user signs in with it afterwards. */
    @PostMapping("/auth/register")
    @ResponseStatus(HttpStatus.CREATED)
    ProfileResponse register(@Valid @RequestBody RegisterRequest request) {
        return ProfileResponse.from(accounts.register(request.email(), request.password(), request.displayName()));
    }

    @GetMapping("/me")
    ProfileResponse me(@AuthenticationPrincipal SignedInUser user) {
        return accounts.find(user.getUserId())
                .map(ProfileResponse::from)
                // The account was deleted while this session was still open.
                .orElseThrow(() -> new InsufficientAuthenticationException("The account no longer exists"));
    }
}
