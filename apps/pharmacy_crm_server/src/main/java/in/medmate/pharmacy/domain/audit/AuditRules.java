package in.medmate.pharmacy.domain.audit;

import java.time.DateTimeException;
import java.time.LocalDate;
import java.util.Set;

/** The filters of the audit log. A read always names its days, so that a large log stays fast. */
public final class AuditRules {

  public static final int MAX_DAYS = 92;
  public static final Set<String> MARKS = Set.of("single_admin", "urgent", "bulk", "system");
  public static final int REASON_MAX = 500;

  public static final class Invalid extends RuntimeException {
    Invalid(String message) {
      super(message);
    }
  }

  /** Both days belong to the range. */
  public record Days(LocalDate from, LocalDate to) {}

  AuditRules() {}

  public static Days days(String from, String to) {
    LocalDate first = day(from);
    LocalDate last = day(to);
    if (last.isBefore(first)) {
      throw new Invalid("The last day is before the first day.");
    }
    if (first.plusDays(MAX_DAYS).compareTo(last) <= 0) {
      throw new Invalid("Choose at most " + MAX_DAYS + " days.");
    }
    return new Days(first, last);
  }

  /** An empty text turns the filter off. */
  public static String filter(String raw) {
    return raw == null ? "" : raw.trim();
  }

  public static String mark(String raw) {
    String mark = filter(raw);
    if (!mark.isEmpty() && !MARKS.contains(mark)) {
      throw new Invalid("Mark is not recognised.");
    }
    return mark;
  }

  /** Text that finds a name which contains it. The query escapes with a backslash. */
  public static String like(String filter) {
    return "%" + filter.toLowerCase().replaceAll("[\\\\%_]", "\\\\$0") + "%";
  }

  /** Why somebody needs to see a full number. */
  public static String reason(String raw) {
    String reason = filter(raw);
    if (reason.isEmpty()) {
      throw new Invalid("A reason is required.");
    }
    if (reason.length() > REASON_MAX) {
      throw new Invalid("The reason is longer than " + REASON_MAX + " characters.");
    }
    return reason;
  }

  private static LocalDate day(String raw) {
    try {
      return LocalDate.parse(filter(raw));
    } catch (DateTimeException exception) {
      throw new Invalid("Choose the first and the last day.");
    }
  }
}
