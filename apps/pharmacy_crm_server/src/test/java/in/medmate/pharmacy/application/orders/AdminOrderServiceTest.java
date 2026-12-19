package in.medmate.pharmacy.application.orders;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.fasterxml.jackson.databind.ObjectMapper;
import in.medmate.pharmacy.application.identity.ports.DocumentStore;
import in.medmate.pharmacy.domain.customer.DeliveryAddress;
import in.medmate.pharmacy.domain.orders.CustomerOrder;
import in.medmate.pharmacy.domain.orders.CustomerOrderLine;
import in.medmate.pharmacy.domain.orders.CustomerOrderPharmacy;
import in.medmate.pharmacy.domain.orders.OrderParcelPhoto;
import in.medmate.pharmacy.domain.orders.OrderRules;
import in.medmate.pharmacy.domain.prescriptions.PrescriptionUpload;
import in.medmate.pharmacy.persistence.customer.DeliveryAddressRepository;
import in.medmate.pharmacy.persistence.orders.CustomerOrderLineRepository;
import in.medmate.pharmacy.persistence.orders.CustomerOrderPharmacyRepository;
import in.medmate.pharmacy.persistence.orders.CustomerOrderRepository;
import in.medmate.pharmacy.persistence.orders.OrderDesk;
import in.medmate.pharmacy.persistence.orders.OrderParcelPhotoRepository;
import in.medmate.pharmacy.persistence.prescriptions.PrescriptionUploadRepository;
import in.medmate.pharmacy.shared.exception.ApiException;
import in.medmate.pharmacy.shared.security.AccountKind;
import in.medmate.pharmacy.shared.security.CurrentPrincipal;
import in.medmate.pharmacy.shared.security.Principal;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

class AdminOrderServiceTest {

  private static final Instant NOW = Instant.parse("2026-12-13T10:00:00Z");
  private static final ObjectMapper JSON = new ObjectMapper();
  private final UUID orderId = UUID.randomUUID();
  private final UUID accountId = UUID.randomUUID();
  private final CustomerOrderRepository orders = mock(CustomerOrderRepository.class);
  private final CustomerOrderLineRepository lines = mock(CustomerOrderLineRepository.class);
  private final CustomerOrderPharmacyRepository shops = mock(CustomerOrderPharmacyRepository.class);
  private final DeliveryAddressRepository addresses = mock(DeliveryAddressRepository.class);
  private final OrderParcelPhotoRepository photos = mock(OrderParcelPhotoRepository.class);
  private final PrescriptionUploadRepository uploads = mock(PrescriptionUploadRepository.class);
  private final OrderDesk desk = mock(OrderDesk.class);
  private final DocumentStore documents = mock(DocumentStore.class);
  private final OrderBook book = mock(OrderBook.class);
  private final OrderRefunds refunds = mock(OrderRefunds.class);
  private final OrderViews views = mock(OrderViews.class);
  private final AdminOrderService service =
      new AdminOrderService(
          orders, lines, shops, addresses, photos, uploads, desk, documents, book, refunds, views);

  @AfterEach
  void clear() {
    CurrentPrincipal.clear();
  }

