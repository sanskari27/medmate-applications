package in.medmate.pharmacy.application.audit;

import in.medmate.pharmacy.domain.approvals.ReasonCodes;
import in.medmate.pharmacy.domain.audit.AuditEntry;
import in.medmate.pharmacy.domain.audit.AuditRules;
import in.medmate.pharmacy.domain.audit.AuditRules.Days;
import in.medmate.pharmacy.domain.audit.StaffAuditRow;
import in.medmate.pharmacy.domain.identity.Account;
import in.medmate.pharmacy.domain.identity.PageRules;
import in.medmate.pharmacy.domain.identity.PhoneNumbers;
import in.medmate.pharmacy.domain.identity.StaffRight;
import in.medmate.pharmacy.domain.privacy.HealthAccess;
import in.medmate.pharmacy.persistence.audit.StaffAuditRepository;
import in.medmate.pharmacy.persistence.identity.AccountRepository;
import in.medmate.pharmacy.persistence.privacy.HealthAccessRepository;
import in.medmate.pharmacy.shared.clock.AppClock;
import in.medmate.pharmacy.shared.exception.ApiException;
import in.medmate.pharmacy.shared.security.CurrentPrincipal;
import java.time.Instant;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Supplier;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Compliance and admins read who changed and who opened what. */
@Service
public class AuditReader {

  /** The filters as they stand in the address. Everything but the two days may be empty. */
  public record Query(
      String from,
      String to,
      String person,
      String action,
      String recordType,
      String recordId,
      String mark,
      String page,
      String size) {}

  /** Subject holds the account ids of the customer, rider or owner, with a comma between them. */
  public record ViewQuery(
      String from,
      String to,
      String person,
      String subject,
      String kind,
      String page,
      String size) {}

  public record Row(
      UUID id,
      Instant at,
      UUID personId,
      String person,
      List<String> roles,
      String action,
      String recordType,
      String recordId,
      String recordName,
      String reasonCode,
      String reasonLabel,
      String reason,
      String mark,
      String phase) {}

  /** Names belong to the account and pharmacy ids in the two maps. */
  public record Detail(
      Row row,
      Map<String, Object> before,
      Map<String, Object> after,
      Map<String, String> names,
      UUID approvalId,
      UUID bulkId,
      String requestId,
      String networkAddress) {}

  public record Rows(List<Row> rows, int page, int size, long total) {}

  public record View(
      UUID id,
      Instant at,
      UUID personId,
      String person,
      UUID pharmacyId,
      UUID subjectId,
      String subject,
      String kind,
      String recordId,
      String detail,
      String reason,
      boolean refused) {}

  public record Views(List<View> rows, int page, int size, long total) {}

  public record Subject(List<UUID> accountIds) {}

  private final StaffAuditRepository audit;
  private final HealthAccessRepository views;
  private final AccountRepository accounts;
  private final AuditNames names;
  private final StaffAudit writer;
  private final AppClock clock;

  public AuditReader(
      StaffAuditRepository audit,
      HealthAccessRepository views,
      AccountRepository accounts,
      AuditNames names,
      StaffAudit writer,
      AppClock clock) {
    this.audit = audit;
    this.views = views;
    this.accounts = accounts;
    this.names = names;
    this.writer = writer;
    this.clock = clock;
  }

  @Transactional(readOnly = true)
  public Rows list(Query query) {
    reader();
    Days days = check(() -> AuditRules.days(query.from(), query.to()));
    PageRules.Page window = window(query.page(), query.size());
    String person = AuditRules.filter(query.person());
    Page<StaffAuditRow> found =
        audit.search(
            start(days),
            end(days),
            person,
            AuditRules.like(person),
            AuditRules.filter(query.action()),
            AuditRules.filter(query.recordType()),
            AuditRules.filter(query.recordId()),
            check(() -> AuditRules.mark(query.mark())),
            PageRequest.of(window.page() - 1, window.size()));
    Map<String, String> records = names.records(found.getContent());
    return new Rows(
        found.map(row -> row(row, records)).getContent(),
        window.page(),
        window.size(),
        found.getTotalElements());
  }

  @Transactional(readOnly = true)
  public Detail one(UUID id) {
    reader();
    StaffAuditRow row =
        audit.findById(id).orElseThrow(() -> ApiException.notFound("Audit row was not found"));
    return new Detail(
        row(row, names.records(List.of(row))),
        row.getBeforeValues(),
        row.getAfterValues(),
        names.values(row),
        row.getApprovalId(),
        row.getBulkId(),
        row.getRequestId(),
        row.getNetworkAddress());
  }

