package in.medmate.pharmacy.application.riders;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import in.medmate.pharmacy.application.audit.StaffAudit;
import in.medmate.pharmacy.application.identity.IdentityCommits;
import in.medmate.pharmacy.application.messages.Outbox;
import in.medmate.pharmacy.application.notifications.ports.Notices;
import in.medmate.pharmacy.domain.identity.Account;
import in.medmate.pharmacy.domain.riders.RiderBank;
import in.medmate.pharmacy.domain.riders.RiderProfile;
import in.medmate.pharmacy.persistence.audit.StaffAuditRepository;
import in.medmate.pharmacy.persistence.identity.AccountRepository;
import in.medmate.pharmacy.persistence.messages.SentMessageRepository;
import in.medmate.pharmacy.persistence.orders.CustomerOrderRepository;
import in.medmate.pharmacy.persistence.riders.RiderBankChangeRepository;
import in.medmate.pharmacy.persistence.riders.RiderProfileRepository;
import in.medmate.pharmacy.shared.clock.AppClock;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class RiderBankHoldTest {

  private static final Instant NOW = Instant.parse("2026-12-24T10:00:00Z");

  private final UUID id = UUID.randomUUID();
  private final RiderBankChangeRepository changes = mock(RiderBankChangeRepository.class);
  private final AccountRepository accounts = mock(AccountRepository.class);
  private final Outbox outbox = mock(Outbox.class);
  private final Notices notices = mock(Notices.class);
  private final IdentityCommits commits = mock(IdentityCommits.class);
  private final StaffAuditRepository staffLog = mock(StaffAuditRepository.class);
  private final CustomerOrderRepository orders = mock(CustomerOrderRepository.class);
  private final RiderBankHold hold =
      new RiderBankHold(
          changes,
          mock(RiderProfileRepository.class),
          accounts,
          outbox,
          mock(SentMessageRepository.class),
          notices,
          commits,
          mock(StaffAudit.class),
          new AppClock(Clock.fixed(NOW, ZoneOffset.UTC)),
          staffLog,
          orders);

  /** The limit is for emails. The app of the rider still tells about every change. */
  @Test
  void overTheLimitOnlyTheAppTellsTheRider() { // fix round 2, N2
    RiderProfile profile = RiderProfile.open(id, NOW);
    profile.restore(new RiderBank("upi", null, null, null, "new@upi"), NOW);
    when(accounts.findById(id))
        .thenReturn(Optional.of(new Account(id, "+919800000001", "rider", null, NOW)));
    when(changes.save(any())).thenAnswer(call -> call.getArgument(0));
    hold.saved(profile, new RiderBank("upi", null, null, null, "old@upi"), "a@x.example", true);
    verify(outbox, never()).email(any());
    verify(notices).send(any());
  }

  /**
   * A rider who was stopped can still sign in. Whoever took over the account must not move the
   * address quietly before the next approval.
   */
  @Test
  void theOldAddressHearsOfAChangeUnlessNobodyEverCheckedTheRider() { // Task 5, N6
    RiderProfile profile = RiderProfile.open(id, NOW);
    when(commits.admit(any(), any())).thenReturn(true);
    when(accounts.findById(id))
        .thenReturn(Optional.of(new Account(id, "+919800000001", "rider", null, NOW)));
    hold.saved(profile, null, "old@x.example", false);
    verify(outbox, never()).email(any());

    // Payout details of an applicant prove nothing.
    RiderBank typed = new RiderBank("upi", null, null, null, "old@upi");
    profile.restore(typed, NOW);
    hold.saved(profile, typed, "old@x.example", false);
    verify(outbox, never()).email(any());

    // Approved before, and stopped.
    when(staffLog.riderApproved(id.toString())).thenReturn(true);
    hold.saved(profile, typed, "old@x.example", false);
    verify(outbox).email(any());

    // Approved before the audit log existed. Only an approved rider delivers.
    when(staffLog.riderApproved(id.toString())).thenReturn(false);
    when(orders.existsByRiderAccountIdAndStatusIn(id, Set.of("DELIVERED"))).thenReturn(true);
    hold.saved(profile, typed, "old@x.example", false);
    verify(outbox, times(2)).email(any());
  }
}
