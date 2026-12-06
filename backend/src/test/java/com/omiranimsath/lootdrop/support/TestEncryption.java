package com.omiranimsath.lootdrop.support;

import com.omiranimsath.lootdrop.security.EncryptionProperties;
import com.omiranimsath.lootdrop.security.SecretEncryptor;

/** The throwaway key tests use, the same one as in src/test/resources/config/application.yml. */
public final class TestEncryption {

    public static final String KEY = "ufpnfHrIwMYdtKENsgm+TiYqAVjxqGB+ZGK+87xt5no=";

    private TestEncryption() {
    }

    public static SecretEncryptor encryptor() {
        return new SecretEncryptor(new EncryptionProperties(KEY));
    }
}