  /** Reading this list is written to the audit log. */
  @Transactional
  public Views views(ViewQuery query) {
    reader();
    Days days = check(() -> AuditRules.days(query.from(), query.to()));
    PageRules.Page window = window(query.page(), query.size());
    String kind = AuditRules.filter(query.kind());
    if (!kind.isEmpty() && !HealthAccess.KINDS.contains(kind)) {
      throw ApiException.badRequest("Kind is not recognised.");
    }
    String person = AuditRules.filter(query.person());
    String subject = AuditRules.filter(query.subject());
    Set<UUID> subjects = subjects(subject);
    Page<HealthAccess> found =
        views.search(
            start(days),
            end(days),
            subject.isEmpty(),
            subjects,
            kind,
            person,
            AuditRules.like(person),
            PageRequest.of(window.page() - 1, window.size()));
    String about = subject.isEmpty() ? "all" : ids(subjects);
    writer.write(
        AuditEntry.of("audit.views_read", "sensitive_views", about)
            .change(
                Map.of(),
                Map.of("from", days.from(), "to", days.to(), "person", person, "kind", kind)));
    Map<UUID, String> people = names.accounts(people(found.getContent()));
    return new Views(
        found.getContent().stream().map(view -> view(view, people)).toList(),
        window.page(),
        window.size(),
        found.getTotalElements());
  }

  /**
   * The accounts of a phone number. The number comes in the body, so that it stays out of page
   * addresses and server logs. One person can be a customer and a rider. Each search leaves a row,
   * also one that finds nobody: it tells whether a number has an account.
   */
  @Transactional(noRollbackFor = ApiException.class)
  public Subject subject(String phoneRaw) {
    reader();
    String phone = PhoneNumbers.normalize(phoneRaw);
    if (phone == null) {
      throw ApiException.badRequest("Enter a full phone number or an account id.");
    }
    List<UUID> found =
        accounts
            .findByPhoneAndAccountTypeIn(phone, List.of("customer", "rider", "pharmacy"))
            .stream()
            .map(Account::getId)
            .toList();
    writer.write(
        AuditEntry.of(
            "audit.subject_search", "sensitive_views", found.isEmpty() ? "unknown" : ids(found)));
    if (found.isEmpty()) {
      throw ApiException.notFound("No account has this phone number.");
    }
    return new Subject(found);
  }

  private static Set<UUID> subjects(String subject) {
    Set<UUID> found = new LinkedHashSet<>();
    if (!subject.isEmpty()) {
      try {
        for (String id : subject.split(",")) {
          found.add(UUID.fromString(id.trim()));
        }
      } catch (IllegalArgumentException exception) {
        throw ApiException.badRequest("Enter a full phone number or an account id.");
      }
    }
    return found;
  }

  private static String ids(Collection<UUID> subjects) {
    return String.join(",", subjects.stream().map(UUID::toString).toList());
  }

  private static Set<UUID> people(List<HealthAccess> rows) {
    Set<UUID> ids = new LinkedHashSet<>();
    for (HealthAccess row : rows) {
      ids.add(row.getActorAccountId());
      if (row.getSubjectAccountId() != null) {
        ids.add(row.getSubjectAccountId());
      }
    }
    return ids;
  }

  private static View view(HealthAccess row, Map<UUID, String> names) {
    return new View(
        row.getId(),
        row.getViewedAt(),
        row.getActorAccountId(),
        names.get(row.getActorAccountId()),
        row.getPharmacyId(),
        row.getSubjectAccountId(),
        names.get(row.getSubjectAccountId()),
        row.getKind(),
        row.getRecordId(),
        row.getDetail(),
        row.getReason(),
        row.isRefused());
  }

  private static Row row(StaffAuditRow row, Map<String, String> records) {
    return new Row(
        row.getId(),
        row.getAt(),
        row.getActorAccountId(),
        row.getActorName(),
        row.getActorRoles().isEmpty() ? List.of() : List.of(row.getActorRoles().split(",")),
        row.getAction(),
        row.getRecordType(),
        row.getRecordId(),
        records.get(row.getRecordId()),
        row.getReasonCode(),
        ReasonCodes.label(row.getRecordType(), row.getReasonCode()),
        row.getReason(),
        row.getMark(),
        row.getPhase());
  }

  private Instant start(Days days) {
    return days.from().atStartOfDay(clock.zone()).toInstant();
  }

  private Instant end(Days days) {
    return days.to().plusDays(1).atStartOfDay(clock.zone()).toInstant();
  }

  private static PageRules.Page window(String page, String size) {
    PageRules.Page window = PageRules.parse(page, size);
    if (window == null) {
      throw ApiException.badRequest("Page is not valid");
    }
    return window;
  }

  private static void reader() {
    if (!StaffRight.AUDIT_READ.allows(CurrentPrincipal.require())) {
      throw ApiException.forbidden("The audit log is for compliance and admins.");
    }
  }

  private static <T> T check(Supplier<T> call) {
    try {
      return call.get();
    } catch (AuditRules.Invalid invalid) {
      throw ApiException.badRequest(invalid.getMessage());
    }
  }
}
