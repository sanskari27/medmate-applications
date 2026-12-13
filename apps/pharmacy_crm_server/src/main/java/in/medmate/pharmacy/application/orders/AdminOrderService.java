package in.medmate.pharmacy.application.orders;

import com.fasterxml.jackson.databind.JsonNode;
import in.medmate.pharmacy.application.identity.ports.DocumentStore;
import in.medmate.pharmacy.application.orders.OrderViews.OrderList;
import in.medmate.pharmacy.application.orders.OrderViews.OrderView;
import in.medmate.pharmacy.application.orders.OrderViews.PersonView;
import in.medmate.pharmacy.domain.customer.CustomerAccess;
import in.medmate.pharmacy.domain.customer.DeliveryAddress;
import in.medmate.pharmacy.domain.orders.CustomerOrder;
import in.medmate.pharmacy.domain.orders.CustomerOrderLine;
import in.medmate.pharmacy.domain.orders.CustomerOrderPharmacy;
import in.medmate.pharmacy.domain.orders.OrderParcelPhoto;
import in.medmate.pharmacy.domain.orders.OrderRules;
import in.medmate.pharmacy.domain.orders.OrderRules.DeskQuery;
import in.medmate.pharmacy.domain.prescriptions.PrescriptionUpload;
import in.medmate.pharmacy.persistence.customer.DeliveryAddressRepository;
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
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AdminOrderService {

  private final CustomerOrderRepository orders;
  private final CustomerOrderLineRepository lines;
  private final CustomerOrderPharmacyRepository shops;
  private final DeliveryAddressRepository addresses;
  private final OrderParcelPhotoRepository photos;
  private final PrescriptionUploadRepository uploads;
  private final OrderDesk desk;
  private final DocumentStore documents;
  private final OrderBook book;
  private final OrderRefunds refunds;
  private final OrderViews views;

  public AdminOrderService(
      CustomerOrderRepository orders,
      CustomerOrderLineRepository lines,
      CustomerOrderPharmacyRepository shops,
      DeliveryAddressRepository addresses,
      OrderParcelPhotoRepository photos,
      PrescriptionUploadRepository uploads,
      OrderDesk desk,
      DocumentStore documents,
      OrderBook book,
      OrderRefunds refunds,
      OrderViews views) {
    this.orders = orders;
    this.lines = lines;
    this.shops = shops;
    this.addresses = addresses;
    this.photos = photos;
    this.uploads = uploads;
    this.desk = desk;
    this.documents = documents;
    this.book = book;
    this.refunds = refunds;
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

  @Transactional(readOnly = true)
  public FileBody prescriptionFile(UUID orderId) {
    requireReviewer();
    CustomerOrder order = rx(orderId);
    if (order.getPrescriptionUploadId() == null) {
      throw ApiException.notFound(OrderRules.MISSING);
    }
    PrescriptionUpload upload =
        uploads
            .findById(order.getPrescriptionUploadId())
            .orElseThrow(() -> ApiException.notFound(OrderRules.MISSING));
    byte[] body =
        documents
            .get(upload.getObjectKey())
            .orElseThrow(() -> ApiException.notFound(OrderRules.MISSING));
    return new FileBody(body, upload.getContentType());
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
      if (OrderRules.PAID.equals(order.getPaymentStatus())) {
        refunds.refundCapture(order);
      }
      book.move(order, OrderRules.CANCELLED, reason.trim());
    } else {
      book.move(order, OrderRules.CONFIRMATION_PENDING, null);
    }
    return views.show(order, true);
  }

  private List<Summary> summaries(List<CustomerOrder> rows) {
    if (rows.isEmpty()) {
      return List.of();
    }
    List<UUID> ids = new ArrayList<>();
    List<UUID> addressIds = new ArrayList<>();
    for (CustomerOrder order : rows) {
      ids.add(order.getId());
      if (order.getAddressId() != null) {
        addressIds.add(order.getAddressId());
      }
    }
    Map<UUID, List<CustomerOrderLine>> byLine = new HashMap<>();
    for (CustomerOrderLine line : lines.findByOrderIdInOrderByIdAsc(ids)) {
      byLine.computeIfAbsent(line.getOrderId(), id -> new ArrayList<>()).add(line);
    }
    Map<UUID, List<CustomerOrderPharmacy>> byShop = new HashMap<>();
    for (CustomerOrderPharmacy shop : shops.findByOrderIdInOrderByPharmacyIdAsc(ids)) {
      byShop.computeIfAbsent(shop.getOrderId(), id -> new ArrayList<>()).add(shop);
    }
    Map<UUID, DeliveryAddress> byAddress = new HashMap<>();
    if (!addressIds.isEmpty()) {
      for (DeliveryAddress address : addresses.findAllById(addressIds)) {
        byAddress.put(address.getId(), address);
      }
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
      DeliveryAddress address =
          order.getAddressId() == null ? null : byAddress.get(order.getAddressId());
      summaries.add(
          new Summary(
              order.getId(),
              order.getStatus(),
              order.getStatusNote(),
              order.getCreatedAt(),
              order.getUpdatedAt(),
              order.getPatientPhone(),
              order.getPatientName(),
              address == null ? null : address.getCity(),
              address == null ? null : address.getPincode(),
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
