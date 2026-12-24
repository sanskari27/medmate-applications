package in.medmate.pharmacy.feature.orders;

import com.fasterxml.jackson.databind.JsonNode;
import in.medmate.pharmacy.application.orders.AdminOrderService;
import in.medmate.pharmacy.application.orders.AdminOrderService.DeskOrder;
import in.medmate.pharmacy.application.orders.AdminOrderService.DeskPage;
import in.medmate.pharmacy.application.orders.AdminOrderService.FileBody;
import in.medmate.pharmacy.application.orders.CheckoutService;
import in.medmate.pharmacy.application.orders.CustomerOrderService;
import in.medmate.pharmacy.application.orders.OfferDispatch;
import in.medmate.pharmacy.application.orders.OrderViews.CheckoutBody;
import in.medmate.pharmacy.application.orders.OrderViews.OrderList;
import in.medmate.pharmacy.application.orders.OrderViews.OrderView;
import in.medmate.pharmacy.application.orders.OrderViews.TrackView;
import in.medmate.pharmacy.application.orders.PaymentService;
import in.medmate.pharmacy.application.orders.PharmacyOrderService;
import in.medmate.pharmacy.application.orders.RiderTripService;
import in.medmate.pharmacy.shared.exception.ApiException;
import in.medmate.pharmacy.shared.web.ApiResponse;
import java.io.IOException;
import java.net.URI;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@RestController
public class OrderController {

  private final CheckoutService checkout;
  private final CustomerOrderService customers;
  private final PaymentService payments;
  private final PharmacyOrderService pharmacy;
  private final RiderTripService riders;
  private final OfferDispatch offers;
  private final AdminOrderService admin;

  public OrderController(
      CheckoutService checkout,
      CustomerOrderService customers,
      PaymentService payments,
      PharmacyOrderService pharmacy,
      RiderTripService riders,
      OfferDispatch offers,
      AdminOrderService admin) {
    this.checkout = checkout;
    this.customers = customers;
    this.payments = payments;
    this.pharmacy = pharmacy;
    this.riders = riders;
    this.offers = offers;
    this.admin = admin;
  }

  @PostMapping("/api/v1/customer/cart/checkout")
  public ResponseEntity<ApiResponse<CheckoutBody>> checkout(
      @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey,
      @RequestBody(required = false) JsonNode body) {
    return ResponseEntity.ok(ApiResponse.ok(checkout.checkout(idempotencyKey, body)));
  }

  @GetMapping("/api/v1/customer/orders")
  public ResponseEntity<ApiResponse<OrderList>> customerOrders() {
    return ResponseEntity.ok(ApiResponse.ok(customers.list()));
  }

  @GetMapping("/api/v1/customer/orders/{orderId}")
  public ResponseEntity<ApiResponse<OrderView>> customerOrder(@PathVariable UUID orderId) {
    return ResponseEntity.ok(ApiResponse.ok(customers.get(orderId)));
  }

  @PostMapping("/api/v1/customer/orders/{orderId}/cancel")
  public ResponseEntity<ApiResponse<OrderView>> cancel(@PathVariable UUID orderId) {
    return ResponseEntity.ok(ApiResponse.ok(customers.cancel(orderId)));
  }

  @PostMapping("/api/v1/customer/orders/{orderId}/payment/confirm")
  public ResponseEntity<ApiResponse<OrderView>> confirm(@PathVariable UUID orderId) {
    return ResponseEntity.ok(ApiResponse.ok(payments.confirm(orderId)));
  }

  @PostMapping("/api/v1/customer/orders/{orderId}/payment")
  public ResponseEntity<ApiResponse<OrderView>> reopen(@PathVariable UUID orderId) {
    return ResponseEntity.ok(ApiResponse.ok(payments.reopen(orderId)));
  }

