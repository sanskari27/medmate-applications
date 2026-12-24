package in.medmate.pharmacy.persistence.orders;

import in.medmate.pharmacy.domain.orders.PharmacyPayout;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface PharmacyPayoutRepository extends JpaRepository<PharmacyPayout, UUID> {

  Optional<PharmacyPayout> findByOrderIdAndPharmacyId(UUID orderId, UUID pharmacyId);

  Optional<PharmacyPayout> findByIdAndPharmacyId(UUID id, UUID pharmacyId);
}
