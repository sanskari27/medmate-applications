package in.medmate.pharmacy.application.payouts;

import com.fasterxml.jackson.databind.JsonNode;
import in.medmate.pharmacy.application.approvals.ApprovalAction;
import in.medmate.pharmacy.domain.audit.AuditEntry;
import in.medmate.pharmacy.domain.identity.StaffRight;
import in.medmate.pharmacy.domain.orders.OrderRules;
import in.medmate.pharmacy.domain.orders.PayoutEntry;
import in.medmate.pharmacy.domain.orders.PharmacyPayment;
import in.medmate.pharmacy.domain.riders.RiderBank;
import in.medmate.pharmacy.persistence.approvals.CountedPayment;
import in.medmate.pharmacy.persistence.orders.PayoutEntryRepository;
import in.medmate.pharmacy.persistence.orders.PharmacyPaymentRepository;
import in.medmate.pharmacy.persistence.orders.PharmacyPayoutRepository;
import in.medmate.pharmacy.shared.text.Masked;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.stereotype.Component;

/** Releases one payment to a pharmacy (PAY-3). Finance marks it as sent before the transfer. */
@Component
class PaymentApproval implements ApprovalAction {

  /** Requests from before V57 have this type too. They name orders and not a payment. */
  static final String TYPE = "payout.pay";

  private final PaymentLedger ledger;
  private final PharmacyPaymentRepository payments;
  private final PayoutEntryRepository entries;
  private final PharmacyPayoutRepository payouts;

  PaymentApproval(
      PaymentLedger ledger,
      PharmacyPaymentRepository payments,
      PayoutEntryRepository entries,
      PharmacyPayoutRepository payouts) {
    this.ledger = ledger;
    this.payments = payments;
    this.entries = entries;
    this.payouts = payouts;
  }

  record Values(UUID paymentId) {}

  @Override
  public String type() {
    return TYPE;
  }

  @Override
  public String title() {
    return "Pay a pharmacy";
  }

  @Override
  public StaffRight right() {
    return StaffRight.PAYOUTS_ACT;
  }

  @Override
  public boolean pays() {
    return true;
  }

  /** The entries, the total and the bank details of a payment never change, only its state does. */
  @Override
  public Map<String, Object> state(JsonNode values) {
    PharmacyPayment payment = ledger.payment(id(values));
    return Map.of(
        "status", payment.getStatus(),
        "total", OrderRules.text(payment.getTotal()),
        "bankChangeId", payment.getBankChangeId().toString());
  }

  @Override
  public void run(Run run) {
    PharmacyPayment payment = ledger.payment(id(run.values()));
    run.audit()
        .accept(
            AuditEntry.of("payout.approve", "payment", payment.getId())
                .change("status", payment.getStatus(), PharmacyPayment.APPROVED));
    payment.approve(run.requestId(), run.at());
  }

  @Override
  public List<CountedPayment> counted(UUID receiverId, Instant since) {
    return payments.counted(receiverId, since);
  }

  @Override
  public Sheet sheet(UUID requestId, JsonNode values, JsonNode state) {
    if (!values.has("paymentId")) {
      return old(state);
    }
    PharmacyPayment payment = payments.findById(id(values)).orElseThrow();
    List<PayoutEntry> rows = entries.ofPayment(payment.getId());
    RiderBank bank = ledger.bank(payment);
    BigDecimal corrections = BigDecimal.ZERO;
    long orders = 0;
    for (PayoutEntry row : rows) {
      if (PayoutEntry.ORDER.equals(row.getKind())) {
        orders++;
      } else {
        corrections = corrections.add(row.getAmount());
      }
    }
    List<Fact> facts = new ArrayList<>();
    facts.add(Fact.text("Orders", String.valueOf(orders)));
    facts.add(Fact.money("Returns and corrections", OrderRules.text(corrections)));
    facts.add(Fact.time("First delivery", rows.get(0).getDeliveredAt()));
    facts.add(Fact.time("Last delivery", rows.get(rows.size() - 1).getDeliveredAt()));
    facts.addAll(account(bank, payment.getBankChangeId()));
    return new Sheet(
        facts,
        List.of(),
        rows.stream()
            .map(
                row ->
                    new Item(
                        "order",
                        row.getOrderId().toString(),
                        row.getAt(),
                        OrderRules.text(row.getAmount())))
            .toList(),
        ledger.warnings(payment));
  }

  static List<Fact> account(RiderBank bank, UUID id) {
    return RiderBank.BANK.equals(bank.kind())
        ? List.of(
            Fact.text("Account holder", bank.holder()),
            Fact.number("Account number", Masked.tail(bank.accountNumber()), id),
            Fact.text("IFSC", bank.ifsc()))
        : List.of(Fact.number("UPI id", Masked.upi(bank.upiId()), id));
  }

  /** A request from before V57, which is closed. It shows the orders that it was about. */
  private Sheet old(JsonNode state) {
    List<Item> items = new ArrayList<>();
    for (JsonNode row : state.path("payouts")) {
      payouts
          .findById(UUID.fromString(row.path("id").asText()))
          .ifPresent(
              payout ->
                  items.add(
                      new Item(
                          "order",
                          payout.getOrderId().toString(),
                          payout.getDeliveredAt(),
                          row.path("net").asText())));
    }
    return new Sheet(
        List.of(Fact.text("Orders", String.valueOf(items.size()))), List.of(), items, List.of());
  }

  private static UUID id(JsonNode values) {
    return UUID.fromString(values.path("paymentId").asText());
  }
}
