package in.medmate.pharmacy.domain.customer;

import in.medmate.pharmacy.domain.customer.AddressRules.Draft;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "customer_delivery_address")
public class DeliveryAddress {

  @Id private UUID id;

  @Column(name = "account_id", nullable = false)
  private UUID accountId;

  @Column(nullable = false, columnDefinition = "text")
  private String label;

  @Column(nullable = false, columnDefinition = "text")
  private String line1;

  @Column(nullable = false, columnDefinition = "text")
  private String line2;

  @Column(columnDefinition = "text")
  private String landmark;

  @Column(nullable = false, columnDefinition = "text")
  private String city;

  @Column(nullable = false, columnDefinition = "text")
  private String pincode;

  @Column(nullable = false)
  private double latitude;

  @Column(nullable = false)
  private double longitude;

  @Column(name = "receiver_name", nullable = false, columnDefinition = "text")
  private String receiverName;

  @Column(name = "receiver_phone", nullable = false, columnDefinition = "text")
  private String receiverPhone;

  @Column(name = "call_on_arrival", nullable = false)
  private boolean callOnArrival;

  @Column(name = "leave_with_security", nullable = false)
  private boolean leaveWithSecurity;

  @Column(name = "dont_ring_bell", nullable = false)
  private boolean dontRingBell;

  @Column(name = "lift_not_working", nullable = false)
  private boolean liftNotWorking;

  @Column(name = "rider_note", columnDefinition = "text")
  private String riderNote;

  @Column(nullable = false)
  private boolean selected;

  @Column(name = "created_at", nullable = false)
  private Instant createdAt;

  @Column(name = "updated_at", nullable = false)
  private Instant updatedAt;

  protected DeliveryAddress() {}

  public static DeliveryAddress create(UUID accountId, Draft draft, Instant now) {
    DeliveryAddress row = new DeliveryAddress();
    row.id = UUID.randomUUID();
    row.accountId = accountId;
    row.createdAt = now;
    row.apply(draft, now);
    return row;
  }

  public void apply(Draft draft, Instant now) {
    this.label = draft.label();
    this.line1 = draft.line1();
    this.line2 = draft.line2();
    this.landmark = draft.landmark();
    this.city = draft.city();
    this.pincode = draft.pincode();
    this.latitude = draft.latitude();
    this.longitude = draft.longitude();
    this.receiverName = draft.receiverName();
    this.receiverPhone = draft.receiverPhone();
    this.callOnArrival = draft.callOnArrival();
    this.leaveWithSecurity = draft.leaveWithSecurity();
    this.dontRingBell = draft.dontRingBell();
    this.liftNotWorking = draft.liftNotWorking();
    this.riderNote = draft.riderNote();
    this.selected = draft.selected();
    this.updatedAt = now;
  }

  public void selected(boolean selected, Instant now) {
    this.selected = selected;
    this.updatedAt = now;
  }

  public AddressRules.Draft draft() {
    return new Draft(
        label,
        line1,
        line2,
        landmark,
        city,
        pincode,
        latitude,
        longitude,
        receiverName,
        receiverPhone,
        callOnArrival,
        leaveWithSecurity,
        dontRingBell,
        liftNotWorking,
        selected,
        riderNote);
  }

  public UUID getId() {
    return id;
  }

  public String getLabel() {
    return label;
  }

  public String getLine1() {
    return line1;
  }

  public String getLine2() {
    return line2;
  }

  public String getLandmark() {
    return landmark;
  }

  public String getCity() {
    return city;
  }

  public String getPincode() {
    return pincode;
  }

  public double getLatitude() {
    return latitude;
  }

  public double getLongitude() {
    return longitude;
  }

  public String getReceiverName() {
    return receiverName;
  }

  public String getReceiverPhone() {
    return receiverPhone;
  }

  public boolean isCallOnArrival() {
    return callOnArrival;
  }

  public boolean isLeaveWithSecurity() {
    return leaveWithSecurity;
  }

  public boolean isDontRingBell() {
    return dontRingBell;
  }

  public boolean isLiftNotWorking() {
    return liftNotWorking;
  }

  public String getRiderNote() {
    return riderNote;
  }

  public boolean isSelected() {
    return selected;
  }

  public Instant getCreatedAt() {
    return createdAt;
  }

  public Instant getUpdatedAt() {
    return updatedAt;
  }
}
