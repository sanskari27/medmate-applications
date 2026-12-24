package in.medmate.pharmacy.application.payouts;

import in.medmate.pharmacy.application.approvals.Approvals;
import in.medmate.pharmacy.application.approvals.Approvals.Ask;
import in.medmate.pharmacy.application.approvals.Approvals.Receipt;
import in.medmate.pharmacy.application.approvals.Reasons;
import in.medmate.pharmacy.application.audit.StaffAudit;
import in.medmate.pharmacy.application.orders.OrderHttp;
import in.medmate.pharmacy.domain.approvals.ApprovalRequest.Receiver;
import in.medmate.pharmacy.domain.approvals.ApprovalRequest.Target;
import in.medmate.pharmacy.domain.approvals.ApprovalRules;
import in.medmate.pharmacy.domain.approvals.ReasonCodes;
import in.medmate.pharmacy.domain.approvals.ReasonCodes.Reason;
import in.medmate.pharmacy.domain.approvals.UsedReference;
import in.medmate.pharmacy.domain.audit.AuditEntry;
import in.medmate.pharmacy.domain.identity.Account;
import in.medmate.pharmacy.domain.identity.Pharmacy;
import in.medmate.pharmacy.domain.identity.StaffRight;
import in.medmate.pharmacy.domain.orders.OrderRules;
import in.medmate.pharmacy.domain.orders.PayoutRules;
import in.medmate.pharmacy.domain.orders.PharmacyBankChange;
import in.medmate.pharmacy.domain.orders.PharmacyPayment;
import in.medmate.pharmacy.persistence.approvals.UsedReferenceRepository;
import in.medmate.pharmacy.persistence.identity.AccountRepository;
import in.medmate.pharmacy.persistence.identity.PharmacyRepository;
import in.medmate.pharmacy.persistence.orders.PayoutEntryRepository;
import in.medmate.pharmacy.persistence.orders.PayoutHoldRepository;
import in.medmate.pharmacy.persistence.orders.PharmacyBankChangeRepository;
import in.medmate.pharmacy.persistence.orders.PharmacyPaymentRepository;
import in.medmate.pharmacy.shared.clock.AppClock;
import in.medmate.pharmacy.shared.exception.ApiException;
import in.medmate.pharmacy.shared.security.CurrentPrincipal;
import in.medmate.pharmacy.shared.security.Principal;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

/** Prepares one payment for each shop and takes it to its end, step by step (PAY-2 to PAY-5). */
@Service
public class PharmacyPayments {

  private static final Logger log = LoggerFactory.getLogger(PharmacyPayments.class);
  private static final DateTimeFormatter WHEN =
      DateTimeFormatter.ofPattern("d MMMM yyyy, HH:mm", Locale.ENGLISH);
  private static final DateTimeFormatter DAY =
      DateTimeFormatter.ofPattern("d MMMM yyyy", Locale.ENGLISH);

  /**
   * What became of one shop.
   *
   * @param problem why there is no payment, null when there is one
   * @param approval the request to the second person, null when one person can send it
   */
  public record Prepared(
      UUID pharmacyId,
      String pharmacy,
      UUID paymentId,
      String total,
      String problem,
      Receipt approval) {}

  private final PaymentLedger ledger;
  private final PharmacyPaymentRepository payments;
  private final PharmacyBankChangeRepository banks;
  private final PayoutEntryRepository entries;
  private final PayoutHoldRepository holds;
  private final PharmacyRepository pharmacies;
  private final AccountRepository accounts;
  private final UsedReferenceRepository references;
  private final Approvals approvals;
  private final StaffAudit audit;
  private final TransactionTemplate transactions;
  private final AppClock clock;

  public PharmacyPayments(
      PaymentLedger ledger,
      PharmacyPaymentRepository payments,
      PharmacyBankChangeRepository banks,
      PayoutEntryRepository entries,
      PayoutHoldRepository holds,
      PharmacyRepository pharmacies,
      AccountRepository accounts,
      UsedReferenceRepository references,
      Approvals approvals,
      StaffAudit audit,
      TransactionTemplate transactions,
      AppClock clock) {
    this.ledger = ledger;
    this.payments = payments;
    this.banks = banks;
    this.entries = entries;
    this.holds = holds;
    this.pharmacies = pharmacies;
    this.accounts = accounts;
    this.references = references;
    this.approvals = approvals;
    this.audit = audit;
    this.transactions = transactions;
    this.clock = clock;
  }

