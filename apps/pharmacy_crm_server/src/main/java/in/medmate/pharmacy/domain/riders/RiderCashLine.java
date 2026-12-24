package in.medmate.pharmacy.domain.riders;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;
import org.hibernate.annotations.Immutable;

/** One entry with the two sums after it. A view: V59 defines it. */
@Entity
@Immutable
@Table(name = "rider_cash_line")
public class RiderCashLine {

  @Id private UUID id;

  @Column(name = "account_id")
  private UUID accountId;

  @Column(columnDefinition = "text")
  private String kind;

  private BigDecimal amount;

  private BigDecimal owed;

  @Column(name = "held_after")
  private BigDecimal heldAfter;

  @Column(name = "owed_after")
  private BigDecimal owedAfter;

  @Column(name = "order_id")
  private UUID orderId;

  @Column(name = "recorded_by")
  private UUID recordedBy;

  @Column(name = "recorded_at")
  private Instant recordedAt;

  @Column(columnDefinition = "text")
  private String method;

  @Column(columnDefinition = "text")
  private String reference;

  @Column(name = "photo_key", columnDefinition = "text")
  private String photoKey;

  @Column(name = "corrects_id")
  private UUID correctsId;

  @Column(name = "reason_code", columnDefinition = "text")
  private String reasonCode;

  @Column(columnDefinition = "text")
  private String note;

  @Column(name = "approval_id")
  private UUID approvalId;

  protected RiderCashLine() {}

  public UUID getId() {
    return id;
  }

  public String getKind() {
    return kind;
  }

  public BigDecimal getAmount() {
    return amount;
  }

  public BigDecimal getOwed() {
    return owed;
  }

  public BigDecimal getHeldAfter() {
    return heldAfter;
  }

  public BigDecimal getOwedAfter() {
    return owedAfter;
  }

  public UUID getOrderId() {
    return orderId;
  }

  public UUID getRecordedBy() {
    return recordedBy;
  }

  public Instant getRecordedAt() {
    return recordedAt;
  }

  public String getMethod() {
    return method;
  }

  public String getReference() {
    return reference;
  }

  public String getPhotoKey() {
    return photoKey;
  }

  public UUID getCorrectsId() {
    return correctsId;
  }

  public String getReasonCode() {
    return reasonCode;
  }

  public String getNote() {
    return note;
  }

  public UUID getApprovalId() {
    return approvalId;
  }
}
