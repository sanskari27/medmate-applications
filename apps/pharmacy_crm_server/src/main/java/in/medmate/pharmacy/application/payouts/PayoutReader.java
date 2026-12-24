package in.medmate.pharmacy.application.payouts;

import in.medmate.pharmacy.application.approvals.ApprovalAction;
import in.medmate.pharmacy.application.approvals.ApprovalReader;
import in.medmate.pharmacy.application.approvals.Approvals;
import in.medmate.pharmacy.application.audit.AuditNames;
import in.medmate.pharmacy.application.orders.OrderHttp;
import in.medmate.pharmacy.domain.approvals.ApprovalRequest.Target;
import in.medmate.pharmacy.domain.approvals.ApprovalRules;
import in.medmate.pharmacy.domain.approvals.ApprovalRules.OnePerson;
import in.medmate.pharmacy.domain.approvals.ReasonCodes;
import in.medmate.pharmacy.domain.approvals.ReasonCodes.Reason;
import in.medmate.pharmacy.domain.audit.AuditRules;
import in.medmate.pharmacy.domain.identity.AccessPolicy;
import in.medmate.pharmacy.domain.identity.Pharmacy;
import in.medmate.pharmacy.domain.identity.StaffRight;
import in.medmate.pharmacy.domain.orders.OrderRules;
import in.medmate.pharmacy.domain.orders.PayoutCorrection;
import in.medmate.pharmacy.domain.orders.PayoutEntry;
import in.medmate.pharmacy.domain.orders.PayoutHold;
import in.medmate.pharmacy.domain.orders.PayoutMovement;
import in.medmate.pharmacy.domain.orders.PayoutOrder;
import in.medmate.pharmacy.domain.orders.PayoutRules;
import in.medmate.pharmacy.domain.orders.PharmacyBankChange;
import in.medmate.pharmacy.domain.orders.PharmacyPayment;
import in.medmate.pharmacy.domain.riders.RiderBank;
import in.medmate.pharmacy.persistence.identity.PharmacyRepository;
import in.medmate.pharmacy.persistence.orders.PayoutEntryRepository;
import in.medmate.pharmacy.persistence.orders.PayoutEntryRepository.DueRow;
import in.medmate.pharmacy.persistence.orders.PayoutHoldRepository;
import in.medmate.pharmacy.persistence.orders.PayoutMovementRepository;
import in.medmate.pharmacy.persistence.orders.PayoutMovementRepository.Below;
import in.medmate.pharmacy.persistence.orders.PayoutOrderRepository;
import in.medmate.pharmacy.persistence.orders.PharmacyBankChangeRepository;
import in.medmate.pharmacy.persistence.orders.PharmacyBankChangeRepository.ShopState;
import in.medmate.pharmacy.persistence.orders.PharmacyPaymentRepository;
import in.medmate.pharmacy.persistence.orders.PharmacyPayoutRepository;
import in.medmate.pharmacy.shared.clock.AppClock;
import in.medmate.pharmacy.shared.exception.ApiException;
import in.medmate.pharmacy.shared.security.CurrentPrincipal;
import in.medmate.pharmacy.shared.security.Principal;
import in.medmate.pharmacy.shared.text.Csv;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.springframework.data.domain.Limit;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

/** Everything that people read about payouts. Finance and the shop read the same numbers. */
@Service
public class PayoutReader {

  private static final LocalDate START = LocalDate.of(2020, 1, 1);
  // shortcut: one file is built in memory, a longer one asks for fewer days
  private static final int EXPORT_ROWS = 50_000;
  // shortcut: a statement is one page without parts, a longer one asks for fewer days
  private static final int STATEMENT_ROWS = 5_000;

  private static final DateTimeFormatter TIME =
      DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss", Locale.ROOT);

  /** What a line is made of: goods − discount − returned − commission + correction = amount. */
  public record Parts(
      String goods,
      String discount,
      String returned,
      String commission,
      String correction,
      String amount) {}

  /**
   * One shop with money that no payment contains.
   *
   * @param held on hold
   * @param waiting delivered less than 7 days ago
   * @param toPay what the next payment contains, below zero when the shop owes money
   * @param bank {@code missing}, {@code waiting} for confirmation, or {@code ready}
   * @param onHold the whole shop is on hold
   * @param owesSince since when the balance is below zero, else null
   * @param owes how much the shop owes then, with what is on hold and what waits. Else null
   */
  public record DueShop(
      UUID pharmacyId,
      String pharmacy,
      long orders,
      Parts parts,
      String held,
      String waiting,
      String toPay,
      String bank,
      boolean onHold,
      Instant owesSince,
      String owes) {}

  /**
   * @param toPay of all shops that can be paid now, also when the list shows only some
   * @param waitDays days between the delivery and the payment
   */
  public record DuePage(
      List<DueShop> rows,
      int page,
      int size,
      long total,
      String toPay,
      long waitDays,
      OnePerson onePerson) {}

  /**
   * @param later returns and corrections that are settled in another payment
   * @param state {@code waiting}, {@code held}, {@code due}, {@code in_payment} or {@code paid}
   * @param payableFrom when the waiting time is over
   * @param paymentStatus of the payment with this order, null without one
   */
  public record OrderRow(
      UUID id,
      UUID orderId,
      UUID pharmacyId,
      String pharmacy,
      Instant deliveredAt,
      Instant payableFrom,
      Parts parts,
      String medmateDiscount,
      String later,
      String state,
      UUID paymentId,
      Instant paidAt,
      String reference,
      String paymentStatus) {}

