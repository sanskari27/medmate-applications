package in.medmate.pharmacy.domain.care;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

@Entity
@Table(name = "customer_medicine")
public class CustomerMedicine {

  @Id private UUID id;

  @Column(name = "account_id", nullable = false)
  private UUID accountId;

  @Column(name = "member_id", nullable = false)
  private UUID memberId;

  @Column(name = "prescription_line_id")
  private UUID prescriptionLineId;

  @Column(name = "product_id", columnDefinition = "text")
  private String productId;

  @Column(nullable = false, columnDefinition = "text")
  private String name;

  @Column(name = "dose_amount", nullable = false, precision = 12, scale = 2)
  private BigDecimal doseAmount;

  @Column(name = "dose_unit", nullable = false, columnDefinition = "text")
  private String doseUnit;

  @Column(nullable = false, columnDefinition = "text")
  private String food;

  @Column(nullable = false, columnDefinition = "text")
  private String weekdays;

  @Column(name = "starts_on", nullable = false)
  private LocalDate startsOn;

  @Column(name = "ends_on")
  private LocalDate endsOn;

  @Column(name = "stock_units", nullable = false, precision = 12, scale = 2)
  private BigDecimal stockUnits;

  @Column(name = "units_per_dose", nullable = false, precision = 12, scale = 2)
  private BigDecimal unitsPerDose;

  @Column(nullable = false)
  private boolean reminders;

  @Column(columnDefinition = "text")
  private String note;

  @Column(name = "completed_at")
  private Instant completedAt;

  @Column(name = "created_at", nullable = false)
  private Instant createdAt;

  @Column(name = "updated_at", nullable = false)
  private Instant updatedAt;

  protected CustomerMedicine() {}

  public static CustomerMedicine create(
      UUID accountId,
      UUID memberId,
      UUID prescriptionLineId,
      String productId,
      String name,
      BigDecimal doseAmount,
      String doseUnit,
      String food,
      String weekdays,
      LocalDate startsOn,
      LocalDate endsOn,
      BigDecimal stockUnits,
      boolean reminders,
      String note,
      Instant now) {
    CustomerMedicine row = new CustomerMedicine();
    row.id = UUID.randomUUID();
    row.accountId = accountId;
    row.createdAt = now;
    row.apply(
        memberId,
        productId,
        name,
        doseAmount,
        doseUnit,
        food,
        weekdays,
        startsOn,
        endsOn,
        stockUnits,
        reminders,
        note,
        now);
    row.prescriptionLineId = prescriptionLineId;
    return row;
  }

  public void apply(
      UUID memberId,
      String productId,
      String name,
      BigDecimal doseAmount,
      String doseUnit,
      String food,
      String weekdays,
      LocalDate startsOn,
      LocalDate endsOn,
      BigDecimal stockUnits,
      boolean reminders,
      String note,
      Instant now) {
    this.memberId = memberId;
    this.productId = productId;
    this.name = name;
    this.doseAmount = doseAmount;
    this.doseUnit = doseUnit;
    this.food = food;
    this.weekdays = weekdays;
    this.startsOn = startsOn;
    this.endsOn = endsOn;
    this.stockUnits = stockUnits;
    this.unitsPerDose = doseAmount;
    this.reminders = reminders;
    this.note = note;
    this.updatedAt = now;
  }

  public void addStock(BigDecimal delta, Instant now) {
    stockUnits = stockUnits.add(delta);
    updatedAt = now;
  }

  public void markComplete(LocalDate endsOn, Instant now) {
    this.endsOn = endsOn;
    this.reminders = false;
    this.completedAt = now;
    this.updatedAt = now;
  }

  public UUID getId() {
    return id;
  }

  public UUID getMemberId() {
    return memberId;
  }

  public String getProductId() {
    return productId;
  }

  public String getName() {
    return name;
  }

  public BigDecimal getDoseAmount() {
    return doseAmount;
  }

  public String getDoseUnit() {
    return doseUnit;
  }

  public String getFood() {
    return food;
  }

  public String getWeekdays() {
    return weekdays;
  }

  public LocalDate getStartsOn() {
    return startsOn;
  }

  public LocalDate getEndsOn() {
    return endsOn;
  }

  public BigDecimal getStockUnits() {
    return stockUnits;
  }

  public BigDecimal getUnitsPerDose() {
    return unitsPerDose;
  }

  public boolean isReminders() {
    return reminders;
  }

  public String getNote() {
    return note;
  }

  public Instant getCompletedAt() {
    return completedAt;
  }
}
