package in.medmate.pharmacy.persistence.prescriptions;

import in.medmate.pharmacy.domain.prescriptions.PrescriptionLine;
import java.util.Collection;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface PrescriptionLineRepository extends JpaRepository<PrescriptionLine, UUID> {

  List<PrescriptionLine> findByUploadIdOrderByNameAscIdAsc(UUID uploadId);

  void deleteByUploadIdIn(Collection<UUID> uploadIds);
}
