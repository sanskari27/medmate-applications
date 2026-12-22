package in.medmate.pharmacy.domain.crm;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

public final class PatientRules {

  public static final String READ = "patients:read";
  public static final String UPDATE = "patients:update";
  public static final String CANNOT_READ = "Patients cannot be read";
  public static final String CANNOT_UPDATE = "Patients cannot be updated";
  public static final String PHARMACY_MISSING = "Pharmacy was not found";
  public static final String NOT_FOUND = "Patient was not found";
  public static final String PROFILE = "Profile is not valid";
  public static final String REPAYMENT = "Repayment is not valid";
  public static final String TOO_MUCH = "Repayment is more than the balance";
  public static final String REMINDER = "Reminder is not valid";
  public static final String NO_POINTS = "No points to redeem";
  public static final String NOTHING_OWED = "Nothing is outstanding";
  public static final String FEEDBACK = "Feedback is not valid";
  public static final String CAMPAIGN = "Campaign is not valid";
  public static final String SORT = "Sort is not valid";
  public static final String FILTER = "Filter is not valid";
  public static final String PAGE = "Page is not valid";
  public static final String KEY_REQUIRED = "Idempotency key is required";
  public static final String KEY_LONG = "Idempotency key is too long";
  public static final String LIMIT = "Udhaar is above the credit limit";

  private static final BigDecimal ZERO = new BigDecimal("0.00");
  private static final BigDecimal HUNDRED = new BigDecimal("100");
  private static final int KEY_MAX = 64;
  private static final int PAGE_SIZE = 25;
  private static final long DAY_MILLIS = 86_400_000L;
  private static final List<String> SORTS = List.of("spent", "orders", "recent");
  private static final List<String> SEGMENTS =
      List.of("all", "chronic", "high-value", "lapsed", "new", "credit", "regular");
  private static final List<String> TENDERS = List.of("cash", "upi", "card");
  private static final List<String> KINDS = List.of("refill", "adherence", "followup", "winback");
  private static final List<String> CHANNELS = List.of("whatsapp", "sms");
  private static final List<String> GENDERS = List.of("Male", "Female", "Other");

  public record Fact(
      String phone,
      String name,
      int orders,
      int units,
      BigDecimal spent,
      BigDecimal paidSpend,
      boolean rx,
      Instant firstAt,
      Instant lastAt,
      BigDecimal udhaarGiven,
      BigDecimal udhaarReturned,
      BigDecimal repaid,
      int redeemedPoints,
      Integer age,
      String gender,
      String bloodGroup,
      String conditions,
      String allergies,
      String note,
      boolean consent,
      boolean chronic) {}

  public record Derived(
      String phone,
      String name,
      int orders,
      int units,
      BigDecimal spent,
      boolean rx,
      Instant firstAt,
      Instant lastAt,
      int points,
      int availablePoints,
      String tier,
      List<String> segments,
      BigDecimal outstanding,
      long daysSince,
      BigDecimal given,
      BigDecimal repaid,
      BigDecimal redeemed,
      int r,
      int f,
      int m,
      int score,
      Integer age,
      String gender,
      String bloodGroup,
      String conditions,
      String allergies,
      String note,
      boolean consent,
      boolean chronic) {}

  public record UdhaarBill(
      String phone, String number, Instant soldAt, BigDecimal payable, BigDecimal returned) {}

  public record Summary(
      int named,
      BigDecimal lifetimeSales,
      int repeat,
      int chronic,
      BigDecimal creditOutstanding,
      int active30,
      int atRisk,
      long refillsDue,
      int loyaltyPoints,
      BigDecimal avgRating) {}

  public record Bucket(String key, String label, BigDecimal amount, int count) {}

  public record Page(int page, int size) {}

  public record Query(String q, String sort, String segment) {}

  public record Split(BigDecimal paid, BigDecimal udhaar) {}

  public record Profile(
      Integer age,
      String gender,
      String bloodGroup,
      String dob,
      String address,
      String conditions,
      String allergies,
      String note,
      boolean consent,
      boolean chronic,
      BigDecimal creditLimit) {}

  public record Repayment(BigDecimal amount, String mode, String note) {}

