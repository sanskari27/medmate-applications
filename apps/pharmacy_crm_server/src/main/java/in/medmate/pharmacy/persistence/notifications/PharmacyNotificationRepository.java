package in.medmate.pharmacy.persistence.notifications;

import in.medmate.pharmacy.domain.notifications.PharmacyNotification;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface PharmacyNotificationRepository extends JpaRepository<PharmacyNotification, UUID> {

  List<PharmacyNotification> findByPharmacyIdAndClearedAtIsNullOrderByCreatedAtDescIdDesc(
      UUID pharmacyId);

  Optional<PharmacyNotification> findByIdAndPharmacyIdAndClearedAtIsNull(UUID id, UUID pharmacyId);

  /** Returns 0 when the same notice is already open. */
  @Modifying(flushAutomatically = true)
  @Query(
      value =
          """
          insert into pharmacy_notification
            (id, pharmacy_id, type, title, body, subject_id, href, dedupe_key, created_at)
          values (:#{#row.id}, :#{#row.pharmacyId}, :#{#row.type}, :#{#row.title}, :#{#row.body},
            :#{#row.subjectId}, :#{#row.href}, :#{#row.dedupeKey}, :#{#row.createdAt})
          on conflict (pharmacy_id, dedupe_key) where cleared_at is null do nothing
          """,
      nativeQuery = true)
  int insertIgnore(@Param("row") PharmacyNotification row);
}