  @Test
  void deskReadsAPhotoAPrescriptionAndADecision() throws Exception {
    CurrentPrincipal.set(new Principal(accountId, AccountKind.ADMIN, null));
    UUID addressId = UUID.randomUUID();
    UUID pharmacyId = UUID.randomUUID();
    UUID uploadId = UUID.randomUUID();
    CustomerOrder order = order(addressId, uploadId, OrderRules.PRESCRIPTION_PENDING);
    order.setRiderAccountId(UUID.randomUUID());
    CustomerOrder bare = order(null, null, OrderRules.CONFIRMATION_PENDING);
    when(desk.search(any()))
        .thenReturn(new OrderDesk.Hit(List.of(order, bare), 2, Map.of("pending", 1L)));
    when(lines.findByOrderIdInOrderByIdAsc(any()))
        .thenReturn(
            List.of(
                CustomerOrderLine.open(
                    orderId,
                    pharmacyId,
                    "P1",
                    "Crocin",
                    null,
                    1,
                    BigDecimal.ONE,
                    BigDecimal.ONE,
                    true)));
    when(shops.findByOrderIdInOrderByPharmacyIdAsc(any()))
        .thenReturn(
            List.of(
                CustomerOrderPharmacy.open(
                    orderId,
                    pharmacyId,
                    "Shop",
                    null,
                    null,
                    BigDecimal.TEN,
                    BigDecimal.ZERO,
                    BigDecimal.ONE,
                    BigDecimal.ZERO,
                    0,
                    BigDecimal.TEN)));
    DeliveryAddress address = mock(DeliveryAddress.class);
    when(address.getId()).thenReturn(addressId);
    when(address.getCity()).thenReturn("Bengaluru");
    when(address.getPincode()).thenReturn("560001");
    when(addresses.findAllById(any())).thenReturn(List.of(address));
    assertThat(
            service.list(null, null, null, null, null, null, null, null, null, null, null).orders())
        .hasSize(2);
    when(desk.search(any())).thenReturn(new OrderDesk.Hit(List.of(bare), 1, Map.of()));
    assertThat(
            service.list(null, null, null, null, null, null, null, null, null, null, null).orders())
        .hasSize(1);

    when(orders.findById(orderId)).thenReturn(Optional.of(order));
    when(lines.findByOrderIdOrderByIdAsc(orderId))
        .thenReturn(
            List.of(
                CustomerOrderLine.open(
                    orderId,
                    pharmacyId,
                    "P1",
                    "Crocin",
                    null,
                    1,
                    BigDecimal.ONE,
                    BigDecimal.ONE,
                    true)));
    when(views.show(order, true)).thenReturn(null);
    assertThat(service.prescription(orderId)).isNull();
    when(orders.prescriptions(any(), any())).thenReturn(List.of(order));
    when(views.desk(any(), org.mockito.ArgumentMatchers.eq(true))).thenReturn(null);
    assertThat(service.prescriptions("pending")).isNull();

    PrescriptionUpload upload =
        PrescriptionUpload.pending(uploadId, accountId, "rx.pdf", "application/pdf", "key", NOW);
    when(uploads.findById(uploadId)).thenReturn(Optional.of(upload));
    when(documents.get("key")).thenReturn(Optional.of(new byte[] {9}));
    assertThat(service.prescriptionFile(orderId).contentType()).isEqualTo("application/pdf");
    when(documents.get("key")).thenReturn(Optional.empty());
    assertThatThrownBy(() -> service.prescriptionFile(orderId)).isInstanceOf(ApiException.class);
    when(uploads.findById(uploadId)).thenReturn(Optional.empty());
    assertThatThrownBy(() -> service.prescriptionFile(orderId)).isInstanceOf(ApiException.class);

    OrderParcelPhoto empty =
        OrderParcelPhoto.open(orderId, "image/jpeg", "parcel.jpg", new byte[0], NOW);
    when(photos.findById(orderId)).thenReturn(Optional.of(empty));
    assertThatThrownBy(() -> service.photo(orderId)).isInstanceOf(ApiException.class);
    OrderParcelPhoto blank = OrderParcelPhoto.open(orderId, "image/jpeg", "parcel.jpg", null, NOW);
    when(photos.findById(orderId)).thenReturn(Optional.of(blank));
    assertThatThrownBy(() -> service.photo(orderId)).isInstanceOf(ApiException.class);
    when(photos.findById(orderId)).thenReturn(Optional.empty());
    assertThatThrownBy(() -> service.photo(orderId)).isInstanceOf(ApiException.class);
    OrderViews.OrderView view = mock(OrderViews.OrderView.class);
    when(views.show(order, true, false)).thenReturn(view);
    when(desk.bills(orderId)).thenReturn(List.of());
    when(photos.findById(orderId)).thenReturn(Optional.empty());
    assertThat(service.get(orderId).parcelPhoto()).isNull();
    when(photos.findById(orderId))
        .thenReturn(
            Optional.of(
                OrderParcelPhoto.open(orderId, "image/jpeg", "parcel.jpg", new byte[] {1}, NOW)));
    assertThat(service.get(orderId).parcelPhoto().fileName()).isEqualTo("parcel.jpg");

    when(orders.lock(orderId)).thenReturn(Optional.of(order));
    order.setPaymentStatus(OrderRules.PAID);
    assertThat(
            service.decide(orderId, JSON.readTree("{\"decision\":\"verify\",\"reason\":\"ok\"}")))
        .isNull();
    verify(book).move(order, OrderRules.CONFIRMATION_PENDING, null);
    order.setStatus(OrderRules.PRESCRIPTION_PENDING);
    assertThat(
            service.decide(orderId, JSON.readTree("{\"decision\":\"reject\",\"reason\":\"no\"}")))
        .isNull();
    verify(refunds).refundCapture(order);
    order.setStatus(OrderRules.PRESCRIPTION_PENDING);
    order.setPaymentStatus(OrderRules.PENDING);
    service.decide(orderId, JSON.readTree("{\"decision\":\"reject\",\"reason\":\"no\"}"));
    verify(book, org.mockito.Mockito.atLeastOnce()).move(order, OrderRules.CANCELLED, "no");
    order.setStatus(OrderRules.PRESCRIPTION_PENDING);
    service.decide(orderId, JSON.readTree("{\"decision\":\"approve\",\"reason\":1}"));
    order.setStatus(OrderRules.PRESCRIPTION_PENDING);
    service.decide(orderId, JSON.readTree("{\"decision\":\"approve\"}"));
    order.setStatus(OrderRules.DELIVERED);
    assertThatThrownBy(
            () ->
                service.decide(
                    orderId, JSON.readTree("{\"decision\":\"approve\",\"reason\":\"x\"}")))
        .isInstanceOf(ApiException.class);
    when(lines.findByOrderIdOrderByIdAsc(orderId)).thenReturn(List.of());
    assertThatThrownBy(() -> service.decide(orderId, JSON.readTree("{\"decision\":\"approve\"}")))
        .isInstanceOf(ApiException.class);
    when(orders.lock(orderId)).thenReturn(Optional.empty());
    when(lines.findByOrderIdOrderByIdAsc(orderId))
        .thenReturn(
            List.of(
                CustomerOrderLine.open(
                    orderId,
                    pharmacyId,
                    "P1",
                    "Crocin",
                    null,
                    1,
                    BigDecimal.ONE,
                    BigDecimal.ONE,
                    true)));
    assertThatThrownBy(() -> service.decide(orderId, JSON.readTree("{\"decision\":\"approve\"}")))
        .isInstanceOf(ApiException.class);
    assertThatThrownBy(() -> service.decide(orderId, null)).isInstanceOf(ApiException.class);
    assertThatThrownBy(() -> service.decide(orderId, JSON.readTree("[]")))
        .isInstanceOf(ApiException.class);
    assertThatThrownBy(() -> service.decide(orderId, JSON.readTree("{\"decision\":1}")))
        .isInstanceOf(ApiException.class);

    CustomerOrder noUpload =
        CustomerOrder.open(
            UUID.randomUUID(),
            accountId,
            "key",
            null,
            "COD",
            "STANDARD",
            null,
            null,
            OrderRules.PRESCRIPTION_PENDING,
            OrderRules.PENDING,
            BigDecimal.TEN,
            BigDecimal.ZERO,
            BigDecimal.ZERO,
            BigDecimal.ONE,
            BigDecimal.ZERO,
            BigDecimal.TEN,
            0,
            "Asha",
            "9800011122",
            null,
            null,
            null,
            NOW);
    when(orders.findById(noUpload.getId())).thenReturn(Optional.of(noUpload));
    when(lines.findByOrderIdOrderByIdAsc(noUpload.getId()))
        .thenReturn(
            List.of(
                CustomerOrderLine.open(
                    noUpload.getId(),
                    UUID.randomUUID(),
                    "P1",
                    "Crocin",
                    null,
                    1,
                    BigDecimal.ONE,
                    BigDecimal.ONE,
                    true)));
    assertThatThrownBy(() -> service.prescriptionFile(noUpload.getId()))
        .isInstanceOf(ApiException.class);

    CurrentPrincipal.set(new Principal(accountId, AccountKind.CUSTOMER, null));
    assertThatThrownBy(
            () -> service.list(null, null, null, null, null, null, null, null, null, null, null))
        .isInstanceOf(ApiException.class);
    assertThatThrownBy(() -> service.prescriptions(null)).isInstanceOf(ApiException.class);
    when(orders.findById(orderId)).thenReturn(Optional.empty());
    CurrentPrincipal.set(new Principal(accountId, AccountKind.ADMIN, null));
    assertThatThrownBy(() -> service.prescription(orderId)).isInstanceOf(ApiException.class);
  }

  private CustomerOrder order(UUID addressId, UUID uploadId, String status) {
    return CustomerOrder.open(
        orderId,
        accountId,
        "key",
        addressId,
        "COD",
        "STANDARD",
        null,
        uploadId,
        status,
        OrderRules.PENDING,
        BigDecimal.TEN,
        BigDecimal.ZERO,
        BigDecimal.ZERO,
        BigDecimal.ONE,
        BigDecimal.ZERO,
        BigDecimal.TEN,
        0,
        "Asha",
        "9800011122",
        null,
        null,
        null,
        NOW);
  }
}
