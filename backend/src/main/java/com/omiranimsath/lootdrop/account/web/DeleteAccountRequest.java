package com.omiranimsath.lootdrop.account.web;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Body of {@code DELETE /api/me}: the current password, to confirm. */
public record DeleteAccountRequest(@NotBlank @Size(max = 72) String password) {

    @Override
    public String toString() {
        return "DeleteAccountRequest[password=(hidden)]";
    }
}
