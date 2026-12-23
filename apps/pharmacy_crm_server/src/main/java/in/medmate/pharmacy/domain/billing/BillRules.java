package in.medmate.pharmacy.domain.billing;

import in.medmate.pharmacy.domain.offers.OfferWinner;
import in.medmate.pharmacy.shared.text.Csv;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.DateTimeException;
import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

public final class BillRules {

  public static final String CREATE = "billing:create";
  public static final String READ = "billing:read";
  public static final String RETURN = "sales:return";

  public static final String CANNOT_CREATE = "Bills cannot be created";
  public static final String CANNOT_READ = "Bills cannot be read";
  public static final String CANNOT_RETURN = "Sales cannot be returned";
  public static final String PHARMACY_MISSING = "Pharmacy was not found";
  public static final String BILL_MISSING = "Bill was not found";
  public static final String NOT_OBJECT = "Bill must be a JSON object";
  public static final String NAME = "Patient name is required";
  public static final String PHONE = "Phone is not valid";
  public static final String TENDER = "Payment type is not available";
  public static final String UDHAAR = "Udhaar needs a customer name";
  public static final String PAID = "Amount paid is not valid";
  public static final String WALK_IN_PAY = "Walk-in bills must be paid in full";
  public static final String LINES = "A line is required";
  public static final String BATCH = "Batch is required";
  public static final String PRODUCT = "Product is required";
  public static final String QTY = "Quantity is not valid";
  public static final String DISCOUNT = "Discount is not valid";
  public static final String CAP = "Line discount is above the cap";
  public static final String DOCTOR = "Enter the doctor for a prescription medicine";
  public static final String PRESCRIPTION_UNKNOWN = "Prescription status is unknown";
  public static final String GST_UNKNOWN = "GST rate is unknown";
  public static final String GST = "GST rate is not valid";
  public static final String EXPIRED = "Batch is expired";
  public static final String BATCH_MISSING = "Batch was not found";
  public static final String SHORT = "Not enough stock";
  public static final String NOT_LOOSE = "This batch is not sold loose";
  public static final String LOOSE_PART = "Loose quantity must be less than one strip";
  public static final String UNIT = "Unit price is below cost";
  public static final String RATE = "Purchase rate is not set";
  public static final String RATE_KIND = "Rate is not valid";
  public static final String FLOOR = "Discount is below cost";
  public static final String DUPLICATE = "Line discount does not match";
  public static final String KEY_REQUIRED = "Idempotency key is required";
  public static final String KEY_LONG = "Idempotency key is too long";
  public static final String ORDER = "Order is required";
  public static final String ACTOR = "Actor is required";
  public static final String ONLINE_PRICE = "Online price is not set";
  public static final String ABOVE_MRP = "Price is above the MRP printed on the pack";
  public static final String FEE = "Fee is not valid";
  public static final String RETURN_OVER = "Return is more than the quantity sold";
  public static final String PAGE = "Page is not valid";
  public static final String RANGE = "The date range is not valid.";
  public static final String CHANNEL = "Channel is not valid";
  public static final String QUERY = "Search is too long";
  public static final String SETTLEMENT = "Payment status is not valid";
  public static final int PAGE_SIZE = 25;
  public static final int PAGE_CAP = 50;

  public static final String COUNTER = "counter";
  public static final String ONLINE = "online";
  public static final String HOSPITAL = "hospital";
  public static final int STAFF_CAP = 10;
  public static final int OWNER_CAP = 100;

  private static final List<String> COUNTER_TENDERS =
      List.of("cash", "udhaar", "card", "upi", "cod");
  private static final Map<String, String> PAY_LABELS =
      Map.of(
          "cash", "Cash",
          "udhaar", "Udhaar",
          "card", "Card",
          "upi", "UPI",
          "cod", "Cash on delivery",
          "return", "Return");
  private static final List<String> ONLINE_TENDERS = List.of("card", "upi", "cod");
  private static final Set<Integer> GST_SLABS = Set.of(0, 5, 12, 18);
  private static final BigDecimal HUNDRED = new BigDecimal("100");
  private static final BigDecimal ZERO = new BigDecimal("0.00");
  private static final int KEY_MAX = 64;

  public static final class Invalid extends RuntimeException {
    public Invalid(String message) {
      super(message);
    }
  }

  public static final class Missing extends RuntimeException {
    public Missing(String message) {
      super(message);
    }
  }

  public static final class Conflict extends RuntimeException {
    public Conflict(String message) {
      super(message);
    }
  }

  public record Adjustment(String type, BigDecimal value) {
    boolean matches(Adjustment other) {
      return type.equals(other.type) && value.compareTo(other.value) == 0;
    }
  }

  public record RequestLine(
      String productId,
      String batchNo,
      int qty,
      int looseQty,
      Adjustment discount,
      String rateBasis) {
    public RequestLine(String productId, String batchNo, int qty, Adjustment discount) {
      this(productId, batchNo, qty, 0, discount, "purchase");
    }

    private RequestLine add(int moreStrips, int moreTablets) {
      long strips = (long) qty + moreStrips;
      long tablets = (long) looseQty + moreTablets;
      if (strips > Integer.MAX_VALUE || tablets > Integer.MAX_VALUE) {
        throw new Invalid(QTY);
      }
      return new RequestLine(productId, batchNo, (int) strips, (int) tablets, discount, rateBasis);
    }
  }

  public record Request(
      String patientName,
      String patientPhone,
      String tender,
      String prescribedBy,
      String prescriptionNumber,
      Adjustment discount,
      List<RequestLine> lines) {}

