package in.medmate.pharmacy.domain.stock;

import in.medmate.pharmacy.shared.text.Csv;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.DateTimeException;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

public final class StockRules {

  public static final String PURCHASE_READ = "purchases:read";
  public static final String PURCHASE_CREATE = "purchases:create";
  public static final String PURCHASE_RETURN = "purchases:return";
  public static final String INVENTORY_READ = "inventory:read";
  public static final String INVENTORY_UPDATE = "inventory:update";
  public static final String INVENTORY_ADJUST = "inventory:adjust";
  public static final String INVENTORY_EXPORT = "inventory:export";
  public static final String BILLING_READ = "billing:read";
  public static final String OFFERS_READ = "offers:read";
  public static final String RACKS_READ = "racks:read";
  public static final String RACKS_CREATE = "racks:create";
  public static final String RACKS_UPDATE = "racks:update";
  public static final String RACKS_EXPORT = "racks:export";

  public static final String CANNOT_READ = "Purchases cannot be read";
  public static final String CANNOT_CREATE = "Purchases cannot be created";
  public static final String CANNOT_RETURN = "Purchases cannot be returned";
  public static final String INVENTORY_DENIED = "Inventory cannot be read";
  public static final String INVENTORY_LOCKED = "Inventory cannot be updated";
  public static final String INVENTORY_EXPORT_DENIED = "Inventory cannot be exported";
  public static final String RACKS_DENIED = "Racks cannot be read";
  public static final String RACKS_EXPORT_DENIED = "Racks cannot be exported";
  public static final String RACKS_DENIED_CREATE = "Racks cannot be created";
  public static final String RACKS_DENIED_UPDATE = "Racks cannot be updated";
  public static final String PHARMACY_MISSING = "Pharmacy was not found";
  public static final String PURCHASE_MISSING = "Purchase was not found";
  public static final String PRODUCT_MISSING = "Product was not found";
  public static final String AMBIGUOUS = "Product id is ambiguous";
  public static final String INVOICE_USED = "Invoice number is already used";
  public static final String BATCH_LINE = "Batch details do not match";
  public static final String BATCH_TERMS =
      "Expiry or MRP does not match this batch on the shelf. Correct the batch first.";
  public static final String BATCH_HELD =
      "This batch is already on the shelf. Enter a stock count.";
  public static final String BATCH_MISSING = "Batch was not found";
  public static final String ADJUST_DENIED = "Stock cannot be adjusted";
  public static final String ADJUST_REASON = "Choose a reason for the stock change";
  public static final String ADJUST_NOTE = "Note must be at most 240 characters";
  public static final String SHORT = "Not enough stock";
  public static final String LOOSE_COUNT = "Loose units must be fewer than one pack";
  public static final String NOTHING = "Enter at least one corrected value";
  public static final String KEY_REQUIRED = "Idempotency key is required";
  public static final String KEY_LONG = "Idempotency key is too long";
  public static final String ONLINE_ABOVE_PACK =
      "Online MRP is above the MRP printed on a batch in stock";
  public static final String PACK = "Tablets per strip must be from 2 to 999";
  public static final String LOOSE_OFF = "This product cannot be sold loose";
  public static final String SELL_LOOSE = "Sell loose is required";
  public static final String ONLINE_SELLABLE = "Online sellable is required";
  public static final String TOTAL = "Bill total is too large";
  public static final String QTY = "Quantity must be a whole number";
  public static final String RACK_USED = "That rack already exists";
  public static final String PURCHASE_KIND = "purchase";
  public static final String RETURN_KIND = "purchase_return";
  public static final String RETURN_REASON = "A return reason is required";
  public static final String RETURN_LINE_REASON = "Return reason is not valid";
  public static final Set<String> RETURN_LINE_REASONS =
      Set.of("Expired", "Damaged", "Near expiry", "Excess stock", "Wrong item", "Other");
  public static final String SALE_KIND = "sale";
  public static final String SALE_RETURN_KIND = "sale_return";
  public static final String OPENING = "opening";
  public static final String COUNT = "count";
  public static final String CORRECTION = "correction";
  public static final String ADJUST_IN = "adjust_in";
  public static final String ADJUST_OUT = "adjust_out";
  private static final Set<String> ADJUSTMENTS =
      Set.of(OPENING, COUNT, CORRECTION, "damaged", "expired", "lost");
  public static final int DEFAULT_REORDER = 20;

