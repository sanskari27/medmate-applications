package in.medmate.pharmacy.application.approvals;

import in.medmate.pharmacy.application.approvals.ApprovalAction.Sheet;
import in.medmate.pharmacy.application.approvals.ApprovalAction.Warning;
import in.medmate.pharmacy.application.approvals.Approvals.Held;
import in.medmate.pharmacy.application.approvals.Approvals.Saved;
import in.medmate.pharmacy.application.approvals.SecondPerson.Counted;
import in.medmate.pharmacy.application.approvals.SecondPerson.Why;
import in.medmate.pharmacy.application.audit.AuditNames;
import in.medmate.pharmacy.domain.approvals.ApprovalRequest;
import in.medmate.pharmacy.domain.approvals.ApprovalRules;
import in.medmate.pharmacy.domain.identity.PageRules;
import in.medmate.pharmacy.domain.identity.StaffRight;
import in.medmate.pharmacy.persistence.approvals.ApprovalRequestRepository;
import in.medmate.pharmacy.persistence.identity.AccountRepository;
import in.medmate.pharmacy.shared.clock.AppClock;
import in.medmate.pharmacy.shared.exception.ApiException;
import in.medmate.pharmacy.shared.security.CurrentPrincipal;
import in.medmate.pharmacy.shared.security.Principal;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Admins read every request. Everybody else reads their own. */
@Service
public class ApprovalReader {

  private static final Pattern AMOUNT = Pattern.compile("\\d{1,10}(?:\\.\\d{1,2})?");

  private static final Set<String> STATES =
      Set.of(
          "",
          ApprovalRequest.WAITING,
          ApprovalRequest.APPROVED,
          ApprovalRequest.REJECTED,
          ApprovalRequest.WITHDRAWN,
          ApprovalRequest.EXPIRED,
          ApprovalRequest.FAILED);

  /** The receiver and the target are links. Their pages check the right again. */
  public record Row(
      UUID id,
      String type,
      String title,
      String state,
      String targetType,
      String targetId,
      String amount,
      String receiverType,
      UUID receiverId,
      String receiver,
      String reason,
      UUID askedById,
      String askedBy,
      Instant askedAt,
      String decidedBy,
      Instant decidedAt,
      String note,
      boolean singleAdmin,
      Instant runsAt,
      Instant expiresAt) {}

  /**
   * @param expiresAfter hours until a request ends that nobody decides
   */
  public record Rows(List<Row> rows, int page, int size, long total, long expiresAfter) {}

  /**
   * The earlier requests are about the same receiver, or about the same record without one.
   *
   * @param held null when the reader can approve the request now, as far as time is concerned
   */
  public record Detail(Row request, Why why, Sheet sheet, List<Row> earlier, Held held) {}

  private final ApprovalRequestRepository requests;
  private final Approvals approvals;
  private final SecondPerson second;
  private final AccountRepository accounts;
  private final AuditNames names;
  private final AppClock clock;

  public ApprovalReader(
      ApprovalRequestRepository requests,
      Approvals approvals,
      SecondPerson second,
      AccountRepository accounts,
      AuditNames names,
      AppClock clock) {
    this.requests = requests;
    this.approvals = approvals;
    this.second = second;
    this.accounts = accounts;
    this.names = names;
    this.clock = clock;
  }

  @Transactional(readOnly = true)
  public Rows all(String state, String page, String size) {
    return search(require(StaffRight.APPROVALS_ACT), true, state, page, size);
  }

  @Transactional(readOnly = true)
  public Rows mine(String state, String page, String size) {
    return search(require(StaffRight.APPROVALS_PREPARE), false, state, page, size);
  }

  @Transactional(readOnly = true)
  public Detail detail(UUID id) {
    Principal actor = require(StaffRight.APPROVALS_PREPARE);
    ApprovalRequest row =
        requests
            .findById(id)
            // Somebody else's request does not exist for this person.
            .filter(found -> readable(actor, found))
            .orElseThrow(() -> ApiException.notFound("Request was not found"));
    if (!open(actor, row)) {
      throw ApiException.forbidden("This request is about records that your role cannot read.");
    }
    Saved saved = approvals.saved(row);
    List<ApprovalRequest> earlier =
        row.getReceiverId() == null
            ? requests.findTop10ByTargetTypeAndTargetIdAndIdNotOrderByAskedAtDesc(
                row.getTargetType(), row.getTargetId(), id)
            : requests.findTop10ByReceiverIdAndIdNotOrderByAskedAtDesc(row.getReceiverId(), id);
    Sheet sheet = approvals.action(row.getType()).sheet(id, saved.values(), saved.state());
    return new Detail(
        rows(actor, List.of(row)).get(0),
        seen(actor, saved.why()),
        new Sheet(sheet.facts(), sheet.changes(), sheet.items(), warnings(row, sheet.warnings())),
        rows(actor, earlier.stream().filter(other -> open(actor, other)).toList()),
        row.waiting() ? approvals.held(row, actor.accountId()).orElse(null) : null);
  }