  public record Shelf(
      String productId,
      String name,
      String composition,
      Boolean prescriptionRequired,
      String batchNo,
      String expiry,
      int qty,
      BigDecimal rate,
      BigDecimal mrp,
      Integer gst,
      BigDecimal onlinePrice,
      boolean sellLoose,
      int looseQty,
      Integer unitsPerPack) {

    public Shelf(
        String productId,
        String name,
        String composition,
        Boolean prescriptionRequired,
        String batchNo,
        String expiry,
        int qty,
        BigDecimal rate,
        BigDecimal mrp,
        Integer gst,
        BigDecimal onlinePrice) {
      this(
          productId,
          name,
          composition,
          prescriptionRequired,
          batchNo,
          expiry,
          qty,
          rate,
          mrp,
          gst,
          onlinePrice,
          false,
          0,
          null);
    }
  }

  /** The price is the one the customer agreed to when ordering. */
  public record OnlineLine(String productId, String batchNo, int qty, BigDecimal price) {}

  public record OnlineRequest(
      String patientName,
      String patientPhone,
      String tender,
      BigDecimal discount,
      BigDecimal fee,
      String prescribedBy,
      String prescriptionNumber,
      List<OnlineLine> lines) {}

  public record PricedLine(
      int position,
      String productId,
      String name,
      String composition,
      String batchNo,
      String expiry,
      int qty,
      BigDecimal mrp,
      BigDecimal unitPrice,
      int gst,
      BigDecimal discount,
      String offerId,
      String offerTitle,
      BigDecimal amount,
      int looseQty,
      BigDecimal looseUnitPrice,
      boolean prescription) {

    public PricedLine(
        int position,
        String productId,
        String name,
        String composition,
        String batchNo,
        String expiry,
        int qty,
        BigDecimal mrp,
        BigDecimal unitPrice,
        int gst,
        BigDecimal discount,
        String offerId,
        String offerTitle,
        BigDecimal amount) {
      this(
          position,
          productId,
          name,
          composition,
          batchNo,
          expiry,
          qty,
          mrp,
          unitPrice,
          gst,
          discount,
          offerId,
          offerTitle,
          amount,
          0,
          null,
          false);
    }
  }

  public record Priced(
      String patientName,
      String patientPhone,
      String tender,
      String prescribedBy,
      String prescriptionNumber,
      String extraType,
      BigDecimal extraValue,
      BigDecimal subtotal,
      BigDecimal discount,
      BigDecimal fee,
      BigDecimal payable,
      List<PricedLine> lines) {}

  public record Sold(
      int position,
      String productId,
      String name,
      String batchNo,
      int qty,
      int returned,
      BigDecimal amount,
      int looseQty,
      int returnedLoose,
      BigDecimal unitPrice,
      BigDecimal looseUnitPrice,
      int loosePaidQty,
      int looseFreeQty) {

    public Sold(
        int position,
        String productId,
        String name,
        String batchNo,
        int qty,
        int returned,
        BigDecimal amount) {
      this(position, productId, name, batchNo, qty, returned, amount, 0, 0, null, null, 0, 0);
    }
  }

  public record Take(
      int position,
      int billPosition,
      String productId,
      String name,
      String batchNo,
      int qty,
      int looseQty,
      int loosePaidQty,
      int looseFreeQty,
      BigDecimal amount) {

    public Take(
        int position,
        int billPosition,
        String productId,
        String name,
        String batchNo,
        int qty,
        BigDecimal amount) {
      this(position, billPosition, productId, name, batchNo, qty, 0, 0, 0, amount);
    }
  }

  private enum Base {
    NET,
    MRP,
    RATE,
    HOSPITAL
  }

  private record BatchKey(String productId, String batchNo) {}

  private record Raw(
      String productId,
      String name,
      String composition,
      String batchNo,
      String expiry,
      int qty,
      int looseQty,
      int pack,
      BigDecimal mrp,
      BigDecimal unit,
      BigDecimal looseUnit,
      BigDecimal rate,
      int gst,
      BigDecimal lineDiscount,
      String offerId,
      String offerTitle,
      boolean atMrp,
      boolean prescription) {}

  BillRules() {}

  /** Prices include GST. */
  public static BigDecimal taxable(BigDecimal amount, int gst) {
    return amount.multiply(HUNDRED).divide(BigDecimal.valueOf(100L + gst), 2, RoundingMode.HALF_UP);
  }

  public static String idempotency(String key) {
    if (key == null) {
      throw new Invalid(KEY_REQUIRED);
    }
    String trimmed = key.trim();
    if (trimmed.isEmpty()) {
      throw new Invalid(KEY_REQUIRED);
    }
    if (trimmed.length() > KEY_MAX) {
      throw new Invalid(KEY_LONG);
    }
    return trimmed;
  }

  public static String number(String prefix, int seq) {
    String head = prefix == null ? "" : prefix;
    return head + "%04d".formatted(seq);
  }

  public static String returnCode(int seq) {
    if (seq < 1000) {
      return "RET-%03d".formatted(seq);
    }
    return "RET-" + seq;
  }

  public static int nextReturn(List<String> codes) {
    int max = 0;
    for (String code : codes) {
      max = Math.max(max, Integer.parseInt(code.substring(4)));
    }
    return max + 1;
  }

  public static String money(BigDecimal amount) {
    return amount.setScale(2, RoundingMode.HALF_UP).toPlainString();
  }

  public static boolean walkIn(String name) {
    return blocked(name);
  }

