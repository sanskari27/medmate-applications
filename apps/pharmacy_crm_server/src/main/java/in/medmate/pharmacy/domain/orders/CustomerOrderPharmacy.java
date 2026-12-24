package in.medmate.pharmacy.domain.orders;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.util.UUID;

@Entity
@Table(name = "customer_order_pharmacy")
public class CustomerOrderPharmacy {

  @Id private UUID id;

  @Column(name = "order_id", nullable = false)
  private UUID orderId;

  @Column(name = "pharmacy_id", nullable = false)
  private UUID pharmacyId;

  @Column(nullable = false, columnDefinition = "text")
  private String name;

  private Double latitude;

  private Double longitude;

  @Column(nullable = false, precision = 12, scale = 2)
  private BigDecimal merchandise;

  @Column(nullable = false, precision = 12, scale = 2)
  private BigDecimal discount;

  /** The part of the discount that MedMate pays. The shop bears the rest. */
  @Column(name = "medmate_discount", nullable = false, precision = 12, scale = 2)
  private BigDecimal medmateDiscount;

  @Column(name = "platform_fee", nullable = false, precision = 12, scale = 2)
  private BigDecimal platformFee;

  @Column(name = "extra_fee", nullable = false, precision = 12, scale = 2)
  private BigDecimal extraFee;

  @Column(name = "wallet_spent", nullable = false)
  private int walletSpent;

  @Column(nullable = false, precision = 12, scale = 2)
  private BigDecimal payable;

  protected CustomerOrderPharmacy() {}

  public static CustomerOrderPharmacy open(
      UUID orderId,
      UUID pharmacyId,
      String name,
      Double latitude,
      Double longitude,
      BigDecimal merchandise,
      BigDecimal discount,
      BigDecimal platformFee,
      BigDecimal extraFee,
      int walletSpent,
      BigDecimal payable) {
    CustomerOrderPharmacy row = new CustomerOrderPharmacy();
    row.id = UUID.randomUUID();
    row.orderId = orderId;
    row.pharmacyId = pharmacyId;
    row.name = name;
    row.latitude = latitude;
    row.longitude = longitude;
    row.merchandise = merchandise;
    row.discount = discount;
    row.medmateDiscount = BigDecimal.ZERO.setScale(2);
    row.platformFee = platformFee;
    row.extraFee = extraFee;
    row.walletSpent = walletSpent;
    row.payable = payable;
    return row;
  }

  /** The coupon belongs to MedMate, so the shop gets the full price. */
  public CustomerOrderPharmacy medmatePays() {
    this.medmateDiscount = discount;
    return this;
  }

  public UUID getOrderId() {
    return orderId;
  }

  public void setOrderId(UUID orderId) {
    this.orderId = orderId;
  }

  public UUID getPharmacyId() {
    return pharmacyId;
  }

  public String getName() {
    return name;
  }

  public Double getLatitude() {
    return latitude;
  }

  public Double getLongitude() {
    return longitude;
  }

  public BigDecimal getMerchandise() {
    return merchandise;
  }

  public BigDecimal getDiscount() {
    return discount;
  }

  public BigDecimal getMedmateDiscount() {
    return medmateDiscount;
  }

  public BigDecimal getPlatformFee() {
    return platformFee;
  }

  public BigDecimal getExtraFee() {
    return extraFee;
  }

  public int getWalletSpent() {
    return walletSpent;
  }

  public BigDecimal getPayable() {
    return payable;
  }
}