  public record OrderPage(List<OrderRow> rows, int page, int size, long total) {}

  /**
   * @param approval {@code none} needed, {@code waiting}, {@code approved}, or {@code missing} when
   *     the last request was not approved
   */
  public record PaymentRow(
      UUID id,
      UUID pharmacyId,
      String pharmacy,
      String status,
      String total,
      String reference,
      String approval,
      String preparedBy,
      Instant preparedAt,
      String approvedBy,
      Instant sentAt,
      Instant paidAt,
      LocalDate paidOn,
      NewBank newBank) {}

  /**
   * The bank details changed after this payment was sent, so the transfer may go to the old
   * account.
   *
   * @param madeFor the masked account of this payment
   * @param state of the new details: {@code waiting} or {@code confirmed}
   */
  public record NewBank(String madeFor, String state, Instant recordedAt) {}

  public record PaymentPage(List<PaymentRow> rows, int page, int size, long total) {}

  /** The number is masked. */
  public record Account(UUID id, String kind, String holder, String number, String ifsc) {}

  /**
   * @param kind {@code order}, {@code return} or {@code manual}
   */
  public record Entry(
      UUID id,
      String kind,
      UUID payoutId,
      UUID orderId,
      Instant deliveredAt,
      Instant at,
      Parts parts,
      String medmateDiscount,
      String reason,
      String note,
      UUID approvalId) {}

  /**
   * @param step the state that the payment came into
   */
  public record Step(String step, Instant at, String by, String note, UUID approvalId) {}

  /**
   * @param request about the approval of the payment, or null
   * @param failRequest the open request to mark it as failed, or null
   * @param secondToFail why a transfer that failed needs a second person: {@code paid}, {@code
   *     approved} or {@code amount}. Null when one person can mark it as failed
   */
  public record PaymentDetail(
      PaymentRow payment,
      Account account,
      List<Entry> entries,
      Parts sum,
      List<ApprovalAction.Warning> warnings,
      List<Step> history,
      ApprovalReader.Row request,
      UUID failRequest,
      String secondToFail) {}

  /**
   * @param phone the number to call, the one from before the change
   */
  public record BankChange(
      Account account,
      String state,
      Account before,
      String phone,
      String recordedBy,
      Instant recordedAt,
      Instant decidedAt,
      UUID request) {}

  public record Hold(
      UUID id,
      UUID payoutId,
      UUID orderId,
      String source,
      String reason,
      String note,
      boolean strict,
      String setBy,
      Instant setAt,
      Instant releasedAt,
      String releasedBy,
      String releaseReason,
      UUID request) {}

  /**
   * @param balance what MedMate owes the shop with everything that is not paid, also in a payment
   * @param locked nobody can release the hold of the lock then
   */
  public record Shop(
      UUID pharmacyId,
      String pharmacy,
      String balance,
      boolean locked,
      DueShop due,
      List<BankChange> bank,
      List<Hold> holds,
      List<PaymentRow> live) {}

  /**
   * The entries of one order in every payment, and what it is worth now.
   *
   * @param hold the open one that staff put on this order, or null
   */
  public record OrderDetail(
      OrderRow order, List<Entry> entries, Parts sum, UUID request, Hold hold) {}

  /**
   * @param kind {@code order}, {@code return}, {@code manual}, {@code payment} or {@code
   *     payment_failed}
   * @param reason for staff only
   */
  public record Movement(
      UUID id,
      Instant at,
      String kind,
      UUID orderId,
      UUID paymentId,
      Parts parts,
      String balance,
      String reference,
      LocalDate paidOn,
      String reason) {}

  /** Empty until the chartered accountant has answered (12, rule 9). */
  public record Tax(String name, String amount) {}

  public record Statement(
      UUID pharmacyId,
      String pharmacy,
      LocalDate from,
      LocalDate to,
      String opening,
      List<Movement> movements,
      List<Tax> taxes,
      String closing) {}

  /** What the shop reads about its own account. */
  public record MyBank(String state, Account account, boolean changing) {}

  /**
   * The names of the first release, which an open console still reads: {@code gross} is after the
   * discount of the shop. The amounts are the ones that are settled together with the order.
   */
  public record MyOrder(
      UUID id,
      UUID orderId,
      UUID pharmacyId,
      String pharmacy,
      Instant deliveredAt,
      String gross,
      String returned,
      String commission,
      String net,
      String status,
      Instant paidAt,
      String reference,
      String correction,
      String later,
      String medmateDiscount,
      String state,
      Instant payableFrom,
      String goods,
      String discount) {}

  /**
   * @param due everything that MedMate owes the shop now, below zero when the shop owes MedMate
   */
  public record MyPage(
      List<MyOrder> payouts,
      String due,
      int page,
      int size,
      long total,
      long waitDays,
      MyBank bank,
      boolean onHold) {}

  private final PayoutEntryRepository entries;
  private final PayoutOrderRepository orders;
  private final PayoutMovementRepository movements;
  private final PharmacyPaymentRepository payments;
  private final PharmacyBankChangeRepository banks;
  private final PayoutHoldRepository holds;
  private final PharmacyPayoutRepository payouts;
  private final PharmacyRepository pharmacies;
  private final PaymentLedger ledger;
  private final Approvals approvals;
  private final ApprovalReader requests;
  private final AuditNames names;
  private final AppClock clock;

