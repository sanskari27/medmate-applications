package in.medmate.pharmacy.application.payouts;

import in.medmate.pharmacy.application.approvals.ApprovalAction;
import in.medmate.pharmacy.domain.audit.AuditEntry;
import in.medmate.pharmacy.domain.identity.Pharmacy;
import in.medmate.pharmacy.domain.orders.PharmacyBankChange;
import in.medmate.pharmacy.domain.orders.PharmacyPayment;
import in.medmate.pharmacy.domain.riders.RiderBank;
import in.medmate.pharmacy.persistence.identity.PharmacyRepository;
import in.medmate.pharmacy.persistence.orders.PharmacyBankChangeRepository;
import in.medmate.pharmacy.persistence.orders.PharmacyPaymentRepository;
import in.medmate.pharmacy.shared.clock.AppClock;
import in.medmate.pharmacy.shared.exception.ApiException;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.springframework.data.domain.Limit;
import org.springframework.stereotype.Component;

/**
 * The steps of a payment that an approval can run too. The row of the pharmacy is the lock for all
 * money of that shop: take it with {@link #lock} or {@link #payment} before you read anything that
 * decides about money.
 */
@Component
class PaymentLedger {

  private static final Duration RECENT = Duration.ofDays(7);

  private final PharmacyRepository pharmacies;
  private final PharmacyPaymentRepository payments;
  private final PharmacyBankChangeRepository banks;
  private final AppClock clock;

  PaymentLedger(
      PharmacyRepository pharmacies,
      PharmacyPaymentRepository payments,
      PharmacyBankChangeRepository banks,
      AppClock clock) {
    this.pharmacies = pharmacies;
    this.payments = payments;
    this.banks = banks;
    this.clock = clock;
  }

  /**
   * Waits for everybody else who works on the money of this shop. Read nothing before it that you
   * use after it: Hibernate would go on with the old copy.
   */
  Pharmacy lock(UUID pharmacyId) {
    return pharmacies
        .lockById(pharmacyId)
        .orElseThrow(() -> ApiException.notFound("Pharmacy was not found"));
  }

  /** Locks the shop first and reads the payment after that, so nobody can change it any more. */
  PharmacyPayment payment(UUID id) {
    lock(payments.shopOf(id).orElseThrow(() -> ApiException.notFound("Payment was not found")));
    return payments.findById(id).orElseThrow();
  }

  /** PAY-5: the entries are due again. The payment and its list of entries stay as they are. */
  AuditEntry fail(PharmacyPayment payment, UUID by, String code, String note, UUID approvalId) {
    AuditEntry entry =
        AuditEntry.of("payout.failed", "payment", payment.getId())
            .change("status", payment.getStatus(), PharmacyPayment.FAILED)
            .reason(code, note);
    payment.fail(by, code, note, approvalId, clock.instant());
    payments.move(payment.getId(), null);
    return entry;
  }

  /** The account that the payment goes to. Null for a payment from before V57. */
  RiderBank bank(PharmacyPayment payment) {
    return payment.getBankChangeId() == null
        ? null
        : banks.findById(payment.getBankChangeId()).orElseThrow().fresh();
  }

  /** What a person should know before the money leaves. */
  List<ApprovalAction.Warning> warnings(PharmacyPayment payment) {
    List<ApprovalAction.Warning> warnings = new ArrayList<>();
    if (payment.isImported()) {
      warnings.add(
          new ApprovalAction.Warning(
              "This payment is from before the bank details were stored. Its account is not known"
                  + " here.",
              null));
    }
    for (PharmacyBankChange change :
        banks.findByPharmacyIdOrderByChangedAtDesc(payment.getPharmacyId())) {
      if (change.getChangedAt().isAfter(clock.instant().minus(RECENT))) {
        warnings.add(
            new ApprovalAction.Warning(
                "New bank details were recorded for this pharmacy.", change.getChangedAt()));
      }
    }
    warnings.addAll(
        ApprovalAction.Warning.unusual(
            payment.getTotal(),
            payments.largest(payment.getPharmacyId(), Limit.of(1)).stream()
                .findFirst()
                .orElse(null)));
    return warnings;
  }
}
