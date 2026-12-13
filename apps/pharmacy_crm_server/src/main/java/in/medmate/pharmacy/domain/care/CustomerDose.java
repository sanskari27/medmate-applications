package in.medmate.pharmacy.domain.care;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.UUID;

@Entity
@Table(name = "customer_dose")
public class CustomerDose {

  @Id private UUID id;

  @Column(name = "account_id", nullable = false)
  private UUID accountId;

  @Column(name = "medicine_id", nullable = false)
  private UUID medicineId;

  @Column(name = "member_id", nullable = false)
  private UUID memberId;

  @Column(name = "scheduled_on", nullable = false)
  private LocalDate scheduledOn;

  @Column(name = "scheduled_at", nullable = false)
  private LocalTime scheduledAt;

  @Column(nullable = false, columnDefinition = "text")
  private String status;

  @Column(name = "acted_at")
  private Instant actedAt;

  @Column(name = "units_removed", precision = 12, scale = 2)
  private BigDecimal unitsRemoved;

  protected CustomerDose() {}

  public static CustomerDose pending(
      UUID accountId, UUID medicineId, UUID memberId, LocalDate day, LocalTime time) {
    CustomerDose row = new CustomerDose();
    row.id = UUID.randomUUID();
    row.accountId = accountId;
    row.medicineId = medicineId;
    row.memberId = memberId;
    row.scheduledOn = day;
    row.scheduledAt = time;
    row.status = "pending";
    return row;
  }

  public static CustomerDose existing(
      UUID accountId,
      UUID medicineId,
      UUID memberId,
      LocalDate day,
      LocalTime time,
      String status,
      BigDecimal unitsRemoved) {
    CustomerDose row = pending(accountId, medicineId, memberId, day, time);
    row.status = status;
    row.unitsRemoved = unitsRemoved;
    return row;
  }

  public UUID getId() {
    return id;
  }

  public UUID getMedicineId() {
    return medicineId;
  }

  public UUID getMemberId() {
    return memberId;
  }

  public LocalDate getScheduledOn() {
    return scheduledOn;
  }

  public LocalTime getScheduledAt() {
    return scheduledAt;
  }

  public String getStatus() {
    return status;
  }

  public BigDecimal getUnitsRemoved() {
    return unitsRemoved;
  }
}
