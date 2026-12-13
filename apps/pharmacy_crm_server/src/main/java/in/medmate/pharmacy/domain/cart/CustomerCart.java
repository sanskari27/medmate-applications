package in.medmate.pharmacy.domain.cart;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "customer_cart")
public class CustomerCart {

  @Id
  @Column(name = "account_id")
  private UUID accountId;

  @Column(name = "coupon_code", length = 20)
  private String couponCode;

  @Column(name = "payment_method", length = 8)
  private String paymentMethod;

  @Column(name = "delivery_type", length = 8)
  private String deliveryType;

  @Column(name = "prescription_upload_id")
  private UUID prescriptionUploadId;

  @Column(name = "created_at", nullable = false)
  private Instant createdAt;

  @Column(name = "updated_at", nullable = false)
  private Instant updatedAt;

  protected CustomerCart() {}

  public static CustomerCart open(UUID accountId, Instant now) {
    CustomerCart row = new CustomerCart();
    row.accountId = accountId;
    row.createdAt = now;
    row.updatedAt = now;
    return row;
  }

  public void coupon(String code, Instant now) {
    this.couponCode = code;
    this.updatedAt = now;
  }

  public void payment(String method, Instant now) {
    this.paymentMethod = method;
    this.updatedAt = now;
  }

  public void delivery(String type, Instant now) {
    this.deliveryType = type;
    this.updatedAt = now;
  }

  public void prescription(UUID uploadId, Instant now) {
    this.prescriptionUploadId = uploadId;
    this.updatedAt = now;
  }

  public void clear(Instant now) {
    this.couponCode = null;
    this.paymentMethod = null;
    this.deliveryType = null;
    this.prescriptionUploadId = null;
    this.updatedAt = now;
  }

  public String getCouponCode() {
    return couponCode;
  }

  public String getPaymentMethod() {
    return paymentMethod;
  }

  public String getDeliveryType() {
    return deliveryType;
  }

  public UUID getPrescriptionUploadId() {
    return prescriptionUploadId;
  }
}
