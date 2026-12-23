package in.medmate.pharmacy.persistence.identity;

import in.medmate.pharmacy.domain.identity.PinCredential;
import java.time.Instant;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface PinCredentialRepository extends JpaRepository<PinCredential, UUID> {

  /** Uses up one try and locks on the last one. Returns 0 while the PIN is locked. */
  @Modifying(clearAutomatically = true, flushAutomatically = true)
  @Query(
      value =
          """
          update pin_credential set
            failed_attempts = case when locked_until is null then failed_attempts + 1 else 1 end,
            locked_until =
              case when locked_until is null and failed_attempts + 1 >= :cap
                   then cast(:until as timestamptz) end
          where account_id = :id and (locked_until is null or locked_until <= :now)
          """,
      nativeQuery = true)
  int claimAttempt(
      @Param("id") UUID id,
      @Param("now") Instant now,
      @Param("until") Instant until,
      @Param("cap") int cap);
}