  public record Reminder(String kind, String channel, Instant runAt) {}

  public record FeedbackNote(int rating, Integer nps, String comment) {}

  public record CampaignDraft(String segment, String channel, String message, String offerLabel) {}

  public record ReminderMark(String kind, Instant runAt, Instant sentAt) {}

  public record SaleHit(
      String phone, String number, Instant soldAt, BigDecimal payable, String tender, int units) {}

  public record CampaignHit(String id, Instant runAt, Set<String> phones) {}

  public record LedgerLine(Instant at, String kind, String label, BigDecimal amount, String ref) {}

  public record RepaymentHit(
      Instant at, String code, String mode, String note, BigDecimal amount) {}

  public record RedemptionHit(Instant at, String id, int points) {}

  public static final class Invalid extends RuntimeException {
    public Invalid(String message) {
      super(message);
    }
  }

  private PatientRules() {}

  public static boolean included(String name) {
    return name != null
        && !name.isBlank()
        && !"Walk-in".equals(name)
        && !"Walk - In".equals(name)
        && !"Kiosk (self-order)".equals(name);
  }

  public static void allowUdhaar(
      String tender, BigDecimal outstanding, BigDecimal limit, BigDecimal payable) {
    if (!"udhaar".equals(tender)) {
      return;
    }
    if (outstanding.add(payable).compareTo(limit) > 0) {
      throw new Invalid(LIMIT);
    }
  }

  public static Split split(String tender, BigDecimal payable) {
    return split(tender, payable, "udhaar".equals(tender) ? ZERO : payable);
  }

  public static Split split(String tender, BigDecimal payable, BigDecimal paid) {
    BigDecimal collected = paid == null ? ("udhaar".equals(tender) ? ZERO : payable) : paid;
    if (collected.signum() < 0) {
      collected = ZERO;
    }
    if (collected.compareTo(payable) > 0) {
      collected = payable;
    }
    return new Split(collected, payable.subtract(collected));
  }

  public static boolean prescribed(String prescribedBy) {
    return prescribedBy != null && !prescribedBy.isBlank();
  }

  public static int points(BigDecimal paidSpend) {
    if (paidSpend.signum() <= 0) {
      return 0;
    }
    return paidSpend.divide(HUNDRED, 0, RoundingMode.FLOOR).intValue();
  }

  public static String tier(int points) {
    if (points >= 120) {
      return "Platinum";
    }
    if (points >= 50) {
      return "Gold";
    }
    if (points >= 12) {
      return "Silver";
    }
    return "New";
  }

  public static BigDecimal outstanding(
      BigDecimal given, BigDecimal returned, BigDecimal repaid, BigDecimal redeemed) {
    BigDecimal value = given.subtract(returned).subtract(repaid).subtract(redeemed);
    if (value.signum() < 0) {
      value = BigDecimal.ZERO;
    }
    return value.setScale(2, RoundingMode.HALF_UP);
  }

  public static int burn(int available, BigDecimal outstanding) {
    if (available <= 0) {
      throw new Invalid(NO_POINTS);
    }
    if (outstanding.signum() <= 0) {
      throw new Invalid(NOTHING_OWED);
    }
    return Math.min(available, 50);
  }

  public static long daysSince(Instant lastAt, Instant now) {
    return Math.floorDiv(now.toEpochMilli() - lastAt.toEpochMilli(), DAY_MILLIS);
  }

  public static BigDecimal maxSpent(List<Fact> facts) {
    BigDecimal max = ZERO;
    for (Fact fact : facts) {
      if (fact.spent().compareTo(max) > 0) {
        max = fact.spent();
      }
    }
    return max;
  }