  private static final String DISTRIBUTOR = "Distributor is required";
  private static final String INVOICE = "Invoice number is required";
  private static final String INVOICE_DATE = "Invoice date is not valid";
  private static final String INVOICE_FUTURE = "Invoice date is in the future";
  private static final String LINES = "Add at least one line";
  private static final String LINES_CAP = "A purchase can have at most 200 lines";
  private static final String PRODUCT = "Product is required";
  private static final String BATCH = "Batch number is required";
  private static final String EXPIRY = "Expiry is not valid";
  private static final String EXPIRED = "Batch is expired";
  private static final String UNIT = "Add at least one unit";
  private static final String RATE = "Rate is not valid";
  private static final String MRP = "MRP is not valid";
  private static final String DISCOUNT = "Trade discount must be from 0 to 100 percent";
  private static final String GST_MSG = "GST percent is not recognised";
  private static final String FILTER = "Filter is not valid";
  private static final String REORDER = "Reorder level must be zero or more";
  private static final String PAGE = "Page is not valid";
  private static final String RANGE = "The date range is not valid.";
  private static final String QUERY = "q must be 2 to 80 characters";
  private static final String LIMIT = "limit must be a whole number";
  private static final String IDS = "Send 1 to 200 product ids";
  private static final String RETURN_ONE = "Return at least one unit";
  private static final String RETURN_MISSING = "Return line was not found";
  private static final String RETURN_REPEAT = "Return line is repeated";
  private static final String RETURN_RECEIVED = "Return is more than the quantity received";
  private static final String RETURN_BATCH = "Return is more than the batch";
  private static final String HSN_REQUIRED = "HSN is required";
  private static final String HSN_DIGITS = "HSN must be 4, 6, or 8 digits";
  private static final String ONLINE_MRP_REQUIRED = "Online MRP is required";
  private static final String ONLINE_MRP = "Online MRP is not valid";
  private static final String ONLINE_PRICE = "Online price is not valid";
  private static final String ONLINE_CAP = "Online price cannot exceed online MRP";
  private static final String RACK_REQUIRED = "Rack code is required";
  private static final String BULK = "A location can be set on at most 200 products";
  private static final String CODES = "Purchase codes are exhausted";
  private static final Set<Integer> GST = Set.of(0, 5, 12, 18);
  private static final int MONEY_DIGITS = 12;
  private static final int ONLINE_DIGITS = 10;
  private static final int RACK_MAX = 40;
  private static final BigDecimal ZERO = new BigDecimal("0.00");
  private static final BigDecimal HUNDRED = new BigDecimal("100");

  public static final class Invalid extends RuntimeException {
    public Invalid(String message) {
      super(message);
    }
  }

  public static final class Conflict extends RuntimeException {
    public Conflict(String message) {
      super(message);
    }
  }

  public record Line(
      String productId,
      String batchNo,
      String expiry,
      int qty,
      int freeQty,
      BigDecimal rate,
      BigDecimal mrp,
      int gst,
      BigDecimal amount,
      boolean sellLoose,
      Integer unitsPerPack,
      BigDecimal discount) {

    public Line(
        String productId,
        String batchNo,
        String expiry,
        int qty,
        int freeQty,
        BigDecimal rate,
        BigDecimal mrp,
        int gst,
        BigDecimal amount) {
      this(productId, batchNo, expiry, qty, freeQty, rate, mrp, gst, amount, ZERO);
    }

    public Line(
        String productId,
        String batchNo,
        String expiry,
        int qty,
        int freeQty,
        BigDecimal rate,
        BigDecimal mrp,
        int gst,
        BigDecimal amount,
        BigDecimal discount) {
      this(productId, batchNo, expiry, qty, freeQty, rate, mrp, gst, amount, false, null, discount);
    }

    /** What one pack cost after the trade discount. */
    public BigDecimal netRate() {
      return charged(rate, 1, discount);
    }
  }

  public record Bill(BigDecimal taxable, BigDecimal gst, BigDecimal total, int ledgerRupees) {}

  public record PurchaseDraft(
      String distributorCode,
      String invoiceNo,
      LocalDate invoiceDate,
      List<Line> lines,
      Bill bill) {}

  /** One batch to change by hand. Only the fields that belong to the reason are set. */
  public record Change(
      String productId,
      String batchNo,
      int qty,
      Integer looseQty,
      String expiry,
      BigDecimal rate,
      BigDecimal mrp,
      Integer gst) {}

  public record Adjustment(String reason, String note, List<Line> opening, List<Change> changes) {}

  public record Asked(int position, int qty, int freeQty, String reason) {
    public Asked(int position, int qty, int freeQty) {
      this(position, qty, freeQty, "");
    }
  }

  public record Source(
      int position,
      String productId,
      String batchNo,
      int qtyLeft,
      int freeLeft,
      BigDecimal rate,
      BigDecimal discount,
      int gst,
      int qty,
      List<Integer> priorPaid) {}

  public record OnHand(int qty, int paidQty) {}

  public record ReturnPlan(List<Asked> lines, Bill bill) {}

  public record PageQuery(int page, int size) {}

  public record Dates(LocalDate from, LocalDate to) {}

  public record Online(BigDecimal mrp, BigDecimal price) {}

  public record Slot(boolean present, String code) {}

  public record Shelf(
      long units,
      boolean low,
      boolean out,
      boolean expiring,
      boolean expired,
      BigDecimal cost,
      BigDecimal retail,
      BigDecimal expiringCost) {}

  public record Summary(
      int skuCount,
      long unitCount,
      BigDecimal cost,
      BigDecimal retail,
      int lowCount,
      int outCount,
      int expiringCount,
      BigDecimal expiringCost) {}

  StockRules() {}

  public static PurchaseDraft purchase(Map<String, Object> body, LocalDate today) {
    Map<String, Object> fields = body == null ? Map.of() : body;
    String distributor = text(fields.get("distributorId"), 40, DISTRIBUTOR);
    String invoice = text(fields.get("invoiceNo"), 40, INVOICE);
    LocalDate date = invoiceDate(fields.get("invoiceDate"), today);
    List<Line> lines = lines(fields.get("lines"), YearMonth.from(today));
    return new PurchaseDraft(distributor, invoice, date, lines, charge(lines));
  }

  public static String headerReason(Map<String, Object> body) {
    return text(body == null ? null : body.get("reason"), 240, RETURN_REASON);
  }

