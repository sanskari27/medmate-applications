package in.medmate.pharmacy.domain.riders;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;
import org.hibernate.annotations.Immutable;

/**
 * What one rider holds and owes now. A view: V59 defines it, with the rule for the oldest
 * collection.
 */
@Entity
@Immutable
@Table(name = "rider_cash_state")
public class RiderCashState {

  @Id
  @Column(name = "account_id")
  private UUID accountId;

  @Column(columnDefinition = "text")
  private String name;

  @Column(columnDefinition = "text")
  private String phone;

  private BigDecimal held;

  private BigDecimal owed;

  @Column(name = "last_deposit_at")
  private Instant lastDepositAt;

  @Column(name = "last_repayment_at")
  private Instant lastRepaymentAt;

  @Column(name = "oldest_at")
  private Instant oldestAt;

  protected RiderCashState() {}

  public UUID getAccountId() {
    return accountId;
  }

  public String getName() {
    return name;
  }

  public String getPhone() {
    return phone;
  }

  public BigDecimal getHeld() {
    return held;
  }

  public BigDecimal getOwed() {
    return owed;
  }

  public Instant getLastDepositAt() {
    return lastDepositAt;
  }

  public Instant getLastRepaymentAt() {
    return lastRepaymentAt;
  }

  public Instant getOldestAt() {
    return oldestAt;
  }
}
