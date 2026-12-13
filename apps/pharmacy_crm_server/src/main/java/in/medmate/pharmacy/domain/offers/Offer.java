package in.medmate.pharmacy.domain.offers;

import in.medmate.pharmacy.domain.offers.OfferRules.Draft;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "offer")
public class Offer {

  @Id private UUID id;

  @Column(name = "pharmacy_id", nullable = false)
  private UUID pharmacyId;

  @Column(nullable = false, columnDefinition = "text")
  private String code;

  @Column(nullable = false, columnDefinition = "text")
  private String title;

  @Column(nullable = false, columnDefinition = "text")
  private String coupon;

  @Column(name = "discount_type", nullable = false, columnDefinition = "text")
  private String discountType;

  @Column(name = "discount_value", nullable = false, precision = 12, scale = 2)
  private BigDecimal discountValue;

  @Column(nullable = false, columnDefinition = "text")
  private String scope;

  @Column(name = "product_id", columnDefinition = "text")
  private String productId;

  @Column(nullable = false)
  private boolean active;

  @Column(name = "created_at", nullable = false)
  private Instant createdAt;

  protected Offer() {}

  public static Offer create(UUID pharmacyId, String code, Draft draft, Instant createdAt) {
    Offer row = new Offer();
    row.id = UUID.randomUUID();
    row.pharmacyId = pharmacyId;
    row.code = code;
    row.createdAt = createdAt;
    row.apply(draft);
    return row;
  }

  public void apply(Draft draft) {
    title = draft.title();
    coupon = draft.coupon();
    discountType = draft.type();
    discountValue = draft.value();
    scope = draft.scope();
    productId = draft.productId();
    active = draft.active();
  }

  public String getCode() {
    return code;
  }

  public String getTitle() {
    return title;
  }

  public String getCoupon() {
    return coupon;
  }

  public String getDiscountType() {
    return discountType;
  }

  public BigDecimal getDiscountValue() {
    return discountValue;
  }

  public String getScope() {
    return scope;
  }

  public String getProductId() {
    return productId;
  }

  public boolean isActive() {
    return active;
  }
}
