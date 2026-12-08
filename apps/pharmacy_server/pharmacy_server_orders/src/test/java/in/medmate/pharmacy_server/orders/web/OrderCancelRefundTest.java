package in.medmate.pharmacy_server.orders.web;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import in.medmate.pharmacy_server.cart.cashfree.CashfreePayments;
import in.medmate.pharmacy_server.cart.store.CartStore;
import in.medmate.pharmacy_server.cart.web.CartService;
import in.medmate.pharmacy_server.customer.store.AddressStore;
import in.medmate.pharmacy_server.customer.web.WalletService;
import in.medmate.pharmacy_server.identity.store.PharmacyStore;
import in.medmate.pharmacy_server.orders.store.OrderStore;
import in.medmate.pharmacy_server.shared.error.ApiProblem;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.context.ApplicationEventPublisher;

class OrderCancelRefundTest {

    private static final UUID ORDER = UUID.fromString("00000000-0000-4000-8000-0000000000aa");
    private static final Instant NOW = Instant.parse("2026-03-01T12:00:00Z");

    private final OrderStore store = Mockito.mock(OrderStore.class);
    private final CashfreePayments cashfree = Mockito.mock(CashfreePayments.class);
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
            Mockito.mock(ApplicationEventPublisher.class));

    @Test
    void cashOnDeliveryIsNotRefunded() {
        orders.refundPrepaid(row("COD", "NOT_REQUIRED", "40.00", "0.00", null, null));

        verify(cashfree, never()).refund(any(), any(), any());
        verify(store, never()).markRefunded(any(), any());
    }

    @Test
    void anUnpaidOnlineOrderIsNotRefunded() {
        when(cashfree.readOrder("cf-1"))
                .thenReturn(new CashfreePayments.GatewayOrder("cf-1", "ACTIVE", new BigDecimal("120.50")));

        orders.refundPrepaid(row("UPI", "PENDING", "120.50", "9.00", "cf-1", null));

        verify(cashfree, never()).refund(any(), any(), any());
        verify(store, never()).markRefunded(any(), any());
    }

    @Test
    void aPaidOnlineOrderIsRefundedExceptThePlatformFee() {
        orders.refundPrepaid(row("CARD", "PAID", "120.50", "9.00", "cf-1", null));

        verify(cashfree).refund("cf-1", "000000000000400080000000000000aa", new BigDecimal("111.50"));
        verify(store).markRefunded(ORDER, NOW);
        verify(cashfree, never()).readOrder(any());
    }

    @Test
    void aCapturedCheckoutThatHasNotSettledIsRefunded() {
        when(cashfree.readOrder("cf-1"))
                .thenReturn(new CashfreePayments.GatewayOrder("cf-1", "PAID", new BigDecimal("120.50")));

        orders.refundPrepaid(row("UPI", "PENDING", "120.50", "9.00", "cf-1", null));

        verify(cashfree).refund("cf-1", "000000000000400080000000000000aa", new BigDecimal("111.50"));
        verify(store).markRefunded(ORDER, NOW);
    }

    @Test
    void aSplitSliceUsesTheCheckoutPayment() {
        UUID checkout = UUID.fromString("00000000-0000-4000-8000-0000000000bb");
        when(store.cashfreeOrderIdForCheckout(checkout)).thenReturn(Optional.of("cf-parent"));

        orders.refundPrepaid(row("UPI", "PAID", "40.00", "3.00", null, checkout));

        verify(cashfree).refund("cf-parent", "000000000000400080000000000000aa", new BigDecimal("37.00"));
        verify(store).markRefunded(ORDER, NOW);
    }

    @Test
    void aPaidOrderWithNoCashfreePaymentIsRejected() {
        assertThatThrownBy(() -> orders.refundPrepaid(row("UPI", "PAID", "40.00", "3.00", null, null)))
                .isInstanceOf(ApiProblem.class)
                .hasMessage("Order has no Cashfree payment");

        verify(store, never()).markRefunded(any(), any());
    }

    @Test
    void aFeeThatCoversThePayableIsKept() {
        orders.refundPrepaid(row("UPI", "PAID", "9.00", "9.00", "cf-1", null));

        verify(cashfree, never()).refund(any(), any(), any());
        verify(store, never()).markRefunded(any(), any());
    }

    private static OrderStore.OrderRow row(
            String method,
            String paymentStatus,
            String payable,
            String platformFee,
            String cashfreeOrderId,
            UUID checkoutId) {
        return new OrderStore.OrderRow(
                ORDER,
                UUID.randomUUID(),
                null,
                method,
                "STANDARD",
                null,
                null,
                "CONFIRMATION_PENDING",
                null,
                null,
                "INR",
                new BigDecimal(payable),
                BigDecimal.ZERO,
                BigDecimal.ZERO,
                BigDecimal.ZERO,
                new BigDecimal(platformFee),
                BigDecimal.ZERO,
                BigDecimal.ZERO,
                BigDecimal.ZERO,
                new BigDecimal(payable),
                NOW,
                NOW,
                paymentStatus,
                cashfreeOrderId,
                null,
                checkoutId,
                "4821",
                null);
    }
}
