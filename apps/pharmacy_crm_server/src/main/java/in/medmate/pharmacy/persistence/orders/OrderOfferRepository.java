package in.medmate.pharmacy.persistence.orders;

import in.medmate.pharmacy.domain.orders.OrderOffer;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface OrderOfferRepository extends JpaRepository<OrderOffer, UUID> {

  @Query(
      """
      select offer.orderId from OrderOffer offer
      where offer.closedAt is null and offer.nextWaveAt <= :now
      order by offer.nextWaveAt
      """)
  List<UUID> dueIds(@Param("now") Instant now);
}
