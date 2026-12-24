package in.medmate.pharmacy.persistence.riders;

import in.medmate.pharmacy.domain.riders.RiderBankChange;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

/** Lock the profile of the rider before you change a row. */
public interface RiderBankChangeRepository extends JpaRepository<RiderBankChange, UUID> {

  Optional<RiderBankChange> findByAccountIdAndState(UUID accountId, String state);

  Optional<RiderBankChange> findByIdAndAccountId(UUID id, UUID accountId);

  List<RiderBankChange> findByAccountIdAndChangedAtAfterOrderByChangedAtDesc(
      UUID accountId, Instant after);

  interface OnHold {
    UUID getAccountId();

    Instant getChangedAt();
  }

  @Query(
      "select c.accountId as accountId, c.changedAt as changedAt from RiderBankChange c"
          + " where c.state = 'waiting'")
  List<OnHold> onHold();
}