  public static BigDecimal collected(
      Map<String, Object> fields, String name, String tender, BigDecimal payable) {
    Map<String, Object> body = fields == null ? Map.of() : fields;
    BigDecimal paid;
    if ("udhaar".equals(tender)) {
      paid = ZERO;
    } else if (body.get("paid") == null || "".equals(String.valueOf(body.get("paid")).trim())) {
      paid = payable;
    } else {
      paid = money(body.get("paid"), PAID);
      if (paid.compareTo(payable) > 0) {
        paid = payable;
      }
    }
    if (paid.compareTo(payable) < 0 && walkIn(name)) {
      throw new Invalid(WALK_IN_PAY);
    }
    if (paid.compareTo(payable) < 0 && "cod".equals(tender)) {
      throw new Invalid(PAID);
    }
    return paid;
  }

  public record PageQuery(int page, int size) {}

  public record Dates(LocalDate from, LocalDate to) {}

  /** Inclusive calendar dates as a half-open instant window in the pharmacy zone. */
  public record Window(Instant from, Instant to) {}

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

  public static Window window(Dates dates, ZoneId zone) {
    Instant start = dates.from() == null ? null : dates.from().atStartOfDay(zone).toInstant();
    Instant end = dates.to() == null ? null : dates.to().plusDays(1).atStartOfDay(zone).toInstant();
    return new Window(start, end);
  }

  /** Blank lists every channel. */
  public static List<String> channels(String channel) {
    if (channel == null || channel.isBlank()) {
      return List.of(COUNTER, ONLINE, HOSPITAL);
    }
    if (COUNTER.equals(channel) || ONLINE.equals(channel) || HOSPITAL.equals(channel)) {
      return List.of(channel);
    }
    throw new Invalid(CHANNEL);
  }

  /** Blank keeps every payment type. */
  public static String tenderFilter(String tender) {
    if (tender == null || tender.isBlank()) {
      return null;
    }
    if (COUNTER_TENDERS.contains(tender) || "return".equals(tender)) {
      return tender;
    }
    throw new Invalid(TENDER);
  }

  /** Blank keeps paid, unpaid, and partial bills. */
  public static String settlement(String paid) {
    if (paid == null || paid.isBlank()) {
      return null;
    }
    if ("paid".equals(paid) || "unpaid".equals(paid) || "partial".equals(paid)) {
      return paid;
    }
    throw new Invalid(SETTLEMENT);
  }

  public static String needle(String q) {
    if (q == null || q.isBlank()) {
      return null;
    }
    String folded = q.trim().toLowerCase(Locale.ROOT);
    if (folded.length() > 80) {
      throw new Invalid(QUERY);
    }
    return folded;
  }

  /** SQL LIKE pattern. `!` escapes `%`, `_`, and itself. */
  public static String like(String q) {
    String folded = needle(q);
    if (folded == null) {
      return null;
    }
    String escaped = folded.replace("!", "!!").replace("%", "!%").replace("_", "!_");
    return "%" + escaped + "%";
  }

  public static List<String> tenderHits(String needle) {
    String folded = needle(needle);
    if (folded == null) {
      return List.of();
    }
    List<String> hits = new ArrayList<>();
    for (Map.Entry<String, String> label : PAY_LABELS.entrySet()) {
      if (label.getKey().contains(folded)
          || label.getValue().toLowerCase(Locale.ROOT).contains(folded)) {
        hits.add(label.getKey());
      }
    }
    return List.copyOf(hits);
  }

  public static boolean hit(
      String needle, String number, String name, String phone, String tender) {
    String folded = needle(needle);
    if (folded == null) {
      return true;
    }
    if (contains(folded, number)
        || contains(folded, name)
        || contains(folded, phone)
        || contains(folded, tender)) {
      return true;
    }
    return tender != null && tenderHits(folded).contains(tender);
  }

  // shortcut: lines saved before the split have no free qty, upgrade if those bills must recover
  // free
  public static int[] returnSplit(Integer paidQty, Integer freeQty, int already, int take) {
    if (take == 0) {
      return new int[] {0, 0};
    }
    int free = freeQty == null ? 0 : freeQty;
    if (paidQty == null) {
      return new int[] {take, 0};
    }
    int freeStillOut = Math.max(0, free - already);
    int freeBack = Math.min(take, freeStillOut);
    return new int[] {take - freeBack, freeBack};
  }

  public static Request counter(Map<String, Object> fields) {
    Map<String, Object> body = fields == null ? Map.of() : fields;
    String name = requiredText(body.get("patientName"), NAME);
    String phone = phone(body.get("patientPhone"));
    String tender = tender(body.get("tender"), COUNTER_TENDERS);
    if ("udhaar".equals(tender) && walkIn(name)) {
      throw new Invalid(UDHAAR);
    }
    return new Request(
        name,
        phone,
        tender,
        textOrNull(body.get("prescribedBy")),
        textOrNull(body.get("prescriptionNumber")),
        adjustment(body.get("discount")),
        lines(body.get("lines")));
  }

