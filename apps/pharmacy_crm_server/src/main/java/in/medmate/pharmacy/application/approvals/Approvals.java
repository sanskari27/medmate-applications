package in.medmate.pharmacy.application.approvals;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import in.medmate.pharmacy.application.approvals.ApprovalAction.Run;
import in.medmate.pharmacy.application.approvals.SecondPerson.Why;
import in.medmate.pharmacy.application.audit.StaffAudit;
import in.medmate.pharmacy.application.messages.Outbox;
import in.medmate.pharmacy.domain.approvals.ApprovalRequest;
import in.medmate.pharmacy.domain.approvals.ApprovalRequest.Receiver;
import in.medmate.pharmacy.domain.approvals.ApprovalRequest.Target;
import in.medmate.pharmacy.domain.approvals.ApprovalRules;
import in.medmate.pharmacy.domain.audit.AuditEntry;
import in.medmate.pharmacy.domain.audit.AuditFields;
import in.medmate.pharmacy.domain.audit.AuditRules;
import in.medmate.pharmacy.domain.identity.StaffRight;
import in.medmate.pharmacy.persistence.approvals.ApprovalRequestRepository;
import in.medmate.pharmacy.persistence.approvals.ReceiverSum;
import in.medmate.pharmacy.persistence.audit.StaffAuditRepository;
import in.medmate.pharmacy.persistence.identity.AccountRepository;
import in.medmate.pharmacy.persistence.identity.AccountRepository.Named;
import in.medmate.pharmacy.shared.clock.AppClock;
import in.medmate.pharmacy.shared.exception.ApiException;
import in.medmate.pharmacy.shared.security.CurrentPrincipal;
import in.medmate.pharmacy.shared.security.Principal;
import in.medmate.pharmacy.shared.security.SecretText;
import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Holds an action back until a second person has decided. The action runs with the values that were
 * saved when it was asked for, and it runs together with the decision or not at all.
 */
@Service
public class Approvals {

  static final String CHANGED = "This changed. Prepare it again.";
  static final String TWICE = "This already waits for approval.";
  static final String OWN = "You asked for this, so another admin must decide it.";
  static final String BROKEN = "The action could not be completed. Prepare it again.";
  static final String NO_ALERT =
      "You are the only active admin, so an alert must go to your email address before this can wait."
          + " Add and confirm an address on the page Your account first.";

  private static final Logger log = LoggerFactory.getLogger(Approvals.class);
  private static final DateTimeFormatter WHEN =
      DateTimeFormatter.ofPattern("d MMMM yyyy, HH:mm", Locale.ENGLISH);

  /**
   * @param receiver null for an action that pays nobody
   * @param values what the action needs later, as a map or a record. Money is text
   */
  public record Ask(String type, Target target, Receiver receiver, Object values, String reason) {}

  /** What a feature paid after this moment, and what is approved and not paid yet. */
  @FunctionalInterface
  public interface Committed {
    List<ReceiverSum> sums(Collection<UUID> receiverIds, Instant since);
  }

  /** For the person who asked. {@code runsAt} is set only for the only admin. */
  public record Receipt(UUID id, String title, Instant expiresAt, Instant runsAt) {}

  /**
   * This admin cannot approve the request now.
   *
   * @param until when the answer changes, or null when it never does
   * @param why for the page: the reason, and who can decide
   */
  public record Held(Instant until, String why) {}

  record Saved(JsonNode values, JsonNode state, Why why) {}

  /** The work was rolled back, and the request must still be closed. */
  private static final class Failed extends RuntimeException {
    Failed(String message, Throwable cause) {
      super(message, cause);
    }
  }

  private final Map<String, ApprovalAction> actions;
  private final ApprovalRequestRepository requests;
  private final AccountRepository accounts;
  private final Outbox outbox;
  private final StaffAudit audit;
  private final SecretText secrets;
  private final SecondPerson second;
  private final ObjectMapper json;
  private final TransactionTemplate transactions;
  private final AppClock clock;
  private final StaffAuditRepository staffLog;

  public Approvals(
      List<ApprovalAction> actions,
      ApprovalRequestRepository requests,
      AccountRepository accounts,
      Outbox outbox,
      StaffAudit audit,
      SecretText secrets,
      SecondPerson second,
      ObjectMapper json,
      TransactionTemplate transactions,
      AppClock clock,
      StaffAuditRepository staffLog) {
    this.actions =
        actions.stream().collect(Collectors.toMap(ApprovalAction::type, Function.identity()));
    this.requests = requests;
    this.accounts = accounts;
    this.outbox = outbox;
    this.audit = audit;
    this.secrets = secrets;
    this.second = second;
    this.json = json;
    this.transactions = transactions;
    this.clock = clock;
    this.staffLog = staffLog;
  }

