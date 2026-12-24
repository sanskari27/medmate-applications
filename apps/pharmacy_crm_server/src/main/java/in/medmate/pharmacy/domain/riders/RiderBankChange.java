package in.medmate.pharmacy.domain.riders;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

/** New payout details of a rider. The rider types them in the app. */
@Entity
@Table(name = "rider_bank_change")
public class RiderBankChange extends BankChange {

  @Column(name = "account_id", nullable = false)
  private UUID accountId;

  protected RiderBankChange() {}

  /**
   * @param old the confirmed details, or null when these are the first ones
   * @param phone on file before the change
   */
  public RiderBankChange(
      UUID accountId, RiderBank fresh, RiderBank old, String phone, Instant now) {
    super(fresh, old, phone, now);
    this.accountId = accountId;
  }

  public UUID getAccountId() {
    return accountId;
  }
}
