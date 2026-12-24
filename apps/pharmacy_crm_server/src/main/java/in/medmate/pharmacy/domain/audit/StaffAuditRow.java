package in.medmate.pharmacy.domain.audit;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.hibernate.annotations.Immutable;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/** One change by MedMate staff or by the system. The database refuses to change or delete it. */
@Entity
@Immutable
@Table(name = "staff_audit")
public class StaffAuditRow {

  public static final String STARTED = "started";
  public static final String DONE = "done";

  /** The catalogue took nothing of it. */
  public static final String FAILED = "failed";

  /** Who did it, as it was at that time. The account id is empty for the system. */
  public record Person(UUID accountId, String name, String roles) {}

  /** The request that caused it. Both are empty for work on a timer. */
  public record Origin(String requestId, String networkAddress) {}

  @Id private UUID id;

  @Column(nullable = false)
  private Instant at;

  @Column(name = "actor_account_id")
  private UUID actorAccountId;

  @Column(name = "actor_name", columnDefinition = "text")
  private String actorName;

  @Column(name = "actor_roles", nullable = false, columnDefinition = "text")
  private String actorRoles;

  @Column(nullable = false, columnDefinition = "text")
  private String action;

  @Column(name = "record_type", nullable = false, columnDefinition = "text")
  private String recordType;

  @Column(name = "record_id", nullable = false, columnDefinition = "text")
  private String recordId;

  @JdbcTypeCode(SqlTypes.JSON)
  @Column(name = "before_values")
  private Map<String, Object> beforeValues;

  @JdbcTypeCode(SqlTypes.JSON)
  @Column(name = "after_values")
  private Map<String, Object> afterValues;

  @Column(name = "reason_code", columnDefinition = "text")
  private String reasonCode;

  @Column(columnDefinition = "text")
  private String reason;

  @Column(name = "approval_id")
  private UUID approvalId;

  @Column(columnDefinition = "text")
  private String mark;

  @Column(name = "bulk_id")
  private UUID bulkId;

  @Column(columnDefinition = "text")
  private String phase;

  @Column(name = "started_id")
  private UUID startedId;

  @Column(name = "request_id", columnDefinition = "text")
  private String requestId;

  @Column(name = "network_address", columnDefinition = "text")
  private String networkAddress;

  protected StaffAuditRow() {}

  public static StaffAuditRow of(
      AuditEntry entry, Person person, Origin origin, String phase, UUID startedId, Instant at) {
    StaffAuditRow row = new StaffAuditRow();
    row.id = UUID.randomUUID();
    row.at = at;
    row.actorAccountId = person.accountId();
    row.actorName = AuditFields.text(person.name());
    row.actorRoles = person.roles();
    row.action = entry.action;
    row.recordType = entry.recordType;
    row.recordId = entry.recordId;
    Set<String> changed = AuditFields.changed(entry.before, entry.after);
    row.beforeValues = AuditFields.stored(entry.recordType, entry.before, changed);
    row.afterValues = AuditFields.stored(entry.recordType, entry.after, changed);
    row.reasonCode = entry.reasonCode;
    row.reason = AuditFields.text(entry.reason);
    row.approvalId = entry.approvalId;
    row.mark = entry.mark;
    row.bulkId = entry.bulkId;
    row.phase = phase;
    row.startedId = startedId;
    row.requestId = origin.requestId();
    row.networkAddress = origin.networkAddress();
    return row;
  }

  public UUID getId() {
    return id;
  }

  public Instant getAt() {
    return at;
  }

  public UUID getActorAccountId() {
    return actorAccountId;
  }

  public String getActorName() {
    return actorName;
  }

  public String getActorRoles() {
    return actorRoles;
  }

  public String getAction() {
    return action;
  }

  public String getRecordType() {
    return recordType;
  }

  public String getRecordId() {
    return recordId;
  }

  public Map<String, Object> getBeforeValues() {
    return beforeValues;
  }

  public Map<String, Object> getAfterValues() {
    return afterValues;
  }

  public String getReasonCode() {
    return reasonCode;
  }

  public String getReason() {
    return reason;
  }

  public UUID getApprovalId() {
    return approvalId;
  }

  public String getMark() {
    return mark;
  }

  public UUID getBulkId() {
    return bulkId;
  }

  public String getPhase() {
    return phase;
  }

  public String getRequestId() {
    return requestId;
  }

  public String getNetworkAddress() {
    return networkAddress;
  }
}