  public static Priced price(
      Request request,
      List<Shelf> shelf,
      List<OfferWinner.Candidate> offers,
      Map<String, String> titles,
      int capPercent,
      YearMonth month) {
    Map<BatchKey, Shelf> stock = index(shelf);
    List<Raw> raw = new ArrayList<>();
    boolean prescription = false;
    BigDecimal before = ZERO;
    BigDecimal nets = ZERO;
    for (RequestLine line : request.lines()) {
      Shelf batch = located(stock, line);
      if (batch.prescriptionRequired() == null) {
        throw new Invalid(PRESCRIPTION_UNKNOWN);
      }
      int gst = sellable(batch, line.qty(), line.looseQty(), month);
      OfferWinner.Saving saving = OfferWinner.choose(batch.mrp(), line.productId(), offers);
      BigDecimal offered = saving == null ? batch.mrp() : saving.unitPrice();
      BigDecimal unit = afterLineDiscount(offered, line.discount(), capPercent);
      before = before.add(amount(offered, line, batch));
      nets = nets.add(amount(unit, line, batch));
      if (unit.signum() <= 0 || (batch.rate().signum() > 0 && unit.compareTo(batch.rate()) < 0)) {
        throw new Invalid(UNIT);
      }
      BigDecimal looseUnit = line.looseQty() > 0 ? looseUnit(batch, unit) : ZERO;
      if (Boolean.TRUE.equals(batch.prescriptionRequired())) {
        prescription = true;
      }
      String offerId = saving == null ? null : saving.id();
      String offerTitle = offerId == null ? null : titles.get(offerId);
      BigDecimal lineDiscount =
          batch
              .mrp()
              .subtract(unit)
              .multiply(BigDecimal.valueOf(line.qty()))
              .setScale(2, RoundingMode.HALF_UP);
      if (line.looseQty() > 0) {
        BigDecimal tabletMrp = perTablet(batch.mrp(), batch.unitsPerPack());
        lineDiscount =
            lineDiscount.add(
                tabletMrp
                    .subtract(looseUnit)
                    .multiply(BigDecimal.valueOf(line.looseQty()))
                    .setScale(2, RoundingMode.HALF_UP));
      }
      raw.add(
          new Raw(
              line.productId(),
              batch.name(),
              batch.composition(),
              line.batchNo(),
              batch.expiry(),
              line.qty(),
              line.looseQty(),
              batch.unitsPerPack() == null ? 0 : batch.unitsPerPack(),
              batch.mrp(),
              unit,
              looseUnit,
              batch.rate(),
              gst,
              lineDiscount,
              offerId,
              offerTitle,
              true,
              Boolean.TRUE.equals(batch.prescriptionRequired())));
    }
    if (prescription && request.prescribedBy() == null) {
      throw new Invalid(DOCTOR);
    }
    enforceWhole(request.discount(), before, nets, capPercent);
    String doctor = prescription ? request.prescribedBy() : null;
    String rx = prescription ? request.prescriptionNumber() : null;
    // Shelf GST is included in the MRP, so payable is not grossed up.
    return finish(
        request.patientName(),
        request.patientPhone(),
        request.tender(),
        doctor,
        rx,
        request.discount(),
        ZERO,
        raw,
        Base.MRP);
  }

  public static Request hospital(Map<String, Object> fields, String name, String phone) {
    Map<String, Object> body = fields == null ? Map.of() : fields;
    return new Request(
        requiredText(name, NAME),
        phone(phone),
        "udhaar",
        textOrNull(body.get("prescribedBy")),
        textOrNull(body.get("prescriptionNumber")),
        adjustment(body.get("discount")),
        lines(body.get("lines")));
  }

  public static Priced priceHospital(
      Request request, List<Shelf> shelf, int capPercent, YearMonth month) {
    Map<BatchKey, Shelf> stock = index(shelf);
    List<Raw> raw = new ArrayList<>();
    boolean prescription = false;
    boolean purchase = false;
    BigDecimal before = ZERO;
    BigDecimal nets = ZERO;
    for (RequestLine line : request.lines()) {
      Shelf batch = located(stock, line);
      if (batch.prescriptionRequired() == null) {
        throw new Invalid(PRESCRIPTION_UNKNOWN);
      }
      boolean atMrp = "mrp".equals(line.rateBasis());
      if (!atMrp) {
        purchase = true;
        if (!"none".equals(line.discount().type())) {
          throw new Invalid(DISCOUNT);
        }
        if (batch.rate().signum() <= 0) {
          throw new Invalid(RATE);
        }
      }
      int gst = sellable(batch, line.qty(), line.looseQty(), month);
      // Bill amounts include GST, and the purchase rate does not.
      BigDecimal selling = atMrp ? batch.mrp() : withTax(batch.rate(), gst);
      BigDecimal unit = afterLineDiscount(selling, line.discount(), capPercent);
      before = before.add(amount(selling, line, batch));
      nets = nets.add(amount(unit, line, batch));
      if (unit.signum() <= 0
          || (atMrp && batch.rate().signum() > 0 && unit.compareTo(batch.rate()) < 0)) {
        throw new Invalid(UNIT);
      }
      BigDecimal looseUnit = line.looseQty() > 0 ? looseUnit(batch, unit) : ZERO;
      if (Boolean.TRUE.equals(batch.prescriptionRequired())) {
        prescription = true;
      }
      BigDecimal lineDiscount =
          selling
              .subtract(unit)
              .multiply(BigDecimal.valueOf(line.qty()))
              .setScale(2, RoundingMode.HALF_UP);
      if (line.looseQty() > 0) {
        BigDecimal tabletSelling = perTablet(selling, batch.unitsPerPack());
        lineDiscount =
            lineDiscount.add(
                tabletSelling
                    .subtract(looseUnit)
                    .multiply(BigDecimal.valueOf(line.looseQty()))
                    .setScale(2, RoundingMode.HALF_UP));
      }
      raw.add(
          new Raw(
              line.productId(),
              batch.name(),
              batch.composition(),
              line.batchNo(),
              batch.expiry(),
              line.qty(),
              line.looseQty(),
              batch.unitsPerPack() == null ? 0 : batch.unitsPerPack(),
              batch.mrp(),
              unit,
              looseUnit,
              batch.rate(),
              gst,
              lineDiscount,
              null,
              null,
              atMrp,
              Boolean.TRUE.equals(batch.prescriptionRequired())));
    }
    if (purchase && !"none".equals(request.discount().type())) {
      throw new Invalid(DISCOUNT);
    }
    enforceWhole(request.discount(), before, nets, capPercent);
    String doctor = prescription ? request.prescribedBy() : null;
    String rx = prescription ? request.prescriptionNumber() : null;
    return finish(
        request.patientName(),
        request.patientPhone(),
        request.tender(),
        doctor,
        rx,
        request.discount(),
        ZERO,
        raw,
        raw.stream().anyMatch(Raw::atMrp) ? Base.HOSPITAL : Base.RATE);
  }