  public PayoutReader(
      PayoutEntryRepository entries,
      PayoutOrderRepository orders,
      PayoutMovementRepository movements,
      PharmacyPaymentRepository payments,
      PharmacyBankChangeRepository banks,
      PayoutHoldRepository holds,
      PharmacyPayoutRepository payouts,
      PharmacyRepository pharmacies,
      PaymentLedger ledger,
      Approvals approvals,
      ApprovalReader requests,
      AuditNames names,
      AppClock clock) {
    this.entries = entries;
    this.orders = orders;
    this.movements = movements;
    this.payments = payments;
    this.banks = banks;
    this.holds = holds;
    this.payouts = payouts;
    this.pharmacies = pharmacies;
    this.ledger = ledger;
    this.approvals = approvals;
    this.requests = requests;
    this.names = names;
    this.clock = clock;
  }

  // ---- the shops with money that is due

  /**
   * @param show empty for all, {@code ready} for the ones that can be paid now, {@code owes} for
   *     the ones that owe MedMate
   */
  // shortcut: reads every shop with open money and cuts the page here, a page in the query from
  // about 5,000 shops on
  @Transactional(readOnly = true)
  public DuePage due(String queryRaw, String show, String pageRaw, String sizeRaw) {
    PayoutAccess.staff(StaffRight.PAYOUTS_READ);
    String wanted = show == null ? "" : show;
    if (!Set.of("", "ready", "owes").contains(wanted)) {
      throw ApiException.badRequest(PayoutRules.STATUS);
    }
    int page = OrderHttp.get(() -> PayoutRules.number(pageRaw, 1, 999_999));
    int size = OrderHttp.get(() -> PayoutRules.number(sizeRaw, 25, 100));
    String query = queryRaw == null ? "" : queryRaw.trim().toLowerCase(Locale.ROOT);
    List<DueRow> every = entries.due(true, null, before());
    Banks known = banks(every.stream().map(DueRow::getPharmacyId).toList());
    // Below zero is only possible when the entries without a payment are. A payment is never below.
    Map<UUID, Below> below =
        below(
            every.stream()
                .filter(row -> row.getAmount().signum() < 0)
                .map(DueRow::getPharmacyId)
                .toList());
    List<DueRow> found =
        every.stream()
            .filter(
                row -> String.valueOf(row.getPharmacy()).toLowerCase(Locale.ROOT).contains(query))
            .filter(row -> !"ready".equals(wanted) || known.payable(row))
            .filter(row -> !"owes".equals(wanted) || below.containsKey(row.getPharmacyId()))
            .sorted(
                Comparator.comparing(DueRow::getToPay)
                    .reversed()
                    .thenComparing(DueRow::getPharmacyId))
            .toList();
    BigDecimal toPay =
        every.stream()
            .filter(known::payable)
            .map(DueRow::getToPay)
            .reduce(BigDecimal.ZERO, BigDecimal::add);
    List<DueRow> shown = found.stream().skip((page - 1L) * size).limit(size).toList();
    return new DuePage(
        shown.stream().map(row -> shop(row, known, below)).toList(),
        page,
        size,
        found.size(),
        OrderRules.text(toPay),
        PayoutRules.WAITS.toDays(),
        ApprovalRules.ONE_PERSON);
  }

  private DueShop shop(DueRow row, Banks known, Map<UUID, Below> below) {
    UUID id = row.getPharmacyId();
    Below owes = below.get(id);
    return new DueShop(
        id,
        row.getPharmacy(),
        row.getOrders(),
        parts(
            row.getGoods(),
            row.getDiscount(),
            row.getReturned(),
            row.getCommission(),
            row.getCorrection(),
            row.getAmount()),
        OrderRules.text(row.getHeld()),
        OrderRules.text(row.getWaiting()),
        OrderRules.text(row.getToPay()),
        known.state(id),
        known.held().contains(id),
        owes == null ? null : owes.getSince(),
        owes == null ? null : OrderRules.text(owes.getBalance().negate()));
  }

  private record Banks(Set<UUID> confirmed, Set<UUID> waiting, Set<UUID> held) {
    String state(UUID id) {
      return waiting.contains(id) ? "waiting" : confirmed.contains(id) ? "ready" : "missing";
    }

    boolean payable(DueRow row) {
      return "ready".equals(state(row.getPharmacyId())) && row.getToPay().signum() > 0;
    }
  }

  private Banks banks(Collection<UUID> shops) {
    Set<UUID> confirmed = new HashSet<>();
    Set<UUID> waiting = new HashSet<>();
    for (ShopState row : banks.states(shops)) {
      (PharmacyBankChange.WAITING.equals(row.getState()) ? waiting : confirmed)
          .add(row.getPharmacyId());
    }
    return new Banks(confirmed, waiting, new HashSet<>(holds.shopsOnHold(shops)));
  }

  private Map<UUID, Below> below(Collection<UUID> shops) {
    return movements.below(shops).stream()
        .collect(Collectors.toMap(Below::getPharmacyId, Function.identity()));
  }

  private Instant before() {
    return clock.instant().minus(PayoutRules.WAITS);
  }

  // ---- one shop

