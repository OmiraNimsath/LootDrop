package com.omiranimsath.lootdrop.security;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.util.Base64;
import javax.crypto.Cipher;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.stereotype.Component;

/**
 * Encrypts short secrets, such as Discord webhook URLs, before they are stored in the database,
 * so a leaked database backup doesn't leak them.
 *
 * <p>It uses AES-256-GCM, which both hides the text and detects any change to it. Each value
 * gets a fresh random 12-byte nonce, so the same URL encrypts differently every time. The
 * stored form is {@code v1:} followed by Base64 of the nonce and the ciphertext; the version
 * leaves room to change the algorithm or key later.
 *
 * <p>The {@code context} is authenticated but not stored. Encrypting with, for example, the
 * owner's user ID means an encrypted value copied into another user's row fails to decrypt.
 */
@Component
public class SecretEncryptor {

    private static final String VERSION_PREFIX = "v1:";
    private static final String ALGORITHM = "AES/GCM/NoPadding";
    private static final int NONCE_BYTES = 12;
    private static final int TAG_BITS = 128;

    private final SecretKey key;
    private final SecureRandom random = new SecureRandom();

    public SecretEncryptor(EncryptionProperties properties) {
        this.key = new SecretKeySpec(properties.keyBytes(), "AES");
    }

    public String encrypt(String plaintext, String context) {
        byte[] nonce = new byte[NONCE_BYTES];
        random.nextBytes(nonce);
        byte[] ciphertext = run(Cipher.ENCRYPT_MODE, nonce, context, plaintext.getBytes(StandardCharsets.UTF_8));
        byte[] stored = ByteBuffer.allocate(NONCE_BYTES + ciphertext.length).put(nonce).put(ciphertext).array();
        return VERSION_PREFIX + Base64.getEncoder().encodeToString(stored);
    }

    /** @throws IllegalStateException if the value was changed, or was encrypted with another key or context */
    public String decrypt(String stored, String context) {
        if (!stored.startsWith(VERSION_PREFIX)) {
            throw new IllegalStateException("Unknown encrypted value format");
        }
        byte[] bytes = Base64.getDecoder().decode(stored.substring(VERSION_PREFIX.length()));
        if (bytes.length < NONCE_BYTES + TAG_BITS / 8) {
            throw new IllegalStateException("Encrypted value is too short");
        }
        byte[] nonce = new byte[NONCE_BYTES];
        byte[] ciphertext = new byte[bytes.length - NONCE_BYTES];
        ByteBuffer.wrap(bytes).get(nonce).get(ciphertext);
        return new String(run(Cipher.DECRYPT_MODE, nonce, context, ciphertext), StandardCharsets.UTF_8);
    }

    private byte[] run(int mode, byte[] nonce, String context, byte[] input) {
        try {
            Cipher cipher = Cipher.getInstance(ALGORITHM);
            cipher.init(mode, key, new GCMParameterSpec(TAG_BITS, nonce));
            cipher.updateAAD(context.getBytes(StandardCharsets.UTF_8));
            return cipher.doFinal(input);
        } catch (GeneralSecurityException e) {
            // Never include the input: it may be the secret itself.
            throw new IllegalStateException("Could not " + (mode == Cipher.ENCRYPT_MODE ? "encrypt" : "decrypt")
                    + " the value", e);
        }
    }
}
