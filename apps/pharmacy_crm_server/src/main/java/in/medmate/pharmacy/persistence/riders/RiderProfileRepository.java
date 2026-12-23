package in.medmate.pharmacy.persistence.riders;

import in.medmate.pharmacy.domain.riders.RiderProfile;
import jakarta.persistence.LockModeType;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface RiderProfileRepository extends JpaRepository<RiderProfile, UUID> {

  @Lock(LockModeType.PESSIMISTIC_WRITE)
  @Query("select profile from RiderProfile profile where profile.accountId = :accountId")
  Optional<RiderProfile> lock(@Param("accountId") UUID accountId);

  @Modifying(flushAutomatically = true)
  @Query(
      value =
          """
          insert into rider_profile (account_id, created_at, updated_at)
          values (:accountId, :now, :now)
          on conflict do nothing
          """,
      nativeQuery = true)
  int openIfMissing(@Param("accountId") UUID accountId, @Param("now") Instant now);

  List<RiderProfile> findByOnlineTrue();
}
