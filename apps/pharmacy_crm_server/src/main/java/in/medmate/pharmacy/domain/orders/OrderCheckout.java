package in.medmate.pharmacy.domain.orders;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "order_checkout")
public class OrderCheckout {

  @Id private UUID id;

  @Column(name = "account_id", nullable = false)
  private UUID accountId;

  @Column(name = "idempotency_key", nullable = false, columnDefinition = "text")
  private String idempotencyKey;

  @Column(name = "created_at", nullable = false)
  private Instant createdAt;

  protected OrderCheckout() {}

  public static OrderCheckout open(UUID accountId, String idempotencyKey, Instant createdAt) {
    OrderCheckout row = new OrderCheckout();
    row.id = UUID.randomUUID();
    row.accountId = accountId;
    row.idempotencyKey = idempotencyKey;
    row.createdAt = createdAt;
    return row;
  }
}
