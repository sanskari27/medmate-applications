package in.medmate.pharmacy.domain.prep;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.YearMonth;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

public final class PrepRules {

  public static final int MAX_LINES = 2000;
  public static final String NOT_RECEIPT = "This file is not a goods receipt.";
  public static final String DENIED = "This action is not allowed.";
  public static final String MISSING = "List was not found";
  public static final String NAME_TAKEN = "List name already exists";
  public static final String NAME_REQUIRED = "Name is required";
  public static final String NAME_LONG = "Name is too long";
  public static final String LINES_INVALID = "Lines are not valid";
  public static final String TOO_MANY = "A list can hold 2000 rows";
  public static final String DUPLICATE = "This product and batch is already on the list";
  public static final String EMPTY = "Add at least one row";
  public static final String CATALOG_DOWN = "Medicine catalog is unavailable";
  public static final String PRODUCT_MISSING = "Product was not found";
  public static final String AMBIGUOUS = "Product id is ambiguous";
  public static final String PRODUCT = "Product is required";
  public static final String PRODUCT_NAME = "Product name is required";
  public static final String BATCH = "Batch number is not valid";
  public static final String BATCH_REQUIRED = "Batch number is required";
  public static final String EXPIRY = "Expiry is not valid";
  public static final String QTY = "Quantity must be a whole number";
  public static final String UNITS = "Add at least one unit";
  public static final String RATE = "Rate is not valid";
  public static final String MRP = "MRP is not valid";
  public static final String GST = "GST percent is not recognised";
  public static final String PACK = "Tablets per strip must be from 2 to 999";

  private static final int NAME_MAX = 80;
  private static final int PRODUCT_MAX = 80;
  private static final int PRODUCT_NAME_MAX = 300;
  private static final int BATCH_MAX = 40;
  private static final int FILE_MAX = 60;
  private static final BigDecimal MAX_MONEY = new BigDecimal("9999999999.99");
  private static final Set<Integer> SLABS = Set.of(0, 5, 12, 18);

  public static final class Invalid extends RuntimeException {
    public Invalid(String message) {
      super(message);
    }
  }

  public record Line(
      String productId,
      String productName,
      String batchNo,
      String expiry,
      Integer qty,
      Integer free,
      BigDecimal rate,
      BigDecimal mrp,
      Integer gst,
      Boolean sellLoose,
      Integer unitsPerPack) {

    public Line(
        String productId,
        String productName,
        String batchNo,
        String expiry,
        Integer qty,
        Integer free,
        BigDecimal rate,
        BigDecimal mrp,
        Integer gst) {
      this(productId, productName, batchNo, expiry, qty, free, rate, mrp, gst, null, null);
    }
  }

  public record CsvRow(
      String productId,
      String name,
      String batchNo,
      String expiry,
      int qty,
      int free,
      BigDecimal rate,
      String mrp,
      Integer gst,
      boolean sellLoose,
      Integer unitsPerPack) {

    public CsvRow(
        String productId,
        String name,
        String batchNo,
        String expiry,
        int qty,
        int free,
        BigDecimal rate,
        String mrp,
        Integer gst) {
      this(productId, name, batchNo, expiry, qty, free, rate, mrp, gst, false, null);
    }
  }

  PrepRules() {}

  public static String name(Map<String, Object> fields) {
    if (fields == null) {
      throw new Invalid(NAME_REQUIRED);
    }
    Object value = fields.get("name");
    if (!(value instanceof String raw)) {
      throw new Invalid(NAME_REQUIRED);
    }
    String trimmed = raw.trim();
    if (trimmed.isEmpty()) {
      throw new Invalid(NAME_REQUIRED);
    }
    if (trimmed.length() > NAME_MAX) {
      throw new Invalid(NAME_LONG);
    }
    return trimmed;
  }

  public static String nameKey(String name) {
    return name.toLowerCase(Locale.ROOT);
  }

