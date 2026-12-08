package in.medmate.pharmacy_server.orders.web;

import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import in.medmate.pharmacy_server.cart.cashfree.CashfreePayments;
import in.medmate.pharmacy_server.identity.access.AccountPrincipal;
import in.medmate.pharmacy_server.identity.access.AccountType;
import in.medmate.pharmacy_server.identity.documents.DocumentStore;
import in.medmate.pharmacy_server.orders.DeliveryHandover;
import in.medmate.pharmacy_server.orders.store.OrderOfferStore;
import in.medmate.pharmacy_server.orders.store.OrderStore;
import in.medmate.pharmacy_server.orders.store.RiderRideOfferStore;
import in.medmate.pharmacy_server.riders.live.RiderLive;
import in.medmate.pharmacy_server.riders.live.RiderLocationIndex;
import in.medmate.pharmacy_server.riders.web.RiderWalletService;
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

class RiderDeliveryWalletTest {

    private static final UUID ORDER = UUID.fromString("00000000-0000-4000-8000-0000000000aa");
    private static final UUID RIDER = UUID.fromString("00000000-0000-4000-8000-0000000000bb");
    private static final Instant NOW = Instant.parse("2026-12-08T03:00:00Z");

    private final OrderStore store = Mockito.mock(OrderStore.class);
    private final OrderService customerOrders = Mockito.mock(OrderService.class);
    private final RiderWalletService wallets = Mockito.mock(RiderWalletService.class);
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
            Mockito.mock(CashfreePayments.class),
            wallets,
            Mockito.mock(in.medmate.pharmacy_server.billing.web.OnlineInvoiceService.class));

    @Test
    void aDeliveredOrderCreditsTheLockedEarn() {
        OrderStore.OrderRow row = arrived();
        when(store.find(ORDER)).thenReturn(Optional.of(row));
        when(store.deliveryOtpAttempts(ORDER)).thenReturn(0);
        when(store.advanceForRider(ORDER, RIDER, "RIDER_ARRIVED_CUSTOMER", "DELIVERED", NOW))
                .thenReturn(1);
        when(store.riderEarn(ORDER)).thenReturn(Optional.of(35));
        OrderViews.Order view = Mockito.mock(OrderViews.Order.class);
        when(view.withoutDeliveryOtp()).thenReturn(view);
        when(customerOrders.read(ORDER, row)).thenReturn(view);

        orders.deliver(rider(), ORDER, "4821", new DeliveryHandover.Receipt("customer", null));

        verify(wallets).creditEarn(RIDER, ORDER, 35);
    }

    @Test
    void aDeliveryWithoutEarnDoesNotOpenACredit() {
        OrderStore.OrderRow row = arrived();
        when(store.find(ORDER)).thenReturn(Optional.of(row));
        when(store.deliveryOtpAttempts(ORDER)).thenReturn(0);
        when(store.advanceForRider(ORDER, RIDER, "RIDER_ARRIVED_CUSTOMER", "DELIVERED", NOW))
                .thenReturn(1);
        when(store.riderEarn(ORDER)).thenReturn(Optional.empty());
        OrderViews.Order view = Mockito.mock(OrderViews.Order.class);
        when(view.withoutDeliveryOtp()).thenReturn(view);
        when(customerOrders.read(ORDER, row)).thenReturn(view);

        orders.deliver(rider(), ORDER, "4821", new DeliveryHandover.Receipt("customer", null));

        verify(wallets, never()).creditEarn(RIDER, ORDER, 35);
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

    private static OrderStore.OrderRow arrived() {
        return new OrderStore.OrderRow(
                ORDER,
                UUID.randomUUID(),
                null,
                "UPI",
                "INSTANT",
                null,
                null,
                "RIDER_ARRIVED_CUSTOMER",
                null,
                RIDER,
                "INR",
                BigDecimal.ONE,
                BigDecimal.ZERO,
                BigDecimal.ZERO,
                BigDecimal.ZERO,
                BigDecimal.ZERO,
                BigDecimal.ZERO,
                BigDecimal.ZERO,
                BigDecimal.ZERO,
                BigDecimal.ONE,
                NOW,
                NOW,
                "PAID",
                null,
                null,
                null,
                "4821",
                null);
    }
}
