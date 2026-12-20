package in.medmate.pharmacy.application.notifications;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import in.medmate.pharmacy.domain.notifications.InboxRules;
import in.medmate.pharmacy.domain.orders.CustomerOrder;
import in.medmate.pharmacy.domain.orders.CustomerOrderPharmacy;
import in.medmate.pharmacy.domain.orders.OrderRules;
import in.medmate.pharmacy.persistence.orders.CustomerOrderPharmacyRepository;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class PharmacyNoticeTest {

  private static final UUID ORDER = UUID.fromString("00000000-0000-4000-8000-000000000010");
  private static final UUID PHARMACY = UUID.fromString("00000000-0000-4000-8000-000000000001");
  private static final UUID CASE = UUID.fromString("00000000-0000-4000-8000-000000000020");
  private static final UUID MESSAGE = UUID.fromString("00000000-0000-4000-8000-000000000021");

  private final PharmacyInboxService inbox = mock(PharmacyInboxService.class);
  private final CustomerOrderPharmacyRepository shops = mock(CustomerOrderPharmacyRepository.class);
  private final PharmacyNotice notice = new PharmacyNotice(inbox, shops);

  @Test
  void emitsOrderAndSupportNotices() {
    CustomerOrder order = order("Asha");
    when(shops.findByOrderIdOrderByPharmacyIdAsc(ORDER)).thenReturn(List.of(shop()));
    notice.orderMoved(order, OrderRules.CONFIRMATION_PENDING);
    verify(inbox)
        .record(
            eq(PHARMACY),
            eq(InboxRules.ORDER_NEW),
            eq("New order to accept"),
            eq("Asha"),
            eq(ORDER.toString()),
            eq(InboxRules.orderHref(ORDER)),
            eq("order-new:" + ORDER));
    notice.orderMoved(order, OrderRules.RIDER_ARRIVED_PHARMACY);
    verify(inbox)
        .record(
            eq(PHARMACY),
            eq(InboxRules.RIDER_ARRIVED),
            eq("Rider at pharmacy"),
            eq("Asha"),
            eq(ORDER.toString()),
            eq(InboxRules.orderHref(ORDER)),
            eq("rider-arrived:" + ORDER));
    notice.stillLooking(order);
    verify(inbox)
        .record(
            eq(PHARMACY),
            eq(InboxRules.STILL_LOOKING),
            eq("Still looking for a rider"),
            eq("Asha"),
            eq(ORDER.toString()),
            eq(InboxRules.orderHref(ORDER)),
            eq("still-looking:" + ORDER));
    notice.orderMoved(order, OrderRules.DELIVERED);
    notice.orderMoved(null, OrderRules.CONFIRMATION_PENDING);
    notice.orderMoved(order, null);
    notice.stillLooking(null);

    notice.supportReply(PHARMACY, CASE, MESSAGE, "Need help");
    verify(inbox)
        .record(
            eq(PHARMACY),
            eq(InboxRules.SUPPORT_REPLY),
            eq("Support replied"),
            eq("Need help"),
            eq(CASE.toString()),
            eq(InboxRules.supportHref(CASE)),
            eq("support-reply:" + MESSAGE));
    notice.supportResolved(PHARMACY, CASE, "Need help");
    notice.supportReply(null, CASE, MESSAGE, "x");
    notice.supportReply(PHARMACY, null, MESSAGE, "x");
    notice.supportReply(PHARMACY, CASE, null, "x");
    notice.supportResolved(PHARMACY, null, "x");
    notice.supportResolved(null, CASE, "x");
    notice.supportReply(PHARMACY, CASE, MESSAGE, " ");
    notice.supportReply(PHARMACY, CASE, MESSAGE, null);
    notice.supportResolved(PHARMACY, CASE, null);
    notice.supportResolved(PHARMACY, CASE, " ");
    verify(inbox, never()).record(eq(null), any(), any(), any(), any(), any(), any());
  }

  @Test
  void fallsBackWhenThePatientNameIsBlank() {
    CustomerOrder order = order(null);
    when(shops.findByOrderIdOrderByPharmacyIdAsc(ORDER)).thenReturn(List.of(shop()));
    notice.orderMoved(order, OrderRules.CONFIRMATION_PENDING);
    verify(inbox)
        .record(
            eq(PHARMACY),
            eq(InboxRules.ORDER_NEW),
            eq("New order to accept"),
            eq("A customer placed an order"),
            eq(ORDER.toString()),
            eq(InboxRules.orderHref(ORDER)),
            eq("order-new:" + ORDER));
    notice.orderMoved(order(" "), OrderRules.CONFIRMATION_PENDING);
  }

  private static CustomerOrder order(String name) {
    return CustomerOrder.open(
        ORDER,
        UUID.randomUUID(),
        "key",
        UUID.randomUUID(),
        "COD",
        "STANDARD",
        null,
        null,
        OrderRules.CONFIRMATION_PENDING,
        OrderRules.PENDING,
        BigDecimal.TEN,
        BigDecimal.ZERO,
        BigDecimal.ZERO,
        BigDecimal.ZERO,
        BigDecimal.ZERO,
        BigDecimal.TEN,
        0,
        name,
        "9800011122",
        12.9,
        77.5,
        "1234",
        Instant.parse("2026-12-21T04:00:00Z"));
  }

  private static CustomerOrderPharmacy shop() {
    return CustomerOrderPharmacy.open(
        ORDER,
        PHARMACY,
        "Shop",
        12.97,
        77.59,
        BigDecimal.TEN,
        BigDecimal.ZERO,
        BigDecimal.ONE,
        BigDecimal.ZERO,
        0,
        BigDecimal.TEN);
  }
}
