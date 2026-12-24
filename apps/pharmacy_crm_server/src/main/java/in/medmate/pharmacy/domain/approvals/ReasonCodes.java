package in.medmate.pharmacy.domain.approvals;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * Why somebody stopped, cancelled or corrected something. A code makes counting possible, the note
 * explains. Both are for staff only. A customer, a rider or a pharmacy reads a fixed sentence.
 */
public final class ReasonCodes {

  public static final String ORDER_CANCEL = "order_cancel";
  public static final String PHARMACY_STOP = "pharmacy_stop";
  public static final String RIDER_STOP = "rider_stop";
  public static final String STAFF_REMOVAL = "staff_removal";
  public static final String MONEY_CORRECTION = "money_correction";
  public static final String CASHOUT_REJECT = "cashout_reject";
  public static final String PAYOUT_HOLD = "payout_hold";

  public static final String OTHER = "other";
  public static final int NOTE_MIN = 10;
  public static final int NOTE_MAX = 500;

  /** What a rider reads. It names no reason, because the reason can be a suspicion. */
  public static final String RIDER_STOPPED =
      "MedMate has stopped your account. Contact MedMate support.";

  /**
   * @param told what the customer or the rider reads, null where nobody outside reads anything
   */
  private record Entry(String code, String label, String told) {}

  private record Area(String key, List<Entry> entries) {}

  /**
   * @param told what the customer or the rider reads, or null
   */
  public record Code(String code, String label, String told) {}

  /** The list for one action, in the order of the menu. */
  public record Codes(String area, List<Code> codes) {}

  /** A checked reason. The note is null when nobody typed one. */
  public record Reason(String code, String note) {}

  public static final class Invalid extends RuntimeException {
    Invalid(String message) {
      super(message);
    }
  }

  // Refund and customer_block have no action yet. Tasks 9 and 10 use them.
  private static final List<Area> AREAS =
      List.of(
          new Area(
              ORDER_CANCEL,
              List.of(
                  new Entry(
                      "customer_asked",
                      "The customer asked",
                      "This order was cancelled at the customer's request."),
                  new Entry(
                      "shop_silent",
                      "The pharmacy did not answer",
                      "The pharmacy could not confirm this order."),
                  new Entry(
                      "shop_no_stock",
                      "The pharmacy has no stock",
                      "The pharmacy does not have all items of this order."),
                  new Entry(
                      "no_rider",
                      "No rider was found",
                      "We could not find a rider for this order."),
                  new Entry(
                      "rider_problem",
                      "A problem with the rider",
                      "We could not deliver this order."),
                  new Entry(
                      "address_wrong",
                      "The address is wrong",
                      "We could not find the delivery address."),
                  new Entry(
                      "prescription_invalid",
                      "The prescription is not valid",
                      "The prescription could not be accepted for this order."),
                  new Entry(
                      "suspected_fraud", "Suspected fraud", "We could not complete this order."),
                  new Entry(
                      "recall",
                      "A product was recalled",
                      "An item of this order is not on sale at the moment."),
                  new Entry(
                      "area_paused",
                      "Orders in the area are paused",
                      "We cannot deliver in your area at the moment."),
                  new Entry(OTHER, "Other", "We could not complete this order."))),
          area(
              "refund",
              "wrong_item",
              "Wrong item",
              "damaged",
              "Damaged",
              "missing_item",
              "An item was missing",
              "not_delivered",
              "Not delivered",
              "expired_item",
              "The item had expired",
              "overcharged",
              "The customer paid too much",
              "cancelled_after_cash",
              "Cancelled after a cash payment",
              "goodwill",
              "Goodwill"),
          area(
              MONEY_CORRECTION,
              "typed_wrong",
              "The amount was typed wrong",
              "transfer_failed",
              "The transfer failed",
              "wrong_receiver",
              "Wrong receiver",
              "paid_twice",
              "Paid twice",
              "return_after_payment",
              "Returned after the payment",
              "fraud",
              "Fraud"),
          new Area(
              CASHOUT_REJECT,
              List.of(
                  new Entry(
                      "bank_wrong",
                      "The bank details are wrong",
                      "Your payout details are not right. Change them in the app, then ask again."),
                  new Entry(
                      "bank_not_confirmed",
                      "The bank details were not confirmed",
                      "Your new payout details were not confirmed. Check them in the app, then ask"
                          + " again."),
                  new Entry(
                      "cash_first",
                      "The rider must hand in cash first",
                      "Hand in the cash that you hold first, then ask again."),
                  new Entry(
                      "rider_asked", "The rider asked", "You asked us not to pay this cash-out."),
                  new Entry(
                      "check",
                      "Something must be checked first",
                      "MedMate must check this first. Contact MedMate support."),
                  new Entry(OTHER, "Other", "Contact MedMate support to learn why."))),
          area(
              PAYOUT_HOLD,
              "bank_check",
              "The bank details must be checked",
              "amount_check",
              "The amount must be checked",
              "complaint",
              "A complaint is open",
              "owner_asked",
              "The owner asked",
              "fraud",
              "Suspected fraud"),
          area(
              PHARMACY_STOP,
              "licence_expired",
              "The licence has expired",
              "safety",
              "Safety of patients",
              "fraud",
              "Fraud",
              "silent_on_orders",
              "Does not answer orders",
              "owner_asked",
              "The owner asked",
              "unpaid_balance",
              "Unpaid balance"),
          area(
              RIDER_STOP,
              "cash_overdue",
              "Cash is overdue",
              "safety",
              "Safety",
              "fraud",
              "Fraud",
              "documents_expired",
              "Documents have expired",
              "complaints",
              "Complaints",
              "rider_asked",
              "The rider asked"),
          area(
              "customer_block",
              "refused_deliveries",
              "Refused deliveries",
              "coupon_abuse",
              "Misuse of coupons",
              "threat",
              "Threat",
              "false_prescription",
              "False prescription"),
          area(
              STAFF_REMOVAL,
              "left",
              "Left MedMate",
              "role_changed",
              "Has another role now",
              "lost_phone",
              "Lost the phone",
              "misuse",
              "Misuse"));

