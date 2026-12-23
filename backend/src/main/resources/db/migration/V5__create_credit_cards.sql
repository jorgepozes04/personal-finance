CREATE TABLE credit_cards (
    id           uuid PRIMARY KEY       DEFAULT gen_random_uuid(),
    user_id      uuid          NOT NULL REFERENCES users (id),
    name         varchar(60)   NOT NULL,
    limit_amount numeric(12,2) NOT NULL CHECK (limit_amount > 0),
    closing_day  integer       NOT NULL CHECK (closing_day BETWEEN 1 AND 31),
    due_day      integer       NOT NULL CHECK (due_day BETWEEN 1 AND 31),
    archived     boolean       NOT NULL DEFAULT false,
    created_at   timestamptz   NOT NULL DEFAULT now(),
    UNIQUE (id, user_id)
);

CREATE UNIQUE INDEX credit_cards_user_name_key ON credit_cards (user_id, lower(name));
