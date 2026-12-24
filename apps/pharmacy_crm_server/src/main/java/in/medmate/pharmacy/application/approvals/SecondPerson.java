package in.medmate.pharmacy.application.approvals;

import in.medmate.pharmacy.application.audit.AuditNames;
import in.medmate.pharmacy.domain.approvals.ApprovalRequest;
import in.medmate.pharmacy.domain.approvals.ApprovalRules;
import in.medmate.pharmacy.domain.approvals.ApprovalRules.OnePerson;
import in.medmate.pharmacy.persistence.approvals.ApprovalRequestRepository;
import in.medmate.pharmacy.persistence.approvals.CountedPayment;
import in.medmate.pharmacy.shared.clock.AppClock;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Stream;
import org.springframework.stereotype.Component;

/**
 * Says why an action needs a second person. The person who asks reads it first, and it is saved
 * with the request, so that the approver reads the same.
 */
@Component
public class SecondPerson {

  /**
   * One payment that counts in the total.
   *
   * @param state {@code paid}, or how far it is: {@code waiting}, {@code approved}, and for a
   *     pharmacy also {@code prepared} and {@code sent}
   * @param by who brought it into this state
   * @param approvalId null when one person paid it alone, or when the reader cannot open it
   */
  public record Counted(String state, String amount, Instant at, String by, UUID approvalId) {}

  /**
   * @param reason {@code always} for an action that pays nobody, {@code amount} when it is above
   *     the limit by itself, {@code total} when it is above the limit with the counted payments,
   *     {@code none} when one person could pay it alone
   * @param onlyAdminWaits hours until the action of the only admin runs
   * @param total of the counted payments, without this one
   */
  public record Why(
      String reason,
      OnePerson onePerson,
      long onlyAdminWaits,
      String total,
      List<Counted> counted) {

    /** The same list, with the numbers of these requests only. */
    Why only(Set<UUID> readable) {
      return new Why(
          reason,
          onePerson,
          onlyAdminWaits,
          total,
          counted.stream()
              .map(
                  row ->
                      readable.contains(row.approvalId())
                          ? row
                          : new Counted(row.state(), row.amount(), row.at(), row.by(), null))
              .toList());
    }
  }

  private final ApprovalRequestRepository requests;
  private final AuditNames names;
  private final AppClock clock;

  SecondPerson(ApprovalRequestRepository requests, AuditNames names, AppClock clock) {
    this.requests = requests;
    this.names = names;
    this.clock = clock;
  }

  /**
   * @param receiverId null for an action that pays nobody
   */
  Why why(ApprovalAction action, UUID receiverId, BigDecimal amount) {
    if (receiverId == null) {
      return why("always", BigDecimal.ZERO, List.of());
    }
    List<ApprovalRequest> waiting =
        requests.findByReceiverIdAndState(receiverId, ApprovalRequest.WAITING);
    List<CountedPayment> payments =
        action.counted(receiverId, clock.instant().minus(ApprovalRules.TOTAL_OVER));
    Map<UUID, UUID> deciders = new HashMap<>();
    requests
        .findAllById(
            payments.stream().map(CountedPayment::getApprovalId).filter(Objects::nonNull).toList())
        .forEach(
            row ->
                deciders.put(
                    row.getId(),
                    // Nobody decided when the only admin had to wait.
                    row.getDecidedBy() == null ? row.getAskedBy() : row.getDecidedBy()));
    Map<UUID, String> known =
        names.accounts(
            Stream.of(
                    waiting.stream().map(ApprovalRequest::getAskedBy),
                    payments.stream().map(CountedPayment::getPaidBy).filter(Objects::nonNull),
                    deciders.values().stream())
                .flatMap(people -> people)
                .toList());
    BigDecimal total = BigDecimal.ZERO;
    List<Counted> counted = new ArrayList<>();
    for (ApprovalRequest row : waiting) {
      total = total.add(row.getAmount());
      counted.add(
          new Counted(
              ApprovalRequest.WAITING,
              text(row.getAmount()),
              row.getAskedAt(),
              known.get(row.getAskedBy()),
              row.getId()));
    }
    for (CountedPayment row : payments) {
      total = total.add(row.getAmount());
      counted.add(
          new Counted(
              row.getState(),
              text(row.getAmount()),
              row.getAt(),
              known.get(
                  row.getPaidBy() != null ? row.getPaidBy() : deciders.get(row.getApprovalId())),
              row.getApprovalId()));
    }
    counted.sort(Comparator.comparing(Counted::at).reversed());
    String reason =
        ApprovalRules.alone(total, amount)
            ? "none"
            : ApprovalRules.alone(BigDecimal.ZERO, amount) ? "total" : "amount";
    return why(reason, total, counted);
  }

  private static Why why(String reason, BigDecimal total, List<Counted> counted) {
    return new Why(
        reason,
        ApprovalRules.ONE_PERSON,
        ApprovalRules.ONLY_ADMIN_WAITS.toHours(),
        text(total),
        counted);
  }

  private static String text(BigDecimal amount) {
    return amount.setScale(2).toPlainString();
  }
}
