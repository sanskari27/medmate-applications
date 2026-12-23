package in.medmate.pharmacy.domain.riders;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

/** Cash collected at the door, and cash handed in. The sum is what the rider still owes. */
@Entity
@Table(name = "rider_cash_entry")
public class RiderCashEntry {

  @Id private UUID id;

  @Column(name = "account_id", nullable = false)
  private UUID accountId;

  @Column(nullable = false, columnDefinition = "text")
  private String kind;

  @Column(nullable = false, precision = 12, scale = 2)
  private BigDecimal amount;

  @Column(name = "order_id")
  private UUID orderId;

  @Column(name = "recorded_by", nullable = false)
  private UUID recordedBy;

  @Column(name = "recorded_at", nullable = false)
  private Instant recordedAt;

  @Column(name = "idempotency_key")
  private String idempotencyKey;

  protected RiderCashEntry() {}

  public static RiderCashEntry collected(
      UUID accountId, UUID orderId, BigDecimal amount, Instant now) {
    return row(accountId, "collected", amount, orderId, accountId, now);
  }

  public static RiderCashEntry deposited(
      UUID accountId, BigDecimal amount, String key, UUID recordedBy, Instant now) {
    RiderCashEntry row = row(accountId, "deposited", amount.negate(), null, recordedBy, now);
    row.idempotencyKey = key;
    return row;
  }

  private static RiderCashEntry row(
      UUID accountId, String kind, BigDecimal amount, UUID orderId, UUID by, Instant now) {
    RiderCashEntry row = new RiderCashEntry();
    row.id = UUID.randomUUID();
    row.accountId = accountId;
    row.kind = kind;
    row.amount = amount;
    row.orderId = orderId;
    row.recordedBy = by;
    row.recordedAt = now;
    return row;
  }

  public UUID getId() {
    return id;
  }

  public String getKind() {
    return kind;
  }

  public BigDecimal getAmount() {
    return amount;
  }

  public UUID getOrderId() {
    return orderId;
  }

  public Instant getRecordedAt() {
    return recordedAt;
  }
}
