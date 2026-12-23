package in.medmate.pharmacy.persistence.distributors;

import in.medmate.pharmacy.domain.distributors.DistributorTransaction;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface DistributorTransactionRepository
    extends JpaRepository<DistributorTransaction, UUID> {

  List<DistributorTransaction> findByPharmacyId(UUID pharmacyId);

  List<DistributorTransaction> findByDistributorIdOrderByRecordedAtAscCodeNumberAsc(
      UUID distributorId);

  Optional<DistributorTransaction> findByDistributorIdAndCodeAndType(
      UUID distributorId, String code, String type);

  boolean existsByPharmacyIdAndReferenceAndType(UUID pharmacyId, String reference, String type);

  boolean existsByDistributorId(UUID distributorId);

  Optional<DistributorTransaction> findByPharmacyIdAndIdempotencyKey(
      UUID pharmacyId, String idempotencyKey);

  @Query(
      """
      select entry.codeNumber from DistributorTransaction entry
      where entry.pharmacyId = :pharmacyId
      """)
  List<Integer> codeNumbers(@Param("pharmacyId") UUID pharmacyId);
}
