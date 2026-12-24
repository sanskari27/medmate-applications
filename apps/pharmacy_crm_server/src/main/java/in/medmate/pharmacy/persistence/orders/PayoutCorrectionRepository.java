package in.medmate.pharmacy.persistence.orders;

import in.medmate.pharmacy.domain.orders.PayoutCorrection;
import java.math.BigDecimal;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface PayoutCorrectionRepository extends JpaRepository<PayoutCorrection, UUID> {

  /** The worth of the goods of an order that came back since V57. */
  @Query("select coalesce(sum(c.returned), 0) from PayoutCorrection c where c.payoutId = :payout")
  BigDecimal returned(@Param("payout") UUID payoutId);

  /** What the corrections of an order that two people agreed on add up to, without the returns. */
  @Query(
      """
      select coalesce(sum(c.amount), 0) from PayoutCorrection c
      where c.payoutId = :payout and c.kind = 'manual'
      """)
  BigDecimal manual(@Param("payout") UUID payoutId);

  /** What took back a part of this correction already. */
  @Query("select coalesce(sum(c.amount), 0) from PayoutCorrection c where c.correctsId = :id")
  BigDecimal takenBack(@Param("id") UUID correctionId);
}
