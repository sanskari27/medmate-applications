package in.medmate.pharmacy.persistence.identity;

import in.medmate.pharmacy.domain.identity.PharmacyHour;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface PharmacyHourRepository extends JpaRepository<PharmacyHour, UUID> {

  List<PharmacyHour> findByPharmacyId(UUID pharmacyId);

  void deleteByPharmacyId(UUID pharmacyId);
}
