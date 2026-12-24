package in.medmate.pharmacy.application.riders;

import in.medmate.pharmacy.application.approvals.Approvals;
import in.medmate.pharmacy.application.approvals.Approvals.Ask;
import in.medmate.pharmacy.application.approvals.Approvals.Receipt;
import in.medmate.pharmacy.application.approvals.Reasons;
import in.medmate.pharmacy.application.audit.AuditNames;
import in.medmate.pharmacy.application.audit.StaffAudit;
import in.medmate.pharmacy.application.orders.OrderHttp;
import in.medmate.pharmacy.application.privacy.HealthAccessLog;
import in.medmate.pharmacy.application.riders.RiderAdminService.FullNumber;
import in.medmate.pharmacy.application.riders.ports.RiderCash.Sums;
import in.medmate.pharmacy.domain.approvals.ApprovalRequest.Receiver;
import in.medmate.pharmacy.domain.approvals.ApprovalRequest.Target;
import in.medmate.pharmacy.domain.approvals.ApprovalRules;
import in.medmate.pharmacy.domain.approvals.ApprovalRules.OnePerson;
import in.medmate.pharmacy.domain.approvals.ReasonCodes;
import in.medmate.pharmacy.domain.approvals.ReasonCodes.Reason;
import in.medmate.pharmacy.domain.approvals.UsedReference;
import in.medmate.pharmacy.domain.audit.AuditEntry;
import in.medmate.pharmacy.domain.identity.StaffRight;
import in.medmate.pharmacy.domain.orders.PayoutRules;
import in.medmate.pharmacy.domain.privacy.HealthAccess;
import in.medmate.pharmacy.domain.riders.RiderBankChange;
import in.medmate.pharmacy.domain.riders.RiderCashout;
import in.medmate.pharmacy.domain.riders.RiderRules;
import in.medmate.pharmacy.domain.riders.RiderWallet;
import in.medmate.pharmacy.persistence.approvals.UsedReferenceRepository;
import in.medmate.pharmacy.persistence.riders.RiderBankChangeRepository;
import in.medmate.pharmacy.persistence.riders.RiderCashoutRepository;
import in.medmate.pharmacy.persistence.riders.RiderWalletEntryRepository;
import in.medmate.pharmacy.persistence.riders.RiderWalletRepository;
import in.medmate.pharmacy.shared.clock.AppClock;
import in.medmate.pharmacy.shared.exception.ApiException;
import in.medmate.pharmacy.shared.security.CurrentPrincipal;
import in.medmate.pharmacy.shared.security.Principal;
import in.medmate.pharmacy.shared.text.Masked;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** The cash-outs of riders, for finance: the list, and each step to the bank (CSH-7 to CSH-9). */
@Service
public class RiderCashouts {

  /**
   * @param bankHold {@code waiting} until somebody has confirmed the bank details, {@code refused}
   *     when nobody will. Null when finance can pay to them, and after the decision
   * @param approval {@code waiting} or {@code approved}, null when nobody was asked
   * @param mine true when the reader asked for the approval
   * @param alone true when one person can pay it now, without a second one
   * @param wasPaid it was marked as paid. With the status {@code failed} the money came back
   * @param at when it came into its status
   * @param by who brought it there, null for the rider and for unknown people of old rows
   */
  public record CashoutRow(
      UUID id,
      UUID accountId,
      String name,
      String amount,
      String status,
      String payoutKind,
      String accountHolder,
      String accountNumber,
      String ifsc,
      String upiId,
      Instant createdAt,
      String bankHold,
      String approval,
      UUID approvalId,
      boolean mine,
      boolean alone,
      boolean wasPaid,
      String reference,
      LocalDate paidOn,
      Instant at,
      String by) {}

  /**
   * @param onePerson the limit for one person
   */
  public record CashoutPage(
      List<CashoutRow> cashouts, int page, int size, long total, OnePerson onePerson) {}

  /** One step in the life of a cash-out. */
  public record Step(String step, Instant at, String by) {}

