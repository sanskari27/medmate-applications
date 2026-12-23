package in.medmate.pharmacy.domain.riders;

import in.medmate.pharmacy.shared.security.SecretText;
import jakarta.persistence.Column;
import jakarta.persistence.Convert;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "rider_cashout")
public class RiderCashout {

  @Id private UUID id;

  @Column(name = "account_id", nullable = false)
  private UUID accountId;

  @Column(nullable = false)
  private int amount;

  @Column(nullable = false)
  private String status;

  @Column(name = "payout_kind", nullable = false)
  private String payoutKind;

  @Column(name = "account_holder")
  private String accountHolder;

  @Column(name = "account_number")
  @Convert(converter = SecretText.class)
  private String accountNumber;

  private String ifsc;

  @Column(name = "upi_id")
  private String upiId;

  @Column(name = "created_at", nullable = false)
  private Instant createdAt;

  @Column(name = "decided_at")
  private Instant decidedAt;

  @Column(name = "decided_by")
  private UUID decidedBy;

  protected RiderCashout() {}

  public static RiderCashout request(
      UUID accountId,
      int amount,
      String payoutKind,
      String accountHolder,
      String accountNumber,
      String ifsc,
      String upiId,
      Instant createdAt) {
    RiderCashout row = new RiderCashout();
    row.id = UUID.randomUUID();
    row.accountId = accountId;
    row.amount = amount;
    row.status = "requested";
    row.payoutKind = payoutKind;
    row.accountHolder = accountHolder;
    row.accountNumber = accountNumber;
    row.ifsc = ifsc;
    row.upiId = upiId;
    row.createdAt = createdAt;
    return row;
  }

  public void decide(String status, UUID decidedBy, Instant decidedAt) {
    this.status = status;
    this.decidedBy = decidedBy;
    this.decidedAt = decidedAt;
  }

  public UUID getId() {
    return id;
  }

  public UUID getAccountId() {
    return accountId;
  }

  public int getAmount() {
    return amount;
  }

  public String getStatus() {
    return status;
  }

  public String getPayoutKind() {
    return payoutKind;
  }

  public String getAccountHolder() {
    return accountHolder;
  }

  public String getAccountNumber() {
    return accountNumber;
  }

  public String getIfsc() {
    return ifsc;
  }

  public String getUpiId() {
    return upiId;
  }

  public Instant getCreatedAt() {
    return createdAt;
  }
}