  public static Derived derive(Fact fact, BigDecimal maxSpent, Instant now) {
    int lifetime = points(fact.paidSpend());
    int available = lifetime - fact.redeemedPoints();
    BigDecimal redeemed = BigDecimal.valueOf(fact.redeemedPoints()).setScale(2);
    BigDecimal owed =
        outstanding(fact.udhaarGiven(), fact.udhaarReturned(), fact.repaid(), redeemed);
    long days = daysSince(fact.lastAt(), now);
    int recency = recency(days);
    int frequency = frequency(fact.orders());
    int monetary = monetary(fact.spent(), maxSpent);
    List<String> segments = segments(monetary, days, fact.orders(), owed, fact.chronic());
    return new Derived(
        fact.phone(),
        fact.name(),
        fact.orders(),
        fact.units(),
        fact.spent(),
        fact.rx(),
        fact.firstAt(),
        fact.lastAt(),
        lifetime,
        available,
        tier(lifetime),
        List.copyOf(segments),
        owed,
        days,
        fact.udhaarGiven(),
        fact.repaid(),
        redeemed,
        recency,
        frequency,
        monetary,
        recency + frequency + monetary,
        fact.age(),
        fact.gender(),
        fact.bloodGroup(),
        fact.conditions(),
        fact.allergies(),
        fact.note(),
        fact.consent(),
        fact.chronic());
  }

  public static Summary summarize(List<Derived> rows, long refillsDue, BigDecimal avgRating) {
    BigDecimal lifetime = ZERO;
    BigDecimal credit = ZERO;
    int repeat = 0;
    int chronic = 0;
    int active = 0;
    int risk = 0;
    int points = 0;
    for (Derived row : rows) {
      lifetime = lifetime.add(row.spent());
      credit = credit.add(row.outstanding());
      if (row.orders() > 1) {
        repeat++;
      }
      if (row.segments().contains("chronic")) {
        chronic++;
      }
      if (row.daysSince() <= 30) {
        active++;
      }
      if (row.daysSince() > 60 && row.orders() >= 2) {
        risk++;
      }
      points += row.availablePoints();
    }
    return new Summary(
        rows.size(),
        lifetime,
        repeat,
        chronic,
        credit,
        active,
        risk,
        refillsDue,
        points,
        avgRating);
  }

  public static long refillsDue(List<ReminderMark> reminders, Instant now) {
    long count = 0;
    for (ReminderMark reminder : reminders) {
      if ("refill".equals(reminder.kind())
          && reminder.sentAt() == null
          && reminder.runAt().isAfter(now)) {
        count++;
      }
    }
    return count;
  }

  public static BigDecimal avgRating(List<Integer> ratings) {
    if (ratings.isEmpty()) {
      return null;
    }
    BigDecimal sum = ZERO;
    for (int rating : ratings) {
      sum = sum.add(BigDecimal.valueOf(rating));
    }
    return sum.divide(BigDecimal.valueOf(ratings.size()), 2, RoundingMode.HALF_UP);
  }

  public static List<Bucket> aging(List<Derived> rows, List<UdhaarBill> bills, Instant now) {
    BigDecimal current = ZERO;
    BigDecimal middle = ZERO;
    BigDecimal older = ZERO;
    int currentCount = 0;
    int middleCount = 0;
    int olderCount = 0;
    for (Derived row : rows) {
      if (row.outstanding().signum() <= 0) {
        continue;
      }
      List<UdhaarBill> own = new ArrayList<>();
      for (UdhaarBill bill : bills) {
        if (row.phone().equals(bill.phone())) {
          own.add(bill);
        }
      }
      Long age = remainderAge(own, row.repaid().add(row.redeemed()), now);
      long days = age == null ? row.daysSince() : age;
      String key = bucket(days);
      if ("cur".equals(key)) {
        current = current.add(row.outstanding());
        currentCount++;
      } else if ("d60".equals(key)) {
        middle = middle.add(row.outstanding());
        middleCount++;
      } else {
        older = older.add(row.outstanding());
        olderCount++;
      }
    }
    return List.of(
        new Bucket("cur", "0\u201330 days", current, currentCount),
        new Bucket("d60", "31\u201360 days", middle, middleCount),
        new Bucket("d60p", "60+ days", older, olderCount));
  }

  public static List<Derived> filter(List<Derived> rows, String q, String segment) {
    return filter(rows, q, segment, null, null, null, null, null, null, null, null, null);
  }