  public static List<Asked> requested(Map<String, Object> body) {
    Object raw = body == null ? null : body.get("lines");
    if (!(raw instanceof List<?> list)) {
      throw new Invalid(RETURN_ONE);
    }
    List<Asked> asked = new ArrayList<>();
    Set<Integer> seen = new LinkedHashSet<>();
    for (Object item : list) {
      if (!(item instanceof Map<?, ?> row)) {
        throw new Invalid(RETURN_MISSING);
      }
      int position = whole(row.get("position"), RETURN_MISSING);
      int qty = whole(row.get("qty"), QTY);
      int free = whole(row.get("freeQty"), QTY);
      if (qty < 0) {
        throw new Invalid(QTY);
      }
      if (free < 0) {
        throw new Invalid(QTY);
      }
      if (qty == 0 && free == 0) {
        continue;
      }
      if (!seen.add(position)) {
        throw new Invalid(RETURN_REPEAT);
      }
      asked.add(new Asked(position, qty, free, lineReason(row.get("reason"))));
    }
    if (asked.isEmpty()) {
      throw new Invalid(RETURN_ONE);
    }
    return List.copyOf(asked);
  }

  public static ReturnPlan plan(
      List<Source> sources, List<Asked> asked, Map<String, OnHand> stock) {
    Map<Integer, Source> byPosition = new LinkedHashMap<>();
    for (Source source : sources) {
      byPosition.put(source.position(), source);
    }
    Map<String, int[]> taken = new LinkedHashMap<>();
    List<Line> priced = new ArrayList<>();
    for (Asked row : asked) {
      Source source = byPosition.get(row.position());
      if (source == null) {
        throw new Invalid(RETURN_MISSING);
      }
      if (row.qty() > source.qtyLeft() || row.freeQty() > source.freeLeft()) {
        throw new Invalid(RETURN_RECEIVED);
      }
      String key = batchKey(source.productId(), source.batchNo());
      int[] bucket = taken.computeIfAbsent(key, ignored -> new int[2]);
      bucket[0] = Math.addExact(bucket[0], row.qty());
      bucket[1] = Math.addExact(bucket[1], row.freeQty());
      priced.add(
          new Line(
              source.productId(),
              source.batchNo(),
              "",
              row.qty(),
              row.freeQty(),
              source.rate(),
              source.rate(),
              source.gst(),
              charged(source.rate(), row.qty(), source.discount())));
    }
    int ledger = 0;
    for (Asked row : asked) {
      ledger = Math.addExact(ledger, returnRupees(byPosition.get(row.position()), row.qty()));
    }
    for (Map.Entry<String, int[]> entry : taken.entrySet()) {
      OnHand hand = stock.getOrDefault(entry.getKey(), new OnHand(0, 0));
      int paid = entry.getValue()[0];
      int free = entry.getValue()[1];
      int freeOnHand = hand.qty() - hand.paidQty();
      if (paid > hand.paidQty() || free > freeOnHand) {
        throw new Invalid(RETURN_BATCH);
      }
    }
    Bill money = charge(priced);
    return new ReturnPlan(asked, new Bill(money.taxable(), money.gst(), money.total(), ledger));
  }

  private static int returnRupees(Source source, int take) {
    if (take == 0) {
      return 0;
    }
    int ledger = ledgerRupees(sliceTotal(source, source.qty()));
    int posted = 0;
    int returned = 0;
    List<Integer> prior = source.priorPaid() == null ? List.of() : source.priorPaid();
    for (int earlier : prior) {
      posted += slice(source, ledger, returned, earlier, posted);
      returned += earlier;
    }
    return slice(source, ledger, returned, take, posted);
  }

  private static int slice(Source source, int ledger, int returned, int take, int posted) {
    if (take <= 0) {
      return 0;
    }
    int room = Math.max(0, ledger - posted);
    if (returned + take >= source.qty()) {
      return room;
    }
    return Math.min(ledgerRupees(sliceTotal(source, take)), room);
  }

  /** The taxable value of a purchase line: the rate and the quantity, less the trade discount. */
  public static BigDecimal charged(BigDecimal rate, int qty, BigDecimal discount) {
    return rate.multiply(BigDecimal.valueOf(qty))
        .multiply(HUNDRED.subtract(discount))
        .movePointLeft(2)
        .setScale(2, RoundingMode.HALF_UP);
  }

  private static BigDecimal sliceTotal(Source source, int take) {
    BigDecimal taxable = charged(source.rate(), take, source.discount());
    BigDecimal tax =
        taxable
            .multiply(BigDecimal.valueOf(source.gst()))
            .movePointLeft(2)
            .setScale(2, RoundingMode.HALF_UP);
    return taxable.add(tax);
  }

  /** The rate and the tax of a batch can change between purchases. What is printed on it cannot. */
  public static void requireTerms(String expiry, BigDecimal mrp, Line line) {
    if (expiry.equals(line.expiry()) && mrp.compareTo(line.mrp()) == 0) {
      return;
    }
    throw new Conflict(BATCH_TERMS);
  }

