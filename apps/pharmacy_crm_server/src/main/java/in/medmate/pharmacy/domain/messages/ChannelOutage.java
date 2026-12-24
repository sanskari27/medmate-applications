package in.medmate.pharmacy.domain.messages;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

/** From the first bad figures until the channel works again. */
@Entity
@Table(name = "channel_outage")
public class ChannelOutage {

  @Id private UUID id;

  @Column(nullable = false, length = 10)
  private String channel;

  @Column(nullable = false, length = 200)
  private String problem;

  @Column(name = "codes_failed", nullable = false)
  private boolean codesFailed;

  @Column(name = "started_at", nullable = false)
  private Instant startedAt;

  @Column(name = "seen_at", nullable = false)
  private Instant seenAt;

  @Column(name = "alerted_at")
  private Instant alertedAt;

  @Column(name = "next_alert_at", nullable = false)
  private Instant nextAlertAt;

  @Column(name = "ended_at")
  private Instant endedAt;

  protected ChannelOutage() {}

  public ChannelOutage(String channel, String problem, boolean codesFail, Instant startedAt) {
    this.id = UUID.randomUUID();
    this.channel = channel;
    this.problem = problem;
    this.codesFailed = codesFail;
    this.startedAt = startedAt;
    this.seenAt = startedAt;
    this.nextAlertAt = startedAt;
  }

  /** The problem is still there. Codes that fail are worse than codes that nobody uses. */
  public void seen(String problem, boolean codesFail, Instant now) {
    this.problem = problem;
    this.seenAt = now;
    if (codesFail && !codesFailed) {
      this.codesFailed = true;
      this.nextAlertAt = now;
    }
  }

  public Instant getStartedAt() {
    return startedAt;
  }

  public Instant getSeenAt() {
    return seenAt;
  }

  public String getProblem() {
    return problem;
  }

  /** False while nobody could be told. */
  public boolean alerted() {
    return alertedAt != null;
  }

  /** At the start, when it gets worse, and then once a day. It stays due until it reached one. */
  public boolean alertDue(Instant now) {
    return !now.isBefore(nextAlertAt);
  }

  public void alert(Instant now) {
    this.alertedAt = now;
    this.nextAlertAt = now.plus(ChannelRules.ALERT_AGAIN);
  }

  public void end(Instant now) {
    this.endedAt = now;
  }
}
