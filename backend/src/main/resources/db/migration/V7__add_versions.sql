-- The version of the editable content of a record. It grows when a person or a rule changes that content, so a form
-- opened before the change is refused instead of overwriting it. Settling or skipping does not change it.
ALTER TABLE transactions ADD COLUMN version bigint NOT NULL DEFAULT 0;
ALTER TABLE recurring_rules ADD COLUMN version bigint NOT NULL DEFAULT 0;
ALTER TABLE card_purchases ADD COLUMN version bigint NOT NULL DEFAULT 0;
ALTER TABLE credit_cards ADD COLUMN version bigint NOT NULL DEFAULT 0;
ALTER TABLE categories ADD COLUMN version bigint NOT NULL DEFAULT 0;
