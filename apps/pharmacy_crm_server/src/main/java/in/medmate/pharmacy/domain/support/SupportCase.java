package in.medmate.pharmacy.domain.support;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "support_case")
public class SupportCase {

  public static final String OPEN = "open";

  @Id private UUID id;

  @Column(name = "ticket_number", nullable = false, unique = true)
  private long ticketNumber;

  @Column(name = "pharmacy_id")
  private UUID pharmacyId;

  @Column(name = "opened_by", nullable = false)
  private UUID openedBy;

  @Column(nullable = false, columnDefinition = "text")
  private String subject;

  @Column(nullable = false, columnDefinition = "text")
  private String category;

  @Column(nullable = false, columnDefinition = "text")
  private String status;

  @Column(name = "assignee_id")
  private UUID assigneeId;

  @Column(name = "created_at", nullable = false)
  private Instant createdAt;

  @Column(name = "resolved_at")
  private Instant resolvedAt;

  @Column(name = "resolved_by")
  private UUID resolvedBy;

  @Column(name = "order_ref", columnDefinition = "text")
  private String orderRef;

  @Column(name = "bill_number", columnDefinition = "text")
  private String billNumber;

  protected SupportCase() {}

  public static SupportCase open(
      UUID pharmacyId,
      UUID openedBy,
      String subject,
      String category,
      long ticketNumber,
      String orderRef,
      String billNumber,
      Instant createdAt) {
    SupportCase row = new SupportCase();
    row.id = UUID.randomUUID();
    row.pharmacyId = pharmacyId;
    row.openedBy = openedBy;
    row.subject = subject;
    row.category = category;
    row.ticketNumber = ticketNumber;
    row.orderRef = orderRef;
    row.billNumber = billNumber;
    row.status = "waiting";
    row.createdAt = createdAt;
    return row;
  }

  public void claim(UUID assigneeId) {
    this.status = OPEN;
    this.assigneeId = assigneeId;
  }

  /** Back to the waiting queue, because nobody works on it any more. */
  public void release() {
    this.status = "waiting";
    this.assigneeId = null;
  }

  public void resolve(UUID resolvedBy, Instant resolvedAt) {
    this.status = "resolved";
    this.resolvedBy = resolvedBy;
    this.resolvedAt = resolvedAt;
  }

  public UUID getId() {
    return id;
  }

  public long getTicketNumber() {
    return ticketNumber;
  }

  public UUID getPharmacyId() {
    return pharmacyId;
  }

  public UUID getOpenedBy() {
    return openedBy;
  }

  public String getSubject() {
    return subject;
  }

  public String getCategory() {
    return category;
  }

  public String getStatus() {
    return status;
  }

  public UUID getAssigneeId() {
    return assigneeId;
  }

  public Instant getCreatedAt() {
    return createdAt;
  }

  public Instant getResolvedAt() {
    return resolvedAt;
  }

  public String getOrderRef() {
    return orderRef;
  }

  public String getBillNumber() {
    return billNumber;
  }
}
