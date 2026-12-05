INSERT INTO customer_order_event (id, order_id, status, occurred_at)
SELECT gen_random_uuid(), id, 'CONFIRMATION_PENDING', now()
FROM customer_order
WHERE status = 'PHARMACIST_RX_PENDING';

UPDATE customer_order
    SET status = 'CONFIRMATION_PENDING'
    WHERE status = 'PHARMACIST_RX_PENDING';

DELETE FROM pharmacy_permission
WHERE permission_key IN ('order-prescriptions:read', 'order-prescriptions:review');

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
            'RIDER_ON_THE_WAY',
            'DELIVERED',
            'CANCELLED'));
