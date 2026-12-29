-- Indexes for the queries that read a user's invoices and pending transactions.
CREATE INDEX invoices_user_due_on_idx ON invoices (user_id, due_on);
CREATE INDEX invoices_user_due_month_idx ON invoices (user_id, due_month);
CREATE INDEX transactions_user_pending_due_on_idx ON transactions (user_id, due_on) WHERE status = 'PENDING';
