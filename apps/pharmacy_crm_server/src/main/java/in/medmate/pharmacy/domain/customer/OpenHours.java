package in.medmate.pharmacy.domain.customer;

import in.medmate.pharmacy.domain.identity.PharmacyHour;
import java.time.Instant;
import java.time.LocalTime;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public final class OpenHours {

  private static final DateTimeFormatter CLOCK = DateTimeFormatter.ofPattern("HH:mm");
  private static final String DAY_START = "00:00";
  private static final String DAY_END = "23:59";

  OpenHours() {}

  /** {@code opensAt} is the next opening of a closed shop, or null when no day opens. */
  public record State(boolean closed, String closesOn, Instant opensAt, boolean allHours) {}

  public static State at(List<PharmacyHour> week, ZonedDateTime now) {
    // Hours are optional on the outlet form, so a shop without them is not treated as closed.
    if (week.isEmpty()) {
      return new State(false, null, null, false);
    }
    Map<String, PharmacyHour> days = new HashMap<>();
    for (PharmacyHour row : week) {
      if (!row.isClosed()) {
        days.put(row.getDay(), row);
      }
    }
    PharmacyHour today = days.get(day(now));
    if (today != null && open(today, now.format(CLOCK))) {
      boolean allHours = days.size() == 7 && days.values().stream().allMatch(OpenHours::fullDay);
      return new State(false, allHours ? null : today.getClosesAt(), null, allHours);
    }
    for (int ahead = 0; ahead <= 7; ahead++) {
      ZonedDateTime date = now.plusDays(ahead);
      PharmacyHour row = days.get(day(date));
      if (row == null) {
        continue;
      }
      ZonedDateTime opens = date.with(LocalTime.parse(row.getOpensAt()));
      if (opens.isAfter(now)) {
        return new State(true, null, opens.toInstant(), false);
      }
    }
    return new State(true, null, null, false);
  }

  private static boolean open(PharmacyHour row, String clock) {
    // 23:59 is the latest close the form accepts, so it means the end of the day.
    return row.getOpensAt().compareTo(clock) <= 0
        && (clock.compareTo(row.getClosesAt()) < 0 || DAY_END.equals(row.getClosesAt()));
  }

  private static boolean fullDay(PharmacyHour row) {
    return DAY_START.equals(row.getOpensAt()) && DAY_END.equals(row.getClosesAt());
  }

  private static String day(ZonedDateTime date) {
    return date.getDayOfWeek().name().toLowerCase(Locale.ROOT);
  }
}