  @Transactional(readOnly = true)
  public Shop shop(UUID pharmacyId) {
    PayoutAccess.staff(StaffRight.PAYOUTS_READ);
    Pharmacy pharmacy = pharmacy(pharmacyId);
    List<UUID> one = List.of(pharmacyId);
    DueShop due =
        entries.due(false, pharmacyId, before()).stream()
            .findFirst()
            .map(row -> shop(row, banks(one), below(one)))
            .orElse(null);
    List<PharmacyBankChange> bank = banks.findByPharmacyIdOrderByChangedAtDesc(pharmacyId);
    List<PayoutHold> hold = holds.findByPharmacyIdOrderBySetAtDesc(pharmacyId);
    Set<UUID> people = new HashSet<>();
    bank.forEach(row -> people.add(row.getChangedBy()));
    hold.forEach(row -> Stream.of(row.getSetBy(), row.getReleasedBy()).forEach(people::add));
    people.remove(null);
    Map<UUID, String> known = names.accounts(people);
    return new Shop(
        pharmacyId,
        pharmacy.getName(),
        OrderRules.text(movements.balance(pharmacyId)),
        pharmacies.blocked(pharmacyId),
        due,
        bank.stream().map(row -> bank(row, known)).toList(),
        hold.stream().map(row -> hold(row, known)).toList(),
        rows(payments.live(pharmacyId)));
  }

  private BankChange bank(PharmacyBankChange row, Map<UUID, String> known) {
    return new BankChange(
        account(row.getId(), row.fresh()),
        row.getState(),
        account(null, row.old()),
        row.getPhone(),
        known.get(row.getChangedBy()),
        row.getChangedAt(),
        row.getDecidedAt(),
        approvals.waitingFor(BankApproval.TYPE, PharmacyBanks.target(row)).orElse(null));
  }

  private Hold hold(PayoutHold row, Map<UUID, String> known) {
    return new Hold(
        row.getId(),
        row.getPayoutId(),
        row.getPayoutId() == null
            ? null
            : payouts.findById(row.getPayoutId()).orElseThrow().getOrderId(),
        row.getSource(),
        PayoutHold.LOCK.equals(row.getSource())
            ? "The pharmacy was locked"
            : ReasonCodes.label("payout", row.getReasonCode()),
        row.getNote(),
        row.isStrict(),
        name(known, row.getSetBy()),
        row.getSetAt(),
        row.getReleasedAt(),
        name(known, row.getReleasedBy()),
        row.getReleaseReason(),
        approvals
            .waitingFor(ReleaseApproval.TYPE, new Target("payout_hold", row.getId().toString()))
            .orElse(null));
  }

  private static String name(Map<UUID, String> known, UUID id) {
    return id == null ? null : known.get(id);
  }

  static Account account(UUID id, RiderBank bank) {
    return bank == null
        ? null
        : new Account(id, bank.kind(), bank.holder(), BankApproval.masked(bank), bank.ifsc());
  }

  // ---- the orders

  @Transactional(readOnly = true)
  public OrderPage orders(
      UUID pharmacyId, String status, String from, String to, String page, String size) {
    PayoutAccess.staff(StaffRight.PAYOUTS_READ);
    int number = OrderHttp.get(() -> PayoutRules.number(page, 1, 999_999));
    int limit = OrderHttp.get(() -> PayoutRules.number(size, 25, 100));
    Page<PayoutOrder> found = find(pharmacyId, status, from, to, PageRequest.of(number - 1, limit));
    return new OrderPage(orders(found.getContent()), number, limit, found.getTotalElements());
  }

  @Transactional(readOnly = true)
  public OrderDetail order(UUID pharmacyId, UUID payoutId) {
    PayoutAccess.staff(StaffRight.PAYOUTS_READ);
    PayoutOrder row =
        orders
            .findByIdAndPharmacyId(payoutId, pharmacyId)
            .orElseThrow(() -> ApiException.notFound("Order was not found"));
    List<PayoutEntry> all = entries.findByPayoutIdOrderByAtAscIdAsc(payoutId);
    return new OrderDetail(
        orders(List.of(row)).get(0),
        all.stream().map(PayoutReader::entry).toList(),
        sum(all),
        approvals
            .waitingFor(CorrectionApproval.TYPE, new Target("payout", payoutId.toString()))
            .orElse(null),
        holds
            .open(pharmacyId, payoutId, PayoutHold.STAFF)
            .map(hold -> hold(hold, names.accounts(List.of(hold.getSetBy()))))
            .orElse(null));
  }

  private record FileRow(String kind, OrderRow row) {}