  // ---- for the features

  /** Saves the request. Check first that the action is allowed now. Nothing else changes. */
  @Transactional(propagation = Propagation.MANDATORY)
  public Receipt ask(Ask ask) {
    Principal actor = CurrentPrincipal.require();
    ApprovalAction action = action(ask.type());
    if (!action.right().allows(actor)) {
      throw ApiException.forbidden("This action is not allowed.");
    }
    String reason = reason(ask.reason());
    JsonNode values = tree(ask.values());
    // Locks the target, so two requests for it are made one after the other.
    JsonNode state = tree(action.state(values));
    Target target = ask.target();
    if (waitingFor(ask.type(), target).isPresent()) {
      throw ApiException.conflict(TWICE);
    }
    Receiver receiver = ask.receiver();
    Why why =
        second.why(
            action,
            receiver == null ? null : receiver.id(),
            receiver == null ? null : receiver.amount());
    boolean alone = onlyAdmin(actor.accountId());
    ApprovalRequest row =
        new ApprovalRequest(
            ask.type(),
            target,
            receiver,
            secrets.convertToDatabaseColumn(
                text(Map.of("values", values, "state", state, "why", why))),
            AuditFields.text(reason),
            actor.accountId(),
            alone,
            clock.instant());
    try {
      requests.saveAndFlush(row);
    } catch (DataIntegrityViolationException exception) {
      throw ApiException.conflict(TWICE);
    }
    if (alone && alert(action, row) == 0) {
      throw ApiException.conflict(NO_ALERT);
    }
    AuditEntry entry =
        entry(row, "approval.request")
            .change("approval", null, row.getState())
            .change("amount", null, row.getAmount())
            .reason(reason);
    audit.write(alone ? entry.mark("single_admin") : entry);
    return new Receipt(row.getId(), action.title(), row.expiresAt(), row.runsAt());
  }

  /**
   * True when one person can pay this alone. It locks the receiver until the transaction ends, so
   * that two payments at the same moment cannot both stay below the limit. Lock the payment itself
   * before you call this.
   */
  public boolean alone(
      String receiverType, UUID receiverId, BigDecimal amount, Committed committed) {
    requests.lockReceiver(receiverType + ":" + receiverId);
    // Read only now, when nobody else can pay this receiver.
    return ApprovalRules.alone(
        used(receiverType, List.of(receiverId), committed).get(receiverId), amount);
  }

  /**
   * Holds one more thing that two receivers can share, such as a bank account, until the
   * transaction ends. Call it before {@link #alone}. The key must not contain a readable number.
   */
  @Transactional(propagation = Propagation.MANDATORY)
  public void share(String key) {
    requests.lockReceiver(key);
  }

  /** What one person can still pay to each receiver now. For a list only, it locks nothing. */
  public Map<UUID, BigDecimal> room(
      String receiverType, Collection<UUID> ids, Committed committed) {
    Map<UUID, BigDecimal> room = used(receiverType, ids, committed);
    room.replaceAll((id, used) -> ApprovalRules.room(used));
    return room;
  }

  /** The state of the request that a payment belongs to, while somebody can still decide it. */
  public Set<UUID> stillWaiting(Collection<UUID> ids) {
    return new HashSet<>(requests.stillWaiting(ids));
  }

  /** Who decided each request. After the wait of the only admin it is the person who asked. */
  public Map<UUID, UUID> deciders(Collection<UUID> ids) {
    return requests.findAllById(ids).stream()
        .collect(
            Collectors.toMap(
                ApprovalRequest::getId,
                row -> row.getDecidedBy() == null ? row.getAskedBy() : row.getDecidedBy()));
  }

  /** Those of the requests that the signed-in person asked for. Only an admin opens the others. */
  public Set<UUID> askedByMe(Collection<UUID> ids) {
    return requests.askedBy(CurrentPrincipal.require().accountId(), ids);
  }

  /** The open request of this type for this record. */
  public Optional<UUID> waitingFor(String type, Target target) {
    return requests.waitingFor(type, target.type(), target.id());
  }

  /**
   * Ends the open request, because its record was taken back. Lock the record first. A decision
   * that runs at this moment fails by itself, because the record is another one.
   */
  @Transactional(propagation = Propagation.MANDATORY)
  public void drop(String type, Target target, String note) {
    requests
        .lockFree(type, target.type(), target.id())
        .ifPresent(
            row -> {
              close(row, ApprovalRequest.FAILED, null, note);
              audit.write(closed(row, "approval.fail").reason(note));
            });
  }

