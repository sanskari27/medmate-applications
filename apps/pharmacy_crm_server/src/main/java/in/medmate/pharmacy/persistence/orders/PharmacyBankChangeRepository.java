package in.medmate.pharmacy.persistence.orders;

import in.medmate.pharmacy.domain.orders.PharmacyBankChange;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface PharmacyBankChangeRepository extends JpaRepository<PharmacyBankChange, UUID> {

  /** A shop and the state of one of its bank details. */
  interface ShopState {
    UUID getPharmacyId();

    String getState();
  }

  List<PharmacyBankChange> findByPharmacyIdOrderByChangedAtDesc(UUID pharmacyId);

  Optional<PharmacyBankChange> findByPharmacyIdAndState(UUID pharmacyId, String state);

  Optional<PharmacyBankChange> findByIdAndPharmacyId(UUID id, UUID pharmacyId);

  /** Not the whole record, because an approval asks this before the shop is locked. */
  @Query("select c.changedBy from PharmacyBankChange c where c.id = :id")
  UUID changedBy(@Param("id") UUID id);

  /** The oldest first. */
  List<PharmacyBankChange> findByPharmacyIdInAndStateInOrderByChangedAtAsc(
      Collection<UUID> pharmacyIds, Collection<String> states);

  /** The details in use. */
  Optional<PharmacyBankChange> findFirstByPharmacyIdAndStateOrderByDecidedAtDesc(
      UUID pharmacyId, String state);

  @Query(
      """
      select distinct c.pharmacyId as pharmacyId, c.state as state from PharmacyBankChange c
      where c.pharmacyId in :pharmacies and c.state in ('waiting', 'confirmed')
      """)
  List<ShopState> states(@Param("pharmacies") Collection<UUID> pharmacyIds);
}
