package in.medmate.pharmacy.application.riders;

import in.medmate.pharmacy.application.approvals.Approvals;
import in.medmate.pharmacy.application.approvals.Approvals.Ask;
import in.medmate.pharmacy.application.approvals.Approvals.Receipt;
import in.medmate.pharmacy.application.approvals.Reasons;
import in.medmate.pharmacy.application.audit.StaffAudit;
import in.medmate.pharmacy.application.identity.OutletService.FilePart;
import in.medmate.pharmacy.application.identity.UploadSwap;
import in.medmate.pharmacy.application.identity.ports.DocumentStore;
import in.medmate.pharmacy.application.orders.OrderHttp;
import in.medmate.pharmacy.application.riders.ports.RiderCash.Sums;
import in.medmate.pharmacy.domain.approvals.ApprovalRequest.Target;
import in.medmate.pharmacy.domain.approvals.ReasonCodes;
import in.medmate.pharmacy.domain.approvals.ReasonCodes.Reason;
import in.medmate.pharmacy.domain.identity.Account;
import in.medmate.pharmacy.domain.identity.StaffRight;
import in.medmate.pharmacy.domain.orders.PayoutRules;
import in.medmate.pharmacy.domain.prescriptions.Invalid;
import in.medmate.pharmacy.domain.prescriptions.PrescriptionRules;
import in.medmate.pharmacy.domain.riders.RiderCashEntry;
import in.medmate.pharmacy.domain.riders.RiderCashEntry.HandIn;
import in.medmate.pharmacy.domain.riders.RiderRules;
import in.medmate.pharmacy.domain.riders.RiderTexts;
import in.medmate.pharmacy.persistence.identity.AccountRepository;
import in.medmate.pharmacy.persistence.riders.RiderCashEntryRepository;
import in.medmate.pharmacy.shared.clock.AppClock;
import in.medmate.pharmacy.shared.exception.ApiException;
import in.medmate.pharmacy.shared.security.Principal;
import java.math.BigDecimal;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

/** What finance records about the cash of a rider (CSH-1, 2, 5 and 11). */
@Service
public class RiderCashService {

  /** The corrections of one rider within 24 hours count together for the limit of one person. */
  static final String CORRECTED = "rider-cash";

  private static final String SLOT = "cash-photo";
  private static final String USED = "This form was used for something else. Open it again.";

  /** What finance typed. The reference is for bank and UPI only. */
  public record Money(String amount, String method, String reference) {}

  /**
   * @param receipt the number that the rider reads in the app
   */
  public record Deposit(
      UUID accountId, UUID entryId, String receipt, String amount, String held, String owed) {}

  private record Saved(Deposit deposit, boolean fresh) {}

  private final RiderCashBook book;
  private final RiderCashEntryRepository entries;
  private final AccountRepository accounts;
  private final Approvals approvals;
  private final DocumentStore documents;
  private final UploadSwap uploads;
  private final StaffAudit audit;
  private final TransactionTemplate transactions;
  private final AppClock clock;

  public RiderCashService(
      RiderCashBook book,
      RiderCashEntryRepository entries,
      AccountRepository accounts,
      Approvals approvals,
      DocumentStore documents,
      UploadSwap uploads,
      StaffAudit audit,
      TransactionTemplate transactions,
      AppClock clock) {
    this.book = book;
    this.entries = entries;
    this.accounts = accounts;
    this.approvals = approvals;
    this.documents = documents;
    this.uploads = uploads;
    this.audit = audit;
    this.transactions = transactions;
    this.clock = clock;
  }

  /** CSH-1: cash that the rider handed in. */
  public Deposit deposit(UUID accountId, String key, Money money, FilePart photo) {
    return record(RiderCashEntry.DEPOSITED, accountId, key, money, photo);
  }

  /** CSH-11: money for an earlier shortage. The cash held stays as it is. */
  public Deposit repay(UUID accountId, String key, Money money, FilePart photo) {
    return record(RiderCashEntry.REPAID, accountId, key, money, photo);
  }

  private Deposit record(String kind, UUID accountId, String keyRaw, Money money, FilePart photo) {
    Principal actor = RiderHttp.staff(StaffRight.PAYOUTS_ACT);
    rider(accountId);
    String key = RiderHttp.get(() -> RiderRules.depositKey(keyRaw));
    String method = RiderHttp.get(() -> RiderRules.method(money.method()));
    String reference = "cash".equals(method) ? null : reference(money.reference());
    String type = photo == null ? null : type(photo);
    // Outside the transaction: a slow store must not hold a lock.
    String photoKey = photo == null ? null : documents.put(accountId, SLOT, photo.body(), type);
    HandIn how =
        new HandIn(
            method,
            reference,
            reference == null ? null : PayoutRules.key(reference),
            photoKey,
            type);
    boolean used = false;
    try {
      Saved saved =
          transactions.execute(state -> save(kind, accountId, key, money.amount(), how, actor));
      used = saved.fresh();
      return saved.deposit();
    } finally {
      if (!used && photoKey != null) {
        uploads.deletePrevious(List.of(photoKey));
      }
    }
  }

