package in.medmate.pharmacy.application.orders;

import com.fasterxml.jackson.databind.JsonNode;
import in.medmate.pharmacy.application.approvals.Reasons;
import in.medmate.pharmacy.application.audit.StaffAudit;
import in.medmate.pharmacy.application.orders.OrderViews.OrderList;
import in.medmate.pharmacy.application.orders.OrderViews.OrderStats;
import in.medmate.pharmacy.application.orders.OrderViews.OrderView;
import in.medmate.pharmacy.application.orders.OrderViews.PersonView;
import in.medmate.pharmacy.application.prescriptions.PrescriptionFiles;
import in.medmate.pharmacy.application.prescriptions.PrescriptionService.FileDownload;
import in.medmate.pharmacy.application.privacy.HealthAccessLog;
import in.medmate.pharmacy.domain.approvals.ReasonCodes;
import in.medmate.pharmacy.domain.approvals.ReasonCodes.Reason;
import in.medmate.pharmacy.domain.audit.AuditEntry;
import in.medmate.pharmacy.domain.customer.CustomerAccess;
import in.medmate.pharmacy.domain.identity.StaffRight;
import in.medmate.pharmacy.domain.orders.CustomerOrder;
import in.medmate.pharmacy.domain.orders.CustomerOrderLine;
import in.medmate.pharmacy.domain.orders.CustomerOrderPharmacy;
import in.medmate.pharmacy.domain.orders.OrderParcelPhoto;
import in.medmate.pharmacy.domain.orders.OrderRules;
import in.medmate.pharmacy.domain.orders.OrderRules.DeskQuery;
import in.medmate.pharmacy.domain.orders.OrderRules.Window;
import in.medmate.pharmacy.domain.orders.ShipTo;
import in.medmate.pharmacy.domain.prescriptions.PrescriptionRules;
import in.medmate.pharmacy.domain.prescriptions.PrescriptionUpload;
import in.medmate.pharmacy.domain.privacy.HealthAccess;
import in.medmate.pharmacy.persistence.orders.CustomerOrderLineRepository;
import in.medmate.pharmacy.persistence.orders.CustomerOrderPharmacyRepository;
import in.medmate.pharmacy.persistence.orders.CustomerOrderRepository;
import in.medmate.pharmacy.persistence.orders.OrderDesk;
import in.medmate.pharmacy.persistence.orders.OrderDesk.BillRow;
import in.medmate.pharmacy.persistence.orders.OrderDesk.Hit;
import in.medmate.pharmacy.persistence.orders.OrderParcelPhotoRepository;
import in.medmate.pharmacy.persistence.prescriptions.PrescriptionUploadRepository;
import in.medmate.pharmacy.shared.exception.ApiException;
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
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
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
  private final StaffAudit audit;
  private final HealthAccessLog access;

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
      OrderViews views,
      StaffAudit audit,
      HealthAccessLog access) {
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
    this.audit = audit;
    this.access = access;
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
    require(StaffRight.ORDERS_READ);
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
    Principal actor = require(StaffRight.ORDERS_READ);
    CustomerOrder order = found(orderId);
    OrderView view = views.show(order, code(actor), false);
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
    require(StaffRight.ORDERS_READ);
    OrderParcelPhoto photo =
        photos.findById(orderId).orElseThrow(() -> ApiException.notFound(OrderRules.PHOTO_MISSING));
    if (photo.getBody() == null || photo.getBody().length == 0) {
      throw ApiException.notFound(OrderRules.PHOTO_MISSING);
    }
    return new FileBody(photo.getBody(), photo.getContentType());
  }

  @Transactional(readOnly = true)
  public PrescriptionQueue prescriptions(String status, String page, String size) {
    Principal actor = require(StaffRight.PRESCRIPTIONS_ACT);
    List<String> statuses = OrderHttp.get(() -> OrderRules.prescriptionQueue(status));
    Window window = OrderHttp.get(() -> OrderRules.window(page, size));
    Sort sort = Sort.by("createdAt", "id");
    // Waiting work is oldest first, everything else newest first.
    boolean waiting = statuses.equals(List.of(OrderRules.PRESCRIPTION_PENDING));
    Page<CustomerOrder> found =
        orders.prescriptions(
            statuses,
            PageRequest.of(window.page() - 1, window.size(), waiting ? sort : sort.descending()));
    OrderList list = views.desk(found.getContent(), code(actor));
    return new PrescriptionQueue(
        list.orders(), list.stats(), window.page(), window.size(), found.getTotalElements());
  }

  @Transactional
  public OrderView prescription(UUID orderId) {
    Principal actor = clinical(orderId);
    CustomerOrder order = rx(orderId);
    access.viewed(
        HealthAccess.PRESCRIPTION, order.getAccountId(), orderId.toString(), "order", null);
    return views.show(order, code(actor));
  }

  // No transaction: the file store can be slow and must not hold a database connection.
  public FileBody prescriptionFile(UUID orderId, int page) {
    clinical(orderId);
    FileDownload file = files.page(rx(orderId).getPrescriptionUploadId(), page);
    return new FileBody(file.body(), file.contentType());
  }

  @Transactional
  public OrderView decide(UUID orderId, JsonNode body) {
    Principal actor = require(StaffRight.PRESCRIPTIONS_ACT);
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
    boolean rejected = "reject".equals(parsed);
    // Before the change, because a refund leaves at once and cannot be taken back. The clinical
    // reason and the doctor stay on the order. They do not belong in this log.
    audit.write(
        AuditEntry.of(
                rejected ? "clinical.order_reject" : "clinical.order_approve", "order", orderId)
            .change(
                "status",
                order.getStatus(),
                rejected ? OrderRules.CANCELLED : OrderRules.CONFIRMATION_PENDING));
    if (rejected) {
      cancellation.byOthers(order, reason.trim(), actor.accountId());
    } else {
      name(order.getPrescriptionUploadId(), text(body, "prescribedBy"));
      book.move(order, OrderRules.CONFIRMATION_PENDING, null, actor.accountId());
    }
    return views.show(order, code(actor));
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
    require(StaffRight.ORDERS_ACT);
    Reason reason =
        Reasons.require(ReasonCodes.ORDER_CANCEL, text(body, "reasonCode"), text(body, "note"));
    CustomerOrder order = locked(orderId);
    if (!OrderRules.open(order.getStatus())) {
      throw ApiException.conflict(OrderRules.CANCEL);
    }
    // First, because a refund leaves at once and cannot be taken back.
    audit.write(
        AuditEntry.of("order.cancel", "order", orderId)
            .change("status", order.getStatus(), OrderRules.CANCELLED)
            .reason(reason.code(), reason.note()));
    // The customer, the rider and the pharmacy read this note. The code and our note stay in the
    // audit log.
    cancellation.byOthers(
        order,
        ReasonCodes.told(ReasonCodes.ORDER_CANCEL, reason.code()),
        CurrentPrincipal.require().accountId());
    return views.show(order, true, false);
  }

  @Transactional
  public OrderView reassign(UUID orderId, JsonNode body) {
    require(StaffRight.ORDERS_ACT);
    String reason = OrderHttp.get(() -> OrderRules.reason(text(body, "reason")));
    CustomerOrder order = locked(orderId);
    if (!OrderRules.reassignable(order.getStatus())) {
      throw ApiException.conflict(OrderRules.STEP);
    }
    String before = order.getStatus();
    UUID rider = order.getRiderAccountId();
    // The move frees the old rider, so it must still see that rider.
    book.move(
        order,
        OrderRules.ASSIGNING_RIDER,
        OrderRules.NEXT_RIDER,
        CurrentPrincipal.require().accountId());
    order.setRiderAccountId(null);
    order.setRiderEarnRupees(null);
    dispatch.open(orderId);
    audit.write(
        AuditEntry.of("order.reassign", "order", orderId)
            .change("status", before, OrderRules.ASSIGNING_RIDER)
            .change("riderId", rider, null)
            .reason(reason));
    return views.show(order, true, false);
  }

  @Transactional
  public OrderView newDeliveryCode(UUID orderId) {
    require(StaffRight.ORDERS_ACT);
    CustomerOrder order = locked(orderId);
    if (!OrderRules.open(order.getStatus())) {
      throw ApiException.conflict(OrderRules.STEP);
    }
    order.renewDeliveryOtp(OrderRules.otp(random));
    audit.write(AuditEntry.of("order.code_sent", "order", orderId));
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

  private Principal clinical(UUID orderId) {
    return access.guard(
        HealthAccess.PRESCRIPTION,
        null,
        orderId.toString(),
        "order",
        () -> require(StaffRight.PRESCRIPTIONS_ACT));
  }

  private static Principal require(StaffRight right) {
    Principal actor = CurrentPrincipal.require();
    if (!right.allows(actor)) {
      throw ApiException.forbidden(CustomerAccess.DENIED);
    }
    return actor;
  }

  /** The code proves a delivery, so a role that only reads orders does not get it. */
  private static boolean code(Principal actor) {
    return StaffRight.ORDERS_ACT.allows(actor);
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

  public record PrescriptionQueue(
      List<OrderView> orders, OrderStats stats, int page, int size, long total) {}

  public record BillView(UUID pharmacyId, String number, String payable, Instant soldAt) {}

  public record PhotoView(String fileName, String contentType) {}

  public record DeskOrder(
      OrderView order, PersonView rider, List<BillView> bills, PhotoView parcelPhoto) {}

  public record FileBody(byte[] body, String contentType) {}
}
