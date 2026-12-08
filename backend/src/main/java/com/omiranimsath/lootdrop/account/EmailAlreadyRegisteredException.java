package com.omiranimsath.lootdrop.account;

/** Someone tried to register with an email that already has an account. */
public class EmailAlreadyRegisteredException extends RuntimeException {

    public EmailAlreadyRegisteredException() {
        super("An account with this email already exists");
    }
}
