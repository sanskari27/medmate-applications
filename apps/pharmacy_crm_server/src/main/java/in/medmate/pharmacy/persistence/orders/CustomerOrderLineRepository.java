package in.medmate.pharmacy.persistence.orders;

import in.medmate.pharmacy.domain.orders.CustomerOrderLine;
import java.util.Collection;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface CustomerOrderLineRepository extends JpaRepository<CustomerOrderLine, UUID> {

  List<CustomerOrderLine> findByOrderIdOrderByIdAsc(UUID orderId);

  List<CustomerOrderLine> findByOrderIdInOrderByIdAsc(Collection<UUID> orderIds);
}
