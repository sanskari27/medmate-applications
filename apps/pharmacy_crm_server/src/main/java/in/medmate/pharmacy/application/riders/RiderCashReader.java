package in.medmate.pharmacy.application.riders;

import in.medmate.pharmacy.application.approvals.Approvals;
import in.medmate.pharmacy.application.audit.AuditNames;
import in.medmate.pharmacy.application.identity.ports.DocumentStore;
import in.medmate.pharmacy.application.orders.OrderHttp;
import in.medmate.pharmacy.application.privacy.HealthAccessLog;
import in.medmate.pharmacy.application.riders.RiderCashouts.CashoutRow;
import in.medmate.pharmacy.application.riders.ports.RiderCash.Sums;
import in.medmate.pharmacy.domain.approvals.ReasonCodes;
import in.medmate.pharmacy.domain.audit.AuditRules;
import in.medmate.pharmacy.domain.identity.Account;
import in.medmate.pharmacy.domain.identity.StaffRight;
import in.medmate.pharmacy.domain.orders.PayoutRules;
import in.medmate.pharmacy.domain.privacy.HealthAccess;
import in.medmate.pharmacy.domain.riders.RiderCashEntry;
import in.medmate.pharmacy.domain.riders.RiderCashLine;
import in.medmate.pharmacy.domain.riders.RiderCashState;
import in.medmate.pharmacy.domain.riders.RiderCashout;
import in.medmate.pharmacy.domain.riders.RiderRules;
import in.medmate.pharmacy.domain.riders.RiderTexts;
import in.medmate.pharmacy.domain.riders.RiderTexts.Text;
import in.medmate.pharmacy.domain.riders.RiderWalletEntry;
import in.medmate.pharmacy.persistence.identity.AccountRepository;
import in.medmate.pharmacy.persistence.riders.RiderCashLineRepository;
import in.medmate.pharmacy.persistence.riders.RiderCashStateRepository;
import in.medmate.pharmacy.persistence.riders.RiderCashStateRepository.Totals;
import in.medmate.pharmacy.persistence.riders.RiderCashoutRepository;
import in.medmate.pharmacy.persistence.riders.RiderWalletEntryRepository;
import in.medmate.pharmacy.shared.clock.AppClock;
import in.medmate.pharmacy.shared.exception.ApiException;
import in.medmate.pharmacy.shared.security.CurrentPrincipal;
import in.medmate.pharmacy.shared.security.Principal;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.stream.Stream;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Everything that people read about the cash of riders. */
@Service
public class RiderCashReader {

  /**
   * @param oldestAt the oldest collection that is not handed in, null when nothing is held
   * @param late that collection is older than {@link RiderRules#DEPOSIT_LATE}
   */
  public record Holding(
      UUID accountId,
      String name,
      String phone,
      String held,
      String owed,
      Instant oldestAt,
      Instant lastDepositAt,
      Instant lastRepaymentAt,
      boolean late) {}

  /**
   * @param held by all riders, also when the list shows only some
   * @param late riders with a late deposit
   */
  public record Holdings(
      List<Holding> riders,
      int page,
      int size,
      long total,
      String held,
      String owed,
      long late,
      long lateHours) {}

  /**
   * One entry with the two sums after it.
   *
   * @param left what can still be taken back, null for a collection
   * @param correctsId the entry that this one corrects, or null
   * @param reason the code in words
   * @param mine true when the reader recorded it, or asked the second person for it
   */
  public record Line(
      UUID id,
      String receipt,
      String kind,
      String amount,
      String owed,
      String heldAfter,
      String owedAfter,
      UUID orderId,
      Instant at,
      String by,
      String method,
      String reference,
      boolean photo,
      UUID correctsId,
      String left,
      String reason,
      String note,
      UUID approvalId,
      boolean mine) {}

  /**
   * A request that still waits for a second person. The sums do not contain it yet.
   *
   * @param kind {@code shortage} or {@code correction}
   * @param mine true when the reader asked for it. Only an admin opens the others
   */
  public record Waiting(UUID id, String kind, String amount, boolean mine) {}

  /**
   * @param wallet the rider's own money
   */
  public record AccountPage(
      Holding rider,
      String wallet,
      List<Line> entries,
      int page,
      int size,
      long total,
      List<Waiting> waiting) {}