  /**
   * @param walletBefore right before the rider asked, null when it is not known
   * @param wallet the balance now
   * @param reason why it was rejected or failed, in words for staff
   * @param told what the rider read about it, or null
   * @param sameAccount names of other riders who are paid to the same account now
   * @param failing the open request to return the money, or null
   * @param failingMine true when the reader asked for it
   * @param sentByMe true when the reader marked it as sent, so the reader makes the transfer
   * @param secondToFail why a transfer that failed needs a second person: {@code paid}, {@code
   *     approved} or {@code amount}. Null when one person can return the money
   * @param newDebt what the rider owes more than at the request, or null
   */
  public record CashoutDetail(
      CashoutRow cashout,
      List<Step> steps,
      String walletBefore,
      String walletAfter,
      String wallet,
      String held,
      String owed,
      String reason,
      String note,
      String told,
      List<String> sameAccount,
      UUID failing,
      boolean failingMine,
      boolean sentByMe,
      String secondToFail,
      String newDebt,
      List<CashoutRow> earlier,
      OnePerson onePerson) {}

  /**
   * @param decision {@code sent}, {@code paid}, {@code rejected} or {@code failed}
   * @param reference and {@code paidOn} are needed to mark it as paid
   */
  public record Decision(
      String decision, String reference, String paidOn, String reasonCode, String note) {}

  /**
   * @param approval the request to a second person. Nothing has changed yet when it is there
   */
  public record CashoutDecision(UUID id, String amount, String status, Receipt approval) {}

  static final String WAITS = "This cash-out waits for approval by a second person.";
  static final String APPROVED = "This cash-out is approved already. You can pay it.";
  static final String ON_HOLD =
      "The rider changed the bank details. Confirm them on the page of the rider first.";
  static final String NOT_CONFIRMED =
      "These bank details were not confirmed. Reject the cash-out, so that the rider can ask"
          + " again.";
  static final String SECOND_PERSON =
      ApprovalRules.tooMuch("This rider") + " Send it for approval.";

  private static final Set<String> STATUSES =
      Set.of(
          "",
          RiderCashout.REQUESTED,
          RiderCashout.SENT,
          RiderCashout.PAID,
          RiderCashout.REJECTED,
          RiderCashout.FAILED);
  private static final String RECEIVER = "rider";
  private static final DateTimeFormatter WHEN =
      DateTimeFormatter.ofPattern("d MMMM yyyy, HH:mm", Locale.ENGLISH);
  private static final DateTimeFormatter DAY =
      DateTimeFormatter.ofPattern("d MMMM yyyy", Locale.ENGLISH);

  private final CashoutBook book;
  private final RiderCashoutRepository cashouts;
  private final CashoutTotals totals;
  private final RiderCashBook cash;
  private final RiderWalletRepository wallets;
  private final RiderWalletEntryRepository entries;
  private final RiderBankChangeRepository changes;
  private final UsedReferenceRepository references;
  private final Approvals approvals;
  private final RiderNews news;
  private final AuditNames names;
  private final HealthAccessLog access;
  private final StaffAudit audit;
  private final AppClock clock;

  public RiderCashouts(
      CashoutBook book,
      RiderCashoutRepository cashouts,
      CashoutTotals totals,
      RiderCashBook cash,
      RiderWalletRepository wallets,
      RiderWalletEntryRepository entries,
      RiderBankChangeRepository changes,
      UsedReferenceRepository references,
      Approvals approvals,
      RiderNews news,
      AuditNames names,
      HealthAccessLog access,
      StaffAudit audit,
      AppClock clock) {
    this.book = book;
    this.cashouts = cashouts;
    this.totals = totals;
    this.cash = cash;
    this.wallets = wallets;
    this.entries = entries;
    this.changes = changes;
    this.references = references;
    this.approvals = approvals;
    this.news = news;
    this.names = names;
    this.access = access;
    this.audit = audit;
    this.clock = clock;
  }

  // ---- what people read

