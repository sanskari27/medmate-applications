package in.medmate.pharmacy.domain.crm;

import in.medmate.pharmacy.domain.crm.PatientRules.Profile;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "patient")
public class Patient {

  private static final BigDecimal ZERO = new BigDecimal("0.00");

  @Id private UUID id;

  @Column(name = "pharmacy_id", nullable = false)
  private UUID pharmacyId;

  @Column(nullable = false, columnDefinition = "text")
  private String phone;

  @Column(nullable = false, columnDefinition = "text")
  private String name;

  @Column(nullable = false)
  private int orders;

  @Column(nullable = false)
  private int units;

  @Column(nullable = false, precision = 14, scale = 2)
  private BigDecimal spent;

  @Column(name = "paid_spend", nullable = false, precision = 14, scale = 2)
  private BigDecimal paidSpend;

  @Column(nullable = false)
  private boolean rx;

  @Column(name = "first_at", nullable = false)
  private Instant firstAt;

  @Column(name = "first_number", nullable = false, columnDefinition = "text")
  private String firstNumber;

  @Column(name = "last_at", nullable = false)
  private Instant lastAt;

  @Column(name = "udhaar_given", nullable = false, precision = 14, scale = 2)
  private BigDecimal udhaarGiven;

  @Column(name = "udhaar_returned", nullable = false, precision = 14, scale = 2)
  private BigDecimal udhaarReturned;

  @Column(nullable = false, precision = 14, scale = 2)
  private BigDecimal repaid;

  @Column(name = "redeemed_points", nullable = false)
  private int redeemedPoints;

  @Column(name = "credit_limit", nullable = false, precision = 14, scale = 2)
  private BigDecimal creditLimit;

  @Column(name = "customer_account_id")
  private UUID customerAccountId;

  private Integer age;

  @Column(columnDefinition = "text")
  private String gender;

  @Column(name = "blood_group", columnDefinition = "text")
  private String bloodGroup;

  @Column(columnDefinition = "text")
  private String dob;

  @Column(columnDefinition = "text")
  private String address;

  @Column(columnDefinition = "text")
  private String conditions;

  @Column(columnDefinition = "text")
  private String allergies;

  @Column(columnDefinition = "text")
  private String note;

  @Column(nullable = false)
  private boolean consent;

  @Column(nullable = false)
  private boolean chronic;

  protected Patient() {}

  public static Patient open(
      UUID pharmacyId, String phone, String name, String number, Instant soldAt) {
    Patient row = new Patient();
    row.id = UUID.randomUUID();
    row.pharmacyId = pharmacyId;
    row.phone = phone;
    row.name = name;
    row.orders = 0;
    row.units = 0;
    row.spent = ZERO;
    row.paidSpend = ZERO;
    row.rx = false;
    row.firstAt = soldAt;
    row.firstNumber = number;
    row.lastAt = soldAt;
    row.udhaarGiven = ZERO;
    row.udhaarReturned = ZERO;
    row.repaid = ZERO;
    row.redeemedPoints = 0;
    row.creditLimit = ZERO;
    row.consent = false;
    row.chronic = false;
    return row;
  }

  public void addSale(
      String saleName,
      String number,
      Instant soldAt,
      int saleUnits,
      BigDecimal payable,
      BigDecimal paid,
      BigDecimal udhaar,
      boolean prescribed) {
    if (soldAt.isBefore(firstAt) || (soldAt.equals(firstAt) && number.compareTo(firstNumber) < 0)) {
      this.name = saleName;
      this.firstAt = soldAt;
      this.firstNumber = number;
    }
    this.orders++;
    this.units += saleUnits;
    this.spent = spent.add(payable);
    this.paidSpend = paidSpend.add(paid);
    this.udhaarGiven = udhaarGiven.add(udhaar);
    if (prescribed) {
      this.rx = true;
    }
    if (soldAt.isAfter(lastAt)) {
      this.lastAt = soldAt;
    }
  }

  public void addReturned(BigDecimal amount) {
    this.udhaarReturned = udhaarReturned.add(amount);
  }

  public void addRepaid(BigDecimal amount) {
    this.repaid = repaid.add(amount);
  }

  public void addRedeemed(int points) {
    this.redeemedPoints += points;
  }

  public void profile(Profile profile) {
    this.age = profile.age();
    this.gender = profile.gender();
    this.bloodGroup = profile.bloodGroup();
    this.dob = profile.dob();
    this.address = profile.address();
    this.conditions = profile.conditions();
    this.creditLimit = profile.creditLimit();
    this.allergies = profile.allergies();
    this.note = profile.note();
    this.consent = profile.consent();
    this.chronic = profile.chronic();
  }

  public UUID getId() {
    return id;
  }

  public void link(UUID customerAccountId) {
    this.customerAccountId = customerAccountId;
  }

  public BigDecimal outstanding() {
    return PatientRules.outstanding(
        udhaarGiven, udhaarReturned, repaid, BigDecimal.valueOf(redeemedPoints).setScale(2));
  }

  public int availablePoints() {
    return PatientRules.points(paidSpend) - redeemedPoints;
  }

  public String getPhone() {
    return phone;
  }

  public String getName() {
    return name;
  }

  public int getOrders() {
    return orders;
  }

  public int getUnits() {
    return units;
  }

  public BigDecimal getSpent() {
    return spent;
  }

  public BigDecimal getPaidSpend() {
    return paidSpend;
  }

  public boolean isRx() {
    return rx;
  }

  public Instant getFirstAt() {
    return firstAt;
  }

  public Instant getLastAt() {
    return lastAt;
  }

  public BigDecimal getUdhaarGiven() {
    return udhaarGiven;
  }

  public BigDecimal getUdhaarReturned() {
    return udhaarReturned;
  }

  public BigDecimal getRepaid() {
    return repaid;
  }

  public int getRedeemedPoints() {
    return redeemedPoints;
  }

  public BigDecimal getCreditLimit() {
    return creditLimit;
  }

  public UUID getCustomerAccountId() {
    return customerAccountId;
  }

  public Integer getAge() {
    return age;
  }

  public String getGender() {
    return gender;
  }

  public String getBloodGroup() {
    return bloodGroup;
  }

  public String getDob() {
    return dob;
  }

  public String getAddress() {
    return address;
  }

  public String getConditions() {
    return conditions;
  }

  public String getAllergies() {
    return allergies;
  }

  public String getNote() {
    return note;
  }

  public boolean isConsent() {
    return consent;
  }

  public boolean isChronic() {
    return chronic;
  }
}