  /** Without the details, because the person can have lost the right to read them. */
  @Transactional(readOnly = true)
  public Row own(UUID id) {
    return rows(require(StaffRight.APPROVALS_PREPARE), List.of(requests.findById(id).orElseThrow()))
        .get(0);
  }

  /**
   * Why an action would need a second person now, before somebody asks for it.
   *
   * @param receiverId null for an action that pays nobody
   */
  @Transactional(readOnly = true)
  public Why why(String type, UUID receiverId, String amount) {
    Principal actor = require(StaffRight.APPROVALS_PREPARE);
    ApprovalAction action =
        approvals
            .find(type)
            .orElseThrow(() -> ApiException.badRequest("This action is not known."));
    if (!action.right().allows(actor)) {
      throw ApiException.forbidden("This action is not allowed.");
    }
    if (!action.pays()) {
      if (receiverId != null || amount != null) {
        throw ApiException.badRequest("This action pays nobody.");
      }
      return second.why(action, null, null);
    }
    if (receiverId == null || amount == null || !AMOUNT.matcher(amount).matches()) {
      throw ApiException.badRequest("The receiver or the amount is not valid.");
    }
    return seen(actor, second.why(action, receiverId, new BigDecimal(amount)));
  }

  /** Without the numbers of requests that this person cannot open. */
  private Why seen(Principal actor, Why why) {
    if (StaffRight.APPROVALS_ACT.allows(actor)) {
      return why;
    }
    Set<UUID> own =
        requests
            .findAllById(
                why.counted().stream().map(Counted::approvalId).filter(Objects::nonNull).toList())
            .stream()
            .filter(row -> readable(actor, row))
            .map(ApprovalRequest::getId)
            .collect(Collectors.toSet());
    return why.only(own);
  }

  private static boolean readable(Principal actor, ApprovalRequest row) {
    return StaffRight.APPROVALS_ACT.allows(actor) || row.getAskedBy().equals(actor.accountId());
  }

  private List<Warning> warnings(ApprovalRequest row, List<Warning> known) {
    if (!row.waiting()
        || accounts
            .findById(row.getAskedBy())
            .filter(person -> person.mayAct(clock.instant()))
            .isPresent()) {
      return known;
    }
    List<Warning> warnings = new ArrayList<>(known);
    warnings.add(new Warning("The person who asked is no longer active at MedMate.", null));
    return warnings;
  }

  private Rows search(
      Principal actor, boolean everybody, String stateRaw, String pageRaw, String sizeRaw) {
    String state = stateRaw == null ? "" : stateRaw.trim();
    PageRules.Page window = PageRules.parse(pageRaw, sizeRaw);
    if (!STATES.contains(state) || window == null) {
      throw ApiException.badRequest("State or page is not valid");
    }
    Sort sort = Sort.by("askedAt", "id");
    // Waiting work is oldest first, everything else newest first.
    if (!ApprovalRequest.WAITING.equals(state)) {
      sort = sort.descending();
    }
    Page<ApprovalRequest> found =
        requests.search(
            state,
            everybody,
            actor.accountId(),
            PageRequest.of(window.page() - 1, window.size(), sort));
    return new Rows(
        rows(actor, found.getContent()),
        window.page(),
        window.size(),
        found.getTotalElements(),
        ApprovalRules.EXPIRES_AFTER.toHours());
  }

  private List<Row> rows(Principal actor, List<ApprovalRequest> found) {
    Set<UUID> people = new LinkedHashSet<>();
    Set<UUID> shops = new LinkedHashSet<>();
    for (ApprovalRequest row : found) {
      people.add(row.getAskedBy());
      if (row.getDecidedBy() != null) {
        people.add(row.getDecidedBy());
      }
      if (row.getReceiverId() != null) {
        ("pharmacy".equals(row.getReceiverType()) ? shops : people).add(row.getReceiverId());
      }
    }
    Map<UUID, String> known = new HashMap<>(names.accounts(people));
    known.putAll(names.pharmacies(shops));
    return found.stream().map(row -> row(row, known, open(actor, row))).toList();
  }

  /** A person who lost the role still sees that the request exists, but not whom it is about. */
  private boolean open(Principal actor, ApprovalRequest row) {
    return approvals.action(row.getType()).right().allows(actor);
  }

  private Row row(ApprovalRequest row, Map<UUID, String> known, boolean open) {
    return new Row(
        row.getId(),
        row.getType(),
        approvals.action(row.getType()).title(),
        row.getState(),
        row.getTargetType(),
        row.getTargetId(),
        row.getAmount() == null ? null : row.getAmount().toPlainString(),
        row.getReceiverType(),
        row.getReceiverId(),
        open ? known.get(row.getReceiverId()) : null,
        row.getReason(),
        row.getAskedBy(),
        known.get(row.getAskedBy()),
        row.getAskedAt(),
        known.get(row.getDecidedBy()),
        row.getDecidedAt(),
        row.getNote(),
        row.isSingleAdmin(),
        row.runsAt(),
        row.expiresAt());
  }

  private static Principal require(StaffRight right) {
    Principal actor = CurrentPrincipal.require();
    if (!right.allows(actor)) {
      throw ApiException.forbidden("Requests are not available");
    }
    return actor;
  }
}
