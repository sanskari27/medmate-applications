package in.medmate.pharmacy.persistence.identity;

import in.medmate.pharmacy.domain.identity.RecoveryCode;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

public interface RecoveryCodeRepository extends JpaRepository<RecoveryCode, UUID> {

  Optional<RecoveryCode> findByAccountIdAndPosition(UUID accountId, short position);

  List<RecoveryCode> findByAccountId(UUID accountId);

  int countByAccountId(UUID accountId);

  /** Returns 1 for exactly one of two requests that arrive together. */
  @Modifying(flushAutomatically = true)
  @Query("delete from RecoveryCode code where code.id = :id")
  int use(UUID id);

  @Modifying(flushAutomatically = true)
  @Query("delete from RecoveryCode code where code.accountId = :accountId")
  int deleteAll(UUID accountId);
}