  public static Priced priceOnline(OnlineRequest request, List<Shelf> shelf, YearMonth month) {
    String name = requiredText(request.patientName(), NAME);
    String phone = phone(request.patientPhone());
    String tender = tender(request.tender(), ONLINE_TENDERS);
    BigDecimal discount = moneyOrZero(request.discount(), DISCOUNT);
    BigDecimal fee = moneyOrZero(request.fee(), FEE);
    Map<String, BigDecimal> agreed = new HashMap<>();
    if (request.lines() != null) {
      request.lines().forEach(line -> agreed.put(line.productId(), line.price()));
    }
    List<RequestLine> merged = merge(onlineLines(request.lines()));
    Map<BatchKey, Shelf> stock = index(shelf);
    List<Raw> raw = new ArrayList<>();
    boolean prescription = false;
    for (RequestLine line : merged) {
      Shelf batch = located(stock, line);
      int gst = sellable(batch, line.qty(), 0, month);
      if (Boolean.TRUE.equals(batch.prescriptionRequired())) {
        prescription = true;
      }
      BigDecimal price = agreed.get(line.productId());
      if (price == null || price.signum() <= 0) {
        throw new Invalid(ONLINE_PRICE);
      }
      if (price.compareTo(batch.mrp()) > 0) {
        throw new Invalid(ABOVE_MRP);
      }
      BigDecimal unit = price.setScale(2, RoundingMode.HALF_UP);
      raw.add(
          new Raw(
              line.productId(),
              batch.name(),
              batch.composition(),
              line.batchNo(),
              batch.expiry(),
              line.qty(),
              0,
              0,
              batch.mrp(),
              unit,
              ZERO,
              batch.rate(),
              gst,
              ZERO,
              null,
              null,
              false,
              Boolean.TRUE.equals(batch.prescriptionRequired())));
    }
    Adjustment extra =
        discount.signum() == 0 ? new Adjustment("none", ZERO) : new Adjustment("flat", discount);
    return finish(
        name,
        phone,
        tender,
        prescription ? request.prescribedBy() : null,
        prescription ? request.prescriptionNumber() : null,
        extra,
        fee,
        raw,
        Base.NET);
  }

  public static BigDecimal refund(BigDecimal lineAmount, int qty, int already, int take) {
    if (take < 1 || already < 0 || already + take > qty) {
      throw new Invalid(RETURN_OVER);
    }
    int paise = lineAmount.movePointRight(2).setScale(0, RoundingMode.UNNECESSARY).intValueExact();
    int base = Math.floorDiv(paise, qty);
    int remainder = Math.floorMod(paise, qty);
    int sum = 0;
    for (int index = already; index < already + take; index++) {
      sum += base + (index < remainder ? 1 : 0);
    }
    return BigDecimal.valueOf(sum, 2);
  }

  public static BigDecimal refundParts(
      BigDecimal lineAmount,
      BigDecimal stripPrice,
      BigDecimal tabletPrice,
      int strips,
      int tablets,
      int returnedStrips,
      int returnedTablets,
      int takeStrips,
      int takeTablets) {
    if (tablets == 0 || tabletPrice == null) {
      return refund(lineAmount, strips, returnedStrips, takeStrips);
    }
    int amountPaise = paise(lineAmount);
    long weight = (long) paise(stripPrice) * strips + (long) paise(tabletPrice) * tablets;
    int stripShare =
        weight == 0 ? 0 : (int) ((amountPaise * (long) paise(stripPrice) * strips) / weight);
    int tabletShare = amountPaise - stripShare;
    int sum = 0;
    if (takeStrips > 0) {
      sum += paise(refund(BigDecimal.valueOf(stripShare, 2), strips, returnedStrips, takeStrips));
    }
    if (takeTablets > 0) {
      sum +=
          paise(refund(BigDecimal.valueOf(tabletShare, 2), tablets, returnedTablets, takeTablets));
    }
    return BigDecimal.valueOf(sum, 2);
  }

  private static int paise(BigDecimal amount) {
    return amount.movePointRight(2).setScale(0, RoundingMode.UNNECESSARY).intValueExact();
  }

  public static List<Take> quote(Map<String, Object> fields, List<Sold> sold) {
    if (fields == null) {
      throw new Invalid(LINES);
    }
    Object rawLines = fields.get("lines");
    if (!(rawLines instanceof List<?> rows) || rows.isEmpty()) {
      throw new Invalid(LINES);
    }
    Map<Integer, Sold> byPosition = new HashMap<>();
    for (Sold row : sold) {
      byPosition.put(row.position(), row);
    }
    Set<Integer> seen = new HashSet<>();
    List<Take> takes = new ArrayList<>();
    for (Object row : rows) {
      if (!(row instanceof Map<?, ?> line)) {
        throw new Invalid(RETURN_OVER);
      }
      int position = position(line.get("position"));
      int qty = returnCount(line.get("qty"));
      if (!seen.add(position) || !byPosition.containsKey(position)) {
        throw new Invalid(RETURN_OVER);
      }
      Sold source = byPosition.get(position);
      int loose = looseQty(line.get("looseQty"));
      if (qty == 0 && loose == 0) {
        throw new Invalid(QTY);
      }
      if (qty > source.qty() - source.returned()
          || loose > source.looseQty() - source.returnedLoose()) {
        throw new Invalid(RETURN_OVER);
      }
      int[] looseSplit =
          returnSplit(source.loosePaidQty(), source.looseFreeQty(), source.returnedLoose(), loose);
      takes.add(
          new Take(
              takes.size(),
              position,
              source.productId(),
              source.name(),
              source.batchNo(),
              qty,
              loose,
              looseSplit[0],
              looseSplit[1],
              refundParts(
                  source.amount(),
                  source.unitPrice(),
                  source.looseUnitPrice(),
                  source.qty(),
                  source.looseQty(),
                  source.returned(),
                  source.returnedLoose(),
                  qty,
                  loose)));
    }
    return List.copyOf(takes);
  }