  public static Adjustment adjustment(Map<String, Object> body, YearMonth month) {
    Map<String, Object> fields = body == null ? Map.of() : body;
    if (!(fields.get("reason") instanceof String reason) || !ADJUSTMENTS.contains(reason)) {
      throw new Invalid(ADJUST_REASON);
    }
    String note = null;
    if (fields.get("note") instanceof String raw && !raw.isBlank()) {
      note = text(raw, 240, ADJUST_NOTE);
    }
    if (OPENING.equals(reason)) {
      return new Adjustment(reason, note, lines(fields.get("lines"), month), List.of());
    }
    if (!(fields.get("lines") instanceof List<?> rows) || rows.isEmpty()) {
      throw new Invalid(LINES);
    }
    if (rows.size() > 200) {
      throw new Invalid(LINES_CAP);
    }
    Map<String, Change> changes = new LinkedHashMap<>();
    for (Object row : rows) {
      if (!(row instanceof Map<?, ?> values)) {
        throw new Invalid(PRODUCT);
      }
      Change change = change(reason, values);
      if (changes.put(batchKey(change.productId(), change.batchNo()), change) != null) {
        throw new Invalid(BATCH_LINE);
      }
    }
    return new Adjustment(reason, note, List.of(), List.copyOf(changes.values()));
  }

  private static Change change(String reason, Map<?, ?> row) {
    String productId = text(row.get("productId"), 80, PRODUCT);
    String batchNo = text(row.get("batchNo"), 40, BATCH);
    if (CORRECTION.equals(reason)) {
      Object expiry = row.get("expiry");
      Object rate = row.get("rate");
      Object mrp = row.get("mrp");
      Object gst = row.get("gst");
      if (expiry == null && rate == null && mrp == null && gst == null) {
        throw new Invalid(NOTHING);
      }
      return new Change(
          productId,
          batchNo,
          0,
          null,
          // A batch can turn out to be expired already, so any month is allowed.
          expiry == null ? null : expiry(expiry, YearMonth.of(2000, 1)),
          rate == null ? null : money(rate, RATE, MONEY_DIGITS),
          mrp == null ? null : money(mrp, MRP, MONEY_DIGITS),
          gst == null ? null : gst(gst));
    }
    int qty = units(row.get("qty"));
    if (COUNT.equals(reason)) {
      Object loose = row.get("looseQty");
      return new Change(
          productId, batchNo, qty, loose == null ? null : units(loose), null, null, null, null);
    }
    if (qty == 0) {
      throw new Invalid(UNIT);
    }
    return new Change(productId, batchNo, qty, null, null, null, null, null);
  }

  /** A key lets a client send a request again without posting it twice. */
  public static String key(String raw, boolean required) {
    if (raw == null || raw.isBlank()) {
      if (required) {
        throw new Invalid(KEY_REQUIRED);
      }
      return null;
    }
    if (raw.trim().length() > 64) {
      throw new Invalid(KEY_LONG);
    }
    return raw.trim();
  }

  public static Integer packSize(BigDecimal qtyAmount) {
    if (qtyAmount == null) {
      return null;
    }
    try {
      int size = qtyAmount.intValueExact();
      if (size < 2 || size > 999) {
        return null;
      }
      return size;
    } catch (ArithmeticException ex) {
      return null;
    }
  }

  public static boolean sellLoose(Map<String, Object> body) {
    if (body == null || !(body.get("sellLoose") instanceof Boolean value)) {
      throw new Invalid(SELL_LOOSE);
    }
    return value;
  }

  public static boolean onlineSellable(Map<String, Object> body) {
    if (body == null || !(body.get("onlineSellable") instanceof Boolean value)) {
      throw new Invalid(ONLINE_SELLABLE);
    }
    return value;
  }

  public static void room(int currentQty, int currentPaid, int addQty, int addFree) {
    try {
      Math.addExact(currentQty, Math.addExact(addQty, addFree));
      Math.addExact(currentPaid, addQty);
    } catch (ArithmeticException ex) {
      throw new Invalid(QTY);
    }
  }

  public static Bill charge(List<Line> lines) {
    BigDecimal taxable = ZERO;
    BigDecimal gst = ZERO;
    for (Line line : lines) {
      taxable = taxable.add(line.amount());
      gst =
          gst.add(
              line.amount()
                  .multiply(BigDecimal.valueOf(line.gst()))
                  .movePointLeft(2)
                  .setScale(2, RoundingMode.HALF_UP));
    }
    taxable = taxable.setScale(2, RoundingMode.HALF_UP);
    gst = gst.setScale(2, RoundingMode.HALF_UP);
    BigDecimal total = taxable.add(gst).setScale(2, RoundingMode.HALF_UP);
    if (digits(taxable) > MONEY_DIGITS || digits(total) > MONEY_DIGITS) {
      throw new Invalid(TOTAL);
    }
    return new Bill(taxable, gst, total, ledgerRupees(total));
  }

  public static boolean posts(int ledgerRupees) {
    return ledgerRupees >= 1;
  }

  public static BigDecimal shelfCost(int paidQty, BigDecimal rate) {
    if (paidQty <= 0) {
      return ZERO;
    }
    return rate.multiply(BigDecimal.valueOf(paidQty)).setScale(2, RoundingMode.HALF_UP);
  }

  public static BigDecimal shelfRetail(int qty, BigDecimal mrp) {
    if (qty <= 0) {
      return ZERO;
    }
    return mrp.multiply(BigDecimal.valueOf(qty)).setScale(2, RoundingMode.HALF_UP);
  }

  public static boolean out(long units) {
    return units == 0;
  }

  public static boolean low(long units, int reorderLevel) {
    return units > 0 && units <= reorderLevel;
  }