  @GetMapping("/api/v1/orders/{orderId}/tracking")
  public ResponseEntity<ApiResponse<TrackView>> tracking(@PathVariable UUID orderId) {
    return ResponseEntity.ok(ApiResponse.ok(customers.track(orderId)));
  }

  @GetMapping("/api/v1/pharmacy/online-orders")
  public ResponseEntity<ApiResponse<OrderList>> pharmacyOrders() {
    return ResponseEntity.ok(ApiResponse.ok(pharmacy.list()));
  }

  @GetMapping("/api/v1/pharmacy/online-orders/history")
  public ResponseEntity<ApiResponse<OrderList>> pharmacyHistory(
      @RequestParam(required = false) String page) {
    return ResponseEntity.ok(ApiResponse.ok(pharmacy.history(page)));
  }

  @GetMapping("/api/v1/pharmacy/online-orders/availability")
  public ResponseEntity<ApiResponse<Map<String, Boolean>>> pharmacyOpen() {
    return ResponseEntity.ok(ApiResponse.ok(Map.of("open", pharmacy.open())));
  }

  @PostMapping("/api/v1/pharmacy/online-orders/availability")
  public ResponseEntity<ApiResponse<Map<String, Boolean>>> pharmacyAvailability(
      @RequestBody(required = false) JsonNode body) {
    return ResponseEntity.ok(ApiResponse.ok(Map.of("open", pharmacy.availability(body))));
  }

  @GetMapping(value = "/api/v1/pharmacy/online-orders/export", produces = "text/csv")
  public ResponseEntity<String> pharmacyOrdersExport() {
    return ResponseEntity.ok()
        .contentType(MediaType.parseMediaType("text/csv"))
        .body(pharmacy.export());
  }

  @GetMapping("/api/v1/pharmacy/online-orders/{orderId}")
  public ResponseEntity<ApiResponse<OrderView>> pharmacyOrder(@PathVariable UUID orderId) {
    return ResponseEntity.ok(ApiResponse.ok(pharmacy.get(orderId)));
  }

  @GetMapping("/api/v1/pharmacy/online-orders/{orderId}/prescription/{page}")
  public ResponseEntity<byte[]> pharmacyPrescription(
      @PathVariable UUID orderId, @PathVariable int page) {
    return bytes(pharmacy.prescription(orderId, page));
  }

  @PostMapping("/api/v1/pharmacy/online-orders/{orderId}/decision")
  public ResponseEntity<ApiResponse<OrderView>> decision(
      @PathVariable UUID orderId, @RequestBody(required = false) JsonNode body) {
    return ResponseEntity.ok(ApiResponse.ok(pharmacy.decide(orderId, body)));
  }

