package in.medmate.pharmacy.persistence.riders;

import in.medmate.pharmacy.domain.riders.RiderCashout;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface RiderCashoutRepository extends JpaRepository<RiderCashout, UUID> {

  List<RiderCashout> findByStatusOrderByCreatedAtAscIdAsc(String status);
}
