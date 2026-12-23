package in.medmate.pharmacy.application.orders;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.fasterxml.jackson.databind.ObjectMapper;
import in.medmate.pharmacy.application.orders.OrderViews.OrderList;
import in.medmate.pharmacy.application.orders.OrderViews.OrderView;
import in.medmate.pharmacy.domain.customer.WalletAccount;
import in.medmate.pharmacy.domain.identity.Account;
import in.medmate.pharmacy.domain.identity.Pharmacy;
import in.medmate.pharmacy.domain.orders.CustomerOrder;
import in.medmate.pharmacy.domain.orders.CustomerOrderEvent;
import in.medmate.pharmacy.domain.orders.CustomerOrderLine;
import in.medmate.pharmacy.domain.orders.CustomerOrderPharmacy;
import in.medmate.pharmacy.domain.orders.OrderRules;
import in.medmate.pharmacy.domain.prescriptions.PrescriptionUpload;
import in.medmate.pharmacy.persistence.customer.WalletAccountRepository;
import in.medmate.pharmacy.persistence.identity.AccountRepository;
import in.medmate.pharmacy.persistence.identity.PharmacyRepository;
import in.medmate.pharmacy.persistence.orders.CustomerOrderEventRepository;
import in.medmate.pharmacy.persistence.orders.CustomerOrderLineRepository;
import in.medmate.pharmacy.persistence.orders.CustomerOrderPharmacyRepository;
import in.medmate.pharmacy.persistence.orders.CustomerOrderRepository;
import in.medmate.pharmacy.persistence.prescriptions.PrescriptionUploadPageRepository;
import in.medmate.pharmacy.persistence.prescriptions.PrescriptionUploadRepository;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class OrderViewsTest {

  private static final Instant NOW = Instant.parse("2026-12-13T10:00:00Z");
  private final UUID accountId = UUID.randomUUID();
  private final UUID riderId = UUID.randomUUID();
  private final UUID ownerId = UUID.randomUUID();
  private final UUID pharmacyId = UUID.randomUUID();
  private final UUID uploadId = UUID.randomUUID();
  private final CustomerOrderRepository orders = mock(CustomerOrderRepository.class);
  private final CustomerOrderLineRepository lines = mock(CustomerOrderLineRepository.class);
  private final CustomerOrderPharmacyRepository shops = mock(CustomerOrderPharmacyRepository.class);
  private final CustomerOrderEventRepository events = mock(CustomerOrderEventRepository.class);
  private final AccountRepository accounts = mock(AccountRepository.class);
  private final PharmacyRepository pharmacies = mock(PharmacyRepository.class);
  private final WalletAccountRepository wallets = mock(WalletAccountRepository.class);
  private final PrescriptionUploadRepository uploads = mock(PrescriptionUploadRepository.class);
  private final OrderViews views =
      new OrderViews(
          orders,
          lines,
          shops,
          events,
          mock(PrescriptionUploadPageRepository.class),
          accounts,
          pharmacies,
          wallets,
          uploads);

  @Test
  void viewKeepsStoredFieldsAndFillsTheLostOnes() throws Exception {
    CustomerOrder order = order(OrderRules.CONFIRMATION_PENDING, new BigDecimal("12.50"));
    CustomerOrder other = order(OrderRules.DELIVERED, new BigDecimal("4.00"));
    order.setFeeParts(
        new BigDecimal("1.20"),
        new BigDecimal("2.00"),
        new BigDecimal("3.00"),
        new BigDecimal("0.50"));
    order.setDeliveryInstructions("Leave at the door");
    order.setRiderAccountId(riderId);
    order.setRiderEarnRupees(18);
    CustomerOrder otherAccount = foreign(UUID.randomUUID(), "checkout");
    CustomerOrder otherKey = foreign(accountId, "next");
    when(orders.findByAccountIdInAndCheckoutKeyInOrderByIdAsc(
            Set.of(accountId), Set.of("checkout")))
        .thenReturn(List.of(order, other, otherAccount, otherKey));
    when(lines.findByOrderIdInOrderByIdAsc(Set.of(order.getId())))
        .thenReturn(
            List.of(
                CustomerOrderLine.open(
                    order.getId(),
                    pharmacyId,
                    "P1",
                    "Crocin",
                    null,
                    1,
                    BigDecimal.ONE,
                    BigDecimal.ONE,
                    true)));
    when(shops.findByOrderIdInOrderByPharmacyIdAsc(Set.of(order.getId())))
        .thenReturn(
            List.of(
                CustomerOrderPharmacy.open(
                    order.getId(),
                    pharmacyId,
                    "Shop",
                    12.97,
                    77.59,
                    BigDecimal.TEN,
                    BigDecimal.ZERO,
                    BigDecimal.ONE,
                    BigDecimal.ONE,
                    0,
                    BigDecimal.TEN)));
    when(events.findByOrderIdInOrderByOccurredAtAscIdAsc(Set.of(order.getId())))
        .thenReturn(
            List.of(CustomerOrderEvent.open(order.getId(), order.getStatus(), null, null, NOW)));
    when(accounts.findById(accountId))
        .thenReturn(Optional.of(new Account(accountId, "9800011122", "customer", "Asha", NOW)));
    when(accounts.findById(riderId))
        .thenReturn(Optional.of(new Account(riderId, "9800011133", "rider", "Ravi", NOW)));
    when(accounts.findById(ownerId))
        .thenReturn(Optional.of(new Account(ownerId, "9800011144", "pharmacy", "Nia", NOW)));
    Pharmacy shop = mock(Pharmacy.class);
    when(shop.getOwnerAccountId()).thenReturn(ownerId);
    when(shop.getAddress()).thenReturn("12 Road");
    when(shop.getCity()).thenReturn("Bengaluru");
    when(shop.getDrugLicenceNo()).thenReturn("DL-1");
    when(shop.getPharmacistName()).thenReturn("Nia");
    when(pharmacies.findById(pharmacyId)).thenReturn(Optional.of(shop));
    WalletAccount wallet = WalletAccount.open(accountId, "ASHA11", NOW);
    wallet.add(40);
    when(wallets.findAllById(Set.of(accountId))).thenReturn(List.of(wallet));
    when(uploads.findById(uploadId))
        .thenReturn(
            Optional.of(
                PrescriptionUpload.pending(
                    uploadId, accountId, "rx.pdf", "application/pdf", "key", NOW)));
    OrderView view = views.show(order, true);
    assertThat(view.deliveryFee()).isEqualTo("0.00");
    assertThat(view.platformFee()).isEqualTo("1.00");
    assertThat(view.extraFee()).isEqualTo("0.00");
    assertThat(view.customer().accountId()).isEqualTo(accountId);
    assertThat(view.customer().phone()).isEqualTo("9800011122");
    assertThat(view.customer().displayName()).isEqualTo("Asha");
    assertThat(view.deliveryInstructions()).isEqualTo("Leave at the door");
    assertThat(view.eta()).isNotNull();
    assertThat(view.eta().minutesLow()).isEqualTo(OrderRules.eta(view.eta().distanceKm()).low());
    assertThat(view.eta().minutesHigh()).isEqualTo(view.eta().minutesLow() + 15);
    assertThat(view.reward().earned()).isZero();
    assertThat(views.rider(order, true).reward().earned()).isEqualTo(18);
    assertThat(view.reward().walletBalance()).isEqualTo(40);
    assertThat(view.taxTotal()).isEqualTo("1.20");
    assertThat(view.handlingFee()).isEqualTo("2.00");
    assertThat(view.codFee()).isEqualTo("3.00");
    assertThat(view.instantFee()).isEqualTo("0.50");
    assertThat(view.prescriptionFileName()).isEqualTo("rx.pdf");
    assertThat(view.prescriptionContentType()).isEqualTo("application/pdf");
    assertThat(view.prescriptionPages()).isEqualTo(1);
    assertThat(view.handedTo()).isNull();
    assertThat(view.handedToName()).isNull();
    assertThat(view.riderAccountId()).isEqualTo(riderId);
    assertThat(view.rider().phone()).isEqualTo("9800011133");
    assertThat(view.rider().displayName()).isEqualTo("Ravi");
    assertThat(view.checkoutOrderIds()).containsExactly(order.getId(), other.getId());
    assertThat(view.pharmacies().get(0).phone()).isEqualTo("9800011144");
    assertThat(view.pharmacies().get(0).address()).isEqualTo("12 Road");
    assertThat(view.pharmacies().get(0).city()).isEqualTo("Bengaluru");
    assertThat(view.pharmacies().get(0).drugLicenceNo()).isEqualTo("DL-1");
    assertThat(view.pharmacies().get(0).pharmacistName()).isEqualTo("Nia");
    assertThat(view.pharmacies().get(0).distanceKm()).isEqualTo(view.eta().distanceKm());
    assertThat(view.pharmacies().get(0).payable()).isEqualTo("10.00");
    String json = new ObjectMapper().findAndRegisterModules().writeValueAsString(view);
    assertThat(json).contains(other.getId().toString());
    CustomerOrder alone = placed(OrderRules.CONFIRMATION_PENDING, BigDecimal.ONE, null, null);
    when(orders.findByAccountIdInAndCheckoutKeyInOrderByIdAsc(
            Set.of(accountId), Set.of("checkout")))
        .thenReturn(List.of(alone));
    when(lines.findByOrderIdInOrderByIdAsc(Set.of(alone.getId()))).thenReturn(List.of());
    when(shops.findByOrderIdInOrderByPharmacyIdAsc(Set.of(alone.getId()))).thenReturn(List.of());
    when(events.findByOrderIdInOrderByOccurredAtAscIdAsc(Set.of(alone.getId())))
        .thenReturn(List.of());
    OrderView bare = views.show(alone, false);
    assertThat(bare.eta()).isNull();
    assertThat(bare.prescriptionFileName()).isNull();
    assertThat(bare.rider()).isNull();
    assertThat(bare.deliveryOtp()).isNull();
    assertThat(bare.taxTotal()).isEqualTo("0.00");
    assertThat(alone.getTaxTotal()).isEqualByComparingTo("0.00");
    assertThat(alone.getHandlingFee()).isEqualByComparingTo("0.00");
    assertThat(alone.getCodFee()).isEqualByComparingTo("0.00");
    assertThat(alone.getInstantFee()).isEqualByComparingTo("0.00");
    alone.setFeeParts(BigDecimal.ONE, BigDecimal.ONE, BigDecimal.ONE, BigDecimal.ONE);
    assertThat(alone.getTaxTotal()).isEqualByComparingTo("1.00");
    assertThat(alone.getHandlingFee()).isEqualByComparingTo("1.00");
    assertThat(alone.getCodFee()).isEqualByComparingTo("1.00");
    assertThat(alone.getInstantFee()).isEqualByComparingTo("1.00");
    String omitted = new ObjectMapper().findAndRegisterModules().writeValueAsString(bare);
    assertThat(omitted).doesNotContain("checkoutOrderIds");
    UUID second = UUID.randomUUID();
    UUID third = UUID.randomUUID();
    when(shops.findByOrderIdInOrderByPharmacyIdAsc(Set.of(order.getId())))
        .thenReturn(
            List.of(
                CustomerOrderPharmacy.open(
                    order.getId(),
                    pharmacyId,
                    "Nowhere",
                    null,
                    null,
                    BigDecimal.TEN,
                    BigDecimal.ZERO,
                    BigDecimal.ONE,
                    BigDecimal.ZERO,
                    0,
                    BigDecimal.TEN),
                CustomerOrderPharmacy.open(
                    order.getId(),
                    pharmacyId,
                    "Half",
                    12.97,
                    null,
                    BigDecimal.TEN,
                    BigDecimal.ZERO,
                    BigDecimal.ONE,
                    BigDecimal.ZERO,
                    0,
                    BigDecimal.TEN),
                CustomerOrderPharmacy.open(
                    order.getId(),
                    pharmacyId,
                    "Far",
                    Double.NaN,
                    77.59,
                    BigDecimal.TEN,
                    BigDecimal.ZERO,
                    BigDecimal.ONE,
                    BigDecimal.ZERO,
                    0,
                    BigDecimal.TEN),
                CustomerOrderPharmacy.open(
                    order.getId(),
                    second,
                    "Near",
                    12.97,
                    77.59,
                    BigDecimal.TEN,
                    BigDecimal.ZERO,
                    BigDecimal.ONE,
                    BigDecimal.ZERO,
                    0,
                    BigDecimal.TEN),
                CustomerOrderPharmacy.open(
                    order.getId(),
                    third,
                    "After",
                    12.98,
                    77.60,
                    BigDecimal.TEN,
                    BigDecimal.ZERO,
                    BigDecimal.ONE,
                    BigDecimal.ZERO,
                    0,
                    BigDecimal.TEN)));
    when(accounts.findById(riderId)).thenReturn(Optional.empty());
    when(accounts.findById(accountId)).thenReturn(null);
    Pharmacy noOwner = mock(Pharmacy.class);
    when(noOwner.getOwnerAccountId()).thenReturn(null);
    when(accounts.findById(ownerId)).thenReturn(Optional.empty());
    when(pharmacies.findById(pharmacyId)).thenReturn(Optional.of(noOwner));
    when(pharmacies.findById(second)).thenReturn(Optional.empty());
    when(pharmacies.findById(third)).thenReturn(Optional.of(shop));
    when(uploads.findById(uploadId)).thenReturn(Optional.empty());
    order.setCashfreeOrderId("cf-1");
    order.setPaymentSessionId("sess");
    assertThat(views.show(order, true, false).payment().sessionId()).isNull();
    assertThat(views.show(order, false).eta()).isNotNull();
    order.setStatus(OrderRules.PAYMENT_PENDING);
    assertThat(views.show(order, true).payment().sessionId()).isEqualTo("sess");
    CustomerOrder noLatitude = placed(OrderRules.CONFIRMATION_PENDING, BigDecimal.ONE, null, null);
    when(lines.findByOrderIdInOrderByIdAsc(Set.of(noLatitude.getId()))).thenReturn(List.of());
    when(events.findByOrderIdInOrderByOccurredAtAscIdAsc(Set.of(noLatitude.getId())))
        .thenReturn(List.of());
    List<CustomerOrderPharmacy> placed =
        List.of(
            CustomerOrderPharmacy.open(
                noLatitude.getId(),
                pharmacyId,
                "Near",
                12.97,
                77.59,
                BigDecimal.TEN,
                BigDecimal.ZERO,
                BigDecimal.ONE,
                BigDecimal.ZERO,
                0,
                BigDecimal.TEN));
    when(shops.findByOrderIdInOrderByPharmacyIdAsc(Set.of(noLatitude.getId()))).thenReturn(placed);
    assertThat(views.show(noLatitude, false).eta()).isNull();
    CustomerOrder noLongitude =
        CustomerOrder.open(
            UUID.randomUUID(),
            accountId,
            "checkout",
            null,
            "COD",
            "INSTANT",
            null,
            null,
            OrderRules.CONFIRMATION_PENDING,
            OrderRules.PENDING,
            BigDecimal.TEN,
            BigDecimal.ZERO.setScale(2),
            BigDecimal.ZERO.setScale(2),
            BigDecimal.ONE,
            BigDecimal.ZERO.setScale(2),
            BigDecimal.ONE,
            0,
            "Asha",
            "9800011122",
            12.97,
            null,
            "1234",
            NOW);
    when(lines.findByOrderIdInOrderByIdAsc(Set.of(noLongitude.getId()))).thenReturn(List.of());
    when(events.findByOrderIdInOrderByOccurredAtAscIdAsc(Set.of(noLongitude.getId())))
        .thenReturn(List.of());
    when(shops.findByOrderIdInOrderByPharmacyIdAsc(Set.of(noLongitude.getId())))
        .thenReturn(
            List.of(
                CustomerOrderPharmacy.open(
                    noLongitude.getId(),
                    pharmacyId,
                    "Near",
                    12.97,
                    77.59,
                    BigDecimal.TEN,
                    BigDecimal.ZERO,
                    BigDecimal.ONE,
                    BigDecimal.ZERO,
                    0,
                    BigDecimal.TEN)));
    assertThat(views.show(noLongitude, false).eta()).isNull();
  }

  @Test
  void customerStatsCoverThisPageAndDeskStatsStayEmpty() {
    CustomerOrder delivered = order(OrderRules.DELIVERED, new BigDecimal("10.50"));
    CustomerOrder cancelled = order(OrderRules.CANCELLED, new BigDecimal("4.00"));
    CustomerOrder open = order(OrderRules.CONFIRMATION_PENDING, new BigDecimal("2.00"));
    when(lines.findByOrderIdInOrderByIdAsc(org.mockito.ArgumentMatchers.any()))
        .thenReturn(List.of());
    when(shops.findByOrderIdInOrderByPharmacyIdAsc(org.mockito.ArgumentMatchers.any()))
        .thenReturn(List.of());
    when(events.findByOrderIdInOrderByOccurredAtAscIdAsc(org.mockito.ArgumentMatchers.any()))
        .thenReturn(List.of());
    when(orders.findByAccountIdInAndCheckoutKeyInOrderByIdAsc(
            Set.of(accountId), Set.of("checkout")))
        .thenReturn(List.of());
    OrderList page = views.counted(List.of(delivered, cancelled, open));
    assertThat(page.stats().orders()).isEqualTo(3);
    assertThat(page.stats().active()).isEqualTo(1);
    assertThat(page.stats().spentOnDelivered()).isEqualTo("10.50");
    OrderList desk = views.desk(List.of(open), false);
    assertThat(desk.stats().orders()).isZero();
    assertThat(desk.stats().active()).isZero();
    assertThat(desk.stats().spentOnDelivered()).isEqualTo("0.00");
    assertThat(desk.orders()).hasSize(1);
  }

  private CustomerOrder order(String status, BigDecimal payable) {
    return placed(status, payable, uploadId, 12.9716);
  }

  private CustomerOrder placed(String status, BigDecimal payable, UUID upload, Double latitude) {
    return CustomerOrder.open(
        UUID.randomUUID(),
        accountId,
        "checkout",
        null,
        "COD",
        "INSTANT",
        null,
        upload,
        status,
        OrderRules.PENDING,
        BigDecimal.TEN,
        BigDecimal.ZERO.setScale(2),
        BigDecimal.ZERO.setScale(2),
        BigDecimal.ONE,
        BigDecimal.ZERO.setScale(2),
        payable,
        0,
        "Asha",
        "9800011122",
        latitude,
        77.5946,
        "1234",
        NOW);
  }

  private static CustomerOrder foreign(UUID account, String key) {
    CustomerOrder row = mock(CustomerOrder.class);
    when(row.getAccountId()).thenReturn(account);
    when(row.getCheckoutKey()).thenReturn(key);
    return row;
  }
}