  /**
   * @param q a part of the name of the rider or of the reference
   */
  @Transactional(readOnly = true)
  public CashoutPage list(String statusRaw, String q, String pageRaw, String sizeRaw) {
    RiderHttp.staff(StaffRight.PAYOUTS_READ);
    String status = statusRaw == null ? "" : statusRaw.trim();
    if (!STATUSES.contains(status)) {
      throw ApiException.badRequest(PayoutRules.STATUS);
    }
    // The person who waits longest comes first. A finished list starts with the newest.
    Sort order =
        RiderCashout.REQUESTED.equals(status)
            ? Sort.by("createdAt", "id")
            : Sort.by(Sort.Order.desc("createdAt"), Sort.Order.desc("id"));
    PageRequest page = RiderCashReader.page(pageRaw, sizeRaw).withSort(order);
    Page<RiderCashout> found =
        cashouts.search(
            status,
            RiderCashReader.like(q),
            RiderCashReader.like(q == null ? null : PayoutRules.key(q)),
            page);
    return new CashoutPage(
        rows(found.getContent()),
        page.getPageNumber() + 1,
        page.getPageSize(),
        found.getTotalElements(),
        ApprovalRules.ONE_PERSON);
  }

  @Transactional(readOnly = true)
  public CashoutDetail detail(UUID id) {
    RiderHttp.staff(StaffRight.PAYOUTS_READ);
    RiderCashout row =
        cashouts.findById(id).orElseThrow(() -> ApiException.notFound("Cash-out was not found"));
    UUID rider = row.getAccountId();
    int balance = balance(rider);
    Integer later = entries.since(id);
    Integer after = later == null ? null : balance - later;
    Sums due = cash.sums(rider);
    boolean open =
        RiderCashout.REQUESTED.equals(row.getStatus()) || RiderCashout.SENT.equals(row.getStatus());
    Set<UUID> same =
        open ? totals.others(rider, clock.instant().minus(ApprovalRules.TOTAL_OVER)) : Set.of();
    BigDecimal newDebt = due.owed().subtract(cash.before(rider, row.getCreatedAt()).owed());
    UUID failing = approvals.waitingFor(CashoutFailedApproval.TYPE, target(id)).orElse(null);
    String code = row.getReasonCode();
    return new CashoutDetail(
        rows(List.of(row)).get(0),
        steps(row),
        after == null ? null : RiderRules.rupees(after + row.getAmount()),
        after == null ? null : RiderRules.rupees(after),
        RiderRules.rupees(balance),
        RiderCashBook.money(due.held()),
        RiderCashBook.money(due.owed()),
        code == null ? null : ReasonCodes.label("cashout", code),
        row.getNote(),
        code != null && RiderCashout.REJECTED.equals(row.getStatus())
            ? ReasonCodes.told(ReasonCodes.CASHOUT_REJECT, code)
            : null,
        same.isEmpty()
            ? List.of()
            : names.accounts(same).values().stream().filter(Objects::nonNull).sorted().toList(),
        failing,
        failing != null && !approvals.askedByMe(List.of(failing)).isEmpty(),
        CurrentPrincipal.require().accountId().equals(row.getSentBy()),
        row.failing(),
        newDebt.signum() > 0 ? RiderCashBook.money(newDebt) : null,
        rows(
            cashouts.findTop10ByAccountIdOrderByCreatedAtDescIdDesc(rider).stream()
                .filter(other -> !other.getId().equals(id))
                .toList()),
        ApprovalRules.ONE_PERSON);
  }

  int balance(UUID rider) {
    return wallets.findById(rider).map(RiderWallet::getBalance).orElse(0);
  }

  private List<Step> steps(RiderCashout row) {
    Map<UUID, UUID> deciders =
        approvals.deciders(
            Stream.of(row.getApprovalId(), row.getFailedApprovalId())
                .filter(Objects::nonNull)
                .toList());
    List<Step> steps = new ArrayList<>();
    Map<UUID, String> people =
        names.accounts(
            Stream.concat(
                    Stream.of(row.getSentBy(), row.getDecidedBy(), row.getFailedBy()),
                    deciders.values().stream())
                .filter(Objects::nonNull)
                .collect(Collectors.toSet()));
    steps.add(new Step(RiderCashout.REQUESTED, row.getCreatedAt(), null));
    if (row.getApprovedAt() != null) {
      steps.add(
          new Step("approved", row.getApprovedAt(), people.get(deciders.get(row.getApprovalId()))));
    }
    if (row.getSentAt() != null) {
      steps.add(new Step(RiderCashout.SENT, row.getSentAt(), people.get(row.getSentBy())));
    }
    if (row.getDecidedAt() != null) {
      steps.add(
          new Step(
              row.wasPaid() ? RiderCashout.PAID : row.getStatus(),
              row.getDecidedAt(),
              people.get(row.getDecidedBy())));
    }
    if (row.getFailedAt() != null) {
      steps.add(new Step(RiderCashout.FAILED, row.getFailedAt(), people.get(row.getFailedBy())));
      if (row.getFailedApprovalId() != null) {
        steps.add(
            new Step(
                "agreed", row.getFailedAt(), people.get(deciders.get(row.getFailedApprovalId()))));
      }
    }
    return steps;
  }

