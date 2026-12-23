package in.medmate.pharmacy.persistence.orders;

import in.medmate.pharmacy.domain.orders.CustomerOrderEvent;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface CustomerOrderEventRepository extends JpaRepository<CustomerOrderEvent, UUID> {

  List<CustomerOrderEvent> findByOrderIdOrderByOccurredAtAscIdAsc(UUID orderId);

  List<CustomerOrderEvent> findByOrderIdInOrderByOccurredAtAscIdAsc(Collection<UUID> orderIds);

  @Query(
      """
      select count(distinct e.orderId) from CustomerOrderEvent e, CustomerOrder o
      where o.id = e.orderId and o.riderAccountId = :riderId
        and e.status = :status and e.occurredAt >= :since
      """)
  long reachedBy(
      @Param("riderId") UUID riderId,
      @Param("status") String status,
      @Param("since") Instant since);
}