  public static boolean expiring(int qty, String expiry, YearMonth month) {
    YearMonth value = expiryMonth(expiry);
    if (qty <= 0 || value == null) {
      return false;
    }
    return !value.isBefore(month) && !value.isAfter(month.plusMonths(4));
  }

  public static boolean expired(int qty, String expiry, YearMonth month) {
    YearMonth value = expiryMonth(expiry);
    if (qty <= 0 || value == null) {
      return false;
    }
    return value.isBefore(month);
  }

  public static String filter(String raw) {
    if (raw == null || raw.isBlank()) {
      return "all";
    }
    String value = raw.trim();
    if (value.equals("all")
        || value.equals("low")
        || value.equals("out")
        || value.equals("expiring")
        || value.equals("expired")) {
      return value;
    }
    throw new Invalid(FILTER);
  }

  public static boolean listed(
      String filter, long units, int reorder, boolean expiring, boolean expired) {
    return switch (filter) {
      case "low" -> low(units, reorder);
      case "out" -> out(units);
      case "expiring" -> expiring;
      case "expired" -> expired;
      default -> true;
    };
  }

  public static Shelf shelf(List<BatchFact> batches, int reorder, YearMonth month) {
    long units = 0;
    boolean stocked = false;
    boolean expiring = false;
    boolean expired = false;
    BigDecimal cost = ZERO;
    BigDecimal retail = ZERO;
    BigDecimal expiringCost = ZERO;
    if (batches != null) {
      for (BatchFact batch : batches) {
        units += batch.qty();
        boolean tablets = batch.looseQty() > 0;
        if (batch.qty() > 0 || tablets) {
          stocked = true;
        }
        BigDecimal batchCost = shelfCost(batch.paidQty(), batch.rate());
        if (tablets && batch.loosePaid() && batch.unitsPerPack() != null) {
          batchCost = batchCost.add(slice(batch.rate(), batch.looseQty(), batch.unitsPerPack()));
        }
        cost = cost.add(batchCost);
        retail = retail.add(shelfRetail(batch.qty(), batch.mrp()));
        if (tablets && batch.unitsPerPack() != null) {
          retail = retail.add(slice(batch.mrp(), batch.looseQty(), batch.unitsPerPack()));
        }
        int onHand = batch.qty() + batch.looseQty();
        if (expiring(onHand, batch.expiry(), month)) {
          expiring = true;
          expiringCost = expiringCost.add(batchCost);
        }
        if (expired(onHand, batch.expiry(), month)) {
          expired = true;
        }
      }
    }
    return new Shelf(
        units, low(units, reorder), !stocked, expiring, expired, cost, retail, expiringCost);
  }

  private static BigDecimal slice(BigDecimal each, int count, int pack) {
    return each.multiply(BigDecimal.valueOf(count))
        .divide(BigDecimal.valueOf(pack), 2, RoundingMode.HALF_UP);
  }

  public static Summary summarize(List<Shelf> shelves) {
    long units = 0;
    BigDecimal cost = ZERO;
    BigDecimal retail = ZERO;
    BigDecimal expiringCost = ZERO;
    int low = 0;
    int out = 0;
    int expiring = 0;
    for (Shelf shelf : shelves) {
      units += shelf.units();
      cost = cost.add(shelf.cost());
      retail = retail.add(shelf.retail());
      expiringCost = expiringCost.add(shelf.expiringCost());
      if (shelf.low()) {
        low++;
      }
      if (shelf.out()) {
        out++;
      }
      if (shelf.expiring()) {
        expiring++;
      }
    }
    return new Summary(shelves.size(), units, cost, retail, low, out, expiring, expiringCost);
  }

  public static int reorder(Object value) {
    int level = whole(value, REORDER);
    if (level < 0) {
      throw new Invalid(REORDER);
    }
    return level;
  }

  public static String hsn(Map<String, Object> body) {
    if (body == null || !body.containsKey("hsn") || body.get("hsn") == null) {
      throw new Invalid(HSN_REQUIRED);
    }
    if (!(body.get("hsn") instanceof String raw)) {
      throw new Invalid(HSN_DIGITS);
    }
    String code = raw.trim();
    if (code.isEmpty()) {
      return null;
    }
    if (!code.matches("\\d{4}|\\d{6}|\\d{8}")) {
      throw new Invalid(HSN_DIGITS);
    }
    return code;
  }

  public static Online online(Map<String, Object> body) {
    if (body == null) {
      throw new Invalid(ONLINE_MRP_REQUIRED);
    }
    BigDecimal mrp = onlineMoney(body.get("onlineMrp"), ONLINE_MRP);
    BigDecimal price = onlineMoney(body.get("onlinePrice"), ONLINE_PRICE);
    if (price.compareTo(mrp) > 0) {
      throw new Invalid(ONLINE_CAP);
    }
    return new Online(mrp, price);
  }

  public static String rack(Object value) {
    if (!(value instanceof String raw)) {
      throw new Invalid(RACK_REQUIRED);
    }
    String code = raw.trim().toUpperCase(Locale.ROOT);
    if (code.isEmpty() || code.length() > RACK_MAX) {
      throw new Invalid(RACK_REQUIRED);
    }
    return code;
  }

  public static Slot slot(Map<String, Object> body, String key) {
    if (body == null || !body.containsKey(key)) {
      return new Slot(false, null);
    }
    Object value = body.get(key);
    if (value == null) {
      return new Slot(true, null);
    }
    if (!(value instanceof String raw)) {
      throw new Invalid(RACK_REQUIRED);
    }
    String code = raw.trim().toUpperCase(Locale.ROOT);
    if (code.isEmpty()) {
      return new Slot(true, null);
    }
    if (code.length() > RACK_MAX) {
      throw new Invalid(RACK_REQUIRED);
    }
    return new Slot(true, code);
  }

