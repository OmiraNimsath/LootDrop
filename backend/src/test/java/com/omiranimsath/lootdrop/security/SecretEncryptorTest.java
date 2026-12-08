package com.omiranimsath.lootdrop.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;
import static org.assertj.core.api.Assertions.assertThatIllegalStateException;

import com.omiranimsath.lootdrop.support.TestEncryption;
import java.util.Base64;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class SecretEncryptorTest {

    private static final String WEBHOOK = "https://discord.com/api/webhooks/123456789/secret-token_abc";
    private static final String CONTEXT = "app_user:7:discord_webhook";

    private final SecretEncryptor encryptor = TestEncryption.encryptor();

    @Test
    void decryptsWhatItEncrypted() {
        String stored = encryptor.encrypt(WEBHOOK, CONTEXT);

        assertThat(stored).startsWith("v1:").doesNotContain("discord").doesNotContain("secret-token");
        assertThat(encryptor.decrypt(stored, CONTEXT)).isEqualTo(WEBHOOK);
    }

    @Test
    void theSameTextEncryptsDifferentlyEachTime() {
        // A fresh random nonce each time, so two users with the same webhook can't be spotted.
        assertThat(encryptor.encrypt(WEBHOOK, CONTEXT)).isNotEqualTo(encryptor.encrypt(WEBHOOK, CONTEXT));
    }

    @Test
    void theStoredFormPassesTheDatabaseCheck() {
        // The same pattern as app_user_discord_webhook_enc_check in V4.
        assertThat(encryptor.encrypt(WEBHOOK, CONTEXT)).matches("^v[0-9]+:[A-Za-z0-9+/]+=*$");
    }

    @Test
    void aValueCopiedToAnotherAccountCannotBeDecrypted() {
        String stored = encryptor.encrypt(WEBHOOK, CONTEXT);

        assertThatIllegalStateException().isThrownBy(() -> encryptor.decrypt(stored, "app_user:8:discord_webhook"));
    }

    @Test
    void aChangedValueIsDetected() {
        byte[] bytes = Base64.getDecoder().decode(encryptor.encrypt(WEBHOOK, CONTEXT).substring(3));
        bytes[bytes.length - 1] ^= 1; // flip one bit
        String tampered = "v1:" + Base64.getEncoder().encodeToString(bytes);

        assertThatIllegalStateException().isThrownBy(() -> encryptor.decrypt(tampered, CONTEXT));
    }

    @Test
    void anotherKeyCannotDecrypt() {
        String stored = encryptor.encrypt(WEBHOOK, CONTEXT);
        SecretEncryptor otherKey = new SecretEncryptor(
                new EncryptionProperties(Base64.getEncoder().encodeToString(new byte[32])));

        assertThatIllegalStateException().isThrownBy(() -> otherKey.decrypt(stored, CONTEXT));
    }

    @Test
    void anUnknownFormatIsRejected() {
        assertThatIllegalStateException().isThrownBy(() -> encryptor.decrypt(WEBHOOK, CONTEXT));
    }

    @Test
    void aTruncatedValueIsRejectedLikeAnyOtherBadValue() {
        // "v1:" with 5 bytes: shorter than the nonce and the authentication tag together.
        assertThatIllegalStateException().isThrownBy(() -> encryptor.decrypt("v1:c2hvcnQ=", CONTEXT))
                .withMessage("Encrypted value is too short");
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "  ", "not base64!", "c2hvcnQ=" /* "short": 5 bytes */})
    void aMissingOrWrongSizeKeyStopsStartupWithAHint(String key) {
        assertThatIllegalArgumentException().isThrownBy(() -> new EncryptionProperties(key))
                .withMessageContaining("LOOTDROP_ENCRYPTION_KEY")
                .withMessageContaining("openssl rand -base64 32");
    }

    @Test
    void aNullKeyStopsStartupToo() {
        assertThatIllegalArgumentException().isThrownBy(() -> new EncryptionProperties(null));
    }
}
