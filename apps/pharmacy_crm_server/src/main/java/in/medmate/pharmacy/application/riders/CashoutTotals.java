package in.medmate.pharmacy.application.riders;

import in.medmate.pharmacy.domain.approvals.ApprovalRequest;
import in.medmate.pharmacy.domain.riders.RiderBank;
import in.medmate.pharmacy.domain.riders.RiderCashout;
import in.medmate.pharmacy.persistence.approvals.CountedPayment;
import in.medmate.pharmacy.persistence.approvals.ReceiverSum;
import in.medmate.pharmacy.persistence.riders.RiderCashoutRepository;
import in.medmate.pharmacy.persistence.riders.RiderCashoutRepository.Open;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Stream;
import org.springframework.stereotype.Component;

/**
 * What counts for the limit of one person. Two riders with one bank account are one receiver:
 * otherwise a person could split a large amount over two rider accounts. The numbers are compared
 * in memory only and are never stored or logged readable.
 */
@Component
public class CashoutTotals {

  private record Sum(UUID getReceiverId, BigDecimal getAmount) implements ReceiverSum {}

  private record Line(
      BigDecimal getAmount, String getState, Instant getAt, UUID getPaidBy, UUID getApprovalId)
      implements CountedPayment {}

  private final RiderCashoutRepository cashouts;

  CashoutTotals(RiderCashoutRepository cashouts) {
    this.cashouts = cashouts;
  }

  /** The same spelling for one receiver. A UPI id has no upper case. */
  static String number(String kind, String accountNumber, String upiId) {
    return RiderBank.BANK.equals(kind) ? accountNumber : upiId.toLowerCase(Locale.ROOT);
  }

  /** Not the waiting ones of the rider itself, because {@code Approvals} counts those. */
  public List<ReceiverSum> committed(Collection<UUID> riders, Instant since) {
    List<Open> all = cashouts.open(since);
    return riders.stream()
        .<ReceiverSum>map(
            rider ->
                new Sum(
                    rider,
                    counted(all, rider)
                        .map(row -> BigDecimal.valueOf(row.amount()))
                        .reduce(BigDecimal.ZERO, BigDecimal::add)))
        .toList();
  }

  /** The same cash-outs as {@link #committed}, one line for each. */
  List<CountedPayment> counted(UUID rider, Instant since) {
    return counted(cashouts.open(since), rider).map(CashoutTotals::line).toList();
  }

  /** Other riders with a cash-out to the same account that is open or from the last 24 hours. */
  Set<UUID> others(UUID rider, Instant since) {
    List<Open> all = cashouts.open(since);
    Set<String> numbers = numbers(all, rider);
    Set<UUID> others = new HashSet<>();
    all.stream()
        .filter(row -> !row.accountId().equals(rider) && numbers.contains(number(row)))
        .forEach(row -> others.add(row.accountId()));
    return others;
  }

  private static Stream<Open> counted(List<Open> all, UUID rider) {
    Set<String> numbers = numbers(all, rider);
    return all.stream()
        .filter(
            row ->
                row.accountId().equals(rider)
                    ? agreed(row)
                    : (agreed(row) || row.asked()) && numbers.contains(number(row)));
  }

  private static Set<String> numbers(List<Open> all, UUID rider) {
    Set<String> numbers = new HashSet<>();
    all.stream()
        .filter(row -> row.accountId().equals(rider))
        .forEach(row -> numbers.add(number(row)));
    return numbers;
  }

  private static String number(Open row) {
    return number(row.kind(), row.accountNumber(), row.upiId());
  }

  /** Nothing but a new request is still without anybody's decision. */
  private static boolean agreed(Open row) {
    return !RiderCashout.REQUESTED.equals(row.status()) || row.approvedAt() != null;
  }

  private static CountedPayment line(Open row) {
    BigDecimal amount = BigDecimal.valueOf(row.amount()).setScale(2);
    return switch (row.status()) {
      case RiderCashout.REQUESTED ->
          row.approvedAt() == null
              ? new Line(amount, ApprovalRequest.WAITING, row.createdAt(), null, row.approvalId())
              : new Line(amount, "approved", row.approvedAt(), null, row.approvalId());
      case RiderCashout.PAID ->
          new Line(amount, row.status(), row.decidedAt(), row.decidedBy(), row.approvalId());
      default ->
          new Line(
              amount,
              row.status(),
              row.sentAt() == null ? row.decidedAt() : row.sentAt(),
              row.sentBy(),
              row.approvalId());
    };
  }
}