  private Saved save(
      String kind, UUID accountId, String key, String amountRaw, HandIn how, Principal actor) {
    book.lock(accountId);
    Sums before = book.sums(accountId);
    RiderCashEntry done = entries.findByAccountIdAndIdempotencyKey(accountId, key).orElse(null);
    if (done != null) {
      // The first answer was lost, so the same form came once more.
      if (!done.getKind().equals(kind)
          || !same(done, amountRaw)
          || !how.method().equals(done.getMethod())
          || !Objects.equals(how.referenceKey(), done.getReferenceKey())) {
        throw ApiException.conflict(USED);
      }
      return new Saved(answer(done, before), false);
    }
    boolean deposit = RiderCashEntry.DEPOSITED.equals(kind);
    BigDecimal amount =
        RiderCashBook.amount(
            amountRaw,
            deposit ? before.held() : before.owed(),
            deposit ? RiderRules.DEPOSIT_HIGH : RiderRules.REPAYMENT_HIGH);
    RiderCashEntry entry =
        deposit
            ? RiderCashEntry.deposited(
                accountId, amount, how, key, actor.accountId(), clock.instant())
            : RiderCashEntry.repaid(
                accountId, amount, how, key, actor.accountId(), clock.instant());
    audit.write(book.add(deposit ? "cash.deposit" : "cash.repaid", entry, before));
    return new Saved(answer(entry, book.sums(accountId)), true);
  }

  private static Deposit answer(RiderCashEntry entry, Sums now) {
    return new Deposit(
        entry.getAccountId(),
        entry.getId(),
        RiderTexts.receipt(entry.getId()),
        RiderCashBook.money(entry.size()),
        RiderCashBook.money(now.held()),
        RiderCashBook.money(now.owed()));
  }

  /**
   * CSH-2: takes back a part of an entry or all of it.
   *
   * @return the request to a second person when it is above the limit, else null
   */
  @Transactional
  public Receipt correct(
      UUID accountId, UUID entryId, String keyRaw, String amountRaw, String code, String note) {
    Principal actor = RiderHttp.staff(StaffRight.PAYOUTS_ACT);
    String key = RiderHttp.get(() -> RiderRules.depositKey(keyRaw));
    Reason reason = Reasons.require(ReasonCodes.MONEY_CORRECTION, code, note);
    rider(accountId);
    book.lock(accountId);
    RiderCashEntry done = entries.findByAccountIdAndIdempotencyKey(accountId, key).orElse(null);
    if (done != null) {
      if (!entryId.equals(done.getCorrectsId()) || !same(done, amountRaw)) {
        throw ApiException.conflict(USED);
      }
      return null;
    }
    RiderCashEntry wrong = book.entry(accountId, entryId);
    BigDecimal amount = RiderCashBook.amount(amountRaw, wrong.size(), tooHigh(wrong));
    book.check(wrong, amount);
    if (!approvals.alone(CORRECTED, accountId, amount, entries::corrected)) {
      Sums now = book.sums(accountId);
      return approvals.ask(
          new Ask(
              CashCorrectionApproval.TYPE,
              target(accountId),
              null,
              new CashCorrectionApproval.Values(
                  accountId,
                  entryId,
                  RiderCashBook.money(amount),
                  reason.code(),
                  reason.note(),
                  actor.accountId(),
                  RiderCashBook.money(now.held()),
                  RiderCashBook.money(now.owed())),
              words(reason)));
    }
    RiderCashEntry entry =
        RiderCashEntry.correction(
            wrong,
            amount,
            reason.code(),
            reason.note(),
            key,
            null,
            actor.accountId(),
            clock.instant());
    audit.write(book.add(CashCorrectionApproval.TYPE, entry, book.sums(accountId)));
    return null;
  }

  private static String tooHigh(RiderCashEntry wrong) {
    return "This entry is " + RiderCashBook.money(wrong.size()) + " rupees only.";
  }

  /** CSH-5: the rider cannot hand in this cash. Always with a second person. */
  @Transactional
  public Receipt shortage(UUID accountId, String amountRaw, String reasonRaw) {
    Principal actor = RiderHttp.staff(StaffRight.PAYOUTS_ACT);
    String reason = RiderHttp.viewReason(reasonRaw);
    rider(accountId);
    book.lock(accountId);
    Sums now = book.sums(accountId);
    BigDecimal amount = RiderCashBook.amount(amountRaw, now.held(), RiderRules.DEPOSIT_HIGH);
    return approvals.ask(
        new Ask(
            ShortageApproval.TYPE,
            target(accountId),
            null,
            new ShortageApproval.Values(
                accountId,
                RiderCashBook.money(amount),
                reason,
                actor.accountId(),
                RiderCashBook.money(now.held()),
                RiderCashBook.money(now.owed())),
            reason));
  }

  static Target target(UUID accountId) {
    return new Target("rider", accountId.toString());
  }

  static String words(Reason reason) {
    String label = ReasonCodes.label("cashout", reason.code());
    return reason.note() == null ? label : label + ". " + reason.note();
  }

  /** The same key with other values is another entry, and nobody would see that it is missing. */
  private static boolean same(RiderCashEntry done, String amountRaw) {
    BigDecimal most = new BigDecimal(Integer.MAX_VALUE);
    return RiderCashBook.amount(amountRaw, most, USED).compareTo(done.size()) == 0;
  }

  private void rider(UUID accountId) {
    rider(accounts, accountId);
  }

  static Account rider(AccountRepository accounts, UUID accountId) {
    return accounts
        .findById(accountId)
        .filter(account -> "rider".equals(account.getAccountType()))
        .orElseThrow(() -> ApiException.notFound("Rider was not found"));
  }

  static String reference(String raw) {
    return OrderHttp.get(() -> PayoutRules.reference(raw));
  }

  private static String type(FilePart photo) {
    try {
      return PrescriptionRules.type(photo.body());
    } catch (Invalid invalid) {
      throw ApiException.badRequest("The photo must be an image or a PDF of at most 6 MB.");
    }
  }
}
