package in.medmate.pharmacy.domain.support;

import in.medmate.pharmacy.shared.security.AccountKind;
import in.medmate.pharmacy.shared.security.Principal;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Pattern;

public final class SupportRules {

  public static final int PHOTO_MAX = 2_000_000;

  public static final String FORBIDDEN = "This action is not allowed.";
  public static final String MISSING = "Support case was not found.";
  public static final String FAQ_MISSING = "FAQ was not found.";
  public static final String PHOTO_MISSING = "Photo was not found.";
  public static final String QUESTION_REQUIRED = "Question is required.";
  public static final String QUESTION_LONG = "Question is too long.";
  public static final String ANSWER_REQUIRED = "Answer is required.";
  public static final String ANSWER_LONG = "Answer is too long.";
  public static final String PUBLISHED = "Published is required.";
  public static final String ORDER = "FAQ order is incomplete.";
  public static final String KIND = "Support case kind is not recognised.";
  public static final String CATEGORY = "Category is not recognised.";
  public static final String SUBJECT_REQUIRED = "Subject is required.";
  public static final String SUBJECT_LONG = "Subject is too long.";
  public static final String DETAILS_LONG = "Details are too long.";
  public static final String MESSAGE_REQUIRED = "Message is required.";
  public static final String MESSAGE_LONG = "Message is too long.";
  public static final String RESOLVED = "This chat is already resolved.";
  public static final String PICKED = "This chat has already been picked up.";
  public static final String PHOTO_TYPE = "Photo must be a JPEG, PNG, or WebP.";
  public static final String PHOTO_LARGE = "Photo is too large.";
  public static final String PAGE = "Page is not valid";
  public static final String ORDER_REF = "Order reference is not valid.";
  public static final String BILL_REF = "Bill number is not valid.";

  private static final int QUESTION_MAX = 300;
  private static final int ANSWER_MAX = 4000;
  private static final int SUBJECT_MAX = 140;
  private static final int TEXT_MAX = 4000;
  private static final int DEFAULT_PAGE = 1;
  private static final int DEFAULT_SIZE = 25;
  private static final int MAX_SIZE = 100;
  private static final Pattern REFERENCE = Pattern.compile("^[A-Za-z0-9-]{1,40}$");
  private static final Set<String> PHARMACY =
      Set.of("Billing", "Inventory", "Online store", "Payments", "Account", "Other");
  private static final Set<String> CUSTOMER =
      Set.of("Orders", "Delivery", "Prescriptions", "Payments", "Account", "Other");
  private static final Set<String> RIDER = Set.of("Orders", "Payout", "Account", "Safety", "Other");

  private SupportRules() {}

  public static final class Invalid extends RuntimeException {
    private final boolean conflict;

    public Invalid(String message) {
      this(message, false);
    }

    public Invalid(String message, boolean conflict) {
      super(message);
      this.conflict = conflict;
    }

    public boolean conflict() {
      return conflict;
    }
  }

  public record FaqText(String question, String answer, boolean published) {}

  public record Draft(
      String kind,
      String subject,
      String category,
      String details,
      String orderId,
      String billNumber) {}

  public record Page(int page, int size) {}

  public static boolean readFaqs(Principal principal) {
    if (!audience(principal)) {
      return false;
    }
    return faqEditor(principal) || approvedOwner(principal);
  }

  public static boolean faqEditor(Principal principal) {
    return platform(principal);
  }

  public static boolean desk(Principal principal) {
    return platform(principal);
  }

  public static boolean openCase(Principal principal) {
    if (!audience(principal)) {
      return false;
    }
    if (approvedOwner(principal)) {
      return true;
    }
    return principal.kind() == AccountKind.CUSTOMER || principal.kind() == AccountKind.RIDER;
  }

  public static boolean listCases(Principal principal) {
    if (!audience(principal)) {
      return false;
    }
    return desk(principal) || openCase(principal);
  }

  public static boolean readCase(Principal principal, UUID pharmacyId, UUID openedBy) {
    if (!audience(principal)) {
      return false;
    }
    if (desk(principal)) {
      return true;
    }
    if (approvedOwner(principal)) {
      return pharmacyId != null && pharmacyId.equals(principal.pharmacyId());
    }
    if (principal.kind() == AccountKind.CUSTOMER || principal.kind() == AccountKind.RIDER) {
      return pharmacyId == null && principal.accountId().equals(openedBy);
    }
    return false;
  }

