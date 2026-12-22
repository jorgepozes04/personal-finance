-- An invoice is identified by its due month, the month of the expense (ADR 0003). It is created when its first
-- installment arrives and removed when its last one leaves.
CREATE TABLE invoices (
    id         uuid PRIMARY KEY     DEFAULT gen_random_uuid(),
    user_id    uuid        NOT NULL REFERENCES users (id),
    card_id    uuid        NOT NULL,
    due_month  date        NOT NULL CHECK (extract(day FROM due_month) = 1),
    closing_on date        NOT NULL,
    due_on     date        NOT NULL,
    paid_on    date,
    created_at timestamptz NOT NULL DEFAULT now(),
    -- The card must belong to the same user (ADR 0004).
    CONSTRAINT invoices_card_fkey FOREIGN KEY (card_id, user_id) REFERENCES credit_cards (id, user_id),
    CONSTRAINT invoices_card_due_month_key UNIQUE (card_id, due_month),
    UNIQUE (id, user_id),
    CHECK (due_month = due_on - (extract(day FROM due_on)::integer - 1)),
    -- In short months the due day can be clamped onto the closing day (closing 30, due 31 in April).
    CHECK (closing_on <= due_on)
);

CREATE TABLE card_purchases (
    id                uuid PRIMARY KEY       DEFAULT gen_random_uuid(),
    user_id           uuid          NOT NULL REFERENCES users (id),
    card_id           uuid          NOT NULL,
    category_id       uuid          NOT NULL,
    -- Always an expense: with the foreign key below, the category must be an expense category.
    type              varchar(7)    NOT NULL DEFAULT 'EXPENSE' CHECK (type = 'EXPENSE'),
    description       varchar(120)  NOT NULL,
    amount            numeric(12,2) NOT NULL CHECK (amount > 0),
    installment_count integer       NOT NULL CHECK (installment_count BETWEEN 1 AND 24),
    purchased_on      date          NOT NULL,
    created_at        timestamptz   NOT NULL DEFAULT now(),
    UNIQUE (id, user_id),
    -- The card and the category must belong to the same user (ADR 0004).
    CONSTRAINT card_purchases_card_fkey FOREIGN KEY (card_id, user_id) REFERENCES credit_cards (id, user_id),
    FOREIGN KEY (category_id, user_id, type) REFERENCES categories (id, user_id, type),
    CHECK (amount >= installment_count * 0.01)
);

CREATE INDEX card_purchases_card_id_idx ON card_purchases (card_id);

CREATE TABLE installments (
    id          uuid PRIMARY KEY       DEFAULT gen_random_uuid(),
    user_id     uuid          NOT NULL REFERENCES users (id),
    purchase_id uuid          NOT NULL,
    invoice_id  uuid          NOT NULL,
    number      integer       NOT NULL CHECK (number BETWEEN 1 AND 24),
    amount      numeric(12,2) NOT NULL CHECK (amount > 0),
    UNIQUE (purchase_id, number),
    -- The purchase and the invoice must belong to the same user (ADR 0004).
    FOREIGN KEY (purchase_id, user_id) REFERENCES card_purchases (id, user_id) ON DELETE CASCADE,
    FOREIGN KEY (invoice_id, user_id) REFERENCES invoices (id, user_id)
);

CREATE INDEX installments_invoice_id_idx ON installments (invoice_id);
