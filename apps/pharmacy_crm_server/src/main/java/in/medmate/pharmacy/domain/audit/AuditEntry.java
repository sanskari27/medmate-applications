package in.medmate.pharmacy.domain.audit;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

/**
 * What one change did to one record. The writer adds the person, the time and the request. Fields
 * go through {@link AuditFields}, so pass old and new values as they are.
 */
public final class AuditEntry {

  final String action;
  final String recordType;
  final String recordId;
  final Map<String, Object> before = new LinkedHashMap<>();
  final Map<String, Object> after = new LinkedHashMap<>();
  String reasonCode;
  String reason;
  UUID approvalId;
  String mark;
  UUID bulkId;

  private AuditEntry(String action, String recordType, String recordId) {
    this.action = action;
    this.recordType = recordType;
    this.recordId = recordId;
  }

  /** The action is the name from the documents, for example {@code payout.paid}. */
  public static AuditEntry of(String action, String recordType, Object recordId) {
    return new AuditEntry(action, recordType, recordId.toString());
  }

  /** An entry whose fields are all unchanged leaves no row. */
  public AuditEntry change(String field, Object from, Object to) {
    before.put(field, from);
    after.put(field, to);
    return this;
  }

  public AuditEntry change(Map<String, ?> from, Map<String, ?> to) {
    before.putAll(from);
    after.putAll(to);
    return this;
  }

  public AuditEntry reason(String text) {
    return reason(null, text);
  }

  public AuditEntry reason(String code, String text) {
    this.reasonCode = code;
    this.reason = text;
    return this;
  }

  public AuditEntry approval(UUID id) {
    this.approvalId = id;
    return this;
  }

  /** One of {@link AuditRules#MARKS}. */
  public AuditEntry mark(String value) {
    this.mark = value;
    return this;
  }

  /** The mark of work that no person started, unless a more exact one is set. */
  public AuditEntry unattended() {
    return mark == null ? mark("system") : this;
  }

  /** One id for all rows of one bulk action. */
  public AuditEntry bulk(UUID id) {
    this.bulkId = id;
    return mark("bulk");
  }

  /** False when the caller named fields and none of them changed. */
  public boolean changed() {
    return before.isEmpty() && after.isEmpty() || !AuditFields.changed(before, after).isEmpty();
  }
}