  public static List<Derived> filter(
      List<Derived> rows,
      String q,
      String segment,
      String credit,
      String rx,
      String chronic,
      String tier,
      String lastVisit,
      String minSpent,
      String maxSpent,
      String minOrders,
      String maxOrders) {
    String needle = q == null ? "" : q.trim().toLowerCase(Locale.ROOT);
    String phoneNeedle = q == null ? "" : q.trim();
    List<String> segments = csv(segment);
    String creditFilter = token(credit, List.of("due", "clear"), FILTER);
    Boolean needsRx = flag(rx);
    Boolean needsChronic = flag(chronic);
    String tierFilter = tier == null || tier.isBlank() ? null : tier.trim();
    Integer days = integerOrNull(lastVisit);
    BigDecimal spentMin = moneyOrNull(minSpent);
    BigDecimal spentMax = moneyOrNull(maxSpent);
    Integer ordersMin = integerOrNull(minOrders);
    Integer ordersMax = integerOrNull(maxOrders);
    List<Derived> matched = new ArrayList<>();
    for (Derived row : rows) {
      if (!segments.isEmpty()
          && !segments.contains("all")
          && segments.stream().noneMatch(row.segments()::contains)) {
        continue;
      }
      if (!needle.isEmpty()
          && !row.name().toLowerCase(Locale.ROOT).contains(needle)
          && !row.phone().contains(phoneNeedle)) {
        continue;
      }
      if ("due".equals(creditFilter) && row.outstanding().signum() <= 0) {
        continue;
      }
      if ("clear".equals(creditFilter) && row.outstanding().signum() > 0) {
        continue;
      }
      if (needsRx != null && row.rx() != needsRx) {
        continue;
      }
      if (needsChronic != null && row.chronic() != needsChronic) {
        continue;
      }
      if (tierFilter != null && !tierFilter.equalsIgnoreCase(row.tier())) {
        continue;
      }
      if (days != null && row.daysSince() > days) {
        continue;
      }
      if (spentMin != null && row.spent().compareTo(spentMin) < 0) {
        continue;
      }
      if (spentMax != null && row.spent().compareTo(spentMax) > 0) {
        continue;
      }
      if (ordersMin != null && row.orders() < ordersMin) {
        continue;
      }
      if (ordersMax != null && row.orders() > ordersMax) {
        continue;
      }
      matched.add(row);
    }
    return matched;
  }

  private static List<String> csv(String raw) {
    if (raw == null || raw.isBlank() || "all".equals(raw.trim())) {
      return List.of();
    }
    List<String> values = new ArrayList<>();
    for (String part : raw.split(",")) {
      String value = part.trim();
      if (value.isEmpty()) {
        continue;
      }
      if (!SEGMENTS.contains(value)) {
        throw new Invalid(FILTER);
      }
      values.add(value);
    }
    return values;
  }

  private static Boolean flag(String raw) {
    if (raw == null || raw.isBlank()) {
      return null;
    }
    String value = raw.trim();
    if ("1".equals(value) || "true".equalsIgnoreCase(value) || "yes".equalsIgnoreCase(value)) {
      return true;
    }
    if ("0".equals(value) || "false".equalsIgnoreCase(value) || "no".equalsIgnoreCase(value)) {
      return false;
    }
    throw new Invalid(FILTER);
  }

  private static String token(String raw, List<String> allowed, String message) {
    if (raw == null || raw.isBlank()) {
      return null;
    }
    String value = raw.trim();
    if (!allowed.contains(value)) {
      throw new Invalid(message);
    }
    return value;
  }

  private static Integer integerOrNull(String raw) {
    if (raw == null || raw.isBlank()) {
      return null;
    }
    try {
      int value = Integer.parseInt(raw.trim());
      if (value < 0) {
        throw new Invalid(FILTER);
      }
      return value;
    } catch (NumberFormatException exception) {
      throw new Invalid(FILTER);
    }
  }

  private static BigDecimal moneyOrNull(String raw) {
    if (raw == null || raw.isBlank()) {
      return null;
    }
    try {
      BigDecimal value = new BigDecimal(raw.trim());
      if (value.signum() < 0) {
        throw new Invalid(FILTER);
      }
      return value;
    } catch (NumberFormatException exception) {
      throw new Invalid(FILTER);
    }
  }

