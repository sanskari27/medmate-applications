package in.medmate.pharmacy.persistence.orders;

import in.medmate.pharmacy.domain.orders.CashfreeEvent;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface CashfreeEventRepository extends JpaRepository<CashfreeEvent, UUID> {

  Optional<CashfreeEvent> findByDigest(String digest);
}
