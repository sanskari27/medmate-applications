package in.medmate.pharmacy.domain.riders;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "rider_wallet")
public class RiderWallet {

  @Id
  @Column(name = "account_id")
  private UUID accountId;

  @Column(nullable = false)
  private int balance;

  @Column(name = "updated_at", nullable = false)
  private Instant updatedAt;

  protected RiderWallet() {}

  public static RiderWallet open(UUID accountId, Instant now) {
    RiderWallet row = new RiderWallet();
    row.accountId = accountId;
    row.updatedAt = now;
    return row;
  }

  public void add(int amount, Instant now) {
    this.balance += amount;
    this.updatedAt = now;
  }

  public UUID getAccountId() {
    return accountId;
  }

  public int getBalance() {
    return balance;
  }
}
