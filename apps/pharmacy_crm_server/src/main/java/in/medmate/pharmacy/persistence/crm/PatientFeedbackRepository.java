package in.medmate.pharmacy.persistence.crm;

import in.medmate.pharmacy.domain.crm.PatientFeedback;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface PatientFeedbackRepository extends JpaRepository<PatientFeedback, UUID> {

  List<PatientFeedback> findByPharmacyIdOrderByRecordedAtDesc(UUID pharmacyId);

  List<PatientFeedback> findByPharmacyIdAndPhoneOrderByRecordedAtDesc(
      UUID pharmacyId, String phone);
}
