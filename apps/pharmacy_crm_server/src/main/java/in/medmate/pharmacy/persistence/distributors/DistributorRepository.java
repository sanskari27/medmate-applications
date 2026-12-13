package in.medmate.pharmacy.persistence.distributors;

import in.medmate.pharmacy.domain.distributors.Distributor;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface DistributorRepository extends JpaRepository<Distributor, UUID> {

  List<Distributor> findByPharmacyIdOrderByCodeNumberAsc(UUID pharmacyId);

  Optional<Distributor> findByPharmacyIdAndCode(UUID pharmacyId, String code);

  @Query(
      """
      select distributor.codeNumber from Distributor distributor
      where distributor.pharmacyId = :pharmacyId
      """)
  List<Integer> codeNumbers(@Param("pharmacyId") UUID pharmacyId);
}
