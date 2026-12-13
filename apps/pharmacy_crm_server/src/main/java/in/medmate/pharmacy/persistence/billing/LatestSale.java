package in.medmate.pharmacy.persistence.billing;

import java.time.Instant;
import java.util.UUID;

public record LatestSale(UUID pharmacyId, Instant soldAt) {}
