package in.medmate.pharmacy.persistence.coupons;

import in.medmate.pharmacy.domain.coupons.Coupon;
import jakarta.persistence.LockModeType;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface CouponRepository extends JpaRepository<Coupon, UUID> {

  Page<Coupon> findByOwnerPharmacyIdIsNull(Pageable pageable);

  Optional<Coupon> findByIdAndOwnerPharmacyIdIsNull(UUID id);

  List<Coupon> findByOwnerPharmacyIdOrderByCreatedAtDescIdDesc(UUID ownerPharmacyId);

  Optional<Coupon> findByIdAndOwnerPharmacyId(UUID id, UUID ownerPharmacyId);

  Optional<Coupon> findByCode(String code);

  boolean existsByCodeAndOwnerPharmacyIdIsNull(String code);

  @Lock(LockModeType.PESSIMISTIC_WRITE)
  @Query("select coupon from Coupon coupon where coupon.code = :code")
  Optional<Coupon> lockByCode(@Param("code") String code);

  @Query(
      """
      select coupon from Coupon coupon
      where coupon.active = true
        and (coupon.startsAt is null or coupon.startsAt <= :now)
        and (coupon.endsAt is null or coupon.endsAt > :now)
        and (coupon.pharmacyScope = 'all' or coupon.id in (
            select link.couponId from CouponPharmacy link
            where link.pharmacyId = :pharmacyId))
      order by coupon.createdAt desc, coupon.id desc
      """)
  List<Coupon> visibleAt(@Param("pharmacyId") UUID pharmacyId, @Param("now") Instant now);

  @Lock(LockModeType.PESSIMISTIC_WRITE)
  @Query("select coupon from Coupon coupon where coupon.id = :id")
  Optional<Coupon> lockById(@Param("id") UUID id);
}
