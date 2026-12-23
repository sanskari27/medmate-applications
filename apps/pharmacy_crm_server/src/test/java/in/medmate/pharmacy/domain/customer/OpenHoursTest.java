package in.medmate.pharmacy.domain.customer;

import static org.assertj.core.api.Assertions.assertThat;

import in.medmate.pharmacy.domain.customer.OpenHours.State;
import in.medmate.pharmacy.domain.identity.PharmacyChecks;
import in.medmate.pharmacy.domain.identity.PharmacyHour;
import java.time.ZonedDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class OpenHoursTest {

  @Test
  void aShopWithoutHoursIsNotClosed() {
    new OpenHours();
    assertThat(OpenHours.at(List.of(), at("2026-12-23T03:00"))).isEqualTo(open(null, false));
  }

  @Test
  void opensOnTheMinuteAndClosesOnTheMinute() {
    List<PharmacyHour> week = week("09:00", "21:00", List.of());
    assertThat(OpenHours.at(week, at("2026-12-23T08:59"))).isEqualTo(shut("2026-12-23T09:00"));
    assertThat(OpenHours.at(week, at("2026-12-23T09:00"))).isEqualTo(open("21:00", false));
    assertThat(OpenHours.at(week, at("2026-12-23T20:59"))).isEqualTo(open("21:00", false));
    assertThat(OpenHours.at(week, at("2026-12-23T21:00"))).isEqualTo(shut("2026-12-24T09:00"));
  }

  @Test
  void skipsClosedDaysAndCanBeClosedAllWeek() {
    List<PharmacyHour> week = week("09:00", "21:00", List.of("thursday", "friday"));
    assertThat(OpenHours.at(week, at("2026-12-24T12:00"))).isEqualTo(shut("2026-12-26T09:00"));
    List<PharmacyHour> wednesday =
        week(
            "09:00",
            "21:00",
            List.of("monday", "tuesday", "thursday", "friday", "saturday", "sunday"));
    assertThat(OpenHours.at(wednesday, at("2026-12-23T22:00"))).isEqualTo(shut("2026-12-30T09:00"));
    assertThat(OpenHours.at(week("", "", PharmacyChecks.DAYS), at("2026-12-23T12:00")))
        .isEqualTo(new State(true, null, null, false));
  }

  @Test
  void theLastMinuteOfTheDayIsOpenAndAFullWeekIsAllHours() {
    List<PharmacyHour> full = week("00:00", "23:59", List.of());
    assertThat(OpenHours.at(full, at("2026-12-23T23:59"))).isEqualTo(open(null, true));
    assertThat(OpenHours.at(week("09:00", "23:59", List.of()), at("2026-12-23T23:59")))
        .isEqualTo(open("23:59", false));
    assertThat(OpenHours.at(week("00:00", "22:00", List.of()), at("2026-12-23T12:00")))
        .isEqualTo(open("22:00", false));
    assertThat(OpenHours.at(week("00:00", "23:59", List.of("sunday")), at("2026-12-23T12:00")))
        .isEqualTo(open("23:59", false));
  }

  private static State open(String closesOn, boolean allHours) {
    return new State(false, closesOn, null, allHours);
  }

  private static State shut(String opens) {
    return new State(true, null, at(opens).toInstant(), false);
  }

  private static ZonedDateTime at(String local) {
    return ZonedDateTime.parse(local + ":00+05:30[Asia/Kolkata]");
  }

  private static List<PharmacyHour> week(String opens, String closes, List<String> closed) {
    List<PharmacyHour> rows = new ArrayList<>();
    for (String day : PharmacyChecks.DAYS) {
      boolean off = closed.contains(day);
      rows.add(
          new PharmacyHour(
              UUID.randomUUID(),
              UUID.randomUUID(),
              day,
              off,
              off ? null : opens,
              off ? null : closes));
    }
    return rows;
  }
}
