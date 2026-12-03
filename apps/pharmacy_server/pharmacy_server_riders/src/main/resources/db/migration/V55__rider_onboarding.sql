ALTER TABLE rider_profile
    ADD COLUMN date_of_birth DATE,
    ADD COLUMN emergency_phone TEXT,
    ADD COLUMN referral_code TEXT,
    ADD COLUMN police_consent BOOLEAN NOT NULL DEFAULT FALSE,
    ADD COLUMN payout_kind TEXT,
    ADD COLUMN account_holder TEXT,
    ADD COLUMN account_number TEXT,
    ADD COLUMN ifsc TEXT,
    ADD COLUMN upi_id TEXT,
    ADD COLUMN payout_accepted BOOLEAN NOT NULL DEFAULT FALSE,
    ADD CONSTRAINT rider_profile_payout_kind CHECK (
        payout_kind IS NULL OR payout_kind IN ('bank', 'upi')
    );