  /** What was asked for, for the feature that asked. */
  public Optional<JsonNode> values(UUID id, String type) {
    return requests
        .findById(id)
        .filter(row -> row.getType().equals(type))
        .map(row -> saved(row).values());
  }

  private Map<UUID, BigDecimal> used(
      String receiverType, Collection<UUID> ids, Committed committed) {
    Map<UUID, BigDecimal> used = new HashMap<>();
    ids.forEach(id -> used.put(id, BigDecimal.ZERO));
    // The waiting requests first. One that is approved between the two reads is then counted
    // twice and not left out.
    for (ReceiverSum sum : requests.waiting(receiverType, ids)) {
      used.merge(sum.getReceiverId(), sum.getAmount(), BigDecimal::add);
    }
    Instant since = clock.instant().minus(ApprovalRules.TOTAL_OVER);
    for (ReceiverSum sum : committed.sums(ids, since)) {
      used.merge(sum.getReceiverId(), sum.getAmount(), BigDecimal::add);
    }
    return used;
  }

  // ---- the decision

  public void approve(UUID id) {
    Principal admin = decider();
    carryOut(id, admin.accountId());
  }

  @Transactional
  public void reject(UUID id, String reasonRaw) {
    Principal admin = decider();
    String reason = reason(reasonRaw);
    ApprovalRequest row = open(id);
    notOwn(row, admin.accountId());
    close(row, ApprovalRequest.REJECTED, admin.accountId(), reason);
    audit.write(closed(row, "approval.reject").reason(reason));
  }

  @Transactional
  public void withdraw(UUID id) {
    Principal actor = CurrentPrincipal.require();
    if (!StaffRight.APPROVALS_PREPARE.allows(actor)) {
      throw ApiException.forbidden("Requests are not available");
    }
    ApprovalRequest row = open(id);
    if (!row.getAskedBy().equals(actor.accountId())) {
      throw ApiException.forbidden("Only the person who asked can withdraw this request.");
    }
    close(row, ApprovalRequest.WITHDRAWN, actor.accountId(), null);
    audit.write(closed(row, "approval.withdraw"));
  }

  /** Ends the requests that are too old, and runs those of the only admin whose wait is over. */
  public void tick() {
    each(
        requests.olderThan(clock.instant().minus(ApprovalRules.EXPIRES_AFTER)),
        id -> transactions.executeWithoutResult(state -> expire(id)));
    each(requests.ofTheOnlyAdmin(), id -> carryOut(id, null));
  }

  /** One request that cannot be handled does not stop the others. */
  private static void each(List<UUID> ids, Consumer<UUID> work) {
    for (UUID id : ids) {
      try {
        work.accept(id);
      } catch (RuntimeException exception) {
        log.error("Approval request was not handled id={}", id, exception);
      }
    }
  }

  private void expire(UUID id) {
    stillOpen(id)
        .ifPresent(
            row -> {
              close(row, ApprovalRequest.EXPIRED, null, null);
              audit.system(closed(row, "approval.expire"));
            });
  }

  /** Somebody can have decided since the job made its list. */
  private Optional<ApprovalRequest> stillOpen(UUID id) {
    return requests.lock(id).filter(ApprovalRequest::waiting);
  }

  /** The exception ends for good as soon as a second admin is active. */
  private boolean waitIsOver(ApprovalRequest row, Instant now) {
    // An admin who signs in for the first time at this moment comes before this or after it.
    accounts.lockAdmins();
    if (!onlyAdmin(row.getAskedBy())) {
      row.needsSecondPerson();
      return false;
    }
    return !now.isBefore(row.runsAt());
  }

  /**
   * @param adminId null when the job looks whether the only admin has waited long enough
   */
  private void carryOut(UUID id, UUID adminId) {
    try {
      transactions.executeWithoutResult(state -> run(id, adminId));
    } catch (Failed failed) {
      // The transaction of the action is gone, so this one keeps what became of the request.
      transactions.executeWithoutResult(state -> fail(id, adminId, failed.getMessage()));
      throw ApiException.conflict(failed.getMessage());
    }
  }

