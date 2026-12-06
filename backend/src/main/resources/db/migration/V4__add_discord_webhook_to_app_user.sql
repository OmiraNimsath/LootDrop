-- The user's Discord webhook URL, encrypted by the application with AES-256-GCM (SecretEncryptor).
-- Anyone holding the plain URL can post to that Discord channel, so it is never stored in clear.
-- Null when the user hasn't set one.
ALTER TABLE app_user ADD COLUMN discord_webhook_enc text;

-- Accept only the encrypted format ("v1:..."), so a plain URL can never be saved by mistake.
ALTER TABLE app_user ADD CONSTRAINT app_user_discord_webhook_enc_check
    CHECK (discord_webhook_enc ~ '^v[0-9]+:[A-Za-z0-9+/]+=*$');
