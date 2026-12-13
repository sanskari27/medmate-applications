package in.medmate.pharmacy.persistence.crm;

import in.medmate.pharmacy.domain.crm.PatientReminder;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface PatientReminderRepository extends JpaRepository<PatientReminder, UUID> {

  List<PatientReminder> findByPharmacyIdOrderByRunAtDesc(UUID pharmacyId);

  List<PatientReminder> findByPharmacyIdAndPhoneOrderByRunAtDesc(UUID pharmacyId, String phone);
}
