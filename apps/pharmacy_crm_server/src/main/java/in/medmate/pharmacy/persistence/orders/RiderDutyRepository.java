package in.medmate.pharmacy.persistence.orders;

import in.medmate.pharmacy.domain.orders.RiderDuty;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface RiderDutyRepository extends JpaRepository<RiderDuty, UUID> {}