  public static List<Line> lines(Object value) {
    if (!(value instanceof List<?> rows)) {
      throw new Invalid(LINES_INVALID);
    }
    if (rows.size() > MAX_LINES) {
      throw new Invalid(TOO_MANY);
    }
    List<Line> parsed = new ArrayList<>();
    Map<String, Set<String>> seen = new HashMap<>();
    int number = 1;
    for (Object item : rows) {
      if (!(item instanceof Map<?, ?> fields)) {
        throw new Invalid(LINES_INVALID);
      }
      Line line = line(number, fields);
      Set<String> batches = seen.computeIfAbsent(line.productId(), id -> new HashSet<>());
      if (!batches.add(line.batchNo())) {
        throw new Invalid(DUPLICATE);
      }
      parsed.add(line);
      number++;
    }
    return List.copyOf(parsed);
  }

  public static void ready(List<Line> lines) {
    if (lines.isEmpty()) {
      throw new Invalid(EMPTY);
    }
    int number = 1;
    for (Line line : lines) {
      if (line.batchNo().isEmpty()) {
        throw new Invalid(row(number, BATCH_REQUIRED));
      }
      if (line.expiry() == null) {
        throw new Invalid(row(number, EXPIRY));
      }
      if (line.qty() == null || line.free() == null) {
        throw new Invalid(row(number, QTY));
      }
      if (line.qty() == 0 && line.free() == 0) {
        throw new Invalid(row(number, UNITS));
      }
      if (line.rate() == null) {
        throw new Invalid(row(number, RATE));
      }
      if (line.mrp() == null) {
        throw new Invalid(row(number, MRP));
      }
      if (line.gst() == null) {
        throw new Invalid(row(number, GST));
      }
      if (Boolean.TRUE.equals(line.sellLoose())) {
        if (line.unitsPerPack() == null || line.unitsPerPack() < 2 || line.unitsPerPack() > 999) {
          throw new Invalid(row(number, PACK));
        }
      } else if (line.unitsPerPack() != null) {
        throw new Invalid(row(number, PACK));
      }
      number++;
    }
  }

  public static String catalogName(String productName, String displayName, String productId) {
    if (productName != null && !productName.isBlank()) {
      return productName.trim();
    }
    if (displayName != null && !displayName.isBlank()) {
      return displayName.trim();
    }
    return productId;
  }

