package in.medmate.pharmacy_server.orders.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import in.medmate.pharmacy_server.cart.cashfree.CashfreePayments;
import in.medmate.pharmacy_server.cart.cashfree.CashfreeSignature;
import in.medmate.pharmacy_server.cart.store.CartStore;
import in.medmate.pharmacy_server.cart.web.CartService;
import in.medmate.pharmacy_server.customer.store.AddressStore;
import in.medmate.pharmacy_server.customer.web.WalletService;
import in.medmate.pharmacy_server.identity.store.PharmacyStore;
import in.medmate.pharmacy_server.orders.store.OrderStore;
import in.medmate.pharmacy_server.shared.error.ApiProblem;
import in.medmate.pharmacy_server.shared.push.PushNotice;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.Mockito;
import org.springframework.context.ApplicationEventPublisher;

class OrderCollectionTest {

    private static final UUID ORDER = UUID.fromString("00000000-0000-4000-8000-0000000000aa");
    private static final UUID RIDER = UUID.fromString("00000000-0000-4000-8000-0000000000bb");
    private static final Instant NOW = Instant.parse("2026-03-01T12:00:00Z");

    private final OrderStore store = Mockito.mock(OrderStore.class);
    private final CashfreePayments cashfree = Mockito.mock(CashfreePayments.class);
    private final ApplicationEventPublisher events = Mockito.mock(ApplicationEventPublisher.class);
    private final OrderService orders = new OrderService(
            store,
            Mockito.mock(CartService.class),
            Mockito.mock(CartStore.class),
            Mockito.mock(AddressStore.class),
            Mockito.mock(PharmacyStore.class),
            Mockito.mock(WalletService.class),
            cashfree,
            Mockito.mock(in.medmate.pharmacy_server.billing.web.OnlineInvoiceService.class),
            Clock.fixed(NOW, ZoneOffset.UTC),
            events);

    @Test
    void aCodWebhookMarksThePaymentWithoutMovingTheOrder() {
        when(cashfree.secret()).thenReturn("secret");
        when(store.findByCashfreeOrderId("cf-1")).thenReturn(Optional.of(cod()));
        when(store.markCollectionPaid(ORDER, NOW)).thenReturn(1);
        byte[] body = webhook("PAYMENT_SUCCESS_WEBHOOK", "SUCCESS", "10.00");

        orders.acceptCashfree("1700000000", CashfreeSignature.sign("secret", "1700000000", body), body);

        verify(store).markCollectionPaid(ORDER, NOW);
        verify(store, never()).markPaid(any(), any(), any());
        ArgumentCaptor<Object> published = ArgumentCaptor.forClass(Object.class);
        verify(events).publishEvent(published.capture());
        PushNotice notice = (PushNotice) published.getValue();
        assertThat(notice.type()).isEqualTo("payment_collected");
        assertThat(notice.accountId()).isEqualTo(RIDER);
        assertThat(notice.subjectId()).isEqualTo(ORDER.toString());
        assertThat(notice.body()).isEqualTo("₹10.00 collected for this order.");

        when(store.markCollectionPaid(ORDER, NOW)).thenReturn(0);
        clearInvocations(events);
        orders.acceptCashfree("1700000000", CashfreeSignature.sign("secret", "1700000000", body), body);
        verify(events, never()).publishEvent(any());
    }

    @Test
    void aFailedCodAttemptLeavesTheQrPayable() {
        when(cashfree.secret()).thenReturn("secret");
        when(store.findByCashfreeOrderId("cf-1")).thenReturn(Optional.of(cod()));
        byte[] body = webhook("PAYMENT_FAILED_WEBHOOK", "FAILED", null);

        orders.acceptCashfree("1700000000", CashfreeSignature.sign("secret", "1700000000", body), body);

        verify(store, never()).markPaymentFailed(any(), any());
        verify(store, never()).markCollectionPaid(any(), any());
    }

    @Test
    void checkoutPaymentIsLeftToTheExistingSettlement() {
        when(store.findByCashfreeOrderId("cf-1")).thenReturn(Optional.of(checkout()));

        assertThat(orders.settleCollection("cf-1", new BigDecimal("10.00"))).isFalse();

        verify(store, never()).markCollectionPaid(any(), any());
    }

    @Test
    void aShortPaymentDoesNotClearTheBalance() {
        when(store.findByCashfreeOrderId("cf-1")).thenReturn(Optional.of(cod()));

        assertThatThrownBy(() -> orders.settleCollection("cf-1", new BigDecimal("9.00")))
                .isInstanceOf(ApiProblem.class)
                .hasMessage("Payment amount does not match the order");

        verify(store, never()).markCollectionPaid(any(), any());
        verify(events, never()).publishEvent(any());
    }

    private static byte[] webhook(String type, String status, String amount) {
        String payment = amount == null
                ? "\"payment\":{\"payment_status\":\"" + status + "\"}"
                : "\"payment\":{\"payment_status\":\"" + status + "\",\"payment_amount\":" + amount + "}";
        return ("{\"type\":\"" + type + "\",\"data\":{\"order\":{\"order_id\":\"cf-1\",\"order_amount\":10.00},"
                        + payment + "}}")
                .getBytes(StandardCharsets.UTF_8);
    }

    private static OrderStore.OrderRow cod() {
        return row("COD", "RIDER_ARRIVED_CUSTOMER", "PENDING");
    }

    private static OrderStore.OrderRow checkout() {
        return row("UPI", "PAYMENT_PENDING", "PENDING");
    }

    private static OrderStore.OrderRow row(String method, String status, String paymentStatus) {
        return new OrderStore.OrderRow(
                ORDER,
                UUID.randomUUID(),
                null,
                method,
                "STANDARD",
                null,
                null,
                status,
                null,
                RIDER,
                "INR",
                new BigDecimal("10.00"),
                BigDecimal.ZERO,
                BigDecimal.ZERO,
                BigDecimal.ZERO,
                BigDecimal.ZERO,
                BigDecimal.ZERO,
                BigDecimal.ZERO,
                BigDecimal.ZERO,
                new BigDecimal("10.00"),
                NOW,
                NOW,
                paymentStatus,
                "cf-1",
                "session",
                null,
                "4821",
                null);
    }
}
