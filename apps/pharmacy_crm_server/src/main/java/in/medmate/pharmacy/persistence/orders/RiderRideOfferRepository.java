package in.medmate.pharmacy.persistence.orders;

import in.medmate.pharmacy.domain.orders.RiderRideOffer;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface RiderRideOfferRepository extends JpaRepository<RiderRideOffer, UUID> {

  List<RiderRideOffer> findByRiderIdAndStatus(UUID riderId, String status);

  Optional<RiderRideOffer> findByRiderIdAndOrderId(UUID riderId, UUID orderId);

  boolean existsByRiderIdAndStatusAndDeniedAtAfter(UUID riderId, String status, Instant since);

  boolean existsByRiderIdAndOrderId(UUID riderId, UUID orderId);
}