  public static boolean reply(Principal principal, UUID pharmacyId, UUID openedBy) {
    if (!audience(principal) || principal.kind() == AccountKind.ADMIN) {
      return false;
    }
    if (principal.kind() == AccountKind.PLATFORM_STAFF) {
      return principal.subtypes().contains("support");
    }
    return readCase(principal, pharmacyId, openedBy);
  }

  public static boolean claim(Principal principal) {
    if (!audience(principal)) {
      return false;
    }
    return principal.kind() == AccountKind.PLATFORM_STAFF
        && principal.subtypes().contains("support");
  }

  public static boolean approvedOwner(Principal principal) {
    return principal.kind() == AccountKind.PHARMACY_OWNER
        && "approved".equals(principal.verificationStatus())
        && principal.pharmacyId() != null;
  }

  public static FaqText faq(Map<String, Object> body, boolean publishedRequired) {
    if (body == null) {
      throw new Invalid(QUESTION_REQUIRED);
    }
    String question =
        required(body.get("question"), QUESTION_MAX, QUESTION_REQUIRED, QUESTION_LONG);
    String answer = required(body.get("answer"), ANSWER_MAX, ANSWER_REQUIRED, ANSWER_LONG);
    if (!publishedRequired) {
      return new FaqText(question, answer, true);
    }
    Object published = body.get("published");
    if (!(published instanceof Boolean flag)) {
      throw new Invalid(PUBLISHED);
    }
    return new FaqText(question, answer, flag);
  }

  public static List<UUID> order(Map<String, Object> body, List<UUID> existing) {
    if (body == null || !(body.get("ids") instanceof List<?> list)) {
      throw new Invalid(ORDER);
    }
    List<UUID> ids = new ArrayList<>();
    for (Object item : list) {
      if (!(item instanceof String text)) {
        throw new Invalid(ORDER);
      }
      try {
        ids.add(UUID.fromString(text.trim()));
      } catch (IllegalArgumentException exception) {
        throw new Invalid(ORDER);
      }
    }
    if (ids.size() != existing.size() || !new HashSet<>(ids).equals(new HashSet<>(existing))) {
      throw new Invalid(ORDER);
    }
    return ids;
  }

  public static Draft open(Map<String, Object> body, AccountKind kind) {
    if (body == null) {
      throw new Invalid(KIND);
    }
    String kindText = token(body.get("kind"));
    if (!"chat".equals(kindText) && !"ticket".equals(kindText)) {
      throw new Invalid(KIND);
    }
    String subject = required(body.get("subject"), SUBJECT_MAX, SUBJECT_REQUIRED, SUBJECT_LONG);
    String orderId = reference(body, "orderId", ORDER_REF);
    String billNumber = reference(body, "billNumber", BILL_REF);
    if ("chat".equals(kindText)) {
      return new Draft("chat", subject, "Live chat", null, orderId, billNumber);
    }
    String category = token(body.get("category"));
    if (category == null || !categories(kind).contains(category)) {
      throw new Invalid(CATEGORY);
    }
    String details = optionalText(body.get("details"), TEXT_MAX, DETAILS_LONG);
    return new Draft("ticket", subject, category, details, orderId, billNumber);
  }

  public static String caption(Map<String, Object> body, boolean photo) {
    if (body == null || !body.containsKey("text") || body.get("text") == null) {
      return captionText(null, photo);
    }
    if (!(body.get("text") instanceof String text)) {
      throw new Invalid(MESSAGE_REQUIRED);
    }
    return captionText(text, photo);
  }

  public static String captionText(String text, boolean photo) {
    if (text == null) {
      if (!photo) {
        throw new Invalid(MESSAGE_REQUIRED);
      }
      return "";
    }
    String trimmed = text.trim();
    if (trimmed.length() > TEXT_MAX) {
      throw new Invalid(MESSAGE_LONG);
    }
    if (trimmed.isEmpty()) {
      if (!photo) {
        throw new Invalid(MESSAGE_REQUIRED);
      }
      return "";
    }
    return trimmed;
  }

  public static void claimStatus(String status) {
    if (!"waiting".equals(status)) {
      throw new Invalid(PICKED, true);
    }
  }

