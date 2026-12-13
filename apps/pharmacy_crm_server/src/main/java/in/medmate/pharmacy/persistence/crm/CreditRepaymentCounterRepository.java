package in.medmate.pharmacy.persistence.crm;

import in.medmate.pharmacy.domain.crm.CreditRepaymentCounter;
import jakarta.persistence.LockModeType;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface CreditRepaymentCounterRepository
    extends JpaRepository<CreditRepaymentCounter, UUID> {

  @Lock(LockModeType.PESSIMISTIC_WRITE)
  @Query("select counter from CreditRepaymentCounter counter where counter.pharmacyId = :id")
  Optional<CreditRepaymentCounter> lock(@Param("id") UUID id);
}
