package in.medmate.pharmacy.domain.leads;

import in.medmate.pharmacy.shared.security.AccountKind;
import in.medmate.pharmacy.shared.security.Principal;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

public final class LeadRules {

  public static final String LEAD = "Lead is not valid";
  public static final String PAGE = "Page is not valid";
  public static final String STATUS = "Status is not valid";
  public static final String SITE = "Site is not valid";
  public static final String FORM = "Form is not valid";
  public static final String FORBIDDEN = "This action is not allowed.";
  public static final String MISSING = "Lead was not found";
  public static final String RATE = "Too many leads were sent.";

  private static final int TEXT = 200;
  private static final int LONG_TEXT = 2000;
  private static final int DEFAULT_PAGE = 1;
  private static final int DEFAULT_SIZE = 25;
  private static final int MAX_SIZE = 100;
  private static final Set<String> SITES = Set.of("nammamedmate", "medmatepharmacy");
  private static final Set<String> TYPES =
      Set.of("contact", "demo", "early-access", "pharmacy-partner");
  private static final Set<String> STATUSES = Set.of("new", "contacted");
  private static final Pattern EMAIL = Pattern.compile("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$");
  private static final Pattern PHONE = Pattern.compile("^[6-9][0-9]{9}$");

  private LeadRules() {}

  public static final class Invalid extends RuntimeException {
    public Invalid(String message) {
      super(message);
    }
  }

  public record Draft(
      String site,
      String type,
      String name,
      String phone,
      String email,
      String pharmacyName,
      String cityPincode,
      String area,
      String city,
      String preferredTime,
      String monthlySales,
      String subject,
      String message,
      String source,
      String notes,
      String plan,
      Boolean consent) {}

  public record Page(int page, int size, int offset) {}

  public static Draft parse(Map<String, Object> body) {
    if (body == null) {
      throw new Invalid(LEAD);
    }
    if (dropped(body.get("companyWebsite"))) {
      return null;
    }
    String site = token(body, "site", SITES);
    String type = token(body, "type", TYPES);
    String name = text(body, "name", TEXT);
    if (name == null) {
      throw new Invalid(LEAD);
    }
    String email = text(body, "email", TEXT);
    if (email != null && !EMAIL.matcher(email).matches()) {
      throw new Invalid(LEAD);
    }
    Draft draft =
        new Draft(
            site,
            type,
            name,
            text(body, "phone", TEXT),
            email,
            text(body, "pharmacyName", TEXT),
            text(body, "cityPincode", TEXT),
            text(body, "area", TEXT),
            text(body, "city", TEXT),
            text(body, "preferredTime", TEXT),
            text(body, "monthlySales", TEXT),
            text(body, "subject", TEXT),
            text(body, "message", LONG_TEXT),
            text(body, "source", TEXT),
            text(body, "notes", LONG_TEXT),
            text(body, "plan", TEXT),
            consent(body));
    requireForm(draft);
    return draft;
  }

  public static String nextStatus(Map<String, Object> body) {
    if (body == null) {
      throw new Invalid(STATUS);
    }
    Object value = body.get("status");
    if (!(value instanceof String raw)) {
      throw new Invalid(STATUS);
    }
    String trimmed = raw.trim();
    if (!trimmed.equals("new") && !trimmed.equals("contacted")) {
      throw new Invalid(STATUS);
    }
    return trimmed;
  }

  public static String filterStatus(String raw) {
    return closed(raw, STATUSES, STATUS);
  }

  public static String filterSite(String raw) {
    return closed(raw, SITES, SITE);
  }

  public static String filterForm(String raw) {
    return closed(raw, TYPES, FORM);
  }

  public static Page page(String pageRaw, String sizeRaw) {
    int page = integer(pageRaw, DEFAULT_PAGE);
    int size = integer(sizeRaw, DEFAULT_SIZE);
    long offset = (long) (page - 1) * (long) size;
    if (page < 1 || size < 1 || size > MAX_SIZE || offset > Integer.MAX_VALUE) {
      throw new Invalid(PAGE);
    }
    return new Page(page, size, (int) offset);
  }

  public static boolean staff(Principal principal) {
    if (principal == null) {
      return false;
    }
    if (principal.kind() == AccountKind.ADMIN) {
      return true;
    }
    return principal.kind() == AccountKind.PLATFORM_STAFF
        && principal.subtypes().contains("support");
  }

  private static void requireForm(Draft draft) {
    switch (draft.site() + "|" + draft.type()) {
      case "nammamedmate|contact" -> {
        require(draft.email());
        require(draft.subject());
        require(draft.message());
      }
      case "nammamedmate|demo" -> {
        require(draft.phone());
        require(draft.pharmacyName());
        require(draft.cityPincode());
        require(draft.preferredTime());
      }
      case "nammamedmate|early-access" -> {
        require(draft.phone());
        require(draft.pharmacyName());
        require(draft.cityPincode());
        require(draft.monthlySales());
      }
      case "medmatepharmacy|contact" -> {
        require(draft.phone());
        require(draft.subject());
        require(draft.message());
      }
      case "medmatepharmacy|pharmacy-partner" -> {
        require(draft.phone());
        require(draft.pharmacyName());
        require(draft.area());
        require(draft.city());
        require(draft.plan());
        require(draft.preferredTime());
      }
      default -> throw new Invalid(LEAD);
    }
    if ("medmatepharmacy".equals(draft.site())
        && (!PHONE.matcher(draft.phone()).matches() || !Boolean.TRUE.equals(draft.consent()))) {
      throw new Invalid(LEAD);
    }
  }

  private static void require(String value) {
    if (value == null) {
      throw new Invalid(LEAD);
    }
  }

  private static boolean dropped(Object value) {
    if (value == null) {
      return false;
    }
    if (value instanceof String text) {
      return !text.trim().isEmpty();
    }
    return true;
  }

  private static String token(Map<String, Object> body, String key, Set<String> allowed) {
    String value = text(body, key, TEXT);
    if (value == null || !allowed.contains(value)) {
      throw new Invalid(LEAD);
    }
    return value;
  }

  private static String text(Map<String, Object> body, String key, int max) {
    Object value = body.get(key);
    if (value == null) {
      return null;
    }
    if (!(value instanceof String raw)) {
      throw new Invalid(LEAD);
    }
    String trimmed = raw.trim();
    if (trimmed.length() > max) {
      throw new Invalid(LEAD);
    }
    return trimmed.isEmpty() ? null : trimmed;
  }

  private static Boolean consent(Map<String, Object> body) {
    Object value = body.get("consent");
    if (value == null) {
      return null;
    }
    if (value instanceof Boolean flag) {
      return flag;
    }
    throw new Invalid(LEAD);
  }

  private static String closed(String raw, Set<String> allowed, String error) {
    if (raw == null || raw.isBlank()) {
      return null;
    }
    String trimmed = raw.trim();
    if (!allowed.contains(trimmed)) {
      throw new Invalid(error);
    }
    return trimmed;
  }

  private static int integer(String raw, int fallback) {
    if (raw == null || raw.isBlank()) {
      return fallback;
    }
    try {
      return Integer.parseInt(raw.trim());
    } catch (NumberFormatException exception) {
      throw new Invalid(PAGE);
    }
  }
}
