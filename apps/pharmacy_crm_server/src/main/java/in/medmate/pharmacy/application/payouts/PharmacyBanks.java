package in.medmate.pharmacy.application.payouts;

import in.medmate.pharmacy.application.approvals.Approvals;
import in.medmate.pharmacy.application.approvals.Approvals.Ask;
import in.medmate.pharmacy.application.approvals.Approvals.Receipt;
import in.medmate.pharmacy.application.audit.StaffAudit;
import in.medmate.pharmacy.application.identity.OutletService.FilePart;
import in.medmate.pharmacy.application.identity.UploadSwap;
import in.medmate.pharmacy.application.identity.ports.DocumentStore;
import in.medmate.pharmacy.application.privacy.HealthAccessLog;
import in.medmate.pharmacy.domain.approvals.ApprovalRequest.Target;
import in.medmate.pharmacy.domain.audit.AuditEntry;
import in.medmate.pharmacy.domain.identity.Pharmacy;
import in.medmate.pharmacy.domain.identity.StaffRight;
import in.medmate.pharmacy.domain.orders.PharmacyBankChange;
import in.medmate.pharmacy.domain.prescriptions.Invalid;
import in.medmate.pharmacy.domain.prescriptions.PrescriptionRules;
import in.medmate.pharmacy.domain.privacy.HealthAccess;
import in.medmate.pharmacy.domain.riders.RiderBank;
import in.medmate.pharmacy.domain.riders.RiderOnboarding;
import in.medmate.pharmacy.domain.riders.RiderRules;
import in.medmate.pharmacy.persistence.identity.AccountRepository;
import in.medmate.pharmacy.persistence.identity.PharmacyRepository;
import in.medmate.pharmacy.persistence.orders.PharmacyBankChangeRepository;
import in.medmate.pharmacy.shared.clock.AppClock;
import in.medmate.pharmacy.shared.exception.ApiException;
import in.medmate.pharmacy.shared.security.Principal;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Where a pharmacy gets its money (PAY-1). New details wait until somebody has called the number
 * that was on file before, and until a second person has agreed.
 */
@Service
public class PharmacyBanks {

  private static final String SLOT = "bank-proof";

  /** What finance typed. The number is an account number, or a UPI id. */
  public record Details(String kind, String holder, String number, String ifsc) {}

  public record FullNumber(String value) {}

  public record Proof(byte[] body, String contentType) {}

  private final PaymentLedger ledger;
  private final PharmacyPayments work;
  private final PharmacyBankChangeRepository changes;
  private final PharmacyRepository pharmacies;
  private final AccountRepository accounts;
  private final PharmacyBankNews news;
  private final Approvals approvals;
  private final DocumentStore documents;
  private final UploadSwap uploads;
  private final HealthAccessLog access;
  private final StaffAudit audit;
  private final TransactionTemplate transactions;
  private final AppClock clock;

  public PharmacyBanks(
      PaymentLedger ledger,
      PharmacyPayments work,
      PharmacyBankChangeRepository changes,
      PharmacyRepository pharmacies,
      AccountRepository accounts,
      PharmacyBankNews news,
      Approvals approvals,
      DocumentStore documents,
      UploadSwap uploads,
      HealthAccessLog access,
      StaffAudit audit,
      TransactionTemplate transactions,
      AppClock clock) {
    this.ledger = ledger;
    this.work = work;
    this.changes = changes;
    this.pharmacies = pharmacies;
    this.accounts = accounts;
    this.news = news;
    this.approvals = approvals;
    this.documents = documents;
    this.uploads = uploads;
    this.access = access;
    this.audit = audit;
    this.transactions = transactions;
    this.clock = clock;
  }

  /** PAY-1. A payment that is prepared for the old details is withdrawn (12, failure cases). */
  public void record(UUID pharmacyId, Details details, FilePart upload) {
    Principal actor = PayoutAccess.staff(StaffRight.PAYOUTS_ACT);
    RiderBank fresh = check(details);
    byte[] proof = upload == null ? null : upload.body();
    String type = type(proof);
    pharmacy(pharmacyId);
    // Outside the transaction: a slow store must not hold a lock.
    String key = documents.put(pharmacyId, SLOT, proof, type);
    try {
      transactions.executeWithoutResult(state -> save(pharmacyId, fresh, key, type, actor));
    } catch (RuntimeException exception) {
      uploads.deletePrevious(List.of(key));
      throw exception;
    }
  }

  private void save(UUID pharmacyId, RiderBank fresh, String key, String type, Principal actor) {
    Pharmacy pharmacy = ledger.lock(pharmacyId);
    RiderBank old = inUse(pharmacyId).map(PharmacyBankChange::fresh).orElse(null);
    if (fresh.equals(old)) {
      throw ApiException.conflict("These bank details are in use already.");
    }
    PharmacyBankChange earlier =
        changes.findByPharmacyIdAndState(pharmacyId, PharmacyBankChange.WAITING).orElse(null);
    String phone;
    if (earlier == null) {
      phone = accounts.findById(pharmacy.getOwnerAccountId()).orElseThrow().getPhone();
    } else {
      // Somebody could change the phone first and the details again after that.
      phone = earlier.getPhone();
      end(earlier, PharmacyBankChange.REPLACED, null, "Other bank details were recorded.");
      changes.flush();
    }
    PharmacyBankChange change =
        changes.saveAndFlush(
            new PharmacyBankChange(
                pharmacyId, fresh, old, phone, key, type, actor.accountId(), clock.instant()));
    work.stopAll(pharmacyId, actor, "New bank details were recorded");
    audit.write(entry("payout.bank_set", change, null));
    news.tell(pharmacy, change);
  }

