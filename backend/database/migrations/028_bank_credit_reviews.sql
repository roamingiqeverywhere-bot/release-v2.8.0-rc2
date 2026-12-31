-- Finance imports cleared statement lines only after verifying the merchant
-- account, UTR, order reference, amount and absence of a reversal directly
-- with the bank. No public or customer upload path. A different superadmin
-- applies the match. SHA-256 inputs: lowercase trimmed payee VPA, original
-- statement bytes. Never store raw statements or bank account details here.
CREATE TABLE IF NOT EXISTS bank_credit_reviews (
    order_id TEXT PRIMARY KEY,
    txn_id TEXT NOT NULL UNIQUE,
    booking_id TEXT NOT NULL UNIQUE,
    utr TEXT NOT NULL UNIQUE,
    payee_sha256 TEXT NOT NULL,
    statement_sha256 TEXT NOT NULL,
    amount_paise INTEGER NOT NULL CHECK (amount_paise > 0),
    currency TEXT NOT NULL CHECK (currency='INR'),
    credited_at DOUBLE PRECISION NOT NULL,
    reviewed_by TEXT NOT NULL,
    reviewed_at DOUBLE PRECISION NOT NULL,
    state TEXT NOT NULL CHECK (state IN ('CLEARED','REVERSED','APPLIED')),
    applied_by TEXT,
    applied_at DOUBLE PRECISION
);
