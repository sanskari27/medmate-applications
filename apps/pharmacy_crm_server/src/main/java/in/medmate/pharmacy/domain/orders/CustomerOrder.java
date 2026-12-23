package in.medmate.pharmacy.domain.orders;

import jakarta.persistence.Column;
import jakarta.persistence.Embedded;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "customer_order")
public class CustomerOrder {

  @Id private UUID id;

  @Version private Long version;

  @Column(name = "account_id", nullable = false)
  private UUID accountId;

  @Column(name = "checkout_key", nullable = false, columnDefinition = "text")
  private String checkoutKey;

  @Column(name = "address_id")
  private UUID addressId;

  @Embedded private ShipTo shipTo;

  @Column(name = "payment_method", nullable = false, columnDefinition = "text")
  private String paymentMethod;

  @Column(name = "delivery_type", nullable = false, columnDefinition = "text")
  private String deliveryType;

  @Column(name = "coupon_code", columnDefinition = "text")
  private String couponCode;

  @Column(name = "prescription_upload_id")
  private UUID prescriptionUploadId;

  @Column(nullable = false, columnDefinition = "text")
  private String status;

  @Column(name = "status_note", columnDefinition = "text")
  private String statusNote;

  @Column(name = "rider_account_id")
  private UUID riderAccountId;

  @Column(nullable = false, columnDefinition = "text")
  private String currency;

  @Column(nullable = false, precision = 12, scale = 2)
  private BigDecimal merchandise;

  @Column(name = "delivery_fee", nullable = false, precision = 12, scale = 2)
  private BigDecimal deliveryFee;

  @Column(nullable = false, precision = 12, scale = 2)
  private BigDecimal discount;

  @Column(name = "platform_fee", nullable = false, precision = 12, scale = 2)
  private BigDecimal platformFee;

  @Column(name = "extra_fee", nullable = false, precision = 12, scale = 2)
  private BigDecimal extraFee;

  @Column(name = "tax_total", nullable = false, precision = 12, scale = 2)
  private BigDecimal taxTotal;

  @Column(name = "handling_fee", nullable = false, precision = 12, scale = 2)
  private BigDecimal handlingFee;

  @Column(name = "cod_fee", nullable = false, precision = 12, scale = 2)
  private BigDecimal codFee;

  @Column(name = "instant_fee", nullable = false, precision = 12, scale = 2)
  private BigDecimal instantFee;

  @Column(name = "delivery_instructions", columnDefinition = "text")
  private String deliveryInstructions;

  @Column(name = "handed_to", columnDefinition = "text")
  private String handedTo;

  @Column(name = "handed_to_name", columnDefinition = "text")
  private String handedToName;

  @Column(nullable = false, precision = 12, scale = 2)
  private BigDecimal payable;

  @Column(name = "wallet_spent", nullable = false)
  private int walletSpent;

  @Column(name = "payment_status", nullable = false, columnDefinition = "text")
  private String paymentStatus;

  @Column(name = "cashfree_order_id", columnDefinition = "text")
  private String cashfreeOrderId;

  @Column(name = "payment_session_id", columnDefinition = "text")
  private String paymentSessionId;

  @Column(name = "patient_name", nullable = false, columnDefinition = "text")
  private String patientName;

  @Column(name = "patient_phone", nullable = false, columnDefinition = "text")
  private String patientPhone;

  @Column(name = "customer_latitude")
  private Double customerLatitude;

  @Column(name = "customer_longitude")
  private Double customerLongitude;

  @Column(name = "delivery_otp", nullable = false, columnDefinition = "text")
  private String deliveryOtp;

  @Column(name = "delivery_otp_attempts", nullable = false)
  private int deliveryOtpAttempts;

  @Column(name = "delivery_otp_matched", nullable = false)
  private boolean deliveryOtpMatched;

  @Column(name = "rider_earn_rupees")
  private Integer riderEarnRupees;

  @Column(name = "reward_granted", nullable = false)
  private boolean rewardGranted;