  private static Priced finish(
      String name,
      String phone,
      String tender,
      String doctor,
      String rx,
      Adjustment extra,
      BigDecimal fee,
      List<Raw> raw,
      Base base) {
    BigDecimal subtotal = ZERO;
    BigDecimal lineDiscounts = ZERO;
    BigDecimal nets = ZERO;
    BigDecimal floor = ZERO;
    List<BigDecimal> netList = new ArrayList<>();
    for (Raw line : raw) {
      BigDecimal looseUnit = line.looseUnit();
      BigDecimal net =
          line.unit()
              .multiply(BigDecimal.valueOf(line.qty()))
              .add(looseUnit.multiply(BigDecimal.valueOf(line.looseQty())));
      BigDecimal mrpAmount = line.mrp().multiply(BigDecimal.valueOf(line.qty()));
      if (line.looseQty() > 0) {
        mrpAmount =
            mrpAmount.add(
                perTablet(line.mrp(), line.pack()).multiply(BigDecimal.valueOf(line.looseQty())));
      }
      BigDecimal gross =
          base == Base.NET || base == Base.RATE || (base == Base.HOSPITAL && !line.atMrp())
              ? net
              : mrpAmount;
      subtotal = subtotal.add(gross);
      lineDiscounts = lineDiscounts.add(line.lineDiscount());
      nets = nets.add(net);
      netList.add(net);
      if (line.rate().signum() > 0) {
        floor = floor.add(line.rate().multiply(BigDecimal.valueOf(line.qty())));
        if (line.looseQty() > 0) {
          floor =
              floor.add(
                  perTablet(line.rate(), line.pack())
                      .multiply(BigDecimal.valueOf(line.looseQty())));
        }
      }
    }
    BigDecimal extraAmount = take(nets, extra);
    BigDecimal discount = lineDiscounts.add(extraAmount).setScale(2, RoundingMode.HALF_UP);
    BigDecimal payable = subtotal.subtract(discount).add(fee).setScale(2, RoundingMode.HALF_UP);
    boolean floorCheck = base == Base.MRP || base == Base.HOSPITAL;
    if (floorCheck) {
      if (payable.compareTo(floor) < 0) {
        throw new Invalid(FLOOR);
      }
    } else if (payable.signum() < 0) {
      throw new Invalid(DISCOUNT);
    }
    List<BigDecimal> amounts = shares(netList, payable);
    List<PricedLine> lines = new ArrayList<>();
    for (int index = 0; index < raw.size(); index++) {
      Raw line = raw.get(index);
      lines.add(
          new PricedLine(
              index,
              line.productId(),
              line.name(),
              line.composition(),
              line.batchNo(),
              line.expiry(),
              line.qty(),
              line.mrp(),
              line.unit(),
              line.gst(),
              line.lineDiscount(),
              line.offerId(),
              line.offerTitle(),
              amounts.get(index),
              line.looseQty(),
              line.looseQty() == 0 ? null : line.looseUnit(),
              line.prescription()));
    }
    return new Priced(
        name,
        phone,
        tender,
        doctor,
        rx,
        extra.type(),
        extra.value(),
        subtotal.setScale(2, RoundingMode.HALF_UP),
        discount,
        fee,
        payable,
        List.copyOf(lines));
  }

  private static List<BigDecimal> shares(List<BigDecimal> nets, BigDecimal payable) {
    BigDecimal total = ZERO;
    for (BigDecimal net : nets) {
      total = total.add(net);
    }
    List<BigDecimal> amounts = new ArrayList<>();
    BigDecimal used = ZERO;
    for (int index = 0; index < nets.size(); index++) {
      if (index == nets.size() - 1) {
        amounts.add(payable.subtract(used).setScale(2, RoundingMode.HALF_UP));
      } else {
        BigDecimal share = payable.multiply(nets.get(index)).divide(total, 2, RoundingMode.HALF_UP);
        used = used.add(share);
        amounts.add(share);
      }
    }
    return amounts;
  }

  private static Shelf located(Map<BatchKey, Shelf> stock, RequestLine line) {
    Shelf batch = stock.get(new BatchKey(line.productId(), line.batchNo()));
    if (batch == null) {
      throw new Missing(BATCH_MISSING);
    }
    return batch;
  }

  private static int sellable(Shelf batch, int qty, int looseQty, YearMonth month) {
    int gst = gst(batch.gst());
    if (expired(batch.expiry(), month)) {
      throw new Invalid(EXPIRED);
    }
    if (looseQty > 0) {
      if (!batch.sellLoose() || batch.unitsPerPack() == null) {
        throw new Invalid(NOT_LOOSE);
      }
      if (looseQty >= batch.unitsPerPack()) {
        throw new Invalid(LOOSE_PART);
      }
      int extra = looseQty > batch.looseQty() ? 1 : 0;
      if (qty + extra > batch.qty()) {
        throw new Conflict(SHORT);
      }
      return gst;
    }
    if (qty > batch.qty()) {
      throw new Conflict(SHORT);
    }
    return gst;
  }

