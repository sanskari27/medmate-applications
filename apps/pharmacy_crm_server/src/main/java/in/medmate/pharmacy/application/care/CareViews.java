package in.medmate.pharmacy.application.care;

import in.medmate.pharmacy.domain.care.CareBoard;
import in.medmate.pharmacy.domain.care.CareBoard.DoseRow;
import in.medmate.pharmacy.domain.care.CareBoard.MedicineRow;
import in.medmate.pharmacy.domain.care.CareBoard.Person;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

public final class CareViews {

  private static final DateTimeFormatter WEEKDAY =
      DateTimeFormatter.ofPattern("EEE", Locale.ENGLISH);
  private static final DateTimeFormatter CLOCK = DateTimeFormatter.ofPattern("HH:mm");
  private static final List<String> SLOTS = List.of("morning", "afternoon", "evening", "night");
  private static final List<String> DAY_NAMES =
      List.of("Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun");
  private static final BigDecimal HALF = new BigDecimal("0.5");
  private static final BigDecimal ONE = BigDecimal.ONE;

  CareViews() {}

  public static Board present(
      LocalDate today,
      LocalDate selected,
      Instant now,
      UUID memberId,
      List<Person> people,
      List<DoseRow> doses,
      List<MedicineRow> medicines,
      UUID prescriptionId) {
    Map<LocalDate, List<DoseRow>> byDay = new HashMap<>();
    for (LocalDate day : CareBoard.window(today)) {
      byDay.put(day, new ArrayList<>());
    }
    for (DoseRow dose : doses) {
      byDay.get(dose.day()).add(dose);
    }
    List<DoseRow> todayDoses = byDay.get(today);
    List<DoseRow> selectedDoses = byDay.get(selected);
    int taken = countTaken(todayDoses);
    DoseRow next = earliest(todayDoses, dose -> "pending".equals(dose.status()));
    LocalTime nowTime = LocalTime.ofInstant(now, CareBoard.ZONE);
    UUID dueId = null;
    if (selected.equals(today)) {
      DoseRow due =
          earliest(
              todayDoses, dose -> "pending".equals(dose.status()) && !dose.time().isAfter(nowTime));
      if (due != null) {
        dueId = due.id();
      }
    }
    List<WeekDay> week = new ArrayList<>();
    for (LocalDate day : CareBoard.window(today)) {
      List<DoseRow> rows = byDay.get(day);
      int dayTaken = countTaken(rows);
      week.add(
          new WeekDay(
              day.toString(),
              WEEKDAY.format(day),
              day.getDayOfMonth(),
              complete(rows),
              day.equals(today),
              day.equals(selected),
              percent(dayTaken, rows.size()),
              rows.size()));
    }
    List<Group> groups = new ArrayList<>();
    for (String name : SLOTS) {
      List<DoseRow> rows = new ArrayList<>();
      for (DoseRow dose : selectedDoses) {
        if (name.equals(CareBoard.slot(dose.time()))) {
          rows.add(dose);
        }
      }
      if (rows.isEmpty()) {
        continue;
      }
      rows.sort(Comparator.comparing(DoseRow::time).thenComparing(DoseRow::id));
      List<DoseView> views = new ArrayList<>();
      for (DoseRow dose : rows) {
        views.add(
            new DoseView(
                dose.id(),
                dose.medicineId(),
                dose.name(),
                detail(dose.amount(), dose.unit(), dose.food()),
                CLOCK.format(dose.time()),
                CareBoard.timeLabel(dose.time()),
                dose.status(),
                dose.id().equals(dueId)));
      }
      groups.add(new Group(name, countTaken(rows), rows.size(), List.copyOf(views)));
    }
    List<MedicineCard> cards = new ArrayList<>();
    MedicineRow low = null;
    int lowDays = 0;
    for (MedicineRow medicine : medicines) {
      int days =
          CareBoard.supplyDays(
              medicine.stock(), medicine.perDose(), medicine.weekdays(), medicine.times().size());
      cards.add(
          new MedicineCard(
              medicine.id(),
              medicine.name(),
              summary(medicine),
              stockLine(medicine.stock(), days),
              medicine.productId()));
      if (days <= 7 && (low == null || lower(medicine, days, low, lowDays))) {
        low = medicine;
        lowDays = days;
      }
    }
    cards.sort(Comparator.comparing(MedicineCard::name).thenComparing(MedicineCard::id));
    LowStock lowStock = null;
    if (low != null) {
      lowStock =
          new LowStock(
              low.id(),
              low.productId(),
              low.name() + " · " + CareBoard.plain(low.stock()) + " left",
              "About " + lowDays + " days of supply");
    }
    return new Board(
        selected.toString(),
        today.toString(),
        memberId,
        people,
        new Progress(
            taken,
            todayDoses.size(),
            percent(taken, todayDoses.size()),
            next == null ? null : next.name() + " · " + CareBoard.timeLabel(next.time())),
        List.copyOf(week),
        lowStock,
        List.copyOf(groups),
        List.copyOf(cards),
        prescriptionId);
  }