  /**
   * PAY-2: one payment for each shop, each in its own transaction. So a problem with one shop does
   * not stop the others, and the answer says what became of each.
   *
   * @param amounts what the person saw for each shop. Another total is refused. A shop that is not
   *     in it is prepared with any total
   */
  public List<Prepared> prepare(Collection<UUID> pharmacyIds, Map<UUID, String> amounts) {
    Principal actor = PayoutAccess.staff(StaffRight.PAYOUTS_ACT);
    List<Prepared> done = new ArrayList<>();
    for (UUID id : OrderHttp.get(() -> PayoutRules.shops(pharmacyIds))) {
      try {
        done.add(transactions.execute(state -> prepare(id, amounts.get(id), actor)));
      } catch (ApiException refused) {
        done.add(refused(id, refused.getMessage()));
      } catch (RuntimeException broken) {
        log.error("Payment was not prepared pharmacy_id={}", id, broken);
        done.add(refused(id, "The payment could not be prepared. Try again."));
      }
    }
    return done;
  }

  private Prepared refused(UUID id, String problem) {
    String name = pharmacies.findById(id).map(Pharmacy::getName).orElse(null);
    return new Prepared(id, name, null, null, problem, null);
  }

  private Prepared prepare(UUID pharmacyId, String seen, Principal actor) {
    Pharmacy pharmacy = ledger.lock(pharmacyId);
    PharmacyBankChange bank = confirmedBank(pharmacyId);
    if (!holds.shopsOnHold(List.of(pharmacyId)).isEmpty()) {
      throw ApiException.conflict("This pharmacy is on hold.");
    }
    Instant now = clock.instant();
    Instant before = now.minus(PayoutRules.WAITS);
    BigDecimal total = entries.payable(pharmacyId, before);
    if (total == null || total.signum() == 0) {
      throw ApiException.conflict("Nothing is due now.");
    }
    if (total.signum() < 0) {
      throw ApiException.conflict(
          "This pharmacy owes MedMate "
              + ApprovalRules.rupees(total.negate())
              + ". New orders must cover it before anything is paid.");
    }
    if (seen != null && OrderHttp.get(() -> PayoutRules.amount(seen)).compareTo(total) != 0) {
      throw ApiException.conflict(
          "The amount is "
              + ApprovalRules.rupees(total)
              + " now and not "
              + ApprovalRules.rupees(PayoutRules.amount(seen))
              + ". Look at it and prepare it again.");
    }
    // Before the payment exists, because its own amount would count twice.
    boolean alone = approvals.alone(PayoutAccess.RECEIVER, pharmacyId, total, payments::committed);
    PharmacyPayment payment =
        payments.saveAndFlush(
            new PharmacyPayment(pharmacyId, total, bank.getId(), !alone, actor.accountId(), now));
    payments.fill(payment.getId(), pharmacyId, before);
    payments.move(payment.getId(), payment.getId());
    audit.write(
        AuditEntry.of("payout.prepare", "payment", payment.getId())
            .change("status", null, payment.getStatus())
            .change("amount", null, total)
            .change("pharmacyId", null, pharmacyId.toString()));
    Receipt receipt =
        alone ? null : ask(payment, "Payment to " + pharmacy.getName() + " for delivered orders");
    return new Prepared(
        pharmacyId, pharmacy.getName(), payment.getId(), OrderRules.text(total), null, receipt);
  }

  private PharmacyBankChange confirmedBank(UUID pharmacyId) {
    if (banks.findByPharmacyIdAndState(pharmacyId, PharmacyBankChange.WAITING).isPresent()) {
      throw ApiException.conflict("New bank details wait for confirmation.");
    }
    return banks
        .findFirstByPharmacyIdAndStateOrderByDecidedAtDesc(pharmacyId, PharmacyBankChange.CONFIRMED)
        .orElseThrow(() -> ApiException.conflict("Bank details missing."));
  }

