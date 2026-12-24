package in.medmate.pharmacy.domain.riders;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "rider_wallet_entry")
public class RiderWalletEntry {

  @Id private UUID id;

  @Column(name = "account_id", nullable = false)
  private UUID accountId;

  @Column(nullable = false)
  private int amount;

  @Column(nullable = false)
  private String kind;

  @Column(name = "order_id")
  private UUID orderId;

  @Column(name = "cashout_id")
  private UUID cashoutId;

  @Column(name = "created_at", nullable = false)
  private Instant createdAt;

  protected RiderWalletEntry() {}

  public static RiderWalletEntry earn(UUID accountId, UUID orderId, int rupees, Instant createdAt) {
    return row(accountId, rupees, "earn", orderId, null, createdAt);
  }

  public static RiderWalletEntry bonus(
      UUID accountId, UUID orderId, int rupees, Instant createdAt) {
    return row(accountId, rupees, "bonus", orderId, null, createdAt);
  }

  public static RiderWalletEntry cashout(
      UUID accountId, UUID cashoutId, int rupees, Instant createdAt) {
    return row(accountId, rupees, "cashout", null, cashoutId, createdAt);
  }

  /** The transfer did not arrive, so the rider can ask for the money again. */
  public static RiderWalletEntry returned(
      UUID accountId, UUID cashoutId, int rupees, Instant createdAt) {
    return row(accountId, rupees, "cashout_failed", null, cashoutId, createdAt);
  }

  private static RiderWalletEntry row(
      UUID accountId, int amount, String kind, UUID orderId, UUID cashoutId, Instant createdAt) {
    RiderWalletEntry row = new RiderWalletEntry();
    row.id = UUID.randomUUID();
    row.accountId = accountId;
    row.amount = amount;
    row.kind = kind;
    row.orderId = orderId;
    row.cashoutId = cashoutId;
    row.createdAt = createdAt;
    return row;
  }

  public UUID getId() {
    return id;
  }

  public int getAmount() {
    return amount;
  }

  public String getKind() {
    return kind;
  }

  public UUID getOrderId() {
    return orderId;
  }

  public UUID getCashoutId() {
    return cashoutId;
  }

  public Instant getCreatedAt() {
    return createdAt;
  }
}