  @Column(name = "created_at", nullable = false)
  private Instant createdAt;

  @Column(name = "updated_at", nullable = false)
  private Instant updatedAt;

  protected CustomerOrder() {}

  public static CustomerOrder open(
      UUID id,
      UUID accountId,
      String checkoutKey,
      UUID addressId,
      String paymentMethod,
      String deliveryType,
      String couponCode,
      UUID prescriptionUploadId,
      String status,
      String paymentStatus,
      BigDecimal merchandise,
      BigDecimal deliveryFee,
      BigDecimal discount,
      BigDecimal platformFee,
      BigDecimal extraFee,
      BigDecimal payable,
      int walletSpent,
      String patientName,
      String patientPhone,
      Double customerLatitude,
      Double customerLongitude,
      String deliveryOtp,
      Instant now) {
    CustomerOrder row = new CustomerOrder();
    row.id = id;
    row.accountId = accountId;
    row.checkoutKey = checkoutKey;
    row.addressId = addressId;
    row.paymentMethod = paymentMethod;
    row.deliveryType = deliveryType;
    row.couponCode = couponCode;
    row.prescriptionUploadId = prescriptionUploadId;
    row.status = status;
    row.currency = "INR";
    row.merchandise = merchandise;
    row.deliveryFee = deliveryFee;
    row.discount = discount;
    row.platformFee = platformFee;
    row.extraFee = extraFee;
    row.taxTotal = new BigDecimal("0.00");
    row.handlingFee = new BigDecimal("0.00");
    row.codFee = new BigDecimal("0.00");
    row.instantFee = new BigDecimal("0.00");
    row.payable = payable;
    row.walletSpent = walletSpent;
    row.paymentStatus = paymentStatus;
    row.patientName = patientName;
    row.patientPhone = patientPhone;
    row.customerLatitude = customerLatitude;
    row.customerLongitude = customerLongitude;
    row.deliveryOtp = deliveryOtp;
    row.createdAt = now;
    row.updatedAt = now;
    return row;
  }

  public void money(
      BigDecimal merchandise,
      BigDecimal discount,
      BigDecimal platformFee,
      BigDecimal extraFee,
      BigDecimal payable,
      int walletSpent) {
    this.merchandise = merchandise;
    this.discount = discount;
    this.platformFee = platformFee;
    this.extraFee = extraFee;
    this.payable = payable;
    this.walletSpent = walletSpent;
  }

  public UUID getId() {
    return id;
  }

  public UUID getAccountId() {
    return accountId;
  }

  public String getCheckoutKey() {
    return checkoutKey;
  }

  public ShipTo getShipTo() {
    return shipTo;
  }

  public void setShipTo(ShipTo shipTo) {
    this.shipTo = shipTo;
  }

  public UUID getAddressId() {
    return addressId;
  }

  public String getCurrency() {
    return currency;
  }

  public String getPaymentMethod() {
    return paymentMethod;
  }

  public void setPaymentMethod(String paymentMethod) {
    this.paymentMethod = paymentMethod;
  }

  public String getDeliveryType() {
    return deliveryType;
  }

  public String getCouponCode() {
    return couponCode;
  }

  public UUID getPrescriptionUploadId() {
    return prescriptionUploadId;
  }

  public String getStatus() {
    return status;
  }

  public void setStatus(String status) {
    this.status = status;
  }

  public String getStatusNote() {
    return statusNote;
  }

  public void setStatusNote(String statusNote) {
    this.statusNote = statusNote;
  }

  public UUID getRiderAccountId() {
    return riderAccountId;
  }

  public void setRiderAccountId(UUID riderAccountId) {
    this.riderAccountId = riderAccountId;
  }

  public BigDecimal getMerchandise() {
    return merchandise;
  }

  public BigDecimal getDeliveryFee() {
    return deliveryFee;
  }

  public BigDecimal getDiscount() {
    return discount;
  }

