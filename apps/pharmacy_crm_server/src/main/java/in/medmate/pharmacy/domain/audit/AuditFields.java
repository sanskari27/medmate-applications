package in.medmate.pharmacy.domain.audit;

import in.medmate.pharmacy.shared.text.Masked;
import java.math.BigDecimal;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.regex.MatchResult;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Decides by field name what the log may hold. A name that is in neither list is hidden, so a new
 * field cannot leak because somebody forgot it. Never add customer health details to a list.
 */
public final class AuditFields {

  public static final String HIDDEN = "Hidden";

  /** The record type of the public medicine catalogue. */
  public static final String PRODUCT = "product";

  public static final String PREP_SHEET = "prep_sheet";

  /** Stored as they are. */
  private static final Set<String> OPEN =
      Set.of(
          // accounts and applications
          "displayName",
          "roles",
          "disabled",
          "locked",
          "lockRequest",
          "suspendedUntil",
          "sessions",
          "codesLeft",
          "createdAt",
          "council",
          "validUntil",
          "proof",
          "reviewStatus",
          // orders, money and riders
          "status",
          "approval",
          "bankChange",
          "amount",
          "riderId",
          "held",
          "owed",
          "method",
          "reference",
          "perOrderRupees",
          "perKmRupees",
          "orderCount",
          "bonusRupees",
          // support, coupons and app sections
          "assigneeId",
          "question",
          "answer",
          "position",
          "published",
          "couponCode",
          "title",
          "discountType",
          "discountValue",
          "maxDiscount",
          "minOrder",
          "startsAt",
          "endsAt",
          "maxRedemptions",
          "maxPerCustomer",
          "pharmacyScope",
          "pharmacyIds",
          "pharmacyId",
          "onHold",
          "active",
          "banner",
          "categoryName",
          "images",
          // opening stock
          "listName",
          "ownerId",
          "productId",
          "batchNo",
          "expiry",
          "qty",
          "free",
          "rate",
          "mrp",
          "gst",
          // reading the log of views
          "person",
          "kind",
          "from",
          "to");

  /** Open only for a {@link #PRODUCT}, because names like "value" can hold anything elsewhere. */
  private static final Set<String> CATALOGUE =
      Set.of(
          "productName",
          "marketerName",
          "marketerAddress",
          "marketingCompany",
          "medicineType",
          "type",
          "introduction",
          "benefits",
          "howToUse",
          "ifMiss",
          "packaging",
          "packagingDetail",
          "packagingType",
          "package",
          "qtyAmount",
          "qtyUnit",
          "qtyRaw",
          "productForm",
          "prescriptionRequired",
          "storage",
          "howItWorks",
          "countryOfOrigin",
          "sourceFile",
          "looselySellable",
          "categories",
          "uses",
          "sideEffects",
          "ingredients",
          "highlights",
          "information",
          "directionsForUse",
          "safety",
          "name",
          "strength",
          "unit",
          "amount",
          "topic",
          "level",
          "detail",
          "label",
          "value",
          "drug",
          "route",
          "severity",
          "otherProduct",
          "interactsWith");

  /** Only the last characters are stored. */
  private static final Set<String> TAIL =
      Set.of("phone", "accountNumber", "panNumber", "pan", "gstin", "registrationNumber");

  /** Codes, not sentences. A batch number may be a long number and must stay whole. */
  private static final Set<String> CODES = Set.of("productId", "batchNo", "images", "banner");

  /** What may stand between the digits of one number, also dashes and invisible characters. */
  private static final String GAP = "[\\s./_(),\\p{Pd}\\p{Cf}-]";

  /** One gap, or a line break, between the parts of a PAN or a vehicle number. */
  private static final String BREAK = "(?:[ \\t]?\\R[ \\t]?|[\\s./\\p{Pd}\\p{Cf}-])";

  /**
   * A full id. It cuts the text in two before anything else is looked for, because a word or a
   * digit beside it can look like the start of a number: "photo 0279c" has the form of a PAN.
   */
  private static final Pattern ID =
      Pattern.compile("\\p{XDigit}{8}(?:-\\p{XDigit}{4}){3}-\\p{XDigit}{12}");

  /**
   * What follows a PAN with a gap. "photo 0279c443" is a word and the start of an id. After five
   * capitals it is a PAN in any case, because a GSTIN goes on there: "29 ABCDE 1234F1C5".
   */
  private static final String PAN_ENDS = "(?![A-Za-z]|\\p{XDigit}{3}(?!\\w))";

  /**
   * "Abcde 1234F1c5" is no start of an id, because an id never has both small letters and capitals.
   * "abcde 1234f1c5" has the form of "photo 0279c443", so it stays as it is.
   */
  private static final String MIXED =
      "(?=[A-Za-z]\\d\\p{XDigit}{2}(?!\\w))(?:[A-Z](?=\\w*[a-z])|[a-z](?=\\w*[A-Z]))";

