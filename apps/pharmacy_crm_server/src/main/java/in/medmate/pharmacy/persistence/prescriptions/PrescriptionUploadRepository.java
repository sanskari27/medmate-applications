package in.medmate.pharmacy.persistence.prescriptions;

import in.medmate.pharmacy.domain.prescriptions.PrescriptionUpload;
import jakarta.persistence.LockModeType;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface PrescriptionUploadRepository extends JpaRepository<PrescriptionUpload, UUID> {

  Optional<PrescriptionUpload> findByIdAndAccountId(UUID id, UUID accountId);

  /** Uploads that no pharmacy has dispensed against. */
  @Query(
      """
      select upload from PrescriptionUpload upload
      where upload.accountId = :accountId
        and not exists (
          select 1 from CustomerOrder placed
          where placed.prescriptionUploadId = upload.id and placed.status not in :undispensed)
      """)
  List<PrescriptionUpload> erasable(
      @Param("accountId") UUID accountId, @Param("undispensed") Collection<String> undispensed);

  long countByAccountIdAndCreatedAtAfter(UUID accountId, Instant since);

  List<PrescriptionUpload> findTop100ByAccountIdOrderByCreatedAtDescIdDesc(UUID accountId);

  Page<PrescriptionUpload> findByStatus(String status, Pageable pageable);

  @Lock(LockModeType.PESSIMISTIC_WRITE)
  @Query("select upload from PrescriptionUpload upload where upload.id = :id")
  Optional<PrescriptionUpload> lock(@Param("id") UUID id);
}