  public BigDecimal getPlatformFee() {
    return platformFee;
  }

  public BigDecimal getExtraFee() {
    return extraFee;
  }

  public BigDecimal getTaxTotal() {
    return taxTotal == null ? new BigDecimal("0.00") : taxTotal;
  }

  public BigDecimal getHandlingFee() {
    return handlingFee == null ? new BigDecimal("0.00") : handlingFee;
  }

  public BigDecimal getCodFee() {
    return codFee == null ? new BigDecimal("0.00") : codFee;
  }

  public BigDecimal getInstantFee() {
    return instantFee == null ? new BigDecimal("0.00") : instantFee;
  }

  public void setFeeParts(
      BigDecimal taxTotal, BigDecimal handlingFee, BigDecimal codFee, BigDecimal instantFee) {
    this.taxTotal = taxTotal;
    this.handlingFee = handlingFee;
    this.codFee = codFee;
    this.instantFee = instantFee;
  }

  public String getDeliveryInstructions() {
    return deliveryInstructions;
  }

  public void setDeliveryInstructions(String deliveryInstructions) {
    this.deliveryInstructions = deliveryInstructions;
  }

  public String getHandedTo() {
    return handedTo;
  }

  public String getHandedToName() {
    return handedToName;
  }

  public BigDecimal getPayable() {
    return payable;
  }

  public int getWalletSpent() {
    return walletSpent;
  }

  public String getPaymentStatus() {
    return paymentStatus;
  }

  public void setPaymentStatus(String paymentStatus) {
    this.paymentStatus = paymentStatus;
  }

  public String getCashfreeOrderId() {
    return cashfreeOrderId;
  }

  public void setCashfreeOrderId(String cashfreeOrderId) {
    this.cashfreeOrderId = cashfreeOrderId;
  }

  public String getPaymentSessionId() {
    return paymentSessionId;
  }

  public void setPaymentSessionId(String paymentSessionId) {
    this.paymentSessionId = paymentSessionId;
  }

  public String getPatientName() {
    return patientName;
  }

  public String getPatientPhone() {
    return patientPhone;
  }

  public Double getCustomerLatitude() {
    return customerLatitude;
  }

  public void setCustomerLatitude(Double customerLatitude) {
    this.customerLatitude = customerLatitude;
  }

  public void setCustomerLongitude(Double customerLongitude) {
    this.customerLongitude = customerLongitude;
  }

  public Double getCustomerLongitude() {
    return customerLongitude;
  }

  public String getDeliveryOtp() {
    return deliveryOtp;
  }

  public int getDeliveryOtpAttempts() {
    return deliveryOtpAttempts;
  }

  /** A new code gives the rider all tries again. */
  public void renewDeliveryOtp(String deliveryOtp) {
    this.deliveryOtp = deliveryOtp;
    this.deliveryOtpAttempts = 0;
    this.deliveryOtpMatched = false;
  }

  public void setDeliveryOtpAttempts(int deliveryOtpAttempts) {
    this.deliveryOtpAttempts = deliveryOtpAttempts;
  }

  public boolean isDeliveryOtpMatched() {
    return deliveryOtpMatched;
  }

  public void setDeliveryOtpMatched(boolean deliveryOtpMatched) {
    this.deliveryOtpMatched = deliveryOtpMatched;
  }

  public Integer getRiderEarnRupees() {
    return riderEarnRupees;
  }

  public void setRiderEarnRupees(Integer riderEarnRupees) {
    this.riderEarnRupees = riderEarnRupees;
  }

  public boolean isRewardGranted() {
    return rewardGranted;
  }

  public void setRewardGranted(boolean rewardGranted) {
    this.rewardGranted = rewardGranted;
  }

  public Instant getCreatedAt() {
    return createdAt;
  }

  public Instant getUpdatedAt() {
    return updatedAt;
  }

  public void setUpdatedAt(Instant updatedAt) {
    this.updatedAt = updatedAt;
  }
}