  private static BigDecimal looseUnit(Shelf batch, BigDecimal stripUnit) {
    BigDecimal tablet = perTablet(stripUnit, batch.unitsPerPack());
    if (tablet.signum() <= 0) {
      throw new Invalid(UNIT);
    }
    return tablet;
  }

  private static BigDecimal perTablet(BigDecimal strip, int pack) {
    return strip.divide(BigDecimal.valueOf(pack), 2, RoundingMode.HALF_UP);
  }

  private static BigDecimal afterLineDiscount(BigDecimal unit, Adjustment discount, int cap) {
    enforceCap(discount, unit, cap);
    return unit.subtract(take(unit, discount)).setScale(2, RoundingMode.HALF_UP);
  }

  private static void enforceCap(Adjustment discount, BigDecimal unit, int capPercent) {
    if ("none".equals(discount.type())) {
      return;
    }
    BigDecimal limit = BigDecimal.valueOf(capPercent);
    if ("percent".equals(discount.type())) {
      if (discount.value().compareTo(limit) > 0) {
        throw new Invalid(CAP);
      }
      return;
    }
    if (discount.value().multiply(HUNDRED).compareTo(unit.multiply(limit)) > 0) {
      throw new Invalid(CAP);
    }
  }

  /** The limit covers the line discounts and the bill discount together. Offers do not count. */
  private static void enforceWhole(
      Adjustment extra, BigDecimal before, BigDecimal nets, int capPercent) {
    if ("none".equals(extra.type()) || capPercent >= OWNER_CAP) {
      return;
    }
    BigDecimal allowed =
        before.multiply(BigDecimal.valueOf(capPercent)).divide(HUNDRED, 2, RoundingMode.HALF_UP);
    if (before.subtract(nets).add(take(nets, extra)).compareTo(allowed) > 0) {
      throw new Invalid(CAP);
    }
  }

  private static BigDecimal amount(BigDecimal unit, RequestLine line, Shelf batch) {
    BigDecimal amount = unit.multiply(BigDecimal.valueOf(line.qty()));
    return line.looseQty() == 0
        ? amount
        : amount.add(
            perTablet(unit, batch.unitsPerPack()).multiply(BigDecimal.valueOf(line.looseQty())));
  }

  private static BigDecimal withTax(BigDecimal rate, int gst) {
    return rate.multiply(BigDecimal.valueOf(100L + gst)).divide(HUNDRED, 2, RoundingMode.HALF_UP);
  }

  private static BigDecimal take(BigDecimal base, Adjustment discount) {
    if ("percent".equals(discount.type())) {
      return base.multiply(discount.value()).divide(HUNDRED, 2, RoundingMode.HALF_UP);
    }
    if ("flat".equals(discount.type())) {
      return discount.value();
    }
    return ZERO;
  }

  private static Map<BatchKey, Shelf> index(List<Shelf> shelves) {
    Map<BatchKey, Shelf> map = new HashMap<>();
    for (Shelf shelf : shelves) {
      map.put(new BatchKey(shelf.productId(), shelf.batchNo()), shelf);
    }
    return map;
  }

  private static List<RequestLine> lines(Object value) {
    if (!(value instanceof List<?> rows) || rows.isEmpty()) {
      throw new Invalid(LINES);
    }
    List<RequestLine> parsed = new ArrayList<>();
    for (Object row : rows) {
      parsed.add(line(row));
    }
    return merge(parsed);
  }

  private static List<RequestLine> onlineLines(List<OnlineLine> lines) {
    if (lines == null || lines.isEmpty()) {
      throw new Invalid(LINES);
    }
    List<RequestLine> parsed = new ArrayList<>();
    for (OnlineLine line : lines) {
      if (line.qty() < 1) {
        throw new Invalid(QTY);
      }
      parsed.add(
          new RequestLine(
              requiredText(line.productId(), PRODUCT),
              requiredText(line.batchNo(), BATCH),
              line.qty(),
              new Adjustment("none", ZERO)));
    }
    return parsed;
  }

  private static List<RequestLine> merge(List<RequestLine> lines) {
    Map<BatchKey, RequestLine> merged = new LinkedHashMap<>();
    for (RequestLine line : lines) {
      BatchKey key = new BatchKey(line.productId(), line.batchNo());
      RequestLine prior = merged.get(key);
      if (prior == null) {
        merged.put(key, line);
        continue;
      }
      if (!prior.discount().matches(line.discount())
          || !prior.rateBasis().equals(line.rateBasis())) {
        throw new Invalid(DUPLICATE);
      }
      merged.put(key, prior.add(line.qty(), line.looseQty()));
    }
    return List.copyOf(merged.values());
  }

  private static RequestLine line(Object row) {
    if (!(row instanceof Map<?, ?> fields)) {
      throw new Invalid(BATCH);
    }
    int strips = count(fields.get("qty"));
    int tablets = looseQty(fields.get("looseQty"));
    if (strips + tablets < 1) {
      throw new Invalid(QTY);
    }
    return new RequestLine(
        requiredText(fields.get("productId"), PRODUCT),
        requiredText(fields.get("batchNo"), BATCH),
        strips,
        tablets,
        adjustment(fields.get("discount")),
        rateBasis(fields.get("rate")));
  }

  private static String rateBasis(Object value) {
    if (value == null) {
      return "purchase";
    }
    if (!(value instanceof String raw)) {
      throw new Invalid(RATE_KIND);
    }
    String kind = raw.trim().toLowerCase(Locale.ROOT);
    if (kind.isEmpty() || "purchase".equals(kind)) {
      return "purchase";
    }
    if ("mrp".equals(kind)) {
      return "mrp";
    }
    throw new Invalid(RATE_KIND);
  }

  private static boolean blocked(String name) {
    return "Walk-in".equals(name) || "Walk - In".equals(name) || "Kiosk (self-order)".equals(name);
  }