  /**
   * The orders, and the open returns and corrections of orders that are in a payment already. The
   * next payment contains them too, so without them somebody would transfer too much. A shop that
   * cannot be paid now, because its bank details are missing or because it owes more than it gets,
   * has 0.00 in {@code to_pay_now}, and the state says why. So the sum of the column is what the
   * page shows for all pharmacies that can be paid now, or for one of them. With chosen days it is
   * only the part of these days. One view of the database for all reads, or an order that is
   * prepared in between would be in neither place or in both.
   */
  @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
  public String ordersCsv(UUID pharmacyId, String status, String from, String to) {
    PayoutAccess.staff(StaffRight.PAYOUTS_READ);
    String wanted = OrderHttp.get(() -> PayoutRules.status(status));
    List<FileRow> found = new ArrayList<>();
    orders(find(pharmacyId, wanted, from, to, PageRequest.of(0, EXPORT_ROWS + 1)).getContent())
        .forEach(row -> found.add(new FileRow(PayoutEntry.ORDER, row)));
    if (!"paid".equals(wanted)) {
      List<PayoutEntry> later =
          entries.later(
              !"due".equals(wanted),
              pharmacyId == null,
              pharmacyId,
              from(from),
              until(to),
              Limit.of(EXPORT_ROWS + 1));
      Map<UUID, String> shops =
          names.pharmacies(later.stream().map(PayoutEntry::getPharmacyId).distinct().toList());
      later.forEach(
          entry ->
              found.add(
                  new FileRow(entry.getKind(), later(entry, shops.get(entry.getPharmacyId())))));
    }
    whole(found);
    Banks known = banks(found.stream().map(line -> line.row().pharmacyId()).distinct().toList());
    Set<UUID> payable =
        entries.due(pharmacyId == null, pharmacyId, before()).stream()
            .filter(known::payable)
            .map(DueRow::getPharmacyId)
            .collect(Collectors.toSet());
    List<List<String>> rows = new ArrayList<>();
    for (FileRow line : found) {
      OrderRow row = line.row();
      boolean due = "due".equals(row.state());
      boolean now = due && payable.contains(row.pharmacyId());
      rows.add(
          line(
              // First, because somebody can make transfers from this file.
              due && !now ? BLOCKED.get(known.state(row.pharmacyId())) : STATES.get(row.state()),
              now ? row.parts().amount() : "0.00",
              KINDS.get(line.kind()),
              row.id(),
              row.orderId(),
              row.pharmacyId(),
              row.pharmacy(),
              BANKS.get(known.state(row.pharmacyId())),
              row.deliveredAt(),
              row.parts(),
              row.medmateDiscount(),
              row.later(),
              row.paymentId(),
              row.paidAt(),
              row.reference()));
    }
    return csv(
        "state,to_pay_now,line,payout,order,pharmacy_id,pharmacy,bank_details,delivered,goods,discount_of_shop,"
            + "returned,commission,corrections,net,discount_of_medmate,changed_later,payment,paid,"
            + "reference",
        rows);
  }

  private static final Map<String, String> STATES =
      Map.of(
          "waiting",
          "Waits " + PayoutRules.WAITS.toDays() + " days after the delivery",
          "held",
          "On hold",
          "due",
          "Can be paid",
          "in_payment",
          "In a payment already",
          "paid",
          "Paid");

  /** Why a shop gets nothing now, by the state of its bank details. */
  private static final Map<String, String> BLOCKED =
      Map.of(
          "missing",
          "Bank details missing",
          "waiting",
          "Bank details wait for confirmation",
          "ready",
          "Covers what the pharmacy owes");

  private static final Map<String, String> KINDS =
      Map.of(
          PayoutEntry.ORDER,
          "Order",
          PayoutCorrection.RETURN,
          "Later return",
          PayoutCorrection.MANUAL,
          "Later correction");
  private static final Map<String, String> BANKS =
      Map.of("ready", "Confirmed", "waiting", "Wait for confirmation", "missing", "Missing");

  private Page<PayoutOrder> find(
      UUID pharmacyId, String status, String from, String to, Pageable page) {
    String wanted = OrderHttp.get(() -> PayoutRules.status(status));
    return orders.search(wanted, pharmacyId == null, pharmacyId, from(from), until(to), page);
  }

  private Instant from(String day) {
    return start(OrderHttp.get(() -> PayoutRules.day(day, START)));
  }

  private Instant until(String day) {
    return start(OrderHttp.get(() -> PayoutRules.day(day, clock.today())).plusDays(1));
  }

  /** A file that stops without saying so would hide money. */
  private static <T> List<T> whole(List<T> rows) {
    if (rows.size() > EXPORT_ROWS) {
      throw ApiException.badRequest(
          "This file would have more than 50,000 lines. Choose one pharmacy or fewer days.");
    }
    return rows;
  }

  private List<OrderRow> orders(List<PayoutOrder> rows) {
    Map<UUID, String> known =
        names.pharmacies(rows.stream().map(PayoutOrder::getPharmacyId).distinct().toList());
    return rows.stream()
        .map(
            row ->
                new OrderRow(
                    row.getId(),
                    row.getOrderId(),
                    row.getPharmacyId(),
                    known.get(row.getPharmacyId()),
                    row.getDeliveredAt(),
                    row.getDeliveredAt().plus(PayoutRules.WAITS),
                    parts(
                        row.getGoods(),
                        row.getDiscount(),
                        row.getReturned(),
                        row.getCommission(),
                        row.getCorrection(),
                        row.getNet()),
                    OrderRules.text(row.getMedmateDiscount()),
                    OrderRules.text(row.getLater()),
                    state(row),
                    row.getPaymentId(),
                    row.getPaidAt(),
                    row.getReference(),
                    row.getPaymentStatus()))
        .toList();
  }

  private String state(PayoutOrder row) {
    if (row.getPaymentId() != null) {
      return PharmacyPayment.PAID.equals(row.getPaymentStatus()) ? "paid" : "in_payment";
    }
    return open(row.isHeld(), row.getDeliveredAt());
  }

  private String open(boolean held, Instant deliveredAt) {
    if (held) {
      return "held";
    }
    return deliveredAt.isAfter(before()) ? "waiting" : "due";
  }

  private OrderRow later(PayoutEntry entry, String pharmacy) {
    return new OrderRow(
        entry.getPayoutId(),
        entry.getOrderId(),
        entry.getPharmacyId(),
        pharmacy,
        entry.getDeliveredAt(),
        entry.getDeliveredAt().plus(PayoutRules.WAITS),
        parts(
            entry.getGoods(),
            entry.getDiscount(),
            entry.getReturned(),
            entry.getCommission(),
            entry.getCorrection(),
            entry.getAmount()),
        OrderRules.text(entry.getMedmateDiscount()),
        null,
        open(entry.isHeld(), entry.getDeliveredAt()),
        null,
        null,
        null,
        null);
  }

  // ---- the payments

