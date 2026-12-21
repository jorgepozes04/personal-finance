CREATE TABLE recurring_rules (
    id           uuid PRIMARY KEY      DEFAULT gen_random_uuid(),
    user_id      uuid          NOT NULL REFERENCES users (id),
    category_id  uuid          NOT NULL,
    type         varchar(7)    NOT NULL,
    description  varchar(120)  NOT NULL,
    amount       numeric(12,2) NOT NULL CHECK (amount > 0),
    day_of_month integer       NOT NULL CHECK (day_of_month BETWEEN 1 AND 31),
    starts_on    date          NOT NULL,
    ends_on      date,
    created_at   timestamptz   NOT NULL DEFAULT now(),
    -- The category must belong to the same user and have the same type (ADR 0004).
    FOREIGN KEY (category_id, user_id, type) REFERENCES categories (id, user_id, type),
    CHECK (ends_on >= starts_on),
    UNIQUE (id, user_id)
);

CREATE INDEX recurring_rules_user_id_idx ON recurring_rules (user_id);

-- An occurrence is a transaction that points to its rule. The reference month stays the same when the due date moves.
ALTER TABLE transactions
    ADD COLUMN rule_id         uuid,
    ADD COLUMN reference_month date CHECK (extract(day FROM reference_month) = 1),
    ADD COLUMN adjusted        boolean NOT NULL DEFAULT false,
    -- The rule must belong to the same user (ADR 0004).
    ADD FOREIGN KEY (rule_id, user_id) REFERENCES recurring_rules (id, user_id) ON DELETE SET NULL (rule_id),
    ADD CONSTRAINT transactions_rule_month_key UNIQUE (rule_id, reference_month),
    ADD CHECK (rule_id IS NULL OR reference_month IS NOT NULL),
    DROP CONSTRAINT transactions_status_check,
    ADD CONSTRAINT transactions_status_check CHECK (status IN ('PENDING', 'SETTLED', 'SKIPPED'));
