package in.medmate.pharmacy.domain.billing;

import in.medmate.pharmacy.domain.billing.BillRules.Priced;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "bill")
public class Bill {

  @Id private UUID id;

  @Column(name = "pharmacy_id", nullable = false)
  private UUID pharmacyId;

  @Column(nullable = false, columnDefinition = "text")
  private String number;

  @Column(nullable = false, columnDefinition = "text")
  private String channel;

  @Column(name = "order_id")
  private UUID orderId;

  @Column(name = "patient_name", nullable = false, columnDefinition = "text")
  private String patientName;

  @Column(name = "patient_phone", nullable = false, columnDefinition = "text")
  private String patientPhone;

  @Column(name = "prescribed_by", columnDefinition = "text")
  private String prescribedBy;

  @Column(name = "prescription_number", columnDefinition = "text")
  private String prescriptionNumber;

  @Column(nullable = false, columnDefinition = "text")
  private String tender;

  @Column(name = "tender_reference", columnDefinition = "text")
  private String tenderReference;

  @Column(name = "sold_at", nullable = false)
  private Instant soldAt;

  @Column(nullable = false, precision = 14, scale = 2)
  private BigDecimal subtotal;

  @Column(nullable = false, precision = 14, scale = 2)
  private BigDecimal discount;

  @Column(nullable = false, precision = 14, scale = 2)
  private BigDecimal fee;

  @Column(nullable = false, precision = 14, scale = 2)
  private BigDecimal payable;

  @Column(nullable = false, precision = 14, scale = 2)
  private BigDecimal paid;

  @Column(name = "extra_type", nullable = false, columnDefinition = "text")
  private String extraType;

  @Column(name = "extra_value", nullable = false, precision = 14, scale = 2)
  private BigDecimal extraValue;

  @Column(name = "idempotency_key", columnDefinition = "text")
  private String idempotencyKey;

  @Column(name = "actor_account_id", nullable = false)
  private UUID actorAccountId;

  @Column(name = "hospital_id")
  private UUID hospitalId;

  @Column(name = "buyer_gstin", columnDefinition = "text")
  private String buyerGstin;

  @Column(nullable = false)
  private boolean interstate;

  protected Bill() {}

  /** A sale to a registered buyer in another state carries IGST. */
  public void registeredBuyer(String buyerGstin, String sellerGstin) {
    this.buyerGstin = buyerGstin;
    this.interstate =
        buyerGstin != null
            && sellerGstin != null
            && !sellerGstin.regionMatches(0, buyerGstin, 0, 2);
  }

  public String getBuyerGstin() {
    return buyerGstin;
  }

  public boolean isInterstate() {
    return interstate;
  }

  public static Bill create(
      UUID pharmacyId,
      String number,
      String channel,
      UUID orderId,
      Priced priced,
      String idempotencyKey,
      UUID actorAccountId,
      Instant soldAt) {
    return create(
        pharmacyId, number, channel, orderId, priced, idempotencyKey, actorAccountId, soldAt, null);
  }

  public static Bill create(
      UUID pharmacyId,
      String number,
      String channel,
      UUID orderId,
      Priced priced,
      String idempotencyKey,
      UUID actorAccountId,
      Instant soldAt,
      String tenderReference) {
    return create(
        pharmacyId,
        number,
        channel,
        orderId,
        priced,
        idempotencyKey,
        actorAccountId,
        soldAt,
        tenderReference,
        null);
  }

  public static Bill create(
      UUID pharmacyId,
      String number,
      String channel,
      UUID orderId,
      Priced priced,
      String idempotencyKey,
      UUID actorAccountId,
      Instant soldAt,
      String tenderReference,
      BigDecimal paid) {
    Bill row = new Bill();
    row.id = UUID.randomUUID();
    row.pharmacyId = pharmacyId;
    row.number = number;
    row.channel = channel;
    row.orderId = orderId;
    row.patientName = priced.patientName();
    row.patientPhone = priced.patientPhone();
    row.prescribedBy = priced.prescribedBy();
    row.prescriptionNumber = priced.prescriptionNumber();
    row.tender = priced.tender();
    row.tenderReference = tenderReference;
    row.soldAt = soldAt;
    row.subtotal = priced.subtotal();
    row.discount = priced.discount();
    row.fee = priced.fee();
    row.payable = priced.payable();
    row.paid =
        paid != null
            ? paid
            : "udhaar".equals(priced.tender()) ? new BigDecimal("0.00") : priced.payable();
    row.extraType = priced.extraType();
    row.extraValue = priced.extraValue();
    row.idempotencyKey = idempotencyKey;
    row.actorAccountId = actorAccountId;
    return row;
  }

  public UUID getId() {
    return id;
  }

  public String getNumber() {
    return number;
  }

  public String getChannel() {
    return channel;
  }

  public UUID getOrderId() {
    return orderId;
  }

  public String getPatientName() {
    return patientName;
  }

  public String getPatientPhone() {
    return patientPhone;
  }

  public String getPrescribedBy() {
    return prescribedBy;
  }

  public String getPrescriptionNumber() {
    return prescriptionNumber;
  }

  public String getTender() {
    return tender;
  }

  public String getTenderReference() {
    return tenderReference;
  }

  public Instant getSoldAt() {
    return soldAt;
  }

  public BigDecimal getSubtotal() {
    return subtotal;
  }

  public BigDecimal getDiscount() {
    return discount;
  }

  public BigDecimal getFee() {
    return fee;
  }

  public BigDecimal getPayable() {
    return payable;
  }

  public BigDecimal getPaid() {
    return paid;
  }

  public String getExtraType() {
    return extraType;
  }

  public BigDecimal getExtraValue() {
    return extraValue;
  }

  public String getIdempotencyKey() {
    return idempotencyKey;
  }

  public UUID getActorAccountId() {
    return actorAccountId;
  }

  public UUID getHospitalId() {
    return hospitalId;
  }

  public void assignHospital(UUID hospitalId) {
    this.hospitalId = hospitalId;
  }
}
