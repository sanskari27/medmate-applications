package in.medmate.pharmacy.application.billing;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import in.medmate.pharmacy.application.crm.PatientService;
import in.medmate.pharmacy.application.hospital.HospitalService;
import in.medmate.pharmacy.application.hospital.HospitalService.Buyer;
import in.medmate.pharmacy.application.orders.PayoutService;
import in.medmate.pharmacy.application.stock.ShelfBatch;
import in.medmate.pharmacy.application.stock.ShelfMoves;
import in.medmate.pharmacy.application.stock.ShelfMoves.Moved;
import in.medmate.pharmacy.domain.billing.Bill;
import in.medmate.pharmacy.domain.billing.BillCounter;
import in.medmate.pharmacy.domain.billing.BillLine;
import in.medmate.pharmacy.domain.billing.BillRules;
import in.medmate.pharmacy.domain.billing.BillRules.Priced;
import in.medmate.pharmacy.domain.billing.BillRules.PricedLine;
import in.medmate.pharmacy.domain.billing.BillRules.Sold;
import in.medmate.pharmacy.domain.billing.BillRules.Take;
import in.medmate.pharmacy.domain.billing.SaleReturn;
import in.medmate.pharmacy.domain.billing.SaleReturnLine;
import in.medmate.pharmacy.domain.identity.AccessPolicy;
import in.medmate.pharmacy.domain.identity.Account;
import in.medmate.pharmacy.domain.identity.Pharmacy;
import in.medmate.pharmacy.domain.offers.Offer;
import in.medmate.pharmacy.domain.offers.OfferWinner;
import in.medmate.pharmacy.persistence.billing.BillCounterRepository;
import in.medmate.pharmacy.persistence.billing.BillLineRepository;
import in.medmate.pharmacy.persistence.billing.BillRepository;
import in.medmate.pharmacy.persistence.billing.SaleReturnLineRepository;
import in.medmate.pharmacy.persistence.billing.SaleReturnRepository;
import in.medmate.pharmacy.persistence.identity.AccountRepository;
import in.medmate.pharmacy.persistence.identity.PharmacyRepository;
import in.medmate.pharmacy.persistence.offers.OfferRepository;
import in.medmate.pharmacy.shared.clock.AppClock;
import in.medmate.pharmacy.shared.exception.ApiException;
import in.medmate.pharmacy.shared.security.AccountKind;
import in.medmate.pharmacy.shared.security.CurrentPrincipal;
import in.medmate.pharmacy.shared.security.Principal;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Supplier;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class BillingService {

  private static final ObjectMapper JSON = new ObjectMapper();
  private static final TypeReference<Map<String, Object>> MAP = new TypeReference<>() {};

  private final BillRepository bills;
  private final BillLineRepository billLines;
  private final BillCounterRepository counters;
  private final SaleReturnRepository returns;
  private final SaleReturnLineRepository returnLines;
  private final PharmacyRepository pharmacies;
  private final AccountRepository accounts;
  private final OfferRepository offers;
  private final ShelfMoves moves;
  private final PatientService patients;
  private final HospitalService hospitals;
  private final PayoutService payouts;
  private final AppClock clock;

  public BillingService(
      BillRepository bills,
      BillLineRepository billLines,
      BillCounterRepository counters,
      SaleReturnRepository returns,
      SaleReturnLineRepository returnLines,
      PharmacyRepository pharmacies,
      AccountRepository accounts,
      OfferRepository offers,
      ShelfMoves moves,
      PatientService patients,
      HospitalService hospitals,
      PayoutService payouts,
      AppClock clock) {
    this.bills = bills;
    this.billLines = billLines;
    this.counters = counters;
    this.returns = returns;
    this.returnLines = returnLines;
    this.pharmacies = pharmacies;
    this.accounts = accounts;
    this.offers = offers;
    this.moves = moves;
    this.patients = patients;
    this.hospitals = hospitals;
    this.payouts = payouts;
    this.clock = clock;
  }

  @Transactional(readOnly = true)
  public BillList list(
      String page,
      String size,
      String q,
      String from,
      String to,
      String channel,
      String tender,
      String paid) {
    return list(page, size, q, from, to, channel, tender, paid, null);
  }

  @Transactional(readOnly = true)
  public BillList list(
      String page,
      String size,
      String q,
      String from,
      String to,
      String channel,
      String tender,
      String paid,
      String cursor) {
    UUID pharmacyId = open(BillRules.READ, BillRules.CANNOT_READ).pharmacyId();
    pharmacy(pharmacyId, false);
    BillRules.PageQuery query = check(() -> BillRules.page(page, size));
    BillRules.Dates dates = check(() -> BillRules.dates(from, to));
    List<String> channels = check(() -> BillRules.channels(channel));
    String tenderFilter = check(() -> BillRules.tenderFilter(tender));
    String settlement = check(() -> BillRules.settlement(paid));
    String pattern = check(() -> BillRules.like(q));
    List<String> tenderHits = BillRules.tenderHits(q);
    BillRules.Window window = BillRules.window(dates, clock.zone());
    Bound bound = bind(channels, window, pattern, tenderHits, tenderFilter, settlement);
    Cursor seek = cursor(cursor);
    long offset = seek.open() ? (long) (query.page() - 1) * query.size() : 0;
    List<Object[]> raw = loadPapers(pharmacyId, bound, seek, query.size(), offset);
    List<Paper> papers = readPapers(raw);
    long matched = countPapers(pharmacyId, bound);
    List<BillSummary> rows = summaries(pharmacyId, papers);
    YearMonth month = clock.month();
    Instant monthFrom = month.atDay(1).atStartOfDay(clock.zone()).toInstant();
    Instant monthTo = month.plusMonths(1).atDay(1).atStartOfDay(clock.zone()).toInstant();
    BigDecimal sales = zero(bills.monthSales(pharmacyId, monthFrom, monthTo));
    BigDecimal refunded = zero(returns.monthAmount(pharmacyId, monthFrom, monthTo));
    int total = matched > Integer.MAX_VALUE ? Integer.MAX_VALUE : (int) matched;
    return new BillList(
        rows,
        BillRules.money(sales),
        BillRules.money(refunded),
        BillRules.money(sales.subtract(refunded)),
        query.page(),
        query.size(),
        total,
        nextCursor(raw));
  }

  @Transactional(readOnly = true)
  public String export(
      String q, String from, String to, String channel, String tender, String paid) {
    UUID pharmacyId = open(BillRules.READ, BillRules.CANNOT_READ).pharmacyId();
    pharmacy(pharmacyId, false);
    BillRules.Dates dates = check(() -> BillRules.dates(from, to));
    List<String> channels = check(() -> BillRules.channels(channel));
    String tenderFilter = check(() -> BillRules.tenderFilter(tender));
    String settlement = check(() -> BillRules.settlement(paid));
    String pattern = check(() -> BillRules.like(q));
    List<String> tenderHits = BillRules.tenderHits(q);
    BillRules.Window window = BillRules.window(dates, clock.zone());
    Bound bound = bind(channels, window, pattern, tenderHits, tenderFilter, settlement);
    long matched = countPapers(pharmacyId, bound);
    int limit = matched > Integer.MAX_VALUE ? Integer.MAX_VALUE : (int) matched;
    List<BillSummary> rows =
        limit < 1
            ? List.of()
            : summaries(
                pharmacyId, readPapers(loadPapers(pharmacyId, bound, Cursor.openSeek(), limit, 0)));
    List<BillRules.SaleCsvRow> csv = new ArrayList<>();
    for (BillSummary row : rows) {
      String tenderLabel =
          row.tenderReference() == null ? row.tender() : row.tender() + " " + row.tenderReference();
      csv.add(
          new BillRules.SaleCsvRow(
              row.channel(),
              row.number(),
              row.patientName(),
              row.patientPhone(),
              tenderLabel,
              row.soldAt().toString(),
              row.items(),
              row.payable()));
    }
    return BillRules.csv(csv);
  }

  @Transactional(readOnly = true)
  public CustomerBody customer(String phone) {
    UUID pharmacyId = open(BillRules.READ, BillRules.CANNOT_READ).pharmacyId();
    pharmacy(pharmacyId, false);
    String national = check(() -> BillRules.customerPhone(phone));
    return new CustomerBody(patients.counterCustomer(pharmacyId, national));
  }

  @Transactional(readOnly = true)
  public BillBody get(String number) {
    UUID pharmacyId = open(BillRules.READ, BillRules.CANNOT_READ).pharmacyId();
    pharmacy(pharmacyId, false);
    Optional<Bill> found = bills.findByPharmacyIdAndNumber(pharmacyId, number);
    if (found.isPresent()) {
      return new BillBody(view(found.get()));
    }
    SaleReturn saleReturn =
        returns
            .findByPharmacyIdAndCode(pharmacyId, number)
            .orElseThrow(() -> ApiException.notFound(BillRules.BILL_MISSING));
    Bill original =
        bills
            .findByPharmacyIdAndId(pharmacyId, saleReturn.getBillId())
            .orElseThrow(() -> ApiException.notFound(BillRules.BILL_MISSING));
    return new BillBody(null, viewReturn(pharmacyId, saleReturn, original));
  }

  @Transactional
  public BillBody create(String idempotencyKey, JsonNode body) {
    Principal actor = open(BillRules.CREATE, BillRules.CANNOT_CREATE);
    UUID pharmacyId = actor.pharmacyId();
    Pharmacy pharmacy = pharmacy(pharmacyId, true);
    String key = check(() -> BillRules.idempotency(idempotencyKey));
    Optional<Bill> existing = bills.findByPharmacyIdAndIdempotencyKey(pharmacyId, key);
    if (existing.isPresent()) {
      return new BillBody(view(existing.get()));
    }
    if (body == null || !body.isObject()) {
      throw ApiException.badRequest(BillRules.NOT_OBJECT);
    }
    Map<String, Object> payload = fields(body);
    int cap =
        actor.kind() == AccountKind.PHARMACY_OWNER ? BillRules.OWNER_CAP : BillRules.STAFF_CAP;
    Offers active = offers(pharmacyId);
    BillRules.Request request = check(() -> BillRules.counter(payload));
    Priced priced =
        check(
            () ->
                BillRules.price(
                    request,
                    shelf(pharmacyId, request.lines()),
                    active.candidates(),
                    active.titles(),
                    cap,
                    clock.month()));
    BigDecimal paid =
        check(
            () ->
                BillRules.collected(
                    payload, priced.patientName(), priced.tender(), priced.payable()));
    return new BillBody(
        save(
            pharmacy,
            actor.accountId(),
            priced,
            BillRules.COUNTER,
            null,
            key,
            null,
            null,
            paid,
            () -> bills.findByPharmacyIdAndIdempotencyKey(pharmacyId, key)));
  }

  @Transactional
  public BillBody chargeHospital(UUID hospitalId, String idempotencyKey, JsonNode body) {
    Principal actor = open(BillRules.CREATE, BillRules.CANNOT_CREATE);
    UUID pharmacyId = actor.pharmacyId();
    Pharmacy pharmacy = pharmacy(pharmacyId, true);
    String key = check(() -> BillRules.idempotency(idempotencyKey));
    Optional<Bill> existing = bills.findByPharmacyIdAndIdempotencyKey(pharmacyId, key);
    if (existing.isPresent()) {
      return new BillBody(view(existing.get()));
    }
    if (body == null || !body.isObject()) {
      throw ApiException.badRequest(BillRules.NOT_OBJECT);
    }
    Buyer buyer = hospitals.buyer(pharmacyId, hospitalId);
    int cap =
        actor.kind() == AccountKind.PHARMACY_OWNER ? BillRules.OWNER_CAP : BillRules.STAFF_CAP;
    BillRules.Request request =
        check(() -> BillRules.hospital(fields(body), buyer.name(), buyer.phone()));
    Priced priced =
        check(
            () ->
                BillRules.priceHospital(
                    request, shelf(pharmacyId, request.lines()), cap, clock.month()));
    return new BillBody(
        save(
            pharmacy,
            actor.accountId(),
            priced,
            BillRules.HOSPITAL,
            null,
            key,
            null,
            buyer,
            BigDecimal.ZERO.setScale(2),
            () -> bills.findByPharmacyIdAndIdempotencyKey(pharmacyId, key)));
  }

  @Transactional
  public ReturnBody refund(String number, String idempotencyKey, JsonNode body) {
    Principal actor = open(BillRules.RETURN, BillRules.CANNOT_RETURN);
    UUID pharmacyId = actor.pharmacyId();
    pharmacy(pharmacyId, true);
    if (body == null || !body.isObject()) {
      throw ApiException.badRequest(BillRules.NOT_OBJECT);
    }
    Bill bill = bill(pharmacyId, number);
    String key =
        idempotencyKey == null || idempotencyKey.isBlank()
            ? null
            : check(() -> BillRules.idempotency(idempotencyKey));
    if (key != null) {
      Optional<SaleReturn> done = returns.findByPharmacyIdAndIdempotencyKey(pharmacyId, key);
      if (done.isPresent()) {
        return new ReturnBody(viewReturn(pharmacyId, done.get(), bill));
      }
    }
    ReturnBody done = giveBack(pharmacyId, actor.accountId(), bill, key, fields(body));
    if (bill.getOrderId() != null) {
      payouts.giveBack(
          bill.getOrderId(),
          pharmacyId,
          new BigDecimal(done.saleReturn().amount()),
          fullPrice(bill, done.saleReturn().lines()));
    }
    return done;
  }

  /** What the returned goods cost before the discount of the whole bill. */
  private BigDecimal fullPrice(Bill bill, List<ReturnLineView> returned) {
    Map<Integer, BigDecimal> prices = new HashMap<>();
    for (BillLine line : billLines.findByBillIdOrderByPositionAsc(bill.getId())) {
      prices.put(line.getPosition(), line.getUnitPrice());
    }
    BigDecimal sum = BigDecimal.ZERO;
    for (ReturnLineView line : returned) {
      // An online order has whole packs only.
      sum = sum.add(prices.get(line.billPosition()).multiply(BigDecimal.valueOf(line.qty())));
    }
    return sum;
  }

  /** Puts everything a cancelled online order took back on the shelf. */
  @Transactional
  public void reverseOnline(UUID pharmacyId, UUID orderId, UUID actorId) {
    pharmacy(pharmacyId, true);
    Bill bill = bills.findByPharmacyIdAndOrderId(pharmacyId, orderId).orElse(null);
    if (bill == null) {
      return;
    }
    List<Map<String, Object>> left = new ArrayList<>();
    for (BillLine line : billLines.findByBillIdOrderByPositionAsc(bill.getId())) {
      int units = line.getQty() - line.getReturnedQty();
      if (units > 0) {
        left.add(Map.of("position", line.getPosition(), "qty", units));
      }
    }
    if (!left.isEmpty()) {
      giveBack(
          pharmacyId,
          actorId == null ? bill.getActorAccountId() : actorId,
          bill,
          null,
          Map.of("lines", left));
    }
  }

  private ReturnBody giveBack(
      UUID pharmacyId, UUID actorId, Bill bill, String key, Map<String, Object> fields) {
    List<BillLine> lines = billLines.findByBillIdOrderByPositionAsc(bill.getId());
    List<Sold> sold = new ArrayList<>();
    Map<Integer, BillLine> byPosition = new HashMap<>();
    for (BillLine line : lines) {
      byPosition.put(line.getPosition(), line);
      sold.add(
          new Sold(
              line.getPosition(),
              line.getProductId(),
              line.getName(),
              line.getBatchNo(),
              line.getQty(),
              line.getReturnedQty(),
              line.getAmount(),
              line.getLooseQty(),
              line.getReturnedLooseQty(),
              line.getUnitPrice(),
              line.getLooseUnitPrice(),
              line.getLoosePaidQty(),
              line.getLooseFreeQty()));
    }
    List<Take> takes = check(() -> BillRules.quote(fields, sold));
    String code = BillRules.returnCode(BillRules.nextReturn(returns.codes(pharmacyId)));
    BigDecimal amount = BigDecimal.ZERO.setScale(2);
    for (Take take : takes) {
      amount = amount.add(take.amount());
    }
    SaleReturn saleReturn =
        SaleReturn.create(pharmacyId, bill.getId(), code, amount, actorId, clock.instant());
    if (bill.getHospitalId() == null) {
      saleReturn.refunded(
          amount.subtract(
              patients.recordReturn(
                  pharmacyId,
                  bill.getPatientName(),
                  bill.getPatientPhone(),
                  bill.getTender(),
                  bill.getNumber(),
                  amount)));
    } else {
      saleReturn.refunded(BigDecimal.ZERO.setScale(2));
      hospitals.recordReturn(pharmacyId, bill.getHospitalId(), amount);
    }
    saleReturn.keyed(key);
    returns.saveAndFlush(saleReturn);
    List<ReturnLineView> rendered = new ArrayList<>();
    for (Take take : takes) {
      BillLine line = byPosition.get(take.billPosition());
      int[] split =
          BillRules.returnSplit(
              line.getPaidQty(), line.getFreeQty(), line.getReturnedQty(), take.qty());
      line.addReturned(take.qty(), take.looseQty());
      billLines.save(line);
      if (take.looseQty() == 0) {
        moves.move(
            pharmacyId,
            take.productId(),
            take.batchNo(),
            take.qty(),
            true,
            split[0],
            split[1],
            code,
            actorId,
            saleReturn.getRecordedAt());
      } else {
        moves.move(
            pharmacyId,
            take.productId(),
            take.batchNo(),
            take.qty(),
            take.looseQty(),
            true,
            split[0],
            split[1],
            take.loosePaidQty(),
            take.looseFreeQty(),
            code,
            actorId,
            saleReturn.getRecordedAt());
      }
      returnLines.save(SaleReturnLine.create(pharmacyId, saleReturn.getId(), take));
      rendered.add(
          new ReturnLineView(
              take.position(),
              take.billPosition(),
              take.productId(),
              take.name(),
              take.batchNo(),
              take.qty(),
              take.looseQty(),
              BillRules.money(take.amount())));
    }
    return new ReturnBody(
        new ReturnView(
            saleReturn.getCode(),
            bill.getNumber(),
            bill.getPatientName(),
            bill.getPatientPhone(),
            BillRules.money(saleReturn.getAmount()),
            rendered));
  }

  @Transactional
  public BillBody sellOnline(OnlineSale sale) {
    if (sale == null || sale.orderId() == null) {
      throw ApiException.badRequest(BillRules.ORDER);
    }
    if (sale.actorAccountId() == null) {
      throw ApiException.badRequest(BillRules.ACTOR);
    }
    Pharmacy pharmacy = pharmacy(sale.pharmacyId(), true);
    Optional<Bill> existing = bills.findByPharmacyIdAndOrderId(pharmacy.getId(), sale.orderId());
    if (existing.isPresent()) {
      return new BillBody(view(existing.get()));
    }
    List<BillRules.OnlineLine> lines = new ArrayList<>();
    if (sale.lines() != null) {
      for (OnlineLine line : sale.lines()) {
        lines.add(
            new BillRules.OnlineLine(line.productId(), line.batchNo(), line.qty(), line.price()));
      }
    }
    Priced priced =
        check(
            () ->
                BillRules.priceOnline(
                    new BillRules.OnlineRequest(
                        sale.patientName(),
                        sale.patientPhone(),
                        sale.tender(),
                        sale.discount(),
                        sale.fee(),
                        sale.prescribedBy(),
                        sale.prescriptionNumber(),
                        lines),
                    shelf(
                        pharmacy.getId(),
                        lines.stream().map(BillRules.OnlineLine::productId).distinct().toList()),
                    clock.month()));
    return new BillBody(
        save(
            pharmacy,
            sale.actorAccountId(),
            priced,
            BillRules.ONLINE,
            sale.orderId(),
            null,
            null,
            null,
            priced.payable(),
            () -> bills.findByPharmacyIdAndOrderId(pharmacy.getId(), sale.orderId())));
  }

  public record OnlineLine(String productId, String batchNo, int qty, BigDecimal price) {}

  public record OnlineSale(
      UUID pharmacyId,
      UUID actorAccountId,
      UUID orderId,
      String patientName,
      String patientPhone,
      String tender,
      BigDecimal discount,
      BigDecimal fee,
      String prescribedBy,
      String prescriptionNumber,
      List<OnlineLine> lines) {}

  public record LineView(
      int position,
      String productId,
      String name,
      String composition,
      String batchNo,
      String expiry,
      int qty,
      int returnedQty,
      String mrp,
      String unitPrice,
      String rate,
      int gst,
      String discount,
      String offerId,
      String offerTitle,
      String amount,
      String hsn,
      int looseQty,
      int returnedLooseQty,
      String looseUnitPrice) {

    public LineView(
        int position,
        String productId,
        String name,
        String composition,
        String batchNo,
        String expiry,
        int qty,
        int returnedQty,
        String mrp,
        String unitPrice,
        String rate,
        int gst,
        String discount,
        String offerId,
        String offerTitle,
        String amount,
        String hsn) {
      this(
          position,
          productId,
          name,
          composition,
          batchNo,
          expiry,
          qty,
          returnedQty,
          mrp,
          unitPrice,
          rate,
          gst,
          discount,
          offerId,
          offerTitle,
          amount,
          hsn,
          0,
          0,
          null);
    }
  }

  public record BillView(
      String number,
      String channel,
      String patientName,
      String patientPhone,
      String prescribedBy,
      String prescriptionNumber,
      String tender,
      String tenderReference,
      Instant soldAt,
      String subtotal,
      String discount,
      String fee,
      String payable,
      String extraType,
      String extraValue,
      String extraAmount,
      String billedBy,
      String buyerGstin,
      boolean interstate,
      List<LineView> lines) {}

  public record BillSummary(
      String type,
      String number,
      String patientName,
      String patientPhone,
      String tender,
      String tenderReference,
      String channel,
      Instant soldAt,
      int items,
      String payable) {}

  public record BillList(
      List<BillSummary> bills,
      String salesThisMonth,
      String returnsThisMonth,
      String netThisMonth,
      int page,
      int size,
      int total,
      String nextCursor) {}

  public record BillBody(BillView bill, ReturnView saleReturn) {
    public BillBody(BillView bill) {
      this(bill, null);
    }
  }

  public record CustomerBody(PatientService.CounterCustomer customer) {}

  public record ReturnLineView(
      int position,
      int billPosition,
      String productId,
      String name,
      String batchNo,
      int qty,
      int looseQty,
      String amount) {

    public ReturnLineView(
        int position,
        int billPosition,
        String productId,
        String name,
        String batchNo,
        int qty,
        String amount) {
      this(position, billPosition, productId, name, batchNo, qty, 0, amount);
    }
  }

  public record ReturnView(
      String number,
      String billNumber,
      String patientName,
      String patientPhone,
      String amount,
      List<ReturnLineView> lines) {}

  public record ReturnBody(ReturnView saleReturn) {}

  private record Offers(List<OfferWinner.Candidate> candidates, Map<String, String> titles) {}

  private BillView save(
      Pharmacy pharmacy,
      UUID actorId,
      Priced priced,
      String channel,
      UUID orderId,
      String idempotencyKey,
      String tenderReference,
      Buyer hospital,
      BigDecimal paid,
      Supplier<Optional<Bill>> raced) {
    int seq = allocate(pharmacy.getId());
    Bill bill =
        Bill.create(
            pharmacy.getId(),
            BillRules.number(pharmacy.getInvoicePrefix(), seq),
            channel,
            orderId,
            priced,
            idempotencyKey,
            actorId,
            clock.instant(),
            tenderReference,
            paid);
    if (hospital != null) {
      bill.assignHospital(hospital.id());
      bill.registeredBuyer(hospital.gstin(), pharmacy.getGstin());
    }
    try {
      bills.saveAndFlush(bill);
    } catch (DataIntegrityViolationException exception) {
      Optional<Bill> existing = raced.get();
      if (existing.isEmpty()) {
        throw exception;
      }
      return view(existing.get());
    }
    List<BillLine> lines = new ArrayList<>();
    int units = 0;
    for (PricedLine pricedLine : priced.lines()) {
      units += pricedLine.qty() + pricedLine.looseQty();
      Moved moved =
          pricedLine.looseQty() == 0
              ? moves.move(
                  pharmacy.getId(),
                  pricedLine.productId(),
                  pricedLine.batchNo(),
                  pricedLine.qty(),
                  false,
                  0,
                  0,
                  bill.getNumber(),
                  actorId,
                  bill.getSoldAt())
              : moves.move(
                  pharmacy.getId(),
                  pricedLine.productId(),
                  pricedLine.batchNo(),
                  pricedLine.qty(),
                  pricedLine.looseQty(),
                  false,
                  0,
                  0,
                  0,
                  0,
                  bill.getNumber(),
                  actorId,
                  bill.getSoldAt());
      BillLine line =
          BillLine.create(
              pharmacy.getId(),
              bill.getId(),
              pricedLine,
              moved.rate(),
              moves.hsn(pharmacy.getId(), pricedLine.productId()),
              moved.paid(),
              moved.free(),
              moved.loosePaid(),
              moved.looseFree());
      billLines.save(line);
      lines.add(line);
    }
    if (hospital == null) {
      patients.recordSale(
          pharmacy.getId(),
          bill.getNumber(),
          priced.patientName(),
          priced.patientPhone(),
          priced.prescribedBy(),
          priced.tender(),
          priced.payable(),
          paid,
          units,
          bill.getSoldAt());
    } else {
      hospitals.recordSale(pharmacy.getId(), hospital.id(), priced.payable());
    }
    return view(bill, lines);
  }

  private int allocate(UUID pharmacyId) {
    BillCounter counter = counters.lock(pharmacyId).orElseGet(() -> BillCounter.open(pharmacyId));
    int issued = counter.issue();
    counters.saveAndFlush(counter);
    return issued;
  }

  private Bill bill(UUID pharmacyId, String number) {
    return bills
        .findByPharmacyIdAndNumber(pharmacyId, number)
        .orElseThrow(() -> ApiException.notFound(BillRules.BILL_MISSING));
  }

  private BillView view(Bill bill) {
    return view(bill, billLines.findByBillIdOrderByPositionAsc(bill.getId()));
  }

  private ReturnView viewReturn(UUID pharmacyId, SaleReturn saleReturn, Bill bill) {
    Map<Integer, BillLine> byPosition = new HashMap<>();
    for (BillLine line : billLines.findByBillIdOrderByPositionAsc(bill.getId())) {
      byPosition.put(line.getPosition(), line);
    }
    List<ReturnLineView> rendered = new ArrayList<>();
    for (SaleReturnLine line :
        returnLines.findByPharmacyIdAndReturnIdOrderByPositionAsc(pharmacyId, saleReturn.getId())) {
      BillLine sold = byPosition.get(line.getBillPosition());
      if (sold == null) {
        throw ApiException.notFound(BillRules.BILL_MISSING);
      }
      rendered.add(
          new ReturnLineView(
              line.getPosition(),
              line.getBillPosition(),
              sold.getProductId(),
              sold.getName(),
              sold.getBatchNo(),
              line.getQty(),
              line.getLooseQty(),
              BillRules.money(line.getAmount())));
    }
    return new ReturnView(
        saleReturn.getCode(),
        bill.getNumber(),
        bill.getPatientName(),
        bill.getPatientPhone(),
        BillRules.money(saleReturn.getAmount()),
        rendered);
  }

  private BillView view(Bill bill, List<BillLine> lines) {
    BigDecimal extra = bill.getDiscount();
    List<LineView> rendered = new ArrayList<>();
    for (BillLine line : lines) {
      extra = extra.subtract(line.getDiscount());
      rendered.add(
          new LineView(
              line.getPosition(),
              line.getProductId(),
              line.getName(),
              line.getComposition(),
              line.getBatchNo(),
              line.getExpiry(),
              line.getQty(),
              line.getReturnedQty(),
              BillRules.money(line.getMrp()),
              BillRules.money(line.getUnitPrice()),
              BillRules.money(line.getRate()),
              line.getGst(),
              BillRules.money(line.getDiscount()),
              line.getOfferId(),
              line.getOfferTitle(),
              BillRules.money(line.getAmount()),
              line.getHsn(),
              line.getLooseQty(),
              line.getReturnedLooseQty(),
              line.getLooseUnitPrice() == null ? null : BillRules.money(line.getLooseUnitPrice())));
    }
    return new BillView(
        bill.getNumber(),
        bill.getChannel(),
        bill.getPatientName(),
        bill.getPatientPhone(),
        bill.getPrescribedBy(),
        bill.getPrescriptionNumber(),
        bill.getTender(),
        bill.getTenderReference(),
        bill.getSoldAt(),
        BillRules.money(bill.getSubtotal()),
        BillRules.money(bill.getDiscount()),
        BillRules.money(bill.getFee()),
        BillRules.money(bill.getPayable()),
        bill.getExtraType(),
        BillRules.money(bill.getExtraValue()),
        BillRules.money(extra),
        billedBy(bill.getActorAccountId()),
        bill.getBuyerGstin(),
        bill.isInterstate(),
        rendered);
  }

  private String billedBy(UUID actorAccountId) {
    return accounts
        .findById(actorAccountId)
        .map(Account::getDisplayName)
        .filter(name -> !name.isBlank())
        .map(String::trim)
        .orElse("");
  }

  private static BillSummary summary(Bill bill, int items) {
    return new BillSummary(
        "sale",
        bill.getNumber(),
        bill.getPatientName(),
        bill.getPatientPhone(),
        bill.getTender(),
        bill.getTenderReference(),
        bill.getChannel(),
        bill.getSoldAt(),
        items,
        BillRules.money(bill.getPayable()));
  }

  private static BillSummary returnRow(SaleReturn saleReturn, Bill bill, int items) {
    return new BillSummary(
        "return",
        saleReturn.getCode(),
        bill.getPatientName(),
        bill.getPatientPhone(),
        "return",
        null,
        bill.getChannel(),
        saleReturn.getRecordedAt(),
        items,
        BillRules.money(saleReturn.getAmount()));
  }

  private List<BillRules.Shelf> shelf(UUID pharmacyId, List<BillRules.RequestLine> asked) {
    return shelf(
        pharmacyId, asked.stream().map(BillRules.RequestLine::productId).distinct().toList());
  }

  private List<BillRules.Shelf> shelf(UUID pharmacyId, Collection<String> productIds) {
    List<BillRules.Shelf> rows = new ArrayList<>();
    for (ShelfBatch batch : moves.list(pharmacyId, productIds)) {
      rows.add(
          new BillRules.Shelf(
              batch.productId(),
              batch.name(),
              batch.composition(),
              batch.prescriptionRequired(),
              batch.batchNo(),
              batch.expiry(),
              batch.qty(),
              batch.rate(),
              batch.mrp(),
              batch.gst(),
              batch.onlinePrice(),
              batch.sellLoose(),
              batch.looseQty(),
              batch.unitsPerPack()));
    }
    return rows;
  }

  private Offers offers(UUID pharmacyId) {
    List<OfferWinner.Candidate> candidates = new ArrayList<>();
    Map<String, String> titles = new HashMap<>();
    for (Offer offer : offers.findByPharmacyIdOrderByCreatedAtDescCodeDesc(pharmacyId)) {
      if (!offer.isActive()) {
        continue;
      }
      candidates.add(
          new OfferWinner.Candidate(
              offer.getCode(),
              offer.getDiscountType(),
              offer.getDiscountValue(),
              offer.getScope(),
              offer.getProductId()));
      titles.put(offer.getCode(), offer.getTitle());
    }
    return new Offers(candidates, titles);
  }

  private Principal open(String key, String denied) {
    Principal actor = CurrentPrincipal.require();
    if (!AccessPolicy.pharmacy(actor, actor.pharmacyId(), key)) {
      throw ApiException.forbidden(denied);
    }
    return actor;
  }

  private Pharmacy pharmacy(UUID pharmacyId, boolean lock) {
    if (pharmacyId == null) {
      throw ApiException.notFound(BillRules.PHARMACY_MISSING);
    }
    Optional<Pharmacy> row =
        lock ? pharmacies.lockById(pharmacyId) : pharmacies.findById(pharmacyId);
    if (row.isEmpty()) {
      throw ApiException.notFound(BillRules.PHARMACY_MISSING);
    }
    return row.get();
  }

  private static Map<String, Object> fields(JsonNode body) {
    return JSON.convertValue(body, MAP);
  }

  private List<Object[]> loadPapers(
      UUID pharmacyId, Bound bound, Cursor seek, int limit, long offset) {
    List<Object[]> rows =
        bills.papers(
            pharmacyId,
            bound.channels(),
            bound.fromOpen(),
            bound.from(),
            bound.toOpen(),
            bound.to(),
            bound.textOpen(),
            bound.needle(),
            bound.tenderHit(),
            bound.tenders(),
            bound.tenderOpen(),
            bound.tender(),
            bound.paidOpen(),
            bound.paidStatus(),
            seek.open() ? 1 : 0,
            seek.at(),
            seek.code(),
            limit,
            offset);
    return rows == null ? List.of() : rows;
  }

  private static Cursor cursor(String raw) {
    if (raw == null || raw.isBlank()) {
      return Cursor.openSeek();
    }
    int split = raw.indexOf('|');
    if (split <= 0 || split == raw.length() - 1) {
      throw ApiException.badRequest(BillRules.PAGE);
    }
    try {
      return new Cursor(false, Instant.parse(raw.substring(0, split)), raw.substring(split + 1));
    } catch (RuntimeException ex) {
      throw ApiException.badRequest(BillRules.PAGE);
    }
  }

  private static String nextCursor(List<Object[]> rows) {
    if (rows.isEmpty()) {
      return null;
    }
    Object[] last = rows.get(rows.size() - 1);
    if (last.length < 4 || last[2] == null || last[3] == null) {
      return null;
    }
    return last[2] + "|" + last[3];
  }

  private record Cursor(boolean open, Instant at, String code) {
    static Cursor openSeek() {
      return new Cursor(true, Instant.EPOCH, "");
    }
  }

  private long countPapers(UUID pharmacyId, Bound bound) {
    return bills.countPapers(
        pharmacyId,
        bound.channels(),
        bound.fromOpen(),
        bound.from(),
        bound.toOpen(),
        bound.to(),
        bound.textOpen(),
        bound.needle(),
        bound.tenderHit(),
        bound.tenders(),
        bound.tenderOpen(),
        bound.tender(),
        bound.paidOpen(),
        bound.paidStatus());
  }

  private List<BillSummary> summaries(UUID pharmacyId, List<Paper> papers) {
    Map<UUID, Bill> byId = new HashMap<>();
    Map<UUID, SaleReturn> returnsById = new HashMap<>();
    List<UUID> billIds = new ArrayList<>();
    List<UUID> returnIds = new ArrayList<>();
    for (Paper paper : papers) {
      if ("return".equals(paper.kind())) {
        returnIds.add(paper.id());
      } else {
        billIds.add(paper.id());
      }
    }
    if (!billIds.isEmpty()) {
      for (Bill bill : bills.findByPharmacyIdAndIdIn(pharmacyId, billIds)) {
        byId.put(bill.getId(), bill);
      }
    }
    if (!returnIds.isEmpty()) {
      for (SaleReturn saleReturn : returns.findByPharmacyIdAndIdIn(pharmacyId, returnIds)) {
        returnsById.put(saleReturn.getId(), saleReturn);
      }
    }
    Set<UUID> missing = new HashSet<>();
    for (SaleReturn saleReturn : returnsById.values()) {
      if (!byId.containsKey(saleReturn.getBillId())) {
        missing.add(saleReturn.getBillId());
      }
    }
    if (!missing.isEmpty()) {
      for (Bill bill : bills.findByPharmacyIdAndIdIn(pharmacyId, missing)) {
        byId.put(bill.getId(), bill);
      }
    }
    Map<UUID, Integer> billItems =
        billIds.isEmpty() ? Map.of() : counts(billLines.qtyByBill(pharmacyId, billIds));
    Map<UUID, Integer> returnItems =
        returnIds.isEmpty() ? Map.of() : counts(returnLines.qtyByReturn(pharmacyId, returnIds));
    List<BillSummary> rows = new ArrayList<>();
    for (Paper paper : papers) {
      if ("return".equals(paper.kind())) {
        SaleReturn saleReturn = returnsById.get(paper.id());
        if (saleReturn == null) {
          continue;
        }
        Bill bill = byId.get(saleReturn.getBillId());
        if (bill == null) {
          continue;
        }
        rows.add(returnRow(saleReturn, bill, returnItems.getOrDefault(saleReturn.getId(), 0)));
      } else {
        Bill bill = byId.get(paper.id());
        if (bill == null) {
          continue;
        }
        rows.add(summary(bill, billItems.getOrDefault(bill.getId(), 0)));
      }
    }
    return rows;
  }

  private static Bound bind(
      List<String> channels,
      BillRules.Window window,
      String pattern,
      List<String> tenderHits,
      String tender,
      String paid) {
    Instant open = Instant.EPOCH;
    return new Bound(
        channels,
        window.from() == null ? 1 : 0,
        window.from() == null ? open : window.from(),
        window.to() == null ? 1 : 0,
        window.to() == null ? open : window.to(),
        pattern == null ? 1 : 0,
        pattern == null ? "%" : pattern,
        tenderHits.isEmpty() ? 0 : 1,
        tenderHits.isEmpty() ? List.of("") : tenderHits,
        tender == null ? 1 : 0,
        tender == null ? "" : tender,
        paid == null ? 1 : 0,
        paid == null ? "" : paid);
  }

  private static List<Paper> readPapers(List<Object[]> rows) {
    List<Paper> papers = new ArrayList<>();
    for (Object[] row : rows) {
      papers.add(new Paper(String.valueOf(row[0]), uuid(row[1])));
    }
    return papers;
  }

  private static Map<UUID, Integer> counts(List<Object[]> rows) {
    Map<UUID, Integer> counts = new HashMap<>();
    if (rows == null) {
      return counts;
    }
    for (Object[] row : rows) {
      counts.put(uuid(row[0]), ((Number) row[1]).intValue());
    }
    return counts;
  }

  private static UUID uuid(Object value) {
    if (value instanceof UUID id) {
      return id;
    }
    return UUID.fromString(value.toString());
  }

  private static BigDecimal zero(BigDecimal amount) {
    return amount == null ? BigDecimal.ZERO : amount;
  }

  private record Bound(
      List<String> channels,
      int fromOpen,
      Instant from,
      int toOpen,
      Instant to,
      int textOpen,
      String needle,
      int tenderHit,
      List<String> tenders,
      int tenderOpen,
      String tender,
      int paidOpen,
      String paidStatus) {}

  private record Paper(String kind, UUID id) {}

  private static <T> T check(Supplier<T> call) {
    try {
      return call.get();
    } catch (BillRules.Invalid invalid) {
      throw ApiException.badRequest(invalid.getMessage());
    } catch (BillRules.Missing missing) {
      throw ApiException.notFound(missing.getMessage());
    } catch (BillRules.Conflict conflict) {
      throw ApiException.conflict(conflict.getMessage());
    }
  }
}
