package in.medmate.pharmacy.persistence.riders;

import in.medmate.pharmacy.domain.riders.RiderDocument;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface RiderDocumentRepository extends JpaRepository<RiderDocument, UUID> {

  List<RiderDocument> findByAccountId(UUID accountId);

  Optional<RiderDocument> findByAccountIdAndSlot(UUID accountId, String slot);
}
