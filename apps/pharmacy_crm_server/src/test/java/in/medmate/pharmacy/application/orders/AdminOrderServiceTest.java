package in.medmate.pharmacy.application.orders;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import in.medmate.pharmacy.application.audit.StaffAudit;
import in.medmate.pharmacy.application.orders.OrderViews.OrderList;
import in.medmate.pharmacy.application.prescriptions.PrescriptionFiles;
import in.medmate.pharmacy.application.prescriptions.PrescriptionService.FileDownload;
import in.medmate.pharmacy.application.privacy.HealthAccessLog;
import in.medmate.pharmacy.domain.customer.CustomerAccess;
import in.medmate.pharmacy.domain.orders.CustomerOrder;
import in.medmate.pharmacy.domain.orders.CustomerOrderLine;
import in.medmate.pharmacy.domain.orders.CustomerOrderPharmacy;
import in.medmate.pharmacy.domain.orders.OrderParcelPhoto;
import in.medmate.pharmacy.domain.orders.OrderRules;
import in.medmate.pharmacy.domain.orders.ShipTo;
import in.medmate.pharmacy.domain.prescriptions.PrescriptionUpload;
import in.medmate.pharmacy.persistence.orders.CustomerOrderLineRepository;
import in.medmate.pharmacy.persistence.orders.CustomerOrderPharmacyRepository;
import in.medmate.pharmacy.persistence.orders.CustomerOrderRepository;
import in.medmate.pharmacy.persistence.orders.OrderDesk;
import in.medmate.pharmacy.persistence.orders.OrderParcelPhotoRepository;
import in.medmate.pharmacy.persistence.prescriptions.PrescriptionUploadRepository;
import in.medmate.pharmacy.persistence.privacy.HealthAccessRepository;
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
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;

class AdminOrderServiceTest {
  private final StaffAudit audit = mock(StaffAudit.class);
  private final HealthAccessRepository opened = mock(HealthAccessRepository.class);
  private final HealthAccessLog access =
      new HealthAccessLog(
          opened, new in.medmate.pharmacy.shared.clock.AppClock(java.time.Clock.systemUTC()));

  private static final Instant NOW = Instant.parse("2026-12-13T10:00:00Z");
  private static final ObjectMapper JSON = new ObjectMapper();
  private final UUID orderId = UUID.randomUUID();
  private final UUID accountId = UUID.randomUUID();
  private final CustomerOrderRepository orders = mock(CustomerOrderRepository.class);
  private final CustomerOrderLineRepository lines = mock(CustomerOrderLineRepository.class);
  private final CustomerOrderPharmacyRepository shops = mock(CustomerOrderPharmacyRepository.class);
  private final OrderParcelPhotoRepository photos = mock(OrderParcelPhotoRepository.class);
  private final PrescriptionUploadRepository uploads = mock(PrescriptionUploadRepository.class);
  private final OrderDesk desk = mock(OrderDesk.class);
  private final PrescriptionFiles files = mock(PrescriptionFiles.class);
  private final OrderBook book = mock(OrderBook.class);
  private final OrderCancellation cancellation = mock(OrderCancellation.class);
  private final OfferDispatch dispatch = mock(OfferDispatch.class);
  private final OrderViews views = mock(OrderViews.class);
  private final AdminOrderService service =
      new AdminOrderService(
          orders,
          lines,
          shops,
          photos,
          uploads,
          desk,
          files,
          book,
          cancellation,
          dispatch,
          views,
          audit,
          access);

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
    order.setShipTo(new ShipTo("Home", "1", "2", null, "Bengaluru", "560001", "A", "9"));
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
    when(orders.prescriptions(any(), any())).thenReturn(new PageImpl<>(List.of(order)));
    when(views.desk(any(), org.mockito.ArgumentMatchers.eq(true)))
        .thenReturn(OrderList.blank(List.of()));
    var queue = service.prescriptions("pending", null, null);
    assertThat(queue.total()).isEqualTo(1);
    assertThat(queue.page()).isEqualTo(1);
    assertThat(queue.size()).isEqualTo(25);
    service.prescriptions("all", "2", "10");
    ArgumentCaptor<Pageable> asked = ArgumentCaptor.forClass(Pageable.class);
    org.mockito.Mockito.verify(orders, org.mockito.Mockito.times(2))
        .prescriptions(any(), asked.capture());
    assertThat(asked.getAllValues().get(0).getSort()).isEqualTo(Sort.by("createdAt", "id"));
    assertThat(asked.getAllValues().get(1).getSort())
        .isEqualTo(Sort.by("createdAt", "id").descending());
    assertThatThrownBy(() -> service.prescriptions(null, "1", "101"))
        .isInstanceOf(ApiException.class);