  private void run(UUID id, UUID adminId) {
    ApprovalRequest row = open(id);
    Instant now = clock.instant();
    if (adminId != null) {
      notOwn(row, adminId);
      held(row, adminId)
          .ifPresent(
              held -> {
                throw ApiException.conflict(held.why());
              });
    } else if (!waitIsOver(row, now)) {
      return;
    }
    Consumer<AuditEntry> rows =
        entry -> {
          entry.approval(id);
          if (adminId == null) {
            audit.system(entry.mark("single_admin"));
          } else {
            audit.write(entry);
          }
        };
    try {
      ApprovalAction action = action(row.getType());
      Saved saved = saved(row);
      if (!tree(action.state(saved.values())).equals(saved.state())) {
        throw ApiException.conflict(CHANGED);
      }
      if (adminId != null) {
        stillActs(adminId, now);
      }
      close(row, ApprovalRequest.APPROVED, adminId, null);
      rows.accept(closed(row, "approval.approve"));
      action.run(new Run(id, saved.values(), now, rows));
      // A rule of the database must speak up here and not at the commit.
      requests.flush();
    } catch (ApiException refused) {
      if (refused.getStatus() == HttpStatus.UNAUTHORIZED) {
        // It says nothing about the request, so that waits for somebody else.
        throw refused;
      }
      throw new Failed(refused.getMessage(), refused);
    } catch (RuntimeException broken) {
      log.error("Approved action failed id={} type={}", id, row.getType(), broken);
      throw new Failed(BROKEN, broken);
    }
  }

  /**
   * The access can have ended while the approval was on its way. Ask it after the target is locked,
   * because an action about admins locks all of them in one order.
   */
  private void stillActs(UUID adminId, Instant now) {
    accounts
        .shareById(adminId)
        .filter(admin -> admin.mayAct(now))
        .orElseThrow(() -> ApiException.unauthorized("Session was not accepted."));
  }

  private void fail(UUID id, UUID adminId, String problem) {
    stillOpen(id)
        .ifPresent(
            row -> {
              close(row, ApprovalRequest.FAILED, adminId, problem);
              AuditEntry entry = closed(row, "approval.fail").reason(problem);
              if (adminId == null) {
                audit.system(entry);
              } else {
                audit.write(entry);
              }
            });
  }

  private void close(ApprovalRequest row, String state, UUID by, String note) {
    row.close(state, by, AuditFields.text(note), clock.instant());
  }

  private ApprovalRequest open(UUID id) {
    ApprovalRequest row =
        requests.lock(id).orElseThrow(() -> ApiException.notFound("Request was not found"));
    if (!row.waiting()) {
      String by =
          Optional.ofNullable(row.getDecidedBy())
              .flatMap(accounts::findById)
              .map(person -> " by " + person.getDisplayName())
              .orElse("");
      throw ApiException.conflict("This request is closed: " + row.getState() + by + ".");
    }
    if (!clock.instant().isBefore(row.expiresAt())) {
      throw ApiException.conflict(
          "This request is older than "
              + ApprovalRules.EXPIRES_AFTER.toHours()
              + " hours. Prepare it again.");
    }
    return row;
  }

  private static void notOwn(ApprovalRequest row, UUID adminId) {
    if (row.getAskedBy().equals(adminId)) {
      throw ApiException.forbidden(OWN);
    }
  }

  private static Principal decider() {
    Principal actor = CurrentPrincipal.require();
    if (!StaffRight.APPROVALS_ACT.allows(actor)) {
      throw ApiException.forbidden("Only an admin decides a request");
    }
    return actor;
  }

  /**
   * An admin could add a second account on another phone, ask with it and approve. So for 7 days
   * another admin decides the requests of an account that this admin let in or gave a role. A
   * suspended admin counts as another one: whoever suspends a colleague must not get around this.
   * With no other admin at all, 24 hours are enough, as for the request of an only admin.
   */
  Optional<Held> held(ApprovalRequest row, UUID adminId) {
    Optional<String> barred = action(row.getType()).barred(row.getTargetId(), adminId);
    if (barred.isPresent()) {
      return barred.map(why -> new Held(null, why));
    }
    Instant now = clock.instant();
    List<Named> others =
        accounts.named(
            accounts.activeAdmins().stream()
                .filter(id -> !id.equals(adminId) && !id.equals(row.getAskedBy()))
                .toList());
    Duration waits =
        others.isEmpty() ? ApprovalRules.ONLY_ADMIN_WAITS : ApprovalRules.OWN_ACCOUNT_WAITS;
    return accessGiven(row, adminId, now.minus(waits))
        .map(at -> held(row, at, at.plus(waits), others, now));
  }

  private Optional<Instant> accessGiven(ApprovalRequest row, UUID adminId, Instant since) {
    return staffLog.accessGiven(row.getAskedBy().toString(), adminId, since);
  }

