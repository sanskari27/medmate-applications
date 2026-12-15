package in.medmate.pharmacy.persistence.hospital;

import in.medmate.pharmacy.domain.hospital.Hospital;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface HospitalRepository extends JpaRepository<Hospital, UUID> {

  Optional<Hospital> findByPharmacyIdAndId(UUID pharmacyId, UUID id);

  List<Hospital> findByPharmacyIdOrderByNameAsc(UUID pharmacyId);
}
