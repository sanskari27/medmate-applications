package in.medmate.pharmacy.domain.care;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

@Entity
@Table(name = "customer_prescription")
public class CustomerPrescription {

  @Id private UUID id;

  @Column(name = "account_id", nullable = false)
  private UUID accountId;

  @Column(nullable = false, columnDefinition = "text")
  private String source;

  @Column(name = "issued_on", nullable = false)
  private LocalDate issuedOn;

  @Column(name = "created_at", nullable = false)
  private Instant createdAt;

  protected CustomerPrescription() {}

  public static CustomerPrescription create(
      UUID accountId, String source, LocalDate issuedOn, Instant createdAt) {
    CustomerPrescription row = new CustomerPrescription();
    row.id = UUID.randomUUID();
    row.accountId = accountId;
    row.source = source;
    row.issuedOn = issuedOn;
    row.createdAt = createdAt;
    return row;
  }

  public UUID getId() {
    return id;
  }

  public String getSource() {
    return source;
  }

  public LocalDate getIssuedOn() {
    return issuedOn;
  }
}
