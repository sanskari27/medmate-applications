package in.medmate.pharmacy.persistence.orders;

import in.medmate.pharmacy.domain.orders.OrderOffer;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface OrderOfferRepository extends JpaRepository<OrderOffer, UUID> {

  List<OrderOffer> findByClosedAtIsNullAndNextWaveAtLessThanEqualOrderByNextWaveAtAsc(Instant now);
}
