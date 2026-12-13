package in.medmate.pharmacy.domain.orders;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "customer_order_event")
public class CustomerOrderEvent {

  @Id private UUID id;

  @Column(name = "order_id", nullable = false)
  private UUID orderId;

  @Column(nullable = false, columnDefinition = "text")
  private String status;

  @Column(name = "occurred_at", nullable = false)
  private Instant occurredAt;

  protected CustomerOrderEvent() {}

  public static CustomerOrderEvent open(UUID orderId, String status, Instant occurredAt) {
    CustomerOrderEvent row = new CustomerOrderEvent();
    row.id = UUID.randomUUID();
    row.orderId = orderId;
    row.status = status;
    row.occurredAt = occurredAt;
    return row;
  }

  public String getStatus() {
    return status;
  }

  public Instant getOccurredAt() {
    return occurredAt;
  }
}