  /** One credit of the wallet: the pay for a delivery, or a bonus. */
  public record Pay(Instant at, String kind, String amount, UUID orderId) {}

  /**
   * One rider and one day in India time.
   *
   * @param paidOut cash-outs that were marked as paid on this day
   * @param returned cash-outs that were paid on this day or before it, and came back on this day
   * @param correctedHeld what the corrections of this day changed in the cash held, with its sign
   * @param heldAfter the cash held at the end of the day
   */
  public record Statement(
      UUID accountId,
      String name,
      LocalDate day,
      String pay,
      String bonus,
      String paidOut,
      String returned,
      String collected,
      String deposited,
      String shortage,
      String repaid,
      String correctedHeld,
      String correctedOwed,
      String heldAfter,
      String owedAfter,
      List<Pay> credits,
      List<CashoutRow> cashouts,
      List<Line> cash) {}

  /**
   * What the rider reads about one entry.
   *
   * @param title and {@code text} are the same words as in the message on the phone
   */
  public record Entry(
      UUID id,
      String kind,
      String amount,
      UUID orderId,
      Instant recordedAt,
      String owed,
      String method,
      String reference,
      String receipt,
      UUID correctsId,
      String title,
      String text) {}

  /**
   * @param owed missing cash that the rider must pay back. It is not part of {@code held}
   */
  public record Cash(String held, List<Entry> entries, String owed) {}

  private final RiderCashBook book;
  private final RiderCashStateRepository states;
  private final RiderCashLineRepository lines;
  private final RiderCashoutRepository cashouts;
  private final RiderWalletEntryRepository wallet;
  private final RiderCashouts money;
  private final Approvals approvals;
  private final AccountRepository accounts;
  private final AuditNames names;
  private final DocumentStore documents;
  private final HealthAccessLog access;
  private final AppClock clock;

  public RiderCashReader(
      RiderCashBook book,
      RiderCashStateRepository states,
      RiderCashLineRepository lines,
      RiderCashoutRepository cashouts,
      RiderWalletEntryRepository wallet,
      RiderCashouts money,
      Approvals approvals,
      AccountRepository accounts,
      AuditNames names,
      DocumentStore documents,
      HealthAccessLog access,
      AppClock clock) {
    this.book = book;
    this.states = states;
    this.lines = lines;
    this.cashouts = cashouts;
    this.wallet = wallet;
    this.money = money;
    this.approvals = approvals;
    this.accounts = accounts;
    this.names = names;
    this.documents = documents;
    this.access = access;
    this.clock = clock;
  }

  /** The rider's own entries, the newest 100. */
  @Transactional(readOnly = true)
  public Cash mine() {
    Principal actor = CurrentPrincipal.require();
    RiderHttp.run(() -> RiderRules.rider(actor, RiderRules.RIDER_ACCESS));
    Sums now = book.sums(actor.accountId());
    List<Entry> rows = new ArrayList<>();
    for (RiderCashLine line :
        lines.findByAccountIdOrderByRecordedAtDescIdDesc(
            actor.accountId(), PageRequest.of(0, 100))) {
      Text text = RiderTexts.cash(line, clock.zone());
      rows.add(
          new Entry(
              line.getId(),
              line.getKind(),
              text(line.getAmount()),
              line.getOrderId(),
              line.getRecordedAt(),
              text(line.getOwed()),
              line.getMethod(),
              line.getReference(),
              RiderTexts.receipt(line.getId()),
              line.getCorrectsId(),
              text.title(),
              text.body()));
    }
    return new Cash(text(now.held()), rows, text(now.owed()));
  }

  /**
   * @param show {@code late} for late deposits only, else every rider with cash or a debt
   */
  @Transactional(readOnly = true)
  public Holdings holdings(String q, String show, String pageRaw, String sizeRaw) {
    RiderHttp.staff(StaffRight.PAYOUTS_READ);
    PageRequest page = page(pageRaw, sizeRaw);
    Instant before = lateBefore();
    boolean late = "late".equals(show);
    Page<RiderCashState> found = states.search(like(q), late, before, page);
    Totals totals = states.totals(before);
    return new Holdings(
        found.map(row -> holding(row, before)).toList(),
        page.getPageNumber() + 1,
        page.getPageSize(),
        found.getTotalElements(),
        text(totals.getHeld()),
        text(totals.getOwed()),
        totals.getLate(),
        RiderRules.DEPOSIT_LATE.toHours());
  }

