package in.medmate.pharmacy.persistence.crm;

import in.medmate.pharmacy.domain.crm.Patient;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface PatientRepository extends JpaRepository<Patient, UUID> {

  Optional<Patient> findByPharmacyIdAndPhone(UUID pharmacyId, String phone);

  List<Patient> findByPharmacyIdOrderByPhoneAsc(UUID pharmacyId);

  @Query("select patient.pharmacyId from Patient patient where patient.phone = :phone")
  List<UUID> findPharmacyIdsByPhone(@Param("phone") String phone);
}
