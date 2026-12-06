CREATE TABLE rider_daily_bonus_stage (
    order_count INTEGER PRIMARY KEY CHECK (order_count >= 1),
    bonus_rupees INTEGER NOT NULL CHECK (bonus_rupees >= 0 AND bonus_rupees <= 100000)
);

ALTER TABLE rider_work_rates
    DROP COLUMN daily_bonus_rupees;