  @PostMapping(
      value = "/api/v1/rider/orders/{orderId}/parcel-photo",
      consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
  public ResponseEntity<ApiResponse<OrderView>> parcelPhoto(
      @PathVariable UUID orderId,
      @RequestPart(value = "photo", required = false) MultipartFile photo) {
    return ResponseEntity.ok(
        ApiResponse.ok(riders.parcelPhoto(orderId, bytes(photo), type(photo), name(photo))));
  }

  @GetMapping("/api/v1/rider/orders")
  public ResponseEntity<ApiResponse<List<OrderView>>> riderOrders() {
    return ResponseEntity.ok(ApiResponse.ok(riders.list()));
  }

  @GetMapping("/api/v1/rider/orders/{orderId}")
  public ResponseEntity<ApiResponse<OrderView>> riderOrder(@PathVariable UUID orderId) {
    return ResponseEntity.ok(ApiResponse.ok(riders.get(orderId)));
  }

  @PostMapping("/api/v1/rider/orders/{orderId}/arrived")
  public ResponseEntity<ApiResponse<OrderView>> arrived(@PathVariable UUID orderId) {
    return ResponseEntity.ok(ApiResponse.ok(riders.arrivedPharmacy(orderId)));
  }

  @PostMapping("/api/v1/rider/orders/{orderId}/on-the-way")
  public ResponseEntity<ApiResponse<OrderView>> onTheWay(@PathVariable UUID orderId) {
    return ResponseEntity.ok(ApiResponse.ok(riders.onTheWay(orderId)));
  }

  @PostMapping("/api/v1/rider/orders/{orderId}/arrived-customer")
  public ResponseEntity<ApiResponse<OrderView>> arrivedCustomer(@PathVariable UUID orderId) {
    return ResponseEntity.ok(ApiResponse.ok(riders.arrivedCustomer(orderId)));
  }

  @PostMapping("/api/v1/rider/orders/{orderId}/delivery-otp")
  public ResponseEntity<ApiResponse<OrderView>> deliveryOtp(
      @PathVariable UUID orderId, @RequestBody(required = false) JsonNode body) {
    return ResponseEntity.ok(ApiResponse.ok(riders.deliveryOtp(orderId, body)));
  }

  @PostMapping("/api/v1/rider/orders/{orderId}/payment")
  public ResponseEntity<ApiResponse<OrderView>> riderPayment(
      @PathVariable UUID orderId, @RequestBody(required = false) JsonNode body) {
    return ResponseEntity.ok(ApiResponse.ok(riders.payment(orderId, body)));
  }

  @PostMapping("/api/v1/rider/orders/{orderId}/deliver")
  public ResponseEntity<ApiResponse<OrderView>> deliver(@PathVariable UUID orderId) {
    return ResponseEntity.ok(ApiResponse.ok(riders.deliver(orderId)));
  }

  @PostMapping("/api/v1/rider/ride-offer/poll")
  public ResponseEntity<ApiResponse<OfferDispatch.OfferBody>> poll() {
    return ResponseEntity.ok(ApiResponse.ok(offers.poll()));
  }

  @PostMapping("/api/v1/rider/ride-offer/{orderId}/approve")
  public ResponseEntity<ApiResponse<OrderView>> approve(@PathVariable UUID orderId) {
    return ResponseEntity.ok(ApiResponse.ok(offers.approve(orderId)));
  }

  @PostMapping("/api/v1/rider/ride-offer/{orderId}/deny")
  public ResponseEntity<Void> deny(@PathVariable UUID orderId) {
    offers.deny(orderId);
    return ResponseEntity.noContent().build();
  }

  @PostMapping("/webhooks/cashfree")
  public ResponseEntity<ApiResponse<Void>> webhook(
      @RequestHeader(value = "x-webhook-timestamp", required = false) String timestamp,
      @RequestHeader(value = "x-webhook-signature", required = false) String signature,
      @RequestBody(required = false) byte[] body) {
    payments.ingest(timestamp, body == null ? new byte[0] : body, signature);
    return ResponseEntity.ok(ApiResponse.ok(null));
  }

  @GetMapping("/api/v1/admin/orders")
  public ResponseEntity<ApiResponse<DeskPage>> adminOrders(
      @RequestParam(required = false) String page,
      @RequestParam(required = false) String size,
      @RequestParam(required = false) String q,
      @RequestParam(required = false) String status,
      @RequestParam(required = false) String paymentStatus,
      @RequestParam(required = false) String paymentMethod,
      @RequestParam(required = false) String deliveryType,
      @RequestParam(required = false) String prescription,
      @RequestParam(required = false) String from,
      @RequestParam(required = false) String to,
      @RequestParam(required = false) String sort) {
    return ResponseEntity.ok(
        ApiResponse.ok(
            admin.list(
                page,
                size,
                q,
                status,
                paymentStatus,
                paymentMethod,
                deliveryType,
                prescription,
                from,
                to,
                sort)));
  }

  @GetMapping("/api/v1/admin/orders/{orderId}")
  public ResponseEntity<ApiResponse<DeskOrder>> adminOrder(@PathVariable UUID orderId) {
    return ResponseEntity.ok(ApiResponse.ok(admin.get(orderId)));
  }

  @PostMapping("/api/v1/admin/orders/{orderId}/cancel")
  public ResponseEntity<ApiResponse<OrderView>> adminCancel(
      @PathVariable UUID orderId, @RequestBody(required = false) JsonNode body) {
    return ResponseEntity.ok(ApiResponse.ok(admin.cancel(orderId, body)));
  }

  @PostMapping("/api/v1/admin/orders/{orderId}/reassign")
  public ResponseEntity<ApiResponse<OrderView>> adminReassign(
      @PathVariable UUID orderId, @RequestBody(required = false) JsonNode body) {
    return ResponseEntity.ok(ApiResponse.ok(admin.reassign(orderId, body)));
  }

  @PostMapping("/api/v1/admin/orders/{orderId}/delivery-code")
  public ResponseEntity<ApiResponse<OrderView>> adminDeliveryCode(@PathVariable UUID orderId) {
    return ResponseEntity.ok(ApiResponse.ok(admin.newDeliveryCode(orderId)));
  }

  @GetMapping("/api/v1/admin/orders/{orderId}/parcel-photo")
  public ResponseEntity<byte[]> adminParcel(@PathVariable UUID orderId) {
    return bytes(admin.photo(orderId));
  }

  @GetMapping("/api/v1/admin/order-prescriptions")
  public ResponseEntity<ApiResponse<AdminOrderService.PrescriptionQueue>> prescriptionQueue(
      @RequestParam(required = false) String status,
      @RequestParam(required = false) String page,
      @RequestParam(required = false) String size) {
    return ResponseEntity.ok(ApiResponse.ok(admin.prescriptions(status, page, size)));
  }

  @GetMapping("/api/v1/admin/order-prescriptions/{orderId}")
  public ResponseEntity<ApiResponse<OrderView>> prescription(@PathVariable UUID orderId) {
    return ResponseEntity.ok(ApiResponse.ok(admin.prescription(orderId)));
  }

  @GetMapping("/api/v1/admin/order-prescriptions/{orderId}/file")
  public ResponseEntity<byte[]> prescriptionFile(@PathVariable UUID orderId) {
    return bytes(admin.prescriptionFile(orderId, 0));
  }

  @GetMapping("/api/v1/admin/order-prescriptions/{orderId}/file/{page}")
  public ResponseEntity<byte[]> prescriptionFile(
      @PathVariable UUID orderId, @PathVariable int page) {
    return bytes(admin.prescriptionFile(orderId, page));
  }

  @PostMapping("/api/v1/admin/order-prescriptions/{orderId}/decision")
  public ResponseEntity<ApiResponse<OrderView>> prescriptionDecision(
      @PathVariable UUID orderId, @RequestBody(required = false) JsonNode body) {
    return ResponseEntity.ok(ApiResponse.ok(admin.decide(orderId, body)));
  }

  @GetMapping("/payments/cashfree/return")
  public ResponseEntity<Void> returned(
      @RequestParam(name = "order_id", required = false) String orderId) {
    return ResponseEntity.status(HttpStatus.FOUND)
        .location(URI.create(payments.returnTarget(orderId)))
        .build();
  }

  private static ResponseEntity<byte[]> bytes(FileBody file) {
    return ResponseEntity.ok()
        .contentType(MediaType.parseMediaType(file.contentType()))
        .cacheControl(CacheControl.noStore())
        .body(file.body());
  }

  private static byte[] bytes(MultipartFile photo) {
    if (photo == null || photo.isEmpty()) {
      return new byte[0];
    }
    try {
      return photo.getBytes();
    } catch (IOException exception) {
      throw ApiException.badRequest("Photo is required");
    }
  }

  private static String type(MultipartFile photo) {
    return photo == null ? null : photo.getContentType();
  }

  private static String name(MultipartFile photo) {
    return photo == null ? null : photo.getOriginalFilename();
  }
}
