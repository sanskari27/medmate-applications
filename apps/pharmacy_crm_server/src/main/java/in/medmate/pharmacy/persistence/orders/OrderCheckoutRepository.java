package in.medmate.pharmacy.persistence.orders;

import in.medmate.pharmacy.domain.orders.OrderCheckout;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface OrderCheckoutRepository extends JpaRepository<OrderCheckout, UUID> {}
