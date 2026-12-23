package in.medmate.pharmacy.persistence.coupons;

import in.medmate.pharmacy.domain.coupons.CouponRedemption;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface CouponRedemptionRepository extends JpaRepository<CouponRedemption, UUID> {

  Optional<CouponRedemption> findByCustomerIdAndIdempotencyKey(
      UUID customerId, String idempotencyKey);

  void deleteByCustomerIdAndIdempotencyKey(UUID customerId, String idempotencyKey);

  long countByCouponId(UUID couponId);

  long countByCouponIdAndCustomerId(UUID couponId, UUID customerId);
}
