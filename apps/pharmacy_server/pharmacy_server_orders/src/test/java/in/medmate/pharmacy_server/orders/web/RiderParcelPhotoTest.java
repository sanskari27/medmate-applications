package in.medmate.pharmacy_server.orders.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import in.medmate.pharmacy_server.cart.cashfree.CashfreePayments;
import in.medmate.pharmacy_server.identity.access.AccountPrincipal;
import in.medmate.pharmacy_server.identity.access.AccountType;
import in.medmate.pharmacy_server.identity.documents.DocumentStore;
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
import org.springframework.http.HttpStatus;

class RiderParcelPhotoTest {

    private static final UUID ORDER = UUID.fromString("00000000-0000-4000-8000-0000000000aa");
    private static final UUID RIDER = UUID.fromString("00000000-0000-4000-8000-0000000000bb");
    private static final Instant NOW = Instant.parse("2026-03-01T12:00:00Z");

    private final OrderStore store = Mockito.mock(OrderStore.class);
    private final OrderService customerOrders = Mockito.mock(OrderService.class);
    private final DocumentStore documents = Mockito.mock(DocumentStore.class);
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
            documents,
            Mockito.mock(CashfreePayments.class),
            Mockito.mock(RiderWalletService.class),
            Mockito.mock(in.medmate.pharmacy_server.billing.web.OnlineInvoiceService.class));

    @Test
    void savesAJpegAndKeepsTheFileNameTail() {
        OrderStore.OrderRow row = arrived();
        when(store.find(ORDER)).thenReturn(Optional.of(row));
        OrderViews.Order view = Mockito.mock(OrderViews.Order.class);
        when(view.withoutDeliveryOtp()).thenReturn(view);
        when(customerOrders.read(eq(ORDER), eq(row))).thenReturn(view);

        assertThat(orders.photograph(rider(false), ORDER, "folder\\shot.jpg", "image/jpg", new byte[] {1, 2}))
                .isSameAs(view);

        verify(documents)
                .put("app-uploads/medmate-server/orders/" + ORDER + "/parcel-photo", "image/jpeg", new byte[] {1, 2});
        verify(store)
                .saveParcelPhoto(
                        eq(ORDER),
                        eq("app-uploads/medmate-server/orders/" + ORDER + "/parcel-photo"),
                        eq("image/jpeg"),
                        eq("shot.jpg"),
                        eq(NOW));
    }

    @Test
    void rejectsAPhotoThatCannotBeKept() {
        OrderStore.OrderRow row = arrived();
        when(store.find(ORDER)).thenReturn(Optional.of(row));
        assertProblem(
                HttpStatus.FORBIDDEN, () -> orders.photograph(null, ORDER, "a.jpg", "image/jpeg", new byte[] {1}));
        assertProblem(
                HttpStatus.FORBIDDEN,
                () -> orders.photograph(rider(true), ORDER, "a.jpg", "image/jpeg", new byte[] {1}));
        assertProblem(
                HttpStatus.FORBIDDEN,
                () -> orders.photograph(customer(), ORDER, "a.jpg", "image/jpeg", new byte[] {1}));

        when(store.find(ORDER)).thenReturn(Optional.empty());
        assertProblem(
                HttpStatus.NOT_FOUND,
                () -> orders.photograph(rider(false), ORDER, "a.jpg", "image/jpeg", new byte[] {1}));

        when(store.find(ORDER)).thenReturn(Optional.of(row));
        assertProblem(
                HttpStatus.CONFLICT,
                () -> orders.photograph(otherRider(), ORDER, "a.jpg", "image/jpeg", new byte[] {1}));
        assertProblem(
                HttpStatus.BAD_REQUEST, () -> orders.photograph(rider(false), ORDER, "a.jpg", "image/jpeg", null));
        assertProblem(
                HttpStatus.BAD_REQUEST,
                () -> orders.photograph(rider(false), ORDER, "a.jpg", "image/jpeg", new byte[0]));
        assertProblem(
                HttpStatus.BAD_REQUEST,
                () -> orders.photograph(rider(false), ORDER, "a.jpg", "text/plain", new byte[] {1}));
        assertProblem(
                HttpStatus.BAD_REQUEST,
                () -> orders.photograph(rider(false), ORDER, "a.jpg", "image/jpeg", new byte[5 * 1024 * 1024 + 1]));

        when(store.find(ORDER)).thenReturn(Optional.of(delivered()));
        assertProblem(
                HttpStatus.CONFLICT,
                () -> orders.photograph(rider(false), ORDER, "a.jpg", "image/png", new byte[] {1}));
    }

    @Test
    void namesAMissingOrLongFile() {
        OrderStore.OrderRow row = arrived();
        when(store.find(ORDER)).thenReturn(Optional.of(row));
        when(customerOrders.read(any(), any())).thenReturn(Mockito.mock(OrderViews.Order.class));
        orders.photograph(rider(false), ORDER, "   ", "image/png", new byte[] {3});
        verify(store).saveParcelPhoto(eq(ORDER), any(), eq("image/png"), eq("parcel.jpg"), eq(NOW));
        clearInvocations(store);

        orders.photograph(rider(false), ORDER, "dir/", "image/jpeg", new byte[] {4});
        verify(store).saveParcelPhoto(eq(ORDER), any(), eq("image/jpeg"), eq("parcel.jpg"), eq(NOW));
        clearInvocations(store);

        String longName = "p".repeat(121) + ".jpg";
        orders.photograph(rider(false), ORDER, longName, "image/jpeg", new byte[] {5});
        verify(store).saveParcelPhoto(eq(ORDER), any(), eq("image/jpeg"), eq(longName.substring(0, 120)), eq(NOW));
        clearInvocations(store);

        orders.photograph(rider(false), ORDER, null, "image/jpeg", new byte[] {6});
        verify(store).saveParcelPhoto(eq(ORDER), any(), eq("image/jpeg"), eq("parcel.jpg"), eq(NOW));
    }

    private static void assertProblem(HttpStatus status, Runnable call) {
        assertThatThrownBy(call::run)
                .isInstanceOf(ApiProblem.class)
                .satisfies(error -> assertThat(((ApiProblem) error).status()).isEqualTo(status));
    }

    private static AccountPrincipal rider(boolean disabled) {
        return principal(RIDER, AccountType.RIDER, disabled);
    }

    private static AccountPrincipal otherRider() {
        return principal(UUID.randomUUID(), AccountType.RIDER, false);
    }

    private static AccountPrincipal customer() {
        return principal(RIDER, AccountType.CUSTOMER, false);
    }

    private static AccountPrincipal principal(UUID id, AccountType type, boolean disabled) {
        return new AccountPrincipal(
                id,
                "919800000001",
                type,
                "Ria",
                disabled,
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
        return row("RIDER_ARRIVED_PHARMACY");
    }

    private static OrderStore.OrderRow delivered() {
        return row("DELIVERED");
    }

    private static OrderStore.OrderRow row(String status) {
        return new OrderStore.OrderRow(
                ORDER,
                UUID.randomUUID(),
                null,
                "UPI",
                "INSTANT",
                null,
                null,
                status,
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
