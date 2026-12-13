package in.medmate.pharmacy.domain.cart;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.util.UUID;

@Entity
@Table(name = "customer_cart_line")
public class CustomerCartLine {

  @Id private UUID id;

  @Column(name = "account_id", nullable = false)
  private UUID accountId;

  @Column(name = "product_id", nullable = false, columnDefinition = "text")
  private String productId;

  @Column(nullable = false)
  private int qty;

  protected CustomerCartLine() {}

  public static CustomerCartLine create(UUID accountId, String productId, int qty) {
    CustomerCartLine row = new CustomerCartLine();
    row.id = UUID.randomUUID();
    row.accountId = accountId;
    row.productId = productId;
    row.qty = qty;
    return row;
  }

  public void qty(int qty) {
    this.qty = qty;
  }

  public String getProductId() {
    return productId;
  }

  public int getQty() {
    return qty;
  }
}
