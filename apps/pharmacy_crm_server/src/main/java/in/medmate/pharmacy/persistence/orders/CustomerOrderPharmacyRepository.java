package in.medmate.pharmacy.persistence.orders;

import in.medmate.pharmacy.domain.orders.CustomerOrderPharmacy;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface CustomerOrderPharmacyRepository
    extends JpaRepository<CustomerOrderPharmacy, UUID> {

  List<CustomerOrderPharmacy> findByOrderIdOrderByPharmacyIdAsc(UUID orderId);

  Optional<CustomerOrderPharmacy> findByOrderIdAndPharmacyId(UUID orderId, UUID pharmacyId);

  List<CustomerOrderPharmacy> findByOrderIdInOrderByPharmacyIdAsc(Collection<UUID> orderIds);
}
