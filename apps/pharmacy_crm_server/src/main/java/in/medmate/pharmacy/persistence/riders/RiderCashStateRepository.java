package in.medmate.pharmacy.persistence.riders;

import in.medmate.pharmacy.domain.riders.RiderCashState;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface RiderCashStateRepository extends JpaRepository<RiderCashState, UUID> {

  interface Totals {
    BigDecimal getHeld();

    BigDecimal getOwed();

    long getLate();
  }

  /**
   * Riders who hold cash or owe money, the oldest collection first.
   *
   * @param name a pattern, or an empty text
   * @param late only riders whose oldest open collection is from before {@code before}
   */
  @Query(
      """
      select s from RiderCashState s
      where (s.held <> 0 or s.owed <> 0)
        and (:name = '' or lower(s.name) like :name escape '\\')
        and (:late = false or s.oldestAt < :before)
      order by s.oldestAt nulls last, s.accountId
      """)
  Page<RiderCashState> search(
      @Param("name") String name,
      @Param("late") boolean late,
      @Param("before") Instant before,
      Pageable page);

  @Query(
      """
      select coalesce(sum(s.held), 0) as held, coalesce(sum(s.owed), 0) as owed,
             coalesce(sum(case when s.oldestAt < :before then 1 else 0 end), 0) as late
      from RiderCashState s
      """)
  Totals totals(@Param("before") Instant before);
}
