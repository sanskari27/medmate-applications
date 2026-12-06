ALTER TABLE customer_order
    DROP CONSTRAINT IF EXISTS customer_order_status;

ALTER TABLE customer_order
    ADD CONSTRAINT customer_order_status CHECK (
        status IN (
            'PAYMENT_PENDING',
            'PRESCRIPTION_PENDING',
            'CONFIRMATION_PENDING',
            'ASSIGNING_RIDER',
            'RIDER_ASSIGNED',
            'RIDER_ARRIVED_PHARMACY',
            'RIDER_ON_THE_WAY',
            'RIDER_ARRIVED_CUSTOMER',
            'DELIVERED',
            'CANCELLED'));

DROP INDEX IF EXISTS customer_order_one_active_rider;

CREATE UNIQUE INDEX customer_order_one_active_rider
    ON customer_order (rider_account_id)
    WHERE status IN (
        'RIDER_ASSIGNED',
        'RIDER_ARRIVED_PHARMACY',
        'RIDER_ON_THE_WAY',
        'RIDER_ARRIVED_CUSTOMER');
