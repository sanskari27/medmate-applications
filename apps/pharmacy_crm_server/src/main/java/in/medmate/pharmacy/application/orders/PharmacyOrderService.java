package in.medmate.pharmacy.application.orders;

import com.fasterxml.jackson.databind.JsonNode;
import in.medmate.pharmacy.application.billing.BillingService;
import in.medmate.pharmacy.application.billing.BillingService.OnlineLine;
import in.medmate.pharmacy.application.billing.BillingService.OnlineSale;
import in.medmate.pharmacy.application.cart.ports.PrescriptionStatus;
import in.medmate.pharmacy.application.orders.OrderViews.OrderList;
import in.medmate.pharmacy.application.orders.OrderViews.OrderView;
import in.medmate.pharmacy.application.stock.ShelfBatch;
import in.medmate.pharmacy.application.stock.ShelfMoves;
import in.medmate.pharmacy.domain.identity.AccessPolicy;
import in.medmate.pharmacy.domain.orders.CustomerOrder;
import in.medmate.pharmacy.domain.orders.CustomerOrderLine;
import in.medmate.pharmacy.domain.orders.CustomerOrderPharmacy;
import in.medmate.pharmacy.domain.orders.OrderOffer;
import in.medmate.pharmacy.domain.orders.OrderRules;
import in.medmate.pharmacy.domain.orders.OrderRules.Lot;
import in.medmate.pharmacy.domain.orders.OrderRules.Take;
import in.medmate.pharmacy.persistence.orders.CustomerOrderLineRepository;
import in.medmate.pharmacy.persistence.orders.CustomerOrderPharmacyRepository;
import in.medmate.pharmacy.persistence.orders.CustomerOrderRepository;
import in.medmate.pharmacy.persistence.orders.OrderOfferRepository;
import in.medmate.pharmacy.shared.clock.AppClock;
import in.medmate.pharmacy.shared.exception.ApiException;
import in.medmate.pharmacy.shared.security.CurrentPrincipal;
import in.medmate.pharmacy.shared.security.Principal;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class PharmacyOrderService {

  private final CustomerOrderRepository orders;
  private final CustomerOrderLineRepository lines;
  private final CustomerOrderPharmacyRepository shops;
  private final OrderOfferRepository offers;
  private final PrescriptionStatus prescriptions;
  private final BillingService billing;
  private final ShelfMoves shelf;
  private final OrderBook book;
  private final OrderRefunds refunds;
  private final OrderViews views;
  private final DispatchSettings settings;
  private final AppClock clock;

  public PharmacyOrderService(
      CustomerOrderRepository orders,
      CustomerOrderLineRepository lines,
      CustomerOrderPharmacyRepository shops,
      OrderOfferRepository offers,
      PrescriptionStatus prescriptions,
      BillingService billing,
      ShelfMoves shelf,
      OrderBook book,
      OrderRefunds refunds,
      OrderViews views,
      DispatchSettings settings,
      AppClock clock) {
    this.orders = orders;
    this.lines = lines;
    this.shops = shops;
    this.offers = offers;
    this.prescriptions = prescriptions;
    this.billing = billing;
    this.shelf = shelf;
    this.book = book;
    this.refunds = refunds;
    this.views = views;
    this.settings = settings;
    this.clock = clock;
  }

  @Transactional
  public OrderList list() {
    return list(null, null, null, null, null, null, null, null, null, null, null);
  }

  @Transactional
  public OrderList list(
      String q,
      String status,
      String paymentStatus,
      String paymentMethod,
      String deliveryType,
      String prescription,
      String from,
      String to,
      String minPayable,
      String maxPayable,
      String city) {
    UUID pharmacyId = pharmacy("online-orders:read");
    for (CustomerOrder waiting : orders.findByStatus(OrderRules.PRESCRIPTION_PENDING)) {
      if (owns(waiting.getId(), pharmacyId) && covered(waiting)) {
        book.move(waiting, OrderRules.CONFIRMATION_PENDING, null);
      }
    }
    List<String> statuses = statuses(status);
    OrderList desk = views.desk(orders.forPharmacy(pharmacyId, statuses), false);
    List<OrderView> matched = new ArrayList<>();
    for (OrderView order : desk.orders()) {
      if (keeps(
          order,
          q,
          paymentStatus,
          paymentMethod,
          deliveryType,
          prescription,
          from,
          to,
          minPayable,
          maxPayable,
          city)) {
        matched.add(order);
      }
    }
    return new OrderList(matched, desk.stats());
  }

  private static List<String> statuses(String raw) {
    if (raw == null || raw.isBlank()) {
      return List.of(OrderRules.CONFIRMATION_PENDING);
    }
    List<String> chosen = new ArrayList<>();
    for (String part : raw.split(",")) {
      String value = part.trim();
      if (!value.isEmpty() && !chosen.contains(value)) {
        chosen.add(value);
      }
    }
    return chosen.isEmpty() ? List.of(OrderRules.CONFIRMATION_PENDING) : chosen;
  }

  private static boolean keeps(
      OrderView order,
      String q,
      String paymentStatus,
      String paymentMethod,
      String deliveryType,
      String prescription,
      String from,
      String to,
      String minPayable,
      String maxPayable,
      String city) {
    if (q != null && !q.isBlank()) {
      String needle = q.trim().toLowerCase();
      String phone = order.address() == null ? "" : String.valueOf(order.address().receiverPhone());
      String name = order.address() == null ? "" : String.valueOf(order.address().receiverName());
      if (!order.id().toString().toLowerCase().contains(needle)
          && !phone.toLowerCase().contains(needle)
          && !name.toLowerCase().contains(needle)) {
        return false;
      }
    }
    if (csvMiss(paymentStatus, order.paymentStatus())
        || csvMiss(paymentMethod, order.paymentMethod())
        || csvMiss(deliveryType, order.deliveryType())) {
      return false;
    }
    if (rxMiss(prescription, order)) {
      return false;
    }
    if (order.createdAt() != null) {
      if (from != null && !from.isBlank() && order.createdAt().isBefore(startOf(from))) {
        return false;
      }
      if (to != null && !to.isBlank() && !order.createdAt().isBefore(endOf(to))) {
        return false;
      }
    }
    BigDecimal payable = new BigDecimal(order.payable());
    if (minPayable != null
        && !minPayable.isBlank()
        && payable.compareTo(new BigDecimal(minPayable)) < 0) {
      return false;
    }
    if (maxPayable != null
        && !maxPayable.isBlank()
        && payable.compareTo(new BigDecimal(maxPayable)) > 0) {
      return false;
    }
    if (city != null && !city.isBlank()) {
      String place = order.address() == null ? "" : String.valueOf(order.address().city());
      String pin = order.address() == null ? "" : String.valueOf(order.address().pincode());
      String needle = city.trim().toLowerCase();
      if (!place.toLowerCase().contains(needle) && !pin.contains(city.trim())) {
        return false;
      }
    }
    return true;
  }

  private static boolean csvMiss(String raw, String value) {
    if (raw == null || raw.isBlank()) {
      return false;
    }
    for (String part : raw.split(",")) {
      if (part.trim().equalsIgnoreCase(value)) {
        return false;
      }
    }
    return true;
  }

  private static boolean rxMiss(String prescription, OrderView order) {
    if (prescription == null || prescription.isBlank() || "any".equals(prescription)) {
      return false;
    }
    boolean required = false;
    for (var line : order.lines()) {
      if (line.requiresPrescription()) {
        required = true;
        break;
      }
    }
    if ("required".equals(prescription)) {
      return !required;
    }
    if ("none".equals(prescription)) {
      return required;
    }
    return false;
  }

  private static Instant startOf(String day) {
    return LocalDate.parse(day.trim()).atStartOfDay(ZoneOffset.UTC).toInstant();
  }

  private static Instant endOf(String day) {
    return LocalDate.parse(day.trim()).plusDays(1).atStartOfDay(ZoneOffset.UTC).toInstant();
  }

  @Transactional(readOnly = true)
  public OrderView get(UUID orderId) {
    UUID pharmacyId = pharmacy("online-orders:read");
    return views.show(forPharmacy(orderId, pharmacyId), false);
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
      if (OrderRules.PAID.equals(order.getPaymentStatus())) {
        refunds.refundCapture(order);
      }
      book.move(order, OrderRules.CANCELLED, reason.trim());
      return views.show(order, false);
    }
    accept(order, pharmacyId);
    return views.show(order, false);
  }

  private void accept(CustomerOrder order, UUID pharmacyId) {
    YearMonth month = clock.month();
    List<OnlineLine> sold = new ArrayList<>();
    for (CustomerOrderLine line : lines.findByOrderIdOrderByIdAsc(order.getId())) {
      if (!pharmacyId.equals(line.getPharmacyId())) {
        continue;
      }
      List<Lot> lots = new ArrayList<>();
      for (ShelfBatch batch : shelf.list(pharmacyId)) {
        if (line.getProductId().equals(batch.productId())) {
          lots.add(
              new Lot(
                  batch.batchNo(), batch.expiry(), batch.qty(), batch.gst(), batch.onlinePrice()));
        }
      }
      for (Take take : readTakes(lots, line.getQty(), month)) {
        sold.add(new OnlineLine(line.getProductId(), take.batchNo(), take.qty()));
      }
    }
    if (sold.isEmpty()) {
      throw ApiException.badRequest(OrderRules.EMPTY);
    }
    billing.sellOnline(
        new OnlineSale(
            pharmacyId,
            CurrentPrincipal.require().accountId(),
            order.getId(),
            order.getPatientName(),
            order.getPatientPhone(),
            readTender(order.getPaymentMethod()),
            order.getDiscount().add(BigDecimal.valueOf(order.getWalletSpent()).setScale(2)),
            order.getPlatformFee().add(order.getExtraFee()),
            sold));
    book.move(order, OrderRules.ASSIGNING_RIDER, null);
    offers.save(
        OrderOffer.open(
            order.getId(),
            OrderRules.NEAR,
            BigDecimal.valueOf(settings.nearKm()).setScale(2),
            clock.instant()));
  }

  private boolean covered(CustomerOrder order) {
    return OrderRules.covered(
        prescriptions.of(order.getAccountId(), order.getPrescriptionUploadId()));
  }

  private boolean owns(UUID orderId, UUID pharmacyId) {
    for (CustomerOrderPharmacy shop : shops.findByOrderIdOrderByPharmacyIdAsc(orderId)) {
      if (pharmacyId.equals(shop.getPharmacyId())) {
        return true;
      }
    }
    return false;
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
