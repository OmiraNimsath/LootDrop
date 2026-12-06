package com.omiranimsath.lootdrop.security;

import java.util.Base64;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * The key for encrypting secrets stored in the database, bound from {@code lootdrop.encryption.key}
 * (environment variable {@code LOOTDROP_ENCRYPTION_KEY}). On AWS it comes from Secrets Manager.
 *
 * @param key 32 random bytes in Base64, an AES-256 key. Generate one with {@code openssl rand -base64 32}.
 */
@ConfigurationProperties("lootdrop.encryption")
public record EncryptionProperties(String key) {

    static final int KEY_BYTES = 32;

    public EncryptionProperties {
        if (key == null || key.isBlank() || decodedLength(key) != KEY_BYTES) {
            throw new IllegalArgumentException("lootdrop.encryption.key (LOOTDROP_ENCRYPTION_KEY) must be "
                    + KEY_BYTES + " random bytes in Base64. Generate one with: openssl rand -base64 32");
        }
    }

    byte[] keyBytes() {
        return Base64.getDecoder().decode(key);
    }

    private static int decodedLength(String key) {
        try {
            return Base64.getDecoder().decode(key).length;
        } catch (IllegalArgumentException notBase64) {
            return -1;
        }
    }
}
