package in.medmate.pharmacy.persistence.identity;

import in.medmate.pharmacy.domain.identity.OtpChallenge;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface OtpChallengeRepository extends JpaRepository<OtpChallenge, UUID> {

  Optional<OtpChallenge> findByPhoneAndAccountTypeAndPurpose(
      String phone, String accountType, String purpose);

  /** Uses up one try. Returns 0 when none is left, so parallel guesses cannot pass the limit. */
  @Modifying(clearAutomatically = true, flushAutomatically = true)
  @Query(
      "update OtpChallenge c set c.attempts = c.attempts + 1 where c.id = :id and c.attempts < :cap")
  int claimAttempt(@Param("id") UUID id, @Param("cap") int cap);

  @Modifying(clearAutomatically = true, flushAutomatically = true)
  @Query("delete from OtpChallenge c where c.expiresAt < :before")
  int deleteExpired(@Param("before") Instant before);
}
