package in.medmate.pharmacy.persistence.hospital;

import in.medmate.pharmacy.domain.hospital.HospitalRepaymentCounter;
import jakarta.persistence.LockModeType;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface HospitalRepaymentCounterRepository
    extends JpaRepository<HospitalRepaymentCounter, UUID> {

  @Lock(LockModeType.PESSIMISTIC_WRITE)
  @Query("select counter from HospitalRepaymentCounter counter where counter.pharmacyId = :id")
  Optional<HospitalRepaymentCounter> lock(@Param("id") UUID id);
}
