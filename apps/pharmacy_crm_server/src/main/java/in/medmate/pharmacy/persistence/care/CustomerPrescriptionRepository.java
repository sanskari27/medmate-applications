package in.medmate.pharmacy.persistence.care;

import in.medmate.pharmacy.domain.care.CustomerPrescription;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface CustomerPrescriptionRepository extends JpaRepository<CustomerPrescription, UUID> {

  List<CustomerPrescription> findByAccountIdOrderByIssuedOnDescCreatedAtDescIdDesc(UUID accountId);

  Optional<CustomerPrescription> findByIdAndAccountId(UUID id, UUID accountId);

  @Modifying(flushAutomatically = true, clearAutomatically = true)
  @Query("delete from CustomerPrescription prescription where prescription.accountId = :accountId")
  void deleteByAccountId(@Param("accountId") UUID accountId);
}
