package in.medmate.pharmacy.persistence.notifications;

import in.medmate.pharmacy.domain.notifications.PharmacyNotification;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface PharmacyNotificationRepository extends JpaRepository<PharmacyNotification, UUID> {

  List<PharmacyNotification> findByPharmacyIdAndClearedAtIsNullOrderByCreatedAtDescIdDesc(
      UUID pharmacyId);

  Optional<PharmacyNotification> findByIdAndPharmacyIdAndClearedAtIsNull(UUID id, UUID pharmacyId);

  boolean existsByPharmacyIdAndDedupeKeyAndClearedAtIsNull(UUID pharmacyId, String dedupeKey);
}
