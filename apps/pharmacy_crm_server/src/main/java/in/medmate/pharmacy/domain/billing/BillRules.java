package in.medmate.pharmacy.domain.billing;

import in.medmate.pharmacy.domain.offers.OfferWinner;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.DateTimeException;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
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
  public static final String LINES = "A line is required";
  public static final String BATCH = "Batch is required";
  public static final String PRODUCT = "Product is required";
  public static final String QTY = "Quantity is not valid";
  public static final String DISCOUNT = "Discount is not valid";
  public static final String CAP = "Line discount is above the cap";
  public static final String PRESCRIPTION_UNKNOWN = "Prescription status is unknown";
  public static final String GST_UNKNOWN = "GST rate is unknown";
  public static final String GST = "GST rate is not valid";
  public static final String EXPIRED = "Batch is expired";
  public static final String BATCH_MISSING = "Batch was not found";
  public static final String SHORT = "Not enough stock";
  public static final String DOCTOR = "Prescribed by is required";
  public static final String RX = "Prescription number is required";
  public static final String UNIT = "Unit price is below cost";
  public static final String FLOOR = "Discount is below cost";
  public static final String DUPLICATE = "Line discount does not match";
  public static final String KEY_REQUIRED = "Idempotency key is required";
  public static final String KEY_LONG = "Idempotency key is too long";
  public static final String ORDER = "Order is required";
  public static final String ACTOR = "Actor is required";
  public static final String ONLINE_PRICE = "Online price is not set";
  public static final String FEE = "Fee is not valid";
  public static final String RETURN_OVER = "Return is more than the quantity sold";
  public static final String REFERENCE = "Card and UPI need a reference number.";
  public static final String REFERENCE_BAD = "Reference number is not valid.";

  public static final String COUNTER = "counter";
  public static final String ONLINE = "online";
  public static final int STAFF_CAP = 10;
  public static final int OWNER_CAP = 100;

  private static final List<String> COUNTER_TENDERS =
      List.of("cash", "udhaar", "card", "upi", "cod");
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

  public record RequestLine(String productId, String batchNo, int qty, Adjustment discount) {
    private RequestLine add(int more) {
      long sum = (long) qty + more;
      if (sum > Integer.MAX_VALUE) {
        throw new Invalid(QTY);
      }
      return new RequestLine(productId, batchNo, (int) sum, discount);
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
      BigDecimal onlinePrice) {}

  public record OnlineLine(String productId, String batchNo, int qty) {}

  public record OnlineRequest(
      String patientName,
      String patientPhone,
      String tender,
      BigDecimal discount,
      BigDecimal fee,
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
      BigDecimal amount) {}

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
      BigDecimal amount) {}

  public record Take(
      int position,
      int billPosition,
      String productId,
      String name,
      String batchNo,
      int qty,
      BigDecimal amount) {}

  private record BatchKey(String productId, String batchNo) {}

  private record Raw(
      String productId,
      String name,
      String composition,
      String batchNo,
      String expiry,
      int qty,
      BigDecimal mrp,
      BigDecimal unit,
      BigDecimal rate,
      int gst,
      BigDecimal lineDiscount,
      String offerId,
      String offerTitle) {}

  BillRules() {}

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
      return "SRT-%03d".formatted(seq);
    }
    return "SRT-" + seq;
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

  public static String tenderReference(String channel, String tender, Object raw) {
    String value = null;
    if (raw instanceof String text) {
      String trimmed = text.trim();
      value = trimmed.isEmpty() ? null : trimmed;
    } else if (raw != null) {
      String trimmed = String.valueOf(raw).trim();
      value = trimmed.isEmpty() ? null : trimmed;
    }
    boolean required = COUNTER.equals(channel) && ("card".equals(tender) || "upi".equals(tender));
    if (!required) {
      return null;
    }
    if (value == null) {
      throw new Invalid(REFERENCE);
    }
    if (!value.matches("[A-Za-z0-9/\\-]{1,40}")) {
      throw new Invalid(REFERENCE_BAD);
    }
    return value;
  }

  // shortcut: lines saved before the split have no free qty, upgrade if those bills must recover
  // free
  public static int[] returnSplit(Integer paidQty, Integer freeQty, int already, int take) {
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
    if ("udhaar".equals(tender) && blocked(name)) {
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
    for (RequestLine line : request.lines()) {
      Shelf batch = located(stock, line);
      if (batch.prescriptionRequired() == null) {
        throw new Invalid(PRESCRIPTION_UNKNOWN);
      }
      int gst = sellable(batch, line.qty(), month);
      OfferWinner.Saving saving = OfferWinner.choose(batch.mrp(), line.productId(), offers);
      BigDecimal unit = saving == null ? batch.mrp() : saving.unitPrice();
      unit = afterLineDiscount(unit, line.discount(), capPercent);
      if (unit.signum() <= 0 || (batch.rate().signum() > 0 && unit.compareTo(batch.rate()) < 0)) {
        throw new Invalid(UNIT);
      }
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
      raw.add(
          new Raw(
              line.productId(),
              batch.name(),
              batch.composition(),
              line.batchNo(),
              batch.expiry(),
              line.qty(),
              batch.mrp(),
              unit,
              batch.rate(),
              gst,
              lineDiscount,
              offerId,
              offerTitle));
    }
    String doctor = prescription ? required(request.prescribedBy(), DOCTOR) : null;
    String rx = prescription ? required(request.prescriptionNumber(), RX) : null;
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
        true);
  }

  // shortcut: online orders already checked the prescription, upgrade if an order can skip it
  public static Priced priceOnline(OnlineRequest request, List<Shelf> shelf, YearMonth month) {
    String name = requiredText(request.patientName(), NAME);
    String phone = phone(request.patientPhone());
    String tender = tender(request.tender(), ONLINE_TENDERS);
    BigDecimal discount = moneyOrZero(request.discount(), DISCOUNT);
    BigDecimal fee = moneyOrZero(request.fee(), FEE);
    List<RequestLine> merged = merge(onlineLines(request.lines()));
    Map<BatchKey, Shelf> stock = index(shelf);
    List<Raw> raw = new ArrayList<>();
    for (RequestLine line : merged) {
      Shelf batch = located(stock, line);
      int gst = sellable(batch, line.qty(), month);
      if (batch.onlinePrice() == null || batch.onlinePrice().signum() <= 0) {
        throw new Invalid(ONLINE_PRICE);
      }
      BigDecimal unit = batch.onlinePrice().setScale(2, RoundingMode.HALF_UP);
      raw.add(
          new Raw(
              line.productId(),
              batch.name(),
              batch.composition(),
              line.batchNo(),
              batch.expiry(),
              line.qty(),
              batch.mrp(),
              unit,
              batch.rate(),
              gst,
              ZERO,
              null,
              null));
    }
    Adjustment extra =
        discount.signum() == 0 ? new Adjustment("none", ZERO) : new Adjustment("flat", discount);
    return finish(name, phone, tender, null, null, extra, fee, raw, false);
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
      int qty = returnQty(line.get("qty"));
      if (!seen.add(position) || !byPosition.containsKey(position)) {
        throw new Invalid(RETURN_OVER);
      }
      Sold source = byPosition.get(position);
      if (qty > source.qty() - source.returned()) {
        throw new Invalid(RETURN_OVER);
      }
      takes.add(
          new Take(
              takes.size(),
              position,
              source.productId(),
              source.name(),
              source.batchNo(),
              qty,
              refund(source.amount(), source.qty(), source.returned(), qty)));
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
      boolean costFloor) {
    BigDecimal subtotal = ZERO;
    BigDecimal lineDiscounts = ZERO;
    BigDecimal nets = ZERO;
    BigDecimal floor = ZERO;
    List<BigDecimal> netList = new ArrayList<>();
    for (Raw line : raw) {
      BigDecimal net = line.unit().multiply(BigDecimal.valueOf(line.qty()));
      BigDecimal mrpAmount = line.mrp().multiply(BigDecimal.valueOf(line.qty()));
      subtotal = subtotal.add(costFloor ? mrpAmount : net);
      lineDiscounts = lineDiscounts.add(line.lineDiscount());
      nets = nets.add(net);
      netList.add(net);
      if (line.rate().signum() > 0) {
        floor = floor.add(line.rate().multiply(BigDecimal.valueOf(line.qty())));
      }
    }
    BigDecimal extraAmount = take(nets, extra);
    BigDecimal discount = lineDiscounts.add(extraAmount).setScale(2, RoundingMode.HALF_UP);
    BigDecimal payable = subtotal.subtract(discount).add(fee).setScale(2, RoundingMode.HALF_UP);
    if (costFloor) {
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
              amounts.get(index)));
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

  private static int sellable(Shelf batch, int qty, YearMonth month) {
    int gst = gst(batch.gst());
    if (expired(batch.expiry(), month)) {
      throw new Invalid(EXPIRED);
    }
    if (qty > batch.qty()) {
      throw new Conflict(SHORT);
    }
    return gst;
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
      if (!prior.discount().matches(line.discount())) {
        throw new Invalid(DUPLICATE);
      }
      merged.put(key, prior.add(line.qty()));
    }
    return List.copyOf(merged.values());
  }

  private static RequestLine line(Object row) {
    if (!(row instanceof Map<?, ?> fields)) {
      throw new Invalid(BATCH);
    }
    return new RequestLine(
        requiredText(fields.get("productId"), PRODUCT),
        requiredText(fields.get("batchNo"), BATCH),
        qty(fields.get("qty")),
        adjustment(fields.get("discount")));
  }

  private static boolean blocked(String name) {
    return "Walk-in".equals(name) || "Kiosk (self-order)".equals(name);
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

  private static String required(String value, String message) {
    if (value == null) {
      throw new Invalid(message);
    }
    return value;
  }

  private static int qty(Object value) {
    if (!(value instanceof Integer number) || number < 1) {
      throw new Invalid(QTY);
    }
    return number;
  }

  private static int returnQty(Object value) {
    if (!(value instanceof Integer number) || number < 1) {
      throw new Invalid(QTY);
    }
    return number;
  }

  private static int position(Object value) {
    if (!(value instanceof Integer number) || number < 0) {
      throw new Invalid(RETURN_OVER);
    }
    return number;
  }
}