  /** Asks once more, after a request was rejected or was too old. */
  @Transactional
  public Receipt askAgain(UUID id, String reasonRaw) {
    PayoutAccess.staff(StaffRight.PAYOUTS_ACT);
    PharmacyPayment payment = ledger.payment(id);
    if (!PharmacyPayment.PREPARED.equals(payment.getStatus())) {
      throw closed(payment);
    }
    if (!payment.isSecondPerson()) {
      throw ApiException.conflict("One person can send this payment. It needs no approval.");
    }
    return ask(payment, reasonRaw);
  }

  private Receipt ask(PharmacyPayment payment, String reason) {
    Receipt receipt =
        approvals.ask(
            new Ask(
                PaymentApproval.TYPE,
                target(payment),
                new Receiver(PayoutAccess.RECEIVER, payment.getPharmacyId(), payment.getTotal()),
                new PaymentApproval.Values(payment.getId()),
                reason));
    payment.ask(receipt.id());
    return receipt;
  }

  static Target target(PharmacyPayment payment) {
    return new Target("payment", payment.getId().toString());
  }

  /** The entries are due again. Allowed as long as the money cannot have left. */
  @Transactional
  public void withdraw(UUID id, String reasonRaw) {
    Principal actor = PayoutAccess.staff(StaffRight.PAYOUTS_ACT);
    String reason = PayoutAccess.reason(reasonRaw);
    PharmacyPayment payment = ledger.payment(id);
    if (!payment.stoppable()) {
      throw closed(payment);
    }
    stop(payment, actor, reason);
  }

  /** For another change that must not meet a payment on its way. The shop is locked already. */
  void stop(PharmacyPayment payment, Principal actor, String reason) {
    audit.write(
        AuditEntry.of("payout.withdraw", "payment", payment.getId())
            .change("status", payment.getStatus(), PharmacyPayment.WITHDRAWN)
            .reason(reason));
    payment.withdraw(actor.accountId(), reason, clock.instant());
    payments.move(payment.getId(), null);
    approvals.drop(PaymentApproval.TYPE, target(payment), "The payment was withdrawn: " + reason);
  }

  void stopAll(UUID pharmacyId, Principal actor, String reason) {
    payments.live(pharmacyId).stream()
        .filter(PharmacyPayment::stoppable)
        .forEach(payment -> stop(payment, actor, reason));
  }

  /** PAY-12: before the transfer is made. From here on its entries can be in no other payment. */
  @Transactional
  public void send(UUID id) {
    Principal actor = PayoutAccess.staff(StaffRight.PAYOUTS_ACT);
    PharmacyPayment payment = ledger.payment(id);
    if (!payment.stoppable()) {
      throw closed(payment);
    }
    if (PharmacyPayment.PREPARED.equals(payment.getStatus()) && payment.isSecondPerson()) {
      throw ApiException.conflict(
          "A second person must approve this payment first. Do not make the transfer yet.");
    }
    audit.write(
        AuditEntry.of("payout.sent", "payment", id)
            .change("status", payment.getStatus(), PharmacyPayment.SENT)
            .approval(payment.getApprovalId()));
    payment.send(actor.accountId(), clock.instant());
  }