  /** What staff need to read later: ticket and prescription numbers, dates and amounts. */
  private static final String KEEP =
      "(?i:TKT)[- ]?\\d{10}(?!\\d)"
          + "|(?i:RX)-\\p{XDigit}{8}(?!\\w)"
          + "|(?<!\\d|\\d[./_-])(?:"
          + "(?:0?[1-9]|[12]\\d|3[01])[./-](?:0?[1-9]|1[0-2])[./-](?:19|20)?\\d{2}(?!\\d|[./_-]\\d)"
          + "|(?:19|20)\\d{2}-(?:0[1-9]|1[0-2])-(?:0[1-9]|[12]\\d|3[01])(?!\\d|[./_-]\\d)"
          + "|\\d{1,7}\\.\\d{1,2}(?!\\d|[./_-]\\d|\\s\\d)"
          // 1,20,000.50 or 120,000, but not a phone number that is cut in the same places.
          + "|(?<!\\d[\\s,])(?:\\d{1,2}(?:,\\d{2}){0,2}|\\d{1,3}(?:,\\d{3})?),\\d{3}(?:\\.\\d{1,2})?+"
          + "(?!\\d|[,./_]\\d|\\s\\d|"
          + GAP
          + "{1,3}\\d{4}))";

  /** The letters that start the number of a vehicle, by state. */
  private static final String STATE =
      "(?:A[NPRS]|BR|C[GH]|D[DLN]|G[AJ]|H[PR]|J[HK]|K[AL]|L[AD]|M[HLNPZ]|NL|O[DR]|P[BY]|RJ|SK"
          + "|T[NRSG]|U[KPT]|WB)";

  /** Words that stand between two numbers in a sentence, such as "or 12 may 2026". */
  private static final String WORD =
      "(?:jan|feb|mar|apr|may|jun|jul|aug|sep|oct|nov|dec|of|to|at|in|on|by|for|the|and|or|per"
          + "|am|pm|x|rs|inr|no|mg|ml|kg)";

  /**
   * A UPI id or mail address, a GSTIN, a PAN, a vehicle, passport or voter number, and any run of
   * digits. A driving licence and an Aadhaar number are such a run, with or without gaps. The parts
   * that repeat never go back a step, so a long text cannot fill the stack.
   */
  private static final Pattern NUMBER =
      Pattern.compile(
          "(?<keep>"
              + KEEP
              + ")|(?:\\G|(?<![\\w.+-]))[\\w.+-]++@[\\w.-]*[A-Za-z][\\w-]*"
              + "|\\d{2}[A-Za-z]{5}\\d{4}[A-Za-z][A-Za-z0-9]{3}"
              + "|[A-Za-z]{5}\\d{4}[A-Za-z](?![A-Za-z])"
              + "|(?<![A-Za-z])[A-Z]{5}"
              + BREAK
              + "\\d{4}[A-Za-z](?![A-Za-z])"
              + "|(?<![A-Za-z])[A-Za-z]{5}"
              + BREAK
              + "\\d{4}(?:[A-Za-z]"
              + PAN_ENDS
              + "|"
              + MIXED
              + ")"
              + "|(?<![A-Z])[A-Z]{5}"
              + BREAK
              + "?\\d{4}"
              + BREAK
              + "[A-Z](?![A-Za-z])"
              + "|(?<!\\w)(?i:"
              + STATE
              + "\\d{1,2}[A-Z]{1,3}\\d{4})(?!\\d)"
              + "|(?<!\\w)(?:"
              + STATE
              + BREAK
              + "?\\d{1,2}"
              + BREAK
              + "?[A-Z]{1,3}|(?i:"
              + STATE
              + BREAK
              + "?\\d{1,2}"
              + BREAK
              + "?(?!"
              + WORD
              + "(?![A-Z]))[A-Z]{1,3}))"
              + BREAK
              + "?\\d{4}(?!\\d)"
              + "|(?<!\\w)\\d{2}(?i:BH)\\d{4}[A-Za-z]{1,2}(?!\\w)"
              + "|(?<!\\w)(?:[A-Za-z]{1,3}-?|[A-Z] )\\d{7}(?!\\w)"
              + "|(?<digits>\\d++(?:"
              + GAP
              + "++(?!"
              + KEEP
              + ")\\d++)*+)",
          Pattern.UNICODE_CHARACTER_CLASS);

  private static final Pattern GAPS = Pattern.compile(GAP, Pattern.UNICODE_CHARACTER_CLASS);

  /** Bank account numbers start at this length. */
  private static final int LONG = 8;

  /**
   * A comma or a bracket stands inside a phone number, but also between two numbers of a sentence.
   * So such a group is one number from the length of a phone number on.
   */
  private static final int LONG_IN_PARTS = 10;

