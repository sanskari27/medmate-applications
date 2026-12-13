package in.medmate.pharmacy.persistence.prescriptions;

import in.medmate.pharmacy.domain.prescriptions.PrescriptionUpload;
import jakarta.persistence.LockModeType;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface PrescriptionUploadRepository extends JpaRepository<PrescriptionUpload, UUID> {

  Optional<PrescriptionUpload> findByIdAndAccountId(UUID id, UUID accountId);

  List<PrescriptionUpload> findByAccountId(UUID accountId);

  List<PrescriptionUpload> findTop100ByAccountIdOrderByCreatedAtDescIdDesc(UUID accountId);

  List<PrescriptionUpload> findTop100ByOrderByCreatedAtDescIdDesc();

  List<PrescriptionUpload> findTop100ByStatusOrderByCreatedAtDescIdDesc(String status);

  void deleteByAccountId(UUID accountId);

  @Lock(LockModeType.PESSIMISTIC_WRITE)
  @Query("select upload from PrescriptionUpload upload where upload.id = :id")
  Optional<PrescriptionUpload> lock(@Param("id") UUID id);
}
