package in.medmate.pharmacy.persistence.offers;

import in.medmate.pharmacy.domain.offers.OfferCode;
import jakarta.persistence.LockModeType;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface OfferCodeRepository extends JpaRepository<OfferCode, UUID> {

  @Lock(LockModeType.PESSIMISTIC_WRITE)
  @Query("select counter from OfferCode counter where counter.pharmacyId = :pharmacyId")
  Optional<OfferCode> lock(@Param("pharmacyId") UUID pharmacyId);
}
