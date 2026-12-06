package com.omiranimsath.lootdrop.account;

/** The password given to confirm a sensitive action, such as deleting the account, was wrong. */
public class WrongPasswordException extends RuntimeException {

    public WrongPasswordException() {
        super("The password is incorrect");
    }
}