  /** APR-6: finance called the shop. A second person must agree before the details are used. */
  @Transactional
  public Receipt confirm(UUID pharmacyId, UUID id, String reasonRaw) {
    Principal actor = PayoutAccess.staff(StaffRight.PAYOUTS_ACT);
    String reason = PayoutAccess.reason(reasonRaw);
    ledger.lock(pharmacyId);
    PharmacyBankChange change = waiting(pharmacyId, id);
    Receipt receipt =
        approvals.ask(
            new Ask(
                BankApproval.TYPE,
                target(change),
                null,
                new BankApproval.Values(id, pharmacyId, reason, actor.accountId()),
                reason));
    change.ask(receipt.id());
    return receipt;
  }

  /** APR-7: the old details stay in use. */
  @Transactional
  public void refuse(UUID pharmacyId, UUID id, String reasonRaw) {
    Principal actor = PayoutAccess.staff(StaffRight.PAYOUTS_ACT);
    String reason = PayoutAccess.reason(reasonRaw);
    Pharmacy pharmacy = ledger.lock(pharmacyId);
    PharmacyBankChange change = waiting(pharmacyId, id);
    end(change, PharmacyBankChange.REFUSED, actor.accountId(), "The bank details were refused.");
    audit.write(entry("bank.refuse", change, PharmacyBankChange.WAITING).reason(reason));
    news.tell(pharmacy, change);
  }

  private void end(PharmacyBankChange change, String state, UUID by, String note) {
    change.close(state, by, clock.instant());
    approvals.drop(BankApproval.TYPE, target(change), note);
  }

  /** One full number. Every other answer holds the last characters only. */
  @Transactional
  public FullNumber number(UUID pharmacyId, UUID id, String reasonRaw) {
    guard(HealthAccess.PHARMACY_NUMBER, pharmacyId, "accountNumber");
    String reason = PayoutAccess.reason(reasonRaw);
    RiderBank bank = change(pharmacyId, id).fresh();
    access.viewed(
        HealthAccess.PHARMACY_NUMBER,
        pharmacy(pharmacyId).getOwnerAccountId(),
        pharmacyId.toString(),
        RiderBank.BANK.equals(bank.kind()) ? "accountNumber" : "upiId",
        reason);
    return new FullNumber(bank.number());
  }

  public Proof proof(UUID pharmacyId, UUID id) {
    guard(HealthAccess.PHARMACY_DOCUMENT, pharmacyId, SLOT);
    PharmacyBankChange change = change(pharmacyId, id);
    byte[] body =
        documents
            .get(change.getProofKey())
            .orElseThrow(() -> ApiException.notFound("Document was not found"));
    access.viewed(
        HealthAccess.PHARMACY_DOCUMENT,
        pharmacy(pharmacyId).getOwnerAccountId(),
        pharmacyId.toString(),
        SLOT,
        null);
    return new Proof(body, change.getProofType());
  }

  private void guard(String kind, UUID pharmacyId, String detail) {
    access.guard(
        kind,
        null,
        pharmacyId.toString(),
        detail,
        () -> PayoutAccess.staff(StaffRight.PAYOUTS_READ));
  }

  private Optional<PharmacyBankChange> inUse(UUID pharmacyId) {
    return changes.findFirstByPharmacyIdAndStateOrderByDecidedAtDesc(
        pharmacyId, PharmacyBankChange.CONFIRMED);
  }

  private PharmacyBankChange change(UUID pharmacyId, UUID id) {
    return changes
        .findByIdAndPharmacyId(id, pharmacyId)
        .orElseThrow(() -> ApiException.notFound("Bank details were not found"));
  }

  private PharmacyBankChange waiting(UUID pharmacyId, UUID id) {
    PharmacyBankChange change = change(pharmacyId, id);
    if (!PharmacyBankChange.WAITING.equals(change.getState())) {
      throw ApiException.conflict("These bank details are not on hold any more. Reload the page.");
    }
    return change;
  }

  private Pharmacy pharmacy(UUID id) {
    return pharmacies
        .findById(id)
        .orElseThrow(() -> ApiException.notFound("Pharmacy was not found"));
  }

  static Target target(PharmacyBankChange change) {
    return new Target("pharmacy_bank", change.getId().toString());
  }

  /** The log keeps the last characters of the numbers only. */
  static AuditEntry entry(String action, PharmacyBankChange change, String before) {
    return AuditEntry.of(action, "pharmacy", change.getPharmacyId())
        .change("bankChange", before, change.getState())
        .change(fields(change.old()), fields(change.fresh()));
  }

  private static Map<String, Object> fields(RiderBank bank) {
    Map<String, Object> fields = new LinkedHashMap<>();
    fields.put("accountNumber", bank == null ? null : bank.accountNumber());
    fields.put("upiId", bank == null ? null : bank.upiId());
    return fields;
  }

  private static RiderBank check(Details details) {
    try {
      return RiderOnboarding.bank(
          details.kind(), details.holder(), details.number(), details.ifsc());
    } catch (RiderRules.Invalid invalid) {
      throw ApiException.badRequest(invalid.getMessage());
    }
  }

  private static String type(byte[] proof) {
    try {
      return PrescriptionRules.type(proof);
    } catch (Invalid invalid) {
      throw ApiException.badRequest(
          "Add the proof, such as a cancelled cheque: a PDF or an image of at most 6 MB.");
    }
  }
}