  private static final Pattern PART =
      Pattern.compile("\\d(?:[^(),]*\\d)?", Pattern.UNICODE_CHARACTER_CLASS);

  /** A part that is a full number by itself, whatever stands beside it. */
  private static final Pattern WHOLE =
      Pattern.compile("\\d{8}|(?:\\d\\D*+){10}", Pattern.UNICODE_CHARACTER_CLASS);

  AuditFields() {}

  /** The names of the fields whose value is different, in their order. */
  static Set<String> changed(Map<String, Object> before, Map<String, Object> after) {
    Set<String> names = new LinkedHashSet<>(before.keySet());
    names.addAll(after.keySet());
    names.removeIf(name -> same(before.get(name), after.get(name)));
    return names;
  }

  /** The values of the changed fields, ready to store. */
  static Map<String, Object> stored(
      String recordType, Map<String, Object> values, Set<String> changed) {
    Map<String, Object> stored = new LinkedHashMap<>();
    for (String name : changed) {
      if (values.get(name) != null) {
        stored.put(name, value(recordType, name, values.get(name)));
      }
    }
    return stored.isEmpty() ? null : stored;
  }

  /**
   * Staff may type a full number into any text, and a stored row can never be corrected. So a text
   * that could be a number of a person or a bank keeps its last 4 characters. A delivery code or a
   * PIN of 4 digits cannot be told apart from other small numbers and is not found here.
   */
  public static String text(String typed) {
    if (typed == null || typed.isBlank()) {
      return null;
    }
    String whole = typed.trim();
    StringBuilder stored = new StringBuilder();
    Matcher id = ID.matcher(whole);
    int from = 0;
    while (id.find()) {
      stored.append(numbers(whole.substring(from, id.start()))).append(id.group());
      from = id.end();
    }
    return stored.append(numbers(whole.substring(from))).toString();
  }

  private static String numbers(String typed) {
    return NUMBER.matcher(typed).replaceAll(AuditFields::masked);
  }

  private static String masked(MatchResult found) {
    String typed = found.group();
    if (found.group("keep") != null) {
      return typed;
    }
    if (typed.contains("@")) {
      return address(typed);
    }
    if (found.group("digits") == null) {
      return tail(typed, 0);
    }
    if (PART.matcher(typed).results().anyMatch(part -> WHOLE.matcher(part.group()).find())) {
      return PART.matcher(typed).replaceAll(part -> tail(part.group(), LONG));
    }
    return tail(typed, PART.matcher(typed).matches() ? LONG : LONG_IN_PARTS);
  }

  /**
   * The handle of a UPI id names only the bank, so it stays. The domain of a mail address can be
   * the name of a person or a small company, so only its ending stays: "ra•••@•••.in".
   */
  private static String address(String typed) {
    String masked = Masked.upi(typed);
    int dot = typed.lastIndexOf('.');
    int at = masked.indexOf('@') + 1;
    return dot < typed.indexOf('@')
        ? masked
        : masked.substring(0, at) + "•••" + typed.substring(dot);
  }

  private static String tail(String typed, int least) {
    String bare = GAPS.matcher(typed).replaceAll("");
    return bare.length() < least ? typed : Masked.tail(bare);
  }

  private static Object value(String recordType, String name, Object value) {
    if (value instanceof Map<?, ?> fields) {
      Map<String, Object> inner = new LinkedHashMap<>();
      fields.forEach(
          (key, part) -> inner.put(key.toString(), value(recordType, key.toString(), part)));
      return inner;
    }
    if (value instanceof Collection<?> parts) {
      return parts.stream().map(part -> value(recordType, name, part)).toList();
    }
    if (value == null) {
      return null;
    }
    if ("upiId".equals(name)) {
      return Masked.upi(value.toString());
    }
    if (TAIL.contains(name)) {
      return Masked.tail(value.toString());
    }
    if (!OPEN.contains(name) && !(PRODUCT.equals(recordType) && CATALOGUE.contains(name))) {
      return HIDDEN;
    }
    if (value instanceof BigDecimal number) {
      return number.toPlainString();
    }
    if (value instanceof String typed && !CODES.contains(name)) {
      return typed.isBlank() ? typed : text(typed);
    }
    return value instanceof Number || value instanceof Boolean ? value : value.toString();
  }

  private static boolean same(Object left, Object right) {
    if (left instanceof BigDecimal first && right instanceof BigDecimal second) {
      return first.compareTo(second) == 0;
    }
    return Objects.equals(left, right) || empty(left) && empty(right);
  }

  /** A new record often stores an empty list where there was nothing. */
  private static boolean empty(Object value) {
    return value == null
        || "".equals(value)
        || value instanceof Collection<?> parts && parts.isEmpty()
        || value instanceof Map<?, ?> fields && fields.isEmpty();
  }
}
