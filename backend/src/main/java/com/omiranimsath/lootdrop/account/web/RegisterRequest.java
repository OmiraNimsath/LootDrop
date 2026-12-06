package com.omiranimsath.lootdrop.account.web;

import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.nio.charset.StandardCharsets;

/**
 * Body of {@code POST /api/auth/register}.
 *
 * @param password at least 10 characters. Length matters more than mixing symbols, so there are
 *                 no other rules.
 */
public record RegisterRequest(
        @NotBlank @Email @Size(max = 254) String email,
        @NotNull @Size(min = 10, max = 72) String password,
        @NotBlank @Size(max = 50) String displayName) {

    /** BCrypt reads at most 72 bytes, and Spring's encoder rejects longer input instead of cutting it short. */
    private static final int BCRYPT_MAX_BYTES = 72;

    /**
     * Trims the email and name before they are validated: phone keyboards often add a space
     * after an autocompleted address. The password is kept exactly as typed.
     */
    public RegisterRequest {
        email = email == null ? null : email.strip();
        displayName = displayName == null ? null : displayName.strip();
    }

    @JsonIgnore
    @AssertTrue(message = "password must be at most 72 bytes; some non-English letters take 2 to 4 bytes each")
    public boolean isPasswordShortEnoughToHash() {
        return password == null || password.getBytes(StandardCharsets.UTF_8).length <= BCRYPT_MAX_BYTES;
    }

    /** Hides the password if the request is ever logged or printed. */
    @Override
    public String toString() {
        return "RegisterRequest[email=" + email + ", displayName=" + displayName + "]";
    }
}