  public static List<String> bulkIds(Object raw) {
    if (!(raw instanceof List<?> list)) {
      throw new Invalid(PRODUCT);
    }
    LinkedHashSet<String> ids = new LinkedHashSet<>();
    for (Object item : list) {
      if (!(item instanceof String text)) {
        throw new Invalid(PRODUCT);
      }
      String id = text.trim();
      if (id.isEmpty() || id.length() > 80) {
        throw new Invalid(PRODUCT);
      }
      ids.add(id);
    }
    if (ids.isEmpty()) {
      throw new Invalid(PRODUCT);
    }
    if (ids.size() > 200) {
      throw new Invalid(BULK);
    }
    return List.copyOf(ids);
  }

  public static List<String> productIds(Object raw) {
    if (!(raw instanceof List<?> list)) {
      throw new Invalid(IDS);
    }
    LinkedHashSet<String> ids = new LinkedHashSet<>();
    for (Object item : list) {
      if (!(item instanceof String text)) {
        throw new Invalid(IDS);
      }
      String id = text.trim();
      if (id.isEmpty() || id.length() > 80 || id.indexOf(',') >= 0) {
        throw new Invalid(IDS);
      }
      ids.add(id);
    }
    if (ids.isEmpty() || ids.size() > 200) {
      throw new Invalid(IDS);
    }
    return List.copyOf(ids);
  }

  public static String query(String q) {
    String text = q == null ? "" : q.trim();
    if (text.length() < 2 || text.length() > 80) {
      throw new Invalid(QUERY);
    }
    return text;
  }

  public static int limit(String raw) {
    if (raw == null || raw.isBlank()) {
      return 20;
    }
    try {
      int value = Integer.parseInt(raw.trim());
      if (value < 1) {
        throw new Invalid(LIMIT);
      }
      return Math.min(value, 50);
    } catch (NumberFormatException ex) {
      throw new Invalid(LIMIT);
    }
  }

  public static PageQuery page(String page, String size) {
    return new PageQuery(pageNumber(page), pageSize(size));
  }

  public static Dates dates(String from, String to) {
    LocalDate start = day(from);
    LocalDate end = day(to);
    if (start != null && end != null && start.isAfter(end)) {
      throw new Invalid(RANGE);
    }
    return new Dates(start, end);
  }

  public static boolean inDates(LocalDate day, LocalDate from, LocalDate to) {
    if (from != null && day.isBefore(from)) {
      return false;
    }
    if (to != null && day.isAfter(to)) {
      return false;
    }
    return true;
  }

  public static boolean textHit(String needle, String... values) {
    if (needle == null || needle.isBlank()) {
      return true;
    }
    String folded = needle.trim().toLowerCase(Locale.ROOT);
    for (String value : values) {
      if (value != null && value.toLowerCase(Locale.ROOT).contains(folded)) {
        return true;
      }
    }
    return false;
  }

  public static boolean exact(String productId, String q) {
    if (q == null || q.isBlank() || productId == null) {
      return false;
    }
    return productId.equalsIgnoreCase(q.trim());
  }

  public static int nextNumber(List<Integer> numbers) {
    int max = 0;
    if (numbers != null) {
      for (int number : numbers) {
        if (number > max) {
          max = number;
        }
      }
    }
    if (max == Integer.MAX_VALUE) {
      throw new Invalid(CODES);
    }
    return max + 1;
  }

  public static String code(String prefix, int number) {
    if (number < 1000) {
      return prefix + "-" + "%03d".formatted(number);
    }
    return prefix + "-" + number;
  }

  public static String money(BigDecimal amount) {
    if (amount == null) {
      return null;
    }
    return amount.setScale(2, RoundingMode.HALF_UP).toPlainString();
  }

  public static int fit(long value) {
    if (value > Integer.MAX_VALUE) {
      return Integer.MAX_VALUE;
    }
    if (value < Integer.MIN_VALUE) {
      return Integer.MIN_VALUE;
    }
    return (int) value;
  }

  public static String batchKey(String productId, String batchNo) {
    return productId + "\n" + batchNo;
  }

  public static <T> List<T> slice(List<T> rows, int page, int size) {
    long start = (long) (page - 1) * size;
    if (start >= rows.size()) {
      return List.of();
    }
    int from = (int) start;
    int to = (int) Math.min(start + size, rows.size());
    return List.copyOf(rows.subList(from, to));
  }

  private static List<Line> lines(Object raw, YearMonth month) {
    if (!(raw instanceof List<?> list) || list.isEmpty()) {
      throw new Invalid(LINES);
    }
    if (list.size() > 200) {
      throw new Invalid(LINES_CAP);
    }
    LinkedHashMap<String, Line> merged = new LinkedHashMap<>();
    for (Object item : list) {
      if (!(item instanceof Map<?, ?> row)) {
        throw new Invalid(PRODUCT);
      }
      Line line = line(row, month);
      String key = batchKey(line.productId(), line.batchNo());
      Line prior = merged.get(key);
      if (prior == null) {
        merged.put(key, line);
        continue;
      }
      if (prior.rate().compareTo(line.rate()) != 0
          || prior.mrp().compareTo(line.mrp()) != 0
          || prior.gst() != line.gst()
          || prior.discount().compareTo(line.discount()) != 0
          || !prior.expiry().equals(line.expiry())) {
        throw new Invalid(BATCH_LINE);
      }
      merged.put(key, plus(prior, line));
    }
    return List.copyOf(merged.values());
  }

