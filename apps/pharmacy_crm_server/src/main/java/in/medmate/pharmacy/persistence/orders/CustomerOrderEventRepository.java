package in.medmate.pharmacy.persistence.orders;

import in.medmate.pharmacy.domain.orders.CustomerOrderEvent;
import java.util.Collection;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface CustomerOrderEventRepository extends JpaRepository<CustomerOrderEvent, UUID> {

  List<CustomerOrderEvent> findByOrderIdOrderByOccurredAtAscIdAsc(UUID orderId);

  List<CustomerOrderEvent> findByOrderIdInOrderByOccurredAtAscIdAsc(Collection<UUID> orderIds);
}