  @Transactional(readOnly = true)
  public PaymentPage payments(
      UUID pharmacyId,
      String status,
      String reference,
      String from,
      String to,
      String page,
      String size) {
    PayoutAccess.staff(StaffRight.PAYOUTS_READ);
    int number = OrderHttp.get(() -> PayoutRules.number(page, 1, 999_999));
    int limit = OrderHttp.get(() -> PayoutRules.number(size, 25, 100));
    Page<PharmacyPayment> found =
        find(pharmacyId, status, reference, from, to, PageRequest.of(number - 1, limit));
    return new PaymentPage(rows(found.getContent()), number, limit, found.getTotalElements());
  }

  @Transactional(readOnly = true)
  public String paymentsCsv(
      UUID pharmacyId, String status, String reference, String from, String to) {
    PayoutAccess.staff(StaffRight.PAYOUTS_READ);
    List<List<String>> rows = new ArrayList<>();
    for (PaymentRow row :
        rows(
            whole(
                find(pharmacyId, status, reference, from, to, PageRequest.of(0, EXPORT_ROWS + 1))
                    .getContent()))) {
      rows.add(
          line(
              row.id(),
              row.pharmacyId(),
              row.pharmacy(),
              row.status(),
              row.total(),
              row.reference(),
              row.preparedBy(),
              row.preparedAt(),
              row.approvedBy(),
              row.sentAt(),
              row.paidOn(),
              row.paidAt()));
    }
    return csv(
        "payment,pharmacy_id,pharmacy,state,total,reference,prepared_by,prepared,approved_by,sent,"
            + "bank_day,marked_as_paid",
        rows);
  }

  private Page<PharmacyPayment> find(
      UUID pharmacyId, String status, String reference, String from, String to, Pageable page) {
    String wanted = OrderHttp.get(() -> PayoutRules.paymentStatus(status));
    return payments.search(
        wanted,
        pharmacyId == null,
        pharmacyId,
        reference == null || reference.isBlank() ? "" : AuditRules.like(reference.trim()),
        from(from),
        until(to),
        page);
  }

  private List<PaymentRow> rows(List<PharmacyPayment> found) {
    Map<UUID, PharmacyBankChange> newest = new HashMap<>();
    banks
        .findByPharmacyIdInAndStateInOrderByChangedAtAsc(
            found.stream()
                .filter(PayoutReader::onItsWay)
                .map(PharmacyPayment::getPharmacyId)
                .toList(),
            List.of(PharmacyBankChange.WAITING, PharmacyBankChange.CONFIRMED))
        .forEach(change -> newest.put(change.getPharmacyId(), change));
    Set<UUID> waiting =
        approvals.stillWaiting(
            found.stream().map(PharmacyPayment::getApprovalId).filter(Objects::nonNull).toList());
    Map<UUID, UUID> deciders =
        approvals.deciders(
            found.stream()
                .filter(row -> row.getApprovedAt() != null)
                .map(PharmacyPayment::getApprovalId)
                .toList());
    Set<UUID> people = new HashSet<>(deciders.values());
    found.stream()
        .map(PharmacyPayment::getPreparedBy)
        .filter(Objects::nonNull)
        .forEach(people::add);
    Map<UUID, String> known = names.accounts(people);
    Map<UUID, String> shops =
        names.pharmacies(found.stream().map(PharmacyPayment::getPharmacyId).distinct().toList());
    return found.stream()
        .map(
            row ->
                new PaymentRow(
                    row.getId(),
                    row.getPharmacyId(),
                    shops.get(row.getPharmacyId()),
                    row.getStatus(),
                    OrderRules.text(row.getTotal()),
                    row.getReference(),
                    approval(row, waiting),
                    name(known, row.getPreparedBy()),
                    row.getPreparedAt(),
                    name(known, deciders.get(row.getApprovalId())),
                    row.getSentAt(),
                    row.getPaidAt(),
                    row.getPaidOn(),
                    onItsWay(row) ? newBank(row, newest.get(row.getPharmacyId())) : null))
        .toList();
  }

  /** The account of a payment from before V57 is not known, so nobody can compare it. */
  private static boolean onItsWay(PharmacyPayment row) {
    return PharmacyPayment.SENT.equals(row.getStatus()) && row.getBankChangeId() != null;
  }

  /** The details of a payment were the newest confirmed ones, so any other ones came later. */
  private NewBank newBank(PharmacyPayment row, PharmacyBankChange newest) {
    return newest.getId().equals(row.getBankChangeId())
        ? null
        : new NewBank(
            BankApproval.masked(ledger.bank(row)), newest.getState(), newest.getChangedAt());
  }

  private static String approval(PharmacyPayment row, Set<UUID> waiting) {
    if (!row.isSecondPerson()) {
      return "none";
    }
    if (row.getApprovedAt() != null) {
      return "approved";
    }
    return waiting.contains(row.getApprovalId()) ? "waiting" : "missing";
  }

  @Transactional(readOnly = true)
  public PaymentDetail payment(UUID id) {
    PayoutAccess.staff(StaffRight.PAYOUTS_READ);
    PharmacyPayment payment =
        payments.findById(id).orElseThrow(() -> ApiException.notFound("Payment was not found"));
    List<PayoutEntry> all = entries.ofPayment(id);
    return new PaymentDetail(
        rows(List.of(payment)).get(0),
        account(payment.getBankChangeId(), ledger.bank(payment)),
        all.stream().map(PayoutReader::entry).toList(),
        sum(all),
        payment.stoppable() || payment.isImported() ? ledger.warnings(payment) : List.of(),
        history(payment),
        payment.getApprovalId() == null ? null : requests.own(payment.getApprovalId()),
        approvals.waitingFor(FailedApproval.TYPE, PharmacyPayments.target(payment)).orElse(null),
        payment.failing());
  }

