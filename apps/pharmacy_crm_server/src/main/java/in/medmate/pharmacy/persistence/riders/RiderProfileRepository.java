package in.medmate.pharmacy.persistence.riders;

import in.medmate.pharmacy.domain.riders.RiderProfile;
import jakarta.persistence.LockModeType;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface RiderProfileRepository extends JpaRepository<RiderProfile, UUID> {

  @Lock(LockModeType.PESSIMISTIC_WRITE)
  @Query("select profile from RiderProfile profile where profile.accountId = :accountId")
  Optional<RiderProfile> lock(@Param("accountId") UUID accountId);

  List<RiderProfile> findByOnlineTrue();
}
