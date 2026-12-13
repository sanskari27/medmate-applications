package in.medmate.pharmacy.domain.identity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;

@Entity
@Table(name = "otp_dispatch")
public class OtpDispatch {

  @Id
  @Column(name = "scope_key", length = 80)
  private String scopeKey;

  @Column(name = "window_started", nullable = false)
  private Instant windowStarted;

  @Column(name = "send_count", nullable = false)
  private int sendCount;

  protected OtpDispatch() {}

  public OtpDispatch(String scopeKey, Instant windowStarted, int sendCount) {
    this.scopeKey = scopeKey;
    this.windowStarted = windowStarted;
    this.sendCount = sendCount;
  }

  public String getScopeKey() {
    return scopeKey;
  }

  public Instant getWindowStarted() {
    return windowStarted;
  }

  public int getSendCount() {
    return sendCount;
  }

  public void apply(Instant windowStarted, int sendCount) {
    this.windowStarted = windowStarted;
    this.sendCount = sendCount;
  }
}