  private static boolean expired(String expiry, YearMonth month) {
    if (expiry == null || expiry.isBlank()) {
      return true;
    }
    try {
      return YearMonth.parse(expiry).isBefore(month);
    } catch (DateTimeException exception) {
      return true;
    }
  }

  private static int gst(Integer rate) {
    if (rate == null) {
      throw new Invalid(GST_UNKNOWN);
    }
    if (!GST_SLABS.contains(rate)) {
      throw new Invalid(GST);
    }
    return rate;
  }

  private static Adjustment adjustment(Object value) {
    if (value == null) {
      return new Adjustment("none", ZERO);
    }
    if (!(value instanceof Map<?, ?> fields)) {
      throw new Invalid(DISCOUNT);
    }
    Object rawType = fields.get("type");
    String kind = "none";
    if (rawType != null) {
      if (!(rawType instanceof String text)) {
        throw new Invalid(DISCOUNT);
      }
      kind = text.trim();
      if (kind.isEmpty()) {
        kind = "none";
      }
    }
    if (!"none".equals(kind) && !"percent".equals(kind) && !"flat".equals(kind)) {
      throw new Invalid(DISCOUNT);
    }
    if ("none".equals(kind)) {
      return new Adjustment("none", ZERO);
    }
    BigDecimal amount = money(fields.get("value"), DISCOUNT);
    if ("percent".equals(kind) && amount.compareTo(HUNDRED) > 0) {
      throw new Invalid(DISCOUNT);
    }
    return new Adjustment(kind, amount);
  }

  private static BigDecimal money(Object value, String message) {
    if (!(value instanceof String raw)) {
      throw new Invalid(message);
    }
    String trimmed = raw.trim();
    if (trimmed.isEmpty()) {
      throw new Invalid(message);
    }
    try {
      BigDecimal parsed = new BigDecimal(trimmed);
      if (parsed.signum() < 0) {
        throw new Invalid(message);
      }
      return parsed.setScale(2, RoundingMode.UNNECESSARY);
    } catch (NumberFormatException | ArithmeticException exception) {
      throw new Invalid(message);
    }
  }

  private static BigDecimal moneyOrZero(BigDecimal value, String message) {
    if (value == null) {
      return ZERO;
    }
    try {
      BigDecimal scaled = value.setScale(2, RoundingMode.UNNECESSARY);
      if (scaled.signum() < 0) {
        throw new Invalid(message);
      }
      return scaled;
    } catch (ArithmeticException exception) {
      throw new Invalid(message);
    }
  }

  private static String tender(Object value, List<String> allowed) {
    if (!(value instanceof String raw) || !allowed.contains(raw)) {
      throw new Invalid(TENDER);
    }
    return raw;
  }

  public static String customerPhone(String value) {
    return phone(value);
  }

  private static String phone(Object value) {
    if (!(value instanceof String raw) || !raw.trim().matches("[0-9]{10}")) {
      throw new Invalid(PHONE);
    }
    return raw.trim();
  }

  private static String requiredText(Object value, String message) {
    if (!(value instanceof String raw)) {
      throw new Invalid(message);
    }
    String trimmed = raw.trim();
    if (trimmed.isEmpty()) {
      throw new Invalid(message);
    }
    return trimmed;
  }

  private static String textOrNull(Object value) {
    if (!(value instanceof String raw)) {
      return null;
    }
    String trimmed = raw.trim();
    return trimmed.isEmpty() ? null : trimmed;
  }

  private static int count(Object value) {
    int number = wholeNumber(value);
    return number;
  }

  private static int looseQty(Object value) {
    if (value == null) {
      return 0;
    }
    return wholeNumber(value);
  }

  private static int wholeNumber(Object value) {
    if (!(value instanceof Integer number) || number < 0) {
      throw new Invalid(QTY);
    }
    return number;
  }

  private static int returnCount(Object value) {
    if (value == null) {
      return 0;
    }
    return wholeNumber(value);
  }

  private static int position(Object value) {
    if (!(value instanceof Integer number) || number < 0) {
      throw new Invalid(RETURN_OVER);
    }
    return number;
  }

  private static int pageNumber(String raw) {
    if (raw == null || raw.isBlank()) {
      return 1;
    }
    return positive(raw);
  }

  private static int pageSize(String raw) {
    if (raw == null || raw.isBlank()) {
      return PAGE_SIZE;
    }
    return Math.min(positive(raw), PAGE_CAP);
  }

  private static int positive(String raw) {
    try {
      int value = Integer.parseInt(raw.trim());
      if (value < 1) {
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

  private static boolean contains(String needle, String value) {
    return value != null && value.toLowerCase(Locale.ROOT).contains(needle);
  }

  public record SaleCsvRow(
      String channel,
      String number,
      String customer,
      String phone,
      String tender,
      String soldAt,
      int items,
      String payable) {}

  public static String csv(List<SaleCsvRow> rows) {
    StringBuilder out =
        new StringBuilder("channel,number,customer,phone,tender,soldAt,items,payable\n");
    for (SaleCsvRow row : rows) {
      out.append(cell(row.channel()))
          .append(',')
          .append(cell(row.number()))
          .append(',')
          .append(cell(row.customer()))
          .append(',')
          .append(cell(row.phone()))
          .append(',')
          .append(cell(row.tender()))
          .append(',')
          .append(cell(row.soldAt()))
          .append(',')
          .append(row.items())
          .append(',')
          .append(cell(row.payable()))
          .append('\n');
    }
    return out.toString();
  }

  private static String cell(String value) {
    return "\"" + Csv.text(value).replace("\"", "\"\"") + "\"";
  }
}
