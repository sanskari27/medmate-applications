package in.medmate.pharmacy.domain.riders;

import in.medmate.pharmacy.domain.approvals.ApprovalRules;
import in.medmate.pharmacy.domain.approvals.ReasonCodes;
import in.medmate.pharmacy.shared.text.Masked;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import java.util.UUID;

/**
 * What a rider reads about money, as a message on the phone and later in the lists of the app.
 * Short, with the amount, the date and the reference. Never a full number, a code or our note.
 */
public final class RiderTexts {

  private static final DateTimeFormatter TIME =
      DateTimeFormatter.ofPattern("d MMM yyyy, HH:mm", Locale.ENGLISH);
  private static final DateTimeFormatter DAY =
      DateTimeFormatter.ofPattern("d MMM yyyy", Locale.ENGLISH);

  public record Text(String title, String body) {}

  RiderTexts() {}

  /** The number that a rider and finance can say to each other on the phone. */
  public static String receipt(UUID entryId) {
    return entryId.toString().substring(0, 8).toUpperCase(Locale.ROOT);
  }

  public static Text cash(RiderCashLine line, ZoneId zone) {
    String when = TIME.format(line.getRecordedAt().atZone(zone));
    String size = rupees(line.getAmount().abs().max(line.getOwed().abs()));
    String now = " You now " + sums(line.getHeldAfter(), line.getOwedAfter()) + ".";
    String receipt = " Receipt " + receipt(line.getId()) + ".";
    return switch (line.getKind()) {
      case RiderCashEntry.COLLECTED ->
          new Text("Cash collected", "You collected " + size + " on " + when + "." + now);
      case RiderCashEntry.DEPOSITED ->
          new Text(
              "Cash received",
              "MedMate received " + size + how(line) + " on " + when + "." + receipt + now);
      case RiderCashEntry.REPAID ->
          new Text(
              "Repayment received",
              "MedMate received " + size + how(line) + " on " + when + "." + receipt + now);
      case RiderCashEntry.SHORTAGE ->
          new Text(
              "Missing cash",
              size
                  + " of the cash that you collected is missing. MedMate recorded it on "
                  + when
                  + ". Number "
                  + receipt(line.getId())
                  + "."
                  + now
                  + " Not right? Contact MedMate support.");
      default ->
          new Text(
              "Correction",
              "MedMate corrected receipt "
                  + receipt(line.getCorrectsId())
                  + " by "
                  + size
                  + " on "
                  + when
                  + "."
                  + now);
    };
  }

  private static String how(RiderCashLine line) {
    if (line.getMethod() == null) {
      return "";
    }
    return switch (line.getMethod()) {
      case "bank" -> " by bank transfer, reference " + line.getReference() + ",";
      case "upi" -> " by UPI, reference " + line.getReference() + ",";
      default -> " in cash";
    };
  }

  private static String sums(BigDecimal held, BigDecimal owed) {
    String text = "hold " + rupees(held);
    return owed.signum() == 0 ? text : text + " and owe " + rupees(owed);
  }

  public static Text cashout(RiderCashout row, ZoneId zone) {
    String size = rupees(BigDecimal.valueOf(row.getAmount()));
    String back = " " + size + " is in your earnings again.";
    return switch (row.getStatus()) {
      case RiderCashout.REQUESTED ->
          new Text(
              "Cash-out asked for", "MedMate checks your cash-out of " + size + " and pays it.");
      case RiderCashout.SENT ->
          new Text("Cash-out on its way", "MedMate is making the transfer of " + size + ".");
      case RiderCashout.PAID ->
          new Text(
              "Cash-out paid", size + " was sent to " + receiver(row) + proof(row, zone) + ".");
      case RiderCashout.REJECTED ->
          new Text(
              "Cash-out not paid",
              "Your cash-out of "
                  + size
                  + " was not paid."
                  + (row.getReasonCode() == null
                      ? ""
                      : " " + ReasonCodes.told(ReasonCodes.CASHOUT_REJECT, row.getReasonCode()))
                  + back);
      default ->
          row.wasPaid()
              ? new Text(
                  "Paid, then returned",
                  "The transfer of "
                      + size
                      + proof(row, zone)
                      + " came back."
                      + back
                      + " Check your payout details, then ask again.")
              : new Text(
                  "Transfer failed",
                  "The transfer of "
                      + size
                      + " did not work."
                      + back
                      + " Check your payout details, then ask again.");
    };
  }

  private static String receiver(RiderCashout row) {
    return RiderBank.BANK.equals(row.getPayoutKind())
        ? "account " + Masked.tail(row.getAccountNumber())
        : "UPI id " + Masked.upi(row.getUpiId());
  }

  private static String proof(RiderCashout row, ZoneId zone) {
    LocalDate day = row.getPaidOn() == null ? date(row.getDecidedAt(), zone) : row.getPaidOn();
    return " on "
        + DAY.format(day)
        + (row.getReference() == null
            ? ". No reference was stored"
            : ", reference " + row.getReference());
  }

  private static LocalDate date(Instant at, ZoneId zone) {
    return LocalDate.ofInstant(at, zone);
  }

  private static String rupees(BigDecimal amount) {
    return ApprovalRules.rupees(amount);
  }
}
