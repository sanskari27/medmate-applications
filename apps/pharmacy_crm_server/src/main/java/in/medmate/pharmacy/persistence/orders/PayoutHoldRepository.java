package in.medmate.pharmacy.persistence.orders;

import in.medmate.pharmacy.domain.orders.PayoutHold;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface PayoutHoldRepository extends JpaRepository<PayoutHold, UUID> {

  List<PayoutHold> findByPharmacyIdOrderBySetAtDesc(UUID pharmacyId);

  /** The open hold of this source on the order, or on the whole shop when the order is null. */
  @Query(
      """
      select h from PayoutHold h
      where h.pharmacyId = :pharmacy and h.source = :source and h.releasedAt is null
        and (h.payoutId = :payout or h.payoutId is null and cast(:payout as uuid) is null)
      """)
  Optional<PayoutHold> open(
      @Param("pharmacy") UUID pharmacyId,
      @Param("payout") UUID payoutId,
      @Param("source") String source);

  /** From the database, because the hold was read before the shop was locked. */
  @Query("select count(h) > 0 from PayoutHold h where h.id = :id and h.releasedAt is null")
  boolean stillOpen(@Param("id") UUID id);

  @Query(
      """
      select h.pharmacyId from PayoutHold h
      where h.pharmacyId in :pharmacies and h.payoutId is null and h.releasedAt is null
      """)
  List<UUID> shopsOnHold(@Param("pharmacies") Collection<UUID> pharmacyIds);
}