  public static void writable(String status) {
    if ("resolved".equals(status)) {
      throw new Invalid(RESOLVED, true);
    }
  }

  public static String ticket(long number) {
    return "TKT-" + number;
  }

  public static String imageType(byte[] body) {
    if (body == null || body.length == 0 || body.length > PHOTO_MAX) {
      throw new Invalid(body != null && body.length > PHOTO_MAX ? PHOTO_LARGE : PHOTO_TYPE);
    }
    if (jpeg(body)) {
      return "image/jpeg";
    }
    if (png(body)) {
      return "image/png";
    }
    if (webp(body)) {
      return "image/webp";
    }
    throw new Invalid(PHOTO_TYPE);
  }

  public static Page page(String pageRaw, String sizeRaw) {
    int page = integer(pageRaw, DEFAULT_PAGE);
    int size = integer(sizeRaw, DEFAULT_SIZE);
    long offset = (long) (page - 1) * (long) size;
    if (page < 1 || size < 1 || size > MAX_SIZE || offset > Integer.MAX_VALUE) {
      throw new Invalid(PAGE);
    }
    return new Page(page, size);
  }

  // support:read and support:write do not grant access; pharmacy staff cannot open or read a case.
  private static boolean audience(Principal principal) {
    return principal != null
        && !principal.disabled()
        && principal.kind() != AccountKind.PHARMACY_STAFF;
  }

  private static boolean platform(Principal principal) {
    if (!audience(principal)) {
      return false;
    }
    if (principal.kind() == AccountKind.ADMIN) {
      return true;
    }
    return principal.kind() == AccountKind.PLATFORM_STAFF
        && principal.subtypes().contains("support");
  }

  private static Set<String> categories(AccountKind kind) {
    if (kind == AccountKind.CUSTOMER) {
      return CUSTOMER;
    }
    if (kind == AccountKind.RIDER) {
      return RIDER;
    }
    return PHARMACY;
  }

  private static String reference(Map<String, Object> body, String key, String error) {
    if (!body.containsKey(key) || body.get(key) == null) {
      return null;
    }
    if (!(body.get(key) instanceof String raw)) {
      throw new Invalid(error);
    }
    String trimmed = raw.trim();
    if (trimmed.isEmpty()) {
      return null;
    }
    if (!REFERENCE.matcher(trimmed).matches()) {
      throw new Invalid(error);
    }
    return trimmed;
  }

  private static String required(Object value, int max, String missing, String tooLong) {
    if (!(value instanceof String raw)) {
      throw new Invalid(missing);
    }
    String trimmed = raw.trim();
    if (trimmed.isEmpty()) {
      throw new Invalid(missing);
    }
    if (trimmed.length() > max) {
      throw new Invalid(tooLong);
    }
    return trimmed;
  }

  private static String optionalText(Object value, int max, String tooLong) {
    if (value == null) {
      return null;
    }
    if (!(value instanceof String raw)) {
      throw new Invalid(tooLong);
    }
    String trimmed = raw.trim();
    if (trimmed.isEmpty()) {
      return null;
    }
    if (trimmed.length() > max) {
      throw new Invalid(tooLong);
    }
    return trimmed;
  }

  private static String token(Object value) {
    if (!(value instanceof String raw)) {
      return null;
    }
    String trimmed = raw.trim();
    return trimmed.isEmpty() ? null : trimmed;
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

  private static boolean jpeg(byte[] body) {
    return body.length >= 3
        && (body[0] & 0xff) == 0xff
        && (body[1] & 0xff) == 0xd8
        && (body[2] & 0xff) == 0xff;
  }

  private static boolean png(byte[] body) {
    return body.length >= 8
        && (body[0] & 0xff) == 0x89
        && body[1] == 0x50
        && body[2] == 0x4e
        && body[3] == 0x47
        && body[4] == 0x0d
        && body[5] == 0x0a
        && body[6] == 0x1a
        && body[7] == 0x0a;
  }

  private static boolean webp(byte[] body) {
    return body.length >= 12
        && body[0] == 'R'
        && body[1] == 'I'
        && body[2] == 'F'
        && body[3] == 'F'
        && body[8] == 'W'
        && body[9] == 'E'
        && body[10] == 'B'
        && body[11] == 'P';
  }
}
