package in.medmate.pharmacy_server.orders.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import in.medmate.pharmacy_server.cart.cashfree.CashfreePayments;
import in.medmate.pharmacy_server.identity.access.AccountPrincipal;
import in.medmate.pharmacy_server.identity.access.AccountType;
import in.medmate.pharmacy_server.identity.documents.DocumentStore;
import in.medmate.pharmacy_server.orders.CodCollection;
import in.medmate.pharmacy_server.orders.DeliveryHandover;
import in.medmate.pharmacy_server.orders.store.OrderOfferStore;
import in.medmate.pharmacy_server.orders.store.OrderStore;
import in.medmate.pharmacy_server.orders.store.RiderRideOfferStore;
import in.medmate.pharmacy_server.riders.live.RiderLive;
import in.medmate.pharmacy_server.riders.live.RiderLocationIndex;
import in.medmate.pharmacy_server.riders.web.RiderWalletService;
import in.medmate.pharmacy_server.shared.error.ApiProblem;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.context.ApplicationEventPublisher;

class RiderCollectionTest {

    private static final UUID ORDER = UUID.fromString("00000000-0000-4000-8000-0000000000aa");
    private static final UUID RIDER = UUID.fromString("00000000-0000-4000-8000-0000000000bb");
    private static final UUID CUSTOMER = UUID.fromString("00000000-0000-4000-8000-0000000000cc");
    private static final Instant NOW = Instant.parse("2026-03-01T12:00:00Z");
    private static final String QR = "data:image/png;base64,abc";

    private final OrderStore store = Mockito.mock(OrderStore.class);
    private final OrderService customerOrders = Mockito.mock(OrderService.class);
    private final CashfreePayments cashfree = Mockito.mock(CashfreePayments.class);
    private final RiderOrderService orders = new RiderOrderService(
            store,
            Mockito.mock(OrderOfferStore.class),
            Mockito.mock(RiderRideOfferStore.class),
            customerOrders,
            Mockito.mock(RiderLocationIndex.class),
            Mockito.mock(RiderLive.class),
            Mockito.mock(DispatchSettings.class),
            Clock.fixed(NOW, ZoneOffset.UTC),
            Mockito.mock(ApplicationEventPublisher.class),
            Mockito.mock(DocumentStore.class),
            cashfree,
            Mockito.mock(RiderWalletService.class),
            Mockito.mock(in.medmate.pharmacy_server.billing.web.OnlineInvoiceService.class));

    @Test
    void deliverRefusesAnUnpaidCashOrder() {
        when(store.find(ORDER)).thenReturn(Optional.of(order("NOT_REQUIRED", null, null, null)));
        when(store.deliveryOtpAttempts(ORDER)).thenReturn(0);

        assertThatThrownBy(() -> orders.deliver(rider(), ORDER, "4821", new DeliveryHandover.Receipt("customer", null)))
                .isInstanceOf(ApiProblem.class)
                .hasMessage(CodCollection.DUE);

        verify(store, never()).saveHandover(any(), any(), any(), any());
    }

    @Test
    void anOpenQrIsReusedUntilCashfreeSaysItIsPaid() {
        when(store.find(ORDER)).thenReturn(Optional.of(order("PENDING", "cf-1", "session", QR)));
        when(cashfree.readOrder("cf-1"))
                .thenReturn(new CashfreePayments.GatewayOrder("cf-1", "ACTIVE", new BigDecimal("40.00")));

        assertThat(orders.collect(rider(), ORDER)).isEqualTo(new OrderViews.Collection("PENDING", QR));

        verify(cashfree, never()).openOrder(any(), any(), any(), any(), any(), any(), any());
        when(cashfree.readOrder("cf-1"))
                .thenReturn(new CashfreePayments.GatewayOrder("cf-1", "PAID", new BigDecimal("40.00")));

        assertThat(orders.collect(rider(), ORDER)).isEqualTo(new OrderViews.Collection("PAID", null));

        verify(customerOrders).settleCollection("cf-1", new BigDecimal("40.00"));
    }

    @Test
    void aClosedQrOpensAFreshCashfreeOrder() {
        when(store.find(ORDER)).thenReturn(Optional.of(order("PENDING", "cf-old", "session", QR)));
        when(cashfree.readOrder("cf-old"))
                .thenReturn(new CashfreePayments.GatewayOrder("cf-old", "EXPIRED", new BigDecimal("40.00")));
        when(store.customer(CUSTOMER))
                .thenReturn(Optional.of(new OrderStore.CustomerRef(CUSTOMER, "9845012345", "Ada")));
        String next = ORDER + "-cod-" + NOW.getEpochSecond();
        when(cashfree.openOrder(next, next, new BigDecimal("40.00"), "UPI", CUSTOMER, "9845012345", "Ada"))
                .thenReturn(new CashfreePayments.Session(next, "sess-2", "sandbox"));
        when(cashfree.upiQr("sess-2")).thenReturn(QR);

        assertThat(orders.collect(rider(), ORDER)).isEqualTo(new OrderViews.Collection("PENDING", QR));

        verify(store).attachSession(ORDER, next, "sess-2", NOW);
        verify(store).saveUpiQr(ORDER, QR, NOW);
    }

    private static AccountPrincipal rider() {
        return new AccountPrincipal(
                RIDER,
                "919800000001",
                AccountType.RIDER,
                "Ria",
                false,
                null,
                null,
                null,
                null,
                null,
                Set.of(),
                Set.of(),
                true,
                null);
    }

    private static OrderStore.OrderRow order(String paymentStatus, String cashfreeId, String session, String qr) {
        return new OrderStore.OrderRow(
                ORDER,
                CUSTOMER,
                null,
                "COD",
                "STANDARD",
                null,
                null,
                "RIDER_ARRIVED_CUSTOMER",
                null,
                RIDER,
                "INR",
                new BigDecimal("40.00"),
                BigDecimal.ZERO,
                BigDecimal.ZERO,
                BigDecimal.ZERO,
                BigDecimal.ZERO,
                BigDecimal.ZERO,
                BigDecimal.ZERO,
                BigDecimal.ZERO,
                new BigDecimal("40.00"),
                NOW,
                NOW,
                paymentStatus,
                cashfreeId,
                session,
                null,
                "4821",
                qr);
    }
}
