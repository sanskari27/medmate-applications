package in.medmate.pharmacy.domain.reports;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

@Entity
@Table(name = "pharmacy_cash_opening")
public class PharmacyCashOpening {

  @Id
  @Column(name = "pharmacy_id")
  private UUID pharmacyId;

  @Column(nullable = false, precision = 14, scale = 2)
  private BigDecimal amount;

  @Column(name = "set_on", nullable = false)
  private LocalDate setOn;

  @Column(name = "actor_account_id", nullable = false)
  private UUID actorAccountId;

  @Column(name = "recorded_at", nullable = false)
  private Instant recordedAt;

  protected PharmacyCashOpening() {}

  public BigDecimal getAmount() {
    return amount;
  }
}