  List<CashoutRow> rows(List<RiderCashout> found) {
    Set<UUID> people =
        found.stream()
            .flatMap(
                row ->
                    Stream.of(
                        row.getAccountId(), row.getSentBy(), row.getDecidedBy(), row.getFailedBy()))
            .filter(Objects::nonNull)
            .collect(Collectors.toSet());
    Map<UUID, String> known = names.accounts(people);
    List<RiderCashout> waiting =
        found.stream().filter(row -> RiderCashout.REQUESTED.equals(row.getStatus())).toList();
    Map<UUID, String> holds = holds(waiting);
    List<UUID> asked =
        waiting.stream().map(RiderCashout::getApprovalId).filter(Objects::nonNull).toList();
    Set<UUID> open = approvals.stillWaiting(asked);
    Set<UUID> mine = approvals.askedByMe(asked);
    Map<UUID, BigDecimal> room =
        waiting.isEmpty()
            ? Map.of()
            : approvals.room(
                RECEIVER,
                waiting.stream().map(RiderCashout::getAccountId).collect(Collectors.toSet()),
                totals::committed);
    return found.stream()
        .map(
            row -> {
              boolean waits = RiderCashout.REQUESTED.equals(row.getStatus());
              String approval =
                  row.getApprovedAt() != null
                      ? "approved"
                      : waits && open.contains(row.getApprovalId()) ? "waiting" : null;
              UUID by =
                  row.getFailedBy() != null
                      ? row.getFailedBy()
                      : row.getDecidedBy() != null ? row.getDecidedBy() : row.getSentBy();
              return new CashoutRow(
                  row.getId(),
                  row.getAccountId(),
                  known.get(row.getAccountId()),
                  RiderRules.rupees(row.getAmount()),
                  row.getStatus(),
                  row.getPayoutKind(),
                  row.getAccountHolder(),
                  Masked.tail(row.getAccountNumber()),
                  row.getIfsc(),
                  Masked.upi(row.getUpiId()),
                  row.getCreatedAt(),
                  waits ? holds.get(row.getBankChangeId()) : null,
                  approval,
                  approval == null ? null : row.getApprovalId(),
                  mine.contains(row.getApprovalId()),
                  waits
                      && approval == null
                      && room.get(row.getAccountId()).compareTo(BigDecimal.valueOf(row.getAmount()))
                          >= 0,
                  row.wasPaid(),
                  row.getReference(),
                  row.getPaidOn(),
                  Stream.of(row.getFailedAt(), row.getDecidedAt(), row.getSentAt())
                      .filter(Objects::nonNull)
                      .findFirst()
                      .orElse(row.getCreatedAt()),
                  by == null ? null : known.get(by));
            })
        .toList();
  }

  /** The full account number or UPI id of one cash-out, as it was when the rider asked. */
  @Transactional
  public FullNumber number(UUID id, String reasonRaw) {
    access.guard(
        HealthAccess.RIDER_NUMBER,
        null,
        id.toString(),
        "cash-out",
        () -> RiderHttp.staff(StaffRight.PAYOUTS_READ));
    String reason = RiderHttp.viewReason(reasonRaw);
    RiderCashout row =
        cashouts.findById(id).orElseThrow(() -> ApiException.notFound("Cash-out was not found"));
    access.viewed(HealthAccess.RIDER_NUMBER, row.getAccountId(), id.toString(), "cash-out", reason);
    return new FullNumber(row.number());
  }

  // ---- what finance does