  /** By the record type in the audit log. */
  private static final Map<String, List<String>> AREAS_OF =
      Map.of(
          "order",
          List.of(ORDER_CANCEL),
          "pharmacy",
          List.of(PHARMACY_STOP, PAYOUT_HOLD),
          "rider",
          List.of(RIDER_STOP, MONEY_CORRECTION),
          "cashout",
          List.of(CASHOUT_REJECT, MONEY_CORRECTION),
          "staff",
          List.of(STAFF_REMOVAL),
          "payment",
          List.of(MONEY_CORRECTION),
          "payout",
          List.of(MONEY_CORRECTION, PAYOUT_HOLD));

  ReasonCodes() {}

  public static List<Codes> all() {
    return AREAS.stream()
        .map(
            area ->
                new Codes(
                    area.key(),
                    area.entries().stream()
                        .map(entry -> new Code(entry.code(), entry.label(), entry.told()))
                        .toList()))
        .toList();
  }

  public static Reason check(String area, String codeRaw, String noteRaw) {
    String code = codeRaw == null ? "" : codeRaw.trim();
    String note = noteRaw == null || noteRaw.isBlank() ? null : noteRaw.trim();
    if (find(area, code) == null) {
      throw new Invalid("Choose a reason from the list.");
    }
    if (OTHER.equals(code) && (note == null || note.length() < NOTE_MIN)) {
      throw new Invalid("Explain the reason with at least " + NOTE_MIN + " characters.");
    }
    if (note != null && note.length() > NOTE_MAX) {
      throw new Invalid("The note is longer than " + NOTE_MAX + " characters.");
    }
    return new Reason(code, note);
  }

  /**
   * What the person outside MedMate reads. Never the code or the note.
   *
   * @param area an area whose codes have such a sentence
   */
  public static String told(String area, String code) {
    return find(area, code).told();
  }

  /** The words of a stored code, by the type of the record that it belongs to. */
  public static String label(String recordType, String code) {
    return AREAS_OF.getOrDefault(String.valueOf(recordType), List.of()).stream()
        .map(area -> find(area, code))
        .filter(Objects::nonNull)
        .findFirst()
        .map(Entry::label)
        .orElse(code);
  }

  private static Entry find(String area, String code) {
    return AREAS.stream()
        .filter(entry -> entry.key().equals(area))
        .flatMap(entry -> entry.entries().stream())
        .filter(entry -> entry.code().equals(code))
        .findFirst()
        .orElse(null);
  }

  /** Pairs of code and label. Each area ends with "other". */
  private static Area area(String key, String... pairs) {
    List<Entry> entries = new ArrayList<>();
    for (int i = 0; i < pairs.length; i += 2) {
      entries.add(new Entry(pairs[i], pairs[i + 1], null));
    }
    entries.add(new Entry(OTHER, "Other", null));
    return new Area(key, List.copyOf(entries));
  }
}
