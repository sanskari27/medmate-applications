package in.medmate.pharmacy.domain.orders;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "cashfree_event")
public class CashfreeEvent {

  @Id private UUID id;

  @Column(nullable = false, columnDefinition = "text")
  private String digest;

  @Column(name = "cashfree_order_id", nullable = false, columnDefinition = "text")
  private String cashfreeOrderId;

  @Column(nullable = false, columnDefinition = "text")
  private String status;

  @Column(nullable = false, precision = 12, scale = 2)
  private BigDecimal amount;

  @Column(name = "received_at", nullable = false)
  private Instant receivedAt;

  protected CashfreeEvent() {}

  public static CashfreeEvent open(
      String digest, String cashfreeOrderId, String status, BigDecimal amount, Instant receivedAt) {
    CashfreeEvent row = new CashfreeEvent();
    row.id = UUID.randomUUID();
    row.digest = digest;
    row.cashfreeOrderId = cashfreeOrderId;
    row.status = status;
    row.amount = amount;
    row.receivedAt = receivedAt;
    return row;
  }
}
