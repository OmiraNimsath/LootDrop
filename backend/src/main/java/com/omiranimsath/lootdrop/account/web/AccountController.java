package com.omiranimsath.lootdrop.account.web;

import com.omiranimsath.lootdrop.account.AccountService;
import com.omiranimsath.lootdrop.account.AppUser;
import com.omiranimsath.lootdrop.account.SignedInUser;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.InsufficientAuthenticationException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.web.authentication.logout.SecurityContextLogoutHandler;
import org.springframework.session.FindByIndexNameSessionRepository;
import org.springframework.session.Session;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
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
    private final FindByIndexNameSessionRepository<? extends Session> sessions;

    AccountController(AccountService accounts, FindByIndexNameSessionRepository<? extends Session> sessions) {
        this.accounts = accounts;
        this.sessions = sessions;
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

    /** Changes settings. Only the fields present in the body change. */
    @PatchMapping("/me")
    ProfileResponse updateSettings(@AuthenticationPrincipal SignedInUser user,
            @Valid @RequestBody UpdateSettingsRequest request) {
        AppUser updated = accounts.updateSettings(user.getUserId(), request.toChange());
        return ProfileResponse.from(updated);
    }

    /**
     * Deletes the account after checking the password, then signs it out everywhere: this
     * session, and every other session stored for the account (phone, other browsers).
     */
    @DeleteMapping("/me")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void deleteAccount(@AuthenticationPrincipal SignedInUser user, @Valid @RequestBody DeleteAccountRequest request,
            Authentication authentication, HttpServletRequest httpRequest, HttpServletResponse httpResponse) {
        String email = accounts.deleteAccount(user.getUserId(), request.password());
        sessions.findByPrincipalName(email).keySet().forEach(sessions::deleteById);
        new SecurityContextLogoutHandler().logout(httpRequest, httpResponse, authentication);
    }
}
