package in.medmate.pharmacy.persistence.identity;

import in.medmate.pharmacy.domain.identity.PharmacyDocument;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface PharmacyDocumentRepository extends JpaRepository<PharmacyDocument, UUID> {

  List<PharmacyDocument> findByPharmacyId(UUID pharmacyId);

  Optional<PharmacyDocument> findByPharmacyIdAndSlot(UUID pharmacyId, String slot);

  void deleteByPharmacyIdAndSlot(UUID pharmacyId, String slot);
}