  private static Line line(Map<?, ?> row, YearMonth month) {
    String productId = text(row.get("productId"), 80, PRODUCT);
    String batchNo = text(row.get("batchNo"), 40, BATCH);
    String expiry = expiry(row.get("expiry"), month);
    int qty = units(row.get("qty"));
    int free = units(row.get("freeQty"));
    if (qty == 0 && free == 0) {
      throw new Invalid(UNIT);
    }
    BigDecimal rate = money(row.get("rate"), RATE, MONEY_DIGITS);
    BigDecimal mrp = money(row.get("mrp"), MRP, MONEY_DIGITS);
    int gst = gst(row.get("gst"));
    BigDecimal discount = discount(row.get("discount"));
    BigDecimal amount = charged(rate, qty, discount);
    return new Line(productId, batchNo, expiry, qty, free, rate, mrp, gst, amount, discount);
  }

  private static Line plus(Line left, Line right) {
    try {
      int qty = Math.addExact(left.qty(), right.qty());
      int free = Math.addExact(left.freeQty(), right.freeQty());
      BigDecimal amount = charged(left.rate(), qty, left.discount());
      return new Line(
          left.productId(),
          left.batchNo(),
          left.expiry(),
          qty,
          free,
          left.rate(),
          left.mrp(),
          left.gst(),
          amount,
          left.discount());
    } catch (ArithmeticException ex) {
      throw new Invalid(QTY);
    }
  }

  private static int ledgerRupees(BigDecimal total) {
    try {
      return total.setScale(0, RoundingMode.HALF_UP).intValueExact();
    } catch (ArithmeticException ex) {
      throw new Invalid(TOTAL);
    }
  }

  private static BigDecimal discount(Object value) {
    if (value == null) {
      return ZERO;
    }
    BigDecimal percent = money(value, DISCOUNT, MONEY_DIGITS);
    if (percent.compareTo(HUNDRED) > 0) {
      throw new Invalid(DISCOUNT);
    }
    return percent;
  }

  private static int gst(Object value) {
    int percent = whole(value, GST_MSG);
    if (!GST.contains(percent)) {
      throw new Invalid(GST_MSG);
    }
    return percent;
  }

  private static int units(Object value) {
    int qty = whole(value, QTY);
    if (qty < 0) {
      throw new Invalid(QTY);
    }
    return qty;
  }

  private static String lineReason(Object value) {
    if (value == null) {
      return "";
    }
    if (!(value instanceof String raw)) {
      throw new Invalid(RETURN_LINE_REASON);
    }
    String trimmed = raw.trim();
    if (trimmed.isEmpty()) {
      return "";
    }
    if (!RETURN_LINE_REASONS.contains(trimmed)) {
      throw new Invalid(RETURN_LINE_REASON);
    }
    return trimmed;
  }

  private static String text(Object value, int max, String message) {
    if (!(value instanceof String raw)) {
      throw new Invalid(message);
    }
    String trimmed = raw.trim();
    if (trimmed.isEmpty() || trimmed.length() > max) {
      throw new Invalid(message);
    }
    return trimmed;
  }

  private static LocalDate invoiceDate(Object value, LocalDate today) {
    if (!(value instanceof String raw)) {
      throw new Invalid(INVOICE_DATE);
    }
    LocalDate date;
    try {
      date = LocalDate.parse(raw.trim());
    } catch (DateTimeException ex) {
      throw new Invalid(INVOICE_DATE);
    }
    if (date.isAfter(today)) {
      throw new Invalid(INVOICE_FUTURE);
    }
    return date;
  }

  private static String expiry(Object value, YearMonth month) {
    if (!(value instanceof String raw)) {
      throw new Invalid(EXPIRY);
    }
    String text = raw.trim();
    YearMonth parsed;
    try {
      parsed = YearMonth.parse(text);
    } catch (DateTimeException ex) {
      throw new Invalid(EXPIRY);
    }
    if (parsed.isBefore(month)) {
      throw new Invalid(EXPIRED);
    }
    return text;
  }

  private static BigDecimal money(Object value, String message, int digits) {
    if (value == null) {
      throw new Invalid(message);
    }
    BigDecimal number;
    if (value instanceof BigDecimal decimal) {
      number = decimal;
    } else if (value instanceof String raw) {
      try {
        number = new BigDecimal(raw.trim());
      } catch (NumberFormatException ex) {
        throw new Invalid(message);
      }
    } else {
      throw new Invalid(message);
    }
    if (number.signum() < 0 || number.stripTrailingZeros().scale() > 2) {
      throw new Invalid(message);
    }
    number = number.setScale(2, RoundingMode.HALF_UP);
    if (digits(number) > digits) {
      throw new Invalid(message);
    }
    return number;
  }

  private static BigDecimal onlineMoney(Object value, String message) {
    if (value == null) {
      throw new Invalid(message);
    }
    return money(value, message, ONLINE_DIGITS);
  }

  private static int digits(BigDecimal number) {
    BigDecimal plain = number.stripTrailingZeros();
    return plain.precision() - plain.scale();
  }

