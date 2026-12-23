package in.medmate.pharmacy.persistence.customer;

import in.medmate.pharmacy.domain.customer.ConsentEvent;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ConsentEventRepository extends JpaRepository<ConsentEvent, UUID> {}
