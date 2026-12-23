package in.medmate.pharmacy.persistence.riders;

import in.medmate.pharmacy.domain.riders.RiderCashout;
import jakarta.persistence.LockModeType;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface RiderCashoutRepository extends JpaRepository<RiderCashout, UUID> {

  @Lock(LockModeType.PESSIMISTIC_WRITE)
  @Query("select cashout from RiderCashout cashout where cashout.id = :id")
  Optional<RiderCashout> lock(@Param("id") UUID id);

  List<RiderCashout> findByStatusOrderByCreatedAtAscIdAsc(String status);
}
