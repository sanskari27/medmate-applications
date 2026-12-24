package in.medmate.pharmacy.application.identity;

import in.medmate.pharmacy.persistence.identity.EmailConfirmationRepository;
import in.medmate.pharmacy.persistence.identity.OtpChallengeRepository;
import in.medmate.pharmacy.persistence.identity.OtpDispatchRepository;
import in.medmate.pharmacy.persistence.identity.RefreshSessionRepository;
import in.medmate.pharmacy.shared.clock.AppClock;
import java.time.Duration;
import java.time.Instant;
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/** Removes sign-in rows that can no longer be used. */
@Component
public class IdentityPurge {

  private final RefreshSessionRepository sessions;
  private final OtpChallengeRepository challenges;
  private final OtpDispatchRepository dispatches;
  private final EmailConfirmationRepository confirmations;
  private final AppClock clock;

  public IdentityPurge(
      RefreshSessionRepository sessions,
      OtpChallengeRepository challenges,
      OtpDispatchRepository dispatches,
      EmailConfirmationRepository confirmations,
      AppClock clock) {
    this.sessions = sessions;
    this.challenges = challenges;
    this.dispatches = dispatches;
    this.confirmations = confirmations;
    this.clock = clock;
  }

  @Scheduled(cron = "0 30 3 * * *", zone = "Asia/Kolkata")
  @SchedulerLock(name = "identityPurge", lockAtMostFor = "PT10M", lockAtLeastFor = "PT1M")
  @Transactional
  public void purge() {
    Instant now = clock.instant();
    Instant yesterday = now.minus(Duration.ofDays(1));
    sessions.deleteExpired(now);
    challenges.deleteExpired(yesterday);
    dispatches.deleteStarted(yesterday);
    confirmations.deleteExpired(now);
  }
}
