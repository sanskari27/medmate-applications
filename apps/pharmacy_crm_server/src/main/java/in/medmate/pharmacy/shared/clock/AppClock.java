package in.medmate.pharmacy.shared.clock;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.ZoneId;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

@Component
public class AppClock {

  private final Clock clock;

  @Autowired
  public AppClock(@Value("${app.clock.zone:Asia/Kolkata}") String zone) {
    this(Clock.system(ZoneId.of(zone)));
  }

  public AppClock(Clock clock) {
    this.clock = clock;
  }

  public Instant instant() {
    return Instant.now(clock);
  }

  public LocalDate date(Instant instant) {
    return LocalDate.ofInstant(instant, clock.getZone());
  }

  public LocalDate today() {
    return LocalDate.now(clock);
  }

  public YearMonth month() {
    return YearMonth.now(clock);
  }

  public ZoneId zone() {
    return clock.getZone();
  }
}
