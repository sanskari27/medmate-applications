package in.medmate.pharmacy.application.riders;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import in.medmate.pharmacy.application.riders.ports.RiderBusy;
import in.medmate.pharmacy.domain.riders.RiderLocation;
import in.medmate.pharmacy.domain.riders.RiderProfile;
import in.medmate.pharmacy.domain.riders.RiderRules.Fix;
import in.medmate.pharmacy.persistence.riders.RiderLocationRepository;
import in.medmate.pharmacy.persistence.riders.RiderProfileRepository;
import in.medmate.pharmacy.shared.clock.AppClock;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class RiderIdleSweepTest {

  private static final Instant NOW = Instant.parse("2026-12-13T10:00:00Z");

  @Test
  void marksAStaleRiderOfflineAndLeavesAFreshPing() {
    RiderProfileRepository profiles = mock(RiderProfileRepository.class);
    RiderLocationRepository locations = mock(RiderLocationRepository.class);
    RiderBusy busy = mock(RiderBusy.class);
    RiderIdleSweep sweep =
        new RiderIdleSweep(
            profiles, locations, busy, new AppClock(Clock.fixed(NOW, ZoneId.of("Asia/Kolkata"))));
    when(profiles.findByOnlineTrue()).thenReturn(List.of());
    sweep.sweep();
    verify(profiles, never()).saveAll(org.mockito.ArgumentMatchers.any());
    UUID staleId = UUID.randomUUID();
    UUID freshId = UUID.randomUUID();
    RiderProfile stale = RiderProfile.open(staleId, NOW);
    stale.setOnline(true);
    RiderProfile missing = RiderProfile.open(UUID.randomUUID(), NOW);
    missing.setOnline(true);
    RiderProfile fresh = RiderProfile.open(freshId, NOW);
    fresh.setOnline(true);
    RiderProfile riding = RiderProfile.open(UUID.randomUUID(), NOW);
    riding.setOnline(true);
    when(busy.busy(riding.getAccountId())).thenReturn(true);
    when(profiles.findByOnlineTrue()).thenReturn(List.of(stale, missing, fresh, riding));
    when(locations.findById(staleId))
        .thenReturn(
            Optional.of(
                RiderLocation.open(
                    staleId, new Fix(1, 2, null, null, null), NOW.minusSeconds(181))));
    when(locations.findById(missing.getAccountId())).thenReturn(Optional.empty());
    when(locations.findById(freshId))
        .thenReturn(Optional.of(RiderLocation.open(freshId, new Fix(1, 2, null, null, null), NOW)));
    sweep.sweep();
    org.junit.jupiter.api.Assertions.assertFalse(stale.isOnline());
    org.junit.jupiter.api.Assertions.assertFalse(missing.isOnline());
    org.junit.jupiter.api.Assertions.assertTrue(fresh.isOnline());
    org.junit.jupiter.api.Assertions.assertTrue(riding.isOnline());
    verify(profiles)
        .saveAll(org.mockito.ArgumentMatchers.argThat(rows -> rows.iterator().hasNext()));
  }
}
