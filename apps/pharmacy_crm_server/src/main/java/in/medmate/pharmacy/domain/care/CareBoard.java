package in.medmate.pharmacy.domain.care;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

public final class CareBoard {

  public static final ZoneId ZONE = ZoneId.of("Asia/Kolkata");

  CareBoard() {}

  public static List<LocalDate> window(LocalDate today) {
    List<LocalDate> days = new ArrayList<>(7);
    for (int ago = 6; ago >= 0; ago--) {
      days.add(today.minusDays(ago));
    }
    return List.copyOf(days);
  }

  public static LocalDate selected(LocalDate today, String raw) {
    if (raw == null || raw.isBlank()) {
      return today;
    }
    LocalDate day;
    try {
      day = LocalDate.parse(raw.trim());
    } catch (DateTimeParseException ex) {
      throw new Invalid("Date must be yyyy-mm-dd");
    }
    if (day.isBefore(today.minusDays(6)) || day.isAfter(today)) {
      throw new Invalid("Choose a day from this week");
    }
    return day;
  }

  public static String selfName(String displayName) {
    if (displayName == null || displayName.isBlank()) {
      return "You";
    }
    String trimmed = displayName.trim();
    if (trimmed.length() > 80) {
      return trimmed.substring(0, 80);
    }
    return trimmed;
  }

  public static Integer age(Integer stored, LocalDate birthday, LocalDate today) {
    if (stored != null) {
      return stored;
    }
    if (birthday == null || birthday.isAfter(today)) {
      return null;
    }
    return today.getYear()
        - birthday.getYear()
        - (today.getDayOfYear() < birthday.getDayOfYear() ? 1 : 0);
  }

  public static boolean serves(LocalDate day, LocalDate starts, LocalDate ends, String weekdays) {
    if (day.isBefore(starts) || (ends != null && day.isAfter(ends))) {
      return false;
    }
    return weekdays.charAt(day.getDayOfWeek().getValue() - 1) == '1';
  }

  public static LocalDate completeEndsOn(LocalDate starts, LocalDate ends, LocalDate today) {
    if (ends != null && !ends.isAfter(today)) {
      return ends;
    }
    if (starts.isAfter(today)) {
      return starts;
    }
    return today;
  }

  public static Instant runAt(LocalDate day, LocalTime time) {
    return ZonedDateTime.of(day, time, ZONE).toInstant();
  }

  public static int supplyDays(BigDecimal stock, BigDecimal perDose, String weekdays, int times) {
    int bits = 0;
    for (int i = 0; i < weekdays.length(); i++) {
      if (weekdays.charAt(i) == '1') {
        bits++;
      }
    }
    int perWeek = bits * times;
    if (perWeek == 0 || perDose.signum() == 0) {
      return 0;
    }
    BigDecimal doses = stock.divide(perDose, 0, RoundingMode.DOWN);
    return doses
        .multiply(BigDecimal.valueOf(7))
        .divide(BigDecimal.valueOf(perWeek), 0, RoundingMode.DOWN)
        .intValue();
  }

  public static Delta delta(
      String current, String action, BigDecimal perDose, BigDecimal stock, BigDecimal stored) {
    if ("pending".equals(current) && "taken".equals(action)) {
      BigDecimal remove = stock.compareTo(perDose) < 0 ? stock : perDose;
      return new Delta("taken", remove.negate(), remove);
    }
    if ("pending".equals(current) && "skipped".equals(action)) {
      return new Delta("skipped", BigDecimal.ZERO, null);
    }
    if ("taken".equals(current) && "pending".equals(action)) {
      BigDecimal back = stored == null ? BigDecimal.ZERO : stored;
      return new Delta("pending", back, null);
    }
    if ("skipped".equals(current) && "pending".equals(action)) {
      return new Delta("pending", BigDecimal.ZERO, null);
    }
    return null;
  }

  public static String slot(LocalTime time) {
    if (!time.isBefore(LocalTime.of(5, 0)) && time.isBefore(LocalTime.NOON)) {
      return "morning";
    }
    if (!time.isBefore(LocalTime.NOON) && time.isBefore(LocalTime.of(17, 0))) {
      return "afternoon";
    }
    if (!time.isBefore(LocalTime.of(17, 0)) && time.isBefore(LocalTime.of(22, 0))) {
      return "evening";
    }
    return "night";
  }

  public static String plain(BigDecimal number) {
    BigDecimal stripped = number.stripTrailingZeros();
    if (stripped.scale() < 0) {
      stripped = stripped.setScale(0);
    }
    return stripped.toPlainString();
  }

  public static String timeLabel(LocalTime time) {
    int hour = time.getHour();
    int shown = hour % 12;
    if (shown == 0) {
      shown = 12;
    }
    String suffix = hour < 12 ? "am" : "pm";
    return shown + ":" + "%02d".formatted(time.getMinute()) + " " + suffix;
  }

  public record Delta(String status, BigDecimal change, BigDecimal unitsRemoved) {}

  public record Person(UUID id, String name, String relation) {}

  public record DoseRow(
      UUID id,
      UUID medicineId,
      String name,
      BigDecimal amount,
      String unit,
      String food,
      LocalDate day,
      LocalTime time,
      String status) {}

  public record MedicineRow(
      UUID id,
      String name,
      String productId,
      BigDecimal stock,
      BigDecimal perDose,
      String unit,
      String weekdays,
      List<LocalTime> times) {}
}