  private static int whole(Object value, String message) {
    if (value == null) {
      throw new Invalid(message);
    }
    BigDecimal number;
    if (value instanceof BigDecimal decimal) {
      number = decimal;
    } else if (value instanceof String raw) {
      String trimmed = raw.trim();
      if (trimmed.isEmpty()) {
        throw new Invalid(message);
      }
      try {
        number = new BigDecimal(trimmed);
      } catch (NumberFormatException ex) {
        throw new Invalid(message);
      }
    } else {
      throw new Invalid(message);
    }
    try {
      return number.intValueExact();
    } catch (ArithmeticException ex) {
      throw new Invalid(message);
    }
  }

  private static YearMonth expiryMonth(String expiry) {
    if (expiry == null || expiry.isBlank()) {
      return null;
    }
    try {
      return YearMonth.parse(expiry);
    } catch (DateTimeException ex) {
      return null;
    }
  }

  private static int pageNumber(String raw) {
    if (raw == null || raw.isBlank()) {
      return 1;
    }
    return positive(raw, false);
  }

  private static int pageSize(String raw) {
    if (raw == null || raw.isBlank()) {
      return 25;
    }
    return positive(raw, true);
  }

  private static int positive(String raw, boolean size) {
    try {
      int value = Integer.parseInt(raw.trim());
      if (value < 1 || (size && value > 100)) {
        throw new Invalid(PAGE);
      }
      return value;
    } catch (NumberFormatException ex) {
      throw new Invalid(PAGE);
    }
  }

  private static LocalDate day(String raw) {
    if (raw == null || raw.isBlank()) {
      return null;
    }
    try {
      return LocalDate.parse(raw.trim());
    } catch (DateTimeException ex) {
      throw new Invalid(RANGE);
    }
  }

  public record PurchaseCsvRow(
      String type,
      String id,
      String distributor,
      String invoiceNo,
      String invoiceDate,
      long items,
      String taxable,
      String gst,
      String total) {}

  public record InventoryCsvRow(
      String name,
      String type,
      int batches,
      String expiry,
      long stock,
      String mrp,
      String onlineMrp,
      String onlinePrice,
      String value) {}

  public record RackCsvRow(
      String rack,
      String alt,
      String name,
      String composition,
      String marketer,
      String pack,
      String form,
      String type,
      String batchNo,
      String expiry,
      String months,
      String status,
      int qty,
      String rate,
      String mrp,
      String cost,
      String retail) {}

  public static String purchaseCsv(List<PurchaseCsvRow> rows) {
    StringBuilder out =
        new StringBuilder("type,id,distributor,invoiceNo,invoiceDate,items,taxable,gst,total\n");
    for (PurchaseCsvRow row : rows) {
      out.append(cell(row.type()))
          .append(',')
          .append(cell(row.id()))
          .append(',')
          .append(cell(row.distributor()))
          .append(',')
          .append(cell(row.invoiceNo()))
          .append(',')
          .append(cell(row.invoiceDate()))
          .append(',')
          .append(row.items())
          .append(',')
          .append(cell(row.taxable()))
          .append(',')
          .append(cell(row.gst()))
          .append(',')
          .append(cell(row.total()))
          .append('\n');
    }
    return out.toString();
  }

  public static String inventoryCsv(List<InventoryCsvRow> rows) {
    StringBuilder out =
        new StringBuilder("Product,Type,Batches,Expiry,Stock,MRP,Online MRP,Online price,Value\n");
    for (InventoryCsvRow row : rows) {
      out.append(cell(row.name()))
          .append(',')
          .append(cell(row.type()))
          .append(',')
          .append(row.batches())
          .append(',')
          .append(cell(row.expiry()))
          .append(',')
          .append(row.stock())
          .append(',')
          .append(cell(row.mrp()))
          .append(',')
          .append(cell(row.onlineMrp()))
          .append(',')
          .append(cell(row.onlinePrice()))
          .append(',')
          .append(cell(row.value()))
          .append('\n');
    }
    return out.toString();
  }

  public static String rackCsv(List<RackCsvRow> rows) {
    StringBuilder out =
        new StringBuilder(
            "Rack,2nd slot,Medicine,Composition,Marketer,Pack,Form,Type,Batch no.,Expiry,Months to expiry,Status,Qty,Rate,MRP,Cost value,Retail value\n");
    for (RackCsvRow row : rows) {
      out.append(cell(row.rack()))
          .append(',')
          .append(cell(row.alt()))
          .append(',')
          .append(cell(row.name()))
          .append(',')
          .append(cell(row.composition()))
          .append(',')
          .append(cell(row.marketer()))
          .append(',')
          .append(cell(row.pack()))
          .append(',')
          .append(cell(row.form()))
          .append(',')
          .append(cell(row.type()))
          .append(',')
          .append(cell(row.batchNo()))
          .append(',')
          .append(cell(row.expiry()))
          .append(',')
          .append(cell(row.months()))
          .append(',')
          .append(cell(row.status()))
          .append(',')
          .append(row.qty())
          .append(',')
          .append(cell(row.rate()))
          .append(',')
          .append(cell(row.mrp()))
          .append(',')
          .append(cell(row.cost()))
          .append(',')
          .append(cell(row.retail()))
          .append('\n');
    }
    return out.toString();
  }

  private static String cell(String value) {
    return "\"" + Csv.text(value).replace("\"", "\"\"") + "\"";
  }
}
