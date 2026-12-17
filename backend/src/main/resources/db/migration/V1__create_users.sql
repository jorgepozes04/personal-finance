CREATE TABLE users (
    id            uuid PRIMARY KEY      DEFAULT gen_random_uuid(),
    name          varchar(120) NOT NULL,
    email         varchar(254) NOT NULL,
    password_hash varchar(255) NOT NULL,
    created_at    timestamptz  NOT NULL DEFAULT now()
);

CREATE UNIQUE INDEX users_email_lower_key ON users (lower(email));