  private Held held(
      ApprovalRequest row, Instant given, Instant until, List<Named> others, Instant now) {
    String why = "You added or enabled this account or changed its roles on " + when(given) + ". ";
    if (others.isEmpty()) {
      return new Held(
          until,
          why
              + "No other admin can decide this request, so you can approve it after "
              + when(until)
              + ".");
    }
    Duration week = ApprovalRules.OWN_ACCOUNT_WAITS;
    // The page looks again at the first of these moments, because the answer is another one then.
    List<Instant> changes = new ArrayList<>(List.of(until));
    List<Named> able = new ArrayList<>();
    for (Named admin : others) {
      accessGiven(row, admin.getId(), now.minus(week))
          .ifPresentOrElse(at -> changes.add(at.plus(week)), () -> able.add(admin));
    }
    why +=
        able.isEmpty()
            ? "Every other admin did that too, so nobody can decide this request now. Reject it and"
                + " ask for the same thing yourself. Then another admin can approve it"
            : "For " + week.toDays() + " days another admin decides its requests";
    List<Named> deciders = able.isEmpty() ? others : able;
    List<Named> free =
        deciders.stream()
            .filter(
                admin ->
                    admin.getSuspendedUntil() == null || !admin.getSuspendedUntil().isAfter(now))
            .toList();
    if (free.isEmpty()) {
      Named first =
          deciders.stream().min(Comparator.comparing(Named::getSuspendedUntil)).orElseThrow();
      changes.add(first.getSuspendedUntil());
      why +=
          ". %s is suspended now and can decide after %s."
              .formatted(named(first), when(first.getSuspendedUntil()));
    } else {
      why +=
          ": "
              + free.stream().map(Approvals::named).sorted().collect(Collectors.joining(", "))
              + ".";
    }
    return new Held(Collections.min(changes), why);
  }

  private static String named(Named admin) {
    return admin.getName() == null ? "an admin without a name" : admin.getName();
  }

  private String when(Instant at) {
    return WHEN.format(at.atZone(clock.zone()));
  }

  /** With one admin who is somebody else, that admin decides as usual. */
  private boolean onlyAdmin(UUID accountId) {
    return accounts.activeAdmins().equals(List.of(accountId));
  }

  private int alert(ApprovalAction action, ApprovalRequest row) {
    return outbox.alertAdmins(
        "approval_only_admin",
        "An action runs in "
            + ApprovalRules.ONLY_ADMIN_WAITS.toHours()
            + " hours: "
            + action.title(),
        """
        %s%s
        Reason: %s

        You are the only active admin, so nobody else can approve this. It runs on %s.

        If you did not ask for it, or if it is wrong, stop it now:
        1. Open My requests in the admin portal.
        2. Open the request and press "Withdraw request".
        """
            .formatted(
                action.title(),
                row.getAmount() == null ? "" : ", " + ApprovalRules.rupees(row.getAmount()),
                row.getReason(),
                when(row.runsAt())),
        "approval",
        row.getId());
  }

  // ---- shared with the reader

  Optional<ApprovalAction> find(String type) {
    return Optional.ofNullable(actions.get(type));
  }

  ApprovalAction action(String type) {
    return find(type)
        .orElseThrow(() -> new IllegalStateException("No approval action has the type " + type));
  }

  Saved saved(ApprovalRequest row) {
    JsonNode saved = read(secrets.convertToEntityAttribute(row.getSaved()));
    return new Saved(
        saved.path("values"), saved.path("state"), json.convertValue(saved.path("why"), Why.class));
  }

  private static AuditEntry entry(ApprovalRequest row, String action) {
    return AuditEntry.of(action, row.getTargetType(), row.getTargetId()).approval(row.getId());
  }

  private static AuditEntry closed(ApprovalRequest row, String action) {
    return entry(row, action).change("approval", ApprovalRequest.WAITING, row.getState());
  }

  private static String reason(String raw) {
    try {
      return AuditRules.reason(raw);
    } catch (AuditRules.Invalid invalid) {
      throw ApiException.badRequest(invalid.getMessage());
    }
  }

  /** Through text and back, so that saved and present values compare as the same types. */
  private JsonNode tree(Object value) {
    return read(text(value));
  }

  private String text(Object value) {
    try {
      return json.writeValueAsString(value);
    } catch (JsonProcessingException exception) {
      throw new IllegalStateException("The values of a request could not be saved", exception);
    }
  }

  private JsonNode read(String text) {
    try {
      return json.readTree(text);
    } catch (JsonProcessingException exception) {
      throw new IllegalStateException("The values of a request could not be read", exception);
    }
  }
}
