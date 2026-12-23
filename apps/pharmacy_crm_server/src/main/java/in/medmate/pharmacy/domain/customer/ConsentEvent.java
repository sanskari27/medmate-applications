package in.medmate.pharmacy.domain.customer;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

/** One consent given or withdrawn. Rows are never changed. */
@Entity
@Table(name = "customer_consent_event")
public class ConsentEvent {

  @Id private UUID id;

  @Column(name = "account_id", nullable = false)
  private UUID accountId;

  @Column(nullable = false, columnDefinition = "text")
  private String consent;

  @Column(nullable = false)
  private boolean granted;

  @Column(name = "recorded_at", nullable = false)
  private Instant recordedAt;

  protected ConsentEvent() {}

  public static ConsentEvent of(UUID accountId, String consent, boolean granted, Instant at) {
    ConsentEvent row = new ConsentEvent();
    row.id = UUID.randomUUID();
    row.accountId = accountId;
    row.consent = consent;
    row.granted = granted;
    row.recordedAt = at;
    return row;
  }
}
