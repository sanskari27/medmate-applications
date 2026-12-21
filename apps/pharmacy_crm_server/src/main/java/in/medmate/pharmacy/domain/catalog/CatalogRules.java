package in.medmate.pharmacy.domain.catalog;

import in.medmate.pharmacy.domain.catalog.DrugParts.Fact;
import in.medmate.pharmacy.domain.catalog.DrugParts.Ingredient;
import in.medmate.pharmacy.domain.catalog.DrugParts.Interaction;
import in.medmate.pharmacy.domain.catalog.DrugParts.Question;
import in.medmate.pharmacy.domain.catalog.DrugParts.Safety;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public final class CatalogRules {

  public static final String QUERY = "Query is not valid";
  public static final String FILTER = "Filter is not valid";
  public static final String PAGE = "Page is not valid";
  public static final String PRODUCT = "Product is not valid";
  public static final String IDS = "Product ids are not valid";

  private static final int TEXT = 80;
  public static final int IDS_CAP = 200;
  private static final int CHILD_CAP = 200;
  private static final BigDecimal MONEY_MAX = new BigDecimal("9999999999.99");

  private CatalogRules() {}

  public static final class Invalid extends RuntimeException {
    public Invalid(String message) {
      super(message);
    }
  }

  public enum Kind {
    BOTH,
    DRUG,
    FMCG
  }

  public enum Display {
    ANY,
    MISSING,
    PRESENT
  }

  public enum Rx {
    ANY,
    YES,
    NO
  }

  public record Search(String text, int limit, String pattern) {
    public String exact() {
      return text.toLowerCase(Locale.ROOT);
    }

    public String contains() {
      return "%" + pattern + "%";
    }

    public String prefix() {
      return pattern + "%";
    }
  }

  public record Browse(String category, int page, int size) {}

  public record CategoryQuery(String from, int limit) {}

  public record Listing(
      Kind kind,
      String text,
      String pattern,
      Display display,
      Rx prescription,
      String form,
      String medicineType,
      String fmcgType,
      String marketer,
      int page,
      int size) {

    public boolean drugs() {
      return kind != Kind.FMCG && fmcgType == null;
    }

    public boolean fmcg() {
      return kind != Kind.DRUG && prescription == Rx.ANY && medicineType == null;
    }

    public boolean hasText() {
      return text != null;
    }

    public String exact() {
      return text == null ? "" : text.toLowerCase(Locale.ROOT);
    }

    public String contains() {
      return text == null ? "" : "%" + pattern + "%";
    }

    public String prefix() {
      return text == null ? "" : pattern + "%";
    }

    public String displayToken() {
      return display.name().toLowerCase(Locale.ROOT);
    }

    public String prescriptionToken() {
      return prescription.name().toLowerCase(Locale.ROOT);
    }

    public String formLike() {
      return containsOf(form);
    }

    public String medicineTypeLike() {
      return containsOf(medicineType);
    }

    public String fmcgTypeLike() {
      return containsOf(fmcgType);
    }

    public String marketerLike() {
      return containsOf(marketer);
    }

    private static String containsOf(String raw) {
      if (raw == null) {
        return null;
      }
      return "%" + like(raw) + "%";
    }
  }

  public static Search search(String q, String limit) {
    String text = q == null ? "" : q.trim();
    if (text.length() < 2 || text.length() > TEXT) {
      throw new Invalid(QUERY);
    }
    return new Search(text, limit(limit), like(text));
  }

  public static CategoryQuery categoryQuery(String q, String limit) {
    int cap = limit(limit);
    if (q == null || q.isBlank()) {
      return new CategoryQuery("", cap);
    }
    String text = q.trim();
    if (text.length() > TEXT) {
      throw new Invalid(QUERY);
    }
    return new CategoryQuery(text.toLowerCase(Locale.ROOT), cap);
  }

  public static Browse browse(String category, String page, String size) {
    String text = category == null ? "" : category.trim();
    if (text.length() < 2 || text.length() > TEXT) {
      throw new Invalid(QUERY);
    }
    return new Browse(text, page(page), size(size));
  }

  public static Listing listing(
      String kind,
      String q,
      String displayName,
      String prescription,
      String form,
      String medicineType,
      String fmcgType,
      String marketer,
      String page,
      String size) {
    String text = listQuery(q);
    return new Listing(
        kind(kind),
        text,
        text == null ? "" : like(text),
        display(displayName),
        rx(prescription),
        filterText(form),
        filterText(medicineType),
        filterText(fmcgType),
        filterText(marketer),
        page(page),
        size(size));
  }

  public static List<String> ids(String raw) {
    if (raw == null || raw.isBlank()) {
      throw new Invalid(IDS);
    }
    LinkedHashSet<String> ids = new LinkedHashSet<>();
    for (String part : raw.split(",", -1)) {
      String id = part.trim();
      if (id.isEmpty()) {
        continue;
      }
      if (id.length() > TEXT) {
        throw new Invalid(IDS);
      }
      ids.add(id);
    }
    if (ids.isEmpty() || ids.size() > IDS_CAP) {
      throw new Invalid(IDS);
    }
    return List.copyOf(ids);
  }

  public static String pathId(String raw) {
    if (raw == null) {
      throw new Invalid(PRODUCT);
    }
    String id = raw.trim();
    if (id.isEmpty() || id.length() > TEXT) {
      throw new Invalid(PRODUCT);
    }
    return id;
  }

  public static void same(String pathId, String bodyId) {
    if (!pathId.equals(bodyId)) {
      throw new Invalid(PRODUCT);
    }
  }

  public static String like(String raw) {
    return raw.toLowerCase(Locale.ROOT)
        .replace("\\", "\\\\")
        .replace("%", "\\%")
        .replace("_", "\\_");
  }

  public static DrugDraft drug(Map<String, Object> body) {
    if (body == null) {
      throw new Invalid(PRODUCT);
    }
    String id = id(body);
    return new DrugDraft(
        id,
        required(body, "productName"),
        optional(body, "displayName"),
        optional(body, "marketerName"),
        optional(body, "marketerAddress"),
        optional(body, "medicineType"),
        optional(body, "introduction"),
        optional(body, "benefits"),
        optional(body, "howToUse"),
        optional(body, "ifMiss"),
        optional(body, "packagingDetail"),
        optional(body, "package"),
        packagingType(body),
        optionalBoolean(body, "looselySellable"),
        quantity(body, "qtyAmount"),
        drugUnit(body),
        optional(body, "qtyRaw"),
        optional(body, "productForm"),
        money(body, "mrp"),
        requiredBoolean(body, "prescriptionRequired"),
        optional(body, "storage"),
        optional(body, "howItWorks"),
        optional(body, "countryOfOrigin"),
        optional(body, "sourceFile"),
        strings(body, "categories"),
        strings(body, "uses"),
        strings(body, "sideEffects"),
        strings(body, "images"),
        ingredients(body),
        safety(body),
        facts(body),
        questions(body),
        interactions(body));
  }

  public static FmcgDraft fmcg(Map<String, Object> body) {
    if (body == null) {
      throw new Invalid(PRODUCT);
    }
    return new FmcgDraft(
        id(body),
        required(body, "productName"),
        optional(body, "displayName"),
        optional(body, "marketingCompany"),
        optional(body, "type"),
        optional(body, "packaging"),
        optional(body, "package"),
        packagingType(body),
        optionalBoolean(body, "looselySellable"),
        quantity(body, "qtyAmount"),
        fmcgUnit(body),
        optional(body, "qtyRaw"),
        optional(body, "productForm"),
        money(body, "mrp"),
        optional(body, "information"),
        optional(body, "directionsForUse"),
        optional(body, "countryOfOrigin"),
        optional(body, "marketerName"),
        optional(body, "marketerAddress"),
        optional(body, "sourceFile"),
        strings(body, "categories"),
        strings(body, "highlights"),
        strings(body, "ingredients"),
        strings(body, "benefits"),
        strings(body, "safety"),
        strings(body, "images"));
  }

  private static int limit(String raw) {
    if (raw == null || raw.isBlank()) {
      return 20;
    }
    int value = whole(raw, QUERY);
    if (value < 1) {
      throw new Invalid(QUERY);
    }
    return Math.min(value, 50);
  }

  private static String listQuery(String raw) {
    if (raw == null || raw.isBlank()) {
      return null;
    }
    String text = raw.trim();
    if (text.length() > TEXT) {
      throw new Invalid(QUERY);
    }
    return text;
  }

  private static Kind kind(String raw) {
    if (raw == null || raw.isEmpty()) {
      return Kind.BOTH;
    }
    return switch (raw) {
      case "both" -> Kind.BOTH;
      case "drug" -> Kind.DRUG;
      case "fmcg" -> Kind.FMCG;
      default -> throw new Invalid(FILTER);
    };
  }

  private static Display display(String raw) {
    if (raw == null || raw.isEmpty() || "any".equals(raw)) {
      return Display.ANY;
    }
    return switch (raw) {
      case "missing" -> Display.MISSING;
      case "present" -> Display.PRESENT;
      default -> throw new Invalid(FILTER);
    };
  }

  private static Rx rx(String raw) {
    if (raw == null || raw.isEmpty() || "any".equals(raw)) {
      return Rx.ANY;
    }
    return switch (raw) {
      case "yes" -> Rx.YES;
      case "no" -> Rx.NO;
      default -> throw new Invalid(FILTER);
    };
  }

  private static String filterText(String raw) {
    if (raw == null || raw.isBlank()) {
      return null;
    }
    String text = raw.trim();
    if (text.length() > TEXT) {
      throw new Invalid(FILTER);
    }
    return text;
  }

  private static int page(String raw) {
    if (raw == null) {
      return 1;
    }
    int value = whole(raw, PAGE);
    if (value < 1) {
      throw new Invalid(PAGE);
    }
    return value;
  }

  private static int size(String raw) {
    if (raw == null) {
      return 25;
    }
    int value = whole(raw, PAGE);
    if (value < 1 || value > 100) {
      throw new Invalid(PAGE);
    }
    return value;
  }

  private static int whole(String raw, String message) {
    String text = raw.trim();
    if (!text.matches("[0-9]+")) {
      throw new Invalid(message);
    }
    try {
      return Integer.parseInt(text);
    } catch (NumberFormatException ex) {
      throw new Invalid(message);
    }
  }

  private static String id(Map<String, Object> body) {
    String value = required(body, "productId");
    if (value.length() > TEXT) {
      throw new Invalid(PRODUCT);
    }
    return value;
  }

  private static String required(Map<String, Object> body, String key) {
    String value = optional(body, key);
    if (value == null) {
      throw new Invalid(PRODUCT);
    }
    return value;
  }

  private static String optional(Map<String, Object> body, String key) {
    if (!body.containsKey(key) || body.get(key) == null) {
      return null;
    }
    if (!(body.get(key) instanceof String value)) {
      throw new Invalid(PRODUCT);
    }
    String trimmed = value.trim();
    return trimmed.isEmpty() ? null : trimmed;
  }

  private static boolean requiredBoolean(Map<String, Object> body, String key) {
    if (!body.containsKey(key) || !(body.get(key) instanceof Boolean value)) {
      throw new Invalid(PRODUCT);
    }
    return value;
  }

  private static boolean optionalBoolean(Map<String, Object> body, String key) {
    if (!body.containsKey(key) || body.get(key) == null) {
      return false;
    }
    if (!(body.get(key) instanceof Boolean value)) {
      throw new Invalid(PRODUCT);
    }
    return value;
  }

  private static PackagingType packagingType(Map<String, Object> body) {
    String raw = optional(body, "packagingType");
    if (raw == null) {
      return null;
    }
    PackagingType value = PackagingType.parse(raw);
    if (value == null) {
      throw new Invalid(PRODUCT);
    }
    return value;
  }

  private static QuantityUnit drugUnit(Map<String, Object> body) {
    QuantityUnit unit = unit(body);
    if (unit != null && !unit.drug()) {
      throw new Invalid(PRODUCT);
    }
    return unit;
  }

  private static QuantityUnit fmcgUnit(Map<String, Object> body) {
    return unit(body);
  }

  private static QuantityUnit unit(Map<String, Object> body) {
    String raw = optional(body, "qtyUnit");
    if (raw == null) {
      return null;
    }
    QuantityUnit unit = QuantityUnit.parse(raw);
    if (unit == null) {
      throw new Invalid(PRODUCT);
    }
    return unit;
  }

  private static BigDecimal money(Map<String, Object> body, String key) {
    BigDecimal decimal = quantity(body, key);
    if (decimal == null) {
      return null;
    }
    try {
      decimal = decimal.setScale(2, RoundingMode.UNNECESSARY);
    } catch (ArithmeticException ex) {
      throw new Invalid(PRODUCT);
    }
    if (decimal.abs().compareTo(MONEY_MAX) > 0) {
      throw new Invalid(PRODUCT);
    }
    return decimal;
  }

  private static BigDecimal quantity(Map<String, Object> body, String key) {
    if (!body.containsKey(key) || body.get(key) == null) {
      return null;
    }
    if (!(body.get(key) instanceof Number number)) {
      throw new Invalid(PRODUCT);
    }
    return new BigDecimal(number.toString());
  }

  private static List<String> strings(Map<String, Object> body, String key) {
    List<String> values = new ArrayList<>();
    for (Object item : array(body, key)) {
      if (!(item instanceof String text) || text.isBlank()) {
        throw new Invalid(PRODUCT);
      }
      values.add(text.trim());
    }
    return List.copyOf(values);
  }

  private static List<Ingredient> ingredients(Map<String, Object> body) {
    List<Ingredient> values = new ArrayList<>();
    for (Map<String, Object> item : objects(body, "ingredients")) {
      values.add(
          new Ingredient(
              required(item, "name"),
              optional(item, "strength"),
              quantity(item, "amount"),
              optional(item, "unit")));
    }
    return List.copyOf(values);
  }

  private static List<Safety> safety(Map<String, Object> body) {
    List<Safety> values = new ArrayList<>();
    for (Map<String, Object> item : objects(body, "safety")) {
      values.add(
          new Safety(required(item, "topic"), optional(item, "level"), optional(item, "detail")));
    }
    return List.copyOf(values);
  }

  private static List<Fact> facts(Map<String, Object> body) {
    List<Fact> values = new ArrayList<>();
    for (Map<String, Object> item : objects(body, "facts")) {
      values.add(new Fact(required(item, "label"), optional(item, "value")));
    }
    return List.copyOf(values);
  }

  private static List<Question> questions(Map<String, Object> body) {
    List<Question> values = new ArrayList<>();
    for (Map<String, Object> item : objects(body, "questions")) {
      values.add(new Question(required(item, "question"), optional(item, "answer")));
    }
    return List.copyOf(values);
  }

  private static List<Interaction> interactions(Map<String, Object> body) {
    List<Interaction> values = new ArrayList<>();
    for (Map<String, Object> item : objects(body, "interactions")) {
      values.add(
          new Interaction(
              optional(item, "drug"),
              optional(item, "route"),
              optional(item, "severity"),
              optional(item, "otherProduct"),
              optional(item, "interactsWith"),
              optional(item, "detail")));
    }
    return List.copyOf(values);
  }

  private static List<?> array(Map<String, Object> body, String key) {
    if (!body.containsKey(key) || body.get(key) == null) {
      return List.of();
    }
    if (!(body.get(key) instanceof List<?> items) || items.size() > CHILD_CAP) {
      throw new Invalid(PRODUCT);
    }
    return items;
  }

  private static List<Map<String, Object>> objects(Map<String, Object> body, String key) {
    List<Map<String, Object>> values = new ArrayList<>();
    for (Object item : array(body, key)) {
      if (!(item instanceof Map<?, ?> map)) {
        throw new Invalid(PRODUCT);
      }
      Map<String, Object> typed = new LinkedHashMap<>();
      for (Map.Entry<?, ?> entry : map.entrySet()) {
        if (!(entry.getKey() instanceof String name)) {
          throw new Invalid(PRODUCT);
        }
        typed.put(name, entry.getValue());
      }
      values.add(typed);
    }
    return values;
  }
}
