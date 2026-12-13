package in.medmate.pharmacy.persistence.crm;

import in.medmate.pharmacy.domain.crm.PatientUdhaar;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface PatientUdhaarRepository extends JpaRepository<PatientUdhaar, UUID> {

  Optional<PatientUdhaar> findByPharmacyIdAndNumber(UUID pharmacyId, String number);

  List<PatientUdhaar> findByPharmacyId(UUID pharmacyId);

  List<PatientUdhaar> findByPharmacyIdAndPhone(UUID pharmacyId, String phone);
}
