package in.medmate.pharmacy.persistence.riders;

import in.medmate.pharmacy.domain.riders.RiderWorkRates;
import jakarta.persistence.LockModeType;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

public interface RiderWorkRatesRepository extends JpaRepository<RiderWorkRates, Short> {

  /** The table has one row. Two saves at the same moment run one after the other. */
  @Lock(LockModeType.PESSIMISTIC_WRITE)
  @Query("select rates from RiderWorkRates rates where rates.id = 1")
  Optional<RiderWorkRates> lock();
}
