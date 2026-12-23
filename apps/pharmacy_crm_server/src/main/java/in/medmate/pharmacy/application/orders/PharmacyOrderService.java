package in.medmate.pharmacy.application.orders;

import com.fasterxml.jackson.databind.JsonNode;
import in.medmate.pharmacy.application.billing.BillingService;
import in.medmate.pharmacy.application.billing.BillingService.OnlineLine;
import in.medmate.pharmacy.application.billing.BillingService.OnlineSale;
import in.medmate.pharmacy.application.orders.AdminOrderService.FileBody;
import in.medmate.pharmacy.application.orders.OrderViews.OrderList;
import in.medmate.pharmacy.application.orders.OrderViews.OrderView;
import in.medmate.pharmacy.application.prescriptions.PrescriptionFiles;
import in.medmate.pharmacy.application.prescriptions.PrescriptionService.FileDownload;
import in.medmate.pharmacy.application.stock.ShelfBatch;
import in.medmate.pharmacy.application.stock.ShelfMoves;
import in.medmate.pharmacy.domain.identity.AccessPolicy;
import in.medmate.pharmacy.domain.orders.CustomerOrder;
import in.medmate.pharmacy.domain.orders.CustomerOrderLine;
import in.medmate.pharmacy.domain.orders.CustomerOrderPharmacy;
import in.medmate.pharmacy.domain.orders.OrderRules;
import in.medmate.pharmacy.domain.orders.OrderRules.Lot;
import in.medmate.pharmacy.domain.orders.OrderRules.Take;
import in.medmate.pharmacy.domain.prescriptions.PrescriptionUpload;
import in.medmate.pharmacy.persistence.identity.PharmacyRepository;
import in.medmate.pharmacy.persistence.orders.CustomerOrderLineRepository;
import in.medmate.pharmacy.persistence.orders.CustomerOrderPharmacyRepository;
import in.medmate.pharmacy.persistence.orders.CustomerOrderRepository;
import in.medmate.pharmacy.persistence.prescriptions.PrescriptionUploadRepository;
import in.medmate.pharmacy.shared.clock.AppClock;
import in.medmate.pharmacy.shared.exception.ApiException;
import in.medmate.pharmacy.shared.security.CurrentPrincipal;
import in.medmate.pharmacy.shared.security.Principal;
import java.math.BigDecimal;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class PharmacyOrderService {

  private static final int HISTORY = 50;

  private final CustomerOrderRepository orders;
  private final CustomerOrderLineRepository lines;
  private final CustomerOrderPharmacyRepository shops;
  private final PharmacyRepository pharmacies;
  private final PrescriptionUploadRepository uploads;
  private final PrescriptionFiles files;
  private final OrderRelease release;
  private final BillingService billing;
  private final ShelfMoves shelf;
  private final OrderBook book;
  private final OrderCancellation cancellation;
  private final OrderViews views;
  private final OfferDispatch dispatch;
  private final AppClock clock;

  public PharmacyOrderService(
      CustomerOrderRepository orders,
      CustomerOrderLineRepository lines,
      CustomerOrderPharmacyRepository shops,
      PharmacyRepository pharmacies,
      PrescriptionUploadRepository uploads,
      PrescriptionFiles files,
      OrderRelease release,
      BillingService billing,
      ShelfMoves shelf,
      OrderBook book,
      OrderCancellation cancellation,
      OrderViews views,
      OfferDispatch dispatch,
      AppClock clock) {
    this.orders = orders;
    this.lines = lines;
    this.shops = shops;
    this.pharmacies = pharmacies;
    this.uploads = uploads;
    this.files = files;
    this.release = release;
    this.billing = billing;
    this.shelf = shelf;
    this.book = book;
    this.cancellation = cancellation;
    this.views = views;
    this.dispatch = dispatch;
    this.clock = clock;
  }

  @Transactional
  public OrderList list() {
    UUID pharmacyId = pharmacy("online-orders:read");
    release.ofPharmacy(pharmacyId);
    return views.desk(orders.forPharmacy(pharmacyId, OrderRules.pharmacyDesk()), false);
  }

  @Transactional(readOnly = true)
  public OrderList history(String page) {
    UUID pharmacyId = pharmacy("online-orders:read");
    int number = OrderHttp.get(() -> OrderRules.page(page));
    return views.desk(
        orders.forPharmacy(
            pharmacyId, OrderRules.pharmacyPast(), PageRequest.of(number - 1, HISTORY)),
        false);
  }

  @Transactional(readOnly = true)
  public boolean open() {
    return pharmacies.findById(pharmacy("online-orders:read")).orElseThrow().isAcceptOnlineOrders();
  }

  /** A shop that is too busy, or closed for the day, stops new online orders without a review. */
  @Transactional
  public boolean availability(JsonNode body) {
    UUID pharmacyId = pharmacy("online-orders:decide");
    if (body == null || !body.path("open").isBoolean()) {
      throw ApiException.badRequest("Say if online orders are open, true or false");
    }
    boolean open = body.get("open").booleanValue();
    pharmacies.lockById(pharmacyId).orElseThrow().takeOnlineOrders(open);
    return open;
  }

  @Transactional
  public String export() {
    OrderList listed = list();
    List<OrderRules.OrderCsvRow> rows = new ArrayList<>();
    for (OrderView order : listed.orders()) {
      int items = 0;
      for (var line : order.lines()) {
        items += line.qty();
      }
      String customer = order.address() == null ? "" : order.address().receiverName();
      String phone = order.address() == null ? "" : order.address().receiverPhone();
      rows.add(
          new OrderRules.OrderCsvRow(
              order.id().toString(),
              customer,
              phone,
              order.deliveryType(),
              order.paymentMethod(),
              items,
              order.payable(),
              order.status(),
              order.createdAt().toString()));
    }
    return OrderRules.csv(rows);
  }

  @Transactional(readOnly = true)
  public OrderView get(UUID orderId) {
    UUID pharmacyId = pharmacy("online-orders:read");
    return views.show(forPharmacy(orderId, pharmacyId), false);
  }

  /** The shop that dispenses must be able to check the prescription itself. */
  public FileBody prescription(UUID orderId, int page) {
    CustomerOrder order = forPharmacy(orderId, pharmacy("online-orders:read"));
    FileDownload file = files.page(order.getPrescriptionUploadId(), page);
    return new FileBody(file.body(), file.contentType());
  }

  @Transactional
  public OrderView decide(UUID orderId, JsonNode body) {
    UUID pharmacyId = pharmacy("online-orders:decide");
    String decision = text(body, "decision");
    String reason = text(body, "reason");
    String choice = readDecision(decision, reason);
    CustomerOrder order =
        orders.lock(orderId).orElseThrow(() -> ApiException.notFound(OrderRules.MISSING));
    if (shops.findByOrderIdOrderByPharmacyIdAsc(order.getId()).stream()
        .noneMatch(shop -> pharmacyId.equals(shop.getPharmacyId()))) {
      throw ApiException.notFound(OrderRules.MISSING);
    }
    if (!OrderRules.CONFIRMATION_PENDING.equals(order.getStatus())) {
      throw ApiException.conflict(OrderRules.STEP);
    }
    if ("reject".equals(choice)) {
      cancellation.byOthers(order, reason.trim(), CurrentPrincipal.require().accountId());
      return views.show(order, false);
    }
    accept(order, pharmacyId);
    return views.show(order, false);
  }

  private void accept(CustomerOrder order, UUID pharmacyId) {
    // Before the first batch is read, or a counter sale made meanwhile is overwritten.
    pharmacies.lockById(pharmacyId).orElseThrow(() -> ApiException.notFound(OrderRules.MISSING));
    YearMonth month = clock.month();
    List<OnlineLine> sold = new ArrayList<>();
    List<CustomerOrderLine> mine =
        lines.findByOrderIdOrderByIdAsc(order.getId()).stream()
            .filter(line -> pharmacyId.equals(line.getPharmacyId()))
            .toList();
    List<ShelfBatch> held =
        shelf.list(
            pharmacyId, mine.stream().map(CustomerOrderLine::getProductId).distinct().toList());
    for (CustomerOrderLine line : mine) {
      List<Lot> lots = new ArrayList<>();
      for (ShelfBatch batch : held) {
        // A pack may not be sold above the price printed on it.
        if (line.getProductId().equals(batch.productId())
            && line.getUnitPrice().compareTo(batch.mrp()) <= 0) {
          lots.add(
              new Lot(
                  batch.batchNo(), batch.expiry(), batch.qty(), batch.gst(), line.getUnitPrice()));
        }
      }
      for (Take take : readTakes(lots, line.getQty(), month)) {
        sold.add(
            new OnlineLine(line.getProductId(), take.batchNo(), take.qty(), line.getUnitPrice()));
      }
    }
    if (sold.isEmpty()) {
      throw ApiException.badRequest(OrderRules.EMPTY);
    }
    PrescriptionUpload prescription =
        order.getPrescriptionUploadId() == null
            ? null
            : uploads.findById(order.getPrescriptionUploadId()).orElse(null);
    billing.sellOnline(
        new OnlineSale(
            pharmacyId,
            CurrentPrincipal.require().accountId(),
            order.getId(),
            order.getPatientName(),
            order.getPatientPhone(),
            readTender(order.getPaymentMethod()),
            // Fees and wallet credit are between the customer and the platform. The bill is the
            // pharmacy's own sale.
            order.getDiscount(),
            BigDecimal.ZERO.setScale(2),
            prescription == null ? null : prescription.getPrescribedBy(),
            prescription == null ? null : prescription.number(),
            sold));
    book.move(order, OrderRules.ASSIGNING_RIDER, null);
    dispatch.open(order.getId());
  }

  private CustomerOrder forPharmacy(UUID orderId, UUID pharmacyId) {
    CustomerOrder order =
        orders.findById(orderId).orElseThrow(() -> ApiException.notFound(OrderRules.MISSING));
    boolean mine = false;
    for (CustomerOrderPharmacy shop : shops.findByOrderIdOrderByPharmacyIdAsc(order.getId())) {
      if (pharmacyId.equals(shop.getPharmacyId())) {
        mine = true;
      }
    }
    if (!mine) {
      throw ApiException.notFound(OrderRules.MISSING);
    }
    return order;
  }

  private UUID pharmacy(String key) {
    Principal actor = CurrentPrincipal.require();
    UUID pharmacyId = actor.pharmacyId();
    if (!AccessPolicy.pharmacy(actor, pharmacyId, key)) {
      throw ApiException.forbidden("Online orders are not available");
    }
    return pharmacyId;
  }

  private static String text(JsonNode body, String field) {
    if (body == null || !body.isObject() || !body.hasNonNull(field)) {
      return null;
    }
    JsonNode node = body.get(field);
    if (!node.isTextual()) {
      return null;
    }
    return node.asText();
  }

  private static String readDecision(String decision, String reason) {
    return OrderHttp.get(() -> OrderRules.decision(decision, reason));
  }

  private static List<Take> readTakes(List<Lot> lots, int qty, YearMonth month) {
    return OrderHttp.get(() -> OrderRules.allocate(lots, qty, month));
  }

  private static String readTender(String method) {
    return OrderHttp.get(() -> OrderRules.tender(method));
  }
}
