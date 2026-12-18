CREATE TABLE transactions (
    id          uuid PRIMARY KEY      DEFAULT gen_random_uuid(),
    user_id     uuid          NOT NULL REFERENCES users (id),
    category_id uuid          NOT NULL,
    type        varchar(7)    NOT NULL,
    description varchar(120)  NOT NULL,
    amount      numeric(12,2) NOT NULL CHECK (amount > 0),
    due_on      date          NOT NULL,
    settled_on  date,
    status      varchar(7)    NOT NULL CHECK (status IN ('PENDING', 'SETTLED')),
    created_at  timestamptz   NOT NULL DEFAULT now(),
    -- The category must belong to the same user and have the same type (ADR 0004).
    FOREIGN KEY (category_id, user_id, type) REFERENCES categories (id, user_id, type),
    CHECK ((status = 'SETTLED') = (settled_on IS NOT NULL))
);

CREATE INDEX transactions_user_due_on_idx ON transactions (user_id, due_on);
