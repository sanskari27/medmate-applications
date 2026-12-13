package in.medmate.pharmacy.domain.customer;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "customer_wallet")
public class WalletAccount {

  @Id
  @Column(name = "customer_id")
  private UUID customerId;

  @Column(nullable = false)
  private int balance;

  @Column(name = "referral_code", nullable = false, columnDefinition = "text")
  private String referralCode;

  @Column(name = "referred_by")
  private UUID referredBy;

  @Column(name = "created_at", nullable = false)
  private Instant createdAt;

  protected WalletAccount() {}

  public static WalletAccount open(UUID customerId, String referralCode, Instant createdAt) {
    WalletAccount row = new WalletAccount();
    row.customerId = customerId;
    row.balance = 0;
    row.referralCode = referralCode;
    row.createdAt = createdAt;
    return row;
  }

  public void add(int amount) {
    this.balance += amount;
  }

  public UUID getCustomerId() {
    return customerId;
  }

  public int getBalance() {
    return balance;
  }

  public String getReferralCode() {
    return referralCode;
  }

  public UUID getReferredBy() {
    return referredBy;
  }
}
