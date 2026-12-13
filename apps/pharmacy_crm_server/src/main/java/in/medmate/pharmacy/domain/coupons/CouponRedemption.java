package in.medmate.pharmacy.domain.coupons;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "coupon_redemption")
public class CouponRedemption {

  @Id private UUID id;

  @Column(name = "coupon_id", nullable = false)
  private UUID couponId;

  @Column(name = "customer_id", nullable = false)
  private UUID customerId;

  @Column(name = "pharmacy_id")
  private UUID pharmacyId;

  @Column(name = "order_total", nullable = false, precision = 12, scale = 2)
  private BigDecimal orderTotal;

  @Column(nullable = false, precision = 12, scale = 2)
  private BigDecimal discount;

  @Column(name = "redeemed_at", nullable = false)
  private Instant redeemedAt;

  @Column(name = "idempotency_key", nullable = false, columnDefinition = "text")
  private String idempotencyKey;

  protected CouponRedemption() {}

  public static CouponRedemption record(
      UUID couponId, UUID customerId, UUID pharmacyId, String idempotencyKey, Instant redeemedAt) {
    CouponRedemption row = new CouponRedemption();
    row.id = UUID.randomUUID();
    row.couponId = couponId;
    row.customerId = customerId;
    row.pharmacyId = pharmacyId;
    // shortcut: checkout has not passed a subtotal, store zero until redeem takes quoted totals
    row.orderTotal = new BigDecimal("0.00");
    row.discount = new BigDecimal("0.00");
    row.redeemedAt = redeemedAt;
    row.idempotencyKey = idempotencyKey;
    return row;
  }

  public UUID getId() {
    return id;
  }

  public UUID getCouponId() {
    return couponId;
  }

  public UUID getCustomerId() {
    return customerId;
  }

  public UUID getPharmacyId() {
    return pharmacyId;
  }

  public BigDecimal getOrderTotal() {
    return orderTotal;
  }

  public BigDecimal getDiscount() {
    return discount;
  }

  public Instant getRedeemedAt() {
    return redeemedAt;
  }

  public String getIdempotencyKey() {
    return idempotencyKey;
  }
}
