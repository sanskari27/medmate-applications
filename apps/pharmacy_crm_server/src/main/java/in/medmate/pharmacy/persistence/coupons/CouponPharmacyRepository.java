package in.medmate.pharmacy.persistence.coupons;

import in.medmate.pharmacy.domain.coupons.CouponPharmacy;
import in.medmate.pharmacy.domain.coupons.CouponPharmacy.Key;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface CouponPharmacyRepository extends JpaRepository<CouponPharmacy, Key> {

  List<CouponPharmacy> findByCouponId(UUID couponId);

  long countByCouponId(UUID couponId);
}
