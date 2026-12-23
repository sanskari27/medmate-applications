package in.medmate.pharmacy.domain.reports;

import com.fasterxml.jackson.databind.JsonNode;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.IdClass;
import jakarta.persistence.Table;
import java.io.Serializable;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.UUID;

/** Cash counted in the till at the start of one day. */
@Entity
@IdClass(PharmacyCashOpening.Key.class)
@Table(name = "pharmacy_cash_opening")
public class PharmacyCashOpening {

  public static final String CANNOT = "Opening cash cannot be entered";
  public static final String AMOUNT = "Enter the counted cash, 0 or more, with 2 decimals at most";
  public static final String DAY = "Choose today or an earlier day";
  private static final BigDecimal MAX = new BigDecimal("99999999.99");

  public record Key(UUID pharmacyId, LocalDate setOn) implements Serializable {}

  @Id
  @Column(name = "pharmacy_id")
  private UUID pharmacyId;

  @Id
  @Column(name = "set_on")
  private LocalDate setOn;

  @Column(nullable = false, precision = 14, scale = 2)
  private BigDecimal amount;

  @Column(name = "actor_account_id", nullable = false)
  private UUID actorAccountId;

  @Column(name = "recorded_at", nullable = false)
  private Instant recordedAt;

  protected PharmacyCashOpening() {}

  public static PharmacyCashOpening counted(
      UUID pharmacyId, LocalDate day, BigDecimal amount, UUID actorId, Instant now) {
    PharmacyCashOpening row = new PharmacyCashOpening();
    row.pharmacyId = pharmacyId;
    row.setOn = day;
    row.amount = amount;
    row.actorAccountId = actorId;
    row.recordedAt = now;
    return row;
  }

  public static LocalDate day(JsonNode body, LocalDate today) {
    if (body == null || !body.hasNonNull("day")) {
      return today;
    }
    try {
      LocalDate day = LocalDate.parse(body.get("day").asText());
      if (!day.isAfter(today)) {
        return day;
      }
    } catch (DateTimeParseException exception) {
      throw new ReportMoney.Invalid(DAY);
    }
    throw new ReportMoney.Invalid(DAY);
  }

  public static BigDecimal amount(JsonNode body) {
    try {
      BigDecimal amount =
          new BigDecimal(body == null ? "" : body.path("amount").asText()).stripTrailingZeros();
      if (amount.signum() >= 0 && amount.scale() <= 2 && amount.compareTo(MAX) <= 0) {
        return amount.setScale(2);
      }
    } catch (NumberFormatException exception) {
      throw new ReportMoney.Invalid(AMOUNT);
    }
    throw new ReportMoney.Invalid(AMOUNT);
  }

  public BigDecimal getAmount() {
    return amount;
  }
}