  /**
   * PAY-4. The same entry once more changes nothing and is no mistake: the first answer may have
   * been lost.
   */
  @Transactional
  public void pay(UUID id, String amountRaw, String referenceRaw, String paidOnRaw) {
    Principal actor = PayoutAccess.staff(StaffRight.PAYOUTS_ACT);
    BigDecimal amount = OrderHttp.get(() -> PayoutRules.amount(amountRaw));
    String reference = OrderHttp.get(() -> PayoutRules.reference(referenceRaw));
    LocalDate paidOn = OrderHttp.get(() -> PayoutRules.day(paidOnRaw, clock.today()));
    PharmacyPayment payment = ledger.payment(id);
    if (amount.compareTo(payment.getTotal()) != 0) {
      throw ApiException.badRequest(
          "This payment is "
              + ApprovalRules.rupees(payment.getTotal())
              + ", and you typed "
              + ApprovalRules.rupees(amount)
              + ". Find out why before you go on.");
    }
    if (PharmacyPayment.PAID.equals(payment.getStatus())
        && PayoutRules.key(reference).equals(PayoutRules.key(payment.getReference()))
        && paidOn.equals(payment.getPaidOn())) {
      return;
    }
    if (payment.stoppable()) {
      throw ApiException.conflict("Mark this payment as sent first.");
    }
    if (!PharmacyPayment.SENT.equals(payment.getStatus())) {
      throw closed(payment);
    }
    LocalDate first = clock.date(payment.getPreparedAt());
    if (paidOn.isBefore(first) || paidOn.isAfter(clock.today())) {
      throw ApiException.badRequest(
          "The day of the transfer must be between " + DAY.format(first) + " and today.");
    }
    if (references.use(PayoutRules.key(reference), UsedReference.PHARMACY_PAYMENT, id) == 0) {
      throw ApiException.conflict(
          "This reference was used before, for a payment, a cash-out or a deposit of a rider. Each"
              + " payment needs a transfer of its own.");
    }
    audit.write(
        AuditEntry.of("payout.paid", "payment", id)
            .change("status", payment.getStatus(), PharmacyPayment.PAID)
            .change("reference", null, reference)
            .change("amount", null, amount)
            .approval(payment.getApprovalId()));
    payment.pay(actor.accountId(), reference, paidOn, clock.instant());
    approvals.drop(FailedApproval.TYPE, target(payment), "The payment was marked as paid.");
  }

  /**
   * PAY-5.
   *
   * @return the request to a second person when {@link PharmacyPayment#failing} gives a reason,
   *     else null
   */
  @Transactional
  public Receipt fail(UUID id, String code, String note) {
    Principal actor = PayoutAccess.staff(StaffRight.PAYOUTS_ACT);
    Reason reason = Reasons.require(ReasonCodes.MONEY_CORRECTION, code, note);
    PharmacyPayment payment = ledger.payment(id);
    if (PharmacyPayment.SENT.equals(payment.getStatus()) && payment.failing() == null) {
      audit.write(ledger.fail(payment, actor.accountId(), reason.code(), reason.note(), null));
      return null;
    }
    if (!PharmacyPayment.SENT.equals(payment.getStatus())
        && !PharmacyPayment.PAID.equals(payment.getStatus())) {
      throw closed(payment);
    }
    return approvals.ask(
        new Ask(
            FailedApproval.TYPE,
            target(payment),
            null,
            new FailedApproval.Values(id, reason.code(), reason.note(), actor.accountId()),
            PayoutAccess.words(reason)));
  }

  private record Last(String did, Instant at, UUID by) {}

  /** Who was first, so that the second person does not make the transfer again (04 AC-7). */
  private ApiException closed(PharmacyPayment payment) {
    Last last =
        switch (payment.getStatus()) {
          case PharmacyPayment.SENT ->
              new Last("marked this payment as sent", payment.getSentAt(), payment.getSentBy());
          case PharmacyPayment.PAID ->
              new Last("marked this payment as paid", payment.getPaidAt(), payment.getPaidBy());
          case PharmacyPayment.WITHDRAWN ->
              new Last("withdrew this payment", payment.getWithdrawnAt(), payment.getWithdrawnBy());
          case PharmacyPayment.FAILED ->
              new Last(
                  "marked this payment as failed", payment.getFailedAt(), payment.getFailedBy());
          default -> null;
        };
    if (last == null) {
      return ApiException.conflict("This payment is approved already. You can send it.");
    }
    if (PharmacyPayment.SENT.equals(payment.getStatus())
        && CurrentPrincipal.require().accountId().equals(last.by())) {
      // The first answer was lost, or this person has the page open twice.
      return ApiException.conflict(
          "You marked this payment as sent already, on %s. Look at the bank before you transfer."
              .formatted(WHEN.withZone(clock.zone()).format(last.at())));
    }
    String name =
        Optional.ofNullable(last.by())
            .flatMap(accounts::findById)
            .map(Account::getDisplayName)
            .orElse("Somebody");
    return ApiException.conflict(
        "%s %s on %s. Do not make another transfer for it."
            .formatted(name, last.did(), WHEN.withZone(clock.zone()).format(last.at())));
  }
}