  private List<Step> history(PharmacyPayment row) {
    UUID decider =
        row.getApprovedAt() == null
            ? null
            : approvals.deciders(List.of(row.getApprovalId())).get(row.getApprovalId());
    Map<UUID, String> known =
        names.accounts(
            Stream.of(
                    row.getPreparedBy(),
                    decider,
                    row.getSentBy(),
                    row.getPaidBy(),
                    row.getWithdrawnBy(),
                    row.getFailedBy())
                .filter(Objects::nonNull)
                .distinct()
                .toList());
    String moved = row.isImported() ? "Carried over from before payments were stored" : null;
    String failed =
        row.getFailedCode() == null
            ? null
            : PayoutAccess.words(new Reason(row.getFailedCode(), row.getFailedNote()));
    return Stream.of(
            new Step(
                PharmacyPayment.PREPARED,
                row.getPreparedAt(),
                name(known, row.getPreparedBy()),
                moved,
                null),
            new Step(
                PharmacyPayment.APPROVED,
                row.getApprovedAt(),
                name(known, decider),
                null,
                row.getApprovalId()),
            new Step(
                PharmacyPayment.SENT, row.getSentAt(), name(known, row.getSentBy()), null, null),
            new Step(
                PharmacyPayment.PAID,
                row.getPaidAt(),
                name(known, row.getPaidBy()),
                row.getReference(),
                null),
            new Step(
                PharmacyPayment.WITHDRAWN,
                row.getWithdrawnAt(),
                name(known, row.getWithdrawnBy()),
                row.getWithdrawnReason(),
                null),
            new Step(
                PharmacyPayment.FAILED,
                row.getFailedAt(),
                name(known, row.getFailedBy()),
                failed,
                row.getFailedApprovalId()))
        .filter(step -> step.at() != null)
        .toList();
  }

  // ---- the statement

  @Transactional(readOnly = true)
  public Statement statement(UUID pharmacyId, String from, String to) {
    PayoutAccess.staff(StaffRight.PAYOUTS_READ);
    return statement(pharmacyId, from, to, true);
  }

  @Transactional(readOnly = true)
  public String statementCsv(UUID pharmacyId, String from, String to) {
    return statementCsv(statement(pharmacyId, from, to));
  }

  @Transactional(readOnly = true)
  public Statement myStatement(String from, String to) {
    return statement(member(), from, to, false);
  }

  @Transactional(readOnly = true)
  public String myStatementCsv(String from, String to) {
    return statementCsv(myStatement(from, to));
  }

  private Statement statement(UUID pharmacyId, String fromRaw, String toRaw, boolean staff) {
    LocalDate to = OrderHttp.get(() -> PayoutRules.day(toRaw, clock.today()));
    LocalDate from = OrderHttp.get(() -> PayoutRules.day(fromRaw, to.withDayOfMonth(1)));
    if (from.isAfter(to)) {
      throw ApiException.badRequest("The last day is before the first day.");
    }
    List<PayoutMovement> found =
        movements.between(
            pharmacyId, start(from), start(to.plusDays(1)), Limit.of(STATEMENT_ROWS + 1));
    if (found.size() > STATEMENT_ROWS) {
      throw ApiException.badRequest("This period has too many lines. Choose fewer days.");
    }
    BigDecimal opening = movements.balance(pharmacyId, start(from));
    BigDecimal balance = opening;
    List<Movement> rows = new ArrayList<>();
    for (PayoutMovement row : found) {
      balance = balance.add(row.getAmount());
      rows.add(
          new Movement(
              row.getId(),
              row.getAt(),
              row.getKind(),
              row.getOrderId(),
              row.getPaymentId(),
              parts(
                  row.getGoods(),
                  row.getDiscount(),
                  row.getReturned(),
                  row.getCommission(),
                  row.getCorrection(),
                  row.getAmount()),
              OrderRules.text(balance),
              row.getReference(),
              row.getPaidOn(),
              staff && row.getReasonCode() != null
                  ? ReasonCodes.label("payout", row.getReasonCode())
                  : null));
    }
    return new Statement(
        pharmacyId,
        pharmacy(pharmacyId).getName(),
        from,
        to,
        OrderRules.text(opening),
        rows,
        PayoutRules.TAXES.stream().map(name -> new Tax(name, null)).toList(),
        OrderRules.text(balance));
  }

  private static final Map<String, String> WORDS =
      Map.of(
          PayoutEntry.ORDER,
          "Order delivered",
          PayoutCorrection.RETURN,
          "Goods returned",
          PayoutCorrection.MANUAL,
          "Correction by MedMate",
          "payment",
          "Paid to you",
          "payment_failed",
          "Payment came back");

  private String statementCsv(Statement statement) {
    List<List<String>> rows = new ArrayList<>();
    rows.add(
        line(statement.from(), "Opening balance", null, NOTHING, statement.opening(), null, null));
    for (Movement row : statement.movements()) {
      rows.add(
          line(
              row.at(),
              WORDS.get(row.kind()),
              row.orderId(),
              row.parts(),
              row.balance(),
              row.reference(),
              row.paidOn()));
    }
    for (Tax tax : statement.taxes()) {
      rows.add(line(statement.to(), tax.name(), null, NOTHING, null, null, null));
    }
    rows.add(
        line(statement.to(), "Closing balance", null, NOTHING, statement.closing(), null, null));
    return csv(
        "date,line,order,goods,discount_of_shop,returned,commission,corrections,amount,balance,"
            + "reference,bank_day",
        rows);
  }

