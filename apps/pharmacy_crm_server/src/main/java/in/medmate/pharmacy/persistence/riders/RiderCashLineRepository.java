package in.medmate.pharmacy.persistence.riders;

import in.medmate.pharmacy.domain.riders.RiderCashLine;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/** Each query names one rider, so the database adds up the entries of that rider only. */
public interface RiderCashLineRepository extends JpaRepository<RiderCashLine, UUID> {

  Page<RiderCashLine> findByAccountIdOrderByRecordedAtDescIdDesc(UUID accountId, Pageable page);

  RiderCashLine findByAccountIdAndId(UUID accountId, UUID id);

  @Query(
      """
      select l from RiderCashLine l
      where l.accountId = :rider and l.recordedAt >= :from and l.recordedAt < :until
      order by l.recordedAt, l.id
      """)
  List<RiderCashLine> between(
      @Param("rider") UUID accountId, @Param("from") Instant from, @Param("until") Instant until);
}
