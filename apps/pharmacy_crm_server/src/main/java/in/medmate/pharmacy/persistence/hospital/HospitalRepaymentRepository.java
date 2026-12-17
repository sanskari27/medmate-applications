package in.medmate.pharmacy.persistence.hospital;

import in.medmate.pharmacy.domain.hospital.HospitalRepayment;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface HospitalRepaymentRepository extends JpaRepository<HospitalRepayment, UUID> {

  Optional<HospitalRepayment> findByPharmacyIdAndHospitalIdAndIdempotencyKey(
      UUID pharmacyId, UUID hospitalId, String idempotencyKey);

  List<HospitalRepayment> findByPharmacyIdAndHospitalIdOrderByRecordedAtDesc(
      UUID pharmacyId, UUID hospitalId);

  List<HospitalRepayment> findByPharmacyId(UUID pharmacyId);
}