  private static boolean lower(MedicineRow candidate, int days, MedicineRow best, int bestDays) {
    if (days != bestDays) {
      return days < bestDays;
    }
    int byStock = candidate.stock().compareTo(best.stock());
    if (byStock != 0) {
      return byStock < 0;
    }
    return candidate.name().compareTo(best.name()) < 0;
  }

  private static DoseRow earliest(List<DoseRow> doses, java.util.function.Predicate<DoseRow> test) {
    DoseRow best = null;
    for (DoseRow dose : doses) {
      if (!test.test(dose)) {
        continue;
      }
      if (best == null
          || dose.time().isBefore(best.time())
          || (dose.time().equals(best.time()) && dose.id().compareTo(best.id()) < 0)) {
        best = dose;
      }
    }
    return best;
  }

  private static int countTaken(List<DoseRow> doses) {
    int taken = 0;
    for (DoseRow dose : doses) {
      if ("taken".equals(dose.status())) {
        taken++;
      }
    }
    return taken;
  }

  private static boolean complete(List<DoseRow> doses) {
    if (doses.isEmpty()) {
      return false;
    }
    for (DoseRow dose : doses) {
      if (!"taken".equals(dose.status())) {
        return false;
      }
    }
    return true;
  }

  private static int percent(int taken, int total) {
    if (total == 0) {
      return 0;
    }
    return taken * 100 / total;
  }

  private static String summary(MedicineRow medicine) {
    return detail(medicine.perDose(), medicine.unit(), null)
        + " · "
        + times(medicine.times())
        + " · "
        + cadence(medicine.weekdays());
  }

  private static String detail(BigDecimal amount, String unit, String food) {
    String text = amountText(amount) + " " + unitText(amount, unit);
    if (food == null) {
      return text;
    }
    return text + " · " + foodText(food);
  }

  private static String amountText(BigDecimal amount) {
    BigDecimal stripped = new BigDecimal(CareBoard.plain(amount));
    if (stripped.compareTo(HALF) == 0) {
      return "½";
    }
    return CareBoard.plain(amount);
  }

  private static String unitText(BigDecimal amount, String unit) {
    if ("ml".equals(unit) || amount.compareTo(ONE) <= 0) {
      return unit;
    }
    return unit + "s";
  }

  private static String foodText(String food) {
    if ("before".equals(food)) {
      return "before food";
    }
    if ("after".equals(food)) {
      return "after food";
    }
    return "any time";
  }

  private static String times(List<LocalTime> times) {
    StringBuilder text = new StringBuilder();
    for (LocalTime time : times) {
      if (!text.isEmpty()) {
        text.append(", ");
      }
      text.append(CareBoard.timeLabel(time));
    }
    return text.toString();
  }

  private static String cadence(String weekdays) {
    if ("1111111".equals(weekdays)) {
      return "Every day";
    }
    StringBuilder text = new StringBuilder();
    for (int i = 0; i < 7; i++) {
      if (weekdays.charAt(i) == '1') {
        if (!text.isEmpty()) {
          text.append(", ");
        }
        text.append(DAY_NAMES.get(i));
      }
    }
    return text.toString();
  }

  private static String stockLine(BigDecimal stock, int days) {
    String line = CareBoard.plain(stock) + " left · about " + days + " days";
    if (days <= 7) {
      return line + " · refill soon";
    }
    return line;
  }

  public record Progress(int taken, int total, int percent, String next) {}

  public record WeekDay(
      String date,
      String weekday,
      int day,
      boolean complete,
      boolean today,
      boolean selected,
      int percent,
      int total) {}

  public record DoseView(
      UUID id,
      UUID medicineId,
      String name,
      String detail,
      String time,
      String timeLabel,
      String status,
      boolean due) {}

  public record Group(String slot, int taken, int total, List<DoseView> doses) {}

  public record MedicineCard(
      UUID id, String name, String summary, String stockLine, String productId) {}

  public record LowStock(UUID medicineId, String productId, String title, String detail) {}

  public record Board(
      String date,
      String today,
      UUID memberId,
      List<Person> people,
      Progress progress,
      List<WeekDay> week,
      LowStock lowStock,
      List<Group> groups,
      List<MedicineCard> medicines,
      UUID prescriptionId) {}
}
