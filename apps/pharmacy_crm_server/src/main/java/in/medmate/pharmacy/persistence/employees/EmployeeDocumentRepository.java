package in.medmate.pharmacy.persistence.employees;

import in.medmate.pharmacy.domain.employees.EmployeeDocument;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface EmployeeDocumentRepository extends JpaRepository<EmployeeDocument, UUID> {

  List<EmployeeDocument> findByPharmacyIdOrderByCreatedAtAscIdAsc(UUID pharmacyId);

  List<EmployeeDocument> findByPharmacyIdAndCodeOrderByCreatedAtAscIdAsc(
      UUID pharmacyId, String code);

  Optional<EmployeeDocument> findByIdAndPharmacyIdAndCode(UUID id, UUID pharmacyId, String code);
}
