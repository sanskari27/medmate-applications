package in.medmate.pharmacy.application.approvals;

import com.fasterxml.jackson.databind.JsonNode;
import in.medmate.pharmacy.domain.approvals.ApprovalRules;
import in.medmate.pharmacy.domain.audit.AuditEntry;
import in.medmate.pharmacy.domain.identity.StaffRight;
import in.medmate.pharmacy.persistence.approvals.CountedPayment;
import in.medmate.pharmacy.persistence.approvals.PaidOnce;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Consumer;

/**
 * One kind of action that needs a second person. A feature adds a bean of this type and calls
 * {@link Approvals#ask}. The rest is the same for all of them.
 */
public interface ApprovalAction {

  /** Stored with each request, at most 40 characters. Never change it. */
  String type();

  /** What the approver reads, for example "Pay a cash-out". */
  String title();

  /** The right of the person who asks. Also needed to open the request later. */
  StaffRight right();

  /** Whether it sends money to somebody. Then a request has a receiver and an amount. */
  boolean pays();

  /**
   * Locks the target and reads everything in it that the decision depends on. It is saved with the
   * request and read again before the action runs, and any difference makes the request fail. Money
   * and times are text. A full number is allowed, because the request is encrypted.
   */
  Map<String, Object> state(JsonNode values);

  /** Does the work with the saved values, in the transaction that approves the request. */
  void run(Run run);

  /**
   * Why this person must not approve the request, beside having asked for it. For example, the same
   * person made the change that a second one has to check. The page shows the text.
   *
   * <p>It runs before {@link #state} has locked the target. So ask only for the fields that you
   * need. A record that is loaded here would keep its old content after the lock.
   */
  default Optional<String> barred(String targetId, UUID personId) {
    return Optional.empty();
  }

  /** What the approver needs to decide. Mask every bank, tax and identity number. */
  Sheet sheet(UUID requestId, JsonNode values, JsonNode state);

  /**
   * For an action that pays: the payments to this receiver after this moment, and the ones that are
   * approved and not paid yet. The reader sees them when the total is why a second person decides.
   * An action that pays must give them, so without them it fails here and does not hide a payment.
   */
  default List<CountedPayment> counted(UUID receiverId, Instant since) {
    throw new IllegalStateException(type() + " pays somebody, so it must list what counts");
  }

  /**
   * @param audit the only way to write the log here, because nobody is signed in when the action of
   *     the only admin runs. It adds the number of the request.
   */
  record Run(UUID requestId, JsonNode values, Instant at, Consumer<AuditEntry> audit) {}

  /** The items are the records inside one payment. Each list may be empty. */
  record Sheet(List<Fact> facts, List<Change> changes, List<Item> items, List<Warning> warnings) {}

  /**
   * The kind tells the screen how to write the value: text, money, time, pharmacy, or number. A
   * number is masked, and the screen offers to show it in full, with a reason and a row in the log
   * of views.
   *
   * @param recordId of the pharmacy, or of the bank details that hold the number, else null
   */
  record Fact(String label, String kind, String value, UUID recordId) {

    public static Fact text(String label, String value) {
      return new Fact(label, "text", value, null);
    }

    public static Fact number(String label, String masked) {
      return new Fact(label, "number", masked, null);
    }

    public static Fact number(String label, String masked, UUID recordId) {
      return new Fact(label, "number", masked, recordId);
    }

    public static Fact pharmacy(String name, UUID id) {
      return new Fact("Pharmacy", "pharmacy", name, id);
    }

    /** Whose money it is, with a link to the cash of this rider. */
    public static Fact rider(String name, UUID id) {
      return new Fact("Rider", "rider", name, id);
    }

    public static Fact money(String label, String value) {
      return new Fact(label, "money", value, null);
    }

    public static Fact time(String label, Instant value) {
      return new Fact(label, "time", value.toString(), null);
    }
  }

  record Change(String label, String kind, String before, String after) {}

  record Item(String recordType, String recordId, Instant at, String amount) {}

  /** A fact, with its date when it has one. Never a judgement. */
  record Warning(String text, Instant at) {

    /**
     * @param largest the largest payment to this receiver so far, or null when there was none
     */
    public static List<Warning> unusual(BigDecimal amount, PaidOnce largest) {
      if (largest == null) {
        return List.of(new Warning("This is the first payment to this receiver.", null));
      }
      return ApprovalRules.unusual(amount, largest.getAmount())
          ? List.of(
              new Warning(
                  "The amount is more than twice the largest payment so far, which was "
                      + ApprovalRules.rupees(largest.getAmount())
                      + ".",
                  largest.getAt()))
          : List.of();
    }
  }
}
