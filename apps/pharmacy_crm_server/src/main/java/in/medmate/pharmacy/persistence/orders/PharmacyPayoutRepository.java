package in.medmate.pharmacy.persistence.orders;

import in.medmate.pharmacy.domain.orders.PharmacyPayout;
import jakarta.persistence.LockModeType;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface PharmacyPayoutRepository extends JpaRepository<PharmacyPayout, UUID> {

  /** An empty status or no pharmacy means all of them. */
  @Query(
      """
      select p from PharmacyPayout p
      where (:status = '' or p.status = :status)
        and (:everyShop = true or p.pharmacyId = :pharmacyId)
        and p.deliveredAt >= :from and p.deliveredAt < :until
      order by p.deliveredAt desc, p.id desc
      """)
  Page<PharmacyPayout> search(
      @Param("status") String status,
      @Param("everyShop") boolean everyShop,
      @Param("pharmacyId") UUID pharmacyId,
      @Param("from") Instant from,
      @Param("until") Instant until,
      Pageable page);

  @Query(
      """
      select coalesce(sum(p.net), 0) from PharmacyPayout p
      where p.status = 'due' and (:everyShop = true or p.pharmacyId = :pharmacyId)
      """)
  BigDecimal due(@Param("everyShop") boolean everyShop, @Param("pharmacyId") UUID pharmacyId);

  @Lock(LockModeType.PESSIMISTIC_WRITE)
  @Query("select p from PharmacyPayout p where p.id in :ids order by p.id")
  List<PharmacyPayout> lockAll(@Param("ids") Collection<UUID> ids);

  @Lock(LockModeType.PESSIMISTIC_WRITE)
  @Query("select p from PharmacyPayout p where p.orderId = :orderId and p.pharmacyId = :pharmacyId")
  Optional<PharmacyPayout> lockByOrder(
      @Param("orderId") UUID orderId, @Param("pharmacyId") UUID pharmacyId);
}