  private Instant lateBefore() {
    return clock.instant().minus(RiderRules.DEPOSIT_LATE);
  }

  static PageRequest page(String page, String size) {
    return OrderHttp.get(
        () ->
            PageRequest.of(
                PayoutRules.number(page, 1, 100_000) - 1, PayoutRules.number(size, 20, 100)));
  }

  static String like(String q) {
    return q == null || q.isBlank() ? "" : AuditRules.like(q.trim());
  }

  private static Holding holding(RiderCashState row, Instant lateBefore) {
    return new Holding(
        row.getAccountId(),
        row.getName(),
        row.getPhone(),
        text(row.getHeld()),
        text(row.getOwed()),
        row.getOldestAt(),
        row.getLastDepositAt(),
        row.getLastRepaymentAt(),
        row.getOldestAt() != null && row.getOldestAt().isBefore(lateBefore));
  }

  @Transactional(readOnly = true)
  public AccountPage account(UUID accountId, String pageRaw, String sizeRaw) {
    RiderHttp.staff(StaffRight.PAYOUTS_READ);
    PageRequest page = page(pageRaw, sizeRaw);
    Page<RiderCashLine> found = lines.findByAccountIdOrderByRecordedAtDescIdDesc(accountId, page);
    return new AccountPage(
        rider(accountId),
        RiderRules.rupees(money.balance(accountId)),
        lines(accountId, found.getContent()),
        page.getPageNumber() + 1,
        page.getPageSize(),
        found.getTotalElements(),
        Stream.of(
                waiting(accountId, ShortageApproval.TYPE, "shortage"),
                waiting(accountId, CashCorrectionApproval.TYPE, "correction"))
            .flatMap(Optional::stream)
            .toList());
  }

  private Optional<Waiting> waiting(UUID accountId, String type, String kind) {
    return approvals
        .waitingFor(type, RiderCashService.target(accountId))
        .map(
            id ->
                new Waiting(
                    id,
                    kind,
                    approvals.values(id, type).orElseThrow().path("amount").asText(),
                    !approvals.askedByMe(List.of(id)).isEmpty()));
  }

  /** A rider without any entry has a page too. Nobody else has one. */
  private Holding rider(UUID accountId) {
    Account account = RiderCashService.rider(accounts, accountId);
    return states
        .findById(accountId)
        .map(row -> holding(row, lateBefore()))
        .orElseGet(
            () ->
                new Holding(
                    accountId,
                    names.accounts(List.of(accountId)).get(accountId),
                    account.getPhone(),
                    "0.00",
                    "0.00",
                    null,
                    null,
                    null,
                    false));
  }

  private List<Line> lines(UUID accountId, List<RiderCashLine> rows) {
    List<RiderCashEntry> corrections = book.corrections(accountId);
    Map<UUID, String> left = new HashMap<>();
    Map<UUID, String> people =
        names.accounts(rows.stream().map(RiderCashLine::getRecordedBy).distinct().toList());
    book.entries(rows.stream().map(RiderCashLine::getId).toList())
        .forEach(
            row ->
                left.put(row.getId(), RiderCashBook.money(RiderCashBook.left(row, corrections))));
    return rows.stream()
        .map(
            row ->
                new Line(
                    row.getId(),
                    RiderTexts.receipt(row.getId()),
                    row.getKind(),
                    text(row.getAmount()),
                    text(row.getOwed()),
                    text(row.getHeldAfter()),
                    text(row.getOwedAfter()),
                    row.getOrderId(),
                    row.getRecordedAt(),
                    people.get(row.getRecordedBy()),
                    row.getMethod(),
                    row.getReference(),
                    row.getPhotoKey() != null,
                    row.getCorrectsId(),
                    RiderCashEntry.COLLECTED.equals(row.getKind()) ? null : left.get(row.getId()),
                    row.getReasonCode() == null
                        ? null
                        : ReasonCodes.label("cashout", row.getReasonCode()),
                    row.getNote(),
                    row.getApprovalId(),
                    CurrentPrincipal.require().accountId().equals(row.getRecordedBy())))
        .toList();
  }

