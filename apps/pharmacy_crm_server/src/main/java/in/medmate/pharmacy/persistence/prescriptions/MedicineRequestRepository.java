package in.medmate.pharmacy.persistence.prescriptions;

import in.medmate.pharmacy.domain.prescriptions.MedicineRequest;
import jakarta.persistence.LockModeType;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface MedicineRequestRepository extends JpaRepository<MedicineRequest, UUID> {

  Optional<MedicineRequest> findByIdAndAccountId(UUID id, UUID accountId);

  List<MedicineRequest> findTop100ByAccountIdOrderByCreatedAtDescIdDesc(UUID accountId);

  List<MedicineRequest> findTop100ByOrderByCreatedAtDescIdDesc();

  List<MedicineRequest> findTop100ByStatusOrderByCreatedAtDescIdDesc(String status);

  void deleteByAccountId(UUID accountId);

  @Lock(LockModeType.PESSIMISTIC_WRITE)
  @Query("select request from MedicineRequest request where request.id = :id")
  Optional<MedicineRequest> lock(@Param("id") UUID id);
}