    PrescriptionUpload upload =
        PrescriptionUpload.pending(uploadId, accountId, "rx.pdf", "application/pdf", "key", NOW);
    when(uploads.lock(uploadId)).thenReturn(Optional.of(upload));
    when(files.page(uploadId, 1)).thenReturn(new FileDownload(new byte[] {9}, "application/pdf"));
    assertThat(service.prescriptionFile(orderId, 1).contentType()).isEqualTo("application/pdf");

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
            service.decide(
                orderId,
                JSON.readTree(
                    "{\"decision\":\"verify\",\"reason\":\"ok\",\"prescribedBy\":\"Dr Rao\"}")))
        .isNull();
    verify(book).move(order, OrderRules.CONFIRMATION_PENDING, null, accountId);
    assertThat(upload.getPrescribedBy()).isEqualTo("Dr Rao");
    order.setStatus(OrderRules.PRESCRIPTION_PENDING);
    assertThat(
            service.decide(orderId, JSON.readTree("{\"decision\":\"reject\",\"reason\":\"no\"}")))
        .isNull();
    // One row for the approval above, then the row of this one. A refund cannot be taken back.
    InOrder steps = inOrder(audit, cancellation);
    steps.verify(audit, times(2)).write(any());
    steps.verify(cancellation).byOthers(order, "no", accountId);
    order.setStatus(OrderRules.PRESCRIPTION_PENDING);
    order.setPaymentStatus(OrderRules.PENDING);
    service.decide(orderId, JSON.readTree("{\"decision\":\"reject\",\"reason\":\"no\"}"));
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
    when(orders.lock(noUpload.getId())).thenReturn(Optional.of(noUpload));
    assertThatThrownBy(
            () -> service.decide(noUpload.getId(), JSON.readTree("{\"decision\":\"approve\"}")))
        .isInstanceOf(ApiException.class);

    CurrentPrincipal.set(new Principal(accountId, AccountKind.CUSTOMER, null));
    assertThatThrownBy(
            () -> service.list(null, null, null, null, null, null, null, null, null, null, null))
        .isInstanceOf(ApiException.class);
    assertThatThrownBy(() -> service.prescriptions(null, null, null))
        .isInstanceOf(ApiException.class);
    when(orders.findById(orderId)).thenReturn(Optional.empty());
    CurrentPrincipal.set(new Principal(accountId, AccountKind.ADMIN, null));
    assertThatThrownBy(() -> service.prescription(orderId)).isInstanceOf(ApiException.class);
  }

  @Test
  void aCancellationIsWrittenDownBeforeARefundCanLeave() throws Exception {
    CustomerOrder order = order(null, null, OrderRules.CONFIRMATION_PENDING);
    when(orders.lock(orderId)).thenReturn(Optional.of(order));
    staff("support");

    service.cancel(orderId, JSON.readTree("{\"reasonCode\":\"shop_silent\",\"note\":\"Late\"}"));

    InOrder steps = inOrder(audit, cancellation);
    steps.verify(audit).write(any());
    steps
        .verify(cancellation)
        .byOthers(order, "The pharmacy could not confirm this order.", accountId);
  }

  @Test
  void aRoleThatReadsOrdersCannotActOnThemOrSeeTheDeliveryCode() throws Exception {
    CustomerOrder order = order(null, null, OrderRules.CONFIRMATION_PENDING);
    when(orders.findById(orderId)).thenReturn(Optional.of(order));
    when(desk.bills(orderId)).thenReturn(List.of());
    when(photos.findById(orderId)).thenReturn(Optional.empty());
    OrderViews.OrderView hidden = mock(OrderViews.OrderView.class);
    when(views.show(order, false, false)).thenReturn(hidden);
    JsonNode reason = JSON.readTree("{\"reason\":\"Late\"}");

    for (String role : List.of("finance", "compliance", "pharmacist")) {
      staff(role);
      assertThat(service.get(orderId).order()).as(role).isSameAs(hidden);
      assertThatThrownBy(() -> service.cancel(orderId, reason)).hasMessage(CustomerAccess.DENIED);
      assertThatThrownBy(() -> service.reassign(orderId, reason)).hasMessage(CustomerAccess.DENIED);
      assertThatThrownBy(() -> service.newDeliveryCode(orderId)).hasMessage(CustomerAccess.DENIED);
    }
    staff("support");
    assertThatThrownBy(() -> service.prescriptions(null, null, null))
        .hasMessage(CustomerAccess.DENIED);
    staff("sales");
    assertThatThrownBy(() -> service.get(orderId)).hasMessage(CustomerAccess.DENIED);
  }

  private void staff(String role) {
    CurrentPrincipal.set(
        new Principal(
            accountId,
            AccountKind.PLATFORM_STAFF,
            null,
            false,
            false,
            null,
            List.of(),
            List.of(role)));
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
