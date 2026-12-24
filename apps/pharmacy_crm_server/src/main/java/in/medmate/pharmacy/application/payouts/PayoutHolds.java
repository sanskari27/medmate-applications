package in.medmate.pharmacy.application.payouts;

import in.medmate.pharmacy.application.approvals.Approvals;
import in.medmate.pharmacy.application.approvals.Approvals.Ask;
import in.medmate.pharmacy.application.approvals.Approvals.Receipt;
import in.medmate.pharmacy.application.approvals.Reasons;
import in.medmate.pharmacy.application.audit.StaffAudit;
import in.medmate.pharmacy.domain.approvals.ApprovalRequest.Target;
import in.medmate.pharmacy.domain.approvals.ReasonCodes;
import in.medmate.pharmacy.domain.approvals.ReasonCodes.Reason;
import in.medmate.pharmacy.domain.audit.AuditEntry;
import in.medmate.pharmacy.domain.identity.StaffRight;
import in.medmate.pharmacy.domain.orders.PayoutHold;
import in.medmate.pharmacy.domain.orders.PharmacyPayout;
import in.medmate.pharmacy.persistence.identity.PharmacyRepository;
import in.medmate.pharmacy.persistence.orders.PayoutHoldRepository;
import in.medmate.pharmacy.persistence.orders.PharmacyPaymentRepository;
import in.medmate.pharmacy.persistence.orders.PharmacyPayoutRepository;
import in.medmate.pharmacy.shared.clock.AppClock;
import in.medmate.pharmacy.shared.exception.ApiException;
import in.medmate.pharmacy.shared.security.Principal;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/** Keeps an order or a whole shop out of new payments (PAY-6, PAY-7). */
@Service
public class PayoutHolds {

  private final PaymentLedger ledger;
  private final PharmacyPayments work;
  private final PayoutHoldRepository holds;
  private final PharmacyPayoutRepository payouts;
  private final PharmacyPaymentRepository payments;
  private final PharmacyRepository pharmacies;
  private final Approvals approvals;
  private final StaffAudit audit;
  private final AppClock clock;

  public PayoutHolds(
      PaymentLedger ledger,
      PharmacyPayments work,
      PayoutHoldRepository holds,
      PharmacyPayoutRepository payouts,
      PharmacyPaymentRepository payments,
      PharmacyRepository pharmacies,
      Approvals approvals,
      StaffAudit audit,
      AppClock clock) {
    this.ledger = ledger;
    this.work = work;
    this.holds = holds;
    this.payouts = payouts;
    this.payments = payments;
    this.pharmacies = pharmacies;
    this.approvals = approvals;
    this.audit = audit;
    this.clock = clock;
  }

  /**
   * @param payoutId one order, or null for the whole shop
   */
  @Transactional
  public void hold(UUID pharmacyId, UUID payoutId, String code, String note) {
    Principal actor = PayoutAccess.staff(StaffRight.PAYOUTS_ACT);
    Reason reason = Reasons.require(ReasonCodes.PAYOUT_HOLD, code, note);
    boolean strict =
        StaffRight.PHARMACY_LOCK_ACT.allows(actor)
            || StaffRight.PHARMACY_LOCK_PREPARE.allows(actor);
    ledger.lock(pharmacyId);
    PayoutHold earlier = holds.open(pharmacyId, payoutId, PayoutHold.STAFF).orElse(null);
    if (earlier != null && (earlier.isStrict() || !strict)) {
      throw ApiException.conflict("This is on hold already.");
    }
    if (payoutId == null) {
      work.stopAll(pharmacyId, actor, "The pharmacy was put on hold");
    } else {
      stop(pharmacyId, payoutId, actor);
    }
    if (earlier != null) {
      // One person could end the earlier one. Both stay in the history.
      end(earlier, actor, "A hold that needs a second person replaced it.");
      holds.flush();
    }
    save(
        new PayoutHold(
            pharmacyId,
            payoutId,
            PayoutHold.STAFF,
            reason.code(),
            reason.note(),
            strict,
            actor.accountId(),
            clock.instant()));
  }

  private void stop(UUID pharmacyId, UUID payoutId, Principal actor) {
    PharmacyPayout payout =
        payouts
            .findByIdAndPharmacyId(payoutId, pharmacyId)
            .orElseThrow(() -> ApiException.notFound("Order was not found"));
    if (payout.getPaymentId() != null
        && !payments.findById(payout.getPaymentId()).orElseThrow().stoppable()) {
      throw ApiException.conflict(
          "The payment with this order was sent already. Add a correction instead.");
    }
    payments
        .stoppable(payoutId)
        .forEach(payment -> work.stop(payment, actor, "An order in it was put on hold"));
  }

  private void end(PayoutHold hold, Principal actor, String reason) {
    hold.release(actor.accountId(), reason, null, clock.instant());
    audit.write(entry("payout.release", hold, false).reason(reason));
  }

  /** Call it first in the transaction that locks a pharmacy, before any other lock. */
  @Transactional(propagation = Propagation.MANDATORY)
  public void lock(UUID pharmacyId) {
    ledger.lock(pharmacyId);
  }

  /** The pharmacy was locked, so nothing is paid (12 rule 10). Unlocking it does not end this. */
  @Transactional(propagation = Propagation.MANDATORY)
  public void locked(UUID pharmacyId, Principal actor) {
    work.stopAll(pharmacyId, actor, "The pharmacy was locked");
    if (holds.open(pharmacyId, null, PayoutHold.LOCK).isEmpty()) {
      save(
          new PayoutHold(
              pharmacyId,
              null,
              PayoutHold.LOCK,
              null,
              null,
              true,
              actor.accountId(),
              clock.instant()));
    }
  }

  private void save(PayoutHold hold) {
    holds.saveAndFlush(hold);
    audit.write(entry("payout.hold", hold, true).reason(hold.getReasonCode(), hold.getNote()));
  }

  static AuditEntry entry(String action, PayoutHold hold, boolean on) {
    return (hold.getPayoutId() == null
            ? AuditEntry.of(action, "pharmacy", hold.getPharmacyId())
            : AuditEntry.of(action, "payout", hold.getPayoutId()))
        .change("onHold", !on, on);
  }

  /**
   * PAY-7.
   *
   * @return the request to a second person when compliance or an admin set the hold, else null
   */
  @Transactional
  public Receipt release(UUID id, String reasonRaw) {
    Principal actor = PayoutAccess.staff(StaffRight.PAYOUTS_ACT);
    String reason = PayoutAccess.reason(reasonRaw);
    PayoutHold hold =
        holds.findById(id).orElseThrow(() -> ApiException.notFound("Hold was not found"));
    ledger.lock(hold.getPharmacyId());
    if (!holds.stillOpen(id)) {
      throw ApiException.conflict(
          "This hold was released already, or a stricter one replaced it. Reload the page.");
    }
    if (PayoutHold.LOCK.equals(hold.getSource()) && pharmacies.blocked(hold.getPharmacyId())) {
      throw ApiException.conflict("This pharmacy is locked. Unlock it first.");
    }
    if (hold.isStrict()) {
      return approvals.ask(
          new Ask(
              ReleaseApproval.TYPE,
              new Target("payout_hold", id.toString()),
              null,
              new ReleaseApproval.Values(id, reason, actor.accountId()),
              reason));
    }
    end(hold, actor, reason);
    return null;
  }
}