  public static String fileName(String name) {
    String slug = name.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]+", "-");
    slug = slug.replaceAll("^-+", "").replaceAll("-+$", "");
    if (slug.length() > FILE_MAX) {
      slug = slug.substring(0, FILE_MAX).replaceAll("-+$", "");
    }
    if (slug.isEmpty()) {
      return "inventory.csv";
    }
    return slug + ".csv";
  }

  public static String money(BigDecimal amount) {
    return amount.setScale(2, RoundingMode.UNNECESSARY).toPlainString();
  }

  public static String row(int number, String message) {
    return "Row " + number + ": " + message;
  }

  public static String csv(List<CsvRow> rows) {
    StringBuilder out = new StringBuilder();
    out.append("# ").append(NOT_RECEIPT).append('\n');
    out.append(
        "product_id,product_name,batch_no,expiry,qty,free,rate,mrp,gst,loose,units_per_pack\n");
    for (CsvRow row : rows) {
      out.append(cell(row.productId()))
          .append(',')
          .append(cell(row.name()))
          .append(',')
          .append(cell(row.batchNo()))
          .append(',')
          .append(cell(row.expiry()))
          .append(',')
          .append(row.qty())
          .append(',')
          .append(row.free())
          .append(',')
          .append(money(row.rate()))
          .append(',')
          .append(cell(row.mrp() == null ? "" : row.mrp()))
          .append(',')
          .append(row.gst() == null ? "" : row.gst())
          .append(',')
          .append(row.sellLoose() ? "true" : "false")
          .append(',')
          .append(row.unitsPerPack() == null ? "" : row.unitsPerPack())
          .append('\n');
    }
    return out.toString();
  }

  private static Line line(int number, Map<?, ?> fields) {
    return new Line(
        requiredText(fields.get("productId"), PRODUCT_MAX, row(number, PRODUCT)),
        requiredText(fields.get("productName"), PRODUCT_NAME_MAX, row(number, PRODUCT_NAME)),
        batch(fields.get("batchNo"), number),
        expiry(fields.get("expiry"), number),
        whole(fields.get("qty"), row(number, QTY)),
        whole(fields.get("free"), row(number, QTY)),
        money(fields.get("rate"), row(number, RATE)),
        money(fields.get("mrp"), row(number, MRP)),
        gst(fields.get("gst"), number),
        loose(fields.get("sellLoose"), number),
        pack(fields.get("unitsPerPack"), fields.get("sellLoose"), number));
  }

  private static Boolean loose(Object value, int number) {
    if (value == null) {
      return null;
    }
    if (value instanceof Boolean flag) {
      return flag;
    }
    throw new Invalid(row(number, PACK));
  }

  private static Integer pack(Object value, Object loose, int number) {
    boolean on = loose instanceof Boolean flag && flag;
    if (!on) {
      if (value != null) {
        throw new Invalid(row(number, PACK));
      }
      return null;
    }
    Integer size = whole(value, row(number, PACK));
    if (size != null && (size < 2 || size > 999)) {
      throw new Invalid(row(number, PACK));
    }
    return size;
  }

  private static String requiredText(Object value, int max, String message) {
    if (!(value instanceof String raw)) {
      throw new Invalid(message);
    }
    String trimmed = raw.trim();
    if (trimmed.isEmpty() || trimmed.length() > max) {
      throw new Invalid(message);
    }
    return trimmed;
  }

  private static String batch(Object value, int number) {
    if (value == null) {
      return "";
    }
    if (!(value instanceof String raw)) {
      throw new Invalid(row(number, BATCH));
    }
    String trimmed = raw.trim();
    if (trimmed.length() > BATCH_MAX) {
      throw new Invalid(row(number, BATCH));
    }
    return trimmed;
  }

  private static String expiry(Object value, int number) {
    if (value == null) {
      return null;
    }
    if (!(value instanceof String raw)) {
      throw new Invalid(row(number, EXPIRY));
    }
    String trimmed = raw.trim();
    if (trimmed.isEmpty()) {
      return null;
    }
    try {
      YearMonth.parse(trimmed);
    } catch (DateTimeParseException exception) {
      throw new Invalid(row(number, EXPIRY));
    }
    return trimmed;
  }

  private static Integer whole(Object value, String message) {
    if (value == null) {
      return null;
    }
    if (value instanceof String raw) {
      String trimmed = raw.trim();
      if (trimmed.isEmpty()) {
        return null;
      }
      return parseWhole(trimmed, message);
    }
    if (value instanceof Integer number) {
      if (number < 0) {
        throw new Invalid(message);
      }
      return number;
    }
    if (value instanceof Long number) {
      if (number < 0 || number > Integer.MAX_VALUE) {
        throw new Invalid(message);
      }
      return number.intValue();
    }
    throw new Invalid(message);
  }

  private static int parseWhole(String raw, String message) {
    try {
      long parsed = Long.parseLong(raw);
      if (parsed < 0 || parsed > Integer.MAX_VALUE) {
        throw new Invalid(message);
      }
      return (int) parsed;
    } catch (NumberFormatException exception) {
      throw new Invalid(message);
    }
  }

  private static BigDecimal money(Object value, String message) {
    if (value == null) {
      return null;
    }
    if (!(value instanceof String raw)) {
      throw new Invalid(message);
    }
    String trimmed = raw.trim();
    if (trimmed.isEmpty()) {
      return null;
    }
    BigDecimal parsed;
    try {
      parsed = new BigDecimal(trimmed);
    } catch (NumberFormatException exception) {
      throw new Invalid(message);
    }
    if (parsed.signum() < 0 || parsed.compareTo(MAX_MONEY) > 0) {
      throw new Invalid(message);
    }
    try {
      return parsed.setScale(2, RoundingMode.UNNECESSARY);
    } catch (ArithmeticException exception) {
      throw new Invalid(message);
    }
  }

  private static Integer gst(Object value, int number) {
    Integer parsed = whole(value, row(number, GST));
    if (parsed == null) {
      return null;
    }
    if (!SLABS.contains(parsed)) {
      throw new Invalid(row(number, GST));
    }
    return parsed;
  }

  private static String cell(String value) {
    boolean quote =
        value.indexOf(',') >= 0
            || value.indexOf('"') >= 0
            || value.indexOf('\n') >= 0
            || value.indexOf('\r') >= 0;
    if (!quote) {
      return value;
    }
    return "\"" + value.replace("\"", "\"\"") + "\"";
  }
}