  /** The photo of a receipt. It is a paper about a person, so the view goes to the log. */
  public RiderFile photo(UUID accountId, UUID entryId) {
    String detail = "cash photo " + entryId;
    access.guard(
        HealthAccess.RIDER_DOCUMENT,
        accountId,
        accountId.toString(),
        detail,
        () -> RiderHttp.staff(StaffRight.PAYOUTS_READ));
    RiderCashEntry entry = book.entry(accountId, entryId);
    byte[] body =
        (entry.getPhotoKey() == null
                ? Optional.<byte[]>empty()
                : documents.get(entry.getPhotoKey()))
            .orElseThrow(() -> ApiException.notFound("Photo was not found"));
    access.viewed(HealthAccess.RIDER_DOCUMENT, accountId, accountId.toString(), detail, null);
    return new RiderFile(body, entry.getPhotoType());
  }

  /** Rule 8: only a cash-out that was marked as paid on this day counts as paid out. */
  @Transactional(readOnly = true)
  public Statement statement(UUID accountId, String dayRaw) {
    RiderHttp.staff(StaffRight.PAYOUTS_READ);
    String name = rider(accountId).name();
    LocalDate day = OrderHttp.get(() -> PayoutRules.day(dayRaw, clock.today()));
    Instant from = day.atStartOfDay(clock.zone()).toInstant();
    Instant until = day.plusDays(1).atStartOfDay(clock.zone()).toInstant();
    Predicate<Instant> today = at -> at != null && !at.isBefore(from) && at.isBefore(until);
    List<RiderWalletEntry> credits =
        wallet.between(accountId, from, until).stream()
            .filter(row -> row.getOrderId() != null)
            .toList();
    List<RiderCashout> asked = cashouts.between(accountId, from, until);
    List<RiderCashLine> cash = lines.between(accountId, from, until);
    Sums end = book.before(accountId, until);
    return new Statement(
        accountId,
        name,
        day,
        RiderRules.rupees(whole(credits, row -> "earn".equals(row.getKind()))),
        RiderRules.rupees(whole(credits, row -> "bonus".equals(row.getKind()))),
        RiderRules.rupees(
            asked.stream()
                .filter(row -> row.wasPaid() && today.test(row.getDecidedAt()))
                .mapToInt(RiderCashout::getAmount)
                .sum()),
        RiderRules.rupees(
            asked.stream()
                .filter(row -> row.wasPaid() && today.test(row.getFailedAt()))
                .mapToInt(RiderCashout::getAmount)
                .sum()),
        sum(cash, RiderCashEntry.COLLECTED),
        sum(cash, RiderCashEntry.DEPOSITED),
        sum(cash, RiderCashEntry.SHORTAGE),
        sum(cash, RiderCashEntry.REPAID),
        corrected(cash, RiderCashLine::getAmount),
        corrected(cash, RiderCashLine::getOwed),
        text(end.held()),
        text(end.owed()),
        credits.stream()
            .map(
                row ->
                    new Pay(
                        row.getCreatedAt(),
                        row.getKind(),
                        RiderRules.rupees(row.getAmount()),
                        row.getOrderId()))
            .toList(),
        money.rows(asked),
        lines(accountId, cash));
  }

  private static int whole(List<RiderWalletEntry> rows, Predicate<RiderWalletEntry> wanted) {
    return rows.stream().filter(wanted).mapToInt(RiderWalletEntry::getAmount).sum();
  }

  private static String corrected(
      List<RiderCashLine> rows, Function<RiderCashLine, BigDecimal> side) {
    return text(
        rows.stream()
            .filter(row -> RiderCashEntry.CORRECTION.equals(row.getKind()))
            .map(side)
            .reduce(BigDecimal.ZERO, BigDecimal::add));
  }

  /** Without a sign. */
  private static String sum(List<RiderCashLine> rows, String kind) {
    return text(
        rows.stream()
            .filter(row -> kind.equals(row.getKind()))
            .map(row -> row.getAmount().abs().max(row.getOwed().abs()))
            .reduce(BigDecimal.ZERO, BigDecimal::add));
  }

  private static String text(BigDecimal amount) {
    return RiderCashBook.money(amount);
  }
}
