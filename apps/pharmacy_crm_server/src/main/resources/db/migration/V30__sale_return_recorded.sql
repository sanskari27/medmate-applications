CREATE INDEX sale_return_recorded ON sale_return (pharmacy_id, recorded_at DESC, code DESC);
