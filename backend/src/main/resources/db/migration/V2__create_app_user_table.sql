-- User accounts. Named app_user because "user" is a reserved word in PostgreSQL.

CREATE TABLE app_user (
    id            bigint       GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    -- Stored trimmed and lower-cased, so the unique constraint also stops "Ana@x.com" next to "ana@x.com".
    -- 254 characters is the longest address that fits in an SMTP command.
    email         varchar(254) NOT NULL,
    -- A one-way hash with its algorithm as a prefix, for example "{bcrypt}$2a$10$...". Never the password.
    password_hash text         NOT NULL,
    display_name  varchar(50)  NOT NULL,
    -- Region for prices, ISO 3166 (for example "LK").
    country_code  varchar(2)   NOT NULL,
    email_alerts  boolean      NOT NULL,
    epic_alerts   boolean      NOT NULL,
    created_at    timestamptz  NOT NULL,

    CONSTRAINT app_user_email_key UNIQUE (email),
    CONSTRAINT app_user_email_check CHECK (email LIKE '_%@_%' AND email !~ '[A-Z]'),
    CONSTRAINT app_user_display_name_check CHECK (display_name <> ''),
    CONSTRAINT app_user_country_code_check CHECK (country_code ~ '^[A-Z]{2}$')
);
