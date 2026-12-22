package in.medmate.pharmacy.persistence.prescriptions;

import in.medmate.pharmacy.domain.prescriptions.PrescriptionUploadPage;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface PrescriptionUploadPageRepository
    extends JpaRepository<PrescriptionUploadPage, UUID> {

  List<PrescriptionUploadPage> findByUploadIdOrderByPageIndexAsc(UUID uploadId);

  List<PrescriptionUploadPage> findByUploadIdIn(Collection<UUID> uploadIds);

  Optional<PrescriptionUploadPage> findByUploadIdAndPageIndex(UUID uploadId, int pageIndex);

  void deleteByUploadIdIn(Collection<UUID> uploadIds);
}
