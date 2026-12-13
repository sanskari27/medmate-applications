package in.medmate.pharmacy.persistence.billing;

import in.medmate.pharmacy.domain.billing.BillCounter;
import jakarta.persistence.LockModeType;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface BillCounterRepository extends JpaRepository<BillCounter, UUID> {

  @Lock(LockModeType.PESSIMISTIC_WRITE)
  @Query("select counter from BillCounter counter where counter.pharmacyId = :id")
  Optional<BillCounter> lock(@Param("id") UUID id);
}