  @Transactional
  public CashoutDecision decide(UUID id, Decision body) {
    Principal actor = RiderHttp.staff(StaffRight.PAYOUTS_ACT);
    RiderCashout row = book.lock(id);
    Receipt receipt = null;
    switch (body.decision() == null ? "" : body.decision()) {
      case RiderCashout.SENT -> send(row, actor);
      case RiderCashout.PAID -> pay(row, body, actor);
      case RiderCashout.REJECTED -> reject(row, body, actor);
      case RiderCashout.FAILED -> receipt = fail(row, body, actor);
      default -> throw ApiException.badRequest(RiderRules.DECISION);
    }
    return new CashoutDecision(id, RiderRules.rupees(row.getAmount()), row.getStatus(), receipt);
  }

  /** Before the transfer, so that a second person does not make it too. */
  private void send(RiderCashout row, Principal actor) {
    if (!RiderCashout.REQUESTED.equals(row.getStatus())) {
      throw closed(row);
    }
    payable(row);
    audit.write(
        AuditEntry.of("cashout.sent", "cashout", row.getId())
            .change("status", row.getStatus(), RiderCashout.SENT)
            .approval(row.getApprovalId()));
    row.send(actor.accountId(), clock.instant());
  }

  /** CSH-7. The same entry once more is no mistake: the first answer may have been lost. */
  private void pay(RiderCashout row, Decision body, Principal actor) {
    String reference = OrderHttp.get(() -> PayoutRules.reference(body.reference()));
    LocalDate paidOn = OrderHttp.get(() -> PayoutRules.day(body.paidOn(), clock.today()));
    if (RiderCashout.REQUESTED.equals(row.getStatus())) {
      throw ApiException.conflict("Mark this cash-out as sent first.");
    }
    if (RiderCashout.PAID.equals(row.getStatus())
        && row.getReference() != null
        && PayoutRules.key(reference).equals(PayoutRules.key(row.getReference()))
        && paidOn.equals(row.getPaidOn())) {
      return;
    }
    if (!RiderCashout.SENT.equals(row.getStatus())) {
      throw closed(row);
    }
    LocalDate first = clock.date(row.getCreatedAt());
    if (paidOn.isBefore(first) || paidOn.isAfter(clock.today())) {
      throw ApiException.badRequest(
          "The day of the transfer must be between " + DAY.format(first) + " and today.");
    }
    if (references.use(PayoutRules.key(reference), UsedReference.RIDER_CASHOUT, row.getId()) == 0) {
      throw ApiException.conflict(
          "This reference was used before. Each cash-out needs a transfer of its own.");
    }
    audit.write(
        AuditEntry.of("cashout.paid", "cashout", row.getId())
            .change("status", row.getStatus(), RiderCashout.PAID)
            .change("reference", null, reference)
            .change("amount", null, row.getAmount())
            .approval(row.getApprovalId()));
    row.pay(actor.accountId(), reference, paidOn, clock.instant());
    approvals.drop(
        CashoutFailedApproval.TYPE, target(row.getId()), "The cash-out was marked as paid.");
    news.cashout(row);
  }

  /** CSH-8. */
  private void reject(RiderCashout row, Decision body, Principal actor) {
    Reason reason = Reasons.require(ReasonCodes.CASHOUT_REJECT, body.reasonCode(), body.note());
    if (!RiderCashout.REQUESTED.equals(row.getStatus())) {
      throw closed(row);
    }
    audit.write(
        book.reject(row, actor.accountId(), reason.code(), reason.note())
            .approval(row.getApprovedAt() == null ? null : row.getApprovalId()));
  }

  /**
   * CSH-9, and a transfer that was never made. A small one that nobody approved needs one person.
   */
  private Receipt fail(RiderCashout row, Decision body, Principal actor) {
    Reason reason = Reasons.require(ReasonCodes.MONEY_CORRECTION, body.reasonCode(), body.note());
    if (RiderCashout.SENT.equals(row.getStatus()) && row.failing() == null) {
      audit.write(book.fail(row, actor.accountId(), reason.code(), reason.note(), null));
      return null;
    }
    if (!RiderCashout.SENT.equals(row.getStatus()) && !RiderCashout.PAID.equals(row.getStatus())) {
      throw closed(row);
    }
    return approvals.ask(
        new Ask(
            CashoutFailedApproval.TYPE,
            target(row.getId()),
            null,
            new CashoutFailedApproval.Values(
                row.getId(), reason.code(), reason.note(), actor.accountId()),
            RiderCashService.words(reason)));
  }