  public static List<Derived> order(List<Derived> rows, String sort) {
    Comparator<Derived> phone = Comparator.comparing(Derived::phone);
    Comparator<Derived> primary;
    if ("orders".equals(sort)) {
      primary = Comparator.comparingInt(Derived::orders).reversed();
    } else if ("recent".equals(sort)) {
      primary = Comparator.comparing(Derived::lastAt).reversed();
    } else {
      primary = Comparator.comparing(Derived::spent).reversed();
    }
    List<Derived> copy = new ArrayList<>(rows);
    copy.sort(primary.thenComparing(phone));
    return copy;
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

  public static Page page(String page, String size) {
    int number = page == null || page.isBlank() ? 1 : integer(page);
    int limit = size == null || size.isBlank() ? PAGE_SIZE : integer(size);
    if (number < 1 || limit < 1 || limit > 100) {
      throw new Invalid(PAGE);
    }
    return new Page(number, limit);
  }

  public static Query query(String q, String sort, String segment) {
    String ordered = sort == null || sort.isBlank() ? "spent" : sort.trim();
    if (!SORTS.contains(ordered)) {
      throw new Invalid(SORT);
    }
    String filtered = segment == null || segment.isBlank() ? "all" : segment.trim();
    csv(filtered);
    return new Query(q, ordered, filtered);
  }

  public static String csv(List<Derived> rows) {
    StringBuilder out =
        new StringBuilder(
            "phone,name,orders,spent,units,lastAt,rx,points,tier,segments,creditOutstanding,daysSince\n");
    for (Derived row : rows) {
      out.append(cell(row.phone()))
          .append(',')
          .append(cell(row.name()))
          .append(',')
          .append(row.orders())
          .append(',')
          .append(money(row.spent()))
          .append(',')
          .append(row.units())
          .append(',')
          .append(row.lastAt())
          .append(',')
          .append(row.rx())
          .append(',')
          .append(row.points())
          .append(',')
          .append(cell(row.tier()))
          .append(',')
          .append(cell(String.join("|", row.segments())))
          .append(',')
          .append(money(row.outstanding()))
          .append(',')
          .append(row.daysSince())
          .append('\n');
    }
    return out.toString();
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

  public static String repaymentCode(int seq) {
    if (seq < 1000) {
      return "CR-%03d".formatted(seq);
    }
    return "CR-" + seq;
  }

  public static Repayment repayment(Map<String, Object> fields) {
    Map<String, Object> body = fields == null ? Map.of() : fields;
    return new Repayment(
        moneyValue(body.get("amount"), REPAYMENT),
        oneOf(body.get("mode"), TENDERS, REPAYMENT),
        optionalText(body, "note", REPAYMENT));
  }

  public static String repaymentLabel(String mode, String note) {
    String head;
    if ("cash".equals(mode)) {
      head = "Repayment \u00b7 Cash";
    } else if ("upi".equals(mode)) {
      head = "Repayment \u00b7 UPI";
    } else if ("card".equals(mode)) {
      head = "Repayment \u00b7 Card";
    } else {
      throw new Invalid(REPAYMENT);
    }
    if (note == null || note.isBlank()) {
      return head;
    }
    return head + " " + note.trim();
  }

  public static Reminder reminder(Map<String, Object> fields) {
    Map<String, Object> body = fields == null ? Map.of() : fields;
    return new Reminder(
        oneOf(body.get("kind"), KINDS, REMINDER),
        oneOf(body.get("channel"), CHANNELS, REMINDER),
        runAt(body.get("runAt")));
  }

  public static FeedbackNote feedback(Map<String, Object> fields) {
    Map<String, Object> body = fields == null ? Map.of() : fields;
    int rating = bounded(body.get("rating"), 1, 5, FEEDBACK);
    Integer nps = null;
    if (body.containsKey("nps") && body.get("nps") != null) {
      nps = bounded(body.get("nps"), 0, 10, FEEDBACK);
    }
    return new FeedbackNote(rating, nps, optionalText(body, "comment", FEEDBACK));
  }

  public static CampaignDraft campaign(Map<String, Object> fields) {
    Map<String, Object> body = fields == null ? Map.of() : fields;
    String segment = oneOf(body.get("segment"), SEGMENTS, CAMPAIGN);
    String channel = oneOf(body.get("channel"), CHANNELS, CAMPAIGN);
    String message = requiredText(body.get("message"), CAMPAIGN);
    return new CampaignDraft(segment, channel, message, optionalText(body, "offerLabel", CAMPAIGN));
  }

  public static String campaignName(String segment) {
    if ("all".equals(segment)) {
      return "All blast";
    }
    if ("chronic".equals(segment)) {
      return "Chronic care blast";
    }
    if ("high-value".equals(segment)) {
      return "High value blast";
    }
    if ("lapsed".equals(segment)) {
      return "Lapsed / at-risk blast";
    }
    if ("new".equals(segment)) {
      return "New blast";
    }
    if ("credit".equals(segment)) {
      return "On credit blast";
    }
    if ("regular".equals(segment)) {
      return "Regular blast";
    }
    throw new Invalid(CAMPAIGN);
  }

  public static List<Derived> audience(List<Derived> rows, String segment) {
    if ("all".equals(segment)) {
      return order(rows, "spent");
    }
    List<Derived> matched = new ArrayList<>();
    for (Derived row : rows) {
      if (row.segments().contains(segment)) {
        matched.add(row);
      }
    }
    return order(matched, "spent");
  }

  public static BigDecimal campaignSales(List<CampaignHit> campaigns, List<SaleHit> sales) {
    BigDecimal total = ZERO;
    for (CampaignHit campaign : campaigns) {
      Map<String, BigDecimal> perPhone = new LinkedHashMap<>();
      for (SaleHit sale : sales) {
        if (sale.soldAt().isBefore(campaign.runAt()) || !campaign.phones().contains(sale.phone())) {
          continue;
        }
        perPhone.merge(sale.phone(), sale.payable(), BigDecimal::add);
      }
      for (BigDecimal value : perPhone.values()) {
        total = total.add(value);
      }
    }
    return total.setScale(2, RoundingMode.HALF_UP);
  }

  public static List<SaleHit> purchases(List<SaleHit> sales) {
    List<SaleHit> copy = new ArrayList<>(sales);
    copy.sort(
        Comparator.comparing(SaleHit::soldAt)
            .reversed()
            .thenComparing(Comparator.comparing(SaleHit::number).reversed()));
    return copy;
  }

  public static List<LedgerLine> ledger(
      List<UdhaarBill> bills, List<RepaymentHit> repayments, List<RedemptionHit> redemptions) {
    List<LedgerLine> lines = new ArrayList<>();
    for (UdhaarBill bill : bills) {
      lines.add(
          new LedgerLine(bill.soldAt(), "debit", "Credit bill", bill.payable(), bill.number()));
    }
    for (RepaymentHit repayment : repayments) {
      lines.add(
          new LedgerLine(
              repayment.at(),
              "repay",
              repaymentLabel(repayment.mode(), repayment.note()),
              repayment.amount(),
              repayment.code()));
    }
    for (RedemptionHit redemption : redemptions) {
      lines.add(
          new LedgerLine(
              redemption.at(),
              "redeem",
              "Points redeemed",
              BigDecimal.valueOf(redemption.points()).setScale(2),
              redemption.id()));
    }
    lines.sort(Comparator.comparing(LedgerLine::at).reversed().thenComparing(LedgerLine::ref));
    return lines;
  }

  public static Profile merge(Profile current, Map<String, Object> fields) {
    if (fields == null) {
      throw new Invalid(PROFILE);
    }
    Integer age = current.age();
    if (fields.containsKey("age")) {
      age = age(fields.get("age"));
    }
    String gender = current.gender();
    if (fields.containsKey("gender")) {
      gender = gender(fields.get("gender"));
    }
    String bloodGroup = text(current.bloodGroup(), fields, "bloodGroup");
    String dob = text(current.dob(), fields, "dob");
    String address = text(current.address(), fields, "address");
    String conditions = text(current.conditions(), fields, "conditions");
    String allergies = text(current.allergies(), fields, "allergies");
    String note = text(current.note(), fields, "note");
    boolean consent = flag(current.consent(), fields, "consent");
    boolean chronic = flag(current.chronic(), fields, "chronic");
    BigDecimal creditLimit = current.creditLimit();
    if (fields.containsKey("creditLimit")) {
      creditLimit = limit(fields.get("creditLimit"));
    }
    return new Profile(
        age,
        gender,
        bloodGroup,
        dob,
        address,
        conditions,
        allergies,
        note,
        consent,
        chronic,
        creditLimit);
  }

  public static int retention(int repeat, int named) {
    if (named == 0) {
      return 0;
    }
    return (int) Math.round(repeat * 100.0 / named);
  }

  public static BigDecimal averageLifetime(BigDecimal lifetime, int named) {
    if (named == 0) {
      return ZERO;
    }
    return lifetime.divide(BigDecimal.valueOf(named), 2, RoundingMode.HALF_UP);
  }

  public static List<Derived> leaders(List<Derived> rows) {
    List<Derived> copy = new ArrayList<>(rows);
    copy.sort(Comparator.comparingInt(Derived::score).reversed().thenComparing(Derived::phone));
    if (copy.size() <= 10) {
      return copy;
    }
    return List.copyOf(copy.subList(0, 10));
  }

  public static String money(BigDecimal amount) {
    return amount.setScale(2, RoundingMode.HALF_UP).toPlainString();
  }

  private static List<String> segments(
      int monetary, long days, int orders, BigDecimal owed, boolean chronic) {
    List<String> names = new ArrayList<>();
    if (monetary >= 4) {
      names.add("high-value");
    }
    if (days > 60 && orders >= 2) {
      names.add("lapsed");
    }
    if (owed.signum() > 0) {
      names.add("credit");
    }
    if (orders == 1 && days <= 30) {
      names.add("new");
    }
    if (names.isEmpty()) {
      names.add("regular");
    }
    if (chronic) {
      names.add("chronic");
    }
    return names;
  }

  private static int recency(long days) {
    if (days <= 15) {
      return 5;
    }
    if (days <= 30) {
      return 4;
    }
    if (days <= 60) {
      return 3;
    }
    if (days <= 90) {
      return 2;
    }
    return 1;
  }

  private static int frequency(int orders) {
    if (orders >= 8) {
      return 5;
    }
    if (orders >= 5) {
      return 4;
    }
    if (orders >= 3) {
      return 3;
    }
    if (orders >= 2) {
      return 2;
    }
    return 1;
  }

  private static int monetary(BigDecimal spent, BigDecimal max) {
    if (max.signum() == 0) {
      return 1;
    }
    if (atLeast(spent, max, 60)) {
      return 5;
    }
    if (atLeast(spent, max, 35)) {
      return 4;
    }
    if (atLeast(spent, max, 18)) {
      return 3;
    }
    if (atLeast(spent, max, 8)) {
      return 2;
    }
    return 1;
  }

  private static boolean atLeast(BigDecimal spent, BigDecimal max, int percent) {
    return spent.multiply(HUNDRED).compareTo(max.multiply(BigDecimal.valueOf(percent))) >= 0;
  }

  private static Long remainderAge(List<UdhaarBill> bills, BigDecimal credits, Instant now) {
    List<UdhaarBill> ordered = new ArrayList<>(bills);
    ordered.sort(Comparator.comparing(UdhaarBill::soldAt).thenComparing(UdhaarBill::number));
    BigDecimal pool = credits.max(ZERO);
    for (UdhaarBill bill : ordered) {
      BigDecimal remain = bill.payable().subtract(bill.returned());
      if (remain.signum() < 0) {
        remain = ZERO;
      }
      if (pool.compareTo(remain) >= 0) {
        pool = pool.subtract(remain);
        continue;
      }
      return daysSince(bill.soldAt(), now);
    }
    return null;
  }

  private static String bucket(long days) {
    if (days <= 30) {
      return "cur";
    }
    if (days <= 60) {
      return "d60";
    }
    return "d60p";
  }

  private static int integer(String raw) {
    try {
      return Integer.parseInt(raw.trim());
    } catch (NumberFormatException exception) {
      throw new Invalid(PAGE);
    }
  }

  private static String cell(String value) {
    return "\"" + value.replace("\"", "\"\"") + "\"";
  }

  private static BigDecimal moneyValue(Object value, String invalid) {
    if (value == null) {
      throw new Invalid(invalid);
    }
    if (!(value instanceof String raw)) {
      throw new Invalid(invalid);
    }
    String trimmed = raw.trim();
    if (trimmed.isEmpty()) {
      throw new Invalid(invalid);
    }
    BigDecimal parsed;
    try {
      parsed = new BigDecimal(trimmed);
    } catch (NumberFormatException exception) {
      throw new Invalid(invalid);
    }
    if (parsed.signum() <= 0) {
      throw new Invalid(invalid);
    }
    if (parsed.stripTrailingZeros().scale() > 2) {
      throw new Invalid(invalid);
    }
    return parsed.setScale(2, RoundingMode.UNNECESSARY);
  }

  private static String oneOf(Object value, List<String> allowed, String invalid) {
    if (!(value instanceof String raw) || !allowed.contains(raw)) {
      throw new Invalid(invalid);
    }
    return raw;
  }

  private static String requiredText(Object value, String invalid) {
    if (!(value instanceof String raw)) {
      throw new Invalid(invalid);
    }
    String trimmed = raw.trim();
    if (trimmed.isEmpty()) {
      throw new Invalid(invalid);
    }
    return trimmed;
  }

  private static String optionalText(Map<String, Object> fields, String key, String invalid) {
    if (!fields.containsKey(key) || fields.get(key) == null) {
      return null;
    }
    Object value = fields.get(key);
    if (!(value instanceof String raw)) {
      throw new Invalid(invalid);
    }
    String trimmed = raw.trim();
    return trimmed.isEmpty() ? null : trimmed;
  }

  private static Instant runAt(Object value) {
    if (value == null) {
      return null;
    }
    if (!(value instanceof String raw) || raw.isBlank()) {
      throw new Invalid(REMINDER);
    }
    try {
      return Instant.parse(raw.trim());
    } catch (DateTimeParseException exception) {
      throw new Invalid(REMINDER);
    }
  }

  private static int bounded(Object value, int min, int max, String invalid) {
    if (!(value instanceof Integer number) || number < min || number > max) {
      throw new Invalid(invalid);
    }
    return number;
  }

  private static BigDecimal limit(Object value) {
    if (value == null) {
      return ZERO;
    }
    if (!(value instanceof String raw)) {
      throw new Invalid(PROFILE);
    }
    String trimmed = raw.trim();
    if (trimmed.isEmpty()) {
      return ZERO;
    }
    BigDecimal parsed;
    try {
      parsed = new BigDecimal(trimmed);
    } catch (NumberFormatException exception) {
      throw new Invalid(PROFILE);
    }
    if (parsed.signum() < 0 || parsed.stripTrailingZeros().scale() > 2) {
      throw new Invalid(PROFILE);
    }
    if (parsed.compareTo(new BigDecimal("999999999999.99")) > 0) {
      throw new Invalid(PROFILE);
    }
    return parsed.setScale(2, RoundingMode.UNNECESSARY);
  }

  private static Integer age(Object value) {
    if (value == null) {
      return null;
    }
    if (!(value instanceof Integer number) || number < 0 || number > 120) {
      throw new Invalid(PROFILE);
    }
    return number;
  }

  private static String gender(Object value) {
    if (value == null) {
      return null;
    }
    if (!(value instanceof String raw)) {
      throw new Invalid(PROFILE);
    }
    String trimmed = raw.trim();
    if (trimmed.isEmpty()) {
      return null;
    }
    if (!GENDERS.contains(trimmed)) {
      throw new Invalid(PROFILE);
    }
    return trimmed;
  }

  private static String text(String current, Map<String, Object> fields, String key) {
    if (!fields.containsKey(key)) {
      return current;
    }
    Object value = fields.get(key);
    if (value == null) {
      return null;
    }
    if (!(value instanceof String raw)) {
      throw new Invalid(PROFILE);
    }
    String trimmed = raw.trim();
    return trimmed.isEmpty() ? null : trimmed;
  }

  private static boolean flag(boolean current, Map<String, Object> fields, String key) {
    if (fields.containsKey(key) && fields.get(key) instanceof Boolean value) {
      return value;
    }
    return current;
  }
}