  // ---- for the pharmacy itself

  @Transactional(readOnly = true)
  public MyPage mine(String status, String from, String to, String page, String size) {
    UUID pharmacyId = member();
    int number = OrderHttp.get(() -> PayoutRules.number(page, 1, 999_999));
    int limit = OrderHttp.get(() -> PayoutRules.number(size, 25, 100));
    // For the shop, due has always been everything that is not paid.
    String wanted = "due".equals(status) ? "unpaid" : status;
    Page<PayoutOrder> found = find(pharmacyId, wanted, from, to, PageRequest.of(number - 1, limit));
    List<OrderRow> rows = orders(found.getContent());
    List<MyOrder> mine = new ArrayList<>();
    for (int at = 0; at < rows.size(); at++) {
      OrderRow row = rows.get(at);
      mine.add(
          new MyOrder(
              row.id(),
              row.orderId(),
              row.pharmacyId(),
              row.pharmacy(),
              row.deliveredAt(),
              OrderRules.text(found.getContent().get(at).getGross()),
              row.parts().returned(),
              row.parts().commission(),
              row.parts().amount(),
              PharmacyPayment.PAID.equals(row.state()) ? "paid" : "due",
              row.paidAt(),
              row.reference(),
              row.parts().correction(),
              row.later(),
              row.medmateDiscount(),
              row.state(),
              row.payableFrom(),
              row.parts().goods(),
              row.parts().discount()));
    }
    Banks known = banks(List.of(pharmacyId));
    return new MyPage(
        mine,
        OrderRules.text(movements.balance(pharmacyId)),
        number,
        limit,
        found.getTotalElements(),
        PayoutRules.WAITS.toDays(),
        new MyBank(
            known.state(pharmacyId),
            banks
                .findFirstByPharmacyIdAndStateOrderByDecidedAtDesc(
                    pharmacyId, PharmacyBankChange.CONFIRMED)
                .map(row -> account(null, row.fresh()))
                .orElse(null),
            known.waiting().contains(pharmacyId)),
        known.held().contains(pharmacyId));
  }

  private static UUID member() {
    Principal actor = CurrentPrincipal.require();
    if (!AccessPolicy.pharmacy(actor, actor.pharmacyId(), "reports:read")) {
      throw ApiException.forbidden("Payouts cannot be read");
    }
    return actor.pharmacyId();
  }

  // ---- shared

  private Pharmacy pharmacy(UUID id) {
    return pharmacies
        .findById(id)
        .orElseThrow(() -> ApiException.notFound("Pharmacy was not found"));
  }

  private Instant start(LocalDate day) {
    return day.atStartOfDay(clock.zone()).toInstant();
  }

  private static Entry entry(PayoutEntry row) {
    return new Entry(
        row.getId(),
        row.getKind(),
        row.getPayoutId(),
        row.getOrderId(),
        row.getDeliveredAt(),
        row.getAt(),
        parts(
            row.getGoods(),
            row.getDiscount(),
            row.getReturned(),
            row.getCommission(),
            row.getCorrection(),
            row.getAmount()),
        OrderRules.text(row.getMedmateDiscount()),
        row.getReasonCode() == null ? null : ReasonCodes.label("payout", row.getReasonCode()),
        row.getNote(),
        row.getApprovalId());
  }

  private static Parts sum(List<PayoutEntry> rows) {
    BigDecimal[] sums = new BigDecimal[6];
    Arrays.fill(sums, BigDecimal.ZERO);
    for (PayoutEntry row : rows) {
      sums[0] = sums[0].add(row.getGoods());
      sums[1] = sums[1].add(row.getDiscount());
      sums[2] = sums[2].add(row.getReturned());
      sums[3] = sums[3].add(row.getCommission());
      sums[4] = sums[4].add(row.getCorrection());
      sums[5] = sums[5].add(row.getAmount());
    }
    return parts(sums[0], sums[1], sums[2], sums[3], sums[4], sums[5]);
  }

  private static final Parts NOTHING = new Parts(null, null, null, null, null, null);

  private static Parts parts(
      BigDecimal goods,
      BigDecimal discount,
      BigDecimal returned,
      BigDecimal commission,
      BigDecimal correction,
      BigDecimal amount) {
    return new Parts(
        OrderRules.text(goods),
        OrderRules.text(discount),
        OrderRules.text(returned),
        OrderRules.text(commission),
        OrderRules.text(correction),
        OrderRules.text(amount));
  }

  /** The cells of one row. An empty value is an empty cell. A time is the one in India. */
  private List<String> line(Object... values) {
    List<String> cells = new ArrayList<>();
    for (Object value : values) {
      if (value instanceof Parts parts) {
        cells.addAll(
            line(
                parts.goods(),
                parts.discount(),
                parts.returned(),
                parts.commission(),
                parts.correction(),
                parts.amount()));
      } else if (value instanceof Instant at) {
        cells.add(TIME.withZone(clock.zone()).format(at));
      } else {
        cells.add(Csv.cell(Objects.toString(value, "")));
      }
    }
    return cells;
  }

  private static String csv(String head, List<List<String>> rows) {
    StringBuilder out = new StringBuilder(head).append('\n');
    rows.forEach(row -> out.append(String.join(",", row)).append('\n'));
    return out.toString();
  }
}
