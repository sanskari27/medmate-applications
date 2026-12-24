package in.medmate.pharmacy.application.payouts;

import com.fasterxml.jackson.databind.JsonNode;
import in.medmate.pharmacy.application.approvals.ApprovalAction;
import in.medmate.pharmacy.domain.approvals.ReasonCodes.Reason;
import in.medmate.pharmacy.domain.identity.StaffRight;
import in.medmate.pharmacy.domain.orders.OrderRules;
import in.medmate.pharmacy.domain.orders.PayoutHold;
import in.medmate.pharmacy.domain.orders.PharmacyPayout;
import in.medmate.pharmacy.persistence.identity.PharmacyRepository;
import in.medmate.pharmacy.persistence.orders.PayoutHoldRepository;
import in.medmate.pharmacy.persistence.orders.PharmacyPayoutRepository;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.stereotype.Component;

/** Ends a hold that compliance or an admin set, or that came with the lock of a pharmacy. */
@Component
class ReleaseApproval implements ApprovalAction {

  static final String TYPE = "payout.release";

  private final PaymentLedger ledger;
  private final PayoutHoldRepository holds;
  private final PharmacyPayoutRepository payouts;
  private final PharmacyRepository pharmacies;

  ReleaseApproval(
      PaymentLedger ledger,
      PayoutHoldRepository holds,
      PharmacyPayoutRepository payouts,
      PharmacyRepository pharmacies) {
    this.ledger = ledger;
    this.holds = holds;
    this.payouts = payouts;
    this.pharmacies = pharmacies;
  }

  record Values(UUID holdId, String reason, UUID by) {}

  @Override
  public String type() {
    return TYPE;
  }

  @Override
  public String title() {
    return "Release payouts from a hold";
  }

  @Override
  public StaffRight right() {
    return StaffRight.PAYOUTS_ACT;
  }

  @Override
  public boolean pays() {
    return false;
  }

  /** A pharmacy that was locked again must not get money through an old request. */
  @Override
  public Map<String, Object> state(JsonNode values) {
    PayoutHold hold = hold(values);
    ledger.lock(hold.getPharmacyId());
    return Map.of(
        "open", holds.stillOpen(hold.getId()), "locked", pharmacies.blocked(hold.getPharmacyId()));
  }

  @Override
  public void run(Run run) {
    PayoutHold hold = hold(run.values());
    String reason = run.values().path("reason").asText();
    hold.release(
        UUID.fromString(run.values().path("by").asText()), reason, run.requestId(), run.at());
    run.audit().accept(PayoutHolds.entry("payout.release", hold, false).reason(reason));
  }

  @Override
  public Sheet sheet(UUID requestId, JsonNode values, JsonNode state) {
    PayoutHold hold = hold(values);
    List<Item> items = new ArrayList<>();
    if (hold.getPayoutId() != null) {
      PharmacyPayout payout = payouts.findById(hold.getPayoutId()).orElseThrow();
      items.add(
          new Item(
              "order",
              payout.getOrderId().toString(),
              payout.getDeliveredAt(),
              OrderRules.text(payout.getNet())));
    }
    List<Fact> facts = new ArrayList<>();
    facts.add(
        Fact.pharmacy(
            pharmacies.findById(hold.getPharmacyId()).orElseThrow().getName(),
            hold.getPharmacyId()));
    facts.add(Fact.text("On hold", items.isEmpty() ? "The whole pharmacy" : "One order"));
    facts.add(Fact.time("Since", hold.getSetAt()));
    facts.add(
        Fact.text(
            "Reason of the hold",
            PayoutHold.LOCK.equals(hold.getSource())
                ? "The pharmacy was locked"
                : PayoutAccess.words(new Reason(hold.getReasonCode(), hold.getNote()))));
    return new Sheet(
        facts,
        List.of(),
        items,
        List.of(new Warning("The next payment can contain this money after the release.", null)));
  }

  private PayoutHold hold(JsonNode values) {
    return holds.findById(UUID.fromString(values.path("holdId").asText())).orElseThrow();
  }
}
