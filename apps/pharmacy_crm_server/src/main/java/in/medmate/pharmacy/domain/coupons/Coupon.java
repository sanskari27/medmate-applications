package in.medmate.pharmacy.domain.coupons;

import in.medmate.pharmacy.domain.coupons.CouponRules.Draft;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "coupon")
public class Coupon {

  @Id private UUID id;

  @Column(nullable = false, columnDefinition = "text")
  private String code;

  @Column(nullable = false, columnDefinition = "text")
  private String title;

  @Column(name = "discount_type", nullable = false, columnDefinition = "text")
  private String discountType;

  @Column(name = "discount_value", nullable = false, precision = 12, scale = 2)
  private BigDecimal discountValue;

  @Column(name = "max_discount", precision = 12, scale = 2)
  private BigDecimal maxDiscount;

  @Column(name = "min_order", precision = 12, scale = 2)
  private BigDecimal minOrder;

  @Column(name = "starts_at")
  private Instant startsAt;

  @Column(name = "ends_at")
  private Instant endsAt;

  @Column(name = "max_redemptions")
  private Integer maxRedemptions;

  @Column(name = "max_per_customer")
  private Integer maxPerCustomer;

  @Column(name = "pharmacy_scope", nullable = false, columnDefinition = "text")
  private String pharmacyScope;

  @Column(nullable = false)
  private boolean active;

  @Column(name = "banner_key", nullable = false, columnDefinition = "text")
  private String bannerKey;

  @Column(name = "banner_content_type", nullable = false, columnDefinition = "text")
  private String bannerContentType;

  @Column(name = "created_at", nullable = false)
  private Instant createdAt;

  @Column(name = "updated_at", nullable = false)
  private Instant updatedAt;

  @Column(name = "owner_pharmacy_id")
  private UUID ownerPharmacyId;

  protected Coupon() {}

  public static Coupon create(
      UUID id,
      UUID ownerPharmacyId,
      Draft draft,
      String bannerKey,
      String bannerType,
      Instant now) {
    Coupon row = new Coupon();
    row.id = id;
    row.ownerPharmacyId = ownerPharmacyId;
    row.code = draft.code();
    row.bannerKey = bannerKey;
    row.bannerContentType = bannerType;
    row.createdAt = now;
    row.replace(draft, null, null, now);
    return row;
  }

  public void replace(Draft draft, String bannerKey, String bannerType, Instant now) {
    title = draft.title();
    discountType = draft.discountType();
    discountValue = draft.discountValue();
    maxDiscount = draft.maxDiscount();
    minOrder = draft.minOrder();
    startsAt = draft.startsAt();
    endsAt = draft.endsAt();
    maxRedemptions = draft.maxRedemptions();
    maxPerCustomer = draft.maxPerCustomer();
    pharmacyScope = draft.pharmacyScope();
    active = draft.active();
    if (bannerKey != null) {
      this.bannerKey = bannerKey;
      this.bannerContentType = bannerType;
    }
    updatedAt = now;
  }

  public UUID getId() {
    return id;
  }

  public String getCode() {
    return code;
  }

  public String getTitle() {
    return title;
  }

  public String getDiscountType() {
    return discountType;
  }

  public BigDecimal getDiscountValue() {
    return discountValue;
  }

  public BigDecimal getMaxDiscount() {
    return maxDiscount;
  }

  public BigDecimal getMinOrder() {
    return minOrder;
  }

  public Instant getStartsAt() {
    return startsAt;
  }

  public Instant getEndsAt() {
    return endsAt;
  }

  public Integer getMaxRedemptions() {
    return maxRedemptions;
  }

  public Integer getMaxPerCustomer() {
    return maxPerCustomer;
  }

  public String getPharmacyScope() {
    return pharmacyScope;
  }

  public boolean isActive() {
    return active;
  }

  public String getBannerKey() {
    return bannerKey;
  }

  public String getBannerContentType() {
    return bannerContentType;
  }

  public Instant getCreatedAt() {
    return createdAt;
  }

  public Instant getUpdatedAt() {
    return updatedAt;
  }

  public UUID getOwnerPharmacyId() {
    return ownerPharmacyId;
  }
}
