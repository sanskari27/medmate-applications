package in.medmate.pharmacy.application.riders;

import in.medmate.pharmacy.application.riders.ports.RiderBusy;
import in.medmate.pharmacy.domain.riders.RiderLocation;
import in.medmate.pharmacy.domain.riders.RiderProfile;
import in.medmate.pharmacy.domain.riders.RiderRules;
import in.medmate.pharmacy.persistence.riders.RiderLocationRepository;
import in.medmate.pharmacy.persistence.riders.RiderProfileRepository;
import in.medmate.pharmacy.shared.clock.AppClock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
public class RiderIdleSweep {

  private final RiderProfileRepository profiles;
  private final RiderLocationRepository locations;
  private final RiderBusy busy;
  private final AppClock clock;

  public RiderIdleSweep(
      RiderProfileRepository profiles,
      RiderLocationRepository locations,
      RiderBusy busy,
      AppClock clock) {
    this.profiles = profiles;
    this.locations = locations;
    this.busy = busy;
    this.clock = clock;
  }

  @Scheduled(fixedDelay = 60_000, initialDelay = 60_000)
  @SchedulerLock(name = "riderIdleSweep", lockAtMostFor = "PT50S", lockAtLeastFor = "PT10S")
  @Transactional
  public void sweep() {
    Instant now = clock.instant();
    List<RiderProfile> changed = new ArrayList<>();
    for (RiderProfile profile : profiles.findByOnlineTrue()) {
      RiderLocation fix = locations.findById(profile.getAccountId()).orElse(null);
      Instant recorded = fix == null ? null : fix.getRecordedAt();
      if (RiderRules.idle(recorded, now) && !busy.busy(profile.getAccountId())) {
        profile.setOnline(false);
        changed.add(profile);
      }
    }
    if (!changed.isEmpty()) {
      profiles.saveAll(changed);
    }
  }
}
