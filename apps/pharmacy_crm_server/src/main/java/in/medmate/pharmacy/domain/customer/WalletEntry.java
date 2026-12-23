package in.medmate.pharmacy.domain.customer;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "wallet_entry")
public class WalletEntry {

  @Id private UUID id;

  @Column(name = "customer_id", nullable = false)
  private UUID customerId;

  @Column(nullable = false)
  private int amount;

  @Column(nullable = false, columnDefinition = "text")
  private String kind;

  @Column(name = "order_id")
  private UUID orderId;

  @Column(name = "created_at", nullable = false)
  private Instant createdAt;

  protected WalletEntry() {}

  public static WalletEntry credit(
      UUID customerId, String kind, int amount, UUID orderId, Instant createdAt) {
    WalletEntry row = new WalletEntry();
    row.id = UUID.randomUUID();
    row.customerId = customerId;
    row.kind = kind;
    row.orderId = orderId;
    row.amount = amount;
    row.createdAt = createdAt;
    return row;
  }

  public static WalletEntry payment(UUID customerId, int amount, Instant createdAt) {
    WalletEntry row = new WalletEntry();
    row.id = UUID.randomUUID();
    row.customerId = customerId;
    row.kind = "payment";
    row.amount = amount;
    row.createdAt = createdAt;
    return row;
  }
}