  /** Sends a cash-out to a second person. Nothing is paid before the approval. */
  @Transactional
  public Receipt askToPay(UUID id, String reason) {
    RiderHttp.staff(StaffRight.PAYOUTS_ACT);
    RiderCashout row = book.lock(id);
    if (!RiderCashout.REQUESTED.equals(row.getStatus())) {
      throw closed(row);
    }
    if (row.getApprovedAt() != null) {
      throw ApiException.conflict(APPROVED);
    }
    confirmed(row);
    Receipt receipt =
        approvals.ask(
            new Ask(
                CashoutApproval.TYPE,
                target(id),
                new Receiver(
                    RECEIVER, row.getAccountId(), BigDecimal.valueOf(row.getAmount()).setScale(2)),
                new CashoutApproval.Values(id),
                reason));
    row.ask(receipt.id());
    return receipt;
  }

  private static Target target(UUID id) {
    return new Target("cashout", id.toString());
  }

  /** One person can pay a small amount. Everything else needs the second person first. */
  private void payable(RiderCashout row) {
    confirmed(row);
    if (row.getApprovedAt() != null) {
      return;
    }
    if (row.getApprovalId() != null
        && !approvals.stillWaiting(List.of(row.getApprovalId())).isEmpty()) {
      throw ApiException.conflict(WAITS);
    }
    // Two riders with one account are counted one after the other. A hash of the number is enough:
    // two numbers with the same one only wait for each other.
    approvals.share(
        "rider-account:"
            + CashoutTotals.number(row.getPayoutKind(), row.getAccountNumber(), row.getUpiId())
                .hashCode());
    if (!approvals.alone(
        RECEIVER, row.getAccountId(), BigDecimal.valueOf(row.getAmount()), totals::committed)) {
      throw ApiException.conflict(SECOND_PERSON);
    }
  }

  private void confirmed(RiderCashout row) {
    String held = holds(List.of(row)).get(row.getBankChangeId());
    if (held != null) {
      throw ApiException.conflict("waiting".equals(held) ? ON_HOLD : NOT_CONFIRMED);
    }
  }

  /** By the id of the bank change. A change that somebody confirmed is not in it. */
  private Map<UUID, String> holds(Collection<RiderCashout> rows) {
    Map<UUID, String> holds = new HashMap<>();
    for (RiderBankChange change :
        changes.findAllById(
            rows.stream().map(RiderCashout::getBankChangeId).filter(Objects::nonNull).toList())) {
      if (!RiderBankChange.CONFIRMED.equals(change.getState())) {
        holds.put(
            change.getId(),
            RiderBankChange.WAITING.equals(change.getState()) ? "waiting" : "refused");
      }
    }
    return holds;
  }

  /** Who was first, so that the second person does not make the transfer again. */
  private ApiException closed(RiderCashout row) {
    if (RiderCashout.REQUESTED.equals(row.getStatus())) {
      return ApiException.conflict(
          "Nobody has marked this cash-out as sent. Reject it, or mark it as sent.");
    }
    Instant at =
        switch (row.getStatus()) {
          case RiderCashout.SENT -> row.getSentAt();
          case RiderCashout.FAILED -> row.getFailedAt();
          default -> row.getDecidedAt();
        };
    UUID by =
        switch (row.getStatus()) {
          case RiderCashout.SENT -> row.getSentBy();
          case RiderCashout.FAILED -> row.getFailedBy();
          default -> row.getDecidedBy();
        };
    boolean me = CurrentPrincipal.require().accountId().equals(by);
    String name = by == null ? null : names.accounts(List.of(by)).get(by);
    return ApiException.conflict(
        "%s marked this cash-out as %s on %s. %s"
            .formatted(
                me ? "You" : name == null ? "Somebody" : name,
                row.getStatus(),
                WHEN.withZone(clock.zone()).format(at),
                me && RiderCashout.SENT.equals(row.getStatus())
                    ? "Look at the bank before you transfer."
                    : "Do not make another transfer for it."));
  }
}
