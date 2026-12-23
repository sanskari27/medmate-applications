package in.medmate.pharmacy.application.orders;

import com.fasterxml.jackson.databind.JsonNode;
import in.medmate.pharmacy.application.orders.OrderViews.OrderList;
import in.medmate.pharmacy.application.orders.OrderViews.OrderView;
import in.medmate.pharmacy.application.orders.OrderViews.PersonView;
import in.medmate.pharmacy.application.prescriptions.PrescriptionFiles;
import in.medmate.pharmacy.application.prescriptions.PrescriptionService.FileDownload;
import in.medmate.pharmacy.domain.customer.CustomerAccess;
import in.medmate.pharmacy.domain.orders.CustomerOrder;
import in.medmate.pharmacy.domain.orders.CustomerOrderLine;
import in.medmate.pharmacy.domain.orders.CustomerOrderPharmacy;
import in.medmate.pharmacy.domain.orders.OrderParcelPhoto;
import in.medmate.pharmacy.domain.orders.OrderRules;
import in.medmate.pharmacy.domain.orders.OrderRules.DeskQuery;
import in.medmate.pharmacy.domain.orders.ShipTo;
import in.medmate.pharmacy.domain.prescriptions.PrescriptionRules;
import in.medmate.pharmacy.domain.prescriptions.PrescriptionUpload;
import in.medmate.pharmacy.persistence.orders.CustomerOrderLineRepository;
import in.medmate.pharmacy.persistence.orders.CustomerOrderPharmacyRepository;
import in.medmate.pharmacy.persistence.orders.CustomerOrderRepository;
import in.medmate.pharmacy.persistence.orders.OrderDesk;
import in.medmate.pharmacy.persistence.orders.OrderDesk.BillRow;
import in.medmate.pharmacy.persistence.orders.OrderDesk.Hit;
import in.medmate.pharmacy.persistence.orders.OrderParcelPhotoRepository;
import in.medmate.pharmacy.persistence.prescriptions.PrescriptionUploadRepository;
import in.medmate.pharmacy.shared.exception.ApiException;
import in.medmate.pharmacy.shared.security.AccountKind;
import in.medmate.pharmacy.shared.security.CurrentPrincipal;
import in.medmate.pharmacy.shared.security.Principal;
import java.security.SecureRandom;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AdminOrderService {

  private static final Logger log = LoggerFactory.getLogger(AdminOrderService.class);

  private final SecureRandom random = new SecureRandom();
  private final CustomerOrderRepository orders;
  private final CustomerOrderLineRepository lines;
  private final CustomerOrderPharmacyRepository shops;
  private final OrderParcelPhotoRepository photos;
  private final PrescriptionUploadRepository uploads;
  private final OrderDesk desk;
  private final PrescriptionFiles files;
  private final OrderBook book;
  private final OrderCancellation cancellation;
  private final OfferDispatch dispatch;
  private final OrderViews views;

  public AdminOrderService(
      CustomerOrderRepository orders,
      CustomerOrderLineRepository lines,
      CustomerOrderPharmacyRepository shops,
      OrderParcelPhotoRepository photos,
      PrescriptionUploadRepository uploads,
      OrderDesk desk,
      PrescriptionFiles files,
      OrderBook book,
      OrderCancellation cancellation,
      OfferDispatch dispatch,
      OrderViews views) {
    this.orders = orders;
    this.lines = lines;
    this.shops = shops;
    this.photos = photos;
    this.uploads = uploads;
    this.desk = desk;
    this.files = files;
    this.book = book;
    this.cancellation = cancellation;
    this.dispatch = dispatch;
    this.views = views;
  }

  @Transactional(readOnly = true)
  public DeskPage list(
      String page,
      String size,
      String query,
      String status,
      String paymentStatus,
      String paymentMethod,
      String deliveryType,
      String prescription,
      String from,
      String to,
      String sort) {
    requireDesk();
    DeskQuery parsed =
        OrderHttp.get(
            () ->
                OrderRules.desk(
                    page,
                    size,
                    query,
                    status,
                    paymentStatus,
                    paymentMethod,
                    deliveryType,
                    prescription,
                    from,
                    to,
                    sort));
    Hit hit = desk.search(parsed);
    return new DeskPage(
        summaries(hit.orders()), parsed.page(), parsed.size(), hit.total(), hit.counts());
  }

  @Transactional(readOnly = true)
  public DeskOrder get(UUID orderId) {
    requireDesk();
    CustomerOrder order = found(orderId);
    OrderView view = views.show(order, true, false);
    OrderParcelPhoto photo = photos.findById(orderId).orElse(null);
    List<BillView> bills = new ArrayList<>();
    for (BillRow row : desk.bills(orderId)) {
      bills.add(
          new BillView(
              row.pharmacyId(), row.number(), OrderRules.text(row.payable()), row.soldAt()));
    }
    PhotoView parcel =
        photo == null ? null : new PhotoView(photo.getFileName(), photo.getContentType());
    return new DeskOrder(view, view.rider(), bills, parcel);
  }

  @Transactional(readOnly = true)
  public FileBody photo(UUID orderId) {
    requireDesk();
    OrderParcelPhoto photo =
        photos.findById(orderId).orElseThrow(() -> ApiException.notFound(OrderRules.PHOTO_MISSING));
    if (photo.getBody() == null || photo.getBody().length == 0) {
      throw ApiException.notFound(OrderRules.PHOTO_MISSING);
    }
    return new FileBody(photo.getBody(), photo.getContentType());
  }

  @Transactional(readOnly = true)
  public OrderList prescriptions(String status) {
    requireReviewer();
    List<String> statuses = OrderHttp.get(() -> OrderRules.prescriptionQueue(status));
    return views.desk(orders.prescriptions(statuses, PageRequest.of(0, 100)), true);
  }

  @Transactional(readOnly = true)
  public OrderView prescription(UUID orderId) {
    requireReviewer();
    return views.show(rx(orderId), true);
  }

  // No transaction: the file store can be slow and must not hold a database connection.
  public FileBody prescriptionFile(UUID orderId, int page) {
    requireReviewer();
    FileDownload file = files.page(rx(orderId).getPrescriptionUploadId(), page);
    return new FileBody(file.body(), file.contentType());
  }

  @Transactional
  public OrderView decide(UUID orderId, JsonNode body) {
    requireReviewer();
    if (body == null
        || !body.isObject()
        || !body.hasNonNull("decision")
        || !body.get("decision").isTextual()) {
      throw ApiException.badRequest("Decision is required");
    }
    String raw = body.get("decision").asText().trim().toLowerCase();
    if ("verify".equals(raw)) {
      raw = "approve";
    }
    String reason = text(body.get("reason"));
    String choice = raw;
    String parsed = OrderHttp.get(() -> OrderRules.decision(choice, reason));
    CustomerOrder order =
        orders.lock(orderId).orElseThrow(() -> ApiException.notFound(OrderRules.MISSING));
    if (!hasPrescription(order.getId())) {
      throw ApiException.notFound(OrderRules.MISSING);
    }
    if (!OrderRules.PRESCRIPTION_PENDING.equals(order.getStatus())) {
      throw ApiException.conflict(OrderRules.STEP);
    }
    if ("reject".equals(parsed)) {
      cancellation.byOthers(order, reason.trim(), CurrentPrincipal.require().accountId());
    } else {
      name(order.getPrescriptionUploadId(), text(body, "prescribedBy"));
      book.move(
          order, OrderRules.CONFIRMATION_PENDING, null, CurrentPrincipal.require().accountId());
    }
    return views.show(order, true);
  }

  /** The bill must name the doctor, so an order cannot go on without one. */
  private void name(UUID uploadId, String doctor) {
    PrescriptionUpload upload = uploadId == null ? null : uploads.lock(uploadId).orElse(null);
    if (upload == null) {
      throw ApiException.conflict(PrescriptionRules.NOT_FOUND);
    }
    if (doctor != null && !doctor.isBlank() || upload.getPrescribedBy() == null) {
      upload.prescriber(OrderHttp.get(() -> OrderRules.doctor(doctor)));
    }
  }

  /** The way out when the pharmacy, the rider or the customer cannot finish an order. */
  @Transactional
  public OrderView cancel(UUID orderId, JsonNode body) {
    requireDesk();
    String reason = OrderHttp.get(() -> OrderRules.reason(text(body, "reason")));
    CustomerOrder order = locked(orderId);
    if (!OrderRules.open(order.getStatus())) {
      throw ApiException.conflict(OrderRules.CANCEL);
    }
    cancellation.byOthers(order, reason, CurrentPrincipal.require().accountId());
    return views.show(order, true, false);
  }

  @Transactional
  public OrderView reassign(UUID orderId, JsonNode body) {
    requireDesk();
    String reason = OrderHttp.get(() -> OrderRules.reason(text(body, "reason")));
    CustomerOrder order = locked(orderId);
    if (!OrderRules.reassignable(order.getStatus())) {
      throw ApiException.conflict(OrderRules.STEP);
    }
    // The move frees the old rider, so it must still see that rider.
    book.move(order, OrderRules.ASSIGNING_RIDER, reason, CurrentPrincipal.require().accountId());
    order.setRiderAccountId(null);
    order.setRiderEarnRupees(null);
    dispatch.open(orderId);
    return views.show(order, true, false);
  }

  @Transactional
  public OrderView newDeliveryCode(UUID orderId) {
    requireDesk();
    CustomerOrder order = locked(orderId);
    if (!OrderRules.open(order.getStatus())) {
      throw ApiException.conflict(OrderRules.STEP);
    }
    order.renewDeliveryOtp(OrderRules.otp(random));
    log.info(
        "Delivery code renewed order_id={} by={}", orderId, CurrentPrincipal.require().accountId());
    return views.show(order, true, false);
  }

  private CustomerOrder locked(UUID orderId) {
    return orders.lock(orderId).orElseThrow(() -> ApiException.notFound(OrderRules.MISSING));
  }

  private static String text(JsonNode body, String field) {
    JsonNode value = body == null ? null : body.get(field);
    return value != null && value.isTextual() ? value.asText() : null;
  }

  private List<Summary> summaries(List<CustomerOrder> rows) {
    if (rows.isEmpty()) {
      return List.of();
    }
    List<UUID> ids = new ArrayList<>();
    for (CustomerOrder order : rows) {
      ids.add(order.getId());
    }
    Map<UUID, List<CustomerOrderLine>> byLine = new HashMap<>();
    for (CustomerOrderLine line : lines.findByOrderIdInOrderByIdAsc(ids)) {
      byLine.computeIfAbsent(line.getOrderId(), id -> new ArrayList<>()).add(line);
    }
    Map<UUID, List<CustomerOrderPharmacy>> byShop = new HashMap<>();
    for (CustomerOrderPharmacy shop : shops.findByOrderIdInOrderByPharmacyIdAsc(ids)) {
      byShop.computeIfAbsent(shop.getOrderId(), id -> new ArrayList<>()).add(shop);
    }
    List<Summary> summaries = new ArrayList<>();
    for (CustomerOrder order : rows) {
      List<CustomerOrderLine> orderLines = byLine.getOrDefault(order.getId(), List.of());
      List<String> names = new ArrayList<>();
      for (CustomerOrderPharmacy shop : byShop.getOrDefault(order.getId(), List.of())) {
        names.add(shop.getName());
      }
      boolean rx = false;
      for (CustomerOrderLine line : orderLines) {
        if (line.isRequiresPrescription()) {
          rx = true;
        }
      }
      ShipTo address = order.getShipTo();
      summaries.add(
          new Summary(
              order.getId(),
              order.getStatus(),
              order.getStatusNote(),
              order.getCreatedAt(),
              order.getUpdatedAt(),
              order.getPatientPhone(),
              order.getPatientName(),
              address == null ? null : address.city(),
              address == null ? null : address.pincode(),
              names,
              orderLines.size(),
              rx,
              order.getDeliveryType(),
              order.getPaymentMethod(),
              order.getPaymentStatus(),
              order.getCouponCode(),
              order.getRiderAccountId() != null,
              OrderRules.text(order.getMerchandise()),
              OrderRules.text(order.getDiscount()),
              OrderRules.text(order.getPayable()),
              order.getCurrency()));
    }
    return summaries;
  }

  private CustomerOrder found(UUID orderId) {
    return orders.findById(orderId).orElseThrow(() -> ApiException.notFound(OrderRules.MISSING));
  }

  private CustomerOrder rx(UUID orderId) {
    CustomerOrder order = found(orderId);
    if (!hasPrescription(order.getId())) {
      throw ApiException.notFound(OrderRules.MISSING);
    }
    return order;
  }

  private boolean hasPrescription(UUID orderId) {
    for (CustomerOrderLine line : lines.findByOrderIdOrderByIdAsc(orderId)) {
      if (line.isRequiresPrescription()) {
        return true;
      }
    }
    return false;
  }

  private static String text(JsonNode node) {
    if (node == null || !node.isTextual()) {
      return null;
    }
    return node.asText();
  }

  private static void requireDesk() {
    if (!desk(CurrentPrincipal.require())) {
      throw ApiException.forbidden(CustomerAccess.DENIED);
    }
  }

  private static void requireReviewer() {
    if (!reviewer(CurrentPrincipal.require())) {
      throw ApiException.forbidden(CustomerAccess.DENIED);
    }
  }

  static boolean desk(Principal actor) {
    if (actor == null || actor.disabled()) {
      return false;
    }
    if (actor.kind() == AccountKind.ADMIN) {
      return true;
    }
    return actor.kind() == AccountKind.PLATFORM_STAFF
        && (actor.subtypes().contains("pharmacist") || actor.subtypes().contains("support"));
  }

  static boolean reviewer(Principal actor) {
    if (actor == null || actor.disabled()) {
      return false;
    }
    if (actor.kind() == AccountKind.ADMIN) {
      return true;
    }
    return actor.kind() == AccountKind.PLATFORM_STAFF && actor.subtypes().contains("pharmacist");
  }

  public record Summary(
      UUID id,
      String status,
      String statusNote,
      Instant createdAt,
      Instant updatedAt,
      String customerPhone,
      String customerName,
      String city,
      String pincode,
      List<String> pharmacyNames,
      int lineCount,
      boolean requiresPrescription,
      String deliveryType,
      String paymentMethod,
      String paymentStatus,
      String couponCode,
      boolean riderAssigned,
      String merchandise,
      String discount,
      String payable,
      String currency) {}

  public record DeskPage(
      List<Summary> orders, int page, int size, long total, Map<String, Long> counts) {}

  public record BillView(UUID pharmacyId, String number, String payable, Instant soldAt) {}

  public record PhotoView(String fileName, String contentType) {}

  public record DeskOrder(
      OrderView order, PersonView rider, List<BillView> bills, PhotoView parcelPhoto) {}

  public record FileBody(byte[] body, String contentType) {}
}
