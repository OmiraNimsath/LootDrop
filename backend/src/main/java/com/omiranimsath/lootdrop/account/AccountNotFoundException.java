package com.omiranimsath.lootdrop.account;

/** The signed-in account no longer exists, for example because it was deleted on another device. */
public class AccountNotFoundException extends RuntimeException {

    public AccountNotFoundException() {
        super("The account no longer exists");
    }
}
